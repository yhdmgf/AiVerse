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
 * 镜像加速地址是 URL 前缀，只作用于 GitHub 托管的索引、图标与插件包；
 * 默认不填写镜像（此时插件商店优先使用 Gitee 源），用户填了自己的镜像则保留用户值。
 */
@Singleton
class PluginStoreSettingsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    /** 没有自定义时为空串，由插件商店按 Gitee → GitHub 的顺序访问；旧版内置默认地址按未设置处理。 */
    val downloadMirror: Flow<String> = context.pluginStoreSettingsDataStore.data.map {
        resolveMirror(it[KEY])
    }

    /** 是否在启动时检查插件更新并在会话页展示提示条；默认开启。 */
    val updateNotifyEnabled: Flow<Boolean> = context.pluginStoreSettingsDataStore.data.map {
        it[UPDATE_NOTIFY_KEY] ?: true
    }

    /** 插件依赖与开发构建使用的 Node.js 包管理器；默认 npm，旧用户没有该键也按 npm。 */
    val packageManager: Flow<PluginPackageManager> = context.pluginStoreSettingsDataStore.data.map {
        PluginPackageManager.fromId(it[PACKAGE_MANAGER_KEY])
    }

    suspend fun setPackageManager(manager: PluginPackageManager) {
        context.pluginStoreSettingsDataStore.edit { it[PACKAGE_MANAGER_KEY] = manager.id }
    }

    suspend fun setUpdateNotifyEnabled(enabled: Boolean) {
        context.pluginStoreSettingsDataStore.edit { it[UPDATE_NOTIFY_KEY] = enabled }
    }

    /** 只接受 http(s) 前缀；空白恢复为不填写镜像，非法输入直接忽略。 */
    suspend fun setDownloadMirror(url: String) {
        val text = url.trim()
        if (text.isNotEmpty() && !isValidMirror(text)) return
        context.pluginStoreSettingsDataStore.edit { it[KEY] = resolveMirror(text) }
    }

    /** 只接受 http(s) 前缀；供 UI 侧校验输入。 */
    fun isValidMirror(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return (uri.scheme == "https" || uri.scheme == "http") && uri.host != null && uri.userInfo == null
    }

    companion object {
        /** 旧版内置镜像主机；历史设置里若仍残留这些默认地址则按未填写处理，不再自动启用镜像。 */
        private val RETIRED_MIRROR_HOSTS = listOf("gh-proxy.xyz", "v6.gh-proxy.org")

        /** 已填写的自定义镜像原样保留；未设置、空白或旧版内置默认地址返回空串。 */
        internal fun resolveMirror(value: String?): String {
            val text = value?.trim().orEmpty()
            if (text.isEmpty()) return ""
            val host = runCatching { URI(text).host }.getOrNull()?.lowercase().orEmpty()
            if (RETIRED_MIRROR_HOSTS.any { host == it || host.endsWith(".$it") }) {
                return ""
            }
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
