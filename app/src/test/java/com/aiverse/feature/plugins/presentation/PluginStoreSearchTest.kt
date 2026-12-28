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
    fun searchRespectsSelectedQuickFilterAndCategoryTag() {
        val items = listOf(
            item(id = "raccoon.pet", author = "raccoon", title = "桌宠", official = true, updateAvailable = true),
            item(id = "raccoon.paint", author = "raccoon", title = "画板", tags = listOf("ui"), updateAvailable = false),
            item(id = "other.pet", author = "other", title = "别的桌宠", official = true, updateAvailable = true)
        )

        // 「全部」：作者名命中即可，不限官方、可更新或分类。
        assertEquals(
            listOf("raccoon.pet", "raccoon.paint"),
            filterAndSearchStoreItems(items, emptyList(), "raccoon", null, null).map { it.plugin.id }
        )
        // 「官方」「可更新」「分类」都必须先圈定范围，再在范围内搜索。
        assertEquals(
            listOf("raccoon.pet"),
            filterAndSearchStoreItems(items, emptyList(), "raccoon", null, StoreQuickFilter.OFFICIAL)
                .map { it.plugin.id }
        )
        assertEquals(
            listOf("raccoon.pet"),
            filterAndSearchStoreItems(items, emptyList(), "raccoon", null, StoreQuickFilter.UPDATABLE)
                .map { it.plugin.id }
        )
        assertEquals(
            listOf("raccoon.paint"),
            filterAndSearchStoreItems(items, emptyList(), "raccoon", "ui", null).map { it.plugin.id }
        )
    }

    @Test
    fun trendingSearchOnlyReturnsItemsInsideTrendingScope() {
        val inTrending = item(id = "raccoon.pet", author = "raccoon", title = "桌宠")
        val onlyInStore = item(id = "raccoon.paint", author = "raccoon", title = "画板")
        val items = listOf(inTrending, onlyInStore)

        assertEquals(
            listOf("raccoon.pet"),
            filterAndSearchStoreItems(
                items = items,
                trendingItems = listOf(inTrending),
                query = "raccoon",
                selectedTag = null,
                quickFilter = StoreQuickFilter.TRENDING
            ).map { it.plugin.id }
        )
    }

    @Test
    fun changingSearchQueryKeepsActiveFilter() {
        val items = listOf(
            item(id = "raccoon.pet", author = "raccoon", title = "桌宠", official = false, updateAvailable = true),
            item(id = "raccoon.paint", author = "raccoon", title = "画板", official = false, updateAvailable = false)
        )

        // 空查询仍按「可更新」筛选。
        assertEquals(
            listOf("raccoon.pet"),
            filterAndSearchStoreItems(items, emptyList(), "", null, StoreQuickFilter.UPDATABLE)
                .map { it.plugin.id }
        )
        // 输入作者名后仍只在「可更新」范围内匹配。
        assertEquals(
            listOf("raccoon.pet"),
            filterAndSearchStoreItems(items, emptyList(), "raccoon", null, StoreQuickFilter.UPDATABLE)
                .map { it.plugin.id }
        )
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
        official: Boolean = false,
        updateAvailable: Boolean = false,
        compatible: Boolean = true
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
        updateAvailable = updateAvailable,
        compatible = compatible,
        official = official
    )
}
