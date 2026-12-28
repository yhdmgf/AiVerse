package com.aiverse.feature.settings.presentation.component

import com.aiverse.core.theme.LocalUIDensityTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiverse.R
import com.aiverse.core.theme.LogLevelColors
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.util.LogLevel
import com.aiverse.feature.settings.presentation.AiLogBlock
import com.aiverse.feature.settings.presentation.AiLogDetail
import compose.icons.FeatherIcons
import compose.icons.feathericons.Check
import compose.icons.feathericons.ChevronDown
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.ChevronUp
import compose.icons.feathericons.Copy
import compose.icons.feathericons.FileText
import compose.icons.feathericons.Tag
import kotlinx.coroutines.delay

@Composable
internal fun AiLogBlockCard(
    block: AiLogBlock,
    detail: AiLogDetail?,
    query: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onCopy: (String) -> Unit,
    onOpenDetail: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    val statusColor = when {
        block.isError -> LogLevelColors.Error
        block.isStream -> LogLevelColors.Debug
        block.responseHeader != null -> LogLevelColors.Info
        else -> LogLevelColors.Warn
    }
    val statusText = when {
        block.isError -> "ERROR"
        block.isStream -> stringResource(R.string.log_ai_stream_badge)
        block.responseHeader != null -> "OK"
        else -> "..."
    }
    val shortTime = block.requestTime.substringAfter(' ', block.requestTime)
    val highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)

    Surface(
        shape = RoundedCornerShape(t.rMd),
        color = MaterialTheme.semanticColors.capsuleSurface.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (block.isError) 1.dp else 0.5.dp,
            color = if (block.isError) LogLevelColors.Error.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = t.md, vertical = t.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(t.xs)
            ) {
                Surface(
                    shape = RoundedCornerShape(t.rXs),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "#${block.seq}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = highlightQueryText(AnnotatedString(block.providerModel), query, highlightColor),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (block.approxBytes > 0) {
                    Text(
                        text = formatLogSize(block.approxBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = shortTime,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(t.rXs),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Icon(
                    imageVector = if (expanded) FeatherIcons.ChevronUp else FeatherIcons.ChevronDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }

            if (block.methodUrl.isNotEmpty()) {
                Text(
                    text = highlightQueryText(AnnotatedString(block.methodUrl), query, highlightColor),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = t.md, end = t.md, bottom = t.sm)
                )
            }

            if (expanded) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                if (detail == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(t.md),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(t.md),
                        verticalArrangement = Arrangement.spacedBy(t.sm)
                    ) {
                        AiLogSectionBlock(
                            title = stringResource(R.string.log_ai_request_body),
                            body = detail.requestBody.ifEmpty { stringResource(R.string.log_ai_empty_body) },
                            query = query,
                            highlightColor = highlightColor,
                            onCopy = { onCopy(detail.requestBody) }
                        )
                        detail.responseBody?.let { resp ->
                            AiLogSectionBlock(
                                title = stringResource(
                                    if (block.isError) R.string.log_ai_error_body else R.string.log_ai_response_body
                                ),
                                body = resp.ifEmpty { stringResource(R.string.log_ai_empty_body) },
                                query = query,
                                highlightColor = highlightColor,
                                accentError = block.isError,
                                onCopy = { onCopy(resp) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onOpenDetail) {
                                Icon(FeatherIcons.FileText, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.log_view_detail),
                                    style = MaterialTheme.typography.labelMedium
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
private fun AiLogSectionBlock(
    title: String,
    body: String,
    query: String,
    highlightColor: Color,
    accentError: Boolean = false,
    onCopy: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (accentError) LogLevelColors.Error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Surface(
                onClick = {
                    onCopy()
                    copied = true
                },
                shape = RoundedCornerShape(t.rXs),
                color = MaterialTheme.semanticColors.cardSurface
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (copied) FeatherIcons.Check else FeatherIcons.Copy,
                        contentDescription = null,
                        tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(if (copied) R.string.log_copied else R.string.log_copy),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(t.rSm),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            val preview = remember(body) {
                if (body.length > 12000) body.take(12000) + "\n… (${body.length} chars)" else body
            }
            SelectionContainer {
                Text(
                    text = highlightQueryText(AnnotatedString(preview), query, highlightColor),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(t.sm)
                )
            }
        }
    }
}

@Composable
internal fun CompactToggleChip(
    label: String,
    active: Boolean,
    dotColor: Color? = null,
    onClick: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(t.rPill),
        color = if (active) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.semanticColors.capsuleSurface
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(dotColor, CircleShape)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun FloatingJumpButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shadowElevation = 3.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * 合并后的完整日志条：
 * - 错误与堆栈共用同一段背景色（无割裂）；
 * - 去掉栈前空占位/细竖线；
 * - 堆栈默认折叠，点击「N 行堆栈」可原地展开/收起。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupedLogItemView(
    entry: GroupedLogEntry,
    query: String,
    isActiveFindMatch: Boolean,
    copied: Boolean,
    wrapLines: Boolean,
    stackExpanded: Boolean,
    horizontalScrollState: ScrollState,
    onToggleStack: () -> Unit,
    onTagClick: ((String) -> Unit)?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    val highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    val rowBg = when {
        isActiveFindMatch -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        entry.level == LogLevel.ERROR -> LogLevelColors.Error.copy(alpha = 0.06f)
        entry.level == LogLevel.WARN -> LogLevelColors.Warn.copy(alpha = 0.04f)
        else -> Color.Transparent
    }
    val stackAccentColor = when (entry.level) {
        LogLevel.ERROR -> LogLevelColors.Error
        LogLevel.WARN -> LogLevelColors.Warn
        else -> MaterialTheme.colorScheme.primary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = t.md, vertical = 6.dp)
    ) {
        if (entry.level != null) {
            // 头行：等级方标 + 时间 + Tag + 已复制图标
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LogLetterBadge(level = entry.level)
                Spacer(Modifier.width(6.dp))
                if (entry.shortTime != null) {
                    Text(
                        text = entry.shortTime,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                if (entry.tag != null) {
                    Spacer(Modifier.width(6.dp))
                    val tag = entry.tag
                    Surface(
                        shape = RoundedCornerShape(t.rXs),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(t.rXs))
                            .then(
                                if (onTagClick != null) Modifier.clickable { onTagClick(tag) }
                                else Modifier
                            )
                    ) {
                        Text(
                            text = highlightQueryText(AnnotatedString(tag), query, highlightColor),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (copied) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        FeatherIcons.Check,
                        contentDescription = stringResource(R.string.log_copied),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        // 正文（标准日志从 24dp 缩进起始；无头续行整段对齐）
        if (entry.message.isNotEmpty()) {
            val startPad = if (entry.level != null) 24.dp else 0.dp
            val msgModifier = Modifier
                .fillMaxWidth()
                .padding(start = startPad, top = if (entry.level != null) 2.dp else 0.dp)
                .then(if (wrapLines) Modifier else Modifier.horizontalScroll(horizontalScrollState))
            Box(modifier = msgModifier) {
                Text(
                    text = highlightQueryText(AnnotatedString(entry.message), query, highlightColor),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        lineHeight = 16.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    softWrap = wrapLines,
                    maxLines = if (wrapLines) Int.MAX_VALUE else 1
                )
            }
        }

        // 堆栈折叠切换 + 展开内容（与正文同一底色、同左对齐、无左侧空占位/竖线）
        if (entry.stackLines.isNotEmpty()) {
            val startPad = if (entry.level != null) 24.dp else 0.dp
            Spacer(Modifier.height(4.dp))
            Surface(
                onClick = onToggleStack,
                shape = RoundedCornerShape(6.dp),
                color = stackAccentColor.copy(alpha = 0.10f),
                modifier = Modifier.padding(start = startPad)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (stackExpanded) FeatherIcons.ChevronDown else FeatherIcons.ChevronRight,
                        contentDescription = null,
                        tint = stackAccentColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = stringResource(R.string.log_stack_lines, entry.stackLines.size),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Medium,
                        color = stackAccentColor
                    )
                }
            }

            if (stackExpanded) {
                val stackText = remember(entry.stackLines) { entry.stackLines.joinToString("\n") }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = startPad, top = 4.dp)
                        .then(if (wrapLines) Modifier else Modifier.horizontalScroll(horizontalScrollState))
                ) {
                    Text(
                        text = highlightQueryText(AnnotatedString(stackText), query, highlightColor),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.5.sp
                        ),
                        color = if (entry.level == LogLevel.ERROR) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        softWrap = wrapLines,
                        maxLines = if (wrapLines) Int.MAX_VALUE else Int.MAX_VALUE
                    )
                }
            }
        }
    }
}

/** 单字母等级徽章（18dp × 16dp）。 */
@Composable
private fun LogLetterBadge(level: LogLevel) {
    val t = LocalUIDensityTokens.current
    val color = logLevelColor(level)
    Box(
        modifier = Modifier
            .size(width = 18.dp, height = 16.dp)
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(t.rXs)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = level.name.first().toString(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            ),
            color = color,
            maxLines = 1
        )
    }
}
