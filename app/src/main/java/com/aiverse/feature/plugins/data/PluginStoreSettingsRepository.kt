package com.aiverse.feature.plugins.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aiverse.core.datastore.preferencesCorruptionHandler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pluginStoreSettingsDataStore by preferencesDataStore(
    name = "plugin_store_settings",
    corruptionHandler = preferencesCorruptionHandler
)

/**
 * 插件商店的通用设置。
 * 镜像加速地址是 URL 前缀，只作用于 GitHub 托管的索引与插件包；
 * 默认直连（空串），用户填了自己的镜像前缀才优先走镜像。
 */
@Singleton
class PluginStoreSettingsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    /** 默认直连；填了才用用户自己的镜像。旧版内置的 gh-proxy.xyz 地址自动忽略。 */
    val downloadMirror: Flow<String> = context.pluginStoreSettingsDataStore.data.map {
        sanitizeMirror(it[KEY])
    }

    /** 是否在启动时检查插件更新并在会话页展示提示条；默认开启。 */
    val updateNotifyEnabled: Flow<Boolean> = context.pluginStoreSettingsDataStore.data.map {
        it[UPDATE_NOTIFY_KEY] ?: true
    }

    /** 插件依赖与开发构建使用的 Node.js 包管理器；默认 pnpm，旧用户没有该键也按 pnpm。 */
    val packageManager: Flow<PluginPackageManager> = context.pluginStoreSettingsDataStore.data.map {
        PluginPackageManager.fromId(it[PACKAGE_MANAGER_KEY])
    }

    suspend fun setPackageManager(manager: PluginPackageManager) {
        context.pluginStoreSettingsDataStore.edit { it[PACKAGE_MANAGER_KEY] = manager.id }
    }

    suspend fun setUpdateNotifyEnabled(enabled: Boolean) {
        context.pluginStoreSettingsDataStore.edit { it[UPDATE_NOTIFY_KEY] = enabled }
    }

    /** 只接受 http(s) 前缀；空白表示直连，非法输入直接忽略。 */
    suspend fun setDownloadMirror(url: String) {
        val text = url.trim()
        if (text.isNotEmpty() && !isValidMirror(text)) return
        context.pluginStoreSettingsDataStore.edit { it[KEY] = sanitizeMirror(text) }
    }

    /** 只接受 http(s) 前缀；空白表示关闭加速。供 UI 侧校验输入。 */
    fun isValidMirror(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return (uri.scheme == "https" || uri.scheme == "http") && uri.host != null && uri.userInfo == null
    }

    companion object {
        /** 默认值：空串，直连 GitHub。 */
        const val DEFAULT_DOWNLOAD_MIRROR = ""

        /** 旧版内置镜像主机，已下线；历史设置里若仍残留该地址则按直连处理。 */
        private const val RETIRED_MIRROR_HOST = "gh-proxy.xyz"

        /** 过滤已下线的内置镜像地址，其余内容原样保留。 */
        private fun sanitizeMirror(value: String?): String {
            val text = value?.trim().orEmpty()
            if (text.isEmpty()) return ""
            val host = runCatching { URI(text).host }.getOrNull()?.lowercase().orEmpty()
            if (host == RETIRED_MIRROR_HOST || host.endsWith(".$RETIRED_MIRROR_HOST")) return ""
            return text
        }

        private val KEY = stringPreferencesKey("download_mirror")
        private val UPDATE_NOTIFY_KEY = booleanPreferencesKey("plugin_update_notify_enabled")
        private val PACKAGE_MANAGER_KEY = stringPreferencesKey("plugin_package_manager")
        private val SCHEME = Regex("https?://")

        /**
         * 从输入框的值里提取「纯代理前缀」：
         * trim 后为空返回 null（直连）；否则找第 2 个 http(s) scheme 出现位置并截取到它之前，
         * 只有 1 个 scheme 则整体作为前缀，最后去掉尾斜杠。
         *
         * 例：`https://cdn.gh-proxy.com/https://github.com/` → `https://cdn.gh-proxy.com`；
         * `https://myproxy.com/` → `https://myproxy.com`；空串 → null。
         */
        fun mirrorPrefix(value: String): String? {
            val text = value.trim()
            if (text.isEmpty()) return null
            val schemes = SCHEME.findAll(text).toList()
            val prefix = if (schemes.size >= 2) text.substring(0, schemes[1].range.first) else text
            return prefix.trimEnd('/').takeIf { it.isNotEmpty() }
        }
    }
}
