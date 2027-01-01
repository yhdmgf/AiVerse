package com.aiverse.feature.plugins.data

import java.net.URI
import java.net.URLEncoder

/**
 * AiVerse Rules 索引仓库的 Gitee / GitCode 镜像布局。
 *
 * 两套镜像都把 GitHub `yhdmgf/aiverserules` 的 `main` 分支按原路径同步到同一仓库，
 * `data/stats.json` 也放在镜像的 `main` 分支 `data/` 下。客户端按索引里的插件 id/version
 * 和 logo 文件名推导镜像中的插件包与图标地址。
 */
object PluginRulesMirror {
    const val GITEE_BASE = "https://raw.giteeusercontent.com/yhdmgf/aiverserules/raw/main/"
    const val GITCODE_BASE = "https://raw.gitcode.com/aiverse/aiverserules/raw/main/"

    /**
     * GitCode API v5 地址：插件包下载固定走这里，返回真正的二进制流；
     * 索引和热榜仍走 [GITCODE_BASE] raw 地址，raw 失败时也用它作为同镜像备用。
     */
    const val GITCODE_API_BASE = "https://api.gitcode.com/api/v5/repos/aiverse/aiverserules/raw/"

    /** 旧版 GitCode API raw 地址；用于兼容已保存的镜像设置。 */
    const val LEGACY_GITCODE_API_BASE = GITCODE_API_BASE

    enum class Kind { GITEE, GITCODE }

    fun kindOf(mirror: String): Kind? {
        val text = mirror.trim()
        if (text.isEmpty()) return null
        val normalized = if (text.startsWith("http://") || text.startsWith("https://")) {
            text
        } else {
            "https://$text"
        }
        val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val path = (uri.rawPath ?: "").lowercase()
        return when {
            host == "gitee.com" && (path.isBlank() || path == "/") -> Kind.GITEE
            host == "raw.giteeusercontent.com" &&
                path.contains("/yhdmgf/aiverserules/raw/main/") -> Kind.GITEE
            host == "gitcode.com" && (path.isBlank() || path == "/") -> Kind.GITCODE
            host == "api.gitcode.com" &&
                path.contains("/api/v5/repos/aiverse/aiverserules/raw/") -> Kind.GITCODE
            host == "raw.gitcode.com" &&
                path.contains("/aiverse/aiverserules/raw/main/") -> Kind.GITCODE
            else -> null
        }
    }

    fun baseUrl(kind: Kind): String = when (kind) {
        Kind.GITEE -> GITEE_BASE
        Kind.GITCODE -> GITCODE_BASE
    }

    fun indexUrl(kind: Kind): String = baseUrl(kind) + "index.json"

    fun statsUrl(kind: Kind): String = baseUrl(kind) + "data/stats.json"

    fun packageUrl(kind: Kind, pluginId: String, version: String): String =
        packageBaseUrl(kind) + "plugins/" +
            encodeSegment(pluginId) + "/" +
            encodeSegment(version) + "/" +
            encodeSegment("${pluginId}_$version.zip")

    fun packageBaseUrl(kind: Kind): String = when (kind) {
        Kind.GITEE -> GITEE_BASE
        Kind.GITCODE -> GITCODE_API_BASE
    }

    /** 把 GitCode raw 地址换算成同仓库 API raw 地址；其他地址返回 null。 */
    fun gitCodeApiFallback(url: String): String? {
        if (!url.startsWith(GITCODE_BASE)) return null
        return GITCODE_API_BASE + url.removePrefix(GITCODE_BASE)
    }

    fun logoUrl(kind: Kind, pluginId: String, originalLogoUrl: String): String? {
        val uri = runCatching { URI(originalLogoUrl) }.getOrNull() ?: return null
        if (uri.scheme != "https") return null
        val rawPath = uri.rawPath?.trimEnd('/') ?: return null
        val fileName = rawPath.substringAfterLast('/', "")
        if (fileName.isEmpty()) return null
        return baseUrl(kind) + "icons/" + encodeSegment(pluginId) + "/" + encodeSegment(fileName)
    }

    /**
     * 把 GitHub Rules 仓库的 raw 地址换算成所选镜像地址：
     * - `main` 分支的索引、图标、插件包保持原路径；
     * - `data` 分支的 `stats.json` 映射为镜像 `main` 分支的 `data/stats.json`。
     *
     * 其他 GitHub 仓库（第三方插件源、插件作者仓库）没有对应镜像，返回 null。
     */
    fun officialContentUrl(kind: Kind, url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!uri.host.equals("raw.githubusercontent.com", ignoreCase = true)) return null
        val segments = (uri.rawPath ?: "").trimStart('/').split('/')
        if (segments.size < 4) return null
        if (!segments[0].equals("yhdmgf", ignoreCase = true) ||
            !segments[1].equals("aiverserules", ignoreCase = true)
        ) return null
        val rest = segments.drop(3).filter { it.isNotEmpty() }
        if (rest.isEmpty()) return null
        return when (segments[2]) {
            "main" -> baseUrl(kind) + rest.joinToString("/")
            "data" -> if (rest == listOf("stats.json")) statsUrl(kind) else null
            else -> null
        }
    }

    private fun encodeSegment(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
}
