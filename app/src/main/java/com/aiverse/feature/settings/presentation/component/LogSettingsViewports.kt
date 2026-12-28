package com.aiverse.feature.settings.presentation.component

import com.aiverse.core.theme.LocalUIDensityTokens
import android.content.ClipData
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aiverse.R
import com.aiverse.core.theme.LogLevelColors
import com.aiverse.core.ui.FloatingTabBar
import com.aiverse.core.util.LogLevel
import com.aiverse.feature.settings.presentation.AiLogBlock
import com.aiverse.feature.settings.presentation.LogLevelFilter
import com.aiverse.feature.settings.presentation.LogSearchMode
import com.aiverse.feature.settings.presentation.LogSourceTab
import com.aiverse.feature.settings.presentation.LogViewerUiState
import compose.icons.FeatherIcons
import compose.icons.feathericons.ArrowDown
import compose.icons.feathericons.ArrowUp
import compose.icons.feathericons.ChevronDown
import compose.icons.feathericons.ChevronUp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 文本型日志视口（应用日志 & 崩溃追踪共用）。 */
@Composable
internal fun TextLogsViewport(
    state: LogViewerUiState,
    entries: List<GroupedLogEntry>,
    listState: LazyListState,
    query: String,
    searchMode: LogSearchMode,
    wrapLines: Boolean,
    onToggleWrap: () -> Unit,
    onTagClick: (String) -> Unit,
    onLoadEarlier: () -> Unit,
    onRefresh: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    val isAppSource = state.source == LogSourceTab.APP
    val hasActiveFilter = query.isNotBlank() ||
        state.sourceFilter != null ||
        state.filterTag != null ||
        state.levelFilter != LogLevelFilter.ALL

    if (entries.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 72.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(
                    when {
                        hasActiveFilter -> R.string.log_no_match
                        state.source == LogSourceTab.CRASH -> R.string.log_crash_empty
                        else -> R.string.settings_log_no_files
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val horizontalScrollState = rememberScrollState()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copiedIndex by remember { mutableStateOf<Int?>(null) }
    var menuIndex by remember { mutableStateOf<Int?>(null) }
    var detailText by remember { mutableStateOf<String?>(null) }
    var expandedStacks by remember(state.selectedFileName, state.source) { mutableStateOf(setOf<Int>()) }
    var followLatest by remember(state.source) { mutableStateOf(isAppSource) }

    val matchIndices = remember(entries, query, searchMode) {
        if (query.isBlank() || searchMode != LogSearchMode.FIND) emptyList()
        else entries.indices.filter { entries[it].raw.contains(query, ignoreCase = true) }
    }
    var activeMatchPos by remember(matchIndices) {
        mutableIntStateOf((matchIndices.size - 1).coerceAtLeast(0))
    }
    val activeMatchEntryIndex = matchIndices.getOrNull(activeMatchPos)

    LaunchedEffect(activeMatchEntryIndex) {
        if (activeMatchEntryIndex != null) {
            followLatest = false
            listState.animateScrollToItem(activeMatchEntryIndex)
        }
    }

    LaunchedEffect(followLatest, isAppSource, state.selectedFileName, state.sourceFilter, state.filterTag, state.levelFilter) {
        if (followLatest && isAppSource) {
            while (true) {
                delay(3000)
                onRefresh()
            }
        }
    }

    LaunchedEffect(entries.size, state.selectedFileName, state.sourceFilter, state.filterTag, state.levelFilter, followLatest) {
        if (followLatest && entries.isNotEmpty() && searchMode != LogSearchMode.FIND) {
            listState.scrollToItem(entries.lastIndex)
        }
    }

    LaunchedEffect(copiedIndex) {
        if (copiedIndex != null) {
            delay(1500)
            copiedIndex = null
        }
    }

    fun copyLog(text: String) {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("log", text)))
        }
    }

    val showScrollTop by remember { derivedStateOf { listState.canScrollBackward } }
    val showScrollBottom by remember { derivedStateOf { listState.canScrollForward } }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── 卡片内顶部信息栏 ──
            val context = LocalContext.current
            val summary = when {
                query.isNotBlank() && searchMode == LogSearchMode.FILTER ->
                    context.getString(R.string.log_search_results, entries.size)
                state.totalLines > state.shownLines ->
                    context.getString(R.string.log_show_last_lines, state.shownLines, state.totalLines)
                else ->
                    context.getString(R.string.log_show_lines, state.shownLines)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = t.md, vertical = t.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(t.xs)
            ) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (query.isNotBlank() && searchMode == LogSearchMode.FIND) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (matchIndices.isEmpty()) {
                                stringResource(R.string.log_find_no_match)
                            } else {
                                stringResource(R.string.log_find_counter, activeMatchPos + 1, matchIndices.size)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = {
                                if (matchIndices.isNotEmpty()) {
                                    activeMatchPos = if (activeMatchPos > 0) activeMatchPos - 1 else matchIndices.lastIndex
                                }
                            },
                            enabled = matchIndices.isNotEmpty(),
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(FeatherIcons.ChevronUp, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                        IconButton(
                            onClick = {
                                if (matchIndices.isNotEmpty()) {
                                    activeMatchPos = if (activeMatchPos < matchIndices.lastIndex) activeMatchPos + 1 else 0
                                }
                            },
                            enabled = matchIndices.isNotEmpty(),
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(FeatherIcons.ChevronDown, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                    }
                } else if (state.hasMoreEarlier) {
                    CompactToggleChip(
                        label = "+ ${stringResource(R.string.log_load_earlier)}",
                        active = false,
                        onClick = onLoadEarlier
                    )
                }

                CompactToggleChip(
                    label = stringResource(R.string.log_wrap_lines),
                    active = wrapLines,
                    onClick = onToggleWrap
                )

                if (isAppSource) {
                    CompactToggleChip(
                        label = stringResource(R.string.log_follow_latest),
                        active = followLatest,
                        dotColor = if (followLatest) LogLevelColors.Info else null,
                        onClick = { followLatest = !followLatest }
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = t.xs, bottom = 76.dp)
            ) {
                itemsIndexed(entries) { index, entry ->
                    if (index > 0) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            modifier = Modifier.padding(horizontal = t.md)
                        )
                    }
                    // 若搜索命中了堆栈内容，自动展开方便定位，否则由用户点开
                    val stackMatched = query.isNotBlank() && entry.stackLines.any {
                        it.contains(query, ignoreCase = true)
                    }
                    val stackExpanded = (entry.id in expandedStacks) || stackMatched
                    GroupedLogItemView(
                        entry = entry,
                        query = query,
                        isActiveFindMatch = index == activeMatchEntryIndex,
                        copied = copiedIndex == index,
                        wrapLines = wrapLines,
                        stackExpanded = stackExpanded,
                        horizontalScrollState = horizontalScrollState,
                        onToggleStack = {
                            expandedStacks = if (entry.id in expandedStacks) {
                                expandedStacks - entry.id
                            } else {
                                expandedStacks + entry.id
                            }
                        },
                        onTagClick = if (isAppSource) onTagClick else null,
                        onClick = {
                            copyLog(entry.raw)
                            copiedIndex = index
                        },
                        onLongClick = { menuIndex = index }
                    )
                }
            }
        }

        // 悬浮置顶 / 置底：抬高避开底部 FloatingTabBar
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = t.md, bottom = 76.dp),
            verticalArrangement = Arrangement.spacedBy(t.xs)
        ) {
            AnimatedVisibility(visible = showScrollTop, enter = fadeIn(), exit = fadeOut()) {
                FloatingJumpButton(
                    icon = FeatherIcons.ArrowUp,
                    contentDescription = stringResource(R.string.log_scroll_top),
                    onClick = {
                        followLatest = false
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                )
            }
            AnimatedVisibility(visible = showScrollBottom, enter = fadeIn(), exit = fadeOut()) {
                FloatingJumpButton(
                    icon = FeatherIcons.ArrowDown,
                    contentDescription = stringResource(R.string.log_scroll_bottom),
                    onClick = {
                        if (isAppSource) followLatest = true
                        if (entries.isNotEmpty()) {
                            scope.launch { listState.animateScrollToItem(entries.lastIndex) }
                        }
                    }
                )
            }
        }
    }

    menuIndex?.let { index ->
        val entry = entries.getOrNull(index) ?: return@let
        LogLineActionsSheet(
            tag = entry.tag.takeIf { isAppSource },
            hasStack = entry.stackLines.isNotEmpty(),
            onCopyLine = {
                copyLog(entry.firstLineRaw)
                copiedIndex = index
                menuIndex = null
            },
            onCopyWithStack = {
                copyLog(entry.raw)
                copiedIndex = index
                menuIndex = null
            },
            onCopyMessage = {
                copyLog(entry.message)
                copiedIndex = index
                menuIndex = null
            },
            onFilterByTag = entry.tag?.takeIf { isAppSource }?.let { tag ->
                {
                    onTagClick(tag)
                    menuIndex = null
                }
            },
            onViewDetail = {
                detailText = entry.raw
                menuIndex = null
            },
            onDismiss = { menuIndex = null }
        )
    }

    detailText?.let { text ->
        LogDetailDialog(
            text = text,
            onCopy = { copyLog(text) },
            onDismiss = { detailText = null }
        )
    }
}

/**
 * AI 请求日志卡片视口：
 * 列表仅渲染轻量索引头，点开卡片按需从磁盘读取单次交互正文；等级高于 DEBUG 时提示可点击开启记录。
 */
@Composable
internal fun AiLogsViewport(
    currentLevel: LogLevel,
    onOpenLevelSheet: () -> Unit,
    state: LogViewerUiState,
    blocks: List<AiLogBlock>,
    listState: LazyListState,
    query: String,
    filterActive: Boolean,
    onLoadEarlier: () -> Unit,
    onLoadDetail: (Int) -> Unit
) {
    val t = LocalUIDensityTokens.current
    val recordingDisabled = currentLevel.ordinal > LogLevel.DEBUG.ordinal

    if (blocks.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = t.lg)
                .padding(bottom = 72.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(
                    if (filterActive) R.string.log_no_match else R.string.log_ai_empty
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!filterActive && recordingDisabled) {
                Spacer(Modifier.height(t.sm))
                Surface(
                    onClick = onOpenLevelSheet,
                    shape = RoundedCornerShape(t.rPill),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = stringResource(R.string.log_ai_level_hint, currentLevel.name),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
        return
    }

    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var expandedSeqs by remember(state.selectedFileName) { mutableStateOf(setOf<Int>()) }
    var detailSeq by remember { mutableStateOf<Int?>(null) }

    fun copyText(text: String) {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("ai-log", text)))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = t.md, vertical = t.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(t.xs)
        ) {
            val countText = if (state.totalLines > state.shownLines) {
                stringResource(R.string.log_show_last_lines, blocks.size, state.totalLines)
            } else {
                stringResource(R.string.log_ai_calls_count, blocks.size)
            }
            Text(
                text = countText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (state.hasMoreEarlier) {
                CompactToggleChip(
                    label = "+ ${stringResource(R.string.log_load_earlier)}",
                    active = false,
                    onClick = onLoadEarlier
                )
            }
        }
        if (recordingDisabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LogLevelColors.Warn.copy(alpha = 0.10f))
                    .clickable(onClick = onOpenLevelSheet)
                    .padding(horizontal = t.md, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.log_ai_level_hint, currentLevel.name),
                    style = MaterialTheme.typography.labelSmall,
                    color = LogLevelColors.Warn
                )
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = t.sm, end = t.sm, top = t.sm, bottom = 76.dp),
            verticalArrangement = Arrangement.spacedBy(t.sm)
        ) {
            items(blocks.reversed(), key = { it.seq }) { block ->
                val expanded = block.seq in expandedSeqs
                val detail = state.aiBlockDetails[block.seq]
                AiLogBlockCard(
                    block = block,
                    detail = detail,
                    query = query,
                    expanded = expanded,
                    onToggleExpand = {
                        val next = !expanded
                        expandedSeqs = if (next) expandedSeqs + block.seq else expandedSeqs - block.seq
                        if (next && detail == null) {
                            onLoadDetail(block.seq)
                        }
                    },
                    onCopy = { copyText(it) },
                    onOpenDetail = {
                        if (detail == null) onLoadDetail(block.seq)
                        detailSeq = block.seq
                    }
                )
            }
        }
    }

    detailSeq?.let { seq ->
        val detail = state.aiBlockDetails[seq]
        if (detail != null) {
            LogDetailDialog(
                text = detail.rawText,
                onCopy = { copyText(detail.rawText) },
                onDismiss = { detailSeq = null }
            )
        } else {
            AlertDialog(
                onDismissRequest = { detailSeq = null },
                title = { Text(stringResource(R.string.log_detail_title)) },
                text = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { detailSeq = null }) {
                        Text(stringResource(R.string.common_close))
                    }
                }
            )
        }
    }
}
