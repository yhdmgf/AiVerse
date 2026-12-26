package com.aiverse.feature.plugins.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.aiverse.core.ui.AppDropdownMenu
import com.aiverse.core.ui.AppMenuItem
import com.aiverse.R
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import com.aiverse.core.ui.AppSwitch
import com.aiverse.core.ui.AppTextField
import com.aiverse.feature.agent.domain.shizuku.ShizukuState
import com.aiverse.feature.plugins.data.PluginPackageManager
import com.aiverse.feature.plugins.data.index.PluginIndexSource
import com.aiverse.feature.plugins.data.index.PluginSourceError
// P3c / P3d 相关类型（PluginStoreSection/PluginStoreViewModel/PluginStoreItem/PluginStorePreview/
// PluginWebBridge/PluginWebViewFactory/PluginWebViewCache/PluginWebBridgeInstaller/PluginWebPanelScreen）
// 与 DevPluginsPage 均已由并行子代理落地到本包，同包直接引用，无需 import。
import com.aiverse.feature.plugins.runtime.PluginRuntimeStatus
import com.aiverse.feature.settings.presentation.component.SettingsDivider
import com.aiverse.feature.settings.presentation.component.SettingsGroup
import com.aiverse.feature.settings.presentation.component.SettingsRow
import com.aiverse.feature.settings.presentation.component.openUrl
import compose.icons.FeatherIcons
import compose.icons.feathericons.Bell
import compose.icons.feathericons.BookOpen
import compose.icons.feathericons.ChevronDown
import compose.icons.feathericons.Code
import compose.icons.feathericons.Globe
import compose.icons.feathericons.Package
import compose.icons.feathericons.Terminal

/**
 * 插件设置主界面。
 *
 * 适配说明：
 * - 密度：全部间距/圆角/尺寸统一走 [Spacing] / [Radius] / [LocalUIDensityTokens.scale]，不引入硬编码 dp；
 *   列表行内垂直内边距用 [LocalUIDensityTokens.listCellPaddingVertical]（11dp 基准），对齐 AiVerse 设置页 SettingsRow。
 * - `plugin.status == PluginStatus.OK` 在 AiVerse 无对应字段，改用 `manifest != null && content != null`
 *   （清单与贡献可读即视为可用）；[InstalledPlugin.content] 可空，逐字段用安全访问。
 * - `plugin.record.enabled` 改用 AiVerse 顶层 [InstalledPlugin.enabled]。
 * - 跨 feature 复用 AiVerse 设置页组件（SettingsGroup/SettingsRow/SettingsDivider/SettingsGroupHeader/
 *   LazyGroupItem/ModelSearchField/SettingsEmptyState/McpPill/openUrl/settingsPageBackground），
 *   均为同模块 internal，依赖铁律允许（settings.presentation.component）。
 *
 * TODO(P2): 仅剩 data 层类型（permission/开发者/商店设置仓库、PluginDevPackageBuilder）与
 * [PluginManager.devDir] / [PluginManager.prepareDependencies] 待 AiVerse 新插件 data/domain 层补齐；
 * P3a（data.index）/ P3c（PluginStore*）/ P3d（PluginWeb*、PluginWebPanelScreen）/ DevPluginsPage
 * 均已由并行子代理落地为同包/同源类型，可直接编译。
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PluginSettingsSheet(
    devMode: Boolean,
    devRootPath: String,
    sources: List<PluginIndexSource>,
    sourceError: PluginSourceError?,
    downloadMirror: String,
    updateNotifyEnabled: Boolean,
    packageManager: PluginPackageManager,
    onSetUpdateNotifyEnabled: (Boolean) -> Unit,
    onSetPackageManager: (PluginPackageManager) -> Unit,
    onAddSource: (String) -> Unit,
    onRemoveSource: (String) -> Unit,
    onSetSourceEnabled: (String, Boolean) -> Unit,
    onClearSourceError: () -> Unit,
    onSetDownloadMirror: (String) -> Unit,
    onSetDevMode: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xl)
        ) {
            Text(
                text = stringResource(R.string.plugins_settings_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(vertical = Spacing.md)
            )
            PluginIndexSettingsSection(
                sources = sources,
                sourceError = sourceError,
                downloadMirror = downloadMirror,
                updateNotifyEnabled = updateNotifyEnabled,
                packageManager = packageManager,
                onSetUpdateNotifyEnabled = onSetUpdateNotifyEnabled,
                onSetPackageManager = onSetPackageManager,
                onAddSource = onAddSource,
                onRemoveSource = onRemoveSource,
                onSetSourceEnabled = onSetSourceEnabled,
                onClearSourceError = onClearSourceError,
                onSetDownloadMirror = onSetDownloadMirror
            )
            // 两张设置卡之间留出更明显的间隙（原 md 偏小，视觉上贴在一起）。
            Spacer(modifier = Modifier.height(Spacing.lg))
            PluginDeveloperSection(
                devMode = devMode,
                devRootPath = devRootPath,
                onSetDevMode = onSetDevMode
            )
        }
    }
}

/**
 * 索引与镜像设置卡：源入口行点开 [PluginSourceSheet] 管理列表，镜像地址仍在卡内直接编辑。
 *
 * 源从原来的多行文本框改成独立弹层后，本卡只保留一行入口与源数量摘要，避免弹层套弹层的高度失控。
 */
@Composable
private fun PluginIndexSettingsSection(
    sources: List<PluginIndexSource>,
    sourceError: PluginSourceError?,
    downloadMirror: String,
    updateNotifyEnabled: Boolean,
    packageManager: PluginPackageManager,
    onSetUpdateNotifyEnabled: (Boolean) -> Unit,
    onSetPackageManager: (PluginPackageManager) -> Unit,
    onAddSource: (String) -> Unit,
    onRemoveSource: (String) -> Unit,
    onSetSourceEnabled: (String, Boolean) -> Unit,
    onClearSourceError: () -> Unit,
    onSetDownloadMirror: (String) -> Unit
) {
    var showSources by rememberSaveable { mutableStateOf(false) }
    var packageMenuExpanded by remember { mutableStateOf(false) }
    SettingsGroup {
        SettingsRow(
            icon = FeatherIcons.Bell,
            title = stringResource(R.string.plugins_update_notify_title),
            subtitle = stringResource(R.string.plugins_update_notify_desc),
            trailing = {
                AppSwitch(
                    checked = updateNotifyEnabled,
                    onCheckedChange = onSetUpdateNotifyEnabled
                )
            }
        )
        SettingsDivider()
        Box {
            SettingsRow(
                icon = FeatherIcons.Package,
                title = stringResource(R.string.plugins_package_manager_title),
                subtitle = stringResource(R.string.plugins_package_manager_desc, packageManager.id),
                onClick = { packageMenuExpanded = true }
            )
            AppDropdownMenu(
                expanded = packageMenuExpanded,
                onDismissRequest = { packageMenuExpanded = false }
            ) {
                PluginPackageManager.entries.forEach { manager ->
                    AppMenuItem(
                        label = stringResource(
                            when (manager) {
                                PluginPackageManager.NPM -> R.string.plugins_package_manager_npm
                                PluginPackageManager.PNPM -> R.string.plugins_package_manager_pnpm
                            }
                        ),
                        checked = manager == packageManager,
                        onClick = {
                            packageMenuExpanded = false
                            onSetPackageManager(manager)
                        }
                    )
                }
            }
        }
        SettingsDivider()
        SettingsRow(
            icon = FeatherIcons.Globe,
            title = stringResource(R.string.plugins_store_sources_label),
            subtitle = stringResource(R.string.plugins_source_count, sources.size),
            onClick = { showSources = true }
        )
        SettingsDivider()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            val mirrorInvalid = downloadMirror.isNotBlank() &&
                !downloadMirror.trim().let { it.startsWith("http://") || it.startsWith("https://") }
            AppTextField(
                value = downloadMirror,
                onValueChange = onSetDownloadMirror,
                label = stringResource(R.string.plugins_store_mirror_label),
                placeholder = stringResource(R.string.plugins_store_mirror_placeholder),
                supportingText = {
                    Text(
                        stringResource(
                            if (mirrorInvalid) R.string.plugins_store_mirror_invalid
                            else R.string.plugins_store_mirror_hint
                        )
                    )
                },
                isError = mirrorInvalid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )
        }
    }

    if (showSources) {
        PluginSourceSheet(
            sources = sources,
            error = sourceError,
            onAddSource = onAddSource,
            onRemoveSource = onRemoveSource,
            onSetSourceEnabled = onSetSourceEnabled,
            onClearError = onClearSourceError,
            onDismiss = { showSources = false }
        )
    }
}

@Composable
private fun PluginDeveloperSection(
    devMode: Boolean,
    devRootPath: String,
    onSetDevMode: (Boolean) -> Unit
) {
    val t = LocalUIDensityTokens.current
    SettingsGroup {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.plugins_dev_mode),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.plugins_dev_mode_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AppSwitch(checked = devMode, onCheckedChange = onSetDevMode)
        }
        if (devMode) {
            SettingsDivider()
            Text(
                text = stringResource(R.string.plugins_dev_root, devRootPath),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md)
            )
        }
        // 文档入口：关于插件（使用手册）与开发插件（编写规则），点击跳官网。
        // 与开发者开关合入同一张卡（行间用 SettingsDivider 分隔），避免两张 SettingsGroup 背靠背贴死。
        // SettingsRow 默认已带右箭头，不再手动传 trailing，修掉每行两个箭头的显示 bug。
        val docsContext = LocalContext.current
        SettingsDivider()
        SettingsRow(
            icon = FeatherIcons.BookOpen,
            title = stringResource(R.string.plugins_docs_about),
            onClick = { openUrl(docsContext, PLUGIN_DOCS_URL) }
        )
        SettingsDivider()
        SettingsRow(
            icon = FeatherIcons.Code,
            title = stringResource(R.string.plugins_docs_dev),
            onClick = { openUrl(docsContext, PLUGIN_DEV_DOCS_URL) }
        )
    }
}

internal fun ShizukuState.statusLabelRes(): Int = when (this) {
    ShizukuState.NOT_INSTALLED -> R.string.settings_shizuku_status_not_installed
    ShizukuState.NOT_RUNNING -> R.string.settings_shizuku_status_not_running
    ShizukuState.PERMISSION_DENIED -> R.string.settings_shizuku_status_denied
    ShizukuState.READY -> R.string.settings_shizuku_status_ready
}

/** 插件使用手册（官方文档站「关于插件」页）。 */
private const val PLUGIN_DOCS_URL = "https://www.aivapp.cn/guide/scripts"

/** 插件开发规则（官方文档站「开发插件」页）。 */
private const val PLUGIN_DEV_DOCS_URL = "https://www.aivapp.cn/advanced/plugin"

/**
 * 插件页顶栏的运行时状态入口：胶囊显示当前容器状态，点开查看支持的运行时与状态说明。
 * 插件进程跑在本地容器里，因此状态按运行容器的 rootfs 与初始化标记判定。
 */
@Composable
internal fun PluginRuntimeStatusAction(status: PluginRuntimeStatus?, onRefresh: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val accent = pluginRuntimeStatusColor(status)

    Box {
        Row(
            modifier = Modifier
                .padding(end = Spacing.xs)
                .clip(RoundedCornerShape(Radius.pill))
                .background(accent.copy(alpha = 0.12f))
                .clickable {
                    onRefresh()
                    expanded = true
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = FeatherIcons.Terminal,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = pluginRuntimeStatusLabel(status),
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 132.dp)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = FeatherIcons.ChevronDown,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
        }

        AppDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            PluginRuntimeStatusMenu(status)
        }
    }
}

@Composable
private fun PluginRuntimeStatusMenu(status: PluginRuntimeStatus?) {
    val accent = pluginRuntimeStatusColor(status)
    Column(
        modifier = Modifier
            .width(244.dp)
            .padding(vertical = Spacing.xs)
    ) {
        PluginRuntimeMenuLabel(stringResource(R.string.plugins_runtime_support_title))
        PluginRuntimeSupportRow(FeatherIcons.Code, stringResource(R.string.plugins_runtime_support_node))
        PluginRuntimeSupportRow(FeatherIcons.Terminal, stringResource(R.string.plugins_runtime_support_python))
        SettingsDivider()
        Spacer(modifier = Modifier.height(Spacing.xs))
        PluginRuntimeMenuLabel(stringResource(R.string.plugins_runtime_current_title))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(accent, CircleShape)
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text(
                text = pluginRuntimeStatusLabel(status),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = accent
            )
        }
        Text(
            text = pluginRuntimeStatusHint(status),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.md)
        )
    }
}

@Composable
private fun PluginRuntimeMenuLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.semanticColors.subtleText,
        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
    )
}

@Composable
private fun PluginRuntimeSupportRow(icon: ImageVector, name: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(Radius.sm)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun pluginRuntimeStatusLabel(status: PluginRuntimeStatus?): String = when (status) {
    PluginRuntimeStatus.READY -> stringResource(R.string.plugins_runtime_status_ready)
    PluginRuntimeStatus.NOT_INITIALIZED -> stringResource(R.string.plugins_runtime_status_uninitialized)
    PluginRuntimeStatus.NOT_INSTALLED -> stringResource(R.string.plugins_runtime_status_not_installed)
    null -> stringResource(R.string.plugins_runtime_status_checking)
}

@Composable
private fun pluginRuntimeStatusHint(status: PluginRuntimeStatus?): String = when (status) {
    PluginRuntimeStatus.READY -> stringResource(R.string.plugins_runtime_hint_ready)
    PluginRuntimeStatus.NOT_INITIALIZED -> stringResource(R.string.plugins_runtime_hint_uninitialized)
    PluginRuntimeStatus.NOT_INSTALLED -> stringResource(R.string.plugins_runtime_hint_not_installed)
    null -> stringResource(R.string.plugins_runtime_hint_checking)
}

@Composable
private fun pluginRuntimeStatusColor(status: PluginRuntimeStatus?): Color = when (status) {
    PluginRuntimeStatus.READY -> MaterialTheme.semanticColors.success
    PluginRuntimeStatus.NOT_INITIALIZED -> MaterialTheme.semanticColors.warning
    PluginRuntimeStatus.NOT_INSTALLED, null -> MaterialTheme.colorScheme.onSurfaceVariant
}
