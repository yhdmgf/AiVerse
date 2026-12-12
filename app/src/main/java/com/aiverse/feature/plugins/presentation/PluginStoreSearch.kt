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

/** 有搜索词时搜整个商店，不受分类与快捷筛选限制；空查询返回 null，调用方继续按筛选条件走。 */
internal fun searchStoreItems(items: List<PluginStoreItem>, query: String): List<PluginStoreItem>? {
    if (query.isBlank()) return null
    return items.filter { it.matchesStoreQuery(query) }
}
