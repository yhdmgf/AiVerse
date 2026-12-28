package com.aiverse.feature.browser.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aiverse.R
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import com.aiverse.core.ui.AppSwitch
import com.aiverse.feature.agent.domain.tool.browser.BrowserBookmark
import com.aiverse.feature.agent.domain.tool.browser.BrowserHistoryEntry
import com.aiverse.feature.agent.domain.tool.browser.BrowserUserAgentPreset
import com.aiverse.feature.settings.presentation.component.SettingsDivider
import com.aiverse.feature.settings.presentation.component.SettingsGroup
import com.aiverse.feature.settings.presentation.component.SettingsRow
import compose.icons.FeatherIcons
import compose.icons.feathericons.ArrowLeft
import compose.icons.feathericons.Bookmark
import compose.icons.feathericons.Camera
import compose.icons.feathericons.Check
import compose.icons.feathericons.Clock
import compose.icons.feathericons.Code
import compose.icons.feathericons.Globe
import compose.icons.feathericons.Monitor
import compose.icons.feathericons.Moon
import compose.icons.feathericons.Plus
import compose.icons.feathericons.Sliders
import compose.icons.feathericons.Smartphone
import compose.icons.feathericons.Sun
import compose.icons.feathericons.Tablet
import compose.icons.feathericons.Trash2
import compose.icons.feathericons.X

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserMenuSheet(
    sheetState: androidx.compose.material3.SheetState,
    nightMode: Boolean,
    devToolsOpen: Boolean,
    userAgentPreset: BrowserUserAgentPreset,
    customUserAgent: String,
    bookmarks: List<BrowserBookmark>,
    history: List<BrowserHistoryEntry>,
    homepage: String,
    currentUrl: String,
    onDismiss: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleDevTools: () -> Unit,
    onSelectUaPreset: (BrowserUserAgentPreset) -> Unit,
    onCaptureScreenshot: () -> Unit,
    onAddBookmark: () -> Unit,
    onOpenBookmark: (BrowserBookmark) -> Unit,
    onDeleteBookmark: (BrowserBookmark) -> Unit,
    onOpenHistory: (BrowserHistoryEntry) -> Unit,
    onClearHistory: () -> Unit,
    onSetHomepageCurrent: () -> Unit,
    onClearHomepage: () -> Unit,
    onClearCache: () -> Unit
) {
    // 菜单层级：0 = 一级主菜单，1 = 二级 UA 场景，2 = 二级书签，3 = 二级历史，4 = 二级主页设置
    var menuLevel by rememberSaveable { mutableStateOf(0) }

    val sheetTitleRes = when (menuLevel) {
        1 -> R.string.browser_ua_section
        2 -> R.string.browser_bookmarks_title
        3 -> R.string.browser_history_title
        4 -> R.string.browser_homepage_title
        else -> R.string.browser_menu_title
    }

    AdaptiveModalBottomSheet(
        onDismissRequest = {
            menuLevel = 0
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.semanticColors.pageBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.xl)
        ) {
            // 顶部标题栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (menuLevel != 0) {
                    IconButton(
                        onClick = { menuLevel = 0 },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            FeatherIcons.ArrowLeft,
                            contentDescription = stringResource(R.string.common_back),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(Spacing.xs))
                }
                Text(
                    text = stringResource(sheetTitleRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            when (menuLevel) {
                0 -> {
                    // 一级菜单：单行按钮列表（夜间模式、开发者工具、浏览器标识、截图、书签、历史、主页、清除缓存）
                    val uaIcon: ImageVector = when (userAgentPreset) {
                        BrowserUserAgentPreset.DEFAULT -> FeatherIcons.Globe
                        BrowserUserAgentPreset.ANDROID_PHONE -> FeatherIcons.Smartphone
                        BrowserUserAgentPreset.ANDROID_TABLET -> FeatherIcons.Tablet
                        BrowserUserAgentPreset.DESKTOP_PC -> FeatherIcons.Monitor
                        BrowserUserAgentPreset.IPHONE -> FeatherIcons.Smartphone
                        BrowserUserAgentPreset.IPAD -> FeatherIcons.Tablet
                        BrowserUserAgentPreset.CUSTOM -> FeatherIcons.Sliders
                    }

                    SettingsGroup {
                        // 1. 夜间模式
                        SettingsRow(
                            icon = if (nightMode) FeatherIcons.Moon else FeatherIcons.Sun,
                            title = stringResource(R.string.browser_night_mode_title),
                            trailing = {
                                AppSwitch(
                                    checked = nightMode,
                                    onCheckedChange = { onToggleNightMode() }
                                )
                            }
                        )

                        SettingsDivider()

                        // 2. 开发者工具
                        SettingsRow(
                            icon = FeatherIcons.Code,
                            title = stringResource(R.string.browser_devtools_title),
                            trailing = {
                                AppSwitch(
                                    checked = devToolsOpen,
                                    onCheckedChange = { onToggleDevTools() }
                                )
                            }
                        )

                        SettingsDivider()

                        // 3. 浏览器标识 (UA) - 单行按钮，点击展开二级菜单
                        SettingsRow(
                            icon = uaIcon,
                            title = stringResource(R.string.browser_ua_section),
                            trailing = {
                                Text(
                                    text = stringResource(userAgentPreset.titleRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = { menuLevel = 1 }
                        )

                        SettingsDivider()

                        // 4. 截图（免权限保存到工作区 + 分享）
                        SettingsRow(
                            icon = FeatherIcons.Camera,
                            title = stringResource(R.string.browser_screenshot),
                            onClick = { onCaptureScreenshot() }
                        )

                        SettingsDivider()

                        // 5. 书签 - 点击展开二级书签列表
                        SettingsRow(
                            icon = FeatherIcons.Bookmark,
                            title = stringResource(R.string.browser_bookmarks_title),
                            trailing = {
                                Text(
                                    text = bookmarks.size.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = { menuLevel = 2 }
                        )

                        SettingsDivider()

                        // 6. 历史记录 - 点击展开二级历史列表
                        SettingsRow(
                            icon = FeatherIcons.Clock,
                            title = stringResource(R.string.browser_history_title),
                            trailing = {
                                Text(
                                    text = history.size.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = { menuLevel = 3 }
                        )

                        SettingsDivider()

                        // 7. 主页 - 点击展开二级主页设置
                        SettingsRow(
                            icon = FeatherIcons.Globe,
                            title = stringResource(R.string.browser_homepage_title),
                            trailing = {
                                Text(
                                    text = if (homepage.isNotBlank()) homepage else stringResource(R.string.browser_homepage_unset),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            onClick = { menuLevel = 4 }
                        )

                        SettingsDivider()

                        // 8. 清除缓存（清 HTTP 缓存 + Cookie + 网站数据，危险操作二次确认）
                        SettingsRow(
                            icon = FeatherIcons.Trash2,
                            title = stringResource(R.string.browser_clear_cache),
                            onClick = { onClearCache() }
                        )
                    }
                }

                1 -> {
                    // 二级菜单：选择 User-Agent 场景
                    SettingsGroup {
                        val presets = BrowserUserAgentPreset.entries
                        presets.forEachIndexed { index, preset ->
                            if (index > 0) SettingsDivider()
                            val selected = preset == userAgentPreset
                            val icon: ImageVector = when (preset) {
                                BrowserUserAgentPreset.DEFAULT -> FeatherIcons.Globe
                                BrowserUserAgentPreset.ANDROID_PHONE -> FeatherIcons.Smartphone
                                BrowserUserAgentPreset.ANDROID_TABLET -> FeatherIcons.Tablet
                                BrowserUserAgentPreset.DESKTOP_PC -> FeatherIcons.Monitor
                                BrowserUserAgentPreset.IPHONE -> FeatherIcons.Smartphone
                                BrowserUserAgentPreset.IPAD -> FeatherIcons.Tablet
                                BrowserUserAgentPreset.CUSTOM -> FeatherIcons.Sliders
                            }
                            val subtitle = if (preset == BrowserUserAgentPreset.CUSTOM && customUserAgent.isNotBlank()) {
                                customUserAgent
                            } else {
                                stringResource(preset.descRes)
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        menuLevel = 0
                                        onSelectUaPreset(preset)
                                    }
                                    .padding(horizontal = Spacing.lg, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(Spacing.md))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(preset.titleRes),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (selected) {
                                    Spacer(Modifier.width(Spacing.sm))
                                    Icon(
                                        imageVector = FeatherIcons.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // 二级菜单：书签（添加当前页 + 列表，左滑删除）
                    SettingsGroup {
                        SettingsRow(
                            icon = FeatherIcons.Plus,
                            title = stringResource(R.string.browser_bookmarks_add_current),
                            enabled = currentUrl.isNotBlank(),
                            onClick = { onAddBookmark() }
                        )
                        if (bookmarks.isEmpty()) {
                            SettingsDivider()
                            Text(
                                text = stringResource(R.string.browser_bookmarks_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = 16.dp)
                            )
                        } else {
                            bookmarks.forEach { bookmark ->
                                SettingsDivider()
                                BrowserBookmarkItemRow(
                                    bookmark = bookmark,
                                    onClick = { onOpenBookmark(bookmark) },
                                    onDelete = { onDeleteBookmark(bookmark) }
                                )
                            }
                        }
                    }
                }

                3 -> {
                    // 二级菜单：历史记录（列表 + 清空）
                    SettingsGroup {
                        SettingsRow(
                            icon = FeatherIcons.Trash2,
                            title = stringResource(R.string.browser_history_clear),
                            enabled = history.isNotEmpty(),
                            onClick = { onClearHistory() }
                        )
                        if (history.isEmpty()) {
                            SettingsDivider()
                            Text(
                                text = stringResource(R.string.browser_history_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = 16.dp)
                            )
                        } else {
                            history.forEach { entry ->
                                SettingsDivider()
                                SettingsRow(
                                    icon = FeatherIcons.Clock,
                                    title = entry.title.ifBlank { entry.url },
                                    subtitle = entry.url,
                                    onClick = { onOpenHistory(entry) }
                                )
                            }
                        }
                    }
                }

                4 -> {
                    // 二级菜单：主页设置
                    SettingsGroup {
                        SettingsRow(
                            icon = FeatherIcons.Globe,
                            title = stringResource(R.string.browser_homepage_set_current),
                            subtitle = if (currentUrl.isNotBlank()) currentUrl else stringResource(R.string.browser_homepage_unset),
                            enabled = currentUrl.isNotBlank(),
                            onClick = { onSetHomepageCurrent() }
                        )
                        SettingsDivider()
                        SettingsRow(
                            icon = FeatherIcons.X,
                            title = stringResource(R.string.browser_homepage_clear),
                            enabled = homepage.isNotBlank(),
                            onClick = { onClearHomepage() }
                        )
                    }
                }
            }
        }
    }
}

