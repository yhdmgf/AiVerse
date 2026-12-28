package com.aiverse.feature.agent.presentation.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import com.aiverse.core.theme.Radius
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiverse.R
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.ui.AdaptiveModalBottomSheet
import com.aiverse.feature.agent.presentation.AgentUIMessage
import com.aiverse.feature.agent.presentation.AIAgentViewModel
import com.aiverse.feature.agent.presentation.MessageRole
import com.aiverse.feature.agent.presentation.hasVisibleContent
import com.aiverse.feature.agent.domain.model.ReasoningEffort
import compose.icons.FeatherIcons
import compose.icons.feathericons.Code
import compose.icons.feathericons.Download
import compose.icons.feathericons.MessageCircle
import compose.icons.feathericons.X
import compose.icons.feathericons.User

/**
 * 记住最后一个非空值，供 [AnimatedVisibility] 的退出动画继续渲染旧内容。
 *
 * 用普通对象而不是 [androidx.compose.runtime.MutableState] 持有：这里只需要跨重组留住上一个值，
 * 不需要它自己触发重组（源值变化本身就会重组读取点），进快照系统反而会多引发一次无效重组。
 */
@Composable
internal fun <T : Any> rememberLastNonNull(value: T?): T? {
    val holder = remember { LastNonNullHolder<T>() }
    if (value != null) holder.value = value
    return holder.value
}

private class LastNonNullHolder<T : Any>(var value: T? = null)

/**
 * 按 key 记住最后一个非空值：key 未变时跨重组留住上一个值，key 变化则只接受新值。
 *
 * 用于源值在 null（退出动画）与新值之间快速切换的场景（如会话流内依次弹出的提问面板）：
 * 不按 key 区分会让新值在旧值的退出动画里直接复用，表现为同一面板反复弹。
 * key 为 null 表示当前无内容，持有值原样返回，供退出动画继续渲染。
 */
@Composable
internal fun <K : Any, T : Any> rememberLastNonNullKeyed(key: K?, value: T?): T? {
    val holder = remember { LastNonNullKeyedHolder<K, T>() }
    if (value != null && key != null && holder.key == key) {
        holder.value = value
    } else if (value != null && key != null) {
        holder.key = key
        holder.value = value
    }
    return holder.value
}

private class LastNonNullKeyedHolder<K : Any, T : Any>(var key: K? = null, var value: T? = null)

/**
 * 消息导航时间线是否应列出该条消息：只保留「用户说的话」与「AI 的最终文本回答」。
 *
 * - 用户消息：排除系统注入的压缩分隔线（[isCompactionMarker]）与后台通知条（[isBackgroundNotification]）——
 *   它们不是用户真正说出的内容。
 * - 助手消息：排除系统卡片（压缩摘要 / 压缩失败等，见 [isSystemCardInTurn]）以及「只有思考、无正文」的
 *   消息（[reasoning] 是独立字段、不参与预览；content 无可见内容即无可视正文，不列）。
 * - 工具调用条目（[MessageRole.TOOL]）与思考过程一律不列。
 */
private fun AgentUIMessage.isTimelineEntry(): Boolean = when (role) {
    MessageRole.USER -> !isCompactionMarker && !isBackgroundNotification
    MessageRole.ASSISTANT -> !isSystemCardInTurn() && content.hasVisibleContent()
    MessageRole.TOOL -> false
}

/**
 * 当前会话的消息时间线浮窗（顶栏 ··· 菜单「消息导航」）。
 *
 * 按顺序列出当前会话各条消息，区分用户 / 助手 / 工具角色，每条取正文首行作预览；
 * 点某条关闭浮窗并滚动定位到该消息（[AIAgentViewModel.locateMessage] 登记待定位消息，
 * 聊天页在消息就绪后按 [findChatMessageIndex] 定位到对应渲染项）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageTimelineSheet(
    messages: List<AgentUIMessage>,
    onDismiss: () -> Unit,
    onSelectMessage: (AgentUIMessage) -> Unit,
) {
    AdaptiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        // 只列用户消息 + AI 最终文本回答（过滤思考过程与工具调用，见 [isTimelineEntry]）。
        val timelineEntries = messages.filter { it.isTimelineEntry() }
        // 搜索关键词（边输边过滤，仅内存数据）与「仅用户消息」过滤开关。
        var searchQuery by rememberSaveable { mutableStateOf("") }
        var onlyUser by rememberSaveable { mutableStateOf(false) }
        val keyword = searchQuery.trim()
        val filteredEntries = timelineEntries.filter { message ->
            (!onlyUser || message.role == MessageRole.USER) &&
                (keyword.isEmpty() || message.content.contains(keyword, ignoreCase = true))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
        ) {
            Text(
                text = stringResource(R.string.chat_message_navigation),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.sm)
            )
            // 关键词搜索框：纯前端过滤当前会话消息，不触发任何数据请求。复用全局胶囊搜索框，与聊天搜索等其它入口样式一致。
            ChatSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onClear = { searchQuery = "" },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg),
                placeholder = stringResource(R.string.chat_message_nav_search_hint)
            )
            Spacer(modifier = Modifier.height(Spacing.sm))
            // 「仅用户消息」过滤开关（FilterChip，风格同设置页筛选 chip）。
            FilterChip(
                selected = onlyUser,
                onClick = { onlyUser = !onlyUser },
                label = { Text(stringResource(R.string.chat_message_nav_only_user), fontSize = 13.sp) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.semanticColors.cardSurface,
                    labelColor = MaterialTheme.colorScheme.onSurface
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = onlyUser,
                    borderColor = MaterialTheme.semanticColors.subtleBorder,
                    selectedBorderColor = Color.Transparent
                ),
                modifier = Modifier.padding(horizontal = Spacing.lg)
            )
            if (filteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            if (timelineEntries.isEmpty()) R.string.chat_message_timeline_empty
                            else R.string.chat_message_nav_no_match
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    contentPadding = PaddingValues(bottom = Spacing.lg)
                ) {
                    itemsIndexed(filteredEntries, key = { _, m -> m.id }) { _, message ->
                        MessageTimelineRow(
                            message = message,
                            highlightKeyword = keyword,
                            onClick = { onSelectMessage(message) }
                        )
                    }
                }
            }
        }
    }
}

/** 消息时间线里的一行：左侧角色图标 + 正文首行预览（单行省略），关键词命中的片段用主题色加粗标出。 */
@Composable
private fun MessageTimelineRow(
    message: AgentUIMessage,
    highlightKeyword: String,
    onClick: () -> Unit,
) {
    val (roleColor, roleIcon, roleLabelRes) = when (message.role) {
        MessageRole.USER -> Triple(
            MaterialTheme.colorScheme.primary,
            FeatherIcons.User,
            R.string.chat_role_user
        )
        MessageRole.ASSISTANT -> Triple(
            MaterialTheme.colorScheme.secondary,
            FeatherIcons.MessageCircle,
            R.string.chat_role_assistant
        )
        MessageRole.TOOL -> Triple(
            MaterialTheme.colorScheme.onSurfaceVariant,
            FeatherIcons.Code,
            R.string.chat_role_tool
        )
    }
    val roleLabel = stringResource(roleLabelRes)
    val preview = remember(message.id, message.content) {
        message.content.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(120)
            ?: message.toolName
            ?: ""
    }
    // 预览正文（空则退化为角色名）。带关键词时把命中片段标为主题色加粗。
    val basePreview = preview.ifEmpty { roleLabel }
    val primary = MaterialTheme.colorScheme.primary
    val displayText = remember(basePreview, highlightKeyword, primary) {
        if (highlightKeyword.isEmpty()) {
            AnnotatedString(basePreview)
        } else {
            buildAnnotatedString {
                val lower = basePreview.lowercase()
                val keywordLower = highlightKeyword.lowercase()
                var cursor = 0
                while (true) {
                    val index = lower.indexOf(keywordLower, startIndex = cursor)
                    if (index < 0) break
                    append(basePreview.substring(cursor, index))
                    withStyle(SpanStyle(color = primary, fontWeight = FontWeight.Bold)) {
                        append(basePreview.substring(index, index + keywordLower.length))
                    }
                    cursor = index + keywordLower.length
                }
                append(basePreview.substring(cursor))
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.sm))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = roleColor.copy(alpha = 0.14f),
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = roleIcon,
                    contentDescription = roleLabel,
                    tint = roleColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 插件「待升级」提示条：与 [UploadingBanner] 同风格，挂在底部非阻塞悬浮层，
 * 不遮挡输入框。「去安装」用 primaryContainer 填充按钮，与周围中性按钮明显区分。
 */
@Composable
internal fun PluginUpdateBanner(
    count: Int,
    onOpenPlugins: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(Radius.md),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(
                start = Spacing.md,
                end = Spacing.xs,
                top = Spacing.xs,
                bottom = Spacing.xs
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = FeatherIcons.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = stringResource(R.string.plugin_update_banner_text, count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onOpenPlugins,
                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs)
            ) {
                Text(text = stringResource(R.string.plugin_update_banner_action))
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = FeatherIcons.X,
                    contentDescription = stringResource(R.string.plugin_update_banner_dismiss),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/** 思考档位 → 中文/英文标签资源（与输入区选择器同一套文案）。 */
internal fun reasoningEffortLabelRes(effort: ReasoningEffort): Int = when (effort) {
    ReasoningEffort.NONE -> R.string.chat_reasoning_effort_none
    ReasoningEffort.AUTO -> R.string.chat_reasoning_effort_auto
    ReasoningEffort.MINIMAL -> R.string.chat_reasoning_effort_minimal
    ReasoningEffort.LOW -> R.string.chat_reasoning_effort_low
    ReasoningEffort.MEDIUM -> R.string.chat_reasoning_effort_medium
    ReasoningEffort.HIGH -> R.string.chat_reasoning_effort_high
    ReasoningEffort.XHIGH -> R.string.chat_reasoning_effort_xhigh
    ReasoningEffort.MAX -> R.string.chat_reasoning_effort_max
}
