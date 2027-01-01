package com.aiverse.feature.plugins.presentation

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.aiverse.R
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.PluginStoreSkeleton
import com.aiverse.core.ui.SegmentedTabs
import com.aiverse.core.ui.listBottomContentPadding
import com.aiverse.feature.agent.presentation.component.MarkdownContent
import com.aiverse.feature.plugins.data.index.PluginReleaseNote
import com.aiverse.feature.plugins.data.index.PluginRepoStats
import com.aiverse.feature.plugins.data.index.PluginStoreRankSlot
import com.aiverse.feature.plugins.data.index.PluginTags
import com.aiverse.feature.plugins.data.index.nextPluginStorePeriod
import com.aiverse.feature.settings.presentation.component.LazyGroupItem
import com.aiverse.feature.settings.presentation.component.McpPill
import com.aiverse.feature.settings.presentation.component.ModelSearchField
import com.aiverse.feature.settings.presentation.component.SettingsDivider
import com.aiverse.feature.settings.presentation.component.SettingsEmptyState
import com.aiverse.feature.settings.presentation.component.SettingsGroup
import com.aiverse.feature.settings.presentation.component.SettingsGroupHeader
import com.aiverse.feature.settings.presentation.component.SettingsRow
import com.aiverse.feature.settings.presentation.component.settingsPageBackground
import com.aiverse.feature.settings.presentation.component.openUrl
import compose.icons.FeatherIcons
import compose.icons.feathericons.Book
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.CloudOff
import compose.icons.feathericons.Code
import compose.icons.feathericons.Download
import compose.icons.feathericons.Github
import compose.icons.feathericons.Globe
import compose.icons.feathericons.Package
import compose.icons.feathericons.Server
import compose.icons.feathericons.ShoppingBag
import compose.icons.feathericons.Star
import compose.icons.feathericons.Tag
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.aiverse.feature.git.presentation.refresh

/** 商店列表在分类标签之外的快捷筛选。 */
private enum class StoreListState { Loading, IndexError, Empty, SearchEmpty }

/**
 * 插件商店列表：搜索框置顶，其下是「全部 / 官方 / 可更新 / 热榜 + 分类标签」筛选行。
 *
 * 语言标签沿用基线 [currentLanguageTag]（跟随当前 Compose 配置），与设置页已安装列表
 * 保持同一口径，避免走 `Locale.getDefault()` 在切语言后刷新滞后、文案卡旧语言。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun PluginStoreSection(
    onShowPreview: (PluginStorePreview) -> Unit,
    onOpenDetail: (PluginStoreItem) -> Unit,
    listState: LazyListState,
    viewModel: PluginStoreViewModel = hiltViewModel()
) {
    val t = LocalUIDensityTokens.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val languageTag = currentLanguageTag()
    // 浏览态放在 ViewModel：详情页返回后要停在原来的分类/快捷筛选上，不能被重置成「全部」。
    val searchQuery by viewModel.browseQuery.collectAsStateWithLifecycle()
    val selectedTag by viewModel.browseTag.collectAsStateWithLifecycle()
    val selectedQuickFilter by viewModel.browseQuickFilter.collectAsStateWithLifecycle()

    LaunchedEffect(state.preview) {
        state.preview?.let { preview ->
            onShowPreview(preview)
            viewModel.consumePreview()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.refreshResult.collect { failed ->
            val message = if (failed > 0) {
                context.getString(R.string.plugins_store_refresh_done_failed, failed)
            } else {
                context.getString(R.string.plugins_store_refresh_done)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    // 只展示当前索引里真实存在的分类；选中项随索引变化自动失效。
    val availableTags = remember(state.items) {
        val present = state.items.flatMap { it.plugin.tags }.toSet()
        PluginTags.ORDER.filter { it in present }
    }
    LaunchedEffect(availableTags, selectedTag) {
        val activeTag = selectedTag
        if (activeTag != null && activeTag !in availableTags) viewModel.setBrowseTag(null)
    }

    // 热榜按当天时段轮换，切到热榜时才开定时器。
    val trendingSelected = selectedQuickFilter == StoreQuickFilter.TRENDING
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(trendingSelected, viewModel, lifecycle) {
        if (trendingSelected) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    viewModel.onTrendingPeriodChanged()
                    val now = System.currentTimeMillis()
                    delay(nextPluginStorePeriod(now) - now)
                }
            }
        }
    }
    val visibleItems = remember(state.items, state.trendingEntries, trendingSelected) {
        if (trendingSelected) state.trendingItems else state.items
    }
    val trendingRanks = remember(trendingSelected, state.trendingEntries) {
        if (trendingSelected) {
            state.trendingEntries.associateBy { it.itemKey }
        } else {
            emptyMap()
        }
    }
    val filteredItems = remember(
        state.items,
        visibleItems,
        searchQuery,
        selectedTag,
        selectedQuickFilter
    ) {
        filterAndSearchStoreItems(
            items = state.items,
            trendingItems = visibleItems,
            query = searchQuery,
            selectedTag = selectedTag,
            quickFilter = selectedQuickFilter
        )
    }
    // 安装/下载错误归属具体插件，只在该插件详情页展示；整页错误只处理索引错误。
    val indexError = state.error?.takeIf { it.pluginId == null }

    // 吸顶表头（搜索框 + 分类栏）的实际高度：没有可显示的行时，状态内容要在表头与底部悬浮栏
    // 之间的空白区域里居中，需要把它们从可居中区域里扣掉。
    var searchHeaderPx by remember { mutableIntStateOf(0) }
    var filterHeaderPx by remember { mutableIntStateOf(0) }
    val headerReserve = with(LocalDensity.current) { (searchHeaderPx + filterHeaderPx).toDp() }
    val storeState = when {
        state.loading && state.items.isEmpty() -> StoreListState.Loading
        indexError != null && state.items.isEmpty() -> StoreListState.IndexError
        state.items.isEmpty() -> StoreListState.Empty
        filteredItems.isEmpty() -> StoreListState.SearchEmpty
        else -> null
    }

    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = viewModel::refresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                // 商店页与已安装页共用同一个底部悬浮 Tab 栏，底部留白取「常规列表留白」与
                // 「Tab 栏完整预留高度」的较大值，避免最后一项被 Tab 栏 / 渐变遮罩压住。
                bottom = maxOf(listBottomContentPadding(), t.pluginTabBarReserve)
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            // 搜索框与分类栏在首次加载期间就显示：用户可以提前输入关键词，页面结构也不会在加载
            // 完成后突然上跳。
            stickyHeader(key = "search", contentType = "search") {
                ModelSearchField(
                    query = searchQuery,
                    onQueryChange = { viewModel.setBrowseQuery(it) },
                    placeholder = stringResource(R.string.plugins_search_placeholder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(settingsPageBackground())
                        .onSizeChanged { searchHeaderPx = it.height }
                        .padding(bottom = Spacing.xs)
                )
            }
            stickyHeader(key = "tags", contentType = "tags") {
                PluginFilterRow(
                    tags = availableTags,
                    selectedTag = selectedTag,
                    selectedQuickFilter = selectedQuickFilter,
                    onSelectAll = {
                        viewModel.setBrowseTag(null)
                        viewModel.setBrowseQuickFilter(null)
                    },
                    onSelectQuickFilter = { filter ->
                        // 筛选行是单选：再点已选中的胶囊保持选中，不清回「全部」——清除统一走「全部」。
                        viewModel.setBrowseQuickFilter(filter)
                        viewModel.setBrowseTag(null)
                    },
                    onSelectTag = { tag ->
                        viewModel.setBrowseTag(tag)
                        viewModel.setBrowseQuickFilter(null)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(settingsPageBackground())
                        .onSizeChanged { filterHeaderPx = it.height }
                        .padding(bottom = Spacing.xs)
                )
            }
            if (state.usingCachedIndex) {
                item(key = "index-cache-fallback", contentType = "hint") {
                    Text(
                        text = stringResource(R.string.plugins_store_index_cache_fallback),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.semanticColors.subtleText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                    )
                }
            }
            if (storeState == null) {
                itemsIndexed(
                    items = filteredItems,
                    key = { _, item -> "${item.source.id}:${item.plugin.id}" },
                    contentType = { _, _ -> "store-row" }
                ) { _, item ->
                    LazyGroupItem {
                        StorePluginRow(
                            item = item,
                            rankEntry = trendingRanks[item.storeItemKey()],
                            languageTag = languageTag,
                            onClick = { onOpenDetail(item) }
                        )
                    }
                }
            }
        }
        // 没有可显示的行时，状态内容叠在列表之上、在表头与底部悬浮栏之间的空白区域居中，
        // 不作为列表项排在表头正下方。
        when (storeState) {
            StoreListState.Loading -> PluginListStateContainer(top = headerReserve, bottom = t.pluginTabBarReserve) {
                // 首次加载用与真实行同构的骨架屏占位，比居中转圈更能预示即将出现的内容。
                PluginStoreSkeleton(rows = 9, modifier = Modifier.fillMaxSize(), fillHeight = true)
            }
            StoreListState.IndexError -> indexError?.let { error ->
                PluginListStateContainer(top = headerReserve, bottom = t.pluginTabBarReserve) {
                    // 索引加载失败不放单独的重试按钮，下拉刷新即可重试。
                    SettingsEmptyState(
                        icon = FeatherIcons.CloudOff,
                        title = storeErrorTitle(error),
                        hint = storeErrorHint(error) ?: error.detail,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.xl)
                    )
                }
            }
            StoreListState.Empty -> PluginListStateContainer(top = headerReserve, bottom = t.pluginTabBarReserve) {
                SettingsEmptyState(
                    icon = FeatherIcons.ShoppingBag,
                    title = stringResource(R.string.plugins_store_empty_title),
                    hint = stringResource(R.string.plugins_store_empty_hint),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.xl)
                )
            }
            StoreListState.SearchEmpty -> PluginListStateContainer(top = headerReserve, bottom = t.pluginTabBarReserve) {
                when {
                    // 搜索无结果、或热榜里有候选只是被搜索词筛空：沿用搜不到的空态。
                    !trendingSelected || visibleItems.isNotEmpty() -> PluginSearchEmptyState()
                    state.trendingLoading -> CircularProgressIndicator(
                        modifier = Modifier.size(t.scale(28)),
                        strokeWidth = t.scale(2)
                    )
                    else -> SettingsEmptyState(
                        icon = FeatherIcons.ShoppingBag,
                        title = stringResource(R.string.plugins_store_trending_empty_title),
                        hint = stringResource(R.string.plugins_store_trending_empty_hint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.xl)
                    )
                }
            }
            null -> Unit
        }
    }
}

@Composable
internal fun pluginVersionText(version: String?): String =
    version?.let { "v$it" } ?: stringResource(R.string.plugins_store_version_latest)

/** 已安装且商店有新版本时的版本变化提示；无更新时返回 null。 */
@Composable
internal fun PluginStoreItem.updateVersionTransition(): String? =
    if (updateAvailable && installedVersion != null) {
        stringResource(
            R.string.plugins_update_version_transition,
            installedVersion.orEmpty(),
            plugin.version.orEmpty()
        )
    } else {
        null
    }

/** 商店筛选行：固定顺序展示「全部 / 官方 / 可更新 / 热榜」与当前索引存在的分类标签。 */
@Composable
private fun PluginFilterRow(
    tags: List<String>,
    selectedTag: String?,
    selectedQuickFilter: StoreQuickFilter?,
    onSelectAll: () -> Unit,
    onSelectQuickFilter: (StoreQuickFilter) -> Unit,
    onSelectTag: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        item(key = "all") {
            StoreFilterChip(
                text = stringResource(R.string.plugins_store_tag_all),
                selected = selectedTag == null && selectedQuickFilter == null,
                onClick = onSelectAll
            )
        }
        item(key = "official") {
            StoreFilterChip(
                text = stringResource(R.string.plugins_store_tag_official),
                selected = selectedQuickFilter == StoreQuickFilter.OFFICIAL,
                onClick = { onSelectQuickFilter(StoreQuickFilter.OFFICIAL) }
            )
        }
        item(key = "updatable") {
            StoreFilterChip(
                text = stringResource(R.string.plugins_store_tag_updatable),
                selected = selectedQuickFilter == StoreQuickFilter.UPDATABLE,
                onClick = { onSelectQuickFilter(StoreQuickFilter.UPDATABLE) }
            )
        }
        item(key = "trending") {
            StoreFilterChip(
                text = stringResource(R.string.plugins_store_tag_trending),
                selected = selectedQuickFilter == StoreQuickFilter.TRENDING,
                onClick = { onSelectQuickFilter(StoreQuickFilter.TRENDING) }
            )
        }
        items(tags, key = { it }) { tag ->
            StoreFilterChip(
                text = pluginTagLabel(tag),
                selected = selectedQuickFilter == null && selectedTag == tag,
                onClick = { onSelectTag(tag) }
            )
        }
    }
}

/**
 * 筛选胶囊：整颗正圆头（percent 50），点按的水波纹也裁在圆角里。
 *
 * 不用 [Surface] + `clickable`：那个组合里 ripple 长在 Surface 的裁剪之外，按下去会露出
 * 一块方形阴影；这里自己 clip + background + clickable，胶囊内外都是圆的。
 */
@Composable
private fun StoreFilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.semanticColors.capsuleSurface
                },
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1
        )
    }
}

/** 分类标签的展示文案：索引里存的是英文契约值（`provider` 等）。 */
@Composable
private fun pluginTagLabel(tag: String): String = when (tag) {
    PluginTags.PROVIDER -> stringResource(R.string.plugins_store_tag_provider)
    PluginTags.TOOL -> stringResource(R.string.plugins_store_tag_tool)
    PluginTags.SKILL -> stringResource(R.string.plugins_store_tag_skill)
    PluginTags.AGENT -> stringResource(R.string.plugins_store_tag_agent)
    PluginTags.MCP -> stringResource(R.string.plugins_store_tag_mcp)
    PluginTags.UI -> stringResource(R.string.plugins_store_tag_ui)
    PluginTags.INTEGRATION -> stringResource(R.string.plugins_store_tag_integration)
    PluginTags.OTHER -> stringResource(R.string.plugins_store_tag_other)
    else -> tag
}

@Composable
private fun pluginTagText(tags: List<String>): String {
    val labels = mutableListOf<String>()
    for (tag in tags) labels += pluginTagLabel(tag)
    return labels.joinToString(" · ")
}

/** 热榜名次勋章：统一 `#名次` 编号；前 10 名按趋势位 / 推荐位着色，其余用中性色。 */
@Composable
private fun TrendRankMedal(entry: PluginStoreTrendingEntry, modifier: Modifier = Modifier) {
    val container: Color
    val content: Color
    when (entry.slot) {
        PluginStoreRankSlot.RECOMMENDATION -> {
            container = MaterialTheme.colorScheme.tertiaryContainer
            content = MaterialTheme.colorScheme.onTertiaryContainer
        }
        PluginStoreRankSlot.TREND -> {
            container = MaterialTheme.colorScheme.primaryContainer
            content = MaterialTheme.colorScheme.onPrimaryContainer
        }
        null -> {
            container = MaterialTheme.semanticColors.capsuleSurface
            content = MaterialTheme.colorScheme.onSurfaceVariant
        }
    }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 24.dp)
            .background(container, RoundedCornerShape(Radius.pill))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "#${entry.rank}",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = content,
            maxLines = 1
        )
    }
}

@Composable
private fun OfficialBadge(official: Boolean) {
    McpPill(
        text = stringResource(
            if (official) R.string.plugins_store_badge_official
            else R.string.plugins_store_badge_unofficial
        ),
        textColor = if (official) {
            MaterialTheme.semanticColors.onInfoContainer
        } else {
            MaterialTheme.semanticColors.onWarningContainer
        },
        backgroundColor = if (official) {
            MaterialTheme.semanticColors.infoContainer
        } else {
            MaterialTheme.semanticColors.warningContainer
        }
    )
}

/**
 * 商店列表行：左侧图标，右侧「名称 / 作者 + 当前版本 / 简介」三行；点击进入详情页。
 *
 * 行高按「图标 44dp + 三行文字」定，一屏大约 5 行，比早期的两行紧凑版更易扫读。
 */
@Composable
private fun StorePluginRow(
    item: PluginStoreItem,
    rankEntry: PluginStoreTrendingEntry?,
    languageTag: String,
    onClick: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    val versionTransition = item.updateVersionTransition()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = t.scale(12)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(t.scale(44))
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(Radius.mdLarge)
                ),
            contentAlignment = Alignment.Center
        ) {
            PluginStoreIconContent(
                pluginId = item.plugin.id,
                logo = item.plugin.logo,
                iconName = item.plugin.icon,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                iconSize = t.scale(24),
                shape = RoundedCornerShape(Radius.mdLarge)
            )
        }

        Spacer(modifier = Modifier.width(Spacing.md))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.plugin.name.resolve(languageTag),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(t.scale(3)))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rankEntry?.let { entry ->
                    TrendRankMedal(entry = entry)
                    Spacer(modifier = Modifier.width(Spacing.xs))
                }
                McpPill(
                    text = item.plugin.author,
                    textColor = if (item.official) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.semanticColors.onWarningContainer
                    },
                    backgroundColor = if (item.official) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.semanticColors.warningContainer
                    },
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(t.scale(6)))
                Text(
                    text = if (versionTransition != null) "· $versionTransition"
                    else "· ${pluginVersionText(item.plugin.version)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (versionTransition != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.semanticColors.subtleText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(t.scale(3)))
            Text(
                text = item.plugin.description.resolve(languageTag),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.semanticColors.subtleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.width(Spacing.sm))

        Icon(
            imageVector = FeatherIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.semanticColors.subtleText,
            modifier = Modifier.size(t.scale(18))
        )
    }
}

/**
 * 商店详情页：头部卡片 + 指标卡（安装量 / 星标 / 最低接口版本）+「介绍 / 更新日志」分段页签
 * + 安装按钮。
 */
@Composable
internal fun PluginStoreDetailSection(
    item: PluginStoreItem,
    onShowPreview: (PluginStorePreview) -> Unit,
    viewModel: PluginStoreViewModel = hiltViewModel()
) {
    val t = LocalUIDensityTokens.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val latest = state.items.firstOrNull {
        it.source.id == item.source.id && it.plugin.id == item.plugin.id
    } ?: item
    val languageTag = currentLanguageTag()
    val installing = state.installingPluginId == latest.plugin.id
    // 非官方插件先走阅读确认：官方插件保持一键安装。
    var showUnofficialGate by remember(latest.source.id, latest.plugin.id) { mutableStateOf(false) }
    var selectedTab by rememberSaveable(latest.source.id, latest.plugin.id) { mutableIntStateOf(0) }
    val repoStatsState = state.repoStatsByItemKey[latest.storeItemKey()]
    val installError = state.error?.takeIf {
        it.pluginId == latest.plugin.id &&
            (it.code == PluginStoreErrorCode.DOWNLOAD_FAILED ||
                it.code == PluginStoreErrorCode.NO_COMPATIBLE_RELEASE ||
                it.code == PluginStoreErrorCode.PREVIEW_FAILED)
    }

    // 进详情页就预解析，点安装时不用再等一次 GitHub 请求。
    LaunchedEffect(latest.plugin.id, latest.plugin.version, latest.updateAvailable) {
        viewModel.prefetch(latest)
    }
    // 指标与更新日志按需拉取一次；一小时内重复进出详情页不重复请求。
    LaunchedEffect(latest.source.id, latest.plugin.id) {
        viewModel.loadRepoStats(latest)
    }

    LaunchedEffect(state.preview) {
        // 预览是全局单槽状态；只弹出当前插件的预览，避免 A 的安装结果覆盖到 B 的详情页。
        val preview = state.preview?.takeIf { it.preview.manifest.id == latest.plugin.id }
            ?: return@LaunchedEffect
        onShowPreview(preview)
        viewModel.consumePreview()
    }

    if (showUnofficialGate) {
        UnofficialPluginInstallSheet(
            item = latest,
            languageTag = languageTag,
            installing = installing,
            trailingLabel = when {
                latest.installedVersion != null && latest.updateAvailable ->
                    stringResource(R.string.plugins_store_update)
                else -> null
            },
            onConfirm = {
                showUnofficialGate = false
                viewModel.markUnofficialInstallConfirmed(latest.plugin.id)
                viewModel.install(latest)
            },
            onDismiss = { showUnofficialGate = false }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
                // 底部给常驻安装条留出高度，滚到底时内容不会被按钮压住。
                .padding(top = Spacing.md, bottom = t.scale(104))
        ) {
            StoreHeaderCard(item = latest, languageTag = languageTag)

            Spacer(modifier = Modifier.height(Spacing.sm))
            StoreMetricsCard(item = latest, statsState = repoStatsState)

            Spacer(modifier = Modifier.height(Spacing.md))
            SegmentedTabs(
                selected = selectedTab,
                labels = listOf(
                    stringResource(R.string.plugins_store_tab_overview),
                    stringResource(R.string.plugins_store_tab_changelog)
                ),
                onSelect = { selectedTab = it }
            )
            Spacer(modifier = Modifier.height(Spacing.sm))

            if (selectedTab == 0) {
                StoreOverviewContent(item = latest, languageTag = languageTag)
            } else {
                StoreChangelogContent(
                    state = repoStatsState,
                    onRetry = { viewModel.loadRepoStats(latest, forceRefresh = true) }
                )
            }
        }

        // 安装按钮固定贴底（与官方版一致），不随内容滚走。
        StoreInstallBar(
            item = latest,
            installing = installing,
            progress = state.installProgress,
            error = installError,
            onInstall = {
                if (latest.official ||
                    viewModel.canSkipUnofficialInstallConfirm(latest.plugin.id)
                ) {
                    viewModel.install(latest)
                } else {
                    showUnofficialGate = true
                }
            },
            onCancel = viewModel::cancelInstall,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/** 详情页常驻底部安装条：错误提示 + 安装按钮（下载中以按钮底色铺进度）。 */
@Composable
private fun StoreInstallBar(
    item: PluginStoreItem,
    installing: Boolean,
    progress: Int,
    error: PluginStoreError?,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalUIDensityTokens.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = settingsPageBackground()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            if (error != null) {
                Text(
                    text = storeErrorMessage(error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Button(
                // 下载中按钮变「取消安装」：慢网/镜像卡住时能直接断开，不必杀进程。
                onClick = if (installing) onCancel else onInstall,
                enabled = installing || (item.compatible &&
                    (item.installedVersion == null || item.updateAvailable)),
                colors = if (installing) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        disabledContentColor = MaterialTheme.colorScheme.primary
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(t.scale(48))
            ) {
                // 进度以按钮底色的形式从左往右铺，文字始终居中，不单独摆进度条。
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val filled = if (installing) progress / 100f else 0f
                    if (filled > 0f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .fillMaxWidth(filled.coerceIn(0f, 1f))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                        )
                    }
                    Text(
                        text = when {
                            installing && progress > 0 ->
                                stringResource(R.string.plugins_store_download_progress, progress)
                            installing -> stringResource(R.string.plugins_store_resolving)
                            !item.compatible -> item.plugin.minAppVersion?.let { minimum ->
                                stringResource(R.string.plugins_store_requires_min_version, minimum)
                            } ?: stringResource(R.string.plugins_store_incompatible)
                            item.installedVersion != null && !item.updateAvailable ->
                                stringResource(R.string.plugins_store_installed)
                            item.updateAvailable -> stringResource(R.string.plugins_store_update)
                            else -> stringResource(R.string.plugins_store_install)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = Spacing.lg)
                    )
                }
            }
        }
    }
}

/** 详情页顶部指标：安装量、星标与最低接口版本；仓库信息拉取期间只给占位与转圈。 */
@Composable
private fun StoreMetricsCard(item: PluginStoreItem, statsState: PluginRepoStatsUiState?) {
    val t = LocalUIDensityTokens.current
    val stats = statsState?.stats
    val loading = statsState == null || (statsState.loading && stats == null)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Radius.lg),
        color = MaterialTheme.semanticColors.cardSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StoreMetricCell(
                icon = FeatherIcons.Download,
                value = stats?.downloads?.let(::formatPluginCount),
                label = stringResource(R.string.plugins_store_metric_downloads),
                loading = loading
            )
            StoreMetricDivider()
            StoreMetricCell(
                icon = FeatherIcons.Star,
                value = stats?.stars?.toLong()?.let(::formatPluginCount),
                label = stringResource(R.string.plugins_store_metric_stars),
                loading = loading
            )
            StoreMetricDivider()
            StoreMetricCell(
                icon = FeatherIcons.Code,
                value = item.plugin.minPluginApiVersion?.let { "≥ $it" },
                label = stringResource(R.string.plugins_store_metric_plugin_api),
                loading = false
            )
        }
    }
}

@Composable
private fun RowScope.StoreMetricCell(
    icon: ImageVector,
    value: String?,
    label: String,
    loading: Boolean
) {
    val t = LocalUIDensityTokens.current
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (loading) {
            Box(modifier = Modifier.height(t.scale(18)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(t.scale(14)),
                    strokeWidth = 1.5.dp
                )
            }
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(t.scale(18))
            )
        }
        Spacer(modifier = Modifier.height(Spacing.xs))
        Text(
            text = value ?: "—",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun StoreMetricDivider() {
    VerticalDivider(
        modifier = Modifier.height(36.dp),
        color = MaterialTheme.semanticColors.subtleBorder
    )
}

/** 「介绍」页签：完整简介 + 分类/许可证/主页/索引来源/源码仓库。 */
@Composable
private fun StoreOverviewContent(item: PluginStoreItem, languageTag: String) {
    val context = LocalContext.current
    SettingsGroupHeader(text = stringResource(R.string.plugins_section_summary))
    SettingsGroup {
        Text(
            text = item.plugin.description.resolve(languageTag),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg)
        )
    }

    SettingsGroupHeader(text = stringResource(R.string.plugins_section_info))
    SettingsGroup {
        val tags = item.plugin.tags
        val license = item.plugin.license
        val homepage = item.plugin.homepage
        if (tags.isNotEmpty()) {
            SettingsRow(
                icon = FeatherIcons.Package,
                title = stringResource(R.string.plugins_store_detail_tags),
                trailing = { StoreInfoValue(pluginTagText(tags)) }
            )
        }
        if (license != null) {
            if (tags.isNotEmpty()) SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Book,
                title = stringResource(R.string.plugins_store_detail_license),
                trailing = { StoreInfoValue(license) }
            )
        }
        if (homepage != null) {
            if (tags.isNotEmpty() || license != null) SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Globe,
                title = stringResource(R.string.plugins_store_detail_homepage),
                onClick = { openUrl(context, homepage) }
            )
        }
        if (tags.isNotEmpty() || license != null || homepage != null) SettingsDivider()
        SettingsRow(
            icon = FeatherIcons.Server,
            title = stringResource(R.string.plugins_store_detail_index_source),
            trailing = { StoreInfoValue(item.source.name) }
        )
        SettingsDivider()
        SettingsRow(
            icon = FeatherIcons.Github,
            title = stringResource(R.string.plugins_store_detail_source),
            onClick = { openUrl(context, item.plugin.repository) }
        )
    }
}

/** 「更新日志」页签：加载 / 失败重试 / 空态 / Release 卡片列表。 */
@Composable
private fun StoreChangelogContent(state: PluginRepoStatsUiState?, onRetry: () -> Unit) {
    val t = LocalUIDensityTokens.current
    val stats = state?.stats
    val releases = stats?.releases.orEmpty()
    when {
        state == null || (state.loading && stats == null) -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = t.scale(48)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(t.scale(24)),
                    strokeWidth = t.scale(2)
                )
            }
        }
        releases.isEmpty() && state?.failed == true -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = t.scale(40)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.plugins_store_changelog_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.plugins_store_retry))
                }
            }
        }
        releases.isEmpty() -> {
            // 空日志有两种来源：该插件确实没有带资产的 Release，或这次只拿到了榜单兜底
            // （星标/安装量补上了、日志补不出来）。后者要给一个手动重试，否则只能干等缓存过期。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = t.scale(40)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text(
                    text = stringResource(R.string.plugins_store_changelog_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state?.loading != true) {
                    TextButton(onClick = onRetry) {
                        Text(stringResource(R.string.plugins_store_retry))
                    }
                }
            }
        }
        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                releases.forEach { release ->
                    PluginReleaseCard(release)
                }
                // 和官方一致：缓存的更新日志在列表末尾标一行，标明这不是刚拉到的。
                if (stats?.stale == true) {
                    Text(
                        text = stringResource(R.string.plugins_store_changelog_cached),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.semanticColors.subtleText,
                        modifier = Modifier.padding(start = Spacing.xs)
                    )
                }
            }
        }
    }
}

/** 一条 Release：标签胶囊 + 预发布标记 + 日期 + 标题 + Markdown 正文。 */
@Composable
private fun PluginReleaseCard(release: PluginReleaseNote) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Radius.lg),
        color = MaterialTheme.semanticColors.cardSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                McpPill(
                    text = release.tag.ifBlank { "—" },
                    textColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    backgroundColor = MaterialTheme.colorScheme.secondaryContainer
                )
                if (release.prerelease) {
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    McpPill(
                        text = stringResource(R.string.plugins_store_changelog_prerelease),
                        textColor = MaterialTheme.semanticColors.onWarningContainer,
                        backgroundColor = MaterialTheme.semanticColors.warningContainer
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                releaseDateText(release.publishedAt)?.let { date ->
                    Text(
                        text = date,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.semanticColors.subtleText
                    )
                }
            }
            release.title?.takeIf { it.isNotBlank() && it != release.tag }?.let { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (release.body.isNotBlank()) {
                MarkdownContent(
                    text = release.body,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                    compact = true
                )
            }
        }
    }
}

private fun releaseDateText(value: String?): String? = value?.let {
    runCatching { java.time.OffsetDateTime.parse(it).toLocalDate().toString() }.getOrNull()
}

private fun formatPluginCount(value: Long): String = when {
    value >= 1_000_000L -> formatCountUnit(value, 1_000_000.0, "M")
    value >= 1_000L -> formatCountUnit(value, 1_000.0, "k")
    else -> value.toString()
}

private fun formatCountUnit(value: Long, divisor: Double, unit: String): String =
    "%.1f".format(value / divisor).removeSuffix(".0") + unit

/**
 * 详情页头部卡片：图标 + 名称 + 作者 + 描述。
 *
 * TODO: 圆角沿用 AiVerse [Radius.lg]（= 原 14.dp），表面用语义色 cardSurface；
 * AiVerse 磨砂玻璃卡片（glassOr）待统一风格时再对齐。
 */
@Composable
private fun StoreHeaderCard(item: PluginStoreItem, languageTag: String) {
    val t = LocalUIDensityTokens.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Radius.lg),
        color = MaterialTheme.semanticColors.cardSurface
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(t.scale(48))
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(Radius.mdLarge)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    PluginStoreIconContent(
                        pluginId = item.plugin.id,
                        logo = item.plugin.logo,
                        iconName = item.plugin.icon,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconSize = t.scale(26),
                        shape = RoundedCornerShape(Radius.mdLarge)
                    )
                }
                Spacer(modifier = Modifier.width(Spacing.lg))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.plugin.name.resolve(languageTag),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    // 开发者与版本号两栏：上面是值，下面一行是标签；简介只在下方「简介」分组里出现一次。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = t.scale(2), end = t.scale(72)),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.plugin.author,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.plugins_store_developer_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = item.updateVersionTransition() ?: pluginVersionText(item.plugin.version),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = stringResource(R.string.plugins_store_version_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Spacing.sm)
            ) {
                OfficialBadge(official = item.official)
            }
        }
    }
}

@Composable
private fun StoreInfoValue(text: String) {
    val t = LocalUIDensityTokens.current
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.semanticColors.subtleText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = t.scale(190))
    )
}

/** 列表页的索引错误标题：网络错误只说现象，原因放到 [storeErrorHint]。 */
@Composable
internal fun storeErrorTitle(error: PluginStoreError): String = when (error.code) {
    PluginStoreErrorCode.NETWORK -> stringResource(R.string.plugins_store_error_network_title)
    else -> storeErrorMessage(error)
}

/** 列表页索引错误的补充提示；只有网络错误需要提示用户排查方向。 */
@Composable
internal fun storeErrorHint(error: PluginStoreError): String? = when (error.code) {
    PluginStoreErrorCode.NETWORK -> stringResource(R.string.plugins_store_error_network_hint)
    else -> null
}

@Composable
private fun storeErrorMessage(error: PluginStoreError): String = when (error.code) {
    PluginStoreErrorCode.NETWORK -> stringResource(R.string.plugins_store_error_network)
    PluginStoreErrorCode.INVALID_INDEX -> stringResource(R.string.plugins_store_error_invalid)
    PluginStoreErrorCode.NO_COMPATIBLE_RELEASE -> stringResource(R.string.plugins_store_error_poor_network)
    PluginStoreErrorCode.DOWNLOAD_FAILED -> stringResource(R.string.plugins_store_error_poor_network)
    PluginStoreErrorCode.PREVIEW_FAILED -> error.pluginError?.let { pluginErrorMessage(it) }
        ?: stringResource(R.string.plugins_store_error_preview)
}
