package com.aiverse.feature.plugins.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aiverse.core.datastore.preferencesCorruptionHandler
import com.aiverse.feature.plugins.data.index.PluginIndexSourceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.pluginStoreSettingsDataStore by preferencesDataStore(
    name = "plugin_store_settings",
    corruptionHandler = preferencesCorruptionHandler
)

/**
 * 插件商店的通用设置。
 * 镜像地址可以是 Gitee / GitCode 的 Rules 镜像仓库，也可以是代理式的 GitHub 加速前缀；
 * 未设置时使用内置 v6.gh-proxy.org 加速前缀，显式留空表示直连，用户填了自己的镜像则保留用户值。
 * 配置镜像后索引、图标与插件包只走镜像，失败不回退 GitHub。
 */
@Singleton
class PluginStoreSettingsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val indexSourceRepository: PluginIndexSourceRepository
) {
    private val storedMirror: Flow<String> = context.pluginStoreSettingsDataStore.data.map {
        resolveMirror(it[KEY])
    }

    /**
     * 未设置时使用默认镜像；空白表示直连；旧版内置默认地址按未设置处理，自动切换到新默认。
     *
     * 只要启用了任意第三方插件源，就只允许默认镜像或直连，Gitee / GitCode 预设和自定义代理
     * 都会按默认镜像生效，避免第三方源内容与 Rules 镜像混用。
     */
    val downloadMirror: Flow<String> = combine(
        storedMirror,
        indexSourceRepository.sources
    ) { mirror, sources ->
        effectiveMirror(mirror, sources.any { it.enabled && !it.official })
    }.distinctUntilChanged()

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

    /** 只接受 http(s) 地址和根域名预设；空白保存为直连，非法输入或在第三方源启用时选择禁用镜像都直接忽略。 */
    suspend fun setDownloadMirror(url: String) {
        val text = url.trim()
        if (text.isNotEmpty() && !isValidMirror(text)) return
        val resolved = resolveMirror(text)
        val thirdPartyEnabled = indexSourceRepository.sources.first().any { it.enabled && !it.official }
        if (effectiveMirror(resolved, thirdPartyEnabled) != resolved) return
        context.pluginStoreSettingsDataStore.edit { it[KEY] = resolved }
    }

    /** 接受 http(s) 地址，也接受 gitee.com / gitcode.com 根域名预设；供 UI 侧校验输入。 */
    fun isValidMirror(url: String): Boolean {
        if (PluginRulesMirror.kindOf(url) != null) return true
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return (uri.scheme == "https" || uri.scheme == "http") && uri.host != null && uri.userInfo == null
    }

    companion object {
        /** 默认镜像前缀；未设置或仍为已下线旧内置地址时使用。 */
        const val DEFAULT_DOWNLOAD_MIRROR = "https://v6.gh-proxy.org/"

        /** Gitee 镜像预设：界面只展示根域名，实际请求由 PluginRulesMirror 展开为 Rules 镜像地址。 */
        const val GITEE_MIRROR = "gitee.com"

        /** GitCode 镜像预设：界面只展示根域名，实际请求由 PluginRulesMirror 展开为 Rules 镜像地址。 */
        const val GITCODE_MIRROR = "gitcode.com"

        /** 旧版内置默认镜像主机；历史设置里若仍残留这些地址则按未设置处理，自动切到新默认。 */
        private val RETIRED_MIRROR_HOSTS = listOf("gh-proxy.xyz", "v6.gh-proxy.org")

        /** 启用第三方插件源时只保留默认镜像或直连，其余镜像设置一律切回默认镜像。 */
        internal fun effectiveMirror(mirror: String, hasEnabledThirdPartySource: Boolean): String {
            if (!hasEnabledThirdPartySource) return mirror
            return if (mirror.isEmpty() || mirror == DEFAULT_DOWNLOAD_MIRROR) mirror else DEFAULT_DOWNLOAD_MIRROR
        }

        /** 未设置时使用默认镜像；显式空白保留为直连；旧版默认域名回落到新默认镜像。 */
        internal fun resolveMirror(value: String?): String {
            if (value == null) return DEFAULT_DOWNLOAD_MIRROR
            val text = value.trim()
            if (text.isEmpty()) return ""
            when (PluginRulesMirror.kindOf(text)) {
                PluginRulesMirror.Kind.GITEE -> return GITEE_MIRROR
                PluginRulesMirror.Kind.GITCODE -> return GITCODE_MIRROR
                null -> Unit
            }
            val host = runCatching { URI(text).host }.getOrNull()?.lowercase().orEmpty()
            if (RETIRED_MIRROR_HOSTS.any { host == it || host.endsWith(".$it") }) {
                return DEFAULT_DOWNLOAD_MIRROR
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
