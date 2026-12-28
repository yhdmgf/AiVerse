package com.aiverse.feature.plugins.data.index

import com.aiverse.feature.plugins.domain.PluginManifestParser
import com.aiverse.feature.plugins.domain.SemVer
import java.net.URI

/** 仓库 Release 里可用于导入的一个候选资产；名称固定为 `{id}_{version}.zip`。 */
internal data class RepositoryAssetCandidate(
    val name: String,
    val url: String,
    val size: Long,
    /** 该资产所在 Release 是否标记为预发布；没有正式资产时才回退到预发布版。 */
    val prerelease: Boolean = false
)

/**
 * 归一化使用者输入的 GitHub 仓库地址：
 * - `owner/repository` 简写补全为 `https://github.com/owner/repository`；
 * - 去掉尾部斜杠与 `.git` 后缀；
 * - 仅归一化 scheme / host 大小写，保留路径大小写。
 */
internal fun normalizeRepositoryInput(raw: String): String {
    val text = raw.trim().trimEnd('/')
    Regex("^git@github\\.com:(.+)$").find(text)?.let { match ->
        return normalizeRepositoryInput("https://github.com/${match.groupValues[1]}")
    }
    val withScheme = if (text.matches(Regex("^(www\\.)?github\\.com/.+"))) "https://$text" else text
    val withoutGit = if (withScheme.endsWith(".git", ignoreCase = true)) withScheme.dropLast(4) else withScheme
    if (withoutGit.matches(Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$"))) {
        return "https://github.com/$withoutGit"
    }
    return runCatching {
        val uri = URI(withScheme)
        val scheme = uri.scheme ?: return@runCatching text
        val host = uri.host ?: return@runCatching text
        val normalizedHost = host.lowercase().let { if (it == "www.github.com") "github.com" else it }
        val userInfo = uri.rawUserInfo?.let { "$it@" }.orEmpty()
        val port = uri.port.takeIf { it >= 0 }?.let { ":$it" }.orEmpty()
        val path = uri.rawPath.orEmpty()
            .trimEnd('/')
            .let { if (it.endsWith(".git", ignoreCase = true)) it.dropLast(4) else it }
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()
        "${scheme.lowercase()}://$userInfo$normalizedHost$port$path$query$fragment"
    }.getOrDefault(text)
}

/** 只接受指向仓库根部的 HTTPS GitHub 地址；其他地址（包括 Release 资产直链）返回 null。 */
internal fun parseGitHubRepository(repository: String): Pair<String, String>? {
    val normalized = normalizeRepositoryInput(repository)
    val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true)) return null
    if (!uri.host.equals("github.com", ignoreCase = true)) return null
    if (uri.userInfo != null || (uri.port != -1 && uri.port != 443) ||
        uri.rawQuery != null || uri.rawFragment != null
    ) return null
    val segments = uri.path.orEmpty().trim('/').split('/')
    if (segments.size != 2 || segments.any { it.isBlank() }) return null
    val owner = segments[0]
    val repo = segments[1].removeSuffix(".git")
    if (!owner.matches(Regex("[A-Za-z0-9-]+")) ||
        !repo.matches(Regex("[A-Za-z0-9_.-]+")) || repo == "." || repo == ".."
    ) return null
    return owner to repo
}

/** 展示仓库名时只保留 `owner/repo`，其他地址原样返回。 */
internal fun repositoryDisplayName(repository: String): String {
    val uri = runCatching { URI(repository) }.getOrNull() ?: return repository
    if (!uri.host.equals("github.com", ignoreCase = true)) return repository
    val segments = uri.path.trim('/').split('/')
    if (segments.size < 2) return repository
    return "${segments[0]}/${segments[1].removeSuffix(".git")}"
}

/** 解析 `{id}_{version}.zip`；id 必须通过插件 ID 校验，version 必须是合法 SemVer。 */
internal fun repositoryPluginAsset(name: String): Pair<String, SemVer>? {
    if (!name.endsWith(".zip")) return null
    val stem = name.removeSuffix(".zip")
    val separator = stem.lastIndexOf('_')
    if (separator <= 0) return null
    val id = stem.substring(0, separator)
    if (!PluginManifestParser.isValidPluginId(id)) return null
    return SemVer.parse(stem.substring(separator + 1))?.let { id to it }
}

/**
 * 从仓库所有非草稿 Release 的资产里挑选可安装插件：每个插件 ID 只保留版本最高的一项，
 * 正式版优先于同号预发布版；全部是预发布版时才取预发布版。结果按插件 ID 排序。
 */
internal fun pickRepositoryPluginAssets(
    candidates: List<RepositoryAssetCandidate>
): List<PluginReleaseAsset> =
    candidates.mapNotNull { candidate ->
        repositoryPluginAsset(candidate.name)?.let { candidate to it }
    }
        .groupBy { it.second.first }
        .map { (id, entries) ->
            val stable = entries.filter { !it.first.prerelease && it.second.second.preRelease.isEmpty() }
            val (candidate, idAndVersion) = (stable.ifEmpty { entries }).maxByOrNull { it.second.second }!!
            val version = idAndVersion.second
            PluginReleaseAsset(
                pluginId = id,
                version = version.toString(),
                name = candidate.name,
                url = candidate.url,
                size = candidate.size
            )
        }
        .sortedBy { it.pluginId }