package com.aiverse.feature.settings.presentation.component

import androidx.annotation.StringRes
import androidx.compose.ui.unit.dp
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.R

/** 官网地址。 */
internal const val OFFICIAL_WEBSITE_URL = "https://www.aivapp.cn"

/** 大屏设置页左侧常驻菜单宽度。 */
internal val SettingsMenuWidth = 320.dp

/**
 * 设置页走双栏所需的**自身**最小宽度。
 *
 * 不能直接拿窗口宽度判定：大屏下设置页左边还有常驻会话侧栏，按窗口算的话
 * 小平板（约 840dp）上扇出三栏，详情区只剩 200dp 不到，根本没法用。
 */
internal val SettingsTwoPaneMinWidth = 840.dp

/** 设置页内部二级菜单分区。Menu 为首页菜单，其余为各自的二级页。 */
internal enum class SettingsSection(@param:StringRes val titleRes: Int) {
    Menu(R.string.settings_title),
    General(R.string.settings_general),
    Providers(R.string.settings_providers),
    ProviderEditor(R.string.settings_provider_editor),
    DefaultModels(R.string.settings_default_models),
    Mcp(R.string.settings_mcp),
    Skills(R.string.settings_skills),
    Prompts(R.string.prompts_title),
    Roles(R.string.settings_roles),
    Memory(R.string.settings_memory),
    PromptDetail(R.string.prompts_title),
    PromptEditor(R.string.prompts_title),
    RoleDetail(R.string.settings_roles),
    RoleEditor(R.string.settings_roles),
    SkillDetail(R.string.settings_skills),
    SkillEditor(R.string.settings_skills),
    SubAgents(R.string.settings_subagents),
    ScheduledTasks(R.string.settings_scheduled_tasks),
    SubAgentDetail(R.string.settings_subagents),
    SubAgentEditor(R.string.settings_subagents),
    Container(R.string.settings_container),
    ContainerDownloads(R.string.container_download_image),
    Proxy(R.string.proxy_title),
    Log(R.string.settings_log),
    Permissions(R.string.settings_permissions),
    AppPermissions(R.string.settings_app_permissions),
    BackgroundRun(R.string.settings_category_background),
    RemoteServers(R.string.settings_remote_servers),
    WebServer(R.string.settings_web_server),
    Storage(R.string.settings_storage),
    TokenStats(R.string.settings_token_stats_title),
    Backup(R.string.settings_backup),
    SessionManagement(R.string.settings_session_management_title),
    SessionDetail(R.string.settings_session_management_title),
    About(R.string.settings_about),
    Appearance(R.string.settings_appearance),
    AppearanceThemePacks(R.string.appearance_pack_title),
    AppearanceDensity(R.string.settings_appearance_density_title),
    AppearanceFont(R.string.settings_appearance_ui_font_title),
    Plugins(R.string.settings_plugins),
    PluginSettings(R.string.plugins_settings_title),
    Tts(R.string.settings_tts),
    PluginRepo(R.string.plugins_repo_title),
    PluginPage(R.string.settings_title),
    SearchProvider(R.string.settings_search_provider),
    SearchProviderDetail(R.string.settings_search_provider),
    PhoneControl(R.string.phone_control_title),
    PhoneControlAccessibilityGrant(R.string.a11y_grant_title),
    PhoneControlUnlock(R.string.phone_unlock),
    PhoneControlAppRules(R.string.phone_app_rules),
}

/** 路由参数 → 初始分区；空串或未知值落回设置主菜单。 */
internal fun String.toInitialSettingsSection(): SettingsSection? = when (this) {
    "providers" -> SettingsSection.Providers
    "plugins" -> SettingsSection.Plugins
    "mcp" -> SettingsSection.Mcp
    "skills" -> SettingsSection.Skills
    "phoneControl" -> SettingsSection.PhoneControl
    "search_provider" -> SettingsSection.SearchProvider
    "default_models" -> SettingsSection.DefaultModels
    "roles" -> SettingsSection.Roles
    else -> null
}

/**
 * 分区层级：0 首页菜单，1 一级分区，2 分区里再翻一层的详情 / 编辑页，3 详情页之上的编辑页。
 *
 * 只用于判定切换方向（变浅算返回）。[SettingsSection.Log] 的上一层是动态的（见 logReturnSection），
 * 层级数字对它不生效：进/出日志页的方向在 SettingsScreen 的 transitionSpec 里单独判定。
 */
internal fun SettingsSection.depth(): Int = when (this) {
    SettingsSection.Menu -> 0
    // 技能/子代理编辑页既可从列表(1) 进也可从详情页(2) 进，必须比详情页更深：
    // 同深度会让「编辑 → 详情」也被当成前进，返回时页面从右侧滑入，方向是反的。
    SettingsSection.SkillEditor,
    SettingsSection.SubAgentEditor,
    SettingsSection.PromptEditor,
    SettingsSection.RoleEditor -> 3
    SettingsSection.ProviderEditor,
    SettingsSection.PromptDetail,
    SettingsSection.RoleDetail,
    SettingsSection.SkillDetail,
    SettingsSection.SubAgentDetail,
    SettingsSection.ContainerDownloads,
    SettingsSection.Log,
    SettingsSection.PluginRepo,
    SettingsSection.PluginSettings,
    SettingsSection.SearchProvider,
    SettingsSection.AppearanceThemePacks,
    SettingsSection.AppearanceDensity,
    SettingsSection.AppearanceFont -> 2
    SettingsSection.SearchProviderDetail -> 3
    SettingsSection.PhoneControl -> 2
    SettingsSection.PhoneControlAccessibilityGrant,
    SettingsSection.PhoneControlUnlock,
    SettingsSection.PhoneControlAppRules -> 3
    else -> 1
}
