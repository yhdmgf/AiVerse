package com.aiverse.feature.plugins.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiverse.R
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import com.aiverse.core.ui.AppTextField
import com.aiverse.core.ui.dialogTextFieldColors
import com.aiverse.feature.plugins.data.index.PluginOfficialRepositories
import com.aiverse.feature.settings.presentation.component.SettingsDivider
import com.aiverse.feature.settings.presentation.component.SettingsGroup
import com.aiverse.feature.settings.presentation.component.SettingsRow
import compose.icons.FeatherIcons
import compose.icons.feathericons.AlertCircle
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.Github
import compose.icons.feathericons.Package

/**
 * 「添加插件」底部弹层：本地导入插件包，或从 GitHub 仓库 / 插件包直链导入。
 *
 * 仓库模式同时支持：
 * - GitHub 仓库地址（`owner/repo`、仓库根地址、Releases / tree 子页），解析 Release 资产；
 * - 插件包下载直链与 GitHub Release 资产链接，直接下载后走统一预览。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PluginAddSheet(
    viewModel: PluginsViewModel,
    onImportFile: () -> Unit,
    onDismiss: () -> Unit
) {
    var linkMode by rememberSaveable { mutableStateOf(false) }
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.resetRepositoryResolve() }
    // 选完仓库资产 / 提交直链后统一进入 Reading；弹层让位给读取进度与安装预览。
    LaunchedEffect(importState) {
        if (importState is PluginImportState.Reading) onDismiss()
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.resetRepositoryResolve() }
    }

    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        if (linkMode) {
            RepositoryOrLinkForm(viewModel = viewModel)
        } else {
            AddOptions(
                onImportFile = onImportFile,
                onOpenLink = { linkMode = true }
            )
        }
    }
}

@Composable
private fun AddOptions(
    onImportFile: () -> Unit,
    onOpenLink: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg)
            .padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Text(
            text = stringResource(R.string.plugins_import),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        SettingsGroup {
            SettingsRow(
                icon = FeatherIcons.Package,
                title = stringResource(R.string.plugins_add_from_file),
                subtitle = stringResource(R.string.plugins_add_from_file_desc),
                onClick = onImportFile
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Github,
                title = stringResource(R.string.plugins_add_from_repository),
                subtitle = stringResource(R.string.plugins_add_from_repository_desc),
                onClick = onOpenLink
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepositoryOrLinkForm(viewModel: PluginsViewModel) {
    val t = LocalUIDensityTokens.current
    var input by rememberSaveable { mutableStateOf("") }
    val resolveState by viewModel.repositoryResolve.collectAsStateWithLifecycle()
    val resolving = resolveState is PluginRepositoryResolveState.Resolving
    val choose = resolveState as? PluginRepositoryResolveState.Choose
    val failed = resolveState as? PluginRepositoryResolveState.Failed
    val parsed = classifyPluginImportInput(input)
    val valid = parsed !is PluginImportInput.Invalid
    val repository = (parsed as? PluginImportInput.Repository)?.repository
    val showRiskNotice = valid && (repository == null || !PluginOfficialRepositories.isOfficial(repository))
    val choices = choose?.assets.orEmpty()
    val canSubmit = input.isNotBlank() && valid && !resolving

    fun submit() {
        if (canSubmit) viewModel.submitImportInput(input)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.82f).dp)
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = stringResource(R.string.plugins_add_from_repository),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.plugins_add_repository_prompt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AppTextField(
                value = input,
                onValueChange = {
                    input = it
                    if (resolveState !is PluginRepositoryResolveState.Idle &&
                        resolveState !is PluginRepositoryResolveState.Resolving
                    ) {
                        viewModel.resetRepositoryResolve()
                    }
                },
                label = stringResource(R.string.plugins_add_repository_label),
                placeholder = stringResource(R.string.plugins_repository_short_hint),
                supportingText = if (input.isNotBlank() && !valid) {
                    { Text(stringResource(R.string.plugins_error_import_input_invalid)) }
                } else {
                    null
                },
                isError = input.isNotBlank() && !valid,
                enabled = !resolving,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                colors = dialogTextFieldColors()
            )
            if (showRiskNotice) {
                RepositoryRiskNotice()
            }
            if (choices.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.plugins_add_repository_choose),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Card(
                    shape = RoundedCornerShape(Radius.mdLarge),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        choices.forEachIndexed { index, asset ->
                            if (index > 0) SettingsDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        choose?.let { viewModel.installFromRepository(it.repository, asset) }
                                    }
                                    .padding(
                                        horizontal = Spacing.lg,
                                        vertical = t.scale(12)
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    FeatherIcons.Package,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(t.scale(16))
                                )
                                Spacer(Modifier.width(Spacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = asset.pluginId,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "v${asset.version}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    FeatherIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.semanticColors.subtleText,
                                    modifier = Modifier.size(t.scale(18))
                                )
                            }
                        }
                    }
                }
            }
            failed?.let {
                Text(
                    text = stringResource(it.messageRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        HorizontalDivider()
        if (choices.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md)
            ) {
                Button(
                    onClick = ::submit,
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (resolving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(t.scale(18)),
                            strokeWidth = t.scale(2),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(stringResource(R.string.plugins_install))
                    }
                }
            }
        }
    }
}

@Composable
private fun RepositoryRiskNotice() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.semanticColors.warningContainer,
        contentColor = MaterialTheme.semanticColors.onWarningContainer,
        shape = RoundedCornerShape(Radius.mdLarge)
    ) {
        Row(
            modifier = Modifier.padding(Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.Top
        ) {
            Icon(FeatherIcons.AlertCircle, contentDescription = null)
            Text(
                text = stringResource(R.string.plugins_add_repository_risk),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}