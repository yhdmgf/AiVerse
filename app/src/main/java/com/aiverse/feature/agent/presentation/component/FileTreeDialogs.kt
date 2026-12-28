package com.aiverse.feature.agent.presentation.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.outlined.Info
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import com.aiverse.core.ui.AppTextField
import com.aiverse.core.ui.dialogTextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.feature.agent.presentation.BrowseClipboard
import com.aiverse.feature.agent.presentation.FileTreeNode
import com.aiverse.feature.plugins.domain.newmodel.PluginUiEntry
import com.aiverse.feature.plugins.presentation.pluginPageIcon
import com.aiverse.feature.workspace.domain.isValidFileEntryName
import compose.icons.FeatherIcons
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.Clipboard
import compose.icons.feathericons.Copy
import compose.icons.feathericons.Download
import compose.icons.feathericons.Edit2
import compose.icons.feathericons.ExternalLink
import compose.icons.feathericons.FilePlus
import compose.icons.feathericons.FolderPlus
import compose.icons.feathericons.Send
import compose.icons.feathericons.Trash2
import compose.icons.feathericons.X
import compose.icons.feathericons.Share2
import compose.icons.feathericons.Upload
import compose.icons.feathericons.UploadCloud
import androidx.compose.ui.res.stringResource
import com.aiverse.R

/** 新建对象类型，决定确认后调创建文件还是创建文件夹。 */
internal enum class CreateKind { FILE, FOLDER }

/** 新建目标：在哪个目录（[parent]）下新建，以及新建文件还是文件夹（[kind]）。 */
internal data class CreateTarget(val parent: String, val kind: CreateKind)

/** 新建 / 重命名共用的名称输入弹窗：名称非法或与原名相同时禁用确认。 */
@Composable
internal fun FileNameInputDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            AppTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = stringResource(R.string.file_browser_name_label),
                modifier = Modifier.fillMaxWidth(),
                colors = dialogTextFieldColors()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = isValidFileEntryName(name) && name.trim() != initialName
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

/** 剪切板指示器：右上角刷新按钮旁的主题色图标，显示复制/剪切状态，点击清空。 */
@Composable
internal fun ClipboardIndicator(
    clipboard: BrowseClipboard,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClear,
        modifier = modifier.size(32.dp)
    ) {
        Icon(
            imageVector = if (clipboard.isCut) Icons.Filled.ContentCut else FeatherIcons.Copy,
            contentDescription = stringResource(
                if (clipboard.isCut) R.string.file_browser_clipboard_cut
                else R.string.file_browser_clipboard_copy
            ),
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/** 文件树顶部面包屑：显示焦点目录的相对路径段（根段为当前工作区名），点非末段「返回上级」（折叠更深层）。 */
@Composable
internal fun FileTreeBreadcrumb(
    focusPath: String,
    workspaceRoot: String,
    rootLabel: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalUIDensityTokens.current
    val segments = buildBreadcrumbSegments(focusPath, workspaceRoot, rootLabel)
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        segments.forEachIndexed { index, (label, path) ->
            if (index > 0) {
                Icon(
                    imageVector = FeatherIcons.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }
            val isLast = index == segments.lastIndex
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !isLast) { onNavigate(path) }
                    .padding(horizontal = t.xs, vertical = 2.dp)
            )
        }
    }
}

/** 把焦点目录拆成面包屑段：根段用 [rootLabel]（当前工作区名），其余为逐级目录名，携带累积路径供返回。 */
private fun buildBreadcrumbSegments(focusPath: String, workspaceRoot: String, rootLabel: String): List<Pair<String, String>> {
    val base = workspaceRoot.trimEnd('/')
    if (!focusPath.startsWith(base)) {
        // 非工作区根（如容器根）：仅显示末段名，不可导航。
        val label = focusPath.trim('/').substringAfterLast('/').ifEmpty { focusPath }
        return listOf(label to focusPath)
    }
    val rel = focusPath.removePrefix(base).trim('/')
    val parts = if (rel.isEmpty()) emptyList() else rel.split("/")
    val segments = mutableListOf<Pair<String, String>>()
    var acc = base
    segments += rootLabel to base
    for (p in parts) {
        acc = "$acc/$p"
        segments += p to acc
    }
    return segments
}

/** 文件树节点长按弹出的功能菜单：容器内目录（含工作区根）可新建与上传文件/文件夹，
 * 非根节点可复制/剪切/重命名/删除，剪切板非空时目录可「粘贴到此处」；本机文件夹根可移除。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FileTreeActionSheet(
    node: FileTreeNode,
    clipboard: BrowseClipboard?,
    pluginEntries: List<PluginUiEntry>,
    languageTag: String,
    onRunAction: (PluginUiEntry, String, Boolean) -> Unit,
    onUploadFile: (() -> Unit)?,
    onUploadFolder: (() -> Unit)?,
    onOpenWith: (() -> Unit)?,
    onRemoveLocalFolder: (() -> Unit)?,
    onNewFile: () -> Unit,
    onNewFolder: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onPasteHere: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onSendToChat: () -> Unit,
    sendToChatVisible: Boolean = true,
    onProps: () -> Unit,
    onDismiss: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = t.xl)
        ) {
            Text(
                text = node.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = t.lg)
                    .padding(bottom = t.md)
            )
            // 剪切板非空且当前节点是目录 / 根：优先提供「粘贴到此处」。
            if (clipboard != null && node.entry.isDirectory) {
                SheetActionRow(
                    icon = FeatherIcons.Clipboard,
                    label = stringResource(R.string.file_browser_paste_here),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = onPasteHere
                )
            }
            if (node.entry.isDirectory) {
                SheetActionRow(
                    icon = FeatherIcons.FilePlus,
                    label = stringResource(R.string.file_browser_new_file),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onNewFile
                )
                SheetActionRow(
                    icon = FeatherIcons.FolderPlus,
                    label = stringResource(R.string.file_browser_new_folder),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onNewFolder
                )
            }
            onUploadFile?.let { action ->
                SheetActionRow(
                    icon = FeatherIcons.Upload,
                    label = stringResource(R.string.file_browser_upload_file),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = action
                )
            }
            onUploadFolder?.let { action ->
                SheetActionRow(
                    icon = FeatherIcons.UploadCloud,
                    label = stringResource(R.string.file_browser_upload_folder),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = action
                )
            }
            onOpenWith?.let { action ->
                SheetActionRow(
                    icon = FeatherIcons.ExternalLink,
                    label = stringResource(R.string.attachment_open_external),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = action
                )
            }
            if (node.root == null) {
                SheetActionRow(
                    icon = FeatherIcons.Share2,
                    label = stringResource(R.string.file_browser_share),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onShare
                )
                SheetActionRow(
                    icon = FeatherIcons.Download,
                    label = stringResource(R.string.file_browser_export),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onExport
                )
                if (sendToChatVisible) {
                    SheetActionRow(
                        icon = FeatherIcons.Send,
                        label = stringResource(R.string.file_browser_send_to_chat),
                        tint = MaterialTheme.colorScheme.onSurface,
                        onClick = onSendToChat
                    )
                }
                SheetActionRow(
                    icon = FeatherIcons.Copy,
                    label = stringResource(R.string.common_copy),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onCopy
                )
                SheetActionRow(
                    icon = Icons.Filled.ContentCut,
                    label = stringResource(R.string.common_cut),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onCut
                )
                SheetActionRow(
                    icon = FeatherIcons.Edit2,
                    label = stringResource(R.string.common_rename),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = onRename
                )
                SheetActionRow(
                    icon = FeatherIcons.Trash2,
                    label = stringResource(R.string.common_delete),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onDelete
                )
            }
            // 「属性」：常规操作末尾（删除项之后、插件入口之前），根节点也显示。
            SheetActionRow(
                icon = Icons.Outlined.Info,
                label = stringResource(R.string.file_browser_properties),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = onProps
            )
            onRemoveLocalFolder?.let { action ->
                SheetActionRow(
                    icon = FeatherIcons.X,
                    label = stringResource(R.string.file_browser_remove_folder),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = action
                )
            }
            // 文件树长按菜单的插件入口（files.tree.menu）：只接受动作入口，把文件路径交给 handler。
            if (pluginEntries.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.plugins_slot_welcome_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = t.lg)
                        .padding(top = t.md, bottom = t.sm)
                )
                pluginEntries.forEach { entry ->
                    SheetActionRow(
                        icon = pluginPageIcon(entry.icon),
                        label = entry.title.resolve(languageTag),
                        tint = MaterialTheme.colorScheme.onSurface,
                        onClick = {
                            onDismiss()
                            onRunAction(entry, node.path, node.entry.isDirectory)
                        }
                    )
                }
            }
        }
    }
}

