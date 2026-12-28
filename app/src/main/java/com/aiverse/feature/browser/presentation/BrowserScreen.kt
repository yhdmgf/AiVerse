package com.aiverse.feature.browser.presentation

import android.content.Intent
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiverse.R
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.agent.domain.tool.browser.BrowserManager
import com.aiverse.feature.agent.domain.tool.browser.BrowserUserAgentPreset
import com.aiverse.feature.settings.presentation.component.SettingsDivider
import com.aiverse.feature.settings.presentation.component.SettingsGroup
import compose.icons.FeatherIcons
import compose.icons.feathericons.Globe
import compose.icons.feathericons.Plus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.aiverse.feature.agent.domain.tool.browser.addBookmark
import com.aiverse.feature.agent.domain.tool.browser.attachContainerView
import com.aiverse.feature.agent.domain.tool.browser.captureScreenshotToWorkspace
import com.aiverse.feature.agent.domain.tool.browser.clearBrowserCache
import com.aiverse.feature.agent.domain.tool.browser.clearFileChooserLauncher
import com.aiverse.feature.agent.domain.tool.browser.clearHistory
import com.aiverse.feature.agent.domain.tool.browser.clearHomepage
import com.aiverse.feature.agent.domain.tool.browser.closeTab
import com.aiverse.feature.agent.domain.tool.browser.detachContainerView
import com.aiverse.feature.agent.domain.tool.browser.getHistory
import com.aiverse.feature.agent.domain.tool.browser.goBack
import com.aiverse.feature.agent.domain.tool.browser.goForward
import com.aiverse.feature.agent.domain.tool.browser.listBookmarks
import com.aiverse.feature.agent.domain.tool.browser.navigate
import com.aiverse.feature.agent.domain.tool.browser.newTab
import com.aiverse.feature.agent.domain.tool.browser.onFileChooserResult
import com.aiverse.feature.agent.domain.tool.browser.reload
import com.aiverse.feature.agent.domain.tool.browser.removeBookmark
import com.aiverse.feature.agent.domain.tool.browser.resolveDialogFromUi
import com.aiverse.feature.agent.domain.tool.browser.selectTab
import com.aiverse.feature.agent.domain.tool.browser.setFileChooserLauncher
import com.aiverse.feature.agent.domain.tool.browser.setHomepage
import com.aiverse.feature.agent.domain.tool.browser.setUserAgent
import com.aiverse.feature.agent.domain.tool.browser.toggleDevTools
import com.aiverse.feature.agent.domain.tool.browser.toggleNightMode

private const val TAG = "BrowserScreen"

/**
 * 界面触发的浏览器操作统一走此兜底：navigate/reload/newTab 等在加载失败时会抛出异常，
 * 未捕获会直接让 UI 协程崩溃。失败信息已由 BrowserManager 写入 tab.error 展示给用户，这里仅记录日志。
 */
private fun CoroutineScope.launchBrowserOp(block: suspend () -> Unit) {
    launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FileLogger.e(TAG, "浏览器界面操作失败", e)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    browserManager: BrowserManager,
    onNavigateBack: () -> Unit,
    embedded: Boolean = false
) {
    val state by browserManager.state.collectAsStateWithLifecycle()
    val activeTab = state.activeTab
    val scope = rememberCoroutineScope()

    // 每个页面实例各持一个容器：NavHost 过渡期间新旧页面会短暂共存，若共用同一个 FrameLayout，
    // 后创建的 AndroidView 会拿到仍挂在旧节点上的容器，AndroidViewHolder 构造时 addView 直接抛
    // 「The specified child already has a parent」。各持一份即可彻底避免。
    val context = LocalContext.current
    val container = remember { FrameLayout(context) }

    // 系统文件/相册选择器：网页 input[type=file] 点击时由 BrowserManager 请求拉起，选完把 Uri 回传给页面。
    // ActivityResultLauncher 必须在 Composition 中注册（要求存在 LocalActivityResultRegistryOwner）。
    val fileChooserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        browserManager.onFileChooserResult(result.data)
    }
    // 把启动器桥接到 BrowserManager：网页触发 onShowFileChooser 时用它拉起系统选择器。
    // 用 owner 令牌标识本页面实例，防止 NavHost 过渡期间退场页清掉新页面的启动器。
    val fileChooserOwner = remember { Any() }
    DisposableEffect(browserManager, fileChooserOwner) {
        browserManager.setFileChooserLauncher(fileChooserOwner) { intent ->
            try {
                fileChooserLauncher.launch(intent)
            } catch (e: Exception) {
                // 无可用 Activity / 特定 MIME 无处理器启动失败：回退用 */* 再试一次，
                // 确保系统选择器仍能拉起并显示文件列表；再次失败才取消本次选择。
                FileLogger.e(TAG, "启动文件选择器失败，尝试 */* 回退", e)
                val fallback = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    if (intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)) {
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                }
                try {
                    fileChooserLauncher.launch(fallback)
                } catch (e2: Exception) {
                    FileLogger.e(TAG, "回退启动文件选择器也失败", e2)
                    browserManager.onFileChooserResult(null)
                }
            }
        }
        onDispose {
            browserManager.clearFileChooserLauncher(fileChooserOwner)
        }
    }

    var showTabsSheet by rememberSaveable { mutableStateOf(false) }
    val tabsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var showMenuSheet by rememberSaveable { mutableStateOf(false) }
    val menuSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // 书签 / 历史 / 主页：菜单打开时从 BrowserManager 读取快照，操作后手动刷新
    var bookmarks by remember { mutableStateOf(browserManager.listBookmarks()) }
    var history by remember { mutableStateOf(browserManager.getHistory()) }
    var homepage by remember { mutableStateOf(browserManager.homepage) }
    var showClearHistoryConfirm by rememberSaveable { mutableStateOf(false) }
    var showClearCacheConfirm by rememberSaveable { mutableStateOf(false) }

    var showCustomUaDialog by rememberSaveable { mutableStateOf(false) }

    var isEditingAddress by rememberSaveable { mutableStateOf(false) }

    // 标签页切换时退出编辑态
    LaunchedEffect(state.activeTabId) {
        isEditingAddress = false
    }

    // 拦截物理/手势返回键：若处于地址栏编辑态，优先退出编辑态
    BackHandler(enabled = isEditingAddress) {
        isEditingAddress = false
    }

    // SSL 证书警告：参考浏览器警告弹窗，确认后仅本次加载或本次浏览会话放行
    state.sslWarning?.let { warning ->
        BrowserSslWarningDialog(
            warning = warning,
            onCancel = {
                scope.launchBrowserOp { browserManager.cancelSslError(state.activeTabId) }
            },
            onConfirm = { rememberHost ->
                scope.launchBrowserOp {
                    browserManager.proceedSslError(state.activeTabId, rememberHost)
                }
            }
        )
    }

    // 网页对话框：面板可见时交给用户处理（UI 优先，AI 的 dialog action 会被拒）
    state.pendingDialog?.let { dialog ->
        BrowserJsDialog(
            dialog = dialog,
            onResolve = { accept, text ->
                scope.launchBrowserOp { browserManager.resolveDialogFromUi(accept, text) }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            BrowserTopBar(
                tabId = state.activeTabId,
                title = activeTab?.title.orEmpty(),
                url = activeTab?.url.orEmpty(),
                loading = activeTab?.loading == true,
                isEditing = isEditingAddress,
                onEditingChange = { isEditingAddress = it },
                embedded = embedded,
                onNavigateBack = onNavigateBack,
                onReload = { scope.launchBrowserOp { browserManager.reload() } },
                onNavigate = { url ->
                    isEditingAddress = false
                    scope.launchBrowserOp { browserManager.navigate(url) }
                }
            )
        },
        bottomBar = {
            BrowserBottomBar(
                canGoBack = activeTab?.loading == false,
                canGoForward = activeTab?.loading == false,
                tabsCount = state.tabs.size,
                hasActiveSettings = state.nightMode || state.devToolsOpen || state.userAgentPreset != BrowserUserAgentPreset.DEFAULT,
                embedded = embedded,
                onGoBack = { scope.launchBrowserOp { browserManager.goBack() } },
                onGoForward = { scope.launchBrowserOp { browserManager.goForward() } },
                onNewTab = { scope.launchBrowserOp { browserManager.newTab() } },
                onOpenTabs = { showTabsSheet = true },
                onOpenMenu = {
                    // 打开菜单前刷新书签/历史/主页快照
                    bookmarks = browserManager.listBookmarks()
                    history = browserManager.getHistory()
                    homepage = browserManager.homepage
                    showMenuSheet = true
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AndroidView(
                factory = {
                    browserManager.attachContainerView(container)
                    container
                },
                modifier = Modifier.fillMaxSize()
            )

            // 当地址栏处于编辑态时覆盖遮罩，拦截手势并支持轻点任意空白区域退出编辑态
            if (isEditingAddress) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.08f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            isEditingAddress = false
                        }
                )
            }

            // 错误提示：整页覆盖展示，避免白屏或仅一个悬浮卡片
            if (activeTab?.error != null) {
                BrowserErrorPage(
                    message = activeTab.error.orEmpty(),
                    url = activeTab.url,
                    sslError = activeTab.errorIsSsl,
                    onReload = { scope.launchBrowserOp { browserManager.reload() } }
                )
            }

            // 空白标签页状态：引导输入网址
            if (activeTab != null && activeTab.url.isEmpty() && !activeTab.loading && activeTab.error == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(Spacing.xl)
                    ) {
                        Icon(
                            FeatherIcons.Globe,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        )
                        Spacer(Modifier.height(Spacing.md))
                        Text(
                            text = stringResource(R.string.browser_empty_click_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // 多标签页管理抽屉
    if (showTabsSheet) {
        AdaptiveModalBottomSheet(
            onDismissRequest = { showTabsSheet = false },
            sheetState = tabsSheetState,
            containerColor = MaterialTheme.semanticColors.pageBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.md)
                    .padding(bottom = Spacing.xl)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.browser_tabs_count, state.tabs.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = {
                            scope.launchBrowserOp {
                                browserManager.newTab()
                                showTabsSheet = false
                            }
                        }
                    ) {
                        Icon(
                            FeatherIcons.Plus,
                            contentDescription = stringResource(R.string.browser_new_tab),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                SettingsGroup {
                    state.tabs.forEachIndexed { index, tab ->
                        if (index > 0) SettingsDivider()
                        BrowserTabItemRow(
                            tab = tab,
                            selected = tab.id == state.activeTabId,
                            onClick = {
                                scope.launchBrowserOp {
                                    browserManager.selectTab(tab.id)
                                    showTabsSheet = false
                                }
                            },
                            onClose = {
                                scope.launchBrowserOp {
                                    browserManager.closeTab(tab.id)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // 更多设置与工具抽屉（夜间模式、调试工具、浏览器 UA、截图、书签、历史、主页）
    if (showMenuSheet) {
        BrowserMenuSheet(
            sheetState = menuSheetState,
            nightMode = state.nightMode,
            devToolsOpen = state.devToolsOpen,
            userAgentPreset = state.userAgentPreset,
            customUserAgent = state.customUserAgent,
            bookmarks = bookmarks,
            history = history,
            homepage = homepage,
            currentUrl = state.url,
            onDismiss = { showMenuSheet = false },
            onToggleNightMode = { browserManager.toggleNightMode() },
            onToggleDevTools = {
                scope.launchBrowserOp {
                    browserManager.toggleDevTools()
                }
            },
            onSelectUaPreset = { preset ->
                if (preset == BrowserUserAgentPreset.CUSTOM) {
                    showMenuSheet = false
                    showCustomUaDialog = true
                } else {
                    scope.launchBrowserOp {
                        browserManager.setUserAgent(preset, reloadCurrent = true)
                    }
                    showMenuSheet = false
                }
            },
            onCaptureScreenshot = {
                showMenuSheet = false
                scope.launchBrowserOp {
                    val result = browserManager.captureScreenshotToWorkspace(state.activeTabId)
                    if (result != null) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.browser_screenshot_saved, result.containerPath),
                            Toast.LENGTH_LONG
                        ).show()
                        shareBrowserScreenshot(context, result)
                    } else {
                        Toast.makeText(context, context.getString(R.string.browser_screenshot_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onAddBookmark = {
                val url = state.url
                if (url.isNotBlank()) {
                    browserManager.addBookmark(url, state.title.ifBlank { url })
                    bookmarks = browserManager.listBookmarks()
                    Toast.makeText(context, context.getString(R.string.browser_bookmarks_added), Toast.LENGTH_SHORT).show()
                }
            },
            onOpenBookmark = { bm ->
                showMenuSheet = false
                scope.launchBrowserOp { browserManager.navigate(bm.url) }
            },
            onDeleteBookmark = { bm ->
                browserManager.removeBookmark(bm.url)
                bookmarks = browserManager.listBookmarks()
            },
            onOpenHistory = { entry ->
                showMenuSheet = false
                scope.launchBrowserOp { browserManager.navigate(entry.url) }
            },
            onClearHistory = {
                // 危险操作：先弹确认弹窗（见主函数 showClearHistoryConfirm）
                showClearHistoryConfirm = true
            },
            onSetHomepageCurrent = {
                val url = state.url
                if (url.isNotBlank()) {
                    browserManager.setHomepage(url)
                    homepage = browserManager.homepage
                    Toast.makeText(context, context.getString(R.string.browser_homepage_set_toast), Toast.LENGTH_SHORT).show()
                }
            },
            onClearHomepage = {
                browserManager.clearHomepage()
                homepage = browserManager.homepage
                Toast.makeText(context, context.getString(R.string.browser_homepage_cleared_toast), Toast.LENGTH_SHORT).show()
            },
            onClearCache = {
                // 危险操作：先弹确认弹窗（见主函数 showClearCacheConfirm）
                showClearCacheConfirm = true
            }
        )
    }

    // 清空历史确认弹窗
    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text(text = stringResource(R.string.browser_history_clear_confirm_title)) },
            text = { Text(text = stringResource(R.string.browser_history_clear_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showClearHistoryConfirm = false
                    browserManager.clearHistory()
                    history = browserManager.getHistory()
                }) {
                    Text(stringResource(R.string.browser_history_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // 清除缓存确认弹窗
    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            title = { Text(text = stringResource(R.string.browser_clear_cache_confirm_title)) },
            text = { Text(text = stringResource(R.string.browser_clear_cache_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showClearCacheConfirm = false
                    scope.launchBrowserOp {
                        val ok = browserManager.clearBrowserCache()
                        Toast.makeText(
                            context,
                            context.getString(
                                if (ok) R.string.browser_clear_cache_done
                                else R.string.browser_clear_cache_failed
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) {
                    Text(stringResource(R.string.browser_clear_cache_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // 自定义 User-Agent 编辑对话框
    if (showCustomUaDialog) {
        BrowserCustomUaDialog(
            initialValue = state.customUserAgent.ifBlank { state.currentUserAgent },
            onDismiss = { showCustomUaDialog = false },
            onConfirm = { customUa ->
                showCustomUaDialog = false
                scope.launchBrowserOp {
                    browserManager.setUserAgent(
                        preset = BrowserUserAgentPreset.CUSTOM,
                        customUa = customUa,
                        reloadCurrent = true
                    )
                }
            }
        )
    }

    DisposableEffect(container) {
        onDispose {
            browserManager.detachContainerView(container)
        }
    }
}
