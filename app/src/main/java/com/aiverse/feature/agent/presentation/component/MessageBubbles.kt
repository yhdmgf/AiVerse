package com.aiverse.feature.agent.presentation.component

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import com.aiverse.core.ui.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiverse.R
import com.aiverse.core.theme.Brand
import com.aiverse.core.theme.Spacing
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.semanticColors
import com.aiverse.core.theme.ChatBubbleRole
import com.aiverse.core.theme.ChatBubbleStyle
import com.aiverse.core.theme.LocalUserBubbleStyle
import com.aiverse.core.theme.LocalChatCodeFontSizeSp
import com.aiverse.core.theme.LocalCodeWrapEnabled
import com.aiverse.core.theme.LocalCodeAutoFoldEnabled
import com.aiverse.core.theme.LocalCodeShowLineNumber
import com.aiverse.core.theme.LocalChatFontSizeSp
import com.aiverse.core.tts.LocalTtsController
import com.aiverse.core.tts.ReadProgress
import com.aiverse.core.ui.ChevronRotationStyle
import com.aiverse.core.ui.ContentWidth
import com.aiverse.core.ui.ExpandableChevronIcon
import com.aiverse.core.ui.LucideIcons
import com.aiverse.feature.agent.domain.model.injectedPromptPreview
import com.aiverse.feature.agent.presentation.AgentUIMessage
import com.aiverse.feature.agent.presentation.hasVisibleContent
import com.aiverse.feature.agent.presentation.MessageRole
import com.aiverse.feature.agent.presentation.run.ModelCallTimingEvent
import compose.icons.FeatherIcons
import compose.icons.feathericons.Check
import compose.icons.feathericons.ChevronDown
import compose.icons.feathericons.ChevronRight
import compose.icons.feathericons.ChevronUp
import compose.icons.feathericons.Clock
import compose.icons.feathericons.Copy
import compose.icons.feathericons.Database
import compose.icons.feathericons.MoreHorizontal
import compose.icons.feathericons.PlayCircle
import compose.icons.feathericons.RotateCcw
import compose.icons.feathericons.Square
import compose.icons.feathericons.Zap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 一轮任务的划分结果：轮起点 + 轮内所有助手消息（1 轮 n 步）+ 轮末那条。 */
private data class AgentTurn(
    val startMillis: Long,
    val assistantMessages: List<AgentUIMessage>,
    val endMessage: AgentUIMessage
)

/**
 * 一轮任务内的 token 合计：轮内**每一步**（每次 LLM 调用）的输入/输出/缓存命中求和。
 * 与 [computeTaskDurations] 同挂在轮末那条助手消息下，见 [computeTurnUsage]。
 */
internal data class TurnUsage(
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val cachedInputTokens: Int = 0
)

/**
 * 把消息按「用户消息 → 下一个用户消息之前」切成轮。
 *
 * 轮末判定：其后第一条消息是用户消息，或它就是列表末条且本轮已结束（[lastTurnFinished]，
 * 由 agent 是否空闲给出）。仍在生成中的末轮不计入——耗时与用量都要等本轮收工才成立。
 *
 * 上下文压缩插入的锚点/摘要落在轮内（压缩发生在请求前），若参与划分会把轮起点算到压缩
 * 时刻上，故先剔除。
 */
private fun splitTurns(messages: List<AgentUIMessage>, lastTurnFinished: Boolean): List<AgentTurn> {
    val turnMessages = messages.filter {
        !it.isCompactionMarker && !it.isContextSummary && !it.isCompactionFailure
    }
    if (turnMessages.isEmpty()) return emptyList()
    val turns = mutableListOf<AgentTurn>()
    var turnStart: Long? = null
    var assistants = mutableListOf<AgentUIMessage>()
    turnMessages.forEachIndexed { index, message ->
        when (message.role) {
            MessageRole.USER -> {
                turnStart = message.timestamp
                assistants = mutableListOf()
            }
            MessageRole.ASSISTANT -> {
                val start = turnStart ?: return@forEachIndexed
                assistants += message
                val isTurnEnd = if (index == turnMessages.lastIndex) {
                    lastTurnFinished
                } else {
                    turnMessages[index + 1].role == MessageRole.USER
                }
                if (isTurnEnd) {
                    turns += AgentTurn(start, assistants.toList(), message)
                    assistants = mutableListOf()
                }
            }
            MessageRole.TOOL -> Unit
        }
    }
    return turns
}

/**
 * 每轮任务的总耗时（毫秒）：轮末助手消息落库时刻 − 该轮用户消息发出时刻，即用户按下发送
 * 到本轮 AI 收工的挂钟时间（含工具执行与等待用户授权的时间）。返回「消息 id → 耗时」，
 * 只有轮末的那条助手消息才有条目。
 */
internal fun computeTaskDurations(
    messages: List<AgentUIMessage>,
    lastTurnFinished: Boolean
): Map<String, Long> = splitTurns(messages, lastTurnFinished)
    .filter { it.endMessage.timestamp > it.startMillis }
    .associate { it.endMessage.id to (it.endMessage.timestamp - it.startMillis) }

/**
 * 每轮任务的 token 合计：轮内**所有步骤**的输入/输出/缓存命中求和，返回「消息 id → [TurnUsage]」，
 * 同样只有轮末的那条助手消息才有条目。
 *
 * 口径是「这一轮总共花了多少」，不是「这一步花了多少」：一轮里可能调了 n 次模型（工具循环），
 * 逐步显示会把一次任务的开销拆成碎片，中间步骤的数字对用户也没有意义。
 */
internal fun computeTurnUsage(
    messages: List<AgentUIMessage>,
    lastTurnFinished: Boolean
): Map<String, TurnUsage> = splitTurns(messages, lastTurnFinished).associate { turn ->
    turn.endMessage.id to TurnUsage(
        inputTokens = turn.assistantMessages.sumOf { it.inputTokens },
        outputTokens = turn.assistantMessages.sumOf { it.outputTokens },
        cachedInputTokens = turn.assistantMessages.sumOf { it.cachedInputTokens }
    )
}

/**
 * 每轮任务的速度采样：首字取该轮**最早**一次模型调用的首内容块耗时；
 * 均速 = 该轮所有调用输出 token 总和 / 生成时间总和（生成时间从首个内容块算起，含思考阶段）。
 *
 * 优先用当前运行的内存事件；历史消息没有事件时回退到随消息持久化的采样字段。
 * 返回「轮末消息 id → [TurnSpeed]」；没有可靠采样时不出现在 map 里。
 */
internal fun computeTurnSpeeds(
    messages: List<AgentUIMessage>,
    lastTurnFinished: Boolean,
    timings: Map<String, ModelCallTimingEvent>
): Map<String, TurnSpeed> = splitTurns(messages, lastTurnFinished)
    .mapNotNull { turn ->
        val samples = turn.assistantMessages.mapNotNull { message ->
            timings[message.id] ?: message.persistedSpeedSample()
        }
        if (samples.isEmpty()) return@mapNotNull null
        val generationMs = samples.sumOf { it.generationMs }
        val outputTokens = samples.sumOf { it.outputTokens }
        val reliable = generationMs >= MIN_SPEED_SAMPLE_MS && outputTokens >= MIN_SPEED_SAMPLE_TOKENS
        turn.endMessage.id to TurnSpeed(
            ttfbMs = samples.minOf { it.ttfbMs },
            // 窗口过短或 token 太少时采样噪声大，宁可只展示首字耗时，也不显示离谱的均速。
            tokensPerSecond = if (reliable) outputTokens * 1000.0 / generationMs else null
        )
    }
    .toMap()

private const val MIN_SPEED_SAMPLE_MS = 500L
private const val MIN_SPEED_SAMPLE_TOKENS = 5

/** 历史消息上的采样字段转成与内存事件同构的样本。 */
private fun AgentUIMessage.persistedSpeedSample(): ModelCallTimingEvent? {
    val ttfb = ttfbMillis ?: return null
    val generation = generationMillis ?: return null
    if (generation <= 0 || outputTokens <= 0) return null
    return ModelCallTimingEvent(id, ttfb.toLong(), generation.toLong(), outputTokens)
}

/** 一轮任务的速度展示数据；任一项无有效值时该字段为 null。 */
internal data class TurnSpeed(
    val ttfbMs: Long?,
    val tokensPerSecond: Double?
)

/** 首字耗时：不足 1s 用整数毫秒（更精确），1s 起保留一位小数。 */
internal fun formatFirstToken(millis: Long): String = if (millis < 1000) {
    "${millis}ms"
} else {
    String.format(java.util.Locale.US, "%.1fs", millis / 1000.0)
}

/** 平均生成速度：10 t/s 以下保留一位小数，其余取整；不做上限截断。 */
internal fun formatTokensPerSecond(value: Double): String =
    if (value < 10) String.format(java.util.Locale.US, "%.1f", value) else value.roundToInt().toString()

/** 任务耗时格式化：不足 1 分钟显示 `12s`，不足 1 小时显示 `2:05`，更长显示 `1:02:05`。 */
internal fun formatTaskDuration(millis: Long): String {
    val totalSeconds = ((millis + 500) / 1000).coerceAtLeast(1)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    val paddedSeconds = seconds.toString().padStart(2, '0')
    return when {
        hours > 0 -> "$hours:${minutes.toString().padStart(2, '0')}:$paddedSeconds"
        minutes > 0 -> "$minutes:$paddedSeconds"
        else -> "${seconds}s"
    }
}

/**
 * 单条消息的缓存命中率：命中缓存的输入 / 总输入（inputTokens 含缓存命中部分），与设置页 Token 统计同口径。
 * 无输入统计或本次未命中缓存时返回 null（不占位，避免把「渠道不报缓存数据」误示为 0% 命中）。
 */
internal fun formatCacheHitRate(inputTokens: Int, cachedInputTokens: Int): String? {
    if (inputTokens <= 0 || cachedInputTokens <= 0) return null
    val rate = (cachedInputTokens * 100.0 / inputTokens).coerceAtMost(100.0)
    return "${rate.roundToInt()}%"
}

@Composable
internal fun AgentMessageItem(
    message: AgentUIMessage,
    /** 是否为整段会话最新的一条消息（只有它挂「复制 / 更多」）。用户消息不受此限：每条都常驻
     *  这一排按钮，随时能复制或回退自己发的话；助手消息只挂最新一条，避免历史回复下面吊满
     *  重复按钮把聊天记录割碎。时间戳与用量、耗时属于信息，不受它控制。 */
    showActions: Boolean = false,
    /** 本条是否为本轮「结论」（最后一条有可见正文的助手消息）。只有结论消息挂朗读按钮，
     *  多步工具调用轮的中间助手正文不挂，避免每条中间回复下面都吊一个喇叭。 */
    speakable: Boolean = false,
    liveOutput: String? = null,
    markdownCache: MarkdownRenderCache? = null,
    onRewindClick: ((String) -> Unit)? = null,
    onMoreClick: ((AgentUIMessage) -> Unit)? = null,
    onToolToggle: (() -> Unit)? = null,
    /** 工具行展开态的持久化覆盖（null = 尚未手动开关过，按内容类型取默认）；见 [ToolMessageBody]。 */
    toolExpandedOverride: Boolean? = null,
    /** 工具行手动展开/收起时回传新状态，由上层持久化。 */
    onToolExpandedChange: ((Boolean) -> Unit)? = null,
    reasoningExpandedOverride: Boolean? = null,
    /** 思考卡片没有手动展开/收起记录的初始展开态，取自「思考自动展开」偏好。 */
    reasoningDefaultExpanded: Boolean = false,
    onReasoningExpandedChange: ((Boolean) -> Unit)? = null,
    /** 本 item 内容的外层内边距：工具调用分组展开时由 [AIChatPanel] 传入缩进，用于区分层级。 */
    contentPadding: PaddingValues = PaddingValues(0.dp),
    /** 本轮任务的 token 合计（1 轮 n 步求和）：仅轮末助手消息非空，见 [computeTurnUsage]。 */
    turnUsage: TurnUsage? = null,
    /** 本轮任务的首字耗时与平均速度：仅轮末助手消息非空，见 [computeTurnSpeeds]。 */
    turnSpeed: TurnSpeed? = null,
    /** 长消息分块渲染：非 null 时正文 MarkdownContent 只渲染该片段。
     *  分块之间气泡无缝衔接（首块带思考、末块带操作行与底部圆角），复制按钮仍复制整条 message.content。 */
    contentSlice: String? = null,
    /** 是否为分块的首块（渲染思考块、顶部圆角）；非分块消息恒为 true。 */
    isChunkHeader: Boolean = true,
    /** 是否渲染本条消息自带的思考块。默认 true；整轮折叠把思考抽出为独立过程项时传 false，避免重复。 */
    reasoningVisible: Boolean = true,
    /** 思考过程耗时（ms）：由上层记录的思考实际耗时。 */
    reasoningDurationMs: Long? = null,
    /** 是否为分块的末块（渲染操作行、底部圆角、与下一条列表 item 的间距）；非分块消息恒为 true。 */
    isChunkFooter: Boolean = true,
    /** 该消息仍在生成中（AI 思考/流式输出尚未完成）：隐藏朗读按钮，回答完毕才显示。 */
    messageInProgress: Boolean = false,
    /** 整轮回复仍在进行中（AI 多步工具调用尚未全部完成）：整轮期间隐藏所有消息的朗读按钮，
     *  待整轮结束才显示，避免中间步骤消息被误判为已完成而提前挂出喇叭。 */
    turnBusy: Boolean = false,
) {
    val resultCard = message.resultCard
    if (resultCard != null) {
        TaskResultCard(resultCard, message.id)
        return
    }

    if (message.isCompactionMarker) {
        // 压缩内部锚点不再渲染分隔线：摘要卡片已提供压缩反馈，避免与卡片重复。
        return
    }

    if (message.isContextSummary) {
        CompactionSummaryCard(message, markdownCache)
        return
    }

    if (message.isCompactionFailure) {
        CompactionFailureCard(message)
        return
    }

    if (message.isBackgroundNotification) {
        BackgroundNotificationBar(message)
        return
    }

    val displayText = if (message.role == MessageRole.ASSISTANT) {
        message.displayContent?.takeIf { it.isNotEmpty() } ?: message.content
    } else {
        message.content
    }
    val hasReasoning = message.role == MessageRole.ASSISTANT && !message.reasoning.isNullOrEmpty()
    val hasContent = displayText.hasVisibleContent()
    val hasAttachments = message.attachments.isNotEmpty()
    // 模型直出的图片走附件落库，纯图消息没有正文与思考，同样要展示（不能提前 return）。
    if (message.role == MessageRole.ASSISTANT && !hasContent && !hasReasoning && !hasAttachments) return

    val t = LocalUIDensityTokens.current
    val isUser = message.role == MessageRole.USER
    // 分块消息：块间只留一个段落间距，视觉上仍是连续的一段正文（DSH 扁平文档流下不再有描边接缝）。
    val chunked = contentSlice != null
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    // 用户气泡随文字撑开，最大撑到与 AI 气泡同宽（消息列宽 - 列表两侧 padding）。
    // 大屏下消息列已限宽居中，气泡上限跟着收窄，不能再拿整个屏宽算。
    val maxUserBubbleWidth = remember(screenWidthDp) {
        minOf(screenWidthDp.dp, ContentWidth.readable) - t.lg * 2
    }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val copyScope = rememberCoroutineScope()
    val ttsController = LocalTtsController.current
    val speakingId by (ttsController?.currentMessageId ?: MutableStateFlow<String?>(null)).collectAsState()
    val ttsPlaying by (ttsController?.isPlaying ?: MutableStateFlow(false)).collectAsState()
    val isThisSpeaking = speakingId == message.id && ttsPlaying
    val readProgressState by (ttsController?.readProgress ?: MutableStateFlow<ReadProgress?>(null)).collectAsState()

    // 超长助手消息由 AIChatPanel 拆成多条有界 item（拆块）渲染，这里不再做任何限高内滚；
    // 每条分块都视为普通消息的一段：正文按块渲染、思考只在首块、操作行只在末块。
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // 分组成员的层级缩进（见 contentPadding 注释）：加在最外层，卡片自带的分隔细线与
            // 「指令 / 结果」面板都跟着内缩，不会出现分组头与成员行起始位置齐平的观感。
            .padding(contentPadding)
            // LazyColumn 不再统一 spacedBy：末块（或非分块消息）自带与下一条 item 的间距，
            // 相邻分块之间零间距无缝衔接，整段长回复在外观上仍是连续的一整段。
            // 扁平文档流下正文之间没有气泡边框兜底，紧凑排布分清「轮次」。
            .padding(bottom = if (isChunkFooter) t.sm else 0.dp),
        verticalArrangement = Arrangement.spacedBy(t.xs)
    ) {
        if (hasReasoning && isChunkHeader && reasoningVisible) {
            // 思考默认收起：折叠行只占一行（显示思考的第一行），要看全文手动点开
            ReasoningBubble(
                text = message.reasoning.orEmpty(),
                cache = markdownCache,
                durationMs = reasoningDurationMs,
                expandedOverride = reasoningExpandedOverride,
                defaultExpanded = reasoningDefaultExpanded,
                onExpandedChange = onReasoningExpandedChange
            )
        }
        if (hasContent || hasAttachments || message.role != MessageRole.ASSISTANT) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                // 助手消息左对齐，用户消息右对齐
                horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
            ) {
                if (hasContent || message.role == MessageRole.TOOL) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (message.role == MessageRole.TOOL) {
                            // 工具行自带 1px 细线与状态图标；入场由外层 Column 统一处理。
                            ToolMessageBody(
                                message = message,
                                liveOutput = liveOutput,
                                expandedOverride = toolExpandedOverride,
                                onExpandedChange = onToolExpandedChange,
                                onToggle = onToolToggle
                            )
                        } else if (isUser) {
                            val bubbleStyle = LocalUserBubbleStyle.current
                            val chatFontSizeSp = LocalChatFontSizeSp.current
                            // 代发提示词（如展开后的技能模板）：带头部标签，长正文默认折叠为第一段，
                            // 点「显示提示词 / 隐藏提示词」切换；短正文或单段长文不折叠。
                            val injectedTitle = message.injectedTitle
                            val promptPreview = remember(message.id, message.content, injectedTitle) {
                                if (injectedTitle == null) null else injectedPromptPreview(message.content)
                            }
                            var promptOpen by rememberSaveable(message.id) { mutableStateOf(false) }
                            val userText = if (promptPreview != null && !promptOpen) promptPreview else message.content
                            // 用户消息：右对齐，外观由所选聊天气泡样式决定。
                            // 无气泡（NO_BUBBLE）与助手侧一致：正文直接铺在页面底色上（扁平文档流），不套容器。
                            val userBubbleTextColor = chatBubbleTextColor(ChatBubbleRole.USER)
                            val userBody: @Composable () -> Unit = {
                                Column(
                                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)
                                ) {
                                    if (injectedTitle != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.chat_injected_prompt_label,
                                                    injectedTitle
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = userBubbleTextColor.copy(alpha = 0.7f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (promptPreview != null) {
                                                Spacer(Modifier.width(t.sm))
                                                Text(
                                                    text = stringResource(
                                                        if (promptOpen) {
                                                            R.string.chat_hide_prompt
                                                        } else {
                                                            R.string.chat_show_prompt
                                                        }
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = userBubbleTextColor,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(t.rXs))
                                                        .clickable {
                                                            promptOpen = !promptOpen
                                                            onToolToggle?.invoke()
                                                        }
                                                        .padding(vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(t.xs))
                                    }
                                    SelectionContainer {
                                        CompositionLocalProvider(
                                            LocalTextSelectionColors provides TextSelectionColors(
                                                handleColor = MaterialTheme.colorScheme.primary,
                                                backgroundColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                            )
                                        ) {
                                            Text(
                                                text = userText,
                                                color = userBubbleTextColor,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = chatFontSizeSp.sp,
                                                    lineHeight = (chatFontSizeSp + 4).sp
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.widthIn(max = maxUserBubbleWidth)
                            ) {
                                if (bubbleStyle == ChatBubbleStyle.NO_BUBBLE) {
                                    // 无气泡：用户正文直接铺底、右对齐，不渲染 COMIC 箭头尾巴（那是气泡装饰）。
                                    userBody()
                                } else {
                                    Surface(
                                        shape = chatBubbleShape(ChatBubbleRole.USER),
                                        color = chatBubbleColor(ChatBubbleRole.USER),
                                        border = chatBubbleBorder(ChatBubbleRole.USER),
                                        shadowElevation = chatBubbleShadowElevation(ChatBubbleRole.USER),
                                        modifier = Modifier.weight(1f, fill = false)
                                    ) {
                                        userBody()
                                    }
                                    if (bubbleStyle == ChatBubbleStyle.COMIC) {
                                        // 漫画风格：右侧黑色小箭头（气泡尾巴）。
                                        Canvas(
                                            modifier = Modifier
                                                .size(9.dp, 14.dp)
                                        ) {
                                            val path = Path().apply {
                                                moveTo(0f, 0f)
                                                lineTo(size.width, size.height / 2f)
                                                lineTo(0f, size.height)
                                                close()
                                            }
                                            drawPath(path, Color.Black)
                                        }
                                    }
                                }
                            }
                        } else {
                            // 助手正文：无气泡样式（NO_BUBBLE）下去掉包裹，正文直接铺在页面底色上（扁平文档流）；
                            // 其余样式套与用户同款的气泡容器。内部仍是 Markdown 文档流。
                            val chatFontSizeSp = LocalChatFontSizeSp.current
                            val codeFontSizeSp = LocalChatCodeFontSizeSp.current
                            val codeWrapEnabled = LocalCodeWrapEnabled.current
                            val codeAutoFoldEnabled = LocalCodeAutoFoldEnabled.current
                            val codeShowLineNumber = LocalCodeShowLineNumber.current
                            val assistantBody: @Composable () -> Unit = {
                                SelectionContainer {
                                    CompositionLocalProvider(
                                        LocalTextSelectionColors provides TextSelectionColors(
                                            handleColor = MaterialTheme.colorScheme.primary,
                                            backgroundColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.32f),
                                        )
                                    ) {
                                        // 块级元素（表格/代码块）配色跟随气泡底色深浅，避免深底气泡里白字压主题浅灰块底看不清。
                                        val (blockBackground, blockTextColor) = chatBlockColors(ChatBubbleRole.ASSISTANT)
                                        // 正文尾部空白（末尾空行/尾随空格）会被 Markdown 当成一个独立空段落（或只含 <br> 的段落），
                                        // 渲染出约一整行的高度，比气泡顶部内边距多出空白。这里在渲染前只剥离尾部空白字符，
                                        // 不动正文内部段落结构，也不改 MarkdownContent 组件自身的行为。
                                        MarkdownContent(
                                            text = (contentSlice ?: displayText).trimEnd(),
                                            color = chatBubbleTextColor(ChatBubbleRole.ASSISTANT),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = Spacing.md, vertical = Spacing.sm)
                                                .then(
                                                    if (isThisSpeaking) Modifier
                                                        .clip(RoundedCornerShape(t.rMdLarge))
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(t.rMdLarge))
                                                        .padding(horizontal = t.sm, vertical = t.xs)
                                                    else Modifier
                                                ),
                                            cache = markdownCache,
                                            fontSizeSp = chatFontSizeSp,
                                            codeFontSizeSp = codeFontSizeSp,
                                            codeWrapEnabled = codeWrapEnabled,
                                            codeAutoFoldEnabled = codeAutoFoldEnabled,
                                            codeShowLineNumber = codeShowLineNumber,
                                            readProgress = readProgressState
                                                ?.takeIf { it.messageId == message.id && isThisSpeaking }?.ratio,
                                            blockBackground = blockBackground,
                                            blockTextColor = blockTextColor
                                        )
                                    }
                                }
                            }
                            AssistantBubbleContainer(
                                isChunkHeader = isChunkHeader,
                                isChunkFooter = isChunkFooter,
                            ) {
                                assistantBody()
                            }
                        }
                    }
                }
                if ((isUser || message.role == MessageRole.ASSISTANT) && hasAttachments) {
                    MessageAttachmentList(
                        attachments = message.attachments,
                        messageId = message.id,
                        compact = false,
                        isUser = isUser
                    )
                }
                // 气泡下方的元信息行（工具消息不显示）：用户消息每条都常驻「时间 + 复制/回退/更多」，
                // 助手消息只挂整段会话最新的一条，避免每条回复下面都吊一排按钮把聊天记录割碎。
                // 排列固定为「统计（用量/缓存/耗时）→ 复制 → 更多选项」：信息在前，操作入口收在行尾。
                //
                // 用量与耗时按**本轮合计**（1 轮 n 步的所有调用求和）挂在轮末那条助手消息上：
                // 逐步显示会把一次任务的开销拆成碎片，中间步骤的数字对用户也没有意义。
                val tokenStats = turnUsage
                    ?.takeIf { it.inputTokens > 0 || it.outputTokens > 0 }
                    ?.let {
                        val inStr = formatTokenCount(it.inputTokens.toLong())
                        val outStr = formatTokenCount(it.outputTokens.toLong())
                        "↑$inStr ↓$outStr"
                    }
                val cacheHitRate = turnUsage?.let {
                    formatCacheHitRate(it.inputTokens, it.cachedInputTokens)
                }
                val turnSpeedText = turnSpeed?.let { speed ->
                    val firstToken = speed.ttfbMs?.let { formatFirstToken(it) }
                    val perSecond = speed.tokensPerSecond?.let { formatTokensPerSecond(it) }
                    when {
                        firstToken != null && perSecond != null ->
                            stringResource(R.string.chat_turn_speed_meta, firstToken, perSecond)
                        firstToken != null ->
                            stringResource(R.string.chat_turn_first_token, firstToken)
                        perSecond != null ->
                            stringResource(R.string.chat_turn_speed, perSecond)
                        else -> null
                    }
                }
                // 助手消息完成时刻：仅结论消息显示，格式 HH:mm:ss，不跨天补日期。
                val completionTimeText = if (!isUser && showActions) {
                    formatClockTime(message.timestamp)
                } else {
                    null
                }
                val hasAssistantMeta = tokenStats != null || cacheHitRate != null ||
                    completionTimeText != null || turnSpeedText != null
                val hasMeta = isUser || hasAssistantMeta
                // 图片 / 视频消息即使不是最新一条助手回复，也要保留「更多」入口：
                // 保存 / 分享 / 插入聊天已收进更多菜单（#304），历史图片不能因此失去操作入口。
                val hasImageAttachments = message.attachments.any { it.isImage }
                val messageActionsVisible = isUser || showActions
                val imageActionsVisible = !isUser && hasImageAttachments && onMoreClick != null
                val actionsVisible = messageActionsVisible || imageActionsVisible
                // 不再用 turnBusy（整轮级）门控：流式期间它对所有历史消息恒为 true，会把已完成的
                // 历史回复的朗读按钮一并隐藏。messageInProgress 已是本条消息级门控（生成中才隐藏），
                // 中间步骤消息生成时同样被它挡住，不会提前挂出喇叭；完成后即可正常显示。
                val canSpeak = !isUser && ttsController != null && hasContent && isChunkFooter &&
                    !messageInProgress && speakable
                // 带图片附件的工具消息也要有操作行：生图 / 改图的产出挂在工具消息上，图能在卡片下方看清楚了，
                // 保存 / 分享 / 插入聊天得有个落点（#304 收操作条时把工具消息整行排除了）。
                // 行内只会出现「更多」：复制 / 统计 / 朗读都挂在助手结论消息上，工具消息不在这几张表的 key 里。
                val toolImageActions = message.role == MessageRole.TOOL && hasImageAttachments
                if ((hasContent || hasAttachments) && (message.role != MessageRole.TOOL || toolImageActions) &&
                    isChunkFooter && (actionsVisible || hasMeta || canSpeak)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val iconTint = MaterialTheme.colorScheme.onSurfaceVariant
                        val copyButton: @Composable () -> Unit = {
                            MessageActionIconButton(
                                icon = if (copied) FeatherIcons.Check else FeatherIcons.Copy,
                                contentDescription = if (copied) stringResource(R.string.chat_copied) else stringResource(R.string.chat_copy),
                                tint = iconTint,
                                onClick = {
                                    copyScope.launch {
                                        clipboard.setClipEntry(
                                            ClipEntry(ClipData.newPlainText("message", message.content))
                                        )
                                        copied = true
                                    }
                                }
                            )
                        }
                        if (isUser) {
                            // 用户消息：时间戳排在复制按钮之前（对齐参考图里气泡下方的「17:55:30 ⧉」）
                            ChatMetaText(text = formatClockTime(message.timestamp))
                            // 用户消息：复制紧跟时间戳，回退按钮在其后（保持原顺序）
                            if (actionsVisible) {
                                Spacer(Modifier.width(t.xs))
                                if (hasContent) copyButton()
                                if (onRewindClick != null) {
                                    MessageActionIconButton(
                                        icon = FeatherIcons.RotateCcw,
                                        contentDescription = stringResource(R.string.checkpoint_rewind_title),
                                        tint = iconTint,
                                        onClick = { onRewindClick(message.id) }
                                    )
                                }
                            }
                            // 「更多选项」排在这一行的最后，间距与按钮组一致。
                            if (actionsVisible && onMoreClick != null) {
                                Spacer(Modifier.width(t.xs))
                                MessageActionIconButton(
                                    icon = FeatherIcons.MoreHorizontal,
                                    contentDescription = stringResource(R.string.chat_more_options),
                                    tint = iconTint,
                                    onClick = { onMoreClick(message) }
                                )
                            }
                        } else {
                            var emitted = false
                            if (canSpeak) {
                                MessageActionIconButton(
                                    icon = if (isThisSpeaking) FeatherIcons.Square else FeatherIcons.PlayCircle,
                                    contentDescription = stringResource(if (isThisSpeaking) R.string.tts_stop else R.string.tts_play),
                                    tint = if (isThisSpeaking) MaterialTheme.colorScheme.primary else iconTint,
                                    onClick = { ttsController!!.toggle(message.id, message.content) }
                                )
                                emitted = true
                            }
                            // 统计信息整体放进可压缩的权重区，窄屏时优先保留左侧朗读与右侧复制/更多按钮；
                            // 播放按钮后的间距压到 4dp，避免整行被额外撑宽。
                            if (hasAssistantMeta) {
                                if (emitted) Spacer(Modifier.width(t.xs))
                                Row(
                                    modifier = Modifier.weight(1f, fill = false),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    var metaEmitted = false
                                    if (tokenStats != null) {
                                        if (metaEmitted) Spacer(Modifier.width(t.sm))
                                        ChatMetaText(text = tokenStats)
                                        metaEmitted = true
                                    }
                                    if (cacheHitRate != null) {
                                        if (metaEmitted) Spacer(Modifier.width(t.sm))
                                        Icon(
                                            FeatherIcons.Database,
                                            contentDescription = stringResource(R.string.chat_cache_hit_rate, cacheHitRate),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(Modifier.width(t.scale(2)))
                                        ChatMetaText(text = cacheHitRate)
                                        metaEmitted = true
                                    }
                                    if (completionTimeText != null) {
                                        if (metaEmitted) Spacer(Modifier.width(t.sm))
                                        Icon(
                                            imageVector = LucideIcons.BadgeCheck,
                                            contentDescription = stringResource(R.string.chat_completed_at, completionTimeText),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(t.scale(2)))
                                        ChatMetaText(text = completionTimeText)
                                        metaEmitted = true
                                    }
                                    if (turnSpeedText != null) {
                                        if (metaEmitted) Spacer(Modifier.width(t.sm))
                                        Icon(
                                            FeatherIcons.Zap,
                                            contentDescription = turnSpeedText,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(t.scale(2)))
                                        ChatMetaText(
                                            text = turnSpeedText,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        metaEmitted = true
                                    }
                                }
                                emitted = true
                            }
                            // 助手消息的复制按钮排在「更多选项」左边（统计信息之后）
                            if (messageActionsVisible && hasContent) {
                                if (emitted) Spacer(Modifier.width(t.xs))
                                copyButton()
                                emitted = true
                            }
                            // 「更多选项」排在这一行的最后：助手消息里它跟在复制按钮后面（先给信息，
                            // 再给操作入口）。
                            if (actionsVisible && onMoreClick != null) {
                                if (emitted) Spacer(Modifier.width(t.xs))
                                MessageActionIconButton(
                                    icon = FeatherIcons.MoreHorizontal,
                                    contentDescription = stringResource(R.string.chat_more_options),
                                    tint = iconTint,
                                    onClick = { onMoreClick(message) }
                                )
                            }
                        }
                    }
                    // 复制成功 1.5s 后恢复图标
                    if (copied) {
                        LaunchedEffect(copied) {
                            delay(1500)
                            copied = false
                        }
                    }
                }
            }
        }
    }
}

/**
 * 整轮任务折叠头（最外层）：一行「执行中 / 已完成 Xs + 箭头」，点一下展开/收起整轮过程。
 *
 * 收起态用右箭头（ChevronRight），展开态用下箭头（ChevronDown）——与参考图一致；
 * 运行中（[running]）只显示「执行中」，完成后显示本轮耗时。风格对齐 [ToolCallGroupHeader]。
 */
@Composable
internal fun TurnCollapseHeader(
    running: Boolean,
    durationMs: Long?,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalUIDensityTokens.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = t.chipHeight)
            .clip(RoundedCornerShape(t.chipCorner))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                // 去掉按压指示器：整行圆角高亮很扎眼，折叠反馈只靠箭头翻转。
                indication = null,
                onClickLabel = stringResource(
                    if (expanded) R.string.common_collapse_action else R.string.common_expand
                ),
                onClick = onToggle
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = when {
                running -> stringResource(R.string.chat_turn_running)
                durationMs != null -> stringResource(R.string.chat_turn_completed, formatTaskDuration(durationMs))
                // 拿不到耗时（被窗口截断的半轮、消息缺时间戳）时只说「已完成」，不留空档
                else -> stringResource(R.string.chat_turn_completed_plain)
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(t.xs))
        ExpandableChevronIcon(
            expanded = expanded,
            style = ChevronRotationStyle.RIGHT_DOWN,
            contentDescription = if (expanded) stringResource(R.string.common_collapse_action) else stringResource(R.string.common_expand),
            tint = Brand.IconGray,
            size = 18.dp
        )
    }
}

@Composable
private fun MessageActionIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(20.dp),
        colors = IconButtonDefaults.iconButtonColors(contentColor = tint),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(14.dp))
    }
}

/**
 * 后台任务完成通知的轻量提示条：不作为普通用户气泡展示，仅以紧凑横条形式告知用户
 * 哪个后台命令结束了、成功与否。从通知文本里提取 <status>/<summary> 字段。
 */
@Composable
private fun BackgroundNotificationBar(message: AgentUIMessage) {
    val content = message.content
    val statuses = Regex("<status>(.*?)</status>")
        .findAll(content).map { it.groupValues.getOrNull(1)?.trim()?.lowercase() }.filterNotNull().toList()
    val summaries = Regex("<summary>(.*?)</summary>")
        .findAll(content).map { it.groupValues.getOrNull(1)?.trim() }.filterNotNull().toList()
    val dotColor = when {
        // status 为 message 的是代理间消息（非失败），用主色；其余非 completed 视为失败。
        statuses.any { it != "completed" && it != "message" } -> MaterialTheme.colorScheme.error
        statuses.any { it == "message" } -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.semanticColors.success
    }
    val label = when {
        summaries.size <= 1 -> summaries.firstOrNull() ?: stringResource(R.string.chat_bg_command_done)
        else -> {
            // 摘要原文由 domain 层生成（同一份还要喂给 AI），这里不按中文标记切字符串取任务名——
            // 换文案或切到英文界面这段解析就废了。多条时只报数量与失败数。
            val failedCount = statuses.count { it != "completed" }
            if (failedCount > 0) {
                stringResource(R.string.chat_bg_commands_partial_failed, summaries.size, failedCount)
            } else {
                stringResource(R.string.chat_bg_commands_done, summaries.size)
            }
        }
    }
    // 密度令牌：此 Composable 体内统一从 LocalUIDensityTokens 取当前密度，下面 padding/高度/间距都用它。
    val t = LocalUIDensityTokens.current

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = t.xs)) {
        ChatHairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = t.chipHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(t.sm)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 上下文压缩成功行：默认折叠为「圆点 + 上下文已压缩 + 箭头」，点击展开查看摘要全文。
 * 扁平行 + 弱底面板，与工具行同构，只用圆点颜色区分事件类型。
 */
@Composable
private fun CompactionSummaryCard(message: AgentUIMessage, markdownCache: MarkdownRenderCache?) {
    var expanded by remember(message.id) { mutableStateOf(false) }
    val t = LocalUIDensityTokens.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = t.xs)) {
        ChatHairline()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(t.chipCorner))
                .background(chatMutedSurfaceColor())
                // 去掉按压指示器：整行圆角高亮很扎眼，折叠反馈只靠箭头翻转。
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { expanded = !expanded }
                .padding(horizontal = t.sm, vertical = t.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(Modifier.width(t.sm))
                Text(
                    text = stringResource(R.string.chat_context_compressed),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                ExpandableChevronIcon(
                    expanded = expanded,
                    contentDescription = if (expanded) stringResource(R.string.common_collapse_action) else stringResource(R.string.common_expand),
                    tint = Brand.IconGray,
                    size = 16.dp
                )
            }
            if (expanded && message.content.hasVisibleContent()) {
                Spacer(Modifier.height(t.xs))
                MarkdownContent(
                    text = message.content,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                    cache = markdownCache
                )
            }
        }
    }
}

/**
 * 上下文压缩失败行：默认折叠为「圆点 + 压缩失败 + 原因首行 + 箭头」，点击展开查看完整原因。
 * 与工具行同构的扁平行，用 error 色圆点区分。
 */
@Composable
private fun CompactionFailureCard(message: AgentUIMessage) {
    var expanded by remember(message.id) { mutableStateOf(false) }
    val reason = message.content.ifBlank { stringResource(R.string.chat_compaction_failed) }
    val t = LocalUIDensityTokens.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = t.xs)) {
        ChatHairline()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(t.chipCorner))
                .background(chatMutedSurfaceColor())
                // 去掉按压指示器：整行圆角高亮很扎眼，折叠反馈只靠箭头翻转。
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { expanded = !expanded }
                .padding(horizontal = t.sm, vertical = t.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error)
                )
                Spacer(Modifier.width(t.sm))
                Text(
                    text = stringResource(R.string.chat_compaction_failed),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium
                )
                if (!expanded) {
                    Spacer(Modifier.width(t.sm))
                    Text(
                        text = reason.replace("\n", " ").trim(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                ExpandableChevronIcon(
                    expanded = expanded,
                    contentDescription = if (expanded) stringResource(R.string.common_collapse_action) else stringResource(R.string.common_expand),
                    tint = Brand.IconGray,
                    size = 16.dp
                )
            }
            if (expanded && reason.isNotBlank()) {
                Spacer(Modifier.height(t.xs))
                ChatMonoPanel {
                    Text(
                        text = reason,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                }
            }
        }
    }
}
