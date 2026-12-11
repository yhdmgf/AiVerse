package com.aiverse.feature.plugins.presentation

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.aiverse.core.ui.listBottomContentPadding
import com.aiverse.feature.plugins.data.index.PluginStoreRankSlot
import com.aiverse.feature.plugins.data.index.nextPluginStorePeriod
import com.aiverse.feature.plugins.domain.PluginManifestParser
import com.aiverse.feature.settings.presentation.component.LazyGroupItem
import com.aiverse.feature.settings.presentation.component.McpPill
import com.aiverse.feature.settings.presentation.component.ModelSearchField
import com.aiverse.feature.settings.presentation.component.SettingsDivider
import com.aiverse.feature.settings.presentation.component.SettingsEmptyState
import com.aiverse.feature.settings.presentation.component.SettingsGroup
import com.aiverse.feature.settings.presentation.component.SettingsGroupHeader
import com.aiverse.feature.settings.presentation.component.SettingsRow
import com.aiverse.feature.settings.presentation.component.openUrl
import compose.icons.FeatherIcons
import compose.icons.feathericons.Book
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.CloudOff
import compose.icons.feathericons.Github
import compose.icons.feathericons.Globe
import compose.icons.feathericons.Package
import compose.icons.feathericons.Server
import compose.icons.feathericons.ShoppingBag
import compose.icons.feathericons.Tag
import android.net.Uri
import android.provider.OpenableColumns
import com.aiverse.feature.plugins.domain.ManifestParseResult
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * 插件商店列表：按来源拉取索引，支持下拉刷新、搜索，点击进入独立详情页。
 *
 * 语言标签沿用基线 [currentLanguageTag]（跟随当前 Compose 配置），与设置页已安装列表
 * 保持同一口径，避免走 `Locale.getDefault()` 在切语言后刷新滞后、文案卡旧语言。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PluginStoreSection(
    onShowPreview: (PluginStorePreview) -> Unit,
    onOpenDetail: (PluginStoreItem) -> Unit,
    viewModel: PluginStoreViewModel = hiltViewModel()
) {
    val t = LocalUIDensityTokens.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val languageTag = currentLanguageTag()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // 「全部 / 热榜」切换：热榜按当天时段轮换，切到热榜时才开定时器。
    var trendingOnly by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(trendingOnly, viewModel, lifecycle) {
        if (trendingOnly) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    viewModel.onTrendingPeriodChanged()
                    val now = System.currentTimeMillis()
                    delay(nextPluginStorePeriod(now) - now)
                }
            }
        }
    }
    val visibleItems = remember(state.items, state.trendingEntries, trendingOnly) {
        if (trendingOnly) state.trendingItems else state.items
    }
    val trendingSlots = remember(trendingOnly, state.trendingEntries) {
        if (trendingOnly) {
            state.trendingEntries.mapNotNull { entry ->
                entry.slot?.let { entry.itemKey to it }
            }.toMap()
        } else {
            emptyMap()
        }
    }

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

    val filteredItems = remember(visibleItems, searchQuery, languageTag) {
        val query = searchQuery.trim().lowercase()
        if (query.isEmpty()) {
            visibleItems
        } else {
            visibleItems.filter { item ->
                item.plugin.name.resolve(languageTag).lowercase().contains(query) ||
                    item.plugin.id.lowercase().contains(query) ||
                    item.plugin.author.lowercase().contains(query) ||
                    item.plugin.description.resolve(languageTag).lowercase().contains(query)
            }
        }
    }
    // 安装/下载错误归属具体插件，只在该插件详情页展示；整页错误只处理索引错误。
    val indexError = state.error?.takeIf { it.pluginId == null }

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
            when {
                state.loading && state.items.isEmpty() -> item(key = "loading", contentType = "loading") {
                    Box(
                        modifier = Modifier.fillParentMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(t.scale(28)),
                            strokeWidth = t.scale(2)
                        )
                    }
                }
                indexError != null && state.items.isEmpty() -> item(key = "error", contentType = "empty") {
                    StoreErrorState(
                        error = indexError,
                        onRetry = viewModel::refresh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.xl, vertical = t.scale(48))
                    )
                }
                state.items.isEmpty() -> item(key = "empty", contentType = "empty") {
                    SettingsEmptyState(
                        icon = FeatherIcons.ShoppingBag,
                        title = stringResource(R.string.plugins_store_empty_title),
                        hint = stringResource(R.string.plugins_store_empty_hint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.xl, vertical = t.scale(48))
                    )
                }
                else -> {
                    item(key = "store-mode", contentType = "mode") {
                        Row(
                            modifier = Modifier.padding(bottom = Spacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            StoreModeChip(
                                text = stringResource(R.string.plugins_store_tag_all),
                                selected = !trendingOnly,
                                onClick = { trendingOnly = false }
                            )
                            StoreModeChip(
                                text = stringResource(R.string.plugins_store_tag_trending),
                                selected = trendingOnly,
                                onClick = { trendingOnly = true }
                            )
                        }
                    }
                    if (state.items.size >= 3) {
                        item(key = "search", contentType = "search") {
                            ModelSearchField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                placeholder = stringResource(R.string.plugins_search_placeholder),
                                modifier = Modifier.padding(bottom = Spacing.xs)
                            )
                        }
                    }
                    if (filteredItems.isEmpty()) {
                        item(key = "search-empty", contentType = "empty") {
                            when {
                                // 搜索无结果、或热榜里有候选只是被搜索词筛空：沿用搜不到的空态。
                                !trendingOnly || visibleItems.isNotEmpty() -> PluginSearchEmptyState()
                                state.trendingLoading -> Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = t.scale(32)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(t.scale(28)),
                                        strokeWidth = t.scale(2)
                                    )
                                }
                                else -> SettingsEmptyState(
                                    icon = FeatherIcons.ShoppingBag,
                                    title = stringResource(R.string.plugins_store_trending_empty_title),
                                    hint = stringResource(R.string.plugins_store_trending_empty_hint),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.xl, vertical = t.scale(48))
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = filteredItems,
                            key = { _, item -> "${item.source.id}:${item.plugin.id}" },
                            contentType = { _, _ -> "store-row" }
                        ) { _, item ->
                            LazyGroupItem {
                                StorePluginRow(
                                    item = item,
                                    rankSlot = trendingSlots[item.storeItemKey()],
                                    languageTag = languageTag,
                                    onClick = { onOpenDetail(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun pluginVersionText(version: String?): String =
    version?.let { "v$it" } ?: stringResource(R.string.plugins_store_version_latest)

/**
 * 商店列表与已安装列表同版式：图标 + 名称 + 描述；商店不需要开关，点击进入独立详情页。
 *
 * TODO: 原 AiCode 用固定黄色徽标（0xFFFFE082 / 0xFF5C4300）区分非官方插件；改为 AiVerse
 * 语义色 warningContainer / onWarningContainer，避免硬编码颜色。
 */
/**
 * 商店卡片右上角官方/非官方角标。
 * 官方插件显示蓝色「官方」标签，非官方显示警示色「非官方」标签。
 */
/** 「全部 / 热榜」切换 chip：选中态用主色容器，未选中用中性底色。 */
@Composable
private fun StoreModeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val t = LocalUIDensityTokens.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier
            .background(
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                shape = RoundedCornerShape(percent = 50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = t.scale(14), vertical = t.scale(6))
    )
}

/** 热榜徽标：趋势位用主色容器，推荐位用次色容器，与「官方」徽标同一版式。 */
@Composable
private fun RankBadge(
    text: String,
    background: androidx.compose.ui.graphics.Color,
    foreground: androidx.compose.ui.graphics.Color
) {
    McpPill(
        text = text,
        textColor = foreground,
        backgroundColor = background,
        modifier = Modifier.padding(start = Spacing.xs)
    )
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

@Composable
private fun StorePluginRow(
    item: PluginStoreItem,
    rankSlot: PluginStoreRankSlot?,
    languageTag: String,
    onClick: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(t.scale(40))
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(Radius.sm)
                    ),
                contentAlignment = Alignment.Center
            ) {
                PluginStoreIconContent(
                    logo = item.plugin.logo,
                    iconName = item.plugin.icon,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    iconSize = t.scale(22),
                    shape = RoundedCornerShape(Radius.sm)
                )
            }

            Spacer(modifier = Modifier.width(Spacing.md))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.plugin.name.resolve(languageTag),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    when (rankSlot) {
                        PluginStoreRankSlot.TREND -> RankBadge(
                            text = stringResource(R.string.plugins_store_badge_trend),
                            background = MaterialTheme.colorScheme.primaryContainer,
                            foreground = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        PluginStoreRankSlot.RECOMMENDATION -> RankBadge(
                            text = stringResource(R.string.plugins_store_badge_recommendation),
                            background = MaterialTheme.colorScheme.secondaryContainer,
                            foreground = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        null -> Unit
                    }
                }
                Spacer(modifier = Modifier.height(t.scale(6)))
                Text(
                    text = item.plugin.description.resolve(languageTag),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.width(Spacing.sm))

            // 官方/非官方徽标内联排在右箭头左侧，避免角标浮在右上角与箭头重叠。
            OfficialBadge(official = item.official)

            Spacer(modifier = Modifier.width(Spacing.sm))

            Icon(
                imageVector = FeatherIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.semanticColors.subtleText,
                modifier = Modifier.size(t.scale(18))
            )
        }
    }
}

/**
 * 商店详情页：头部卡片 + 信息分组 + 安装按钮。
 *
 * 字段来自 P3a 索引模型（`minAppVersion` / `tags` / `license` / `homepage` 等，已核对一致）。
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
    val context = LocalContext.current
    val languageTag = currentLanguageTag()
    val installing = state.installingPluginId == latest.plugin.id
    // 非官方插件先走阅读确认：官方插件保持一键安装。
    var showUnofficialGate by remember(latest.source.id, latest.plugin.id) { mutableStateOf(false) }

    // 进详情页就预解析，点安装时不用再等一次 GitHub 请求。
    LaunchedEffect(latest.plugin.id, latest.plugin.version, latest.updateAvailable) {
        viewModel.prefetch(latest)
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
                viewModel.install(latest)
            },
            onDismiss = { showUnofficialGate = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg)
            .padding(top = Spacing.md, bottom = Spacing.xl)
    ) {
        StoreHeaderCard(item = latest, languageTag = languageTag)

        SettingsGroupHeader(text = stringResource(R.string.plugins_section_info))
        SettingsGroup {
            SettingsRow(
                icon = FeatherIcons.Tag,
                title = stringResource(R.string.plugins_store_detail_version),
                trailing = { StoreInfoValue(pluginVersionText(latest.plugin.version)) }
            )
            if (latest.plugin.tags.isNotEmpty()) {
                SettingsDivider()
                SettingsRow(
                    icon = FeatherIcons.Package,
                    title = stringResource(R.string.plugins_store_detail_tags),
                    trailing = { StoreInfoValue(latest.plugin.tags.joinToString(" · ")) }
                )
            }
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Server,
                title = stringResource(R.string.plugins_store_detail_index_source),
                trailing = { StoreInfoValue(latest.source.name) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Github,
                title = stringResource(R.string.plugins_store_detail_source),
                onClick = { openUrl(context, latest.plugin.repository) }
            )
            latest.plugin.license?.let { license ->
                SettingsDivider()
                SettingsRow(
                    icon = FeatherIcons.Book,
                    title = stringResource(R.string.plugins_store_detail_license),
                    trailing = { StoreInfoValue(license) }
                )
            }
            latest.plugin.homepage?.let { homepage ->
                SettingsDivider()
                SettingsRow(
                    icon = FeatherIcons.Globe,
                    title = stringResource(R.string.plugins_store_detail_homepage),
                    onClick = { openUrl(context, homepage) }
                )
            }
        }

        Button(
            // 下载中按钮变「取消安装」：慢网/镜像卡住时能直接断开，不必杀进程。
            onClick = {
                when {
                    installing -> viewModel.cancelInstall()
                    latest.official -> viewModel.install(latest)
                    else -> showUnofficialGate = true
                }
            },
            enabled = installing || (latest.compatible &&
                (latest.installedVersion == null || latest.updateAvailable)),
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
                .padding(top = Spacing.lg)
                .height(t.scale(48))
        ) {
            // 与上游一致：进度以按钮底色的形式从左往右铺，文字始终居中，不再单独摆一根进度条。
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val filled = if (installing) state.installProgress / 100f else 0f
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
                        installing && state.installProgress > 0 ->
                            stringResource(R.string.plugins_store_download_progress, state.installProgress)
                        installing -> stringResource(R.string.plugins_store_resolving)
                        !latest.compatible -> latest.plugin.minAppVersion?.let { minimum ->
                            stringResource(R.string.plugins_store_requires_min_version, minimum)
                        } ?: stringResource(R.string.plugins_store_incompatible)
                        latest.installedVersion != null && !latest.updateAvailable ->
                            stringResource(R.string.plugins_store_installed)
                        latest.updateAvailable -> stringResource(R.string.plugins_store_update)
                        else -> stringResource(R.string.plugins_store_install)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = Spacing.lg)
                )
            }
        }
        val installError = state.error?.takeIf {
            it.pluginId == latest.plugin.id &&
                (it.code == PluginStoreErrorCode.DOWNLOAD_FAILED ||
                    it.code == PluginStoreErrorCode.NO_COMPATIBLE_RELEASE ||
                    it.code == PluginStoreErrorCode.PREVIEW_FAILED)
        }
        if (installError != null) {
            Text(
                text = storeErrorMessage(installError),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = Spacing.sm, start = Spacing.xs, end = Spacing.xs)
            )
        }
    }
}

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
                    Text(
                        text = item.plugin.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val description = item.plugin.description.resolve(languageTag)
                    if (description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = Spacing.xl)
                        )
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

/** 索引读取失败时的整页占位，与商店空态用同一套版式。 */
@Composable
private fun StoreErrorState(
    error: PluginStoreError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsEmptyState(
        icon = FeatherIcons.CloudOff,
        title = storeErrorMessage(error),
        hint = error.detail?.takeIf { it.isNotBlank() },
        actions = {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.plugins_store_retry))
            }
        },
        modifier = modifier
    )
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
