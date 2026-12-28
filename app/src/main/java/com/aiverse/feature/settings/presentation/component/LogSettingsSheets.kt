package com.aiverse.feature.settings.presentation.component

import com.aiverse.core.theme.LocalUIDensityTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiverse.R
import com.aiverse.core.theme.LogLevelColors
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import com.aiverse.core.util.LogLevel
import com.aiverse.feature.settings.presentation.LogFileItem
import compose.icons.FeatherIcons
import compose.icons.feathericons.Check
import compose.icons.feathericons.Copy
import compose.icons.feathericons.Cpu
import compose.icons.feathericons.FileText
import compose.icons.feathericons.MessageSquare
import compose.icons.feathericons.Tag
import compose.icons.feathericons.Trash2

/** 精简版日志等级底部面板：仅保留标题与 6 级单选列表（移除冗长说明与底部路径）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogLevelSheet(
    current: LogLevel,
    onSelect: (LogLevel) -> Unit,
    onDismiss: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = t.lg)
        ) {
            Text(
                text = stringResource(R.string.log_level),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(t.sm))
            LogLevel.entries.forEach { level ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(level) }
                        .padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(logLevelColor(level), RoundedCornerShape(t.rPill))
                    )
                    Spacer(Modifier.width(t.md))
                    Text(
                        text = level.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (level == current) {
                        Icon(
                            FeatherIcons.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(t.xl))
        }
    }
}

/** 升级版日志文件底部面板：显示文件体积、副标题与内嵌二次确认的单文件删除。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogFileSheet(
    files: List<LogFileItem>,
    selectedFileName: String?,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    var pendingDeleteFile by remember { mutableStateOf<String?>(null) }

    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = t.lg)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = stringResource(R.string.log_files),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(t.sm))
            files.forEach { item ->
                val selected = item.fileName == selectedFileName
                val confirming = pendingDeleteFile == item.fileName
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            pendingDeleteFile = null
                            onSelect(item.fileName)
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildString {
                            append(formatLogSize(item.sizeBytes))
                            item.subLabel?.let { append(" · ").append(it) }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (selected) {
                        Icon(
                            FeatherIcons.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(horizontal = t.xs)
                                .size(18.dp)
                        )
                    }
                    if (confirming) {
                        Surface(
                            onClick = {
                                pendingDeleteFile = null
                                onDelete(item.fileName)
                            },
                            shape = RoundedCornerShape(t.rPill),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = stringResource(R.string.log_delete_file_confirm),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { pendingDeleteFile = item.fileName },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                FeatherIcons.Trash2,
                                contentDescription = stringResource(R.string.log_delete_file),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(t.xl))
        }
    }
}

/** 日志行长按操作面板：复制本条 / 含堆栈 / 仅消息 / 按 Tag 过滤 / 查看完整详情。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogLineActionsSheet(
    tag: String?,
    hasStack: Boolean,
    onCopyLine: () -> Unit,
    onCopyWithStack: () -> Unit,
    onCopyMessage: () -> Unit,
    onFilterByTag: (() -> Unit)?,
    onViewDetail: () -> Unit,
    onDismiss: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = t.lg)
        ) {
            Text(
                text = stringResource(R.string.log_copy_menu_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(t.sm))
            LogActionRow(
                icon = FeatherIcons.Copy,
                title = stringResource(R.string.log_copy_line),
                onClick = onCopyLine
            )
            if (hasStack) {
                LogActionRow(
                    icon = FeatherIcons.FileText,
                    title = stringResource(R.string.log_copy_with_stack),
                    onClick = onCopyWithStack
                )
            }
            LogActionRow(
                icon = FeatherIcons.MessageSquare,
                title = stringResource(R.string.log_copy_message),
                onClick = onCopyMessage
            )
            if (tag != null && onFilterByTag != null) {
                LogActionRow(
                    icon = FeatherIcons.Tag,
                    title = stringResource(R.string.log_filter_this_tag, tag),
                    onClick = onFilterByTag
                )
            }
            LogActionRow(
                icon = FeatherIcons.Cpu,
                title = stringResource(R.string.log_view_detail),
                onClick = onViewDetail
            )
            Spacer(Modifier.height(t.xl))
        }
    }
}

/** 可自由框选的日志完整详情弹窗。 */
@Composable
internal fun LogDetailDialog(
    text: String,
    onCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.log_detail_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                SelectionContainer {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onCopy()
                onDismiss()
            }) {
                Text(stringResource(R.string.log_copy))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close))
            }
        }
    )
}

/** 操作面板行：左侧图标 + 标题，整行可点击。 */
@Composable
private fun LogActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(t.md))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** 等级主题色：统一使用 LogLevelColors 调色板。 */
internal fun logLevelColor(level: LogLevel): Color = when (level) {
    LogLevel.VERBOSE -> LogLevelColors.Verbose
    LogLevel.DEBUG -> LogLevelColors.Debug
    LogLevel.INFO -> LogLevelColors.Info
    LogLevel.WARN -> LogLevelColors.Warn
    LogLevel.ERROR -> LogLevelColors.Error
    LogLevel.NONE -> LogLevelColors.None
}

/** 把关键字所有忽略大小写匹配的高亮样式叠加到已有 [AnnotatedString] 上。 */
internal fun highlightQueryText(
    source: AnnotatedString,
    query: String,
    highlightColor: Color
): AnnotatedString {
    if (query.isBlank()) return source
    val text = source.text
    var idx = text.indexOf(query, ignoreCase = true)
    if (idx < 0) return source
    return buildAnnotatedString {
        append(source)
        while (idx >= 0) {
            addStyle(
                style = SpanStyle(
                    background = highlightColor,
                    fontWeight = FontWeight.SemiBold
                ),
                start = idx,
                end = idx + query.length
            )
            idx = text.indexOf(query, startIndex = idx + query.length, ignoreCase = true)
        }
    }
}

internal fun formatLogSize(bytes: Long): String = when {
    bytes < 1024L -> "${bytes}B"
    bytes < 1024L * 1024L -> "${bytes / 1024L}KB"
    else -> String.format(java.util.Locale.US, "%.1fMB", bytes / (1024.0 * 1024.0))
}

/**
 * 合并后的完整日志条：主日志行与紧随其后的堆栈/续行归为同一条。
 */
internal data class GroupedLogEntry(
    val id: Int,
    val level: LogLevel?,
    val shortTime: String?,
    val tag: String?,
    val message: String,
    val stackLines: List<String>,
    val firstLineRaw: String,
    val raw: String
)

/** 与 [com.aiverse.core.util.FileLogger] 落盘格式匹配：`yyyy-MM-dd HH:mm:ss.SSS LEVEL [TAG] message`。 */
private val LOG_LINE_REGEX = Regex(
    """^(\d{4}-\d{2}-\d{2} (\d{2}:\d{2}:\d{2}\.\d{3})) (VERBOSE|DEBUG|INFO|WARN|ERROR)(?: \[([^\]]*)\])? (.*)$"""
)

/** 把日志文本解析并归并为 [GroupedLogEntry] 列表：主日志行与随后的堆栈续行合并为一条。 */
internal fun parseGroupedLogEntries(content: String): List<GroupedLogEntry> {
    if (content.isEmpty()) return emptyList()
    val result = ArrayList<GroupedLogEntry>()
    var curLevel: LogLevel? = null
    var curShortTime: String? = null
    var curTag: String? = null
    var curMessage: String? = null
    var curFirstLineRaw: String? = null
    val curStacks = ArrayList<String>()
    val orphanLines = ArrayList<String>()

    fun flushCurrent() {
        val firstRaw = curFirstLineRaw ?: return
        val fullRaw = if (curStacks.isEmpty()) firstRaw else "$firstRaw\n${curStacks.joinToString("\n")}"
        result.add(
            GroupedLogEntry(
                id = result.size,
                level = curLevel,
                shortTime = curShortTime,
                tag = curTag,
                message = curMessage.orEmpty(),
                stackLines = curStacks.toList(),
                firstLineRaw = firstRaw,
                raw = fullRaw
            )
        )
        curLevel = null
        curShortTime = null
        curTag = null
        curMessage = null
        curFirstLineRaw = null
        curStacks.clear()
    }

    fun flushOrphans() {
        if (orphanLines.isEmpty()) return
        val text = orphanLines.joinToString("\n")
        result.add(
            GroupedLogEntry(
                id = result.size,
                level = null,
                shortTime = null,
                tag = null,
                message = text,
                stackLines = emptyList(),
                firstLineRaw = text,
                raw = text
            )
        )
        orphanLines.clear()
    }

    for (line in content.lineSequence()) {
        val match = LOG_LINE_REGEX.matchEntire(line)
        if (match != null) {
            flushOrphans()
            flushCurrent()
            curLevel = LogLevel.valueOf(match.groupValues[3])
            curShortTime = match.groupValues[2]
            curTag = match.groupValues[4].takeIf { it.isNotEmpty() }
            curMessage = match.groupValues[5]
            curFirstLineRaw = line
        } else if (curFirstLineRaw != null) {
            curStacks.add(line)
        } else {
            orphanLines.add(line)
        }
    }
    flushOrphans()
    flushCurrent()
    return result
}
