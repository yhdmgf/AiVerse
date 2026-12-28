package com.aiverse.feature.settings.presentation.component

import com.aiverse.core.theme.LocalUIDensityTokens
import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aiverse.R
import com.aiverse.core.theme.LogLevelColors
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.FloatingTabBar
import com.aiverse.core.ui.FloatingTabItem
import com.aiverse.core.util.LogLevel
import com.aiverse.feature.settings.presentation.LogFileItem
import com.aiverse.feature.settings.presentation.LogLevelFilter
import com.aiverse.feature.settings.presentation.LogSearchMode
import com.aiverse.feature.settings.presentation.LogSourceFilter
import com.aiverse.feature.settings.presentation.LogSourceTab
import com.aiverse.feature.settings.presentation.LogViewerUiState
import compose.icons.FeatherIcons
import compose.icons.feathericons.AlertCircle
import compose.icons.feathericons.Check
import compose.icons.feathericons.ChevronDown
import compose.icons.feathericons.Copy
import compose.icons.feathericons.Cpu
import compose.icons.feathericons.FileText
import compose.icons.feathericons.Search
import compose.icons.feathericons.Sliders
import compose.icons.feathericons.Tag
import compose.icons.feathericons.X
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 诊断工作台式日志页：
 * - 顶部紧凑工具栏：文件选择 + 记录等级药丸、搜索栏（过滤/定位切换）、筛选胶囊行 + 右侧固定复制按钮；
 * - 中部圆角卡片视口：主日志与堆栈归并为同一条目共用底色、堆栈默认可折叠隐藏、分段加载更早、折行/横滑切换；
 * - 底部复用 Git 同款 [FloatingTabBar] 悬浮切换三类日志源（应用日志 / AI 请求 / 崩溃追踪）。
 */
@Composable
internal fun LogSection(
    current: LogLevel,
    onOpenLevelSheet: () -> Unit,
    state: LogViewerUiState,
    onSelectSource: (LogSourceTab) -> Unit,
    onSelectFile: (String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onSelectLevelFilter: (LogLevelFilter) -> Unit,
    onSelectTagFilter: (String?) -> Unit,
    onClearSourceFilter: () -> Unit,
    onLoadEarlier: () -> Unit,
    onLoadAiDetail: (Int) -> Unit,
    onRefresh: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    var showFileSheet by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searchMode by remember { mutableStateOf(LogSearchMode.FILTER) }
    var aiErrorsOnly by remember { mutableStateOf(false) }
    var wrapLines by remember { mutableStateOf(true) }

    val textListState = rememberLazyListState()
    val aiListState = rememberLazyListState()
    val tabsScrolling by remember {
        derivedStateOf {
            when (state.source) {
                LogSourceTab.AI -> aiListState.isScrollInProgress
                LogSourceTab.APP, LogSourceTab.CRASH -> textListState.isScrollInProgress
            }
        }
    }

    val groupedEntries = remember(state.content, state.source) {
        if (state.source == LogSourceTab.AI) emptyList()
        else parseGroupedLogEntries(state.content)
    }

    val filteredEntries = remember(groupedEntries, query, searchMode, state.source) {
        if (state.source == LogSourceTab.AI) emptyList()
        else if (query.isBlank() || searchMode == LogSearchMode.FIND) groupedEntries
        else groupedEntries.filter { it.raw.contains(query, ignoreCase = true) }
    }

    val filteredAiBlocks = remember(state.aiBlocks, query, aiErrorsOnly, state.source) {
        if (state.source != LogSourceTab.AI) emptyList()
        else state.aiBlocks.filter { block ->
            val passErr = !aiErrorsOnly || block.isError
            val passQuery = query.isBlank() ||
                block.providerModel.contains(query, ignoreCase = true) ||
                block.methodUrl.contains(query, ignoreCase = true) ||
                "#${block.seq}".contains(query, ignoreCase = true)
            passErr && passQuery
        }
    }

    val copyPayload = remember(state.source, filteredEntries, filteredAiBlocks, state.aiBlockDetails, query) {
        when (state.source) {
            LogSourceTab.AI -> filteredAiBlocks.joinToString("\n\n") { block ->
                state.aiBlockDetails[block.seq]?.rawText
                    ?: "#${block.seq} [${block.providerModel}] ${block.requestTime} ${block.methodUrl}"
            }
            LogSourceTab.APP, LogSourceTab.CRASH -> {
                val linesToCopy = if (query.isNotBlank() && searchMode == LogSearchMode.FIND) {
                    filteredEntries.filter { it.raw.contains(query, ignoreCase = true) }
                } else {
                    filteredEntries
                }
                linesToCopy.joinToString("\n") { it.raw }
            }
        }
    }

    val selectedFileItem = remember(state.files, state.selectedFileName) {
        state.files.firstOrNull { it.fileName == state.selectedFileName }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = t.lg, vertical = t.xs),
            verticalArrangement = Arrangement.spacedBy(t.xs)
        ) {
            // ── 1. 文件选择 + 记录等级药丸 ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(t.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LogFilePickerPill(
                    selected = selectedFileItem,
                    hasFiles = state.files.isNotEmpty(),
                    onClick = { showFileSheet = true },
                    modifier = Modifier.weight(1f)
                )
                LogLevelPill(
                    level = current,
                    onClick = onOpenLevelSheet
                )
            }

            // ── 2. 搜索框 + 过滤/定位切换胶囊 ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(t.xs)
            ) {
                ModelSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(R.string.log_search_hint),
                    modifier = Modifier.weight(1f),
                    trailing = if (query.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    FeatherIcons.X,
                                    contentDescription = stringResource(R.string.common_clear),
                                    tint = MaterialTheme.semanticColors.subtleText,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    } else null
                )
                if (state.source != LogSourceTab.AI) {
                    SearchModeTogglePill(
                        mode = searchMode,
                        onToggle = {
                            searchMode = if (searchMode == LogSearchMode.FILTER) {
                                LogSearchMode.FIND
                            } else {
                                LogSearchMode.FILTER
                            }
                        }
                    )
                }
            }

            // ── 3. 筛选胶囊条 + 同行右侧固定复制按钮 ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(t.sm)
            ) {
                when (state.source) {
                    LogSourceTab.APP -> AppFilterChipsRow(
                        levelFilter = state.levelFilter,
                        onSelectLevelFilter = onSelectLevelFilter,
                        sourceFilter = state.sourceFilter,
                        onClearSourceFilter = onClearSourceFilter,
                        tagFilter = state.filterTag,
                        onClearTagFilter = { onSelectTagFilter(null) },
                        modifier = Modifier.weight(1f)
                    )

                    LogSourceTab.AI -> {
                        val errCount = remember(state.aiBlocks) { state.aiBlocks.count { it.isError } }
                        AiFilterChipsRow(
                            errorsOnly = aiErrorsOnly,
                            errorCount = errCount,
                            onSelectErrorsOnly = { aiErrorsOnly = it },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    LogSourceTab.CRASH -> Spacer(Modifier.weight(1f))
                }

                CompactCopyButton(
                    text = copyPayload,
                    enabled = copyPayload.isNotEmpty()
                )
            }

            // ── 4. 圆角卡片日志视口 ──
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(t.rLg),
                color = MaterialTheme.semanticColors.cardSurface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            ) {
                when {
                    state.loading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                    }

                    state.error != null -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(t.lg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    state.source == LogSourceTab.AI -> AiLogsViewport(
                        currentLevel = current,
                        onOpenLevelSheet = onOpenLevelSheet,
                        state = state,
                        blocks = filteredAiBlocks,
                        listState = aiListState,
                        query = query,
                        filterActive = query.isNotBlank() || aiErrorsOnly,
                        onLoadEarlier = onLoadEarlier,
                        onLoadDetail = onLoadAiDetail
                    )

                    else -> TextLogsViewport(
                        state = state,
                        entries = filteredEntries,
                        listState = textListState,
                        query = query,
                        searchMode = searchMode,
                        wrapLines = wrapLines,
                        onToggleWrap = { wrapLines = !wrapLines },
                        onTagClick = onSelectTagFilter,
                        onLoadEarlier = onLoadEarlier,
                        onRefresh = onRefresh
                    )
                }
            }
        }

        // ── 5. 底部悬浮液态玻璃 Tab 栏（对齐 GitScreen） ──
        FloatingTabBar(
            selected = state.source.ordinal,
            onSelect = { index -> onSelectSource(LogSourceTab.entries[index]) },
            items = listOf(
                FloatingTabItem(FeatherIcons.FileText, stringResource(R.string.log_source_app)),
                FloatingTabItem(FeatherIcons.Cpu, stringResource(R.string.log_source_ai)),
                FloatingTabItem(FeatherIcons.AlertCircle, stringResource(R.string.log_source_crash))
            ),
            maskColor = settingsPageBackground(),
            isScrolling = tabsScrolling,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showFileSheet) {
        LogFileSheet(
            files = state.files,
            selectedFileName = state.selectedFileName,
            onSelect = {
                onSelectFile(it)
                showFileSheet = false
            },
            onDelete = onDeleteFile,
            onDismiss = { showFileSheet = false }
        )
    }
}

/** 当前文件下拉胶囊：展示文件名与体积。 */
@Composable
private fun LogFilePickerPill(
    selected: LogFileItem?,
    hasFiles: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalUIDensityTokens.current
    Surface(
        onClick = onClick,
        enabled = hasFiles,
        modifier = modifier,
        shape = RoundedCornerShape(t.rMdLarge),
        color = MaterialTheme.semanticColors.cardSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = t.md, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                FeatherIcons.FileText,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = selected?.displayName ?: stringResource(R.string.settings_log_no_files),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selected != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = formatLogSize(selected.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                FeatherIcons.ChevronDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

/** 右侧紧凑的「记录等级」药丸（全页唯一等级入口）。 */
@Composable
private fun LogLevelPill(
    level: LogLevel,
    onClick: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    val color = logLevelColor(level)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(t.rMdLarge),
        color = MaterialTheme.semanticColors.cardSurface,
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color, CircleShape)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = level.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1
            )
        }
    }
}

/** 搜索模式切换胶囊（带图标，语义更直观）：过滤（只看匹配）vs 定位（保留上下文跳转）。 */
@Composable
private fun SearchModeTogglePill(
    mode: LogSearchMode,
    onToggle: () -> Unit
) {
    val isFind = mode == LogSearchMode.FIND
    val accent = if (isFind) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(50),
        color = if (isFind) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.semanticColors.capsuleSurface
        },
        border = BorderStroke(
            0.5.dp,
            if (isFind) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isFind) FeatherIcons.Search else FeatherIcons.Sliders,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(
                    if (isFind) R.string.log_search_mode_find else R.string.log_search_mode_filter
                ),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = accent,
                maxLines = 1
            )
        }
    }
}

/** 应用日志筛选胶囊行：等级快捷过滤 + 动态来源（MCP / 插件）/ Tag 过滤徽章。 */
@Composable
private fun AppFilterChipsRow(
    levelFilter: LogLevelFilter,
    onSelectLevelFilter: (LogLevelFilter) -> Unit,
    sourceFilter: LogSourceFilter?,
    onClearSourceFilter: () -> Unit,
    tagFilter: String?,
    onClearTagFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterPillChip(
            label = stringResource(R.string.log_filter_all),
            selected = levelFilter == LogLevelFilter.ALL,
            accentColor = MaterialTheme.colorScheme.primary,
            onClick = { onSelectLevelFilter(LogLevelFilter.ALL) }
        )
        FilterPillChip(
            label = stringResource(R.string.log_filter_error),
            selected = levelFilter == LogLevelFilter.ERROR,
            accentColor = LogLevelColors.Error,
            onClick = { onSelectLevelFilter(LogLevelFilter.ERROR) }
        )
        FilterPillChip(
            label = stringResource(R.string.log_filter_warn_plus),
            selected = levelFilter == LogLevelFilter.WARN_PLUS,
            accentColor = LogLevelColors.Warn,
            onClick = { onSelectLevelFilter(LogLevelFilter.WARN_PLUS) }
        )
        FilterPillChip(
            label = stringResource(R.string.log_filter_info_plus),
            selected = levelFilter == LogLevelFilter.INFO_PLUS,
            accentColor = LogLevelColors.Info,
            onClick = { onSelectLevelFilter(LogLevelFilter.INFO_PLUS) }
        )
        if (sourceFilter != null) {
            RemovableFilterChip(
                label = sourceFilter.label(),
                onClear = onClearSourceFilter
            )
        }
        if (!tagFilter.isNullOrBlank()) {
            RemovableFilterChip(
                label = stringResource(R.string.log_tag_prefix, tagFilter),
                onClear = onClearTagFilter
            )
        }
    }
}

@Composable
private fun LogSourceFilter.label(): String = when (this) {
    is LogSourceFilter.Mcp -> stringResource(R.string.log_mcp_prefix, serverName)
    is LogSourceFilter.Plugin -> stringResource(R.string.log_plugin_prefix, pluginId)
}

/** AI 请求日志筛选胶囊行：全部 / 仅失败。 */
@Composable
private fun AiFilterChipsRow(
    errorsOnly: Boolean,
    errorCount: Int,
    onSelectErrorsOnly: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterPillChip(
            label = stringResource(R.string.log_filter_all),
            selected = !errorsOnly,
            accentColor = MaterialTheme.colorScheme.primary,
            onClick = { onSelectErrorsOnly(false) }
        )
        FilterPillChip(
            label = if (errorCount > 0) {
                "${stringResource(R.string.log_filter_errors_only)} ($errorCount)"
            } else {
                stringResource(R.string.log_filter_errors_only)
            },
            selected = errorsOnly,
            accentColor = LogLevelColors.Error,
            onClick = { onSelectErrorsOnly(true) }
        )
    }
}

@Composable
private fun FilterPillChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(t.rPill),
        color = if (selected) accentColor.copy(alpha = 0.16f) else MaterialTheme.semanticColors.cardSurface,
        border = if (selected) BorderStroke(0.5.dp, accentColor.copy(alpha = 0.4f)) else null
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun RemovableFilterChip(
    label: String,
    onClear: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    Surface(
        shape = RoundedCornerShape(t.rPill),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                FeatherIcons.X,
                contentDescription = stringResource(R.string.log_clear_filter),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClear)
                    .padding(2.dp)
            )
        }
    }
}

/** 放在筛选行最右侧的紧凑复制按钮。 */
@Composable
private fun CompactCopyButton(text: String, enabled: Boolean) {
    val t = LocalUIDensityTokens.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    Surface(
        onClick = {
            if (enabled) {
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("log", text)))
                    copied = true
                }
            }
        },
        shape = RoundedCornerShape(t.rPill),
        color = if (copied) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            MaterialTheme.semanticColors.cardSurface
        },
        border = BorderStroke(
            0.5.dp,
            if (copied) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (copied) FeatherIcons.Check else FeatherIcons.Copy,
                contentDescription = stringResource(if (copied) R.string.log_copied else R.string.log_copy),
                tint = when {
                    copied -> MaterialTheme.colorScheme.primary
                    enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(if (copied) R.string.log_copied else R.string.log_copy),
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    copied -> MaterialTheme.colorScheme.primary
                    enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
                maxLines = 1
            )
        }
    }
}
