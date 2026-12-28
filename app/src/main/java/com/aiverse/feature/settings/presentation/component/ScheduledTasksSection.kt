package com.aiverse.feature.settings.presentation.component

import android.content.ClipData
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiverse.R
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AppSwitch
import com.aiverse.core.ui.AppTextField
import com.aiverse.core.ui.BatchDeleteConfirmDialog
import com.aiverse.core.ui.ListSelectionState
import com.aiverse.core.ui.SegmentedTabs
import com.aiverse.core.ui.SelectionActionBar
import com.aiverse.core.ui.SelectionActionIconButton
import com.aiverse.core.ui.SwipeToDeleteRow
import com.aiverse.core.ui.selectionListBottomContentPadding
import com.aiverse.feature.scheduler.domain.model.LogStatus
import com.aiverse.feature.scheduler.domain.model.ScheduledTask
import com.aiverse.feature.scheduler.domain.model.TaskExecutionLog
import com.aiverse.feature.scheduler.domain.parser.CronBuilder
import com.aiverse.feature.scheduler.domain.parser.ScheduleParser
import com.aiverse.feature.settings.presentation.CreateTaskResult
import com.aiverse.feature.settings.presentation.ScheduledTasksViewModel
import compose.icons.FeatherIcons
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.Clock
import compose.icons.feathericons.Download
import compose.icons.feathericons.Trash2
import compose.icons.feathericons.Upload
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * 设置页定时任务管理（#318 P3）：任务列表 + 启停 + 删除 + 详情执行记录 + JSON 导出导入。
 *
 * 列表范式对齐提示词 / 角色页：顶栏「多选」进入批量模式（[selection] 由 SettingsScreen 持有），
 * 行内左滑删除，长按进入多选后底部操作条批量删除；顶栏加号打开页面内新建表单。
 * 标签批量启停 / 删除走 `/schedule tag` 命令，仓储层已提供对应批量口。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduledTasksSection(
    viewModel: ScheduledTasksViewModel,
    selection: ListSelectionState,
    showCreate: Boolean,
    onDismissCreate: () -> Unit,
    onBatchDelete: (List<String>) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var taskToDelete by remember { mutableStateOf<ScheduledTask?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    // 新建表单状态；每次打开弹窗时复位。
    var createName by remember { mutableStateOf("") }
    var createTrigger by remember { mutableStateOf("") }
    var createInstruction by remember { mutableStateOf("") }
    var createTags by remember { mutableStateOf("") }
    var createError by remember { mutableStateOf<String?>(null) }

    // 可视化触发表单：0=周期（可视化） 1=一次性（原始描述） 2=自定义（原始 cron）。
    var triggerMode by remember { mutableStateOf(0) }
    // 周期频率：0=每 N 分钟 1=每 N 小时 2=每天 3=每周 4=每月。
    var freq by remember { mutableStateOf(2) }
    var intervalText by remember { mutableStateOf("") }
    var timeText by remember { mutableStateOf("09:00") }
    var weekdayIndex by remember { mutableStateOf(0) }
    var monthDayText by remember { mutableStateOf("") }

    LaunchedEffect(showCreate) {
        if (showCreate) {
            createName = ""
            createTrigger = ""
            createInstruction = ""
            createTags = ""
            createError = null
            triggerMode = 0
            freq = 2
            intervalText = ""
            timeText = "09:00"
            weekdayIndex = 0
            monthDayText = ""
        }
    }

    // 周一…周日对应的 cron 周字段：1=周一 … 6=周六，0=周日。
    val weekdayCron = listOf(1, 2, 3, 4, 5, 6, 0)

    // 可视化周期规则生成的 cron；输入不完整或非法时为 null。
    val periodicCron: String? = when (freq) {
        0 -> CronBuilder.everyMinutes(intervalText.trim().toIntOrNull() ?: -1)
        1 -> CronBuilder.everyHours(intervalText.trim().toIntOrNull() ?: -1)
        2 -> CronBuilder.parseTime(timeText)?.let { (h, m) -> CronBuilder.daily(h, m) }
        3 -> CronBuilder.parseTime(timeText)?.let { (h, m) ->
            CronBuilder.weekly(weekdayCron[weekdayIndex], h, m)
        }
        else -> CronBuilder.parseTime(timeText)?.let { (h, m) ->
            CronBuilder.monthly(monthDayText.trim().toIntOrNull() ?: -1, h, m)
        }
    }

    // 最终提交给 ViewModel 的触发表达式：周期模式取生成的 cron，其余取原始输入。
    val effectiveTrigger: String = when (triggerMode) {
        0 -> periodicCron ?: ""
        else -> createTrigger.trim()
    }

    // 下次执行预览：优先 cron，其次一次性定点/延时；无法解析时为 null。
    val previewMillis: Long? = run {
        val expr = effectiveTrigger
        if (expr.isBlank()) null
        else if (ScheduleParser.isValidCron(expr)) ScheduleParser.nextCronRun(expr, System.currentTimeMillis())
        else ScheduleParser.parseOneTime(expr, System.currentTimeMillis())?.atMillis
    }

    // 导出完成后把 JSON 复制到剪贴板并提示。
    LaunchedEffect(state.exportPayload) {
        val payload = state.exportPayload ?: return@LaunchedEffect
        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("scheduler_tasks", payload)))
        Toast.makeText(context, context.getString(R.string.common_copy_success), Toast.LENGTH_SHORT).show()
    }

    val selectableKeys = remember(state.tasks) { state.tasks.map { it.id } }

    // 删除后列表变化：剔除已消失的任务，全空了就退出多选。
    LaunchedEffect(selectableKeys, selection.isActive) {
        selection.retainOnly(selectableKeys.toSet())
        if (selection.isActive && selectableKeys.isEmpty()) selection.exit()
    }

    val allSelected = selection.selectedCount > 0 && selection.selectedCount == selectableKeys.size

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.md,
                end = Spacing.md,
                top = Spacing.md,
                bottom = selectionListBottomContentPadding(selection.isActive)
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            item {
                SettingsGroup {
                    SettingsRow(
                        icon = FeatherIcons.Download,
                        title = stringResource(R.string.scheduler_action_export),
                        onClick = { viewModel.export() }
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = FeatherIcons.Upload,
                        title = stringResource(R.string.scheduler_action_import),
                        onClick = {
                            importText = ""
                            importError = null
                            showImport = true
                        }
                    )
                }
            }

            if (state.tasks.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.scheduler_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.md)
                    )
                }
            } else {
                itemsIndexed(
                    items = state.tasks,
                    key = { _, task -> task.id },
                    contentType = { _, _ -> "scheduler-task-row" }
                ) { index, task ->
                    LazyGroupItem {
                        SchedulerTaskRow(
                            task = task,
                            onClick = { viewModel.openDetail(task.id) },
                            onDelete = { taskToDelete = task },
                            selectionMode = selection.isActive,
                            selected = selection.isSelected(task.id),
                            onToggleSelect = { selection.toggle(task.id) },
                    onLongPressSelect = {
                        if (!selection.isActive) {
                            selection.enter()
                            selection.toggle(task.id)
                        }
                    },
                            onToggleEnabled = { enabled -> viewModel.setEnabled(task.id, enabled) }
                        )
                    }
                }
            }
        }

        if (selection.isActive) {
            val enabled = selection.selectedCount > 0
            SelectionActionBar(
                selectedCount = selection.selectedCount,
                allSelected = allSelected,
                onToggleSelectAll = {
                    if (allSelected) selection.clear() else selection.replaceAll(selectableKeys)
                },
                onExit = { selection.exit() },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                SelectionActionIconButton(
                    icon = FeatherIcons.Trash2,
                    contentDescription = stringResource(R.string.common_batch_delete),
                    enabled = enabled,
                    onClick = { showBatchDeleteConfirm = true },
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    state.selectedTaskId?.let { id ->
        val task = state.tasks.firstOrNull { it.id == id } ?: return@let
        SchedulerTaskDetailDialog(
            task = task,
            logs = state.logs,
            onClose = viewModel::closeDetail,
            onDelete = { taskToDelete = task }
        )
    }

    taskToDelete?.let { target ->
        BatchDeleteConfirmDialog(
            title = stringResource(R.string.scheduler_delete_confirm),
            message = target.name,
            onConfirm = {
                viewModel.delete(target.id)
                taskToDelete = null
                viewModel.closeDetail()
            },
            onDismiss = { taskToDelete = null }
        )
    }

    if (showBatchDeleteConfirm) {
        BatchDeleteConfirmDialog(
            title = stringResource(R.string.scheduler_batch_delete_title),
            message = stringResource(R.string.scheduler_batch_delete_confirm, selection.selectedCount),
            onConfirm = {
                showBatchDeleteConfirm = false
                val ids = selection.selectedKeys
                selection.exit()
                onBatchDelete(ids)
            },
            onDismiss = { showBatchDeleteConfirm = false }
        )
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = onDismissCreate,
            title = { Text(stringResource(R.string.scheduler_editor_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    AppTextField(
                        value = createName,
                        onValueChange = { createName = it },
                        placeholder = stringResource(R.string.scheduler_field_name_hint),
                        label = stringResource(R.string.scheduler_field_name),
                        singleLine = true
                    )
                    SegmentedTabs(
                        selected = triggerMode,
                        labels = listOf(
                            stringResource(R.string.scheduler_mode_periodic),
                            stringResource(R.string.scheduler_mode_one_time),
                            stringResource(R.string.scheduler_mode_custom)
                        ),
                        onSelect = { triggerMode = it }
                    )
                    when (triggerMode) {
                        0 -> {
                            val freqLabels = listOf(
                                stringResource(R.string.scheduler_freq_minute),
                                stringResource(R.string.scheduler_freq_hour),
                                stringResource(R.string.scheduler_freq_daily),
                                stringResource(R.string.scheduler_freq_weekly),
                                stringResource(R.string.scheduler_freq_monthly)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                freqLabels.forEachIndexed { index, label ->
                                    TriggerChip(
                                        label = label,
                                        selected = freq == index,
                                        onSelect = { freq = index }
                                    )
                                }
                            }
                            when (freq) {
                                0 -> AppTextField(
                                    value = intervalText,
                                    onValueChange = { intervalText = it.filter { ch -> ch.isDigit() } },
                                    placeholder = stringResource(R.string.scheduler_interval_minute_hint),
                                    label = stringResource(R.string.scheduler_freq_minute),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                                1 -> AppTextField(
                                    value = intervalText,
                                    onValueChange = { intervalText = it.filter { ch -> ch.isDigit() } },
                                    placeholder = stringResource(R.string.scheduler_interval_hour_hint),
                                    label = stringResource(R.string.scheduler_freq_hour),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                                2 -> AppTextField(
                                    value = timeText,
                                    onValueChange = { timeText = it },
                                    placeholder = stringResource(R.string.scheduler_time_hint),
                                    label = stringResource(R.string.scheduler_time_label),
                                    singleLine = true
                                )
                                3 -> {
                                    val weekdayLabels = listOf(
                                        stringResource(R.string.scheduler_week_mon),
                                        stringResource(R.string.scheduler_week_tue),
                                        stringResource(R.string.scheduler_week_wed),
                                        stringResource(R.string.scheduler_week_thu),
                                        stringResource(R.string.scheduler_week_fri),
                                        stringResource(R.string.scheduler_week_sat),
                                        stringResource(R.string.scheduler_week_sun)
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                                    ) {
                                        weekdayLabels.forEachIndexed { index, label ->
                                            TriggerChip(
                                                label = label,
                                                selected = weekdayIndex == index,
                                                onSelect = { weekdayIndex = index }
                                            )
                                        }
                                    }
                                    AppTextField(
                                        value = timeText,
                                        onValueChange = { timeText = it },
                                        placeholder = stringResource(R.string.scheduler_time_hint),
                                        label = stringResource(R.string.scheduler_time_label),
                                        singleLine = true
                                    )
                                }
                                else -> {
                                    AppTextField(
                                        value = monthDayText,
                                        onValueChange = { monthDayText = it.filter { ch -> ch.isDigit() } },
                                        placeholder = stringResource(R.string.scheduler_month_day_hint),
                                        label = stringResource(R.string.scheduler_month_day_label),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                    )
                                    AppTextField(
                                        value = timeText,
                                        onValueChange = { timeText = it },
                                        placeholder = stringResource(R.string.scheduler_time_hint),
                                        label = stringResource(R.string.scheduler_time_label),
                                        singleLine = true
                                    )
                                }
                            }
                        }
                        1 -> AppTextField(
                            value = createTrigger,
                            onValueChange = { createTrigger = it },
                            placeholder = stringResource(R.string.scheduler_field_trigger_hint),
                            label = stringResource(R.string.scheduler_field_trigger),
                            singleLine = true
                        )
                        else -> AppTextField(
                            value = createTrigger,
                            onValueChange = { createTrigger = it },
                            placeholder = stringResource(R.string.scheduler_field_trigger_hint),
                            label = stringResource(R.string.scheduler_field_trigger),
                            singleLine = true
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.scheduler_preview_next),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Text(
                            text = previewMillis?.let { formatTime(it) }
                                ?: stringResource(R.string.scheduler_preview_invalid),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (previewMillis == null) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    AppTextField(
                        value = createInstruction,
                        onValueChange = { createInstruction = it },
                        placeholder = stringResource(R.string.scheduler_field_instruction_hint),
                        label = stringResource(R.string.scheduler_field_instruction),
                        singleLine = false,
                        maxLines = 4
                    )
                    AppTextField(
                        value = createTags,
                        onValueChange = { createTags = it },
                        placeholder = stringResource(R.string.scheduler_field_tags),
                        label = stringResource(R.string.scheduler_field_tags),
                        singleLine = true
                    )
                    createError?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val tags = createTags
                            .split(",", "，")
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                        when (viewModel.createTask(createName, effectiveTrigger, createInstruction, tags)) {
                            CreateTaskResult.Success -> onDismissCreate()
                            CreateTaskResult.EmptyFields ->
                                createError = context.getString(R.string.scheduler_create_empty_fields)
                            CreateTaskResult.InvalidTrigger ->
                                createError = context.getString(R.string.scheduler_create_invalid_trigger)
                        }
                    }
                }) {
                    Text(stringResource(R.string.scheduler_create_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCreate) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text(stringResource(R.string.scheduler_import_title)) },
            text = {
                Column {
                    AppTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        placeholder = stringResource(R.string.scheduler_import_hint),
                        singleLine = false,
                        maxLines = 8
                    )
                    importError?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = Spacing.sm)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { viewModel.importJson(importText) }
                            .onSuccess {
                                showImport = false
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.scheduler_import_confirm) + " · $it",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .onFailure {
                                importError = context.getString(
                                    R.string.scheduler_import_failed,
                                    it.message ?: "JSON"
                                )
                            }
                    }
                }) {
                    Text(stringResource(R.string.scheduler_import_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImport = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

/** 触发表单里的频率 / 星期选择小胶囊。 */
@Composable
private fun TriggerChip(label: String, selected: Boolean, onSelect: () -> Unit) {
    val shape = RoundedCornerShape(Radius.pill)
    Surface(
        modifier = Modifier
            .clickable(onClick = onSelect)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = shape
            ),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 单条任务行：图标 + 名称·触发摘要 + 启停开关；左滑删除，多选态整行点击勾选。 */
@Composable
private fun SchedulerTaskRow(
    task: ScheduledTask,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongPressSelect: () -> Unit = {},
    onToggleEnabled: (Boolean) -> Unit
) {
    SwipeToDeleteRow(
        onDelete = onDelete,
        onClick = onClick,
        deleteEnabled = true,
        selectionMode = selectionMode,
        selected = selected,
        onToggleSelect = onToggleSelect,
        onLongClick = onLongPressSelect,
        selectable = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.xs, top = Spacing.md, bottom = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = FeatherIcons.Clock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = taskTriggerSummary(task),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            if (selectionMode) {
                Icon(
                    imageVector = FeatherIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.semanticColors.subtleText,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                AppSwitch(checked = task.enabled, onCheckedChange = onToggleEnabled)
            }
        }
    }
}

/** 任务详情弹窗：基本信息 + 最近执行记录。 */
@Composable
private fun SchedulerTaskDetailDialog(
    task: ScheduledTask,
    logs: List<TaskExecutionLog>,
    onClose: () -> Unit,
    onDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.scheduler_detail_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                DetailLine(stringResource(R.string.scheduler_trigger_cron), task.cronExpression)
                DetailLine(stringResource(R.string.scheduler_next_run), formatTime(task.nextRunAt))
                if (task.tags.isNotEmpty()) {
                    DetailLine(stringResource(R.string.scheduler_tags), task.tags.joinToString(", "))
                }
                Text(
                    text = stringResource(R.string.scheduler_logs_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.sm)
                )
                if (logs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.scheduler_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    logs.forEach { log -> LogRow(log) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) {
                Text(stringResource(R.string.common_close))
            }
        },
        dismissButton = {
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    )
}

@Composable
private fun DetailLine(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(Spacing.xl)
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LogRow(log: TaskExecutionLog) {
    val statusText = when (log.status) {
        LogStatus.SUCCESS -> stringResource(R.string.scheduler_status_success)
        LogStatus.FAILED -> stringResource(R.string.scheduler_status_failed)
        LogStatus.RUNNING -> stringResource(R.string.scheduler_status_running)
        LogStatus.MISSED -> stringResource(R.string.scheduler_status_missed)
    }
    Column(modifier = Modifier.padding(vertical = Spacing.xs)) {
        Text(
            text = "${formatTime(log.startedAt)} · $statusText",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (!log.summary.isBlank()) {
            Text(
                text = log.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        log.error?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun taskTriggerSummary(task: ScheduledTask): String {
    val expr = task.cronExpression ?: task.oneTimeTrigger?.naturalLanguage
    return if (expr != null) {
        "${stringResource(R.string.scheduler_trigger_cron)} · $expr"
    } else {
        stringResource(R.string.scheduler_trigger_one_time)
    }
}

private fun formatTime(millis: Long?): String {
    if (millis == null) return "—"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(millis)
}
