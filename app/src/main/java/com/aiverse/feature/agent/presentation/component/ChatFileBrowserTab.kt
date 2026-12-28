package com.aiverse.feature.agent.presentation.component

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.aiverse.core.ui.AppDropdownMenu
import com.aiverse.core.ui.AppMenuDivider
import com.aiverse.core.ui.AppMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.aiverse.core.ui.BatchDeleteConfirmDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aiverse.core.theme.FileNameDisplay
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.FileTreeDisplayPrefs
import com.aiverse.core.theme.ThemeIcon
import com.aiverse.feature.settings.presentation.component.ModelSearchField
import com.aiverse.feature.agent.domain.model.ChatSession
import com.aiverse.feature.agent.presentation.BrowseClipboard
import com.aiverse.feature.agent.presentation.BrowseSortMode
import com.aiverse.feature.agent.presentation.FileBrowseState
import com.aiverse.feature.agent.presentation.FileTreeNode
import com.aiverse.feature.plugins.domain.session.PluginSessionSummary
import com.aiverse.feature.plugins.domain.newmodel.PluginUiEntry
import com.aiverse.feature.plugins.presentation.PluginSessionUiMapper
import com.aiverse.feature.agent.presentation.FileTreeRoot
import com.aiverse.feature.workspace.domain.RemoteServerPaths
import com.aiverse.feature.workspace.domain.WorkspacePathMapper
import com.aiverse.core.ui.ChevronRotationStyle
import com.aiverse.core.ui.ExpandableChevronIcon
import com.aiverse.core.ui.ImageSource
import com.aiverse.core.ui.ImageViewerItem
import com.aiverse.core.ui.ImageViewerRequest
import com.aiverse.core.ui.LocalImageViewer
import com.aiverse.core.ui.ViewerOrigin
import com.aiverse.core.ui.containerOsLogo
import com.aiverse.core.ui.isPreviewableImagePath
import compose.icons.FeatherIcons
import compose.icons.feathericons.CheckSquare
import compose.icons.feathericons.Copy
import compose.icons.feathericons.Download
import compose.icons.feathericons.Edit2
import compose.icons.feathericons.Eye
import compose.icons.feathericons.FilePlus
import compose.icons.feathericons.Folder
import compose.icons.feathericons.FolderPlus
import compose.icons.feathericons.HardDrive
import compose.icons.feathericons.MoreHorizontal
import compose.icons.feathericons.Plus
import compose.icons.feathericons.RefreshCw
import compose.icons.feathericons.Server
import compose.icons.feathericons.Search
import compose.icons.feathericons.Send
import compose.icons.feathericons.Trash2
import compose.icons.feathericons.X
import compose.icons.feathericons.Check
import compose.icons.feathericons.CornerUpRight
import compose.icons.feathericons.Share2
import compose.icons.feathericons.Upload
import androidx.compose.ui.res.stringResource
import com.aiverse.R
import kotlinx.coroutines.delay

/**
 * Tab1：当前工作区的文件树。从工作区根就地展开，缩进表示层级；
 * 仅「单行横向滚动」档每行共享同一横向滚动，路径过深时左右滑动查看完整名称，不再截断成省略号；
 * 其余档位（最多两行 / 单行省略号）行宽取容器宽度，文本按档位换行或省略号截断。
 * 新建文件/文件夹通过长按目录（含工作区根）行的菜单发起。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FileBrowserTab(
    state: FileBrowseState,
    fileTreePrefs: FileTreeDisplayPrefs,
    browseSort: BrowseSortMode,
    onBrowseSortChange: (BrowseSortMode) -> Unit,
    onCollapseToPath: (String) -> Unit,
    onToggleShowHiddenFiles: (Boolean) -> Unit,
    expandedPaths: Set<String>,
    expandingPath: String?,
    fileOpPaths: Set<String>,
    clipboard: BrowseClipboard?,
    onToggleExpand: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onOpenWith: (String) -> Unit,
    onRefresh: () -> Unit,
    onCreateFile: (String, String) -> Unit,
    onCreateFolder: (String, String) -> Unit,
    onSearchFiles: (String, String, (List<FileTreeNode>) -> Unit) -> Unit = { _, _, onResult -> onResult(emptyList()) },
    onRenameEntry: (String, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onCopyEntry: (String, String) -> Unit,
    onCutEntry: (String, String) -> Unit,
    onPasteEntry: (String, (Boolean) -> Unit) -> Unit,
    onClearClipboard: () -> Unit,
    workspaceName: String,
    onAddLocalFolder: (Uri) -> Unit,
    onRemoveLocalFolder: (String) -> Unit,
    onUploadFiles: (String, List<Uri>) -> Unit,
    onUploadFolder: (String, Uri) -> Unit,
    onShareEntries: (Set<String>) -> Unit,
    onSendSelectionToChat: (Set<String>) -> Unit,
    onExportEntries: (Set<String>, Uri) -> Unit,
    onImportFiles: (List<Uri>, String) -> Unit,
    onCopyEntries: (Set<String>) -> Unit,
    onCutEntries: (Set<String>) -> Unit,
    onPasteEntries: (String) -> Unit,
    batchCut: Set<String> = emptySet(),
    onClearBatchCut: () -> Unit,
    pluginEntries: List<PluginUiEntry>,
    pluginLanguageTag: String,
    onPluginRunAction: (PluginUiEntry, String, Boolean) -> Unit,
    onBatchDelete: (String) -> Unit,
    onLoadDirectoryInfo: (String, (DirectoryInfo?) -> Unit) -> Unit
) {
    val t = LocalUIDensityTokens.current
    // 编辑模式：点击编辑按钮进入，行前置复选框可勾选；选中后可批量分享/导出/移动/删除
    var editMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 用户手动取消的后代（从选中文件夹的整体选中中排除），用于文件夹半选态
    var unselectedFromFolders by remember { mutableStateOf<Set<String>>(emptySet()) }
    val inSelectionMode = editMode
    // 导出待处理路径（单条或批量），SAF 回调后用
    var exportPendingPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    // 批量动作完成后统一退出选择态：清空勾选并回到浏览态，避免复选框残留、点文件变成勾选。
    fun exitSelection() {
        selectedPaths = emptySet()
        unselectedFromFolders = emptySet()
        editMode = false
    }
    // 导入目标目录：工作区根
    val workspaceRoot = (state as? FileBrowseState.Success)?.nodes?.firstOrNull()?.path ?: "~/workspace"
    // 根行 ⋯ 菜单可见性
    var showRootMenu by remember { mutableStateOf(false) }
    // 搜索：⋯ 菜单打开后按文件名过滤当前可见节点
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    // 面包屑焦点目录：默认工作区根，展开任意根/目录时跟随，点上级折回
    var focusPath by remember { mutableStateOf(workspaceRoot) }
    // SSH 根搜索是递归的，结果异步回来；工作区/容器仍用下面本地过滤。
    var remoteSearchHits by remember { mutableStateOf<List<FileTreeNode>>(emptyList()) }
    var remoteSearchLoading by remember { mutableStateOf(false) }
    val remoteSearchScope = focusPath.takeIf { it.startsWith(RemoteServerPaths.PREFIX) }
    val remoteSearchActive = searchActive && searchQuery.isNotBlank() && remoteSearchScope != null
    LaunchedEffect(searchActive, searchQuery, remoteSearchScope) {
        if (!remoteSearchActive || remoteSearchScope == null) {
            remoteSearchHits = emptyList()
            remoteSearchLoading = false
            return@LaunchedEffect
        }
        val requested = searchQuery
        remoteSearchLoading = true
        onSearchFiles(remoteSearchScope, requested) { hits ->
            // 查询已变时丢弃旧结果，避免慢函数返回覆盖新搜索。
            if (searchQuery == requested) {
                remoteSearchHits = hits
                remoteSearchLoading = false
            }
        }
    }
    // 上传时记住长按的目标目录；系统选择器回调时目标目录行可能已被刷新，不能用菜单节点。
    var uploadTarget by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    // 「+」添加本机文件夹：系统目录选择器，选中后持久化授权并登记为文件树根。
    val localFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            onAddLocalFolder(uri)
        }
    }
    val uploadFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val target = uploadTarget
        uploadTarget = null
        if (target != null && uris.isNotEmpty()) onUploadFiles(target, uris)
    }
    val uploadFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val target = uploadTarget
        uploadTarget = null
        if (target != null && uri != null) onUploadFolder(target, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onImportFiles(uris, workspaceRoot)
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null && exportPendingPaths.isNotEmpty()) {
            onExportEntries(exportPendingPaths, uri)
            exitSelection()
        }
        exportPendingPaths = emptySet()
    }
    var creating by remember { mutableStateOf<CreateTarget?>(null) }
    var menuNode by remember { mutableStateOf<FileTreeNode?>(null) }
    var pendingRename by remember { mutableStateOf<FileTreeNode?>(null) }
    var pendingDelete by remember { mutableStateOf<FileTreeNode?>(null) }
    // 「属性」抽屉待展示节点：菜单先收再弹，复用 onRename/onDelete 的过渡模式。
    var pendingProps by remember { mutableStateOf<FileTreeNode?>(null) }
    // 多选批量删除二次确认弹窗可见性（复用设置页 BatchDeleteConfirmDialog 模式）
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    // 批量删除时是否连带删除「子项全选、目录本身未勾选」的父文件夹，默认不勾选。
    var deleteParentFolders by remember { mutableStateOf(false) }
    val hScroll = rememberScrollState()
    val browseNodes = (state as? FileBrowseState.Success)?.nodes.orEmpty()
    fun isSelected(path: String): Boolean =
        path in selectedPaths ||
            (selectedPaths.any { f -> f != path && path.startsWith("$f/") } && path !in unselectedFromFolders)
    fun descendantsOf(path: String): Set<String> = browseNodes
        .filter { it.path == path || it.path.startsWith("$path/") }
        .map { it.path }.toSet()
    fun directChildrenOf(path: String, depth: Int): List<FileTreeNode> = browseNodes
        .filter { it.depth == depth + 1 && it.path.startsWith("$path/") }
    // 嵌套去重：祖先与后代同时显式选中时只保留祖先，避免重复删除。
    fun collapseNested(paths: Set<String>): Set<String> =
        paths.filter { p -> paths.none { q -> q != p && p.startsWith("$q/") } }.toSet()
    // 子项全部选中、但目录本身未显式勾选的父文件夹：默认保留，确认弹窗可勾选连带删除。
    fun fullySelectedParents(): List<FileTreeNode> =
        browseNodes.filter { node ->
            node.entry.isDirectory &&
                node.path !in selectedPaths &&
                directChildrenOf(node.path, node.depth).let { kids ->
                    kids.isNotEmpty() && kids.all { isSelected(it.path) }
                }
        }
    // 选择态：0 未选 / 1 全选 / 2 部分（仅文件夹）
    fun selectionStateOf(node: FileTreeNode): Int {
        if (!node.entry.isDirectory) return if (isSelected(node.path)) 1 else 0
        val children = directChildrenOf(node.path, node.depth)
        if (children.isEmpty()) return if (isSelected(node.path)) 1 else 0
        val selCount = children.count { isSelected(it.path) }
        return when {
            selCount == 0 -> 0
            selCount == children.size -> 1
            else -> 2
        }
    }
    fun toggleSelect(node: FileTreeNode) {
        // 根节点不参与多选勾选：避免把整个远程服务器/本机文件夹带入批量删除、分享或复制
        if (node.root is FileTreeRoot.LocalFolder || node.root is FileTreeRoot.RemoteServer) return
        val kids = descendantsOf(node.path)
        if (node.entry.isDirectory) {
            val children = directChildrenOf(node.path, node.depth)
            val allSel = children.isNotEmpty() && children.all { isSelected(it.path) }
            if (allSel) {
                // 全选 → 取消全部（文件夹 + 所有后代）
                selectedPaths = selectedPaths - kids
                unselectedFromFolders = unselectedFromFolders - kids
            } else {
                // 未选 / 部分 → 全选文件夹（后代经祖先推断全部高亮）
                selectedPaths = selectedPaths + node.path
                unselectedFromFolders = unselectedFromFolders - kids
            }
        } else {
            if (isSelected(node.path)) {
                selectedPaths = selectedPaths - node.path
                unselectedFromFolders = unselectedFromFolders + node.path
            } else {
                selectedPaths = selectedPaths + node.path
                unselectedFromFolders = unselectedFromFolders - node.path
            }
        }
    }
    // 搜索过滤后的可见节点：SSH 根递归搜索用异步结果，其余只按名称过滤当前可见节点。
    // 「显示隐藏文件」同时作用于目录树与 SSH 搜索结果；路径中任一段以点开头即视为隐藏，
    // 这样已展开的隐藏目录里的子项也不会漏出来。
    fun isHiddenNode(node: FileTreeNode): Boolean = node.path
        .split('/')
        .any { it.length > 1 && it.startsWith(".") }
    val searchNodes = if (remoteSearchActive) remoteSearchHits else browseNodes
    val visibleNodes = searchNodes.filter { node ->
        (fileTreePrefs.showHiddenFiles || !isHiddenNode(node)) &&
            (searchQuery.isBlank() || node.displayName.contains(searchQuery, ignoreCase = true))
    }
    val imageViewer = LocalImageViewer.current
    // 文件树点图片时按当前可见顺序收集同目录图片，连成画廊（issue #775）；找不到兄弟节点时返回
    // false，调用方退回原来的 onOpenFile 单图路径，避免行为退化。
    fun openImageGallery(node: FileTreeNode): Boolean {
        val parent = node.path.substringBeforeLast('/', missingDelimiterValue = "")
        val siblings = visibleNodes.filter { candidate ->
            !candidate.entry.isDirectory &&
                candidate.path.substringBeforeLast('/', missingDelimiterValue = "") == parent &&
                isPreviewableImagePath(candidate.path)
        }
        val index = siblings.indexOfFirst { it.path == node.path }
        if (index < 0) return false
        imageViewer.show(
            ImageViewerRequest(
                items = siblings.map { sibling ->
                    ImageViewerItem(
                        sources = listOf(ImageSource.ContainerPath(sibling.path)),
                        title = sibling.entry.name
                    )
                },
                initialIndex = index,
                origin = ViewerOrigin.FILE_TREE
            )
        )
        return true
    }
    // 多选「全选/取消全选」：对当前可见的所有文件（非目录）切换选择
    fun toggleSelectAll() {
        val filePaths = visibleNodes.filter { !it.entry.isDirectory }.map { it.path }.toSet()
        val allSelected = filePaths.isNotEmpty() && filePaths.all { isSelected(it) }
        selectedPaths = if (allSelected) emptySet() else filePaths
        unselectedFromFolders = emptySet()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部操作栏：面包屑（当前路径 + 点上级返回）+ 剪贴板/操作中指示 + ⋯ 菜单。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = t.xs, vertical = t.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FileTreeBreadcrumb(
                    focusPath = focusPath,
                    workspaceRoot = workspaceRoot,
                    rootLabel = workspaceName.ifBlank { stringResource(R.string.file_browser_title) },
                    onNavigate = { path ->
                        focusPath = path
                        onCollapseToPath(path)
                    },
                    modifier = Modifier.weight(1f)
                )
                clipboard?.let { clip ->
                    ClipboardIndicator(
                        clipboard = clip,
                        onClear = onClearClipboard
                    )
                }
                if (fileOpPaths.isNotEmpty()) {
                    DrawerProgressIndicator(
                        modifier = Modifier.padding(horizontal = t.xs).size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (editMode) {
                    TextButton(
                        onClick = { exitSelection() },
                        contentPadding = PaddingValues(horizontal = t.sm, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(stringResource(R.string.common_done))
                    }
                }
                // 「+」添加本机文件夹作为独立文件树根。
                IconButton(
                    onClick = { localFolderLauncher.launch(null) },
                    modifier = Modifier.size(32.dp)
                ) {
                    ThemeIcon(
                        key = "drawer.addFolder",
                        imageVector = FeatherIcons.Plus,
                        contentDescription = stringResource(R.string.file_browser_add_folder),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                // 根行工具收进 ⋯ 菜单：新建/导入/搜索/显示隐藏/编辑/刷新 + 排序方式。
                Box {
                    IconButton(
                        onClick = { showRootMenu = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = FeatherIcons.MoreHorizontal,
                            contentDescription = stringResource(R.string.common_more),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AppDropdownMenu(
                        expanded = showRootMenu,
                        onDismissRequest = { showRootMenu = false }
                    ) {
                        AppMenuItem(
                            label = stringResource(R.string.file_browser_new_file),
                            icon = FeatherIcons.FilePlus,
                            onClick = {
                                showRootMenu = false
                                creating = CreateTarget(focusPath, CreateKind.FILE)
                            }
                        )
                        AppMenuItem(
                            label = stringResource(R.string.file_browser_new_folder),
                            icon = FeatherIcons.FolderPlus,
                            onClick = {
                                showRootMenu = false
                                creating = CreateTarget(focusPath, CreateKind.FOLDER)
                            }
                        )
                        AppMenuItem(
                            label = stringResource(R.string.file_browser_import),
                            icon = FeatherIcons.Upload,
                            onClick = {
                                showRootMenu = false
                                importLauncher.launch(arrayOf("*/*"))
                            }
                        )
                        AppMenuItem(
                            label = stringResource(R.string.file_browser_search),
                            icon = FeatherIcons.Search,
                            onClick = {
                                showRootMenu = false
                                searchActive = true
                            }
                        )
                        AppMenuItem(
                            label = stringResource(R.string.file_browser_show_hidden),
                            icon = FeatherIcons.Eye,
                            checked = fileTreePrefs.showHiddenFiles,
                            onClick = {
                                showRootMenu = false
                                onToggleShowHiddenFiles(!fileTreePrefs.showHiddenFiles)
                            }
                        )
                        AppMenuItem(
                            label = stringResource(R.string.file_browser_edit_mode),
                            icon = FeatherIcons.Edit2,
                            checked = editMode,
                            onClick = {
                                showRootMenu = false
                                editMode = !editMode
                                if (editMode) selectedPaths = emptySet()
                            }
                        )
                        AppMenuItem(
                            label = stringResource(R.string.file_browser_refresh),
                            icon = FeatherIcons.RefreshCw,
                            iconKey = "drawer.refreshFiles",
                            onClick = {
                                showRootMenu = false
                                onRefresh()
                            }
                        )
                        AppMenuDivider()
                        AppMenuItem(
                            label = stringResource(R.string.file_browser_sort_name),
                            checked = browseSort == BrowseSortMode.NAME,
                            onClick = {
                                showRootMenu = false
                                onBrowseSortChange(BrowseSortMode.NAME)
                            }
                        )
                        AppMenuItem(
                            label = stringResource(R.string.file_browser_sort_size),
                            checked = browseSort == BrowseSortMode.SIZE,
                            onClick = {
                                showRootMenu = false
                                onBrowseSortChange(BrowseSortMode.SIZE)
                            }
                        )
                        AppMenuItem(
                            label = stringResource(R.string.file_browser_sort_modified),
                            checked = browseSort == BrowseSortMode.MODIFIED,
                            onClick = {
                                showRootMenu = false
                                onBrowseSortChange(BrowseSortMode.MODIFIED)
                            }
                        )
                    }
                }
            }
            // 搜索输入：按文件名过滤当前可见节点。
            if (searchActive) {
                ModelSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = stringResource(R.string.file_browser_search_hint),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = t.md),
                    trailing = {
                        IconButton(
                            onClick = {
                                searchActive = false
                                searchQuery = ""
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = FeatherIcons.X,
                                contentDescription = stringResource(R.string.file_browser_cancel_selection),
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            }
            // 文件树主体
            Box(modifier = Modifier.weight(1f)) {
        when (state) {
            is FileBrowseState.Loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                DrawerProgressIndicator(modifier = Modifier.size(24.dp))
            }

            is FileBrowseState.Error -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = state.detail ?: stringResource(R.string.file_browser_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = t.md)
                )
            }

            is FileBrowseState.Success -> {
                val listState = rememberLazyListState()
                val textMeasurer = rememberTextMeasurer()
                val textStyle = MaterialTheme.typography.bodyMedium
                val density = LocalDensity.current
                // 缩进宽度按偏好：标准档 16dp（历史值）/ 紧凑档 10dp。
                val indentWidth = fileTreePrefs.indentDensity.indentDp.dp
                // 文件名显示档位：仅「单行横向滚动」档需要横向滚动与统一宽度预算；
                // 最多两行 / 单行省略号档行宽取容器宽度，让文本按档位换行或截断。
                val nameScrolls = fileTreePrefs.fileNameDisplay == FileNameDisplay.SINGLE_LINE_SCROLL
                // 预算最宽一行的内容宽度（固定开销 + 缩进 + 文本），供所有行取统一宽度，
                // 以实现整棵树统一横向平移（而非每行各自滚动）。
                // 仅滚动档生效；remember key 含 nameScrolls，档位切换时重算（否则切回滚动档会拿到缓存 0）。
                // 逐个 measure 在大目录下会在组合期同步跑上千次文本测量；先按「缩进 + 字符宽度权重」
                // 挑出最宽的那一行，只对它做一次真实测量。估算不精确，但这里只用来给横向滚动留够宽度。
                val maxContentPx = remember(visibleNodes, textStyle, indentWidth, nameScrolls) {
                    if (!nameScrolls) return@remember 0
                    with(density) {
                        val widest = visibleNodes.maxByOrNull { node ->
                            node.depth * 4 + node.displayName.sumOf { ch -> if (ch.code > 0x2E80) 2 else 1 }
                        } ?: return@with 0
                        val textW = textMeasurer.measure(widest.displayName, textStyle).size.width
                        (FILE_TREE_ROW_OVERHEAD.toPx() + (indentWidth * widest.depth).toPx() + textW).toInt()
                    }
                }
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val rowWidthPx = if (nameScrolls) maxOf(constraints.maxWidth, maxContentPx) else constraints.maxWidth
                    val rowWidth = with(density) { rowWidthPx.toDp() }
                    LazyColumn(
                        state = listState,
                        modifier = if (nameScrolls) Modifier.fillMaxHeight().horizontalScroll(hScroll)
                        else Modifier.fillMaxHeight()
                    ) {
                        items(visibleNodes, key = { it.path }) { node ->
                            val selState = selectionStateOf(node)
                            FileTreeRow(
                                node = node,
                                rowWidth = rowWidth,
                                fileTreePrefs = fileTreePrefs,
                                expanding = node.entry.isDirectory && node.path == expandingPath,
                                busy = node.path in fileOpPaths,
                                selectionState = selState,
                                inSelectionMode = inSelectionMode,
                                onClick = {
                                    when {
                                        batchCut.isNotEmpty() && node.entry.isDirectory -> onPasteEntries(node.path)
                                        // 编辑模式：文件夹→进入查看，文件→勾选
                                        inSelectionMode && node.entry.isDirectory -> onToggleExpand(node.path)
                                        inSelectionMode -> toggleSelect(node)
                                        node.entry.isDirectory -> {
                                            onToggleExpand(node.path)
                                            // 焦点跟随任意根/目录：顶部「新建」与 SSH 搜索都按当前焦点作用域。
                                            focusPath = node.path
                                        }
                                        else -> {
                                            // 文件：焦点回到所在目录，顶部新建仍落在同一目录。
                                            focusPath = node.path.substringBeforeLast('/').ifEmpty { node.path }
                                            if (!isPreviewableImagePath(node.path) || !openImageGallery(node)) {
                                                onOpenFile(node.path)
                                            }
                                        }
                                    }
                                },
                                onLongClick = {
                                    focusPath = if (node.entry.isDirectory) {
                                        node.path
                                    } else {
                                        node.path.substringBeforeLast('/').ifEmpty { node.path }
                                    }
                                    menuNode = node
                                },
                                onToggleSelect = { toggleSelect(node) },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                    fadeOutSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                    placementSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                                )
                            )
                        }
                    }
                }
            }
        }
        if (state is FileBrowseState.Success && remoteSearchLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                DrawerProgressIndicator(modifier = Modifier.size(24.dp))
            }
        } else if (state is FileBrowseState.Success && searchActive && searchQuery.isNotBlank() && visibleNodes.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.file_browser_search_no_match),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
            }
        }
        // 多选批量操作栏：编辑模式且选中后底部单行显示分享/复制/移动/删除/更多/取消；
        // 低频的导出/全选收进「更多」；容器圆角与其他浮层保持一致。
        if (inSelectionMode && selectedPaths.isNotEmpty()) {
            var showSelectionMore by remember { mutableStateOf(false) }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(LocalUIDensityTokens.current.cardCorner),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = t.xs, vertical = t.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(t.xs)
                ) {
                    Text(
                        text = stringResource(R.string.file_browser_selected_count, selectedPaths.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = t.xs)
                    )
                    IconButton(onClick = {
                        onShareEntries(selectedPaths)
                        exitSelection()
                    }, modifier = Modifier.size(36.dp)) {
                        Icon(FeatherIcons.Share2, contentDescription = stringResource(R.string.file_browser_share), tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = {
                        onCopyEntries(selectedPaths)
                        exitSelection()
                    }, modifier = Modifier.size(36.dp)) {
                        Icon(FeatherIcons.Copy, contentDescription = stringResource(R.string.common_copy), tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = {
                        onCutEntries(selectedPaths)
                        exitSelection()
                    }, modifier = Modifier.size(36.dp)) {
                        Icon(FeatherIcons.CornerUpRight, contentDescription = stringResource(R.string.file_browser_move), tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                    }
                    // 删除：先弹二次确认，与技能/子代理/MCP/提供商/提示词页的批量删除确认保持一致。
                    IconButton(onClick = { showBatchDeleteConfirm = true }, modifier = Modifier.size(36.dp)) {
                        Icon(FeatherIcons.Trash2, contentDescription = stringResource(R.string.common_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                    // 更多：导出/全选等低频动作收进这里。
                    Box {
                        IconButton(onClick = { showSelectionMore = true }, modifier = Modifier.size(36.dp)) {
                            Icon(FeatherIcons.MoreHorizontal, contentDescription = stringResource(R.string.common_more), tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                        }
                        AppDropdownMenu(expanded = showSelectionMore, onDismissRequest = { showSelectionMore = false }) {
                            AppMenuItem(
                                label = stringResource(R.string.file_browser_export),
                                icon = FeatherIcons.Download,
                                onClick = {
                                    showSelectionMore = false
                                    exportPendingPaths = selectedPaths
                                    exportLauncher.launch("export_${System.currentTimeMillis()}.zip")
                                }
                            )
                            AppMenuItem(
                                label = stringResource(R.string.file_browser_select_all),
                                icon = FeatherIcons.CheckSquare,
                                onClick = {
                                    showSelectionMore = false
                                    toggleSelectAll()
                                }
                            )
                            // 发送至聊天：把选中项按 @引用 追加进当前会话输入框，随后收起侧栏由上层处理。
                            // 本机文件夹无法映射为工作区相对路径，全部选本机条目时隐藏该无效入口（#330）。
                            if (selectedPaths.any { !WorkspacePathMapper.isLocalFolderContainerPath(it) }) {
                                AppMenuItem(
                                    label = stringResource(R.string.file_browser_send_to_chat),
                                    icon = FeatherIcons.Send,
                                    onClick = {
                                        showSelectionMore = false
                                        onSendSelectionToChat(selectedPaths)
                                        exitSelection()
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = { selectedPaths = emptySet(); unselectedFromFolders = emptySet(); editMode = false }, modifier = Modifier.size(36.dp)) {
                        Icon(FeatherIcons.X, contentDescription = stringResource(R.string.file_browser_cancel_selection), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        // 多选批量删除二次确认：默认只删显式勾选的项；子项全选的父文件夹默认保留，
        // 仅在弹窗里明确勾选后才连带删除（#320）。
        if (showBatchDeleteConfirm) {
            val parentTargets = fullySelectedParents()
            AlertDialog(
                onDismissRequest = {
                    showBatchDeleteConfirm = false
                    deleteParentFolders = false
                },
                title = { Text(stringResource(R.string.file_browser_batch_delete_title)) },
                text = {
                    Column {
                        Text(
                            stringResource(R.string.file_browser_batch_delete_confirm, selectedPaths.size)
                        )
                        if (parentTargets.isNotEmpty()) {
                            Spacer(Modifier.height(t.sm))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = deleteParentFolders,
                                    onCheckedChange = { deleteParentFolders = it },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary,
                                        uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                                Spacer(Modifier.width(t.sm))
                                Text(
                                    stringResource(
                                        R.string.file_browser_batch_delete_parent_checkbox,
                                        parentTargets.size
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showBatchDeleteConfirm = false
                        val extra = if (deleteParentFolders) {
                            parentTargets.map { it.path }.toSet()
                        } else emptySet()
                        collapseNested(selectedPaths + extra).forEach { onBatchDelete(it) }
                        exitSelection()
                        deleteParentFolders = false
                    }) {
                        Text(
                            stringResource(R.string.common_delete),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showBatchDeleteConfirm = false
                        deleteParentFolders = false
                    }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            )
        }
        // 批量移动：有 batchCut 时底部提示点击目标目录粘贴
        if (batchCut.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = t.md, vertical = t.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.file_browser_move_cut_hint, batchCut.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onClearBatchCut() }) {
                        Text(stringResource(R.string.file_browser_cancel_selection))
                    }
                }
            }
        }
    }

    creating?.let { target ->
        FileNameInputDialog(
            title = stringResource(
                if (target.kind == CreateKind.FILE) R.string.file_browser_new_file
                else R.string.file_browser_new_folder
            ),
            confirmLabel = stringResource(R.string.common_create),
            initialName = "",
            onConfirm = { name ->
                if (target.kind == CreateKind.FILE) onCreateFile(target.parent, name)
                else onCreateFolder(target.parent, name)
                creating = null
            },
            onDismiss = { creating = null }
        )
    }

    menuNode?.let { node ->
        val root = node.root
        // 上传是从设备选择文件/文件夹写入当前目录：只对容器内目录（工作区、容器、其子目录）提供，
        // 本机文件夹本来就在设备上，不需要上传。
        val isLocalFolderPath = WorkspacePathMapper.isLocalFolderContainerPath(node.path)
        val uploadFileAction: (() -> Unit)? = if (node.entry.isDirectory && !isLocalFolderPath) {
            {
                menuNode = null
                uploadTarget = node.path
                uploadFileLauncher.launch(arrayOf("*/*"))
            }
        } else null
        val uploadFolderAction: (() -> Unit)? = if (node.entry.isDirectory && !isLocalFolderPath) {
            {
                menuNode = null
                uploadTarget = node.path
                uploadFolderLauncher.launch(null)
            }
        } else null
        val removeFolderAction: (() -> Unit)? = if (root is FileTreeRoot.LocalFolder) {
            {
                menuNode = null
                onRemoveLocalFolder(root.hostPath)
            }
        } else null
        // 应用内不便处理/不适合渲染的文件交给系统应用打开（远程先整份下载到宿主再授权分享）：
        // 对所有文件开放，仅目录不显示这一项（issue #224）。
        val openWithAction: (() -> Unit)? = if (node.entry.isDirectory) {
            null
        } else {
            {
                menuNode = null
                onOpenWith(node.path)
            }
        }
        FileTreeActionSheet(
            node = node,
            clipboard = clipboard,
            pluginEntries = pluginEntries,
            languageTag = pluginLanguageTag,
            onRunAction = onPluginRunAction,
            onUploadFile = uploadFileAction,
            onUploadFolder = uploadFolderAction,
            onOpenWith = openWithAction,
            onRemoveLocalFolder = removeFolderAction,
            onNewFile = {
                menuNode = null
                if (node.root == null && node.path !in expandedPaths) onToggleExpand(node.path)
                creating = CreateTarget(node.path, CreateKind.FILE)
            },
            onNewFolder = {
                menuNode = null
                if (node.root == null && node.path !in expandedPaths) onToggleExpand(node.path)
                creating = CreateTarget(node.path, CreateKind.FOLDER)
            },
            onRename = {
                menuNode = null
                pendingRename = node
            },
            onDelete = {
                menuNode = null
                pendingDelete = node
            },
            onCopy = {
                menuNode = null
                onCopyEntry(node.path, node.entry.name)
            },
            onCut = {
                menuNode = null
                onCutEntry(node.path, node.entry.name)
            },
            onPasteHere = {
                val target = node.path
                menuNode = null
                onPasteEntry(target) { /* 结果由调用方决定是否提示，这里保持静默 */ }
            },
            onShare = {
                menuNode = null
                onShareEntries(setOf(node.path))
            },
            onExport = {
                menuNode = null
                exportPendingPaths = setOf(node.path)
                exportLauncher.launch("export_${node.entry.name}.zip")
            },
            onSendToChat = {
                menuNode = null
                onSendSelectionToChat(setOf(node.path))
            },
            sendToChatVisible = !isLocalFolderPath,
            onProps = {
                menuNode = null
                pendingProps = node
            },
            onDismiss = { menuNode = null }
        )
    }

    pendingRename?.let { node ->
        FileNameInputDialog(
            title = stringResource(R.string.common_rename),
            confirmLabel = stringResource(R.string.common_rename),
            initialName = node.entry.name,
            onConfirm = { name ->
                onRenameEntry(node.path, name)
                pendingRename = null
            },
            onDismiss = { pendingRename = null }
        )
    }

    pendingDelete?.let { node ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.common_delete)) },
            text = {
                Text(
                    stringResource(
                        if (node.entry.isDirectory) {
                            R.string.file_browser_delete_folder_confirm
                        } else {
                            R.string.file_browser_delete_file_confirm
                        },
                        node.entry.name
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteEntry(node.path)
                    pendingDelete = null
                }) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }

    pendingProps?.let { node ->
        FilePropertiesSheet(
            entry = node.entry,
            path = node.path,
            displayName = node.displayName,
            onDismiss = { pendingProps = null },
            onLoadDirectoryInfo = onLoadDirectoryInfo
        )
    }
}

/** 文件树的一行：按 [FileTreeNode.depth] 缩进，目录带展开箭头。
 * 仅「单行横向滚动」档所有行取统一的 [rowWidth]（与外层 horizontalScroll 配合），横向滑动时整树一起平移，
 * 名称不截断、不换行；其余档位行宽取容器宽度，按档位换行（最多两行）或省略号截断。
 * 着色优先级：读取失败 > .gitignore 命中（橙）> dotfile（弱化）> 常规。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileTreeRow(
    node: FileTreeNode,
    rowWidth: Dp,
    fileTreePrefs: FileTreeDisplayPrefs,
    expanding: Boolean,
    busy: Boolean,
    selectionState: Int = 0, // 0 未选 / 1 全选 / 2 部分（仅文件夹）
    inSelectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelect: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val t = LocalUIDensityTokens.current
    // 展开加载态加最小延迟：本地模式列目录极快，避免每次展开都闪一下转圈。
    var showExpanding by remember { mutableStateOf(false) }
    LaunchedEffect(expanding) {
        if (expanding) {
            delay(180)
            showExpanding = true
        } else {
            showExpanding = false
        }
    }
    val isDotfile = node.root == null && node.entry.name.startsWith(".")
    // 弱化着色关闭时：.gitignore / dotfile 均用常规色（读取失败仍标红），图标与文本一致。
    val decorationColor: Color? = when {
        node.hasError -> MaterialTheme.colorScheme.error
        !fileTreePrefs.mutedColoring -> null
        node.ignored -> FileTreeIgnoredColor
        isDotfile -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        else -> null
    }
    val indentWidth = fileTreePrefs.indentDensity.indentDp.dp
    val fileNameDisplay = fileTreePrefs.fileNameDisplay
    Row(
        modifier = modifier
            .width(rowWidth)
            .background(if (selectionState > 0) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clip(RoundedCornerShape(t.rMd))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = t.xs + 2.dp)
            .padding(start = t.sm, end = t.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (inSelectionMode && (node.root is FileTreeRoot.LocalFolder || node.root is FileTreeRoot.RemoteServer)) {
            // 挂载根/SSH 根不参与多选：不显示复选框，用等宽占位保持右侧内容对齐
            Spacer(Modifier.width(18.dp))
            Spacer(Modifier.width(t.xs))
        }
        if (inSelectionMode && node.root !is FileTreeRoot.LocalFolder && node.root !is FileTreeRoot.RemoteServer) {
            val checked = selectionState == 1
            val partial = selectionState == 2
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(t.rXs))
                    .background(
                        if (checked || partial) MaterialTheme.colorScheme.primary else Color.Transparent
                    )
                    .border(
                        1.dp,
                        if (checked || partial) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        RoundedCornerShape(t.rXs)
                    )
                    .clickable { onToggleSelect() },
                contentAlignment = Alignment.Center
            ) {
                if (checked) {
                    Icon(
                        imageVector = FeatherIcons.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                }
                // 部分选中：蓝色实心方块无符号（仅文件夹）
            }
            Spacer(Modifier.width(t.xs))
        }
        Spacer(Modifier.width(indentWidth * node.depth))
        if (node.entry.isDirectory) {
            if (showExpanding) {
                DrawerProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                ExpandableChevronIcon(
                    expanded = node.isExpanded,
                    style = ChevronRotationStyle.RIGHT_DOWN,
                    contentDescription = stringResource(
                        if (node.isExpanded) R.string.file_browser_collapse else R.string.file_browser_expand
                    ),
                    size = 16.dp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Spacer(Modifier.width(16.dp))
        }
        Spacer(Modifier.width(t.xs))
        if (busy) {
            DrawerProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            FileTreeIcon(node = node, decorationColor = decorationColor)
        }
        Spacer(Modifier.width(t.sm))
        Text(
            text = node.displayName,
            style = MaterialTheme.typography.bodyMedium,
            color = decorationColor ?: MaterialTheme.colorScheme.onSurface,
            // 文件名显示偏好：单行横向滚动（历史默认）/ 最多两行换行 / 单行省略号。
            maxLines = if (fileNameDisplay == FileNameDisplay.TWO_LINES) 2 else 1,
            softWrap = fileNameDisplay == FileNameDisplay.TWO_LINES,
            overflow = if (fileNameDisplay == FileNameDisplay.SINGLE_LINE_ELLIPSIS) TextOverflow.Ellipsis else TextOverflow.Clip
        )
    }
}

/** 文件树行的类型图标：目录用文件夹，文件按扩展名挑选单色线性图标。容器根用「容器与镜像」列表同款图标，
 * 本机文件夹根用磁盘图标。
 * [decorationColor] 非空时统一染色（.gitignore/dotfile 弱化）。 */
@Composable
private fun FileTreeIcon(node: FileTreeNode, decorationColor: Color?) {
    val containerRoot = node.root as? FileTreeRoot.Container
    if (containerRoot != null) {
        val tint = decorationColor ?: MaterialTheme.colorScheme.primary
        val logo = containerOsLogo(containerRoot.osId)
        if (logo != null) {
            Icon(
                painter = logo,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = tint
            )
        } else {
            Icon(
                imageVector = if (containerRoot.remote) FeatherIcons.Server else FeatherIcons.HardDrive,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = tint
            )
        }
        return
    }
    if (node.root is FileTreeRoot.LocalFolder) {
        Icon(
            imageVector = FeatherIcons.HardDrive,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = decorationColor ?: MaterialTheme.colorScheme.primary
        )
        return
    }
    if (node.root is FileTreeRoot.RemoteServer) {
        Icon(
            imageVector = FeatherIcons.Server,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = decorationColor ?: MaterialTheme.colorScheme.primary
        )
        return
    }
    if (node.entry.isDirectory) {
        FileTreeIconVector(
            vector = FeatherIcons.Folder,
            decorationColor = decorationColor,
            tintFallback = MaterialTheme.colorScheme.primary
        )
        return
    }
    // 本地图片节点用小缩略图占用同一个 20dp 图标位；远程工作区 / 非图片 / 超大图 / 解码失败
    // 一律在 FileTreeThumbnail 内部回退类型图标，不发起网络、不拖慢列表。
    // 被弱化着色的条目（.gitignore 命中 / dotfile）不启用缩略图，保留弱化色语义。
    if (decorationColor == null && shouldThumbnail(node.entry)) {
        FileTreeThumbnail(
            entry = node.entry,
            modifier = Modifier.size(20.dp)
        )
        return
    }
    FileTreeIconVector(
        vector = fileTypeIconFor(node.entry.name),
        decorationColor = decorationColor,
        tintFallback = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** 文件树类型图标的统一着色出口：优先弱化色，否则按目录 / 文件语义取色。保持图标位 20dp。 */
@Composable
private fun FileTreeIconVector(vector: ImageVector, decorationColor: Color?, tintFallback: Color) {
    Icon(
        imageVector = vector,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = decorationColor ?: tintFallback
    )
}

/** .gitignore 命中条目的弱化色（橙，类 VSCode）。 */
private val FileTreeIgnoredColor = Color(0xFFCC8844)

/** 文件树一行的显示名：根节点用根标签（工作区根 `workspace` / 当前容器名），其余用条目名。 */
internal val FileTreeNode.displayName: String get() = displayNameOverride ?: root?.label ?: entry.name

/** 插件会话合成一个不落库的 [ChatSession]，仅供 [ChatSessionRow] 渲染（标题/时间）。 */
internal fun PluginSessionSummary.asChatSession(): ChatSession = PluginSessionUiMapper.toChatSession(this)

/** 文件树一行除缩进与文本外的固定宽度开销（start 8 + 箭头 16 + 4 + 图标 20 + 8 + end 12），供预算整树统一行宽。 */
private val FILE_TREE_ROW_OVERHEAD = 68.dp
