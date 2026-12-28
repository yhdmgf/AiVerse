package com.aiverse.feature.plugins.presentation

/**
 * 商店搜索只认两项：插件名称（任意语言写法）与作者名。
 *
 * 不匹配 id、描述、仓库地址等其余字段——`cpa-gateway` 这样的 id 片段、简介里的一个词
 * 都不该把插件带出来，否则搜作者名时会混进一堆无关结果。
 */
internal fun PluginStoreItem.matchesStoreQuery(query: String): Boolean {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return false
    return plugin.author.lowercase().contains(needle) ||
        plugin.name.values.values.any { it.lowercase().contains(needle) }
}

/** 有搜索词时按当前筛选范围搜索；空查询返回 null，调用方继续按筛选条件走。 */
internal fun searchStoreItems(items: List<PluginStoreItem>, query: String): List<PluginStoreItem>? {
    if (query.isBlank()) return null
    return items.filter { it.matchesStoreQuery(query) }
}

/**
 * 商店列表的完整过滤链路：先按当前快捷筛选 / 分类标签圈定范围，再在这个范围内应用搜索词。
 *
 * 「全部」传 [quickFilter] 与 [selectedTag] 都为 null；「热榜」直接用榜单条目
 * [trendingItems] 作为范围。搜索词不再绕过已选筛选，切标签时结果始终与高亮胶囊一致。
 */
internal fun filterAndSearchStoreItems(
    items: List<PluginStoreItem>,
    trendingItems: List<PluginStoreItem>,
    query: String,
    selectedTag: String?,
    quickFilter: StoreQuickFilter?
): List<PluginStoreItem> {
    val scoped = when (quickFilter) {
        StoreQuickFilter.TRENDING -> trendingItems
        StoreQuickFilter.OFFICIAL -> items.filter { it.official }
        StoreQuickFilter.UPDATABLE -> items.filter { it.updateAvailable && it.compatible }
        null -> if (selectedTag != null) {
            items.filter { selectedTag in it.plugin.tags }
        } else {
            items
        }
    }
    return searchStoreItems(scoped, query) ?: scoped
}
