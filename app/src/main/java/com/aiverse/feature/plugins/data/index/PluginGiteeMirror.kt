package com.aiverse.feature.plugins.data.index

import java.net.URI
import java.net.URLEncoder

/**
 * aiverseRules 插件索引仓库在 Gitee 上的镜像布局。
 *
 * Gitee 仓库按 `plugins/<id>/<version>/<id>_<version>.zip` 保存插件包，
 * 按 `icons/<id>/<logo 文件名>` 保存商店图标；索引原文件与 GitHub 保持一致，
 * 客户端根据索引里的 id/version 与 logo 地址推导对应的 Gitee raw 文本直链。
 */
internal object PluginGiteeMirror {
    const val RAW_BASE = "https://raw.giteeusercontent.com/yhdmgf/aiverserules/raw/main/"
    const val INDEX_URL = RAW_BASE + "index.json"
    const val STATS_URL = RAW_BASE + "data/stats.json"

    fun packageUrl(pluginId: String, version: String): String =
        RAW_BASE + "plugins/" +
            encodeSegment(pluginId) + "/" +
            encodeSegment(version) + "/" +
            encodeSegment("${pluginId}_$version.zip")

    fun logoUrl(pluginId: String, originalLogoUrl: String): String? {
        val uri = runCatching { URI(originalLogoUrl) }.getOrNull() ?: return null
        if (uri.scheme != "https") return null
        val rawPath = uri.rawPath?.trimEnd('/') ?: return null
        val fileName = rawPath.substringAfterLast('/', "")
        if (fileName.isEmpty()) return null
        return RAW_BASE + "icons/" + encodeSegment(pluginId) + "/" + fileName
    }

    /**
     * 把 aiverseRules 在 GitHub 上的 raw 地址换算成同内容的 Gitee raw 地址：
     * - main 分支文件（index.json、plugins/…、icons/…）保持原路径；
     * - `data` 分支的 `stats.json` 在 Gitee 镜像里放在 `main` 分支的 `data/stats.json`。
     */
    fun alternateUrl(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!uri.host.equals(RAW_GITHUB_HOST, ignoreCase = true)) return null
        val rawPath = uri.rawPath ?: return null
        val segments = rawPath.trimStart('/').split('/')
        if (segments.size < 4) return null
        if (!segments[0].equals(GITEE_OWNER, ignoreCase = true) ||
            !segments[1].equals(RULES_REPO, ignoreCase = true)
        ) return null
        val branch = segments[2]
        val rest = segments.drop(3).filter { it.isNotEmpty() }
        if (rest.isEmpty()) return null
        if (branch == MAIN_BRANCH) return RAW_BASE + rest.joinToString("/")
        if (branch == STATS_BRANCH && rest == listOf("stats.json")) return STATS_URL
        return null
    }

    private fun encodeSegment(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private const val RAW_GITHUB_HOST = "raw.githubusercontent.com"
    private const val GITEE_OWNER = "yhdmgf"
    private const val RULES_REPO = "aiverserules"
    private const val MAIN_BRANCH = "main"
    private const val STATS_BRANCH = "data"
}
