package com.aiverse.feature.plugins.data.index

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginRepositoryImportTest {

    @Test
    fun normalizesGitHubRepositoryInputs() {
        assertEquals("https://github.com/yhdmgf/AiVerse", normalizeRepositoryInput("yhdmgf/AiVerse/"))
        assertEquals("https://github.com/yhdmgf/AiVerse", normalizeRepositoryInput("https://github.com/yhdmgf/AiVerse.git"))
        assertEquals("https://github.com/Owner/Repo", normalizeRepositoryInput("HTTPS://GitHub.com/Owner/Repo/"))
        assertEquals("yhdmgf/AiVerse", repositoryDisplayName("https://github.com/yhdmgf/AiVerse/releases"))
    }

    @Test
    fun parsesOnlyRepositoryRootAsGitHubRepository() {
        assertEquals("yhdmgf" to "AiVerse", parseGitHubRepository("https://github.com/yhdmgf/AiVerse"))
        assertEquals("yhdmgf" to "AiVerse", parseGitHubRepository("yhdmgf/AiVerse"))
        assertNull(parseGitHubRepository("https://github.com/yhdmgf/AiVerse/releases/tag/v1.0.0"))
        assertNull(parseGitHubRepository("https://github.com/yhdmgf/AiVerse/releases/download/v1.0.0/yhdmgf.demo_1.0.0.zip"))
        assertNull(parseGitHubRepository("https://gitlab.com/yhdmgf/AiVerse"))
    }

    @Test
    fun picksLatestStableVersionPerPluginFromRepositoryReleases() {
        val candidates = listOf(
            RepositoryAssetCandidate("yhdmgf.one_1.2.0.zip", "https://example.com/120", 1),
            RepositoryAssetCandidate("yhdmgf.one_1.3.0-rc1.zip", "https://example.com/130rc1", 1),
            RepositoryAssetCandidate("yhdmgf.one_1.2.5.zip", "https://example.com/125", 1),
            RepositoryAssetCandidate("yhdmgf.two_1.0.0-rc1.zip", "https://example.com/rc1", 1),
            RepositoryAssetCandidate("not-a-plugin-id_1.0.0.zip", "https://example.com/bad", 1),
            RepositoryAssetCandidate("yhdmgf.one_latest.zip", "https://example.com/latest", 1)
        )

        val picked = pickRepositoryPluginAssets(candidates)

        assertEquals(2, picked.size)
        assertEquals("yhdmgf.one", picked[0].pluginId)
        assertEquals("1.2.5", picked[0].version)
        assertEquals("https://example.com/125", picked[0].url)
        assertEquals("yhdmgf.two", picked[1].pluginId)
        assertEquals("1.0.0-rc1", picked[1].version)
    }
}