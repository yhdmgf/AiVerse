package com.aiverse.feature.settings.presentation.component

import android.net.Uri
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.aiverse.core.theme.LocalSurfaceGlassStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.feature.plugins.domain.PluginUiSlots
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.presentation.currentLanguageTag
import com.aiverse.feature.plugins.presentation.pluginPageIcon
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AppTextField
import com.aiverse.R
import com.aiverse.feature.settings.data.repository.AppThemeMode
import com.aiverse.feature.settings.domain.model.WelcomeEntry
import com.aiverse.feature.settings.presentation.SkillImportState
import com.aiverse.feature.agent.domain.skill.SkillImportError
import compose.icons.FeatherIcons
import compose.icons.feathericons.ArrowLeft
import compose.icons.feathericons.BarChart2
import compose.icons.feathericons.Book
import compose.icons.feathericons.Database
import compose.icons.feathericons.BookOpen
import compose.icons.feathericons.Box
import compose.icons.feathericons.Volume2
import compose.icons.feathericons.Cloud
import compose.icons.feathericons.Cpu
import compose.icons.feathericons.FileText
import compose.icons.feathericons.Globe
import compose.icons.feathericons.HardDrive
import compose.icons.feathericons.Info
import compose.icons.feathericons.Lock
import compose.icons.feathericons.MessageSquare
import compose.icons.feathericons.PieChart
import compose.icons.feathericons.RefreshCw
import compose.icons.feathericons.Save
import compose.icons.feathericons.Server
import compose.icons.feathericons.Shield
import compose.icons.feathericons.Sliders
import compose.icons.feathericons.Terminal
import compose.icons.feathericons.Clock
import compose.icons.feathericons.Users
import compose.icons.feathericons.User
import compose.icons.feathericons.Wifi
import compose.icons.feathericons.Zap
import com.aiverse.feature.onboarding.domain.OnboardingStep
import com.aiverse.feature.onboarding.presentation.onboardingTarget
import com.aiverse.feature.terminal.data.repository.TerminalSettings

/** 大屏右栏未选中分区时的占位提示。 */
@Composable
internal fun SettingsDetailPlaceholder() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.settings_select_section_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.semanticColors.subtleText
        )
    }
}

/** 设置首页：每个分区一个可点击的二级菜单入口。 */
@Composable
internal fun SettingsMenu(
    scrollState: ScrollState,
    // 玻璃档顶栏要浮在内容上，列表顶部让出这条内边距，滚动内容才会从顶栏下面穿过。
    topInset: Dp = 0.dp,
    themeMode: AppThemeMode,
    terminalSettings: TerminalSettings,
    memoryEnabled: Boolean?,
    onToggleMemory: (Boolean) -> Unit,
    ttsEnabled: Boolean?,
    schedulerEnabled: Boolean?,
    currentLanguageDisplayName: String,
    welcomeEntries: List<WelcomeEntry>,
    onOpenWelcomeEntriesSheet: () -> Unit,
    onOpenTerminalSettingsSheet: () -> Unit,
    onOpenLanguageSheet: () -> Unit,
    onOpenManual: () -> Unit,
    onRerunOnboarding: () -> Unit,
    pluginPages: List<PluginPage>,
    onOpenPluginPage: (PluginPage) -> Unit,
    onOpen: (SettingsSection) -> Unit
) {
    val pluginLanguageTag = currentLanguageTag()
    val t = LocalUIDensityTokens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = topInset)
            .padding(horizontal = t.md)
            .padding(bottom = t.xl),
        verticalArrangement = Arrangement.spacedBy(t.sm)
    ) {
        // ── 通用设置 ──
        SettingsGroupHeader(text = stringResource(R.string.settings_category_general))
        SettingsGroup {
            SettingsRow(
                icon = FeatherIcons.Sliders,
                iconKey = "settings.general",
                title = stringResource(SettingsSection.General.titleRes),
                onClick = { onOpen(SettingsSection.General) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.MessageSquare,
                title = stringResource(R.string.settings_welcome_entries),
                subtitle = stringResource(
                    R.string.settings_welcome_entries_count,
                    welcomeEntries.size,
                    WELCOME_ENTRIES_MAX
                ),
                onClick = onOpenWelcomeEntriesSheet
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Sliders,
                iconKey = "settings.appearance",
                title = stringResource(R.string.settings_appearance),
                onClick = { onOpen(SettingsSection.Appearance) },
                trailing = {
                    Text(
                        text = stringResource(themeMode.labelRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.semanticColors.subtleText
                    )
                }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Terminal,
                iconKey = "settings.terminal",
                title = stringResource(R.string.terminal_settings_title),
                onClick = onOpenTerminalSettingsSheet,
                trailing = {
                    Text(
                        text = stringResource(terminalSettings.theme.nameRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.semanticColors.subtleText
                    )
                }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Globe,
                iconKey = "settings.language",
                title = stringResource(R.string.settings_language),
                onClick = onOpenLanguageSheet,
                trailing = {
                    Text(
                        text = currentLanguageDisplayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.semanticColors.subtleText
                    )
                }
            )
            PluginSettingsRows(pluginPages, PluginUiSlots.SETTINGS_GENERAL, pluginLanguageTag, onOpenPluginPage)
        }

        // ── AI 配置 ──
        SettingsGroupHeader(text = stringResource(R.string.settings_category_ai))
        SettingsGroup {
            SettingsRow(
                icon = FeatherIcons.Cloud,
                iconKey = "settings.providers",
                title = stringResource(SettingsSection.Providers.titleRes),
                onClick = { onOpen(SettingsSection.Providers) },
                modifier = Modifier.onboardingTarget(OnboardingStep.CONFIG_PROVIDER)
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Cpu,
                iconKey = "settings.defaultModels",
                title = stringResource(SettingsSection.DefaultModels.titleRes),
                onClick = { onOpen(SettingsSection.DefaultModels) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Box,
                iconKey = "settings.mcp",
                title = stringResource(SettingsSection.Mcp.titleRes),
                onClick = { onOpen(SettingsSection.Mcp) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Book,
                iconKey = "settings.skills",
                title = stringResource(SettingsSection.Skills.titleRes),
                onClick = { onOpen(SettingsSection.Skills) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Box,
                iconKey = "settings.plugins",
                title = stringResource(SettingsSection.Plugins.titleRes),
                onClick = { onOpen(SettingsSection.Plugins) }
            )
            if (ttsEnabled == true) {
                SettingsDivider()
                SettingsRow(
                    icon = FeatherIcons.Volume2,
                    title = stringResource(SettingsSection.Tts.titleRes),
                    onClick = { onOpen(SettingsSection.Tts) }
                )
            }
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Users,
                iconKey = "settings.subAgents",
                title = stringResource(SettingsSection.SubAgents.titleRes),
                onClick = { onOpen(SettingsSection.SubAgents) }
            )
            if (schedulerEnabled == true) {
                SettingsDivider()
                SettingsRow(
                    icon = FeatherIcons.Clock,
                    title = stringResource(SettingsSection.ScheduledTasks.titleRes),
                    onClick = { onOpen(SettingsSection.ScheduledTasks) }
                )
            }
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.MessageSquare,
                iconKey = "settings.prompts",
                title = stringResource(SettingsSection.Prompts.titleRes),
                onClick = { onOpen(SettingsSection.Prompts) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.User,
                title = stringResource(SettingsSection.Roles.titleRes),
                onClick = { onOpen(SettingsSection.Roles) }
            )
            // 记忆开启时显示此入口行（右侧 chevron，纯导航进管理页）；关闭后整行隐藏。启/停开关只在插件页记忆卡片。
            if (memoryEnabled == true) {
                SettingsDivider()
                SettingsRow(
                    icon = FeatherIcons.Database,
                    title = stringResource(SettingsSection.Memory.titleRes),
                    onClick = { onOpen(SettingsSection.Memory) }
                )
            }
            PluginSettingsRows(pluginPages, PluginUiSlots.SETTINGS_AI, pluginLanguageTag, onOpenPluginPage)
        }

        // ── 运行环境 ──
        SettingsGroupHeader(text = stringResource(R.string.settings_category_environment))
        SettingsGroup {
            SettingsRow(
                icon = FeatherIcons.HardDrive,
                iconKey = "settings.container",
                title = stringResource(SettingsSection.Container.titleRes),
                onClick = { onOpen(SettingsSection.Container) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Globe,
                iconKey = "settings.proxy",
                title = stringResource(SettingsSection.Proxy.titleRes),
                onClick = { onOpen(SettingsSection.Proxy) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Server,
                iconKey = "settings.remoteServers",
                title = stringResource(SettingsSection.RemoteServers.titleRes),
                onClick = { onOpen(SettingsSection.RemoteServers) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Wifi,
                title = stringResource(SettingsSection.WebServer.titleRes),
                onClick = { onOpen(SettingsSection.WebServer) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Globe,
                title = stringResource(SettingsSection.SearchProvider.titleRes),
                onClick = { onOpen(SettingsSection.SearchProvider) }
            )
            PluginSettingsRows(pluginPages, PluginUiSlots.SETTINGS_ENVIRONMENT, pluginLanguageTag, onOpenPluginPage)
        }

        // ── 权限与后台 ──
        SettingsGroupHeader(text = stringResource(R.string.settings_category_permissions))
        SettingsGroup {
            SettingsRow(
                icon = FeatherIcons.Lock,
                iconKey = "settings.permissions",
                title = stringResource(SettingsSection.Permissions.titleRes),
                onClick = { onOpen(SettingsSection.Permissions) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Shield,
                iconKey = "settings.appPermissions",
                title = stringResource(SettingsSection.AppPermissions.titleRes),
                onClick = { onOpen(SettingsSection.AppPermissions) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.RefreshCw,
                iconKey = "settings.backgroundRun",
                title = stringResource(SettingsSection.BackgroundRun.titleRes),
                onClick = { onOpen(SettingsSection.BackgroundRun) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Zap,
                title = stringResource(R.string.phone_control_title),
                onClick = { onOpen(SettingsSection.PhoneControl) }
            )
            PluginSettingsRows(pluginPages, PluginUiSlots.SETTINGS_PERMISSIONS, pluginLanguageTag, onOpenPluginPage)
        }

        // ── 数据与诊断 ──
        SettingsGroupHeader(text = stringResource(R.string.settings_category_data))
        SettingsGroup {
            SettingsRow(
                icon = FeatherIcons.BarChart2,
                iconKey = "settings.tokenStats",
                title = stringResource(SettingsSection.TokenStats.titleRes),
                onClick = { onOpen(SettingsSection.TokenStats) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.PieChart,
                iconKey = "settings.storage",
                title = stringResource(SettingsSection.Storage.titleRes),
                onClick = { onOpen(SettingsSection.Storage) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Save,
                iconKey = "settings.backup",
                title = stringResource(SettingsSection.Backup.titleRes),
                onClick = { onOpen(SettingsSection.Backup) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.MessageSquare,
                iconKey = "settings.sessionManagement",
                title = stringResource(SettingsSection.SessionManagement.titleRes),
                onClick = { onOpen(SettingsSection.SessionManagement) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.FileText,
                iconKey = "settings.log",
                title = stringResource(SettingsSection.Log.titleRes),
                onClick = { onOpen(SettingsSection.Log) }
            )
            PluginSettingsRows(pluginPages, PluginUiSlots.SETTINGS_DATA, pluginLanguageTag, onOpenPluginPage)
        }

        // ── 帮助与关于 ──
        SettingsGroupHeader(text = stringResource(R.string.settings_category_help))
        SettingsGroup {
            SettingsRow(
                icon = FeatherIcons.BookOpen,
                iconKey = "settings.userGuide",
                title = stringResource(R.string.settings_user_guide),
                onClick = onOpenManual
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Zap,
                iconKey = "settings.onboarding",
                title = stringResource(R.string.settings_rerun_onboarding),
                onClick = onRerunOnboarding
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Info,
                iconKey = "settings.about",
                title = stringResource(SettingsSection.About.titleRes),
                onClick = { onOpen(SettingsSection.About) }
            )
            PluginSettingsRows(pluginPages, PluginUiSlots.SETTINGS_HELP, pluginLanguageTag, onOpenPluginPage)
        }
    }

}

/** 插件槽位入口行：按槽位追加到对应分组末尾，只留图标 + 入口标题（#484）。 */
@Composable
private fun PluginSettingsRows(
    pages: List<PluginPage>,
    slot: String,
    languageTag: String,
    onOpen: (PluginPage) -> Unit
) {
    pages.filter { it.slot == slot }.forEach { page ->
        SettingsDivider()
        SettingsRow(
            icon = pluginPageIcon(page.icon),
            title = page.title.resolve(languageTag).ifBlank { page.pluginId },
            onClick = { onOpen(page) }
        )
    }
}

/** 导入结果弹窗：导入中显示转圈；完成时展示成功数量与逐个跳过原因（整体失败则直接报错误）。 */
@Composable
internal fun SkillImportResultDialog(state: SkillImportState, onDismiss: () -> Unit) {
    val t = LocalUIDensityTokens.current
    when (state) {
        SkillImportState.Idle -> Unit
        SkillImportState.Running -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.skills_import_running)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            },
            confirmButton = {}
        )
        is SkillImportState.Done -> {
            val report = state.report
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(stringResource(R.string.skills_import_result_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(t.xs)) {
                        val fatal = report.fatal
                        if (fatal != null) {
                            Text(stringResource(fatal.messageRes()))
                        } else {
                            Text(
                                stringResource(
                                    if (report.failures.isEmpty()) R.string.skills_import_success
                                    else R.string.skills_import_partial,
                                    report.imported.size,
                                    report.failures.size
                                )
                            )
                            report.failures.forEach { failure ->
                                Text(
                                    text = stringResource(
                                        R.string.skills_import_failure_line,
                                        failure.name,
                                        stringResource(failure.error.messageRes())
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_got_it)) }
                }
            )
        }
    }
}

/** 「从 GitHub 拉取」对话框：输入仓库地址，确认后交给 ViewModel 下载源码 zip 并导入技能。 */
@Composable
internal fun GithubSkillImportDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val t = LocalUIDensityTokens.current
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.skills_import_github_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(t.sm)) {
                Text(
                    text = stringResource(R.string.skills_import_github_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AppTextField(
                    value = url,
                    onValueChange = { url = it },
                    placeholder = stringResource(R.string.skills_import_github_placeholder),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(url.trim()) }, enabled = url.isNotBlank()) {
                Text(stringResource(R.string.common_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

private fun SkillImportError.messageRes(): Int = when (this) {
    SkillImportError.INVALID_NAME -> R.string.skills_import_error_invalid_name
    SkillImportError.NAME_CONFLICT -> R.string.skills_import_error_name_conflict
    SkillImportError.EMPTY_CONTENT -> R.string.skills_import_error_empty_content
    SkillImportError.NO_SKILL_FOUND -> R.string.skills_import_error_no_skill
    SkillImportError.INVALID_ARCHIVE -> R.string.skills_import_error_invalid_archive
    SkillImportError.UNSUPPORTED_FILE -> R.string.skills_import_error_unsupported_file
    SkillImportError.INVALID_URL -> R.string.skills_import_error_invalid_url
    SkillImportError.NETWORK_ERROR -> R.string.skills_import_error_network
    SkillImportError.IO_FAILED -> R.string.skills_import_error_io
}

/** 顶栏返回键：玻璃档做成 iOS/ETA 那种圆形毛玻璃按钮，其它档沿用原来的无底色图标按钮。 */
@Composable
internal fun GlassBackIconButton(onClick: () -> Unit) {
    val desc = stringResource(R.string.common_back)
    if (!LocalSurfaceGlassStyle.current) {
        IconButton(onClick = onClick) {
            Icon(FeatherIcons.ArrowLeft, contentDescription = desc)
        }
        return
    }
    Box(
        modifier = Modifier
            .padding(start = 6.dp)
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.20f))
            .border(1.dp, Color.White.copy(alpha = 0.32f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            FeatherIcons.ArrowLeft,
            contentDescription = desc,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(19.dp)
        )
    }
}
