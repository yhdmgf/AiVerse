package com.aiverse.feature.plugins.presentation

import com.aiverse.feature.plugins.data.index.PluginIndexPlugin
import com.aiverse.feature.plugins.data.index.PluginIndexSource
import com.aiverse.feature.plugins.domain.LocalizedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginStoreSearchTest {

    @Test
    fun authorQueryListsEveryPluginTheAuthorPublished() {
        val items = listOf(
            item(id = "jieapi.cpa-gateway", author = "jieapi", title = "CPA 网关"),
            item(id = "jieapi.qq-bot", author = "jieapi", title = "QQ 机器人"),
            item(id = "wxichen.desktop-pet", author = "wxichen", title = "桌宠")
        )

        assertEquals(
            listOf("jieapi.cpa-gateway", "jieapi.qq-bot"),
            searchStoreItems(items, "jieapi")?.map { it.plugin.id }
        )
        assertEquals(
            listOf("jieapi.cpa-gateway", "jieapi.qq-bot"),
            searchStoreItems(items, "  JieAPI  ")?.map { it.plugin.id }
        )
    }

    @Test
    fun authorQueryIgnoresCategoryQuickFilterAndLeaderboardQuota() {
        // 作者名命中就搜全库：官方标记、分类标签、热榜名额都不参与过滤。
        val items = listOf(
            item(id = "raccoon.pet", author = "raccoon", title = "桌宠", official = true),
            item(id = "raccoon.paint", author = "raccoon", title = "画板", tags = listOf("ui")),
            item(id = "other.pet", author = "other", title = "别的桌宠")
        )

        assertEquals(2, searchStoreItems(items, "raccoon")?.size)
    }

    @Test
    fun onlyNameAndAuthorAreMatched() {
        val pet = item(
            id = "jieapi.cpa-gateway",
            author = "jieapi",
            title = "CPA 网关",
            description = "在容器内运行 CLIProxyAPI，自动注册为 OpenAI 兼容提供商",
            repository = "https://github.com/wxichen/AiCode-Plugins"
        )

        assertTrue(pet.matchesStoreQuery("CPA"))
        assertTrue(pet.matchesStoreQuery("网关"))
        assertTrue(pet.matchesStoreQuery("jieapi"))
        // id 片段、简介、仓库 owner 都不该命中。
        assertFalse(pet.matchesStoreQuery("cpa-gateway"))
        assertFalse(pet.matchesStoreQuery("CLIProxyAPI"))
        assertFalse(pet.matchesStoreQuery("wxichen"))
    }

    @Test
    fun nameMatchesAnyLanguageSpelling() {
        val pet = item(
            id = "demo.pet",
            author = "demo",
            name = LocalizedText(mapOf("default" to "Desktop Pet", "zh-CN" to "桌面宠物"))
        )

        assertTrue(pet.matchesStoreQuery("桌面宠物"))
        assertTrue(pet.matchesStoreQuery("desktop pet"))
    }

    @Test
    fun blankQueryFallsBackToFiltering() {
        assertNull(searchStoreItems(listOf(item(id = "demo.pet", author = "demo", title = "桌宠")), "   "))
    }

    private fun item(
        id: String,
        author: String,
        title: String = id,
        name: LocalizedText = LocalizedText.single(title),
        description: String = title,
        repository: String = "https://github.com/demo/plugins",
        tags: List<String> = emptyList(),
        official: Boolean = false
    ) = PluginStoreItem(
        plugin = PluginIndexPlugin(
            id = id,
            name = name,
            description = LocalizedText.single(description),
            author = author,
            repository = repository,
            tags = tags
        ),
        source = PluginIndexSource("official", "official", "https://example.test/index.json", false),
        installedVersion = null,
        updateAvailable = false,
        compatible = true,
        official = official
    )
}
