package com.aiverse.feature.settings.presentation.component

import com.aiverse.core.theme.LocalUIDensityTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.IconButton
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.MoneyBag02
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.aiverse.core.ui.AppSwitch
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.aiverse.core.ui.AppTextField
import com.aiverse.feature.settings.domain.model.AIProviderConfig
import com.aiverse.feature.settings.domain.model.BalanceConfig
import com.aiverse.feature.settings.domain.model.BalanceHeader
import com.aiverse.feature.settings.domain.model.ProviderType
import com.aiverse.feature.settings.domain.model.defaultBalanceConfig
import com.aiverse.feature.settings.presentation.SettingsViewModel
import androidx.compose.ui.semantics.contentDescription
import compose.icons.FeatherIcons
import compose.icons.feathericons.ChevronDown
import compose.icons.feathericons.ChevronUp
import compose.icons.feathericons.Trash2
import androidx.compose.ui.res.stringResource
import com.aiverse.R
import com.aiverse.feature.settings.domain.model.defaultSubscriptionBaseUrl
import com.aiverse.feature.settings.presentation.refreshBalanceFor
import com.aiverse.feature.settings.presentation.updateBalanceConfig

internal fun defaultProviderBaseUrl(type: ProviderType): String = when (type) {
    ProviderType.ANTHROPIC -> "https://api.anthropic.com/"
    ProviderType.GEMINI -> "https://generativelanguage.googleapis.com/"
    ProviderType.CHATGPT_SUBSCRIPTION -> defaultSubscriptionBaseUrl(type)
    ProviderType.GROK_SUBSCRIPTION -> defaultSubscriptionBaseUrl(type)
    else -> "https://api.openai.com/"
}

/** 分组内输入行：全宽 AppTextField，可选密文转换与尾随操作。 */
@Composable
internal fun ProviderTextFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardType: KeyboardType = KeyboardType.Text,
    trailing: (@Composable () -> Unit)? = null
) {
    val t = LocalUIDensityTokens.current
    AppTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        placeholder = if (placeholder.isNotBlank()) placeholder else null,
        singleLine = true,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        trailingIcon = trailing,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = t.lg, vertical = t.xs)
    )
}

/** 分组内开关行：标题 + 可选副标题 + 右侧 Switch。 */
@Composable
internal fun ProviderSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    val t = LocalUIDensityTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = t.lg, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        AppSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

/**
 * 模型编辑页的「余额信息」项：标题 + 查询结果副标题 + 展开箭头 + 开关；展开显示 URL / Header 名称 / Header 值 / JSON 键 / 额外 Header。
 * 字段变更即落盘，开关开启即查询。
 */
@Composable
internal fun ProviderBalanceInfoRow(
    provider: AIProviderConfig,
    viewModel: SettingsViewModel,
    initialConfig: BalanceConfig
) {
    val t = LocalUIDensityTokens.current
    var expand by remember { mutableStateOf(false) }
    var config by remember(initialConfig) { mutableStateOf(initialConfig) }
    val balanceResults by viewModel.balanceResults.collectAsStateWithLifecycle()
    val result = balanceResults[provider.id]
    val resultText = when {
        !config.enabled -> ""
        result == null -> "…"
        result.getOrNull() != null -> result.getOrNull()!!
        else -> "Error: ${result.exceptionOrNull()?.message}"
    }
    // 展开且开启时自动查询一次（未查过才查）。
    LaunchedEffect(expand, config.enabled) {
        if (expand && config.enabled && result == null) {
            viewModel.refreshBalanceFor(provider)
        }
    }

    fun save(newConfig: BalanceConfig) {
        config = newConfig
        viewModel.updateBalanceConfig(provider.id, newConfig)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = t.lg, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = HugeIcons.MoneyBag02,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(t.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.provider_balance_info_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (resultText.isNotBlank()) {
                    Text(
                        text = resultText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            AppSwitch(
                checked = config.enabled,
                onCheckedChange = { enabled ->
                    save(config.copy(enabled = enabled))
                    if (enabled) viewModel.refreshBalanceFor(provider)
                }
            )
            IconButton(onClick = { expand = !expand }) {
                Icon(
                    imageVector = if (expand) FeatherIcons.ChevronUp else FeatherIcons.ChevronDown,
                    contentDescription = null
                )
            }
        }
        AnimatedVisibility(visible = expand) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = t.lg)
                    .padding(bottom = t.md),
                verticalArrangement = Arrangement.spacedBy(t.sm)
            ) {
                AppTextField(
                    value = config.urlTemplate,
                    onValueChange = { save(config.copy(urlTemplate = it)) },
                    label = stringResource(R.string.provider_balance_url),
                    singleLine = true
                )
                config.headers.forEachIndexed { index, header ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(t.xs)
                    ) {
                        AppTextField(
                            value = header.name,
                            onValueChange = { name ->
                                save(config.copy(headers = config.headers.toMutableList().also { it[index] = header.copy(name = name) }))
                            },
                            label = stringResource(R.string.provider_balance_header_name),
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        AppTextField(
                            value = header.value,
                            onValueChange = { value ->
                                save(config.copy(headers = config.headers.toMutableList().also { it[index] = header.copy(value = value) }))
                            },
                            label = stringResource(R.string.provider_balance_header_value),
                            singleLine = true,
                            modifier = Modifier.weight(3f)
                        )
                        IconButton(onClick = {
                            save(config.copy(headers = config.headers.filterIndexed { i, _ -> i != index }))
                        }) {
                            Icon(FeatherIcons.Trash2, contentDescription = stringResource(R.string.provider_balance_remove_header))
                        }
                    }
                }
                AppTextField(
                    value = config.jsonKey,
                    onValueChange = { save(config.copy(jsonKey = it)) },
                    label = stringResource(R.string.provider_balance_json_key),
                    singleLine = true
                )
                Text(
                    text = stringResource(R.string.provider_balance_variables),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = {
                        save(config.copy(headers = config.headers + BalanceHeader("", "")))
                    }) {
                        Text(stringResource(R.string.provider_balance_add_header))
                    }
                    TextButton(onClick = {
                        defaultBalanceConfig(provider)?.let { save(it) }
                    }) {
                        Text(stringResource(R.string.provider_balance_restore_default))
                    }
                }
            }
        }
    }
}
