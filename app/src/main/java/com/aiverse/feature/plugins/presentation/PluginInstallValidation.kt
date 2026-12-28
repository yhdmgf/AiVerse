package com.aiverse.feature.plugins.presentation

import com.aiverse.feature.plugins.data.index.PluginReleaseAsset
import com.aiverse.feature.plugins.data.index.normalizeRepositoryInput
import com.aiverse.feature.plugins.data.index.parseGitHubRepository
import com.aiverse.feature.plugins.domain.PluginManifest

/** 仓库 Release 解析请求的代号；旧请求完成后不能覆盖重置或新一轮解析的结果。 */
internal class RepositoryResolveRequestGeneration {
    private var current = 0L

    @Synchronized
    fun next(): Long = ++current

    @Synchronized
    fun runIfCurrent(request: Long, action: () -> Unit): Boolean {
        if (request != current) return false
        action()
        return true
    }
}

/** 下载的仓库安装包必须与 Release 资产声明的插件 ID、版本及仓库一致。 */
internal fun repositoryAssetIdentityMatches(
    manifest: PluginManifest,
    asset: PluginReleaseAsset,
    repository: String
): Boolean {
    val manifestRepository = parseGitHubRepository(normalizeRepositoryInput(manifest.repository)) ?: return false
    val selectedRepository = parseGitHubRepository(normalizeRepositoryInput(repository)) ?: return false
    return manifest.id == asset.pluginId &&
        manifest.version.toString() == asset.version &&
        manifestRepository.first.equals(selectedRepository.first, ignoreCase = true) &&
        manifestRepository.second.equals(selectedRepository.second, ignoreCase = true)
}
