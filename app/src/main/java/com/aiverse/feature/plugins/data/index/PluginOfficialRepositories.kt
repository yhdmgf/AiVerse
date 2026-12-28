package com.aiverse.feature.plugins.data.index

/** 官方插件判定看源码仓库归属，不看索引里的作者展示名。 */
object PluginOfficialRepositories {
    val GITHUB_OWNERS = setOf("yhdmgf")

    fun ownerOf(repository: String): String? = parseGitHubRepository(repository)?.first?.lowercase()

    /** 源码仓库 owner 属于 AiVerse 官方账号时，商店标记为官方插件。 */
    fun isOfficial(repository: String): Boolean = ownerOf(repository) in GITHUB_OWNERS
}
