package com.aiverse.feature.plugins.presentation

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.aiverse.R
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Radius
import com.aiverse.core.theme.Spacing
import com.aiverse.feature.plugins.domain.newmodel.PluginContent
// P3c / P3d 相关类型（PluginStoreSection/PluginStoreViewModel/PluginStoreItem/PluginStorePreview/
// PluginWebBridge/PluginWebViewFactory/PluginWebViewCache/PluginWebBridgeInstaller/PluginWebPanelScreen）
// 与 DevPluginsPage 均已由并行子代理落地到本包，同包直接引用，无需 import。
import com.aiverse.feature.settings.presentation.component.SettingsDivider
import com.aiverse.feature.settings.presentation.component.SettingsGroup
import compose.icons.FeatherIcons
import compose.icons.feathericons.Activity
import compose.icons.feathericons.BookOpen
import compose.icons.feathericons.MessageSquare
import compose.icons.feathericons.Monitor
import compose.icons.feathericons.Server
import compose.icons.feathericons.Settings
import compose.icons.feathericons.Terminal
import compose.icons.feathericons.Tool
import compose.icons.feathericons.Users
import compose.icons.feathericons.Zap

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

internal data class PluginContentItem(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val category: PluginContentCategory
)

/** 插件贡献的类别；详情页按它聚合成「插件能力」里的可展开分组。 */
internal enum class PluginContentCategory(val titleRes: Int, val descriptionRes: Int) {
    SKILLS(R.string.plugins_capability_skills, R.string.plugins_capability_skills_desc),
    AGENTS(R.string.plugins_capability_agents, R.string.plugins_capability_agents_desc),
    WORKSPACE_TOOLS(
        R.string.plugins_capability_workspace_tools,
        R.string.plugins_capability_workspace_tools_desc
    ),
    UI_ENTRIES(R.string.plugins_capability_ui_entries, R.string.plugins_capability_ui_entries_desc),
    LANGUAGE_SERVERS(
        R.string.plugins_capability_language_servers,
        R.string.plugins_capability_language_servers_desc
    ),
    TOOLS(R.string.plugins_capability_tools, R.string.plugins_capability_tools_desc),
    HOOKS(R.string.plugins_capability_hooks, R.string.plugins_capability_hooks_desc),
    MCP(R.string.plugins_capability_mcp, R.string.plugins_capability_mcp_desc),
    PROVIDERS(R.string.plugins_capability_providers, R.string.plugins_capability_providers_desc),
    SESSIONS(R.string.plugins_capability_sessions, R.string.plugins_capability_sessions_desc),
    MODEL_ACCESS(R.string.plugins_model_access_section, R.string.plugins_model_access_desc),
    SHIZUKU(R.string.plugins_shizuku_section, R.string.plugins_shizuku_section),
    SSH(R.string.plugins_ssh_section, R.string.plugins_ssh_section),
    OVERLAY(R.string.plugins_overlay_section, R.string.plugins_overlay_section),
    BACKUP(R.string.plugins_backup_section, R.string.plugins_backup_section)
}

internal data class PluginCapabilityGroup(
    val category: PluginContentCategory,
    val icon: ImageVector,
    val title: String,
    val description: String,
    val items: List<PluginContentItem>
)

/**
 * 插件能力按类别聚合。权限类（模型调用 / Shizuku / SSH / 悬浮窗 / 备份）与语言服务不在其中：
 * 前者在详情页上方以开关形式给出，后者有独立的「语言服务」分组带安装按钮，避免同一页重复列两遍。
 */
@Composable
internal fun pluginCapabilityGroups(
    content: PluginContent,
    languageTag: String
): List<PluginCapabilityGroup> {
    val excluded = setOf(
        PluginContentCategory.MODEL_ACCESS,
        PluginContentCategory.SHIZUKU,
        PluginContentCategory.SSH,
        PluginContentCategory.OVERLAY,
        PluginContentCategory.BACKUP,
        PluginContentCategory.LANGUAGE_SERVERS
    )
    return pluginContentItems(content, languageTag)
        .filterNot { it.category in excluded }
        .groupBy { it.category }
        .map { (category, items) ->
            PluginCapabilityGroup(
                category = category,
                icon = items.first().icon,
                title = stringResource(category.titleRes),
                description = stringResource(category.descriptionRes),
                items = items
            )
        }
        .sortedBy { it.category.ordinal }
}

/** 插件贡献逐项：(图标, 标题, 描述)。详情页与安装预览共用同一套条目。 */
@Composable
internal fun pluginContentItems(content: PluginContent, languageTag: String): List<PluginContentItem> {
    val items = mutableListOf<PluginContentItem>()
    content.skills.forEach { entry ->
        items += PluginContentItem(
            FeatherIcons.BookOpen,
            entry.localId,
            entry.skill.description,
            PluginContentCategory.SKILLS
        )
    }
    content.agents.forEach { entry ->
        items += PluginContentItem(
            FeatherIcons.Users,
            entry.localId,
            entry.definition.description,
            PluginContentCategory.AGENTS
        )
    }
    content.workspaceTools.forEach { entry ->
        items += PluginContentItem(
            FeatherIcons.Tool,
            entry.title.resolve(languageTag),
            entry.description.resolve(languageTag),
            PluginContentCategory.WORKSPACE_TOOLS
        )
    }
    content.uiEntries.forEach { entry ->
        items += PluginContentItem(
            FeatherIcons.Settings,
            entry.title.resolve(languageTag),
            entry.slot.orEmpty(),
            PluginContentCategory.UI_ENTRIES
        )
    }
    content.tools.forEach { entry ->
        items += PluginContentItem(
            FeatherIcons.Zap,
            entry.title.resolve(languageTag),
            entry.description.resolve(languageTag),
            PluginContentCategory.TOOLS
        )
    }
    content.hooks.forEach { entry ->
        items += PluginContentItem(
            FeatherIcons.Activity,
            entry.event,
            entry.handler,
            PluginContentCategory.HOOKS
        )
    }
    content.mcp.forEach { entry ->
        items += PluginContentItem(
            FeatherIcons.Server,
            entry.originalName,
            mcpDescription(entry),
            PluginContentCategory.MCP
        )
    }
    content.providers.forEach { provider ->
        items += PluginContentItem(
            FeatherIcons.Server,
            "${provider.name.resolve(languageTag)} · ${stringResource(R.string.plugins_providers_section)}",
            "${provider.baseUrl} · ${stringResource(R.string.plugins_providers_desc)}",
            PluginContentCategory.PROVIDERS
        )
    }
    content.modelAccess?.let { declaration ->
        items += PluginContentItem(
            FeatherIcons.Server,
            stringResource(R.string.plugins_model_access_section),
            "${declaration.purpose} · ${stringResource(R.string.plugins_model_access_desc)}",
            PluginContentCategory.MODEL_ACCESS
        )
    }
    content.shizuku?.let { declaration ->
        items += PluginContentItem(
            FeatherIcons.Terminal,
            stringResource(R.string.plugins_shizuku_section),
            declaration.purpose,
            PluginContentCategory.SHIZUKU
        )
    }
    content.overlay?.let { declaration ->
        items += PluginContentItem(
            FeatherIcons.Monitor,
            stringResource(R.string.plugins_overlay_section),
            declaration.purpose,
            PluginContentCategory.OVERLAY
        )
    }
    content.sessionSources.forEach { entry ->
        items += PluginContentItem(
            FeatherIcons.MessageSquare,
            entry.title.resolve(languageTag),
            entry.localId,
            PluginContentCategory.SESSIONS
        )
    }
    return items
}

/** 在 [SettingsGroup] 内绘制插件贡献列表；空列表时显示无内容提示。 */
@Composable
internal fun PluginContentRows(content: PluginContent, languageTag: String, active: Boolean) {
    val t = LocalUIDensityTokens.current
    val items = pluginContentItems(content, languageTag)
    if (items.isEmpty()) {
        Text(
            text = stringResource(R.string.plugins_no_contents),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = t.listCellPaddingVertical)
        )
    } else {
        items.forEachIndexed { index, item ->
            if (index > 0) SettingsDivider()
            ContentRow(
                icon = item.icon,
                title = item.title,
                description = item.description,
                active = active
            )
        }
    }
}

@Composable
internal fun ContentRow(icon: ImageVector, title: String, description: String, active: Boolean) {
    val t = LocalUIDensityTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (active) 1f else 0.5f)
            .padding(horizontal = Spacing.lg, vertical = t.scale(10)),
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
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(t.scale(17))
            )
        }
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
