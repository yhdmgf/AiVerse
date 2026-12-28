package com.aiverse.feature.plugins.data

import com.aiverse.core.util.FileLogger
import com.aiverse.feature.agent.domain.mode.CustomMode
import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.plugins.domain.InstalledPlugin
import com.aiverse.feature.plugins.domain.LocalizedText
import com.aiverse.feature.plugins.domain.PluginManager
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 当前生效的插件工作模式。
 *
 * 清单里的 `contributes.modes` 是默认值；插件配置页可以把编辑后的模式写到自己的数据目录
 * `data://modes.json`（与 `appearance.json` 同一条覆盖通道）。覆盖文件存在且合法时优先使用它，
 * 文件缺失或损坏则回退到清单声明。插件停用/卸载后对应模式立即失效，会话里保存的 customModeId
 * 找不到模式时由调用方按原基础模式继续。
 */
@Singleton
class PluginModeStore @Inject constructor(
    private val pluginManager: PluginManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _modes = MutableStateFlow<List<CustomMode>>(emptyList())
    val modes: StateFlow<List<CustomMode>> = _modes.asStateFlow()

    init {
        scope.launch {
            pluginManager.plugins.collect { installed -> reload(installed) }
        }
    }

    /** 插件配置页改写 `data://modes.json` 后不会触发插件集合变更，打开模式菜单/回到聊天页时主动刷新。 */
    fun refresh() {
        scope.launch { reload(pluginManager.plugins.value) }
    }

    /** 同步重读：发消息前调用，保证配置页刚保存的提示词/工具过滤在下一轮立即生效。 */
    fun refreshNow() {
        reload(pluginManager.plugins.value)
    }

    fun modeFor(key: String?): CustomMode? =
        key?.takeIf { it.isNotBlank() }?.let { target -> _modes.value.firstOrNull { it.key == target } }

    private fun reload(installed: List<InstalledPlugin>) {
        val result = mutableListOf<CustomMode>()
        installed.filter { it.isActive }.forEach { plugin ->
            val manifest = plugin.manifest ?: return@forEach
            val overrides = readOverride(plugin, manifest.name)
            val modes = overrides ?: plugin.content?.modes?.map { mode ->
                CustomMode(
                    pluginId = plugin.id,
                    pluginName = manifest.name,
                    localId = mode.localId,
                    name = mode.name,
                    description = mode.description,
                    icon = mode.icon,
                    baseMode = CustomMode.baseModeFromWire(mode.baseMode) ?: AgentMode.BUILD,
                    prompt = mode.prompt,
                    toolsAllow = mode.toolsAllow.toSet(),
                    toolsDeny = mode.toolsDeny.toSet()
                )
            }.orEmpty()
            result += modes
        }
        _modes.value = result
    }

    /** 返回 null 表示没有可用的覆盖文件；返回空列表表示使用者明确清空了全部模式。 */
    private fun readOverride(plugin: InstalledPlugin, pluginName: LocalizedText): List<CustomMode>? {
        val file = fileFor(plugin.id)
        if (!file.isFile) return null
        if (file.length() > MAX_FILE_BYTES) {
            FileLogger.w(TAG, "模式覆盖文件过大，已忽略: ${plugin.id}")
            return null
        }
        return runCatching {
            val root = Json.parseToJsonElement(file.readText()) as? JsonObject ?: return@runCatching null
            val array = root["modes"] as? JsonArray ?: return@runCatching null
            if (array.size > MAX_MODES) return@runCatching null
            val result = mutableListOf<CustomMode>()
            array.forEachIndexed { index, element ->
                val obj = element as? JsonObject ?: return@forEachIndexed
                val localId = obj["id"]?.toStringRaw()?.trim()?.takeIf { LOCAL_ID.matches(it) }
                    ?: return@forEachIndexed
                if (result.any { it.localId == localId }) return@forEachIndexed
                val name = parseLocalized(obj["name"]) ?: return@forEachIndexed
                val description = parseLocalized(obj["description"]) ?: LocalizedText.single("")
                // 配置页清空图标时写入空串或省略字段，表示不显示图标；不能回退默认图标。
                val icon = obj["icon"]?.toStringRaw()?.trim()?.takeIf { ICON.matches(it) }.orEmpty()
                val baseMode = CustomMode.baseModeFromWire(obj["baseMode"]?.toStringRaw())
                    ?: return@forEachIndexed
                val prompt = obj["prompt"]?.toStringRaw()?.takeIf { it.length <= MAX_PROMPT_CHARS }.orEmpty()
                val allow = parseTools(obj["toolsAllow"]) ?: return@forEachIndexed
                val deny = parseTools(obj["toolsDeny"]) ?: return@forEachIndexed
                result += CustomMode(
                    pluginId = plugin.id,
                    pluginName = pluginName,
                    localId = localId,
                    name = name,
                    description = description,
                    icon = icon,
                    baseMode = baseMode,
                    prompt = prompt,
                    toolsAllow = allow,
                    toolsDeny = deny
                )
            }
            result
        }.onFailure {
            FileLogger.w(TAG, "模式覆盖解析失败，回退清单声明: ${plugin.id}", it)
        }.getOrNull()
    }

    private fun JsonElement.toStringRaw(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun parseLocalized(raw: JsonElement?): LocalizedText? {
        if (raw == null) return null
        raw.toStringRaw()?.trim()?.takeIf { it.isNotEmpty() && it.length <= 200 }?.let {
            return LocalizedText.single(it)
        }
        val obj = raw as? JsonObject ?: return null
        val values = LinkedHashMap<String, String>()
        obj.forEach { (key, value) ->
            val text = value.toStringRaw()?.trim()?.takeIf { it.isNotEmpty() && it.length <= 600 }
            if (text != null) values[LocalizedText.normalize(key)] = text
        }
        return values.takeIf { it.isNotEmpty() }?.let { LocalizedText(it) }
    }

    private fun parseTools(raw: JsonElement?): Set<String>? {
        if (raw == null) return emptySet()
        val array = raw as? JsonArray ?: return null
        if (array.size > MAX_TOOLS) return null
        return array.mapNotNull { element ->
            element.toStringRaw()?.trim()?.takeIf { TOOL_NAME.matches(it) }
        }.toSet().takeIf { it.size == array.size }
    }

    private fun fileFor(pluginId: String): File =
        File(pluginManager.dataDirFor(pluginId), FILE_NAME)

    private companion object {
        const val TAG = "PluginModeStore"
        const val FILE_NAME = "modes.json"
        const val MAX_FILE_BYTES = 256 * 1024L
        const val MAX_MODES = 16
        const val MAX_TOOLS = 64
        const val MAX_PROMPT_CHARS = 128 * 1024
        val LOCAL_ID = Regex("^[A-Za-z][A-Za-z0-9_-]{0,63}$")
        val ICON = Regex("^[a-z][a-z0-9-]{0,31}$")
        val TOOL_NAME = Regex("^[A-Za-z][A-Za-z0-9_.-]{0,63}$")
    }
}
