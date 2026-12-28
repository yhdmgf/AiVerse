package com.aiverse.feature.settings.presentation.component

import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.feature.onboarding.domain.OnboardingStep
import com.aiverse.feature.onboarding.presentation.onboardingTarget
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Check
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.aiverse.core.ui.AppSwitch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AppTextField
import com.aiverse.feature.settings.domain.model.ModelMetadata
import com.aiverse.feature.settings.domain.model.modelMetadataKey
import com.aiverse.feature.settings.presentation.FetchState
import androidx.compose.ui.semantics.contentDescription
import compose.icons.FeatherIcons
import compose.icons.feathericons.AlertCircle
import compose.icons.feathericons.Check
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.Plus
import compose.icons.feathericons.RotateCcw
import com.aiverse.feature.agent.domain.model.ReasoningEffort
import androidx.compose.ui.res.stringResource
import com.aiverse.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddModelSheet(
    existingModels: List<String>,
    title: String,
    confirmLabel: String,
    initial: ModelMetadata?,
    resolveDefault: suspend (String) -> ModelMetadata,
    onSave: (String, ModelMetadata) -> Unit,
    onDismiss: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val configuration = LocalConfiguration.current
    val screenHeight = configuration.screenHeightDp.dp
    val flingFix = rememberSheetFlingFix(sheetState)
    var modelName by remember { mutableStateOf(initial?.id ?: "") }
    var supportsVision by remember { mutableStateOf(initial?.supportsVision ?: false) }
    var supportsImageOutput by remember { mutableStateOf(initial?.supportsImageOutput ?: false) }
    var supportsTools by remember { mutableStateOf(initial?.supportsTools ?: false) }
    var supportsReasoning by remember { mutableStateOf(initial?.supportsReasoning ?: false) }
    // 思考档位：勾选的档位写进自定义元数据，留空则回退内置能力表/目录自动判断。
    var reasoningCanDisable by remember { mutableStateOf(initial?.reasoningCanDisable ?: false) }
    var reasoningLevels by remember { mutableStateOf(initial?.reasoningLevels?.toSet() ?: emptySet<String>()) }
    var contextTokens by remember { mutableStateOf(initial?.contextTokens?.takeIf { it > 0 }?.toString() ?: "") }
    var inputTokens by remember { mutableStateOf(initial?.inputTokens?.toString() ?: "") }
    var outputTokens by remember { mutableStateOf(initial?.outputTokens?.toString() ?: "") }
    var inputPrice by remember { mutableStateOf(initial?.inputCostUsdPerM?.toString() ?: "") }
    var outputPrice by remember { mutableStateOf(initial?.outputCostUsdPerM?.toString() ?: "") }
    var cacheReadPrice by remember { mutableStateOf(initial?.cacheReadCostUsdPerM?.toString() ?: "") }
    var cacheWritePrice by remember { mutableStateOf(initial?.cacheWriteCostUsdPerM?.toString() ?: "") }
    // 预算范围与默认档来自自动识别，不在表单中编辑，保存时原样带上。
    var baseMeta by remember { mutableStateOf(initial) }
    // 用户手动改过任一能力/窗口/价格字段后，改模型名不再自动覆盖；编辑已有模型时初始即视为已定制。
    var touched by remember { mutableStateOf(initial != null) }
    val trimmedModel = modelName.trim()

    fun applyMetadata(meta: ModelMetadata) {
        baseMeta = meta
        supportsVision = meta.supportsVision
        supportsImageOutput = meta.supportsImageOutput
        supportsTools = meta.supportsTools
        supportsReasoning = meta.supportsReasoning
        reasoningCanDisable = meta.reasoningCanDisable
        reasoningLevels = meta.reasoningLevels?.toSet() ?: emptySet()
        contextTokens = meta.contextTokens.takeIf { it > 0 }?.toString() ?: ""
        inputTokens = meta.inputTokens?.toString() ?: ""
        outputTokens = meta.outputTokens?.toString() ?: ""
        inputPrice = meta.inputCostUsdPerM?.toString() ?: ""
        outputPrice = meta.outputCostUsdPerM?.toString() ?: ""
        cacheReadPrice = meta.cacheReadCostUsdPerM?.toString() ?: ""
        cacheWritePrice = meta.cacheWriteCostUsdPerM?.toString() ?: ""
    }

    LaunchedEffect(trimmedModel) {
        if (touched || trimmedModel.isEmpty()) return@LaunchedEffect
        delay(300)
        applyMetadata(resolveDefault(trimmedModel))
    }

    val duplicate = existingModels.any { it == trimmedModel && it != initial?.id }
    val contextError = contextTokens.isNotBlank() && (contextTokens.trim().toIntOrNull() ?: 0) <= 0
    val inputError = inputTokens.isNotBlank() && (inputTokens.trim().toIntOrNull() ?: 0) <= 0
    val outputError = outputTokens.isNotBlank() && (outputTokens.trim().toIntOrNull() ?: 0) <= 0
    val canSave = trimmedModel.isNotEmpty() && !duplicate && !contextError && !inputError && !outputError

    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = { WindowInsets(0.dp) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.88f)
                .imePadding()
        ) {
            // ── 顶部标题栏：居中标题（仿 MCP 编辑对话框）──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.size(36.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    ),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = {
                        scope.launch {
                            applyMetadata(resolveDefault(trimmedModel))
                            touched = false
                        }
                    },
                    enabled = trimmedModel.isNotEmpty(),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        FeatherIcons.RotateCcw,
                        contentDescription = stringResource(R.string.common_reset),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // ── 表单区：输入框直接铺背景，卡片承载能力开关 ──
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding()
                    .nestedScroll(flingFix),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ModelSheetTextField(
                    label = stringResource(R.string.provider_model_name),
                    value = modelName,
                    onValueChange = { modelName = it }
                )
                if (duplicate) {
                    Text(
                        text = stringResource(R.string.provider_model_already_added),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ModelSheetTextField(
                    label = stringResource(R.string.provider_model_context_total),
                    value = contextTokens,
                    onValueChange = { contextTokens = it; touched = true },
                    keyboardType = KeyboardType.Number,
                    isError = contextError
                )
                ModelSheetTextField(
                    label = stringResource(R.string.provider_model_context_input),
                    value = inputTokens,
                    onValueChange = { inputTokens = it; touched = true },
                    keyboardType = KeyboardType.Number,
                    isError = inputError
                )
                ModelSheetTextField(
                    label = stringResource(R.string.provider_model_context_output),
                    value = outputTokens,
                    onValueChange = { outputTokens = it; touched = true },
                    keyboardType = KeyboardType.Number,
                    isError = outputError
                )

                SectionLabel(stringResource(R.string.provider_model_section_price))
                ModelSheetTextField(
                    label = stringResource(R.string.provider_model_price_input),
                    value = inputPrice,
                    onValueChange = { inputPrice = it; touched = true },
                    keyboardType = KeyboardType.Decimal
                )
                ModelSheetTextField(
                    label = stringResource(R.string.provider_model_price_output),
                    value = outputPrice,
                    onValueChange = { outputPrice = it; touched = true },
                    keyboardType = KeyboardType.Decimal
                )
                ModelSheetTextField(
                    label = stringResource(R.string.provider_model_price_cache_read),
                    value = cacheReadPrice,
                    onValueChange = { cacheReadPrice = it; touched = true },
                    keyboardType = KeyboardType.Decimal
                )
                ModelSheetTextField(
                    label = stringResource(R.string.provider_model_price_cache_write),
                    value = cacheWritePrice,
                    onValueChange = { cacheWritePrice = it; touched = true },
                    keyboardType = KeyboardType.Decimal
                )

                SectionLabel(stringResource(R.string.provider_model_capabilities))
                Card(
                    shape = RoundedCornerShape(t.rMdLarge),
                    colors = CardDefaults.cardColors(
                        // 中性浅灰，避免 surfaceVariant 在蓝调主题下偏蓝。
                        containerColor = MaterialTheme.semanticColors.mutedSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        CapabilitySwitchRow(
                            title = stringResource(R.string.provider_model_cap_vision),
                            checked = supportsVision,
                            onCheckedChange = { supportsVision = it; touched = true }
                        )
                        SettingsDivider()
                        CapabilitySwitchRow(
                            title = stringResource(R.string.provider_model_cap_image_output),
                            checked = supportsImageOutput,
                            onCheckedChange = { supportsImageOutput = it; touched = true }
                        )
                        SettingsDivider()
                        CapabilitySwitchRow(
                            title = stringResource(R.string.provider_model_capability_tools),
                            checked = supportsTools,
                            onCheckedChange = { supportsTools = it; touched = true }
                        )
                        SettingsDivider()
                        CapabilitySwitchRow(
                            title = stringResource(R.string.provider_model_capability_reasoning),
                            checked = supportsReasoning,
                            onCheckedChange = { supportsReasoning = it; touched = true }
                        )
                    }
                }

                if (supportsReasoning) {
                    SectionLabel(stringResource(R.string.provider_model_section_reasoning))
                    Text(
                        text = stringResource(R.string.provider_model_reasoning_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Card(
                        shape = RoundedCornerShape(t.rMdLarge),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.semanticColors.mutedSurface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            CapabilitySwitchRow(
                                title = stringResource(R.string.provider_model_reasoning_can_disable),
                                checked = reasoningCanDisable,
                                onCheckedChange = {
                                    touched = true
                                    reasoningCanDisable = it
                                    if (it) supportsReasoning = true
                                }
                            )
                            EDITABLE_REASONING_LEVELS.forEach { level ->
                                SettingsDivider()
                                ReasoningLevelRow(
                                    title = level.reasoningLabel(),
                                    checked = level.apiValue in reasoningLevels,
                                    onToggle = {
                                        touched = true
                                        reasoningLevels = if (level.apiValue in reasoningLevels) {
                                            reasoningLevels - level.apiValue
                                        } else {
                                            reasoningLevels + level.apiValue
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // ── 底部保存按钮（仿 MCP 编辑对话框）──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = t.xl)
                    .navigationBarsPadding()
            ) {
                Button(
                    enabled = canSave,
                    onClick = {
                        val input = inputTokens.trim().toIntOrNull()
                        val output = outputTokens.trim().toIntOrNull()
                        val meta = ModelMetadata(
                            id = trimmedModel,
                            displayName = trimmedModel,
                            contextTokens = contextTokens.trim().toIntOrNull() ?: 0,
                            inputTokens = input,
                            outputTokens = output,
                            inputCostUsdPerM = inputPrice.trim().toDoubleOrNull(),
                            outputCostUsdPerM = outputPrice.trim().toDoubleOrNull(),
                            cacheReadCostUsdPerM = cacheReadPrice.trim().toDoubleOrNull(),
                            cacheWriteCostUsdPerM = cacheWritePrice.trim().toDoubleOrNull(),
                            supportsVision = supportsVision,
                            supportsImageOutput = supportsImageOutput,
                            supportsTools = supportsTools,
                            supportsReasoning = supportsReasoning,
                            reasoningLevels = reasoningLevels.toList().takeIf { it.isNotEmpty() },
                            reasoningCanDisable = reasoningCanDisable,
                            // 预算范围与默认档沿用自动识别值，避免手填档位时丢掉预算型信息。
                            reasoningBudgetMin = baseMeta?.reasoningBudgetMin,
                            reasoningBudgetMax = baseMeta?.reasoningBudgetMax,
                            reasoningDefaultLevel = baseMeta?.reasoningDefaultLevel
                        )
                        onSave(trimmedModel, meta)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(t.rMdLarge)
                ) {
                    Icon(FeatherIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(confirmLabel, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}

/** 可手动标注的思考档位（不含「不思考」：能否关闭由单独开关表达）。 */
private val EDITABLE_REASONING_LEVELS = listOf(
    ReasoningEffort.MINIMAL,
    ReasoningEffort.LOW,
    ReasoningEffort.MEDIUM,
    ReasoningEffort.HIGH,
    ReasoningEffort.XHIGH,
    ReasoningEffort.MAX
)

/** 档位显示名：中文 + 对应接口值（如「最高（max）」）。 */
@Composable
private fun ReasoningEffort.reasoningLabel(): String =
    stringResource(R.string.common_label_with_api, stringResource(reasoningLabelRes()), apiValue)

private fun ReasoningEffort.reasoningLabelRes(): Int = when (this) {
    ReasoningEffort.NONE -> R.string.chat_reasoning_effort_none
    ReasoningEffort.AUTO -> R.string.chat_reasoning_effort_auto
    ReasoningEffort.MINIMAL -> R.string.chat_reasoning_effort_minimal
    ReasoningEffort.LOW -> R.string.chat_reasoning_effort_low
    ReasoningEffort.MEDIUM -> R.string.chat_reasoning_effort_medium
    ReasoningEffort.HIGH -> R.string.chat_reasoning_effort_high
    ReasoningEffort.XHIGH -> R.string.chat_reasoning_effort_xhigh
    ReasoningEffort.MAX -> R.string.chat_reasoning_effort_max
}

/** 思考档位多选行：勾选表示该模型真实支持这一档。 */
@Composable
private fun ReasoningLevelRow(title: String, checked: Boolean, onToggle: () -> Unit) {
    val t = LocalUIDensityTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = t.lg, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (checked) {
            Icon(
                FeatherIcons.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** 分段组小标题：灰色小字、紧凑间距，直接铺在弹窗背景上（无卡片）。 */
@Composable
private fun SectionLabel(text: String) {
    val t = LocalUIDensityTokens.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
        fontWeight = FontWeight.Normal,
        color = MaterialTheme.semanticColors.subtleText,
        modifier = Modifier.padding(start = t.md, top = t.sm, bottom = t.xs)
    )
}

/** 添加/编辑模型弹窗内的全宽输入框：样式与 MCP 编辑对话框一致。 */
@Composable
private fun ModelSheetTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false
) {
    AppTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        isError = isError,
        supportingText = if (isError) {
            { Text(stringResource(R.string.provider_model_window_invalid)) }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth()
    )
}

/** 能力开关行：标题 + 右侧 Switch，卡片内一行。 */
@Composable
private fun CapabilitySwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        AppSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FetchModelsDialog(
    fetchState: FetchState,
    providerId: String,
    modelMetadata: Map<String, ModelMetadata>,
    existingModels: List<String>,
    onFetchModels: () -> Unit,
    onAddModel: (String) -> Unit,
    onAddModels: (List<String>) -> Unit = { list -> list.forEach(onAddModel) },
    onDismiss: () -> Unit,
    isOnboarding: Boolean = false,
    onOnboardingModelAdded: (() -> Unit)? = null,
    onOnboardingDismissFetchDialog: (() -> Unit)? = null
) {
    val t = LocalUIDensityTokens.current
    val context = LocalContext.current
    // 半屏展开会把结果列表底部裁掉（#658），这里直接跳到全展开。
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var showDebugSheet by remember { mutableStateOf(false) }
    var showAddAllConfirm by remember { mutableStateOf(false) }

    val availableNewModels = remember(fetchState, existingModels, isOnboarding) {
        when (fetchState) {
            is FetchState.Success -> fetchState.models.filter { it !in existingModels }
            is FetchState.Error -> if (isOnboarding) listOf("deepseek-v4-flash").filter { it !in existingModels } else emptyList()
            else -> emptyList()
        }
    }

    val debugInfo = when (fetchState) {
        is FetchState.Success -> fetchState.debugInfo
        is FetchState.Error -> fetchState.debugInfo
        else -> null
    }

    LaunchedEffect(Unit) {
        // Wait for bottom sheet animation to smooth out before firing network request
        delay(300)
        onFetchModels()
    }

    AdaptiveModalBottomSheet(
        onDismissRequest = {
            onDismiss()
            if (isOnboarding) {
                onOnboardingDismissFetchDialog?.invoke()
            }
        },
        sheetState = sheetState,
        containerColor = settingsPageBackground()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = t.lg)
                .padding(bottom = t.lg),
            verticalArrangement = Arrangement.spacedBy(t.sm)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = t.lg, vertical = t.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.provider_fetch_models),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (availableNewModels.isNotEmpty()) {
                    TextButton(
                        onClick = { showAddAllConfirm = true },
                        contentPadding = PaddingValues(horizontal = t.sm, vertical = 0.dp)
                    ) {
                        Icon(
                            imageVector = FeatherIcons.Plus,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(t.xs))
                        Text(
                            text = stringResource(R.string.provider_add_all_models),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            ModelSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = stringResource(R.string.provider_filter_models_hint),
                modifier = Modifier.padding(horizontal = t.lg)
            )

            when (fetchState) {
                is FetchState.Loading -> {
                    FetchModelsSkeleton()
                }
                is FetchState.Error -> {
                    if (isOnboarding) {
                        // 引导模式下未配置有效 Key 时，呈现 DeepSeek 推荐模型演示供新手继续体验
                        val fallbackModels = listOf("deepseek-v4-flash").filter { it !in existingModels }
                        val grouped = fallbackModels.groupBy { m -> modelBrandKey(m) }
                            .toSortedMap(compareBy<String> { it == "other" }.thenBy { brandDisplayName(context, it) })
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp, max = 420.dp),
                            verticalArrangement = Arrangement.spacedBy(t.sm)
                        ) {
                            grouped.forEach { (brandKey, models) ->
                                item(key = "header_$brandKey") {
                                    SettingsGroupHeader("${brandDisplayName(context, brandKey)} (${models.size})")
                                }
                                itemsIndexed(
                                    items = models,
                                    key = { _, m -> "model_$brandKey$m" }
                                ) { index, m ->
                                    val isFirstTarget = brandKey == grouped.firstKey() && index == 0
                                    LazyGroupItem(
                                        modifier = if (isFirstTarget) Modifier.onboardingTarget(OnboardingStep.SIMULATE_FETCH_DIALOG) else Modifier
                                    ) {
                                        FetchModelRow(
                                            model = m,
                                            metadata = modelMetadata[modelMetadataKey(providerId, m)],
                                            onAdd = {
                                                onAddModel(m)
                                                onDismiss()
                                                if (isOnboarding) {
                                                    onOnboardingModelAdded?.invoke()
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        SettingsGroup {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 320.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val displayMsg = if (debugInfo != null && debugInfo.responseCode > 0) {
                                    stringResource(R.string.provider_fetch_http_error, debugInfo.responseCode, debugInfo.latencyMs)
                                } else {
                                    val codeMatch = Regex("""(?i)(HTTP\s*\d{3}|code[:\s]+[a-zA-Z0-9_]+)""").find(fetchState.message)
                                    if (codeMatch != null) codeMatch.value
                                    else fetchState.message.lines().firstOrNull()?.let { if (it.length > 28) it.take(28) + "..." else it } ?: stringResource(R.string.common_error)
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(t.rSm))
                                        .then(
                                            if (debugInfo != null) Modifier.clickable { showDebugSheet = true } else Modifier
                                        )
                                        .padding(horizontal = t.md, vertical = t.sm)
                                ) {
                                    Icon(
                                        imageVector = FeatherIcons.AlertCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(t.xs))
                                    Text(
                                        text = displayMsg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    if (debugInfo != null) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = FeatherIcons.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                is FetchState.Success -> {
                    val rawModels = fetchState.models.filter { it !in existingModels && it.contains(searchQuery, ignoreCase = true) }
                    val newModels = if (rawModels.isEmpty() && isOnboarding) {
                        listOf("deepseek-v4-flash").filter { it !in existingModels }
                    } else rawModels
                    if (newModels.isEmpty()) {
                        SettingsGroup {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 360.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(stringResource(R.string.provider_no_matching_models), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else {
                        // 按品牌分组，每个分类一个独立卡片。"other" 分组永远在最后，其他按显示名称排序。
                        val grouped = newModels.groupBy { m -> modelBrandKey(m) }
                            .toSortedMap(compareBy<String> { it == "other" }.thenBy { brandDisplayName(context, it) })

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 360.dp, max = 420.dp),
                            // 末行留出边距，滚到底时卡片下缘不会被裁（#658）。
                            contentPadding = PaddingValues(bottom = t.sm),
                            verticalArrangement = Arrangement.spacedBy(t.sm)
                        ) {
                            grouped.forEach { (brandKey, models) ->
                                item(key = "header_$brandKey") {
                                    SettingsGroupHeader("${brandDisplayName(context, brandKey)} (${models.size})")
                                }
                                itemsIndexed(
                                    items = models,
                                    key = { _, m -> "model_$brandKey$m" }
                                ) { index, m ->
                                    val isFirstTarget = isOnboarding && brandKey == grouped.firstKey() && index == 0
                                    // 与设置页其他独立列表卡片一致：逐行一张卡片，无阴影（#658）。
                                    LazyGroupItem(
                                        modifier = if (isFirstTarget) Modifier.onboardingTarget(OnboardingStep.SIMULATE_FETCH_DIALOG) else Modifier
                                    ) {
                                        FetchModelRow(
                                            model = m,
                                            metadata = modelMetadata[modelMetadataKey(providerId, m)],
                                            onAdd = {
                                                onAddModel(m)
                                                if (isOnboarding) {
                                                    onDismiss()
                                                    onOnboardingModelAdded?.invoke()
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                is FetchState.Idle -> {
                    SettingsGroup {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 360.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(stringResource(R.string.provider_please_wait), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    if (showDebugSheet && debugInfo != null) {
        ModelTestDetailBottomSheet(
            model = stringResource(R.string.provider_fetch_models),
            result = debugInfo,
            onDismiss = { showDebugSheet = false }
        )
    }

    if (showAddAllConfirm) {
        AlertDialog(
            onDismissRequest = { showAddAllConfirm = false },
            title = { Text(stringResource(R.string.provider_add_all_models_title)) },
            text = {
                Text(stringResource(R.string.provider_add_all_models_confirm, availableNewModels.size))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAddAllConfirm = false
                        onAddModels(availableNewModels)
                        onDismiss()
                        if (isOnboarding) {
                            onOnboardingModelAdded?.invoke()
                        }
                    }
                ) {
                    Text(stringResource(R.string.provider_add_all_models))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddAllConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

/** 拉取模型加载骨架屏：模拟品牌标题 + 模型行占位块，避免加载时空白/转圈。 */
@Composable
private fun FetchModelsSkeleton() {
    val t = LocalUIDensityTokens.current
    val block = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) {
        MaterialTheme.semanticColors.subtleBorder
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 360.dp),
        verticalArrangement = Arrangement.spacedBy(t.sm)
    ) {
        repeat(3) {
            SkeletonBlock(
                width = 80.dp,
                height = 14.dp,
                color = block,
                modifier = Modifier.padding(horizontal = t.md)
            )
            SettingsGroup {
                repeat(3) { idx ->
                    if (idx > 0) {
                        SettingsDivider()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = t.lg, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SkeletonBlock(width = 24.dp, height = 24.dp, color = block, shape = RoundedCornerShape(t.rSm))
                        Spacer(Modifier.width(t.md))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SkeletonBlock(width = 120.dp, height = 14.dp, color = block)
                            SkeletonBlock(width = 80.dp, height = 10.dp, color = block)
                        }
                        SkeletonBlock(width = 48.dp, height = 24.dp, color = block, shape = RoundedCornerShape(50))
                    }
                }
            }
        }
    }
}

@Composable
private fun SkeletonBlock(
    width: Dp,
    height: Dp,
    color: Color,
    shape: Shape = RoundedCornerShape(4.dp),
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(shape)
            .background(color)
    )
}
