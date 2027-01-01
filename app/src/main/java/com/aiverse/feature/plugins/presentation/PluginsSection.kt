package com.aiverse.feature.plugins.presentation

import com.aiverse.feature.plugins.runtime.PluginDependencyUiState

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiverse.core.ui.Motion
import com.aiverse.core.ui.motionTween
import com.aiverse.R
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AppMenuItem
import com.aiverse.core.ui.AppSwitch
import com.aiverse.core.ui.FloatingTabBar
import com.aiverse.core.ui.FloatingTabItem
import com.aiverse.core.ui.ListSelectionState
import com.aiverse.core.ui.SelectionActionBar
import com.aiverse.core.ui.SelectionActionButton
import com.aiverse.core.ui.rememberListSelectionState
import com.aiverse.core.ui.selectionListBottomContentPadding
import com.aiverse.core.ui.SwipeToDeleteRow
import com.aiverse.feature.plugins.data.SOURCE_DEVELOPMENT
import com.aiverse.feature.plugins.domain.BuiltinCapability
import com.aiverse.feature.plugins.domain.InstalledPlugin
import com.aiverse.feature.plugins.domain.newmodel.PluginMcpServer
// P3c / P3d 相关类型（PluginStoreSection/PluginStoreViewModel/PluginStoreItem/PluginStorePreview/
// PluginWebBridge/PluginWebViewFactory/PluginWebViewCache/PluginWebBridgeInstaller/PluginWebPanelScreen）
// 与 DevPluginsPage 均已由并行子代理落地到本包，同包直接引用，无需 import。
import com.aiverse.feature.settings.presentation.component.CollapsibleGroupHeader
import com.aiverse.feature.settings.presentation.component.LazyGroupItem
import com.aiverse.feature.settings.presentation.component.McpPill
import com.aiverse.feature.settings.presentation.component.ModelSearchField
import com.aiverse.feature.settings.presentation.component.SettingsEmptyState
import com.aiverse.feature.settings.presentation.component.settingsPageBackground
import compose.icons.FeatherIcons
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.Code
import compose.icons.feathericons.Download
import compose.icons.feathericons.Package
import compose.icons.feathericons.Search
import compose.icons.feathericons.Share2
import compose.icons.feathericons.ShoppingBag

/**
 * 插件设置主界面。
 *
 * 适配说明：
 * - 密度：全部间距/圆角/尺寸统一走 [Spacing] / [Radius] / [LocalUIDensityTokens.scale]，不引入硬编码 dp；
 *   列表行内垂直内边距用 [LocalUIDensityTokens.listCellPaddingVertical]（11dp 基准），对齐 AiVerse 设置页 SettingsRow。
 * - `plugin.status == PluginStatus.OK` 在 AiVerse 无对应字段，改用 `manifest != null && content != null`
 *   （清单与贡献可读即视为可用）；[InstalledPlugin.content] 可空，逐字段用安全访问。
 * - `plugin.record.enabled` 改用 AiVerse 顶层 [InstalledPlugin.enabled]。
 * - 跨 feature 复用 AiVerse 设置页组件（SettingsGroup/SettingsRow/SettingsDivider/SettingsGroupHeader/
 *   LazyGroupItem/ModelSearchField/SettingsEmptyState/McpPill/openUrl/settingsPageBackground），
 *   均为同模块 internal，依赖铁律允许（settings.presentation.component）。
 *
 * TODO(P2): 仅剩 data 层类型（permission/开发者/商店设置仓库、PluginDevPackageBuilder）与
 * [PluginManager.devDir] / [PluginManager.prepareDependencies] 待 AiVerse 新插件 data/domain 层补齐；
 * P3a（data.index）/ P3c（PluginStore*）/ P3d（PluginWeb*、PluginWebPanelScreen）/ DevPluginsPage
 * 均已由并行子代理落地为同包/同源类型，可直接编译。
 */

/** 当前界面语言标签，用于挑选插件自带的多语言文本。 */
@Composable
internal fun currentLanguageTag(): String = LocalConfiguration.current.locales[0].toLanguageTag()

/** 展示用名称：清单可读时取本地化名称，否则（文件损坏等）退回插件 ID。 */
internal fun InstalledPlugin.displayName(languageTag: String): String =
    manifest?.name?.resolve(languageTag) ?: id

@Composable
internal fun mcpDescription(server: PluginMcpServer): String {
    val transport = stringResource(
        if (server.config.isStdio) R.string.plugins_mcp_transport_stdio else R.string.plugins_mcp_transport_http
    )
    val target = if (server.config.isStdio) {
        (listOfNotNull(server.config.command) + server.config.args).joinToString(" ")
    } else {
        server.config.url.orEmpty()
    }
    return if (target.isBlank()) transport else "$transport · $target"
}

/**
 * 设置 → 插件：底部 tab 切换「已安装」「开发中」（开启开发者侧载时）与「插件商店」。
 * 已安装列表保留搜索；条目显示名称、图标、版本/作者标签与启停开关，卸载入口在详情页右上角。
 */
@Composable
internal fun PluginsSection(
    plugins: List<InstalledPlugin>,
    devPlugins: List<InstalledPlugin> = emptyList(),
    loaded: Boolean,
    devMode: Boolean,
    devProjects: List<PluginDevProject>,
    devRootPath: String,
    refreshing: Boolean,
    devRefreshing: Boolean,
    onRefresh: () -> Unit,
    onRefreshDevProjects: () -> Unit,
    onOpenDevDetail: (PluginDevProject) -> Unit,
    onSetDevEnabled: (PluginDevProject, Boolean) -> Unit,
    onDeleteDevProject: (PluginDevProject) -> Unit = {},
    onBatchDeleteDevProjects: (List<PluginDevProject>) -> Unit = {},
    onOpenDetail: (InstalledPlugin) -> Unit,
    onToggleEnabled: (InstalledPlugin, Boolean) -> Unit,
    pendingToggles: Map<String, Boolean>,
    onToggleBuiltin: (BuiltinCapability, Boolean) -> Unit,
    onShowStorePreview: (PluginStorePreview) -> Unit,
    onOpenStoreDetail: (PluginStoreItem) -> Unit,
    onUninstall: (InstalledPlugin) -> Unit = {},
    onBatchUninstall: (List<InstalledPlugin>) -> Unit = {},
    onBatchSetEnabled: (List<InstalledPlugin>, Boolean) -> Unit = { _, _ -> },
    onBatchExport: (List<InstalledPlugin>) -> Unit = {},
    onBatchShare: (List<InstalledPlugin>) -> Unit = {},
    initialTabPage: Int = 0,
    onTabPageChange: (Int) -> Unit = {},
    installedListState: LazyListState,
    devListState: LazyListState,
    storeListState: LazyListState,
    storeAutoRefreshDone: Boolean,
    onStoreAutoRefreshDone: () -> Unit,
    forceStoreRefresh: Boolean = false,
    onForceStoreRefreshConsumed: () -> Unit = {}
) {
    if (!loaded) return

    val languageTag = currentLanguageTag()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val storeViewModel: PluginStoreViewModel = hiltViewModel()
    val storeState by storeViewModel.state.collectAsStateWithLifecycle()
    // 首次进入插件页时补一次静默加载：否则索引还没回来时 updatesByPluginId 是空的，
    // 已安装列表里不会出现「全部更新」，只能靠用户手动下拉刷新置商店。
    LaunchedEffect(Unit) { storeViewModel.loadIfEmpty() }
    val pageCount = if (devMode) 3 else 2
    val selection = rememberListSelectionState()
    val devSelection = rememberListSelectionState()

    // 多选集合随数据刷新剔除失效 id；
    // 真实插件全被卸载时退出多选。
    // 内置能力「伪插件」不参与多选：从 key 集合里剔除，避免它被当成可勾选/可卸载条目。
    LaunchedEffect(plugins, selection.isActive) {
        val realPluginIds = plugins.filter { it.builtinCapability == null }.map { it.id }.toSet()
        selection.retainOnly(realPluginIds)
        if (selection.isActive && plugins.none { it.builtinCapability == null }) selection.exit()
    }

    // 搜索过滤提到此处，供列表页与多选栏的「全选」共用同一可见集合。
    val filteredPlugins = remember(plugins, searchQuery, languageTag) {
        val query = searchQuery.trim().lowercase()
        if (query.isEmpty()) {
            plugins
        } else {
            plugins.filter { plugin ->
                plugin.displayName(languageTag).lowercase().contains(query) ||
                    plugin.id.lowercase().contains(query) ||
                    plugin.manifest?.publisher?.lowercase()?.contains(query) == true ||
                    plugin.manifest?.description?.resolve(languageTag)?.lowercase()?.contains(query) == true
            }
        }
    }
    val filteredKeys = remember(filteredPlugins) {
        filteredPlugins.filter { it.builtinCapability == null }.map { it.id }
    }
    // 批量卸载对象。
    val selectedPlugins = selection.selectedKeys.mapNotNull { id -> plugins.firstOrNull { it.id == id } }
    var showBatchUninstallConfirm by remember { mutableStateOf(false) }

    // 一键更新全部结束后提示失败数；为 0 时成功不额外打扰。
    val updateAllContext = LocalContext.current
    LaunchedEffect(storeState.updateAllFailures) {
        val failed = storeState.updateAllFailures
        if (failed > 0) {
            Toast.makeText(
                updateAllContext,
                updateAllContext.getString(R.string.plugins_update_all_failed, failed),
                Toast.LENGTH_SHORT
            ).show()
            storeViewModel.consumeUpdateAllFailures()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 开发者侧载开关会改变 tab 数量；连同底栏一起重建，避免底栏内部缓存的 tab 位置残留。
        key(pageCount) {
            // initialPage 仅首次组合生效：从详情页返回时本组件重新组合，
            // 用宿主 rememberSaveable 记住的 tab 恢复到离开前的位置（商店详情返回 → 商店 tab）。
            val startPage = if (forceStoreRefresh) pageCount - 1 else initialTabPage
            val pagerState = rememberPagerState(
                initialPage = startPage.coerceIn(0, pageCount - 1)
            ) { pageCount }
            // 当前 tab 回写宿主，作为下次返回的恢复目标。
            LaunchedEffect(pagerState.currentPage) { onTabPageChange(pagerState.currentPage) }
            // 进入插件页后第一次看到商店 tab 才静默补拉过期索引；之后返回详情、切 tab 不再自动联网，
            // 需要更新时下拉刷新或点重试。标记放在宿主里，详情页返回重建本组件时不会重复触发。
            LaunchedEffect(pagerState.currentPage, storeAutoRefreshDone, forceStoreRefresh) {
                if (forceStoreRefresh) {
                    if (pagerState.currentPage != pageCount - 1) {
                        pagerState.scrollToPage(pageCount - 1)
                    } else {
                        storeViewModel.setBrowseQuery("")
                        storeViewModel.setBrowseTag(null)
                        storeViewModel.setBrowseQuickFilter(null)
                        storeListState.scrollToItem(0)
                        onStoreAutoRefreshDone()
                        storeViewModel.refresh()
                        onForceStoreRefreshConsumed()
                    }
                } else if (pagerState.currentPage == pageCount - 1 && !storeAutoRefreshDone) {
                    onStoreAutoRefreshDone()
                    storeViewModel.onStoreOpened()
                }
            }
            val listScrolling by remember {
                derivedStateOf {
                    when {
                        pagerState.currentPage == 0 -> installedListState.isScrollInProgress
                        pageCount == 3 && pagerState.currentPage == 1 -> devListState.isScrollInProgress
                        else -> false
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = !selection.isActive && !devSelection.isActive
            ) { page ->
                when {
                    page == 0 -> InstalledPluginsPage(
                        plugins = plugins,
                        languageTag = languageTag,
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        listState = installedListState,
                        updates = storeState.updatesByPluginId,
                        updatingTotal = storeState.updatingTotal,
                        updatingRemaining = storeState.updatingRemaining,
                        onUpdateAll = storeViewModel::updateAll,
                        refreshing = refreshing,
                        onRefresh = {
                            onRefresh()
                            storeViewModel.refresh()
                        },
                        onOpenDetail = onOpenDetail,
                        onToggleEnabled = onToggleEnabled,
                        pendingToggles = pendingToggles,
                        onToggleBuiltin = onToggleBuiltin,
                        onUninstall = onUninstall,
                        selection = selection,
                        filteredPlugins = filteredPlugins,
                        builtinExpanded = storeState.builtinExpanded,
                        customExpanded = storeState.customExpanded,
                        onToggleBuiltinExpanded = storeViewModel::toggleBuiltinExpanded,
                        onToggleCustomExpanded = storeViewModel::toggleCustomExpanded
                    )
                    pageCount == 3 && page == 1 -> DevPluginsPage(
                        projects = devProjects,
                        plugins = devPlugins,
                        devRootPath = devRootPath,
                        listState = devListState,
                        refreshing = devRefreshing,
                        onRefresh = onRefreshDevProjects,
                        onOpenDetail = onOpenDevDetail,
                        onSetEnabled = onSetDevEnabled,
                        pendingToggles = pendingToggles,
                        onDeleteProject = onDeleteDevProject,
                        selection = devSelection,
                        onBatchDeleteProjects = onBatchDeleteDevProjects
                    )
                    else -> PluginStorePage(
                        onShowPreview = onShowStorePreview,
                        onOpenDetail = onOpenStoreDetail,
                        listState = storeListState,
                        viewModel = storeViewModel
                    )
                }
            }

            if (!selection.isActive && !devSelection.isActive) {
                FloatingTabBar(
                    pagerState = pagerState,
                    items = buildList {
                        add(FloatingTabItem(FeatherIcons.Package, stringResource(R.string.plugins_tab_installed)))
                        if (devMode) {
                            add(FloatingTabItem(FeatherIcons.Code, stringResource(R.string.plugins_tab_dev)))
                        }
                        add(FloatingTabItem(FeatherIcons.ShoppingBag, stringResource(R.string.plugins_tab_store)))
                    },
                    maskColor = settingsPageBackground(),
                    isScrolling = listScrolling,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        // 多选模式：底栏换成批量操作栏（全选 / 已选 N 项 / 启用停用 / 更多：分享导出 / 卸载），
        // 与 FloatingTabBar 互斥避免重叠。启用/停用/分享/导出仅对自定义插件（非官方渠道）有效。
        if (selection.isActive) {
            val enabled = selection.selectedCount > 0
            val allSelected = filteredKeys.isNotEmpty() && filteredKeys.all { selection.isSelected(it) }
            // 「仅自定义有效」：选中的都是真实插件（记忆伪插件不参与多选，无需排除；
            // 官方索引源插件也算自定义，同样可启用/停用/导出/分享）。
            val customOnly = selectedPlugins.isNotEmpty() && selectedPlugins.all { it.builtinCapability == null }
            SelectionActionBar(
                selectedCount = selection.selectedCount,
                allSelected = allSelected,
                onToggleSelectAll = {
                    if (allSelected) selection.clear() else selection.replaceAll(filteredKeys)
                },
                onExit = { selection.exit() },
                modifier = Modifier.align(Alignment.BottomCenter),
                moreActions = {
                    AppMenuItem(
                        label = stringResource(R.string.plugins_share),
                        icon = FeatherIcons.Share2,
                        enabled = customOnly,
                        onClick = { onBatchShare(selectedPlugins) }
                    )
                    AppMenuItem(
                        label = stringResource(R.string.plugins_export),
                        icon = FeatherIcons.Download,
                        enabled = customOnly,
                        onClick = { onBatchExport(selectedPlugins) }
                    )
                },
                moreActionsAvailable = true
            ) {
                SelectionActionButton(
                    text = stringResource(R.string.common_batch_enable),
                    enabled = customOnly,
                    onClick = { onBatchSetEnabled(selectedPlugins, true) }
                )
                SelectionActionButton(
                    text = stringResource(R.string.common_batch_disable),
                    enabled = customOnly,
                    onClick = { onBatchSetEnabled(selectedPlugins, false) }
                )
                SelectionActionButton(
                    text = stringResource(R.string.plugins_uninstall),
                    enabled = enabled,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { showBatchUninstallConfirm = true }
                )
            }
        }
    }

    if (showBatchUninstallConfirm) {
        PluginUninstallConfirmDialog(
            message = stringResource(R.string.plugins_batch_uninstall_confirm, selectedPlugins.size),
            onConfirm = {
                showBatchUninstallConfirm = false
                onBatchUninstall(selectedPlugins)
                selection.exit()
            },
            onDismiss = { showBatchUninstallConfirm = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstalledPluginsPage(
    plugins: List<InstalledPlugin>,
    filteredPlugins: List<InstalledPlugin>,
    languageTag: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    listState: LazyListState,
    updates: Map<String, PluginStoreItem>,
    updatingTotal: Int,
    updatingRemaining: Int,
    onUpdateAll: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenDetail: (InstalledPlugin) -> Unit,
    onToggleEnabled: (InstalledPlugin, Boolean) -> Unit,
    pendingToggles: Map<String, Boolean>,
    onToggleBuiltin: (BuiltinCapability, Boolean) -> Unit,
    onUninstall: (InstalledPlugin) -> Unit,
    selection: ListSelectionState,
    builtinExpanded: Boolean,
    customExpanded: Boolean,
    onToggleBuiltinExpanded: () -> Unit,
    onToggleCustomExpanded: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    var pendingUninstall by remember { mutableStateOf<InstalledPlugin?>(null) }
    // 内置组 = 记忆「内置能力」伪插件（仅设置开关，非真实插件）；真实插件（含商店/本地安装，
    // 无论官方索引源与否）都算自定义——商店安装的官方插件是用户主动安装，不应算内置。
    val builtinPlugins = remember(filteredPlugins) {
        filteredPlugins.filter { it.builtinCapability != null }
    }
    val customPlugins = remember(filteredPlugins) {
        filteredPlugins.filter { it.builtinCapability == null }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 一键更新全部固定在列表上方：列表会在索引异步返回后插入更新项，若放进 LazyColumn，
        // 首次进入时 Compose 会按旧锚点保持滚动位置，把按钮挤到视口上方。
        if (updates.isNotEmpty()) {
            val updating = updatingTotal > 0
            val processed = (updatingTotal - updatingRemaining).coerceIn(0, updatingTotal)
            Button(
                onClick = onUpdateAll,
                enabled = !updating,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md)
                    .padding(top = t.xs, bottom = Spacing.sm)
            ) {
                Text(
                    text = if (updating) {
                        stringResource(
                            R.string.plugins_update_all_running,
                            processed.coerceAtLeast(1),
                            updatingTotal
                        )
                    } else {
                        stringResource(R.string.plugins_update_all_count, updates.size)
                    }
                )
            }
        }
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f)
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                // 与角色/子代理等列表页一致：左右 md、顶部 xs，分组标题与卡片左边缘对齐。
                start = Spacing.md,
                end = Spacing.md,
                top = t.xs,
                bottom = if (selection.isActive) selectionListBottomContentPadding(true) else t.pluginTabBarReserve
            ),
            // 每行是独立的四角圆角卡片，行距统一由 spacedBy 提供；组与组之间的间距由各项自己 padding 控制。
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (plugins.size >= 3) {
                item(key = "search", contentType = "search") {
                    ModelSearchField(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        placeholder = stringResource(R.string.plugins_search_placeholder),
                        modifier = Modifier.padding(bottom = Spacing.xs)
                    )
                }
            }

            if (plugins.isNotEmpty() && filteredPlugins.isNotEmpty()) {
                // 单个插件行渲染，内置/自定义两组共用。
                val pluginRow: @Composable (InstalledPlugin) -> Unit = { plugin ->
                    PluginRow(
                        plugin = plugin,
                        languageTag = languageTag,
                        update = updates[plugin.id],
                        onToggleEnabled = { onToggleEnabled(plugin, it) },
                        pendingToggle = pendingToggles[plugin.id],
                        onToggleBuiltin = onToggleBuiltin,
                        // 记忆「伪插件」不进普通插件详情（最小侵入），点击不响应；
                        // 其启停开关就是记忆的开关，设置页的记忆管理入口随开关显隐。
                        onClick = { onOpenDetail(plugin) },
                        onUninstall = { pendingUninstall = plugin },
                        selectionMode = selection.isActive,
                        selected = selection.isSelected(plugin.id),
                        onToggleSelect = { selection.toggle(plugin.id) },
                        onLongPress = {
                            // 长按进入多选并选中当前行；已处于多选时由勾选框接管，不再响应长按。
                            if (!selection.isActive) {
                                selection.enter()
                                selection.toggle(plugin.id)
                            }
                        }
                    )
                }

                item(key = "builtin-header", contentType = "header") {
                    CollapsibleGroupHeader(
                        text = stringResource(R.string.plugins_group_builtin),
                        expanded = builtinExpanded,
                        onToggle = onToggleBuiltinExpanded
                    )
                }
                if (builtinExpanded) {
                    itemsIndexed(
                        items = builtinPlugins,
                        key = { _, plugin -> plugin.id },
                        contentType = { _, _ -> "plugin-row" }
                    ) { index, plugin ->
                        LazyGroupItem(
                            modifier = Modifier.animateItem(
                                fadeInSpec = motionTween<Float>(Motion.Base),
                                fadeOutSpec = motionTween<Float>(Motion.Fast),
                                placementSpec = motionTween<IntOffset>(Motion.Base)
                            )
                        ) {
                            pluginRow(plugin)
                        }
                    }
                }

                item(key = "custom-header", contentType = "header") {
                    CollapsibleGroupHeader(
                        text = stringResource(R.string.plugins_group_custom),
                        expanded = customExpanded,
                        onToggle = onToggleCustomExpanded
                    )
                }
                if (customExpanded) {
                    itemsIndexed(
                        items = customPlugins,
                        key = { _, plugin -> plugin.id },
                        contentType = { _, _ -> "plugin-row" }
                    ) { index, plugin ->
                        LazyGroupItem(
                            modifier = Modifier.animateItem(
                                fadeInSpec = motionTween<Float>(Motion.Base),
                                fadeOutSpec = motionTween<Float>(Motion.Fast),
                                placementSpec = motionTween<IntOffset>(Motion.Base)
                            )
                        ) {
                            pluginRow(plugin)
                        }
                    }
                }
            }
        }
        // 没有可显示的行时，状态内容叠在列表之上、在底部悬浮栏上方的空白区域居中，
        // 不作为列表项排在最顶部。
        when {
            plugins.isEmpty() -> PluginListStateContainer(bottom = t.pluginTabBarReserve) {
                SettingsEmptyState(
                    icon = FeatherIcons.Package,
                    title = stringResource(R.string.plugins_empty_title),
                    hint = stringResource(R.string.plugins_empty_hint),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.xl)
                )
            }
            filteredPlugins.isEmpty() -> PluginListStateContainer(bottom = t.pluginTabBarReserve) {
                PluginSearchEmptyState()
            }
        }
        }
    }

    // 单个卸载（左滑）二次确认：卸载会删除插件文件，不可恢复。
    pendingUninstall?.let { target ->
        PluginUninstallConfirmDialog(
            message = stringResource(R.string.plugins_confirm_uninstall_message, target.displayName(languageTag)),
            onConfirm = {
                pendingUninstall = null
                onUninstall(target)
            },
            onDismiss = { pendingUninstall = null }
        )
    }
}

@Composable
private fun PluginStorePage(
    onShowPreview: (PluginStorePreview) -> Unit,
    onOpenDetail: (PluginStoreItem) -> Unit,
    listState: LazyListState,
    viewModel: PluginStoreViewModel
) {
    PluginStoreSection(
        onShowPreview = onShowPreview,
        onOpenDetail = onOpenDetail,
        listState = listState,
        viewModel = viewModel
    )
}

/**
 * 卸载确认弹窗（单个左滑与批量多选共用）：卸载会删除插件文件且不可恢复。
 * 确认按钮文案用「卸载」而非通用「删除」，与插件语义一致。
 */
/** 列表底部为悬浮的「已安装 / 插件商店」切换栏预留的高度。 */
internal val PLUGIN_LIST_BOTTOM_RESERVE = 112.dp

/**
 * 没有可显示的行时承载状态内容的容器：占满列表区域，扣掉顶部表头与底部悬浮栏，
 * 让内容落在空白区域正中，而不是贴着表头。
 */
@Composable
internal fun PluginListStateContainer(
    top: Dp = 0.dp,
    bottom: Dp = PLUGIN_LIST_BOTTOM_RESERVE,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = top, bottom = bottom),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun PluginUninstallConfirmDialog(
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.plugins_confirm_uninstall_title)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.plugins_uninstall),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

/** 列表搜索无结果时的共用占位，与其它空状态同一风格。 */
@Composable
internal fun PluginSearchEmptyState() {
    SettingsEmptyState(
        icon = FeatherIcons.Search,
        title = stringResource(R.string.plugins_search_empty),
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * 单个插件列表行：名称独占一行；下一行是图标、版本/作者标签、启停开关与详情箭头，支持左滑卸载。
 *
 * 内置能力「伪插件」（[InstalledPlugin.builtinCapability] 非空）走独立分支：只保留启停开关与一行介绍，
 * 无图标/版本作者标签/详情箭头、不可左滑卸载、点击不进详情，开关直接驱动对应开关仓库。
 */
@Composable
private fun PluginRow(
    plugin: InstalledPlugin,
    languageTag: String,
    update: PluginStoreItem?,
    onToggleEnabled: (Boolean) -> Unit,
    pendingToggle: Boolean? = null,
    onToggleBuiltin: (BuiltinCapability, Boolean) -> Unit = { _, _ -> },
    onClick: () -> Unit,
    onUninstall: () -> Unit = {},
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongPress: () -> Unit = {}
) {
    val t = LocalUIDensityTokens.current
    val version = plugin.manifest?.version?.toString() ?: plugin.record.version
    val publisher = plugin.manifest?.publisher
    val switchEnabled = plugin.manifest != null && plugin.content != null

    // 内置能力「伪插件」：无清单/贡献，只保留启停开关——
    // 开关始终可点（否则灰态点不动）、不展示图标/版本作者标签/详情箭头、不支持左滑卸载与点击进详情。
    // 行内边距/间距沿用真实插件行的密度基线（Spacing + listCellPaddingVertical + t.scale）。
    val builtinCapability = plugin.builtinCapability
    if (builtinCapability != null) {
        val nameRes = when (builtinCapability) {
            BuiltinCapability.MEMORY -> R.string.plugin_memory_name
            BuiltinCapability.TTS -> R.string.plugin_tts_name
            BuiltinCapability.SCHEDULER -> R.string.plugin_scheduler_name
        }
        val descriptionRes = when (builtinCapability) {
            BuiltinCapability.MEMORY -> R.string.plugin_memory_description
            BuiltinCapability.TTS -> R.string.plugin_tts_description
            BuiltinCapability.SCHEDULER -> R.string.plugin_scheduler_description
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = Spacing.lg,
                    end = Spacing.sm,
                    top = t.listCellPaddingVertical,
                    bottom = t.listCellPaddingVertical
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(nameRes),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(t.scale(6)))
                Text(
                    text = stringResource(descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(Spacing.sm))

            // 多选模式下隐藏启停开关，与真实插件行为一致，避免与整行勾选手势冲突。
            if (!selectionMode) {
                AppSwitch(
                    checked = plugin.enabled,
                    onCheckedChange = { onToggleBuiltin(builtinCapability, it) },
                    enabled = true
                )
            }
        }
        return
    }

    // 行内容（图标 + 名称/标签 + 启停开关）。
    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.sm, top = t.listCellPaddingVertical, bottom = t.listCellPaddingVertical),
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
                PluginIconContent(
                    icon = plugin.content?.icon,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    iconSize = t.scale(22),
                    shape = RoundedCornerShape(Radius.sm)
                )
            }

            Spacer(modifier = Modifier.width(Spacing.md))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = plugin.displayName(languageTag),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (plugin.record.sourceKind == SOURCE_DEVELOPMENT) {
                        Spacer(modifier = Modifier.width(t.scale(6)))
                        McpPill(
                            text = stringResource(R.string.plugins_badge_dev),
                            textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            backgroundColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    }
                    if (update != null) {
                        Spacer(modifier = Modifier.width(t.scale(6)))
                        Text(
                            text = stringResource(
                                R.string.plugins_update_version_transition,
                                plugin.record.version,
                                update.plugin.version.orEmpty()
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(t.scale(6)))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(t.scale(6)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    McpPill(
                        text = "v$version",
                        textColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        backgroundColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                    if (plugin.record.official) {
                        McpPill(
                            text = stringResource(R.string.plugins_badge_official),
                            textColor = MaterialTheme.semanticColors.onInfoContainer,
                            backgroundColor = MaterialTheme.semanticColors.infoContainer
                        )
                    }
                    if (!publisher.isNullOrBlank()) {
                        McpPill(
                            text = publisher,
                            textColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            backgroundColor = MaterialTheme.colorScheme.tertiaryContainer
                        )
                    }
                    if (update != null) {
                        McpPill(
                            text = stringResource(R.string.plugins_update_available),
                            textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            backgroundColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(Spacing.sm))

            // 多选模式下隐藏启停开关与详情箭头，避免与整行勾选手势冲突。
            if (!selectionMode) {
                AppSwitch(
                    checked = (pendingToggle ?: plugin.enabled) && switchEnabled,
                    onCheckedChange = onToggleEnabled,
                    enabled = switchEnabled && pendingToggle == null
                )

                Spacer(modifier = Modifier.width(Spacing.xs))

                Icon(
                    imageVector = FeatherIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.semanticColors.subtleText,
                    modifier = Modifier.size(t.scale(18))
                )
            }
        }
    }

    // 行背景与左滑卸载手势由 SwipeToDeleteRow 统一提供；多选模式下不渲染滑动手势与删除按钮，
    // 改为行首勾选框 + 整行点击勾选（onLongClick 仅普通模式生效，用于进入多选）。
    SwipeToDeleteRow(
        onDelete = onUninstall,
        onClick = onClick,
        onLongClick = if (selectionMode) null else onLongPress,
        selectionMode = selectionMode,
        selected = selected,
        onToggleSelect = onToggleSelect,
    ) {
        rowContent()
    }
}
