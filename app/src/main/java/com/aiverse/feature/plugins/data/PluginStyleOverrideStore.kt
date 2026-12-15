package com.aiverse.feature.plugins.data

import com.aiverse.core.util.FileLogger
import com.aiverse.feature.plugins.domain.InstalledPlugin
import com.aiverse.feature.plugins.domain.PluginHostException
import com.aiverse.feature.plugins.domain.PluginManager
import com.aiverse.feature.plugins.domain.PluginStyleTokenCodec
import com.aiverse.feature.plugins.domain.PluginStyleTokensRef
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * 插件配置页写入的外观覆盖值（运行时样式令牌）。
 *
 * 清单里的 `contributes.styleTokens` 是静态的：插件装上那一刻定死，使用者想改只能卸载重装。
 * 这里给配置页留一条活路——页面用桥的 `style.setTokens` 把滑块值交上来，宿主按插件落盘到它自己的
 * 数据目录（`data://appearance.json`，卸载插件时随数据目录一起清掉），并在进程内立刻生效。
 *
 * 生效优先级：**覆盖值 > 清单声明 > 使用者设置 > 默认值**。字段级合并，覆盖文件里没写的字段
 * 继续用清单声明，两边都没写就回落到使用者自己的外观设置。
 *
 * 只在插件启用期间参与合并：停用或卸载后文件还在（重新启用即恢复），但不再影响外观。
 */
@Singleton
class PluginStyleOverrideStore @Inject constructor(
    private val pluginManager: PluginManager
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _tokens = MutableStateFlow<Map<String, PluginStyleTokensRef>>(emptyMap())

    /** 当前生效的覆盖值：插件 ID → 令牌。插件启停、安装卸载时自动刷新。 */
    val tokens: StateFlow<Map<String, PluginStyleTokensRef>> = _tokens.asStateFlow()

    init {
        scope.launch {
            pluginManager.plugins.collect { installed -> reload(installed) }
        }
    }

    /** 某个插件当前的覆盖值；没写过返回 null。 */
    fun current(pluginId: String): PluginStyleTokensRef? = _tokens.value[pluginId]

    /** 只读已启用插件的文件：停用的插件不参与外观合并，重新启用时这一次收集会把它读回来。 */
    private fun reload(installed: List<InstalledPlugin>) {
        _tokens.value = installed
            .filter { it.isActive }
            .mapNotNull { plugin -> read(plugin.id)?.let { plugin.id to it } }
            .toMap()
    }

    /**
     * 写入或清除覆盖值。传 null（或一个字段都没填的令牌）等于清除，恢复成只用清单声明。
     *
     * 先更新内存再落盘：滑块松手那一帧就要能看到效果，磁盘写入失败只影响下次启动，
     * 不能让使用者以为「拖了没反应」。
     */
    suspend fun save(pluginId: String, tokens: PluginStyleTokensRef?) {
        val effective = tokens?.takeUnless { PluginStyleTokenCodec.isBlank(it) }
        _tokens.value = if (effective == null) {
            _tokens.value - pluginId
        } else {
            _tokens.value + (pluginId to effective)
        }
        withContext(Dispatchers.IO) {
            val file = fileFor(pluginId)
            if (effective == null) {
                runCatching { if (file.exists()) file.delete() }
                    .onFailure { FileLogger.w(TAG, "清除外观覆盖失败: $pluginId", it) }
                return@withContext
            }
            runCatching {
                file.parentFile?.mkdirs()
                val temp = File(file.parentFile, "${file.name}.tmp")
                temp.writeText(PluginStyleTokenCodec.toJson(effective).toString())
                if (!temp.renameTo(file)) {
                    file.writeText(PluginStyleTokenCodec.toJson(effective).toString())
                    temp.delete()
                }
            }.onFailure { FileLogger.w(TAG, "写入外观覆盖失败: $pluginId", it) }
        }
    }

    /** 读盘；文件缺失、损坏、字段非法都当成「没有覆盖」，不阻断插件列表加载。 */
    private fun read(pluginId: String): PluginStyleTokensRef? {
        val file = fileFor(pluginId)
        if (!file.isFile) return null
        if (file.length() > MAX_FILE_BYTES) {
            FileLogger.w(TAG, "外观覆盖文件过大，已忽略: $pluginId")
            return null
        }
        return runCatching {
            val parsed = Json.parseToJsonElement(file.readText()) as? JsonObject
                ?: throw PluginHostException("PARAM_INVALID", "外观覆盖不是 JSON 对象")
            PluginStyleTokenCodec.fromJson(parsed).takeUnless { PluginStyleTokenCodec.isBlank(it) }
        }.onFailure {
            FileLogger.w(TAG, "外观覆盖解析失败，按无覆盖处理: $pluginId", it)
        }.getOrNull()
    }

    private fun fileFor(pluginId: String): File =
        File(pluginManager.dataDirFor(pluginId), FILE_NAME)

    private companion object {
        const val TAG = "PluginStyleOverride"
        const val FILE_NAME = "appearance.json"

        /** 20 个字段的 JSON 撑死几 KiB，超过这个尺寸说明文件不是本宿主写的。 */
        const val MAX_FILE_BYTES = 64 * 1024L
    }
}