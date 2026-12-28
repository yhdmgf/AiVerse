package com.aiverse.feature.settings.presentation.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import androidx.compose.material3.Surface
import com.aiverse.core.ui.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aiverse.R
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.semanticColors
import com.aiverse.feature.settings.data.remote.ContributorWallService
import com.aiverse.feature.settings.domain.model.Contributor
import com.aiverse.feature.settings.data.repository.UpdateChannel
import compose.icons.FeatherIcons
import compose.icons.feathericons.AlertCircle
import compose.icons.feathericons.Book
import compose.icons.feathericons.Check
import com.aiverse.core.ui.ExpandableChevronIcon
import com.aiverse.core.ui.ChevronRotationStyle
import compose.icons.feathericons.Github
import compose.icons.feathericons.GitBranch
import compose.icons.feathericons.Globe
import compose.icons.feathericons.MessageCircle
import compose.icons.feathericons.RefreshCw
import compose.icons.feathericons.Server
import compose.icons.feathericons.Tag
import compose.icons.feathericons.Users

/**
 * 关于页：顶部应用信息、版本号（点击手动检查更新）、自动检查更新开关、更新通道、镜像源、
 * GitHub 仓库、开源许可证、用户协议与隐私政策。检查更新逻辑与弹窗由全局 [SettingsViewModel]
 * 承载，本页只负责触发与展示设置项。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutSection(
    updateCheckEnabled: Boolean,
    updateCheckChannel: UpdateChannel,
    updateCheckUseMirror: Boolean,
    onToggleUpdateCheck: (Boolean) -> Unit,
    onSelectChannel: (UpdateChannel) -> Unit,
    onSelectMirror: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    updateCheckSupported: Boolean,
    contributorWallService: ContributorWallService? = null
) {
    val context = LocalContext.current
    var showChannelSheet by remember { mutableStateOf(false) }
    var showMirrorSheet by remember { mutableStateOf(false) }
    // 更新设置默认收起：关于页首屏只保留版本与入口，自动检查/通道按需展开。
    var showUpdateSettings by remember { mutableStateOf(false) }

    // 贡献者墙：先展示 APK 内置快照兜底，仅在用户展开时才经统一拉取器后台刷新；无数据时整个入口不出现。
    var contributors by remember { mutableStateOf(contributorWallService?.initial().orEmpty()) }
    var showContributors by rememberSaveable { mutableStateOf(false) }
    var selectedContributor by remember { mutableStateOf<Contributor?>(null) }
    val coroutineScope = rememberCoroutineScope()

    // 展开贡献者墙时先展示本地已有的快照（磁盘缓存 / 内置），再在后台强制条件请求对账。
    // 这样每次打开都能拿到最新数据（如 CI 刚发布、或手动添加的贡献者），而无需重装或清数据。
    // DisposableEffect 确保 AboutSection 离开组合时自动取消进行中的请求。
    DisposableEffect(showContributors, contributorWallService) {
        var job: Job? = null
        if (showContributors && contributorWallService != null) {
            // 先立即用本地缓存填充，保证界面不空白且响应快。
            runCatching { contributorWallService.fetchCached() }.getOrNull()?.let { cached ->
                if (cached.isNotEmpty()) contributors = cached
            }
            // 后台对账最新数据（ETag 没变则 304 零成本，有新贡献者则本次拉到），到了就地刷新。
            job = coroutineScope.launch {
                runCatching { contributorWallService.fetch() }.getOrNull()?.let { fetched ->
                    if (fetched.isNotEmpty()) contributors = fetched
                }
            }
        }
        onDispose {
            job?.cancel()
        }
    }

    val termsUrl = stringResource(R.string.agreement_terms_url)
    val privacyUrl = stringResource(R.string.agreement_privacy_url)

    // 通过 PackageManager 读取 versionName/versionCode（项目未开启 BuildConfig）
    val appInfo = remember {
        runCatching {
            val pm = context.packageManager
            val info = pm.getPackageInfo(context.packageName, 0)
            val code = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            AppVersion(name = info.versionName ?: "unknown", code = code)
        }.getOrDefault(AppVersion("unknown", 0L))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg)
            .padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        AboutHeaderCard(appName = stringResource(R.string.app_name))

        SettingsGroup {
            // 版本：点击手动检查更新（正式包与 debug 包可检查，beta 不参与）
            SettingsRow(
                icon = FeatherIcons.Tag,
                title = stringResource(R.string.about_version),
                onClick = if (updateCheckSupported) onCheckUpdate else null,
                trailing = {
                    Text(
                        text = "v${appInfo.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.semanticColors.subtleText
                    )
                }
            )
            SettingsDivider()
            if (updateCheckSupported) {
                // 更新设置默认收起，避免自动检查、通道、镜像三项把关于页首屏撑满。
                SettingsRow(
                    icon = FeatherIcons.RefreshCw,
                    title = stringResource(R.string.about_update_settings),
                    subtitle = stringResource(R.string.about_update_settings_desc),
                    onClick = { showUpdateSettings = !showUpdateSettings },
                    // 行尾只用一个展开箭头：禁用 SettingsRow 自动补的静态右箭头，
                    // 否则与下面 trailing 的展开箭头叠成两个（issue #191）。
                    showEndChevron = false,
                    trailing = {
                        ExpandableChevronIcon(
                            expanded = showUpdateSettings,
                            style = ChevronRotationStyle.RIGHT_DOWN,
                            size = 16.dp,
                            tint = MaterialTheme.semanticColors.subtleText
                        )
                    }
                )
                // 展开 / 收起与贡献者墙同一套 AnimatedVisibility 过渡，避免内容瞬间顶开。
                AnimatedVisibility(
                    visible = showUpdateSettings,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        SettingsDivider()
                        SettingsRow(
                            icon = FeatherIcons.RefreshCw,
                            title = stringResource(R.string.about_auto_check_update),
                            subtitle = stringResource(R.string.about_auto_check_update_desc),
                            trailing = {
                                AppSwitch(
                                    checked = updateCheckEnabled,
                                    onCheckedChange = onToggleUpdateCheck
                                )
                            }
                        )
                        SettingsDivider()
                        SettingsRow(
                            icon = FeatherIcons.Globe,
                            title = stringResource(R.string.about_update_channel),
                            onClick = { showChannelSheet = true },
                            trailing = {
                                Text(
                                    text = stringResource(
                                        if (updateCheckChannel == UpdateChannel.STABLE) {
                                            R.string.update_channel_stable
                                        } else {
                                            R.string.update_channel_latest
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.semanticColors.subtleText
                                )
                            }
                        )
                        SettingsDivider()
                        SettingsRow(
                            icon = FeatherIcons.Server,
                            title = stringResource(R.string.about_update_mirror),
                            onClick = { showMirrorSheet = true },
                            trailing = {
                                Text(
                                    text = stringResource(
                                        if (updateCheckUseMirror) {
                                            R.string.about_update_mirror_value_mirror
                                        } else {
                                            R.string.about_update_mirror_value_github
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.semanticColors.subtleText
                                )
                            }
                        )
                    }
                }
                SettingsDivider()
            }
            SettingsRow(
                icon = FeatherIcons.Github,
                title = stringResource(R.string.about_github_repo),
                onClick = { openUrl(context, GITHUB_REPO_URL) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.MessageCircle,
                title = stringResource(R.string.about_feedback),
                onClick = { openUrlInSystemBrowser(context, FEEDBACK_URL) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Users,
                title = stringResource(R.string.about_qq_group),
                subtitle = QQ_GROUP_ID,
                onClick = { joinQQGroup(context, QQ_GROUP_KEY, QQ_GROUP_URL) }
            )
        }

        SettingsGroup {
            SettingsRow(
                icon = FeatherIcons.Book,
                title = stringResource(R.string.about_license),
                onClick = { openUrl(context, LICENSE_URL) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.Book,
                title = stringResource(R.string.agreement_terms),
                onClick = { openUrl(context, termsUrl) }
            )
            SettingsDivider()
            SettingsRow(
                icon = FeatherIcons.AlertCircle,
                title = stringResource(R.string.agreement_privacy),
                onClick = { openUrl(context, privacyUrl) }
            )
            if (contributors.isNotEmpty()) {
                SettingsDivider()
                // The contribute link stays above the collapsible wall so it is reachable without
                // expanding anything - the wall is for browsing, this is the one-tap call to action.
                SettingsRow(
                    icon = FeatherIcons.GitBranch,
                    title = stringResource(R.string.about_contributors_contribute_title),
                    subtitle = stringResource(R.string.about_contributors_contribute_desc),
                    onClick = { openUrlInSystemBrowser(context, CONTRIBUTE_URL) }
                )
                SettingsDivider()
                // 贡献者墙入口默认收起，与上方更新设置同一套折叠模式。
                SettingsRow(
                    icon = FeatherIcons.Users,
                    title = stringResource(R.string.about_contributors_title),
                    subtitle = stringResource(R.string.about_contributors_desc),
                    onClick = { showContributors = !showContributors },
                    showEndChevron = false,
                    trailing = {
                        ExpandableChevronIcon(
                            expanded = showContributors,
                            style = ChevronRotationStyle.RIGHT_DOWN,
                            size = 16.dp,
                            tint = MaterialTheme.semanticColors.subtleText
                        )
                    }
                )
                AnimatedVisibility(
                    visible = showContributors,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        SettingsDivider()
                        ContributorWall(
                            contributors = contributors,
                            onSelect = { selectedContributor = it }
                        )
                        Text(
                            text = stringResource(R.string.about_contributors_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.semanticColors.subtleText,
                            modifier = Modifier.padding(top = Spacing.md)
                        )
                    }
                }
            }
        }
    }

    if (showChannelSheet) {
        UpdateChannelSheet(
            current = updateCheckChannel,
            onSelect = {
                onSelectChannel(it)
                showChannelSheet = false
            },
            onDismiss = { showChannelSheet = false }
        )
    }

    if (showMirrorSheet) {
        UpdateMirrorSheet(
            current = updateCheckUseMirror,
            onSelect = {
                onSelectMirror(it)
                showMirrorSheet = false
            },
            onDismiss = { showMirrorSheet = false }
        )
    }

    selectedContributor?.let { selected ->
        ContributorDetailsDialog(
            contributor = selected,
            onDismiss = { selectedContributor = null }
        )
    }
}

/** 顶部信息卡：左 app 图标，右上 app 名，右下一句简介。 */
@Composable
private fun AboutHeaderCard(appName: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.semanticColors.cardSurface,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            Image(
                painter = painterResource(
                    if (isDark) R.drawable.app_launcher_glyph_white else R.drawable.app_launcher_glyph
                ),
                contentDescription = null,
                // 与 MT 管理器关于页的图标观感对齐：56 → 80dp，视觉主体约放大 1.4 倍。
                modifier = Modifier.size(80.dp)
            )
            Spacer(Modifier.width(Spacing.lg))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = appName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.about_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 底部单选弹窗的通用选项行：标题 + 说明 + 选中态高亮与对勾。 */
@Composable
private fun SelectionOptionRow(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(
                    imageVector = FeatherIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** 更新通道底部弹窗：稳定版 / 最新版 单选，样式对齐语言切换。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdateChannelSheet(
    current: UpdateChannel,
    onSelect: (UpdateChannel) -> Unit,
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
                .padding(bottom = Spacing.xl)
        ) {
            Text(
                text = stringResource(R.string.about_update_channel),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.md)
            )

            SelectionOptionRow(
                label = stringResource(R.string.update_channel_stable),
                description = stringResource(R.string.update_channel_stable_desc),
                selected = current == UpdateChannel.STABLE,
                onClick = {
                    onDismiss()
                    onSelect(UpdateChannel.STABLE)
                }
            )
            SelectionOptionRow(
                label = stringResource(R.string.update_channel_latest),
                description = stringResource(R.string.update_channel_latest_desc),
                selected = current == UpdateChannel.LATEST,
                onClick = {
                    onDismiss()
                    onSelect(UpdateChannel.LATEST)
                }
            )
        }
    }
}

/** 镜像源底部弹窗：优先镜像源 / 优先直连 GitHub 单选，交互与更新通道一致。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdateMirrorSheet(
    current: Boolean,
    onSelect: (Boolean) -> Unit,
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
                .padding(bottom = Spacing.xl)
        ) {
            Text(
                text = stringResource(R.string.about_update_mirror),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.md)
            )

            SelectionOptionRow(
                label = stringResource(R.string.about_update_mirror_use_mirror),
                description = stringResource(R.string.about_update_mirror_on_desc),
                selected = current,
                onClick = {
                    onDismiss()
                    onSelect(true)
                }
            )
            SelectionOptionRow(
                label = stringResource(R.string.about_update_mirror_use_github),
                description = stringResource(R.string.about_update_mirror_off_desc),
                selected = !current,
                onClick = {
                    onDismiss()
                    onSelect(false)
                }
            )
        }
    }
}

/** GitHub tag 形如 v1.7.0 / 1.7.0 / v1.7.0-rc1，提取出纯版本号。 */
internal fun parseVersionTag(tag: String): String? {
    val raw = tag.trim().removePrefix("v")
    val seg = raw.substringBefore(' ')
    return seg.ifBlank { null }
}

/**
 * 语义化版本比较：判断最新版本 [latest] 是否严格大于当前版本 [current]。
 * 若 latest 不大于 current（即最新版本已安装或当前属于开发/测试版），返回 true 表示已是最新。
 */
internal fun isUpToDate(latest: String, current: String): Boolean {
    val cmp = compareVersions(latest, current)
    return cmp <= 0
}

/**
 * 语义化版本号比较器（SemVer 兼容）：
 * 返回 >0 表示 v1 > v2，<0 表示 v1 < v2，0 表示相等。
 * 规则：
 * 1. 优先比较主.次.修（如 1.7.0 > 1.6.9）
 * 2. 主次修相同时，正式版 > 预发布版（1.7.0 > 1.7.0-rc1 > 1.7.0-dev）
 * 3. 均为预发布版时，同标识比序号（rc2 > rc1、dev.10 > dev.9），不同标识按字典序
 */
internal fun compareVersions(v1: String, v2: String): Int {
    if (v1 == v2) return 0

    val (base1, pre1) = splitVersion(v1)
    val (base2, pre2) = splitVersion(v2)

    val parts1 = base1.split('.').mapNotNull { it.toIntOrNull() }
    val parts2 = base2.split('.').mapNotNull { it.toIntOrNull() }

    val maxLen = maxOf(parts1.size, parts2.size)
    for (i in 0 until maxLen) {
        val p1 = parts1.getOrElse(i) { 0 }
        val p2 = parts2.getOrElse(i) { 0 }
        if (p1 != p2) return p1.compareTo(p2)
    }

    // 主版本号相同的情况下：
    // 正式版 (pre为空) > 预发布版 (pre不为空)
    if (pre1.isEmpty() && pre2.isNotEmpty()) return 1
    if (pre1.isNotEmpty() && pre2.isEmpty()) return -1

    return comparePreRelease(pre1, pre2)
}

private val PRE_RELEASE_TOKEN = Regex("^(\\D*?)(\\d+)$")

/**
 * 预发布段比较：「同标识 + 序号」按数字比（rc10 > rc9），避免字典序把 rc10 排在 rc9 前；
 * 标识不同或不含尾随数字时退回字典序。
 */
private fun comparePreRelease(a: String, b: String): Int {
    val ma = PRE_RELEASE_TOKEN.matchEntire(a)
    val mb = PRE_RELEASE_TOKEN.matchEntire(b)
    if (ma != null && mb != null && ma.groupValues[1] == mb.groupValues[1]) {
        return ma.groupValues[2].toInt().compareTo(mb.groupValues[2].toInt())
    }
    return a.compareTo(b)
}

internal fun splitVersion(v: String): Pair<String, String> {
    val clean = v.substringBefore('+') // 去掉构建哈希如 +g04bc2fa
    val base = clean.substringBefore('-')
    val pre = if (clean.contains('-')) clean.substringAfter('-') else ""
    return base to pre
}

private data class AppVersion(val name: String, val code: Long)

private const val GITHUB_REPO_URL = "https://github.com/yhdmgf/AiVerse"
private const val QQ_GROUP_ID = "1139652342"
private const val QQ_GROUP_KEY = "t5Gd2WKtYk0EgrJdT1GnQ5qYHMxdYrtg"
private const val QQ_GROUP_URL = "https://qm.qq.com/q/468hF5S7Ek"
private const val LICENSE_URL = "https://github.com/yhdmgf/AiVerse/blob/main/LICENSE"
private const val FEEDBACK_URL = "https://github.com/yhdmgf/AiVerse/issues/new"
private const val CONTRIBUTE_URL = "https://github.com/yhdmgf/AiVerse/fork"
