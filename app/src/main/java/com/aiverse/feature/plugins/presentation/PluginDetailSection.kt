package com.aiverse.feature.plugins.presentation

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aiverse.R
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AppSwitch
import com.aiverse.core.ui.ChevronRotationStyle
import com.aiverse.core.ui.ExpandableChevronIcon
import com.aiverse.core.ui.SegmentedTabs
import com.aiverse.feature.agent.domain.shizuku.ShizukuState
import com.aiverse.feature.plugins.data.index.repositoryDisplayName
import com.aiverse.feature.plugins.domain.InstalledPlugin
import com.aiverse.feature.plugins.domain.PluginHookEvents
import com.aiverse.feature.plugins.domain.PluginInstallOrigin
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.runtime.PluginDependencyUiState
// P3c / P3d 相关类型（PluginStoreSection/PluginStoreViewModel/PluginStoreItem/PluginStorePreview/
// PluginWebBridge/PluginWebViewFactory/PluginWebViewCache/PluginWebBridgeInstaller/PluginWebPanelScreen）
// 与 DevPluginsPage 均已由并行子代理落地到本包，同包直接引用，无需 import。
import com.aiverse.feature.settings.presentation.component.McpPill
import com.aiverse.feature.settings.presentation.component.SettingsDivider
import com.aiverse.feature.settings.presentation.component.SettingsGroup
import com.aiverse.feature.settings.presentation.component.SettingsGroupHeader
import com.aiverse.feature.settings.presentation.component.SettingsRow
import com.aiverse.feature.settings.presentation.component.openUrl
import compose.icons.FeatherIcons
import compose.icons.feathericons.Book
import compose.icons.feathericons.Code
import compose.icons.feathericons.Github
import compose.icons.feathericons.Package
import compose.icons.feathericons.Settings
import compose.icons.feathericons.Tag
import compose.icons.feathericons.User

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

/**
 * 插件详情与配置页面：
 * 采用 SegmentedTabs 分段控件，将【插件管理（AiVerse 固定配置）】与【插件配置（WebView 专属配置页面）】清晰分离，
 * 若插件未声明专属配置页面（configPage）则直接全屏展示原生管理页面，无缝融入 App 主题。
 */
@Composable
internal fun PluginDetailSection(
    plugin: InstalledPlugin,
    onToggleEnabled: (Boolean) -> Unit,
    pendingToggle: Boolean? = null,
    bridgeFactory: ((page: PluginPage, post: (String) -> Unit, onClosePage: () -> Unit) -> PluginWebBridge)? = null,
    onClosePage: () -> Unit = {},
    dependencyState: PluginDependencyUiState? = null,
    onPrepareDependencies: () -> Unit = {},
    shizukuGranted: Boolean = false,
    shizukuState: ShizukuState = ShizukuState.NOT_INSTALLED,
    onSetShizukuGranted: (Boolean) -> Unit = {},
    sshGranted: Boolean = false,
    onSetSshGranted: (Boolean) -> Unit = {},
    overlayGranted: Boolean = false,
    onSetOverlayGranted: (Boolean) -> Unit = {},
    backupGranted: Boolean = false,
    onSetBackupGranted: (Boolean) -> Unit = {},
    chatDisplayGranted: Boolean = false,
    onSetChatDisplayGranted: (Boolean) -> Unit = {},
    selectedThemeKey: String? = null,
    onSelectPluginTheme: (com.aiverse.feature.plugins.domain.newmodel.PluginTheme) -> Unit = {},
    onClearPluginTheme: () -> Unit = {},
    onInstallLanguageServers: () -> Unit = {}
) {
    val t = LocalUIDensityTokens.current
    val languageTag = currentLanguageTag()
    val configPage = plugin.content?.configPage
    val hasConfigPage = plugin.isActive && configPage != null && bridgeFactory != null
    var selectedTab by remember(plugin.id, plugin.isActive) { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (hasConfigPage) {
            SegmentedTabs(
                selected = selectedTab,
                labels = listOf(
                    stringResource(R.string.plugins_tab_manage),
                    stringResource(R.string.plugins_tab_config)
                ),
                onSelect = { selectedTab = it },
                modifier = Modifier
                    .padding(horizontal = Spacing.lg)
                    .padding(top = Spacing.sm, bottom = Spacing.sm)
            )
        }

        // 内容区必须用 weight(1f) 吃掉「顶栏 + 分段控件」剩下的高度。
        // 之前这里是 Column 的末位子项直接 fillMaxSize：它会按整屏高度测量，把内容顶出屏幕底部，
        // 表现就是「插件管理 / 插件配置要往下滑一段才看全、上方顶栏像不见了」。
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (!hasConfigPage || selectedTab == 0) {
                // Tab 0: AiVerse 固定配置与管理页面
                PluginNativeConfigContent(
                    plugin = plugin,
                    languageTag = languageTag,
                    onToggleEnabled = onToggleEnabled,
                    pendingToggle = pendingToggle,
                    dependencyState = dependencyState,
                    onPrepareDependencies = onPrepareDependencies,
                    shizukuGranted = shizukuGranted,
                    shizukuState = shizukuState,
                    onSetShizukuGranted = onSetShizukuGranted,
                    sshGranted = sshGranted,
                    onSetSshGranted = onSetSshGranted,
                    overlayGranted = overlayGranted,
                    onSetOverlayGranted = onSetOverlayGranted,
                    backupGranted = backupGranted,
                    onSetBackupGranted = onSetBackupGranted,
                    chatDisplayGranted = chatDisplayGranted,
                    onSetChatDisplayGranted = onSetChatDisplayGranted,
                    selectedThemeKey = selectedThemeKey,
                    onSelectPluginTheme = onSelectPluginTheme,
                    onClearPluginTheme = onClearPluginTheme,
                    onInstallLanguageServers = onInstallLanguageServers
                )
            } else {
                // Tab 1: 插件自己的专属 WebView 配置页面
                // TODO(P3d): PluginWebPanelScreen 待 P3d 落地。
                PluginWebPanelScreen(
                    page = configPage,
                    onClosePage = onClosePage,
                    bridgeFactory = { post, onClose ->
                        bridgeFactory(configPage, post, onClose)
                    },
                    modifier = Modifier.fillMaxSize(),
                    applySystemBarInsets = false
                )
            }
        }
    }
}

/** 插件原生的固定配置列表。 */
@Composable
private fun PluginNativeConfigContent(
    plugin: InstalledPlugin,
    languageTag: String,
    onToggleEnabled: (Boolean) -> Unit,
    pendingToggle: Boolean? = null,
    dependencyState: PluginDependencyUiState? = null,
    onPrepareDependencies: () -> Unit = {},
    shizukuGranted: Boolean = false,
    shizukuState: ShizukuState = ShizukuState.NOT_INSTALLED,
    onSetShizukuGranted: (Boolean) -> Unit = {},
    sshGranted: Boolean = false,
    onSetSshGranted: (Boolean) -> Unit = {},
    overlayGranted: Boolean = false,
    onSetOverlayGranted: (Boolean) -> Unit = {},
    backupGranted: Boolean = false,
    onSetBackupGranted: (Boolean) -> Unit = {},
    chatDisplayGranted: Boolean = false,
    onSetChatDisplayGranted: (Boolean) -> Unit = {},
    selectedThemeKey: String? = null,
    onSelectPluginTheme: (com.aiverse.feature.plugins.domain.newmodel.PluginTheme) -> Unit = {},
    onClearPluginTheme: () -> Unit = {},
    onInstallLanguageServers: () -> Unit = {}
) {
    val t = LocalUIDensityTokens.current
    val manifest = plugin.manifest
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg)
            .padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Spacer(Modifier.height(Spacing.xs))

        // 头部卡片：状态 / 发布者 / 版本 / 简介 / 能力摘要，启停开关固定在卡片底部。
        PluginHeaderCard(
            plugin = plugin,
            languageTag = languageTag,
            onToggleEnabled = onToggleEnabled,
            pendingToggle = pendingToggle
        )

        val installable = plugin.content?.languageServers.orEmpty().filter { !it.install.isNullOrEmpty() }
        if (installable.isNotEmpty()) {
            SettingsGroupHeader(text = "语言服务")
            SettingsGroup {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "安装语言服务",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = installable.joinToString("、") { it.localId },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onInstallLanguageServers) { Text("安装") }
                }
            }
        }

        val pluginThemes = plugin.content?.themes.orEmpty()
        if (pluginThemes.isNotEmpty()) {
            SettingsGroupHeader(text = stringResource(R.string.plugins_themes_section))
            SettingsGroup {
                pluginThemes.forEachIndexed { index, theme ->
                    if (index > 0) SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = theme.spec.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.plugins_themes_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AppSwitch(
                            checked = selectedThemeKey == theme.key,
                            onCheckedChange = { checked ->
                                if (checked) onSelectPluginTheme(theme) else onClearPluginTheme()
                            },
                            enabled = plugin.isActive
                        )
                    }
                }
            }
        }

        if (plugin.content?.shizuku != null || plugin.content?.ssh != null || plugin.content?.overlay != null || plugin.content?.backup != null || plugin.content?.hooks?.any { it.event == PluginHookEvents.CHAT_MESSAGE_DISPLAY } == true) {
            SettingsGroupHeader(text = stringResource(R.string.plugins_permissions_section))
            SettingsGroup {
                plugin.content?.shizuku?.let { declaration ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.plugins_shizuku_section),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = declaration.purpose,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (shizukuState != ShizukuState.READY) {
                                Text(
                                    text = stringResource(
                                        R.string.plugins_shizuku_system_state,
                                        stringResource(shizukuState.statusLabelRes())
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        AppSwitch(
                            checked = shizukuGranted,
                            onCheckedChange = onSetShizukuGranted,
                            enabled = plugin.isActive
                        )
                    }
                }

                if (plugin.content?.shizuku != null && (plugin.content?.ssh != null || plugin.content?.overlay != null || plugin.content?.backup != null)) {
                    SettingsDivider()
                }

                plugin.content?.ssh?.let { declaration ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.plugins_ssh_section),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = declaration.purpose,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AppSwitch(
                            checked = sshGranted,
                            onCheckedChange = onSetSshGranted,
                            enabled = plugin.isActive
                        )
                    }
                }

                if (plugin.content?.ssh != null && (plugin.content?.overlay != null || plugin.content?.backup != null)) {
                    SettingsDivider()
                }

                plugin.content?.overlay?.let { declaration ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.plugins_overlay_section),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = declaration.purpose,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!canDrawOverlays) {
                                Text(
                                    text = stringResource(R.string.plugins_overlay_system_missing),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        AppSwitch(
                            checked = overlayGranted,
                            onCheckedChange = onSetOverlayGranted,
                            enabled = plugin.isActive && canDrawOverlays
                        )
                    }
                }

                if (plugin.content?.overlay != null && plugin.content?.backup != null) {
                    SettingsDivider()
                }

                plugin.content?.backup?.let { declaration ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.plugins_backup_section),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = declaration.purpose,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AppSwitch(
                            checked = backupGranted,
                            onCheckedChange = onSetBackupGranted,
                            enabled = plugin.isActive
                        )
                    }
                }

                if (plugin.content?.hooks?.any { it.event == PluginHookEvents.CHAT_MESSAGE_DISPLAY } == true) {
                    if (plugin.content?.backup != null) SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.plugins_chat_display_section),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.plugins_chat_display_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AppSwitch(
                            checked = chatDisplayGranted,
                            onCheckedChange = onSetChatDisplayGranted,
                            enabled = plugin.isActive
                        )
                    }
                }
            }
        }

        if (manifest != null) {
            SettingsGroupHeader(text = stringResource(R.string.plugins_section_info))
            SettingsGroup {
                SettingsRow(
                    icon = FeatherIcons.Tag,
                    title = stringResource(R.string.plugins_info_version),
                    trailing = { PluginInfoValue("v${manifest.version}") }
                )
                SettingsDivider()
                SettingsRow(
                    icon = FeatherIcons.User,
                    title = stringResource(R.string.plugins_info_publisher),
                    trailing = { PluginInfoValue(manifest.publisher) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = FeatherIcons.Book,
                    title = stringResource(R.string.plugins_info_license),
                    trailing = { PluginInfoValue(manifest.license) }
                )
                SettingsDivider()
                // 来源按安装记录还原：索引安装显示来源名（官方 / 非官方），本地包才显示「本地导入」。
                SettingsRow(
                    icon = FeatherIcons.Package,
                    title = stringResource(R.string.plugins_info_origin),
                    trailing = { PluginInfoValue(pluginOriginText(plugin)) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = FeatherIcons.Code,
                    title = stringResource(R.string.plugins_info_plugin_api),
                    trailing = { PluginInfoValue("v${manifest.pluginApi}") }
                )
                SettingsDivider()
                SettingsRow(
                    icon = FeatherIcons.Github,
                    title = stringResource(R.string.plugins_info_repository),
                    onClick = { openUrl(context, manifest.repository) }
                )
            }

            // 插件能力：按类别聚合、可展开，权限类（模型调用 / Shizuku / SSH / 悬浮窗 / 备份）
            // 已在上方以开关形式给出，不重复列在这里。
            val capabilityGroups = plugin.content
                ?.let { pluginCapabilityGroups(it, languageTag) }
                .orEmpty()
            if (capabilityGroups.isNotEmpty()) {
                SettingsGroupHeader(text = stringResource(R.string.plugins_section_capabilities))
                SettingsGroup {
                    capabilityGroups.forEachIndexed { index, group ->
                        if (index > 0) SettingsDivider()
                        CapabilityGroupRow(group = group, active = plugin.isActive)
                    }
                }
            }
        }

        val dependency = plugin.content?.runtime?.dependencies
        if (dependency != null) {
            SettingsGroupHeader(text = stringResource(R.string.plugins_section_dependencies))
            SettingsGroup {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val ready = dependencyState?.ready ?: plugin.record.dependenciesReady
                        Text(
                            text = stringResource(
                                if (ready) R.string.plugins_dependencies_ready
                                else R.string.plugins_dependencies_missing
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = dependency.file.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        dependencyState?.message?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    TextButton(
                        onClick = onPrepareDependencies,
                        enabled = dependencyState?.running != true
                    ) {
                        Text(
                            stringResource(
                                if (dependencyState?.running == true) R.string.plugins_dependencies_preparing
                                else R.string.plugins_dependencies_prepare
                            )
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginHeaderCard(
    plugin: InstalledPlugin,
    languageTag: String,
    onToggleEnabled: (Boolean) -> Unit,
    pendingToggle: Boolean? = null
) {
    val t = LocalUIDensityTokens.current
    val manifest = plugin.manifest
    val groups = plugin.content?.let { pluginCapabilityGroups(it, languageTag) }.orEmpty()
    val healthy = manifest != null && plugin.content != null
    val (statusBackground, statusForeground) = when {
        !healthy -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        plugin.enabled -> MaterialTheme.semanticColors.successContainer to MaterialTheme.semanticColors.onSuccessContainer
        else -> MaterialTheme.semanticColors.capsuleSurface to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val version = manifest?.version?.toString() ?: plugin.record.version
    val publisher = manifest?.publisher?.takeIf { it.isNotBlank() }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Radius.lg),
        color = MaterialTheme.semanticColors.cardSurface,
        shadowElevation = t.scale(0)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Spacing.lg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(t.scale(56))
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(Radius.lg)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    PluginIconContent(
                        icon = plugin.content?.icon,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconSize = t.scale(30),
                        shape = RoundedCornerShape(Radius.lg)
                    )
                }
                Spacer(modifier = Modifier.width(Spacing.lg))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(
                        text = plugin.displayName(languageTag),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(Spacing.xs))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(t.scale(6))
                    ) {
                        McpPill(
                            text = pluginStatusText(plugin),
                            textColor = statusForeground,
                            backgroundColor = statusBackground
                        )
                        if (publisher != null) {
                            val (publisherBackground, publisherContent) = plugin.publisherBadgeColors()
                            McpPill(
                                text = publisher,
                                textColor = publisherContent,
                                backgroundColor = publisherBackground,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        Text(
                            text = "v$version",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val description = manifest?.description?.resolve(languageTag)
                    if (!description.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (groups.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(t.scale(6)),
                            verticalArrangement = Arrangement.spacedBy(t.scale(4))
                        ) {
                            groups.take(4).forEach { group ->
                                McpPill(
                                    text = stringResource(
                                        R.string.plugins_capability_pill,
                                        group.title,
                                        group.items.size
                                    ),
                                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    backgroundColor = MaterialTheme.semanticColors.capsuleSurface
                                )
                            }
                            if (groups.size > 4) {
                                McpPill(
                                    text = stringResource(
                                        R.string.plugins_capability_more,
                                        groups.size - 4
                                    ),
                                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    backgroundColor = MaterialTheme.semanticColors.capsuleSurface
                                )
                            }
                        }
                    }
                }
            }
            SettingsDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.plugins_enable),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.plugins_enable_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AppSwitch(
                    checked = (pendingToggle ?: plugin.enabled) && healthy,
                    onCheckedChange = onToggleEnabled,
                    enabled = healthy && pendingToggle == null
                )
            }
        }
    }
}

/** 头部状态胶囊文案：清单/贡献读不出来算损坏，其余按启停区分。 */
@Composable
private fun pluginStatusText(plugin: InstalledPlugin): String = when {
    plugin.manifest == null || plugin.content == null -> stringResource(R.string.plugins_status_damaged)
    plugin.enabled -> stringResource(R.string.plugins_status_active)
    else -> stringResource(R.string.plugins_status_disabled)
}

/** 来源文案：索引安装区分官方 / 非官方并带上来源名；仓库与链接导入展示各自来源。 */
@Composable
private fun pluginOriginText(plugin: InstalledPlugin): String {
    val record = plugin.record
    return when (record.origin) {
        PluginInstallOrigin.KIND_INDEX -> {
            val source = record.sourceName?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.plugins_tab_store)
            if (record.official) {
                stringResource(R.string.plugins_origin_index_official, source)
            } else {
                stringResource(R.string.plugins_origin_index_community, source)
            }
        }
        PluginInstallOrigin.KIND_REPOSITORY -> {
            val source = record.sourceName?.takeIf { it.isNotBlank() }
                ?: repositoryDisplayName(record.repository.orEmpty())
            if (record.official) {
                stringResource(R.string.plugins_origin_repository_official, source)
            } else {
                stringResource(R.string.plugins_origin_repository, source)
            }
        }
        PluginInstallOrigin.KIND_LINK -> stringResource(R.string.plugins_origin_link)
        else -> stringResource(R.string.plugins_origin_local)
    }
}

/** 发布者胶囊配色：官方索引用主色、非官方索引用警示色，本地包用中性胶囊色。 */
@Composable
internal fun InstalledPlugin.publisherBadgeColors(): Pair<Color, Color> = when {
    record.origin != PluginInstallOrigin.KIND_INDEX &&
        record.origin != PluginInstallOrigin.KIND_REPOSITORY ->
        MaterialTheme.semanticColors.capsuleSurface to MaterialTheme.colorScheme.onSurfaceVariant
    record.official ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    else ->
        MaterialTheme.semanticColors.warningContainer to MaterialTheme.semanticColors.onWarningContainer
}

/**
 * 能力分组行：标题 + 「N 项 · 说明」，点一下展开该类别的逐条贡献。
 */
@Composable
private fun CapabilityGroupRow(group: PluginCapabilityGroup, active: Boolean) {
    val t = LocalUIDensityTokens.current
    var expanded by rememberSaveable(group.category.name) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (active) 1f else 0.5f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(t.scale(32))
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(Radius.sm)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = group.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(t.scale(17))
                )
            }
            Spacer(modifier = Modifier.width(Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.plugins_capability_count,
                        group.items.size,
                        group.items.size,
                        group.description
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ExpandableChevronIcon(
                expanded = expanded,
                style = ChevronRotationStyle.RIGHT_DOWN,
                size = t.scale(16),
                tint = MaterialTheme.semanticColors.subtleText
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                group.items.forEach { item ->
                    ContentRow(
                        icon = item.icon,
                        title = item.title,
                        description = item.description,
                        active = active
                    )
                }
            }
        }
    }
}

@Composable
private fun PluginInfoValue(text: String) {
    val t = LocalUIDensityTokens.current
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.semanticColors.subtleText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = t.scale(190))
    )
}
