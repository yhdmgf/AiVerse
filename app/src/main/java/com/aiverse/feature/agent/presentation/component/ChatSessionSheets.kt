package com.aiverse.feature.agent.presentation.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import com.aiverse.core.util.TEXT_EXTS
import com.aiverse.core.util.extToMimeType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.feature.agent.domain.model.ChatSession
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.domain.newmodel.PluginUiEntry
import com.aiverse.feature.plugins.presentation.pluginPageIcon
import com.aiverse.feature.workspace.domain.FileAccessProvider
import com.aiverse.feature.workspace.domain.FileEntry
import compose.icons.FeatherIcons
import compose.icons.feathericons.CheckSquare
import compose.icons.feathericons.Download
import compose.icons.feathericons.Edit2
import compose.icons.feathericons.Trash2
import androidx.compose.ui.res.stringResource
import com.aiverse.R
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

/**
 * 会话行长按弹出的功能菜单：置顶 / 重命名 / 导出 / 删除。底部 sheet 样式参照 git 分支的 RefActionSheet。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionActionSheet(
    session: ChatSession,
    pluginEntries: List<PluginUiEntry>,
    languageTag: String,
    onOpenPage: (PluginPage, String) -> Unit,
    onRunAction: (PluginUiEntry, String) -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onBatchSelect: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    isExternal: Boolean = false
) {
    val t = LocalUIDensityTokens.current
    val sheetState = rememberModalBottomSheetState()
    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = t.xl)
        ) {
            Text(
                text = session.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = t.lg)
                    .padding(bottom = t.md)
            )
            SheetActionRow(
                icon = Icons.Outlined.PushPin,
                label = stringResource(if (session.isPinned) R.string.chat_unpin_session else R.string.chat_pin_session),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = {
                    onDismiss()
                    onTogglePin()
                }
            )
            SheetActionRow(
                icon = FeatherIcons.Edit2,
                label = stringResource(R.string.common_rename),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = {
                    onDismiss()
                    onRename()
                }
            )
            if (!isExternal) {
                SheetActionRow(
                    icon = FeatherIcons.Download,
                    label = stringResource(R.string.chat_export_session),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        onDismiss()
                        onExport()
                    }
                )
                SheetActionRow(
                    icon = FeatherIcons.CheckSquare,
                    label = stringResource(R.string.chat_batch_select),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        onDismiss()
                        onBatchSelect()
                    }
                )
            }
            SheetActionRow(
                icon = FeatherIcons.Trash2,
                label = stringResource(R.string.common_delete),
                tint = MaterialTheme.colorScheme.error,
                onClick = {
                    onDismiss()
                    onDelete()
                }
            )
            // 会话菜单的插件入口（chat.session.menu）：把当前会话 id 交给插件页 / handler。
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
                            val page = entry.page
                            if (page != null) onOpenPage(page, session.id)
                            else onRunAction(entry, session.id)
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    Surface(onClick = onClick, color = Color.Transparent) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = t.lg, vertical = t.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = tint
            )
            Spacer(Modifier.width(t.lg))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = tint
            )
        }
    }
}

/** 文件「属性」抽屉：类型 / 大小 / 位置 / 修改时间 / 权限。文件夹大小由父层在 IO 后台递归统计后回填。
 *  与具体树节点解耦：文件树长按菜单与全屏查看器菜单共用同一套展示。 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun FilePropertiesSheet(
    entry: FileEntry,
    path: String,
    displayName: String,
    onDismiss: () -> Unit,
    onLoadDirectoryInfo: (String, (DirectoryInfo?) -> Unit) -> Unit
) {
    val t = LocalUIDensityTokens.current
    var dirInfo by remember(path) { mutableStateOf<DirectoryInfo?>(null) }
    var dirLoaded by remember(path) { mutableStateOf(false) }
    LaunchedEffect(path) {
        if (entry.isDirectory) {
            onLoadDirectoryInfo(path) { info ->
                dirInfo = info
                dirLoaded = true
            }
        }
    }
    val sizeText = if (entry.isDirectory) {
        val info = dirInfo
        when {
            info != null -> stringResource(
                R.string.file_properties_folder_size,
                info.fileCount,
                formatFileSize(info.totalSize)
            )
            dirLoaded -> stringResource(R.string.file_properties_unknown)
            else -> stringResource(R.string.file_properties_size_calculating)
        }
    } else {
        formatFileSize(entry.size)
    }
    val typeText = if (entry.isDirectory) {
        stringResource(R.string.file_properties_type_directory)
    } else {
        val name = entry.name
        // 纯文本类扩展名刻意不收进 EXT_MIME_TYPES，这里按属性「类型」语义归成 text/plain。
        if (name.substringAfterLast('.') in TEXT_EXTS) "text/plain"
        else extToMimeType(name) ?: "application/octet-stream"
    }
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
                text = displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = t.lg)
                    .padding(bottom = t.md)
            )
            PropertyRow(
                label = stringResource(R.string.file_properties_type),
                value = typeText
            )
            PropertyRow(
                label = stringResource(R.string.file_properties_size),
                value = sizeText
            )
            PropertyRow(
                label = stringResource(R.string.file_properties_location),
                value = path
            )
            val modifiedPattern = stringResource(R.string.file_properties_modified_format)
            // 格式化器只依赖 lastModified 与格式字符串，重组不重复 new SimpleDateFormat。
            val modifiedText = remember(entry.lastModified, modifiedPattern) {
                SimpleDateFormat(modifiedPattern, Locale.getDefault()).format(Date(entry.lastModified))
            }
            PropertyRow(
                label = stringResource(R.string.file_properties_modified),
                value = modifiedText
            )
            if (entry.permissions.isNotBlank()) {
                PropertyRow(
                    label = stringResource(R.string.file_properties_permissions),
                    value = entry.permissions
                )
            }
        }
    }
}

/** 属性抽屉的一行：label 左侧弱化色、value 右侧常规色；label 列宽为密度缩放的基准 96dp（结构性最小宽度）。 */
@Composable
private fun PropertyRow(label: String, value: String) {
    val t = LocalUIDensityTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = t.lg, vertical = t.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(t.scale(96))
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/** 文件大小展示：GB/MB/KB 统一保留 1 位小数，B 原样。属性抽屉专用口径（不与附件/镜像下载的 formatBytes 合并）。 */
private fun formatFileSize(bytes: Long): String {
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.1f KB", bytes / kb)
        else -> "$bytes B"
    }
}

/** 目录属性统计：总大小（字节）与文件个数。文件夹「大小」由持有数据层的父层在 IO 后台统计后回填。 */
data class DirectoryInfo(val totalSize: Long, val fileCount: Int)

/** 递归统计目录总大小与文件个数（含全部子目录）。[FileAccessProvider.listFiles] 同步阻塞，调用方须在 IO 线程执行。
 * 深度上限 [MAX_DIRECTORY_INFO_DEPTH] 防符号链接成环导致无限递归；失败返回 null（展示层回退「未知」）。 */
internal fun loadDirectoryInfoSync(fileAccess: FileAccessProvider, path: String): DirectoryInfo? =
    runCatching {
        var totalSize = 0L
        var fileCount = 0
        fun walk(dir: String, depth: Int) {
            if (depth >= MAX_DIRECTORY_INFO_DEPTH) return
            for (entry in fileAccess.listFiles(dir)) {
                val child = if (dir.endsWith("/")) dir + entry.name else "$dir/${entry.name}"
                if (entry.isDirectory) walk(child, depth + 1) else {
                    totalSize += entry.size
                    fileCount++
                }
            }
        }
        walk(path, 0)
        DirectoryInfo(totalSize, fileCount)
    }.getOrNull()

/** 目录属性递归统计的深度上限：足够覆盖实际工程深度，同时防止符号链接成环导致的无限递归。 */
private const val MAX_DIRECTORY_INFO_DEPTH = 64

/** 侧边栏会话分组：同一时间组（今天 / 昨天 / 7天内 / 30天内 / 月份）内的会话，按最后回复时间降序。 */
internal data class SessionGroup(
    val groupKey: String,
    val sessions: List<ChatSession>
)

/**
 * 按最后回复时间（updatedAt）降序的会话列表分组：今天 / 昨天 / 7天内 / 30天内 / 更早按月。
 */
internal fun buildSessionGroups(sessions: List<ChatSession>, now: Long): List<SessionGroup> {
    val groups = mutableListOf<SessionGroup>()
    for (session in sessions) {
        val groupKey = sessionGroupKey(session.updatedAt, now)
        val lastIndex = groups.lastIndex
        if (lastIndex >= 0 && groups[lastIndex].groupKey == groupKey) {
            groups[lastIndex] = groups[lastIndex].copy(sessions = groups[lastIndex].sessions + session)
        } else {
            groups += SessionGroup(groupKey, listOf(session))
        }
    }
    return groups
}

/** 返回会话所属分组 key；月份分组为 ISO 年月（如 2026-05），其余为固定字面量。 */
internal fun sessionGroupKey(updatedAt: Long, now: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(updatedAt).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(day, today)
    return when {
        days <= 0L -> "today"
        days == 1L -> "yesterday"
        days <= 7L -> "7d"
        days <= 30L -> "30d"
        else -> YearMonth.from(day).toString()
    }
}

@Composable
internal fun sessionGroupLabel(groupKey: String, anchorSession: ChatSession): String = when (groupKey) {
    "pinned" -> stringResource(R.string.session_group_pinned)
    "today" -> stringResource(R.string.session_group_today)
    "yesterday" -> stringResource(R.string.session_group_yesterday)
    "7d" -> stringResource(R.string.session_group_last_7_days)
    "30d" -> stringResource(R.string.session_group_last_30_days)
    else -> SimpleDateFormat(
        stringResource(R.string.session_group_month_format),
        Locale.getDefault()
    ).format(Date(anchorSession.updatedAt))
}
