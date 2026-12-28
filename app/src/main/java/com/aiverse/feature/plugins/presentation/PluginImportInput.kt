package com.aiverse.feature.plugins.presentation

import com.aiverse.feature.plugins.data.index.normalizeRepositoryInput
import com.aiverse.feature.plugins.data.index.parseGitHubRepository
import java.net.URI

/** 使用者在「从仓库或链接导入」里输入的内容类型。 */
internal sealed interface PluginImportInput {
    /** GitHub 仓库根地址，或指向该仓库 Release / 代码页的地址；走 Release 解析。 */
    data class Repository(val repository: String) : PluginImportInput

    /** 插件包 zip 直链，包括 GitHub Release 资产的 browser_download_url。 */
    data class DirectLink(val url: String) : PluginImportInput

    data object Invalid : PluginImportInput
}

/**
 * 区分「仓库地址」和「插件包直链」：
 * - `owner/repo`、`https://github.com/owner/repo` 及其 releases / tree 子页按仓库解析；
 * - `https://github.com/owner/repo/releases/download/.../x.zip` 等 zip 地址按直链下载；
 * - 其他 http(s) 地址按直链下载，由后续 zip 校验给出具体错误。
 */
internal fun classifyPluginImportInput(raw: String): PluginImportInput {
    val text = raw.trim()
    if (text.isEmpty()) return PluginImportInput.Invalid
    val normalized = normalizeRepositoryInput(text)
    if (parseGitHubRepository(normalized) != null) {
        return PluginImportInput.Repository(normalized)
    }
    val uri = runCatching { URI(text) }.getOrNull() ?: return PluginImportInput.Invalid
    val host = uri.host.orEmpty().lowercase()
    if (host == "github.com" || host == "www.github.com") {
        val segments = uri.path.orEmpty().trim('/').split('/')
        if (segments.size >= 3 && segments[0].isNotBlank() && segments[1].isNotBlank()) {
            val section = segments[2].lowercase()
            val isDownload = section == "releases" && segments.getOrNull(3)?.lowercase() == "download"
            if (!isDownload && section in GITHUB_REPOSITORY_SUBPAGES) {
                val repository = normalizeRepositoryInput("https://github.com/${segments[0]}/${segments[1]}")
                if (parseGitHubRepository(repository) != null) {
                    return PluginImportInput.Repository(repository)
                }
            }
        }
    }
    if (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) {
        if (!uri.host.isNullOrBlank()) return PluginImportInput.DirectLink(text)
    }
    return PluginImportInput.Invalid
}

private val GITHUB_REPOSITORY_SUBPAGES = setOf("releases", "tree", "blob", "issues", "pulls")