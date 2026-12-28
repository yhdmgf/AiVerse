package com.aiverse.feature.agent.presentation.component

import androidx.activity.compose.BackHandler
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import com.aiverse.core.ui.expandEnter
import com.aiverse.core.ui.expandExit
import com.aiverse.core.ui.Motion
import com.aiverse.core.ui.motionTween
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.aiverse.core.ui.AppTextField
import com.aiverse.core.ui.BatchDeleteConfirmDialog
import com.aiverse.core.ui.dialogTextFieldColors
import com.aiverse.feature.onboarding.domain.OnboardingStep
import com.aiverse.feature.onboarding.presentation.onboardingTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.FileTreeDisplayPrefs
import com.aiverse.core.theme.ThemeIcon
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.SegmentedTabs
import com.aiverse.core.ui.rememberImeBottomInset
import com.aiverse.core.ui.RoleAvatar
import com.aiverse.feature.settings.presentation.component.ModelSearchField
import com.aiverse.feature.settings.presentation.component.CollapsibleGroupHeader
import com.aiverse.feature.settings.presentation.component.SettingsDivider
import com.aiverse.feature.settings.presentation.component.SettingsGroup
import com.aiverse.feature.settings.presentation.component.SettingsGroupHeader
import com.aiverse.feature.settings.presentation.component.SettingsRow
import com.aiverse.feature.settings.presentation.component.settingsPageBackground
import com.aiverse.core.theme.pluginDrawerBackground
import com.aiverse.feature.agent.domain.model.ChatSession
import com.aiverse.feature.agent.domain.model.Role
import com.aiverse.feature.agent.presentation.AgentUIState
import com.aiverse.feature.agent.presentation.ChatSearchHit
import com.aiverse.feature.agent.presentation.ChatSearchState
import com.aiverse.feature.agent.presentation.BrowseClipboard
import com.aiverse.feature.agent.presentation.BrowseSortMode
import com.aiverse.feature.agent.presentation.FileBrowseState
import com.aiverse.feature.agent.presentation.FileTreeNode
import com.aiverse.feature.agent.presentation.WorkspaceSessionGroup
import com.aiverse.feature.plugins.domain.session.PluginSessionGroup
import com.aiverse.feature.plugins.domain.session.PluginSessionSummary
import com.aiverse.feature.plugins.domain.PluginUiSlots
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.domain.newmodel.PluginUiEntry
import com.aiverse.feature.plugins.presentation.PluginActionConfirmDialog
import com.aiverse.feature.plugins.presentation.PluginChatPageHost
import com.aiverse.feature.plugins.presentation.PluginEntryContext
import com.aiverse.feature.plugins.presentation.PluginPageShell
import com.aiverse.feature.plugins.presentation.PluginsViewModel
import com.aiverse.feature.plugins.presentation.chatSlotEntries
import com.aiverse.feature.plugins.presentation.currentLanguageTag
import com.aiverse.feature.plugins.presentation.pluginPageIcon
import android.widget.Toast
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiverse.core.ui.ChevronRotationStyle
import com.aiverse.core.ui.ExpandableChevronIcon
import compose.icons.FeatherIcons
import compose.icons.feathericons.Bookmark
import compose.icons.feathericons.Download
import compose.icons.feathericons.Globe
import compose.icons.feathericons.Plus
import compose.icons.feathericons.Settings
import compose.icons.feathericons.Trash2
import compose.icons.feathericons.X
import androidx.compose.ui.res.stringResource
import com.aiverse.R

@Composable
internal fun DrawerProgressIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    strokeWidth: Dp = ProgressIndicatorDefaults.CircularStrokeWidth
) {
    // 侧栏打开时经 [chatAnimationsEnabled] 关掉不确定进度动画，改成静态 0.75 进度环：
    // 隐藏/后台的侧栏进度条不再逐帧重绘，视觉上仍是「加载中」。
    if (chatAnimationsEnabled()) {
        CircularProgressIndicator(modifier = modifier, color = color, strokeWidth = strokeWidth)
    } else {
        CircularProgressIndicator(
            progress = { 0.75f },
            modifier = modifier,
            color = color,
            strokeWidth = strokeWidth
        )
    }
}

/** 侧栏插件列表展开后的最大高度：超出只在组内滚动，避免把角色入口挤出屏幕。 */
private val DrawerPluginListMaxHeight = 240.dp

/**
 * 侧边栏内容：顶部 Tab 切换「会话」/「文件」，底部「设置」入口卡片。
 * Tab0 为根会话列表，带子代理的会话行可就地展开；Tab1 为当前工作区的文件树。
 */

@Composable
fun ChatDrawerContent(
    sessions: List<ChatSession>,
    workspaceSessionGroups: List<WorkspaceSessionGroup> = emptyList(),
    currentWorkspacePath: String? = null,
    currentSessionId: String?,
    pluginSessionGroups: List<PluginSessionGroup> = emptyList(),
    currentPluginSessionId: String? = null,
    onSelectPluginSession: (PluginSessionSummary) -> Unit = {},
    onDeletePluginSession: (PluginSessionSummary) -> Unit = {},
    onRenamePluginSession: (PluginSessionSummary, String) -> Unit = { _, _ -> },
    onTogglePinPluginSession: (PluginSessionSummary) -> Unit = {},
    agentStates: Map<String, AgentUIState>,
    awaitingPermissionSessionIds: Set<String> = emptySet(),
    awaitingQuestionSessionIds: Set<String> = emptySet(),
    onSelect: (ChatSession) -> Unit,
    onDelete: (ChatSession) -> Unit,
    onDeleteSessions: ((Set<String>) -> Unit)? = null,
    onRename: (ChatSession, String) -> Unit,
    onTogglePin: (ChatSession) -> Unit,
    onExport: (ChatSession) -> Unit,
    /** 批量导出选中会话：回调里由宿主打开一次 SAF，再打包成 zip。 */
    onExportSessions: ((Set<String>) -> Unit)? = null,
    subSessionsByParent: Map<String, List<ChatSession>> = emptyMap(),
    browseState: FileBrowseState,
    fileTreePrefs: FileTreeDisplayPrefs = FileTreeDisplayPrefs.Default,
    browseSort: BrowseSortMode = BrowseSortMode.NAME,
    onBrowseSortChange: (BrowseSortMode) -> Unit = {},
    onCollapseToPath: (String) -> Unit = {},
    onToggleShowHiddenFiles: (Boolean) -> Unit = {},
    expandedPaths: Set<String>,
    expandingPath: String? = null,
    fileOpPaths: Set<String> = emptySet(),
    clipboard: BrowseClipboard? = null,
    pasteConflict: Pair<String, String>? = null,
    onToggleExpand: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onOpenWith: (String) -> Unit,
    onRefreshBrowse: () -> Unit,
    onCreateFile: (String, String) -> Unit,
    onCreateFolder: (String, String) -> Unit,
    onSearchFiles: (String, String, (List<FileTreeNode>) -> Unit) -> Unit = { _, _, onResult -> onResult(emptyList()) },
    onRenameEntry: (String, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onCopyEntry: (String, String) -> Unit,
    onCutEntry: (String, String) -> Unit,
    onPasteEntry: (String, (Boolean) -> Unit) -> Unit,
    onPasteOverwrite: () -> Unit,
    onCancelPasteOverwrite: () -> Unit,
    onClearClipboard: () -> Unit,
    workspaceName: String = "",
    /** 当前会话绑定角色（已解析；null 表示默认角色未解析）。 */
    currentRole: Role? = null,
    /** 侧栏角色入口点击：打开角色切换抽屉。 */
    onOpenRoleSwitcher: () -> Unit = {},
    onAddLocalFolder: (Uri) -> Unit = {},
    onRemoveLocalFolder: (String) -> Unit = {},
    onUploadFiles: (String, List<Uri>) -> Unit = { _, _ -> },
    onUploadFolder: (String, Uri) -> Unit = { _, _ -> },
    // 文件管理增强：分享/导入/导出/批量移动/复制
    onShareEntries: (Set<String>) -> Unit,
    onSendSelectionToChat: (Set<String>) -> Unit = {},
    onExportEntries: (Set<String>, Uri) -> Unit,
    onImportFiles: (List<Uri>, String) -> Unit,
    onCopyEntries: (Set<String>) -> Unit,
    onCutEntries: (Set<String>) -> Unit,
    onPasteEntries: (String) -> Unit,
    batchCut: Set<String> = emptySet(),
    onClearBatchCut: () -> Unit,
    onNavigateToBrowser: (() -> Unit)? = null,
    onOpenFavorites: (() -> Unit)? = null,
    onNavigateToSettings: () -> Unit,
    searchQuery: String,
    searchState: ChatSearchState,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onNewChat: () -> Unit,
    onOpenSearchHit: (ChatSearchHit) -> Unit,
    // 文件树「属性」：目录大小由持有数据层的父层在 IO 后台统计后回填（path → 回调结果）。
    onLoadDirectoryInfo: (String, (DirectoryInfo?) -> Unit) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val t = LocalUIDensityTokens.current
    // tab 与展开状态进 saveable：大屏下侧栏收起后整棵子树会离开组合（见 MainActivity 的
    // SaveableStateProvider），用 remember 存会让每次回到聊天页都重置回「会话」页。
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    // 侧栏插件入口默认折叠：插件数量不可控，展开后只占固定高度、组内滚动，不挤压会话列表。
    var pluginsExpanded by rememberSaveable { mutableStateOf(false) }
    var isSelectionMode by rememberSaveable { mutableStateOf(false) }
    val selectedSessionIds = remember { mutableStateListOf<String>() }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ChatSession?>(null) }
    var pendingRename by remember { mutableStateOf<ChatSession?>(null) }
    var menuSession by remember { mutableStateOf<ChatSession?>(null) }
    var menuPluginSession by remember { mutableStateOf<PluginSessionSummary?>(null) }
    var pendingPluginDelete by remember { mutableStateOf<PluginSessionSummary?>(null) }
    var pendingPluginRename by remember { mutableStateOf<PluginSessionSummary?>(null) }
    val listState = rememberLazyListState()

    // 侧栏插件槽位（drawer.footer / chat.session.menu / files.tree.menu）：复用聊天页同一套入口数据与动作通道。
    val pluginsViewModel: PluginsViewModel = hiltViewModel()
    val installedPlugins by pluginsViewModel.plugins.collectAsStateWithLifecycle()
    val pluginLanguageTag = currentLanguageTag()
    val drawerFooterEntries = remember(installedPlugins) {
        chatSlotEntries(installedPlugins, PluginUiSlots.DRAWER_FOOTER)
    }
    val sessionMenuEntries = remember(installedPlugins) {
        chatSlotEntries(installedPlugins, PluginUiSlots.CHAT_SESSION_MENU)
    }
    val fileTreeMenuEntries = remember(installedPlugins) {
        chatSlotEntries(installedPlugins, PluginUiSlots.FILES_TREE_MENU)
    }
    var activePluginPage by remember { mutableStateOf<PluginPage?>(null) }
    var activePluginPageSessionId by remember { mutableStateOf<String?>(null) }
    var pendingPluginAction by remember { mutableStateOf<PluginUiEntry?>(null) }
    var pendingPluginActionContext by remember { mutableStateOf<PluginEntryContext?>(null) }
    val drawerContext = LocalContext.current
    val executePluginAction: (PluginUiEntry, PluginEntryContext) -> Unit = { entry, entryContext ->
        pluginsViewModel.runUiAction(
            entry = entry,
            entryContext = entryContext,
            onMessage = { message ->
                if (!message.isNullOrBlank()) {
                    Toast.makeText(drawerContext, message, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
    val openPluginPage: (PluginPage, String?) -> Unit = { page, sessionId ->
        activePluginPage = page
        activePluginPageSessionId = sessionId
    }
    val runPluginAction: (PluginUiEntry, PluginEntryContext) -> Unit = { entry, entryContext ->
        if (entry.confirm) {
            pendingPluginAction = entry
            pendingPluginActionContext = entryContext
        } else {
            executePluginAction(entry, entryContext)
        }
    }
    val runPluginSessionAction: (PluginUiEntry, String) -> Unit = { entry, sessionId ->
        runPluginAction(entry, PluginEntryContext(sessionId = sessionId))
    }
    val runPluginFileTreeAction: (PluginUiEntry, String, Boolean) -> Unit = { entry, path, isDirectory ->
        runPluginAction(entry, PluginEntryContext(path = path, isDirectory = isDirectory))
    }

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedSessionIds.clear()
    }

    // 点击会话/重开侧边栏保持原滚动位置；仅当同一会话的最后回复时间变化（发消息/收到回复）时滚回顶部。
    var lastTouched by remember { mutableStateOf<Pair<String?, Long?>?>(null) }
    val currentUpdatedAt = workspaceSessionGroups.asSequence()
        .flatMap { it.sessions.asSequence() }
        .firstOrNull { it.id == currentSessionId }?.updatedAt
        ?: sessions.firstOrNull { it.id == currentSessionId }?.updatedAt
    LaunchedEffect(currentSessionId, currentUpdatedAt) {
        val cur = currentSessionId to currentUpdatedAt
        val prev = lastTouched
        lastTouched = cur
        if (prev != null && prev.first == cur.first && prev.second != cur.second) {
            listState.scrollToItem(0)
        }
    }

    // 底部在导航栏 / 键盘之上再留一段呼吸间距，避免最后一行贴着系统栏（t.xl 与 FloatingTabBar 一致）。
    val imeInset = rememberImeBottomInset()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pluginDrawerBackground(settingsPageBackground()))
            .windowInsetsPadding(
                WindowInsets.systemBars.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                )
            )
            .padding(horizontal = t.lg)
            .padding(bottom = imeInset + t.xl),
        verticalArrangement = Arrangement.spacedBy(t.sm)
    ) {
        // 顶部 Tab 切换
        SegmentedTabs(
            selected = selectedTab,
            labels = listOf(
                stringResource(R.string.subagent_tab_sessions),
                stringResource(R.string.drawer_tab_files)
            ),
            onSelect = { selectedTab = it }
        )

        // 聊天记录搜索框放在 Tab 栏正下方，仅「会话」Tab 可见。
        if (selectedTab == 0 && isSelectionMode) {
            Surface(
                color = MaterialTheme.semanticColors.cardSurface,
                shape = RoundedCornerShape(LocalUIDensityTokens.current.cardCorner),
                modifier = Modifier.fillMaxWidth()
            ) {
                CompositionLocalProvider(
                    LocalMinimumInteractiveComponentSize provides 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = t.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                isSelectionMode = false
                                selectedSessionIds.clear()
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = FeatherIcons.X,
                                contentDescription = stringResource(R.string.common_cancel),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(Modifier.width(t.sm))
                        Text(
                            text = stringResource(R.string.chat_sessions_selected_count, selectedSessionIds.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        val allSessionIds: List<String> = remember(workspaceSessionGroups, sessions, subSessionsByParent) {
                            val ids = mutableListOf<String>()
                            val visible = if (workspaceSessionGroups.isNotEmpty()) {
                                workspaceSessionGroups.flatMap { it.sessions }
                            } else {
                                sessions
                            }
                            visible.forEach { s ->
                                ids.add(s.id)
                                subSessionsByParent[s.id]?.forEach { sub -> ids.add(sub.id) }
                            }
                            ids
                        }
                        val allSelected = allSessionIds.isNotEmpty() && selectedSessionIds.size == allSessionIds.size
                        TextButton(
                            onClick = {
                                if (allSelected) {
                                    selectedSessionIds.clear()
                                } else {
                                    selectedSessionIds.clear()
                                    selectedSessionIds.addAll(allSessionIds)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = t.sm, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = stringResource(if (allSelected) R.string.provider_models_deselect_all else R.string.provider_models_select_all),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Spacer(Modifier.width(t.xs))
                        IconButton(
                            onClick = { onExportSessions?.invoke(selectedSessionIds.toSet()) },
                            enabled = selectedSessionIds.isNotEmpty() && onExportSessions != null,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = FeatherIcons.Download,
                                contentDescription = stringResource(R.string.chat_batch_export),
                                modifier = Modifier.size(18.dp),
                                tint = if (selectedSessionIds.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            )
                        }
                        IconButton(
                            onClick = { showBatchDeleteConfirm = true },
                            enabled = selectedSessionIds.isNotEmpty(),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = FeatherIcons.Trash2,
                                contentDescription = stringResource(R.string.chat_batch_delete_title),
                                modifier = Modifier.size(18.dp),
                                tint = if (selectedSessionIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            )
                        }
                    }
                }
            }
        } else if (selectedTab == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(t.sm)
            ) {
                ChatSearchField(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    onClear = onClearSearch,
                    modifier = Modifier.weight(1f)
                )
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                    IconButton(
                        onClick = onNewChat,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = FeatherIcons.Plus,
                            contentDescription = stringResource(R.string.chat_new_session),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                0 -> SessionListTab(
                    sessions = sessions,
                    workspaceSessionGroups = workspaceSessionGroups,
                    currentWorkspacePath = currentWorkspacePath,
                    currentSessionId = currentSessionId,
                    pluginSessionGroups = pluginSessionGroups,
                    currentPluginSessionId = currentPluginSessionId,
                    onSelectPluginSession = onSelectPluginSession,
                    onLongClickPluginSession = { menuPluginSession = it },
                    agentStates = agentStates,
                    awaitingPermissionSessionIds = awaitingPermissionSessionIds,
                    awaitingQuestionSessionIds = awaitingQuestionSessionIds,
                    subSessionsByParent = subSessionsByParent,
                    listState = listState,
                    searchQuery = searchQuery,
                    searchState = searchState,
                    selectionMode = isSelectionMode,
                    selectedSessionIds = selectedSessionIds,
                    onToggleSelectSession = { s ->
                        val subSessions = subSessionsByParent[s.id].orEmpty()
                        if (subSessions.isNotEmpty()) {
                            // 主代理：级联选中/取消其全部子代理。主代理自身 id 不进出选中集合，
                            // 避免批量删除含主代理 id 时级联删掉全部子代理（含用户取消勾选想保留的）。
                            selectedSessionIds.remove(s.id)
                            val allSelected = subSessions.all { it.id in selectedSessionIds }
                            subSessions.forEach { sub ->
                                if (allSelected) selectedSessionIds.remove(sub.id)
                                else selectedSessionIds.add(sub.id)
                            }
                        } else {
                            // 叶子（子代理行 / 无子代理的主代理）：保持单个 toggle。
                            if (s.id in selectedSessionIds) selectedSessionIds.remove(s.id)
                            else selectedSessionIds.add(s.id)
                        }
                    },
                    onSelect = onSelect,
                    onLongClick = { menuSession = it },
                    onOpenSearchHit = onOpenSearchHit
                )
                1 -> FileBrowserTab(
                    state = browseState,
                    fileTreePrefs = fileTreePrefs,
                    browseSort = browseSort,
                    onBrowseSortChange = onBrowseSortChange,
                    onCollapseToPath = onCollapseToPath,
                    onToggleShowHiddenFiles = onToggleShowHiddenFiles,
                    expandedPaths = expandedPaths,
                    expandingPath = expandingPath,
                    fileOpPaths = fileOpPaths,
                    clipboard = clipboard,
                    onToggleExpand = onToggleExpand,
                    onOpenFile = onOpenFile,
                    onOpenWith = onOpenWith,
                    onRefresh = onRefreshBrowse,
                    onCreateFile = onCreateFile,
                    onCreateFolder = onCreateFolder,
                    onSearchFiles = onSearchFiles,
                    onRenameEntry = onRenameEntry,
                    onDeleteEntry = onDeleteEntry,
                    onCopyEntry = onCopyEntry,
                    onCutEntry = onCutEntry,
                    onPasteEntry = onPasteEntry,
                    onClearClipboard = onClearClipboard,
                    workspaceName = workspaceName,
                    onAddLocalFolder = onAddLocalFolder,
                    onRemoveLocalFolder = onRemoveLocalFolder,
                    onUploadFiles = onUploadFiles,
                    onUploadFolder = onUploadFolder,
                    onShareEntries = onShareEntries,
                    onSendSelectionToChat = onSendSelectionToChat,
                    onExportEntries = onExportEntries,
                    onImportFiles = onImportFiles,
                    onCopyEntries = onCopyEntries,
                    onCutEntries = onCutEntries,
                    onPasteEntries = onPasteEntries,
                    batchCut = batchCut,
                    onClearBatchCut = onClearBatchCut,
                    pluginEntries = fileTreeMenuEntries,
                    pluginLanguageTag = pluginLanguageTag,
                    onPluginRunAction = runPluginFileTreeAction,
                    onBatchDelete = onDeleteEntry,
                    onLoadDirectoryInfo = onLoadDirectoryInfo
                )
            }
        }

        if (drawerFooterEntries.isNotEmpty()) {
            CollapsibleGroupHeader(
                text = stringResource(R.string.settings_plugins),
                expanded = pluginsExpanded,
                onToggle = { pluginsExpanded = !pluginsExpanded },
                trailing = {
                    Text(
                        text = drawerFooterEntries.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
            if (pluginsExpanded) {
                SettingsGroup {
                    Column(
                        modifier = Modifier
                            .heightIn(max = DrawerPluginListMaxHeight)
                            .verticalScroll(rememberScrollState())
                    ) {
                        drawerFooterEntries.forEachIndexed { index, entry ->
                            if (index > 0) SettingsDivider()
                            SettingsRow(
                                icon = pluginPageIcon(entry.icon),
                                title = entry.title.resolve(pluginLanguageTag).ifBlank { entry.pluginId },
                                onClick = {
                                    val page = entry.page
                                    if (page != null) openPluginPage(page, currentSessionId)
                                    else runPluginAction(entry, PluginEntryContext(sessionId = currentSessionId))
                                }
                            )
                        }
                    }
                }
            }
        }

        SettingsGroup {
            // 角色入口与收藏同一张卡片、同一种行样式，不再单独占一个分组框。
            DrawerRoleRow(
                role = currentRole,
                currentWorkspaceLabel = workspaceName,
                onClick = onOpenRoleSwitcher
            )
            SettingsDivider()
            if (onOpenFavorites != null) {
                SettingsRow(
                    icon = FeatherIcons.Bookmark,
                    title = stringResource(R.string.favorites_title),
                    onClick = onOpenFavorites
                )
                SettingsDivider()
            }
            if (onNavigateToBrowser != null) {
                SettingsRow(
                    icon = FeatherIcons.Globe,
                    iconKey = "navigation.browser",
                    title = stringResource(R.string.browser_title),
                    onClick = onNavigateToBrowser
                )
                SettingsDivider()
            }
            SettingsRow(
                icon = FeatherIcons.Settings,
                iconKey = "navigation.settings",
                title = stringResource(R.string.chat_settings),
                onClick = onNavigateToSettings,
                modifier = Modifier.onboardingTarget(OnboardingStep.ENTER_SETTINGS)
            )
        }
    }

    pasteConflict?.let { (_, targetPath) ->
        AlertDialog(
            onDismissRequest = onCancelPasteOverwrite,
            title = { Text(stringResource(R.string.file_browser_paste_conflict_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.file_browser_paste_conflict_message,
                        targetPath.substringAfterLast('/')
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = onPasteOverwrite) { Text(stringResource(R.string.common_overwrite)) }
            },
            dismissButton = {
                TextButton(onClick = onCancelPasteOverwrite) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }

    pendingDelete?.let { session ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.chat_delete_session)) },
            text = { Text(stringResource(R.string.chat_delete_session_confirm, session.title)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(session)
                    pendingDelete = null
                }) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }

    menuSession?.let { session ->
        SessionActionSheet(
            session = session,
            pluginEntries = sessionMenuEntries,
            languageTag = pluginLanguageTag,
            onOpenPage = openPluginPage,
            onRunAction = runPluginSessionAction,
            onTogglePin = {
                menuSession = null
                onTogglePin(session)
            },
            onRename = {
                menuSession = null
                pendingRename = session
            },
            onExport = {
                menuSession = null
                onExport(session)
            },
            onBatchSelect = {
                menuSession = null
                isSelectionMode = true
                selectedSessionIds.clear()
                selectedSessionIds.add(session.id)
            },
            onDelete = {
                menuSession = null
                pendingDelete = session
            },
            onDismiss = { menuSession = null }
        )
    }

    menuPluginSession?.let { session ->
        SessionActionSheet(
            session = session.asChatSession(),
            pluginEntries = emptyList(),
            languageTag = pluginLanguageTag,
            onOpenPage = { _, _ -> },
            onRunAction = { _, _ -> },
            onTogglePin = {
                menuPluginSession = null
                onTogglePinPluginSession(session)
            },
            onRename = {
                menuPluginSession = null
                pendingPluginRename = session
            },
            onExport = {},
            onBatchSelect = {},
            onDelete = {
                menuPluginSession = null
                pendingPluginDelete = session
            },
            onDismiss = { menuPluginSession = null },
            isExternal = true
        )
    }

    pendingPluginDelete?.let { session ->
        AlertDialog(
            onDismissRequest = { pendingPluginDelete = null },
            title = { Text(stringResource(R.string.chat_delete_session)) },
            text = { Text(stringResource(R.string.chat_delete_session_confirm, session.title)) },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePluginSession(session)
                    pendingPluginDelete = null
                }) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingPluginDelete = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }

    pendingPluginRename?.let { session ->
        var renameText by remember(session.id) { mutableStateOf(session.title) }
        AlertDialog(
            onDismissRequest = { pendingPluginRename = null },
            title = { Text(stringResource(R.string.chat_rename_session)) },
            text = {
                AppTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = stringResource(R.string.chat_session_name),
                    modifier = Modifier.fillMaxWidth(),
                    colors = dialogTextFieldColors()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenamePluginSession(session, renameText)
                        pendingPluginRename = null
                    },
                    enabled = renameText.isNotBlank() && renameText != session.title
                ) { Text(stringResource(R.string.common_rename)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingPluginRename = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }

    activePluginPage?.let { page ->
        PluginPageShell(
            page = page,
            onClose = { activePluginPage = null }
        ) { setSheetHeight ->
            PluginChatPageHost(
                page = page,
                pluginsViewModel = pluginsViewModel,
                sessionId = activePluginPageSessionId,
                onClose = { activePluginPage = null },
                modifier = Modifier.fillMaxSize(),
                onSheetHeight = setSheetHeight
            )
        }
    }
    pendingPluginAction?.let { entry ->
        PluginActionConfirmDialog(
            entry = entry,
            languageTag = pluginLanguageTag,
            onConfirm = {
                val entryContext = pendingPluginActionContext
                pendingPluginAction = null
                pendingPluginActionContext = null
                if (entryContext != null) executePluginAction(entry, entryContext)
            },
            onDismiss = {
                pendingPluginAction = null
                pendingPluginActionContext = null
            }
        )
    }

    if (showBatchDeleteConfirm) {
        BatchDeleteConfirmDialog(
            title = stringResource(R.string.chat_batch_delete_title),
            message = stringResource(R.string.chat_batch_delete_confirm, selectedSessionIds.size),
            onConfirm = {
                showBatchDeleteConfirm = false
                val toDelete = selectedSessionIds.toSet()
                selectedSessionIds.clear()
                isSelectionMode = false
                if (onDeleteSessions != null) {
                    onDeleteSessions(toDelete)
                } else {
                    toDelete.forEach { sid: String ->
                        sessions.firstOrNull { it.id == sid }?.let { onDelete(it) }
                    }
                }
            },
            onDismiss = { showBatchDeleteConfirm = false }
        )
    }

    pendingRename?.let { session ->
        var renameText by remember(session.id) { mutableStateOf(session.title) }
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            title = { Text(stringResource(R.string.chat_rename_session)) },
            text = {
                AppTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = stringResource(R.string.chat_session_name),
                    modifier = Modifier.fillMaxWidth(),
                    colors = dialogTextFieldColors()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRename(session, renameText)
                        pendingRename = null
                    },
                    enabled = renameText.isNotBlank() && renameText != session.title
                ) { Text(stringResource(R.string.common_rename)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRename = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}

/**
 * Tab0：会话列表。搜索词非空时列表区切换为跨会话搜索结果。
 */
@Composable
private fun SessionListTab(
    sessions: List<ChatSession>,
    workspaceSessionGroups: List<WorkspaceSessionGroup>,
    currentWorkspacePath: String?,
    currentSessionId: String?,
    pluginSessionGroups: List<PluginSessionGroup>,
    currentPluginSessionId: String?,
    onSelectPluginSession: (PluginSessionSummary) -> Unit,
    onLongClickPluginSession: (PluginSessionSummary) -> Unit,
    agentStates: Map<String, AgentUIState>,
    awaitingPermissionSessionIds: Set<String>,
    awaitingQuestionSessionIds: Set<String>,
    subSessionsByParent: Map<String, List<ChatSession>>,
    listState: LazyListState,
    searchQuery: String,
    searchState: ChatSearchState,
    selectionMode: Boolean = false,
    selectedSessionIds: List<String> = emptyList(),
    onToggleSelectSession: (ChatSession) -> Unit = {},
    onSelect: (ChatSession) -> Unit,
    onLongClick: (ChatSession) -> Unit,
    onOpenSearchHit: (ChatSearchHit) -> Unit
) {
    if (searchQuery.isBlank()) {
        SessionListContent(
            sessions = sessions,
            workspaceSessionGroups = workspaceSessionGroups,
            currentWorkspacePath = currentWorkspacePath,
            currentSessionId = currentSessionId,
            pluginSessionGroups = pluginSessionGroups,
            currentPluginSessionId = currentPluginSessionId,
            onSelectPluginSession = onSelectPluginSession,
            onLongClickPluginSession = onLongClickPluginSession,
            agentStates = agentStates,
            awaitingPermissionSessionIds = awaitingPermissionSessionIds,
            awaitingQuestionSessionIds = awaitingQuestionSessionIds,
            subSessionsByParent = subSessionsByParent,
            listState = listState,
            selectionMode = selectionMode,
            selectedSessionIds = selectedSessionIds,
            onToggleSelectSession = onToggleSelectSession,
            onSelect = onSelect,
            onLongClick = onLongClick
        )
    } else {
        ChatSearchResults(state = searchState, onOpenHit = onOpenSearchHit)
    }
}

/**
 * Tab0 的会话列表本体：按工作区分组（当前执行后端可见且可用的工作区都会列出），
 * 工作区组可折叠；组内再按「置顶 / 今天 / 昨天 / ...」分组，置顶分组也各工作区独立、可单独折叠。
 * 带子代理的会话行尾有展开箭头，展开后在其下方缩进列出子代理。
 */
@Composable
private fun SessionListContent(
    sessions: List<ChatSession>,
    workspaceSessionGroups: List<WorkspaceSessionGroup>,
    currentWorkspacePath: String?,
    currentSessionId: String?,
    pluginSessionGroups: List<PluginSessionGroup>,
    currentPluginSessionId: String?,
    onSelectPluginSession: (PluginSessionSummary) -> Unit,
    onLongClickPluginSession: (PluginSessionSummary) -> Unit,
    agentStates: Map<String, AgentUIState>,
    awaitingPermissionSessionIds: Set<String>,
    awaitingQuestionSessionIds: Set<String>,
    subSessionsByParent: Map<String, List<ChatSession>>,
    listState: LazyListState,
    selectionMode: Boolean = false,
    selectedSessionIds: List<String> = emptyList(),
    onToggleSelectSession: (ChatSession) -> Unit = {},
    onSelect: (ChatSession) -> Unit,
    onLongClick: (ChatSession) -> Unit
) {
    val t = LocalUIDensityTokens.current
    if (workspaceSessionGroups.isEmpty() && sessions.isEmpty() && pluginSessionGroups.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                stringResource(R.string.chat_no_sessions_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = t.md)
            )
        }
        return
    }
    var expandedIds by rememberSaveable(
        stateSaver = listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() }
        )
    ) { mutableStateOf(emptySet<String>()) }
    // 工作区折叠状态：按工作区路径记忆；默认全部展开。
    var collapsedWorkspaces by rememberSaveable(
        stateSaver = listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() }
        )
    ) { mutableStateOf(emptySet<String>()) }
    // 工作区内分组（置顶 / 时间）折叠状态：key 为「工作区路径|分组 key」，各工作区互不影响；默认全部展开。
    var collapsedGroupKeys by rememberSaveable(
        stateSaver = listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() }
        )
    ) { mutableStateOf(emptySet<String>()) }
    val groupsByWorkspace = remember(workspaceSessionGroups) {
        val now = System.currentTimeMillis()
        workspaceSessionGroups.associate { group ->
            group.workspace.path to buildList {
                val pinned = group.sessions.filter { it.isPinned }
                val unpinned = group.sessions.filterNot { it.isPinned }
                if (pinned.isNotEmpty()) add(SessionGroup("pinned", pinned))
                addAll(buildSessionGroups(unpinned, now))
            }
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize()
    ) {
        // 插件会话：不混入工作区分组，固定放在本机会话之上；组内顺序保持插件返回顺序。
        pluginSessionGroups.forEach { pluginGroup ->
            item(key = "plugin-group-${pluginGroup.pluginId}", contentType = "group-header") {
                SettingsGroupHeader(text = pluginGroup.pluginName)
            }
            itemsIndexed(
                items = pluginGroup.sessions,
                key = { _, pluginSession -> "plugin-session-${pluginSession.id}" },
                contentType = { _, _ -> "plugin-session" }
            ) { index, pluginSession ->
                Column(
                    modifier = Modifier.animateItem(
                        fadeInSpec = motionTween<Float>(Motion.Base),
                        fadeOutSpec = motionTween<Float>(Motion.Fast),
                        placementSpec = motionTween<IntOffset>(Motion.Base)
                    )
                ) {
                    if (index > 0) SettingsDivider()
                    ChatSessionRow(
                        session = pluginSession.asChatSession(),
                        selected = !selectionMode && currentPluginSessionId == pluginSession.id,
                        isExecuting = pluginSession.running,
                        onClick = { onSelectPluginSession(pluginSession) },
                        onLongClick = { onLongClickPluginSession(pluginSession) }
                    )
                }
            }
        }

        // 每个分组占一个 item、组内 forEach 全量渲染会让 LazyColumn 失去惰性：
        // 会话较多时，一个 item 就要组合上百行。工作区头、子分组头与会话各自成 item。
        workspaceSessionGroups.forEach { group ->
            val wsPath = group.workspace.path
            val wsCollapsed = wsPath in collapsedWorkspaces
            val isCurrentWorkspace = wsPath == currentWorkspacePath
            item(key = "workspace-$wsPath", contentType = "workspace-header") {
                CollapsibleGroupHeader(
                    text = group.workspace.displayLabel,
                    expanded = !wsCollapsed,
                    onToggle = {
                        collapsedWorkspaces = if (wsCollapsed) {
                            collapsedWorkspaces - wsPath
                        } else {
                            collapsedWorkspaces + wsPath
                        }
                    },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isCurrentWorkspace) {
                                Text(
                                    text = stringResource(R.string.workspace_session_group_current),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(t.xs))
                            }
                            Text(
                                text = stringResource(R.string.session_group_count, group.sessions.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            }
            if (!wsCollapsed) {
                val subGroups = groupsByWorkspace[wsPath].orEmpty()
                if (subGroups.isEmpty()) {
                    item(key = "workspace-empty-$wsPath", contentType = "group-empty") {
                        Text(
                            text = stringResource(R.string.workspace_session_group_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.padding(start = t.xl, end = t.lg, bottom = t.sm)
                        )
                    }
                }
                subGroups.forEach { subGroup ->
                    val scopedGroupKey = "$wsPath|${subGroup.groupKey}"
                    val collapsed = scopedGroupKey in collapsedGroupKeys
                    val selectedInGroup = if (selectionMode) {
                        subGroup.sessions.count { it.id in selectedSessionIds }
                    } else 0
                    item(key = "workspace-group-$scopedGroupKey", contentType = "group-header") {
                        val label = subGroup.sessions.firstOrNull()
                            ?.let { sessionGroupLabel(subGroup.groupKey, it) } ?: ""
                        CollapsibleGroupHeader(
                            text = label,
                            expanded = !collapsed,
                            onToggle = {
                                collapsedGroupKeys = if (collapsed) {
                                    collapsedGroupKeys - scopedGroupKey
                                } else {
                                    collapsedGroupKeys + scopedGroupKey
                                }
                            },
                            modifier = Modifier.padding(start = t.sm),
                            trailing = {
                                Text(
                                    text = if (selectionMode && selectedInGroup > 0) {
                                        stringResource(
                                            R.string.session_group_selected,
                                            selectedInGroup,
                                            subGroup.sessions.size
                                        )
                                    } else {
                                        stringResource(R.string.session_group_count, subGroup.sessions.size)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                    if (!collapsed) {
                        itemsIndexed(
                            items = subGroup.sessions,
                            key = { _, session -> "workspace-session-${session.id}" },
                            contentType = { _, _ -> "session" }
                        ) { index, session ->
                            Column(
                                modifier = Modifier
                                    .padding(start = t.sm)
                                    .animateItem(
                                        fadeInSpec = motionTween<Float>(Motion.Base),
                                        fadeOutSpec = motionTween<Float>(Motion.Fast),
                                        placementSpec = motionTween<IntOffset>(Motion.Base)
                                    )
                            ) {
                                if (index > 0) {
                                    if (subGroup.groupKey == "pinned") Spacer(Modifier.height(t.sm)) else SettingsDivider()
                                }
                                val state = agentStates[session.id]
                                val isExecuting = state is AgentUIState.Loading || state is AgentUIState.Streaming
                                val subSessions = subSessionsByParent[session.id].orEmpty()
                                val expanded = session.id in expandedIds
                                val subSelectedCount = subSessions.count { it.id in selectedSessionIds }
                                ChatSessionRow(
                                    session = session,
                                    selected = if (selectionMode) false else session.id == currentSessionId,
                                    isExecuting = isExecuting,
                                    awaitingPermission = session.id in awaitingPermissionSessionIds,
                                    awaitingQuestion = session.id in awaitingQuestionSessionIds,
                                    selectionMode = selectionMode,
                                    checked = session.id in selectedSessionIds,
                                    triState = if (subSessions.isEmpty()) null else {
                                        when {
                                            subSelectedCount == subSessions.size -> ToggleableState.On
                                            subSelectedCount > 0 -> ToggleableState.Indeterminate
                                            else -> ToggleableState.Off
                                        }
                                    },
                                    onCheckedChange = { onToggleSelectSession(session) },
                                    onClick = {
                                        if (selectionMode) {
                                            onToggleSelectSession(session)
                                        } else {
                                            onSelect(session)
                                        }
                                    },
                                    onLongClick = {
                                        if (selectionMode) {
                                            onToggleSelectSession(session)
                                        } else {
                                            onLongClick(session)
                                        }
                                    },
                                    trailing = if (subSessions.isEmpty()) null else {
                                        {
                                            SubAgentExpandToggle(
                                                expanded = expanded,
                                                count = subSessions.size,
                                                onToggle = {
                                                    expandedIds = if (expanded) {
                                                        expandedIds - session.id
                                                    } else {
                                                        expandedIds + session.id
                                                    }
                                                }
                                            )
                                        }
                                    }
                                )
                                AnimatedVisibility(
                                    visible = expanded,
                                    enter = expandEnter(from = Alignment.Top),
                                    exit = expandExit(towards = Alignment.Top)
                                ) {
                                    Column {
                                        subSessions.forEach { sub ->
                                            val subState = agentStates[sub.id]
                                            Row(modifier = Modifier.padding(start = t.lg)) {
                                                ChatSessionRow(
                                                    session = sub,
                                                    selected = if (selectionMode) false else sub.id == currentSessionId,
                                                    isExecuting = subState is AgentUIState.Loading ||
                                                        subState is AgentUIState.Streaming,
                                                    awaitingPermission = sub.id in awaitingPermissionSessionIds,
                                                    selectionMode = selectionMode,
                                                    checked = sub.id in selectedSessionIds,
                                                    onCheckedChange = { onToggleSelectSession(sub) },
                                                    onClick = {
                                                        if (selectionMode) {
                                                            onToggleSelectSession(sub)
                                                        } else {
                                                            onSelect(sub)
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (selectionMode) {
                                                            onToggleSelectSession(sub)
                                                        } else {
                                                            onLongClick(sub)
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Tab0 底部搜索框：复用设置页的胶囊搜索框，非空时带清除按钮。 */
@Composable
internal fun ChatSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.chat_search_hint)
) {
    ModelSearchField(
        query = query,
        onQueryChange = onQueryChange,
        placeholder = placeholder,
        modifier = modifier.fillMaxWidth(),
        iconKey = "drawer.search",
        trailing = if (query.isEmpty()) null else {
            {
                IconButton(onClick = onClear, modifier = Modifier.size(24.dp)) {
                    ThemeIcon(
                        key = "drawer.clearSearch",
                        imageVector = FeatherIcons.X,
                        contentDescription = stringResource(R.string.chat_search_clear),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    )
}

/** 搜索结果区：加载中 / 无结果 / 命中列表三态。 */
@Composable
internal fun ChatSearchResults(
    state: ChatSearchState,
    onOpenHit: (ChatSearchHit) -> Unit
) {
    val t = LocalUIDensityTokens.current
    when {
        state.hits.isEmpty() && state.loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                DrawerProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        state.hits.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.chat_search_no_result),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = t.md)
                )
            }
        }
        else -> {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.hits, key = { it.messageId }) { hit ->
                    ChatSearchResultRow(
                        hit = hit,
                        query = state.query,
                        onClick = { onOpenHit(hit) }
                    )
                    SettingsDivider()
                }
            }
        }
    }
}

/** 单条搜索结果行：会话标题 + 命中片段（关键词高亮），点击跳转并定位。 */
@Composable
internal fun ChatSearchResultRow(
    hit: ChatSearchHit,
    query: String,
    onClick: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(t.rMd))
            .clickable(onClick = onClick)
            .padding(horizontal = t.lg, vertical = t.sm)
    ) {
        Text(
            text = hit.sessionTitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = highlightSnippet(
                snippet = hit.snippet,
                query = query,
                highlight = SpanStyle(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 把片段中所有命中词标为高亮样式。 */
private fun highlightSnippet(snippet: String, query: String, highlight: SpanStyle): AnnotatedString =
    buildAnnotatedString {
        append(snippet)
        if (query.isBlank()) return@buildAnnotatedString
        var start = 0
        while (true) {
            val index = snippet.indexOf(query, start, ignoreCase = true)
            if (index < 0) break
            addStyle(highlight, index, index + query.length)
            start = index + query.length
        }
    }

/** 会话行尾的子代理展开开关：显示数量与箭头，自己消费点击，不触发整行选中。 */
@Composable
private fun SubAgentExpandToggle(
    expanded: Boolean,
    count: Int,
    onToggle: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(t.rPill))
            .clickable(onClick = onToggle)
            .padding(horizontal = t.sm, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ExpandableChevronIcon(
            expanded = expanded,
            style = ChevronRotationStyle.RIGHT_DOWN,
            contentDescription = stringResource(
                if (expanded) R.string.drawer_collapse_subagents else R.string.drawer_expand_subagents
            ),
            size = 16.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 侧栏底部角色入口（issue #271 / #442 / #456）：头像 + 角色名 + 当前实际所在工作区，点击打开角色切换抽屉。
 * 副标题始终取上层传入的当前工作区显示名（别名优先），不读角色绑定值——绑定已不影响会话落点，
 * 绑定关系只在角色抽屉里展示。选「不切换工作区」后工作区未变，这里也应跟随实际工作区走。
 */
@Composable
private fun DrawerRoleRow(
    role: Role?,
    currentWorkspaceLabel: String,
    onClick: () -> Unit
) {
    SettingsRow(
        title = role?.name ?: stringResource(R.string.chat_role_default),
        subtitle = if (currentWorkspaceLabel.isBlank()) {
            stringResource(R.string.chat_role_workspace_follow)
        } else {
            stringResource(R.string.chat_role_workspace_bound, currentWorkspaceLabel)
        },
        onClick = onClick,
        leading = {
            RoleAvatar(role = role, size = 20.dp)
        }
    )
}
