package com.aiverse.feature.agent.presentation.component

import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.unit.dp
import com.aiverse.core.theme.Spacing
import com.aiverse.feature.agent.presentation.AgentUIMessage
import com.aiverse.feature.agent.presentation.MessageRole
import com.aiverse.feature.agent.presentation.hasVisibleContent
import com.aiverse.feature.agent.presentation.StreamingAssistantMessage
import com.aiverse.feature.agent.domain.model.Role

/**
 * 流式尾巴的三种状态，用于 [when] 分支分发。
 *
 * 早先用 [androidx.compose.animation.Crossfade] 做淡入，但 Crossfade 按 targetState
 * 缓存 content 子组合——流式期间 targetState 一直不变，文本增长时不会重新调用 content，
 * 导致 [StreamingBubble] 收不到后续文本、停在首句。故改用枚举 + 直接 [when] 分发。
 */
internal enum class TailKind { THINKING, STREAMING, QUEUED, COMPACTING, RETRYING, KEY_SWITCHED, NONE }

internal fun shouldShowToolPreparation(
    preparingTool: String?,
    isBusy: Boolean,
    isCompacting: Boolean,
    awaitingUserInput: Boolean,
): Boolean = preparingTool != null && isBusy && !isCompacting && !awaitingUserInput

/** 内容底部驱动校准的容差（px）：最后内容底部超出安全区超过该值才向下校准，避免亚像素抖动。 */
internal const val AUTO_SCROLL_TOLERANCE_PX = 2

/** AI 收工后继续逐帧校准的时长（ms）：md 异步解析仍可能改高度，不能一停就收手。 */
internal const val CALIBRATE_TAIL_MS = 1_200L

/** 附件读取失败的日志标签：详细原因只进日志，界面仍给普通错误文案。 */
internal const val ATTACHMENT_LOG_TAG = "AIChatPanelAttachment"

/**
 * 会话流末尾恒久挂载的固定尾部 item 的 key。它们与 itemsIndexed(chatItems)、
 * 以及活动尾部 __active__:<tailKind> 一起构成 LazyColumn 的全部 item。
 *
 * 这些 key 用于 item(key = …)。
 */
internal const val TRAILING_KEY_ERROR = "__error_trailing__"
internal const val TRAILING_KEY_PERMISSION = "__permission__"
internal const val TRAILING_KEY_QUESTION = "__question__"
internal const val TRAILING_KEY_PICKER = "__picker__"
internal const val TRAILING_KEY_PLAN = "__plan__"

/** 活动尾部（按当前 tailKind 变化的那个 item）的 key 前缀。 */
internal const val TRAILING_KEY_ACTIVE_PREFIX = "__active__:"

/** 消息未就绪时延迟多久才显示加载提示（ms）：本地读库很快，立即显示反而闪。 */
internal const val MESSAGES_LOADING_HINT_DELAY_MS = 220L

/**
 * 长消息拆块渲染：
 *
 * 超长助手正文（长文档复述）如果塞成单条 LazyColumn item，撑到几屏深时手势命中区
 * 会在列表可见区之外，深处表格的横滑/长按复制/点击全部失效（原版深处交互失效的根因）。
 * 限高+内滚的单窗口方案又会让窗口与列表世界之间出现「接不上、独立一块」的断接。
 *
 * 拆块的思路是：分裂成多条「有界高度」的列表 item，每条都是普通气泡（思考只在首块、
 * 操作行只在末块、相邻块零间距无缝衔接），列表单一滚动轴——世界上下完全接通、深处
 * 交互（表 8+ 横滑/复制/点击）因每条 item 高度有界而全部恢复。
 *
 * 若正文长度不超过阈值，不拆块，与普通消息完全一致。
 *
 * internal（而非 private）是为了让 [buildChatItems] 的用例能断言渲染项，见 ToolGroupExpansionTest。
 */
internal data class ChatRenderItem(
    val message: AgentUIMessage,
    val key: String,
    val contentType: String,
    val slice: String? = null,
    val isChunkHeader: Boolean = true,
    val isChunkFooter: Boolean = true,
    /**
     * 非空表示这是一条「连续工具调用」分组头 item。成员各自仍是独立 item（仅在该组展开时生成），
     * 因此无论展开与否，任何一条 item 的高度都有界——这是深处交互（表格横滑、长按复制）不失效的前提。
     */
    val toolGroup: List<AgentUIMessage>? = null,
    /** 分组当前是否展开（已含用户手动覆盖的结果）。 */
    val groupExpanded: Boolean = true,
    /** 非空 = 整轮折叠头 item（「执行中 / 已完成 Xs」）。 */
    val turnHeader: TurnHeaderState? = null,
    /** 轮头携带的过程项（思考 / 工具分组 / 中间正文），随后转换为独立列表项。 */
    val turnProcess: List<ChatRenderItem> = emptyList(),
    /** 是否渲染消息自带的思考块；结果块把思考抽为过程项后传 false。 */
    val reasoningVisible: Boolean = true,
    val groupMember: Boolean = false,
)

/** 消息条数超过此值后，渲染项列表改在后台线程重建。 */
internal fun reconcileStreamingAssistants(
    previous: List<StreamingAssistantMessage>,
    current: StreamingAssistantMessage?,
    renderedMessages: List<AgentUIMessage>,
    sessionId: String?,
): List<StreamingAssistantMessage> {
    if (current == null || current.sessionId != sessionId) return emptyList()
    val renderedIds = renderedMessages.mapTo(HashSet()) { it.id }
    val pending = previous.filter {
        it.sessionId == sessionId && it.messageId !in renderedIds
    }.associateTo(LinkedHashMap()) {
        it.messageId to if (it.messageId == current.messageId) it else it.copy(settled = true)
    }
    if (current.messageId !in renderedIds) pending[current.messageId] = current
    return pending.values.toList()
}

internal fun canAcknowledgeStreamingAssistant(
    current: StreamingAssistantMessage?,
    previous: List<StreamingAssistantMessage>,
    renderedMessages: List<AgentUIMessage>,
    sessionId: String?,
    messagesReady: Boolean,
): Boolean {
    if (!messagesReady || current == null || current.sessionId != sessionId ||
        !current.settled || !current.persisted) return false
    val renderedIds = renderedMessages.mapTo(HashSet()) { it.id }
    if (previous.any { it.sessionId == sessionId && it.messageId != current.messageId && it.messageId !in renderedIds }) {
        return false
    }
    return current.messageId in renderedIds ||
        (!current.content.hasVisibleContent() && !current.reasoning.hasVisibleContent())
}

internal const val ASYNC_CHAT_ITEMS_THRESHOLD = 120

/** 渲染列表结构依赖的输入快照：只有 messages 变化属于流式增量，可暂用后台快照。 */
internal data class ChatItemsInputs(
    val messages: List<AgentUIMessage>,
    val toolOverrides: Map<String, Boolean>,
    val turnOverrides: Map<String, Boolean>,
    val activeTurnKey: String?,
    val currentSessionId: String?,
    val stableTurnKeys: Map<String, String>,
)

/** 展开/收起覆盖、运行轮次或会话与后台快照不一致时必须当帧同步重建，不能等后台。 */
internal fun hasStructuralOverrideChange(current: ChatItemsInputs, snapshot: ChatItemsInputs): Boolean =
    current.toolOverrides != snapshot.toolOverrides ||
        current.turnOverrides != snapshot.turnOverrides ||
        current.activeTurnKey != snapshot.activeTurnKey ||
        current.currentSessionId != snapshot.currentSessionId

internal class AsyncChatItems(val inputs: ChatItemsInputs, val items: List<ChatRenderItem>)

/** 工具调用分组头 item 的 contentType。 */
private const val TOOL_GROUP_CONTENT_TYPE = "tool-group"

/** 整轮折叠头 item 的 contentType。 */
private const val TURN_HEADER_CONTENT_TYPE = "turn-header"

/** 整轮展开时，被抽为独立过程项的「轮末助手思考」的 contentType。 */
internal const val REASONING_CONTENT_TYPE = "reasoning"

/**
 * 回滚冲突提示里最多列出几个文件路径。Toast 空间有限，超出部分折叠成「另有 N 个」，
 * 完整清单仍可从日志查看。
 */
internal const val MAX_REWIND_CONFLICT_LINES = 3

/** 轮首用户消息 id → 整轮折叠的持久化 key（与 ViewModel.turnExpansionOverrides 同口径）。 */
internal fun turnKeyOf(firstMessageId: String): String = "turn:$firstMessageId"

/**
 * 被窗口截断、找不到轮首的那一截过程（见 [buildChatItems]）的折叠头 key。
 *
 * 取块尾消息 id 而非块首：窗口继续向前补加载时新消息插在块首，块尾不变、key 保持稳定。
 */
internal fun leadingHeadKey(lastMessage: AgentUIMessage): String = "turn:head:${lastMessage.id}"

/**
 * 整轮任务折叠头 item 的渲染状态。非空即表示这是一条「执行中 / 已完成」头行。
 *
 * [endMessageId] 是轮末助手消息 id，据此查本轮耗时（见 [computeTaskDurations]，口径一致）。
 */
internal data class TurnHeaderState(
    val key: String,
    val endMessageId: String?,
    /** 该轮是否仍在执行（末轮且 agent 忙）。 */
    val running: Boolean,
    /** 展开态（已含用户手动覆盖的结果）。 */
    val expanded: Boolean,
)

/**
 * 分组展开时成员行的左缩进：分组头与成员行行首元素原本左右完全对齐（同一格 16dp 图标 + 同一间距），
 * 看不出从属关系；给成员整行缩进一级，分组头是父、成员行是子，层级一眼可辨。
 * 固定取 16dp（不用 [Spacing.lg]：紧凑密度下它只有 14dp，缩进会随屏幕形态忽大忽小）。
 */
internal val ToolGroupMemberPadding = PaddingValues(start = 16.dp)

/**
 * 该消息是否参与「连续工具调用」分组。
 *
 * 上下文压缩失败/摘要、后台通知这些 TOOL 消息各有专用渲染分支（见 [AgentMessageItem] 的早退），
 * 混进分组会被当成普通工具行，故一并排除；普通消息（用户/助手）天然打断分组。
 *
 * **带附件的工具（`sendFile` / `generateImage` / `editImage`）也不分组**：它们产出的文件行就是结果本身，
 * 折进「N 次工具调用」后随分组默认收起，等于把发来的文件藏起来；留作顶层 item 才常显。
 */
private fun AgentUIMessage.isGroupableTool(): Boolean =
    role == MessageRole.TOOL && !isCompactionFailure && !isContextSummary &&
        !isCompactionMarker && !isBackgroundNotification && attachments.isEmpty()

/** 分组标识：取组内首条消息 id，保证一批工具调用在追加过程中 item key 稳定（不会重建导致视口跳动）。 */
private fun toolGroupKey(first: AgentUIMessage): String = "toolgroup:${first.id}"

/**
 * 该助手消息是否会渲染出「气泡下方的元信息行」——即能不能承接那排「复制 / 更多」按钮。
 *
 * 压缩标记、上下文摘要、压缩失败、后台通知条在 [AgentMessageItem] 里各有专用渲染分支并提前
 * return，不产生这一行；纯思考无正文的助手消息同理（没有正文可复制）。把「最新一条」的按钮
 * 挂到它们身上，整段会话就一个按钮都不剩。
 */
internal fun AgentUIMessage.rendersActionRow(): Boolean =
    role == MessageRole.ASSISTANT &&
        !isCompactionMarker && !isContextSummary && !isCompactionFailure && !isBackgroundNotification &&
        resultCard == null &&
        (content.hasVisibleContent() || attachments.isNotEmpty())

/**
 * 单条消息（非工具分组）在一次渲染中占据的 item：
 * 超长助手正文拆成多条有界 chunk，其余消息 1:1。
 */
private fun messageRenderItems(message: AgentUIMessage): List<ChatRenderItem> {
    val canSplit = message.role == MessageRole.ASSISTANT &&
        !message.isCompactionMarker &&
        !message.isContextSummary &&
        !message.isCompactionFailure &&
        !message.isBackgroundNotification &&
        message.resultCard == null &&
        message.content.length > CHUNK_SPLIT_THRESHOLD_CHARS
    if (!canSplit) {
        return listOf(
            ChatRenderItem(message = message, key = message.id, contentType = message.role.name)
        )
    }
    val slices = splitLongContent(message.content)
    if (slices.size <= 1) {
        // 只拆出一块（如无空行的超长单段）：等同普通消息。
        return listOf(
            ChatRenderItem(message = message, key = message.id, contentType = message.role.name)
        )
    }
    return slices.mapIndexed { idx, slice ->
        ChatRenderItem(
            message = message,
            key = "${message.id}#chunk$idx",
            contentType = "assistant-chunk",
            slice = slice,
            isChunkHeader = idx == 0,
            isChunkFooter = idx == slices.lastIndex,
        )
    }
}

internal fun findChatMessageIndex(items: List<ChatRenderItem>, messageId: String): Int =
    items.indexOfFirst { it.key == messageId }.takeIf { it >= 0 }
        ?: items.indexOfFirst { it.message.id == messageId && it.contentType != REASONING_CONTENT_TYPE }

internal fun reconcileTurnKeys(
    messages: List<AgentUIMessage>,
    previousKeys: Map<String, String>,
    sessionId: String?,
): Map<String, String> = buildMap {
    val (leading, turns) = splitChatTurns(messages)
    if (leading.isNotEmpty()) {
        val key = leading.asReversed().firstNotNullOfOrNull { previousKeys[it.id] }
            ?: if (turns.isEmpty() && sessionId != null) {
                "turn:head:session:$sessionId"
            } else {
                leadingHeadKey(leading.last())
            }
        leading.forEach { put(it.id, key) }
    }
    for (turn in turns) {
        // 分页补齐轮首时，沿用已显示的半轮标识，保留展开选择与列表锚点。
        val key = previousKeys[turn.userMessage.id]
            ?: turn.messages.firstNotNullOfOrNull { previousKeys[it.id] }
            ?: turn.key
        put(turn.userMessage.id, key)
        turn.messages.forEach { put(it.id, key) }
    }
}

/**
 * 消息列表 → LazyColumn item 列表。
 *
 * 三件事：**整轮任务折叠**、长文拆块、**连续工具调用分组**。
 *
 * 先按「用户消息 → 下一个用户消息之前」切成轮（见 [splitChatTurns]）：每轮依次产出「用户消息 →
 * 轮头（携带过程项，仅当该轮有过程或正在运行）→ 常显项与结果」。过程项先归入轮头，展开时转换为
 * 独立列表项；只有带附件的工具常显（见 [isPersistentInTurn]），后台通知与压缩卡片属过程性提示、
 * 随过程折叠。
 * 结果 = 轮内最后一条有可见正文的普通助手消息（其思考抽为过程项）。
 *
 * 轮首之前剩下的散消息同样按「一轮过程」处理：消息按条数截断加载，窗口边界常切在某一轮中间，
 * 这一段缺的是轮首用户消息而不是折叠头——原样常显会在历史最前面摊开一整轮过程。它们补一个不带
 * 耗时的折叠头（key 见 [leadingHeadKey]），默认收起。
 *
 * 轮头展开态：没手动记录时「末轮且 agent 忙」默认展开、其余默认收起（[activeTurnKey]）；
 * 一旦用户在 [turnOverrides] 里点过，就以其选择为准，任务完成自动收起不会覆盖它。
 *
 * 工具调用分组仍**默认收起**，只认 [groupOverrides] 的手动选择。
 */
internal fun buildChatItems(
    messages: List<AgentUIMessage>,
    groupOverrides: Map<String, Boolean>,
    turnOverrides: Map<String, Boolean> = emptyMap(),
    activeTurnKey: String? = null,
    sessionId: String? = null,
    turnKeys: Map<String, String> = emptyMap(),
): List<ChatRenderItem> {
    val items = ArrayList<ChatRenderItem>(messages.size)
    val (leading, turns) = splitChatTurns(messages)
    if (leading.isNotEmpty()) {
        // 没有轮首时，分页窗口两端都可能随工具输出移动，只能用所属会话保持展开标识稳定。
        val headKey = turnKeys[leading.last().id] ?: if (turns.isEmpty() && sessionId != null) {
            "turn:head:session:$sessionId"
        } else {
            leadingHeadKey(leading.last())
        }
        // 这一截通常结尾就是上一轮的最终回复（窗口从某一轮中间切开）：它照旧常显，
        // 只有它的思考与更早的过程步骤折进折叠头，与完整轮次的呈现一致。
        val running = headKey == activeTurnKey
        val resultId = if (running) null else leading.last().takeIf { it.isResultCandidate() }?.id
        val process = buildTurnProcessItems(leading, resultId, groupOverrides)
        if (process.isNotEmpty()) {
            items += ChatRenderItem(
                message = leading.last(),
                key = "$headKey#header",
                contentType = TURN_HEADER_CONTENT_TYPE,
                turnHeader = TurnHeaderState(
                    key = headKey,
                    endMessageId = null,
                    running = running,
                    expanded = turnOverrides[headKey] ?: running,
                ),
                turnProcess = process,
            )
        }
        items += buildTurnPersistentItems(leading, resultId)
    }
    for (turn in turns) {
        items += messageRenderItems(turn.userMessage)
        val endAssistant = turn.messages.lastOrNull {
            it.role == MessageRole.ASSISTANT && !it.isSystemCardInTurn()
        }
        val stableTurnKey = turnKeys[turn.userMessage.id] ?: turn.key
        val running = stableTurnKey == activeTurnKey
        val resultId = if (running) null else turn.messages.lastOrNull { it.isResultCandidate() }?.id
        // 过程与常显项分开构建，展开时由主列表逐项组合。
        val process = buildTurnProcessItems(turn.messages, resultId, groupOverrides)
        val expanded = turnOverrides[stableTurnKey] ?: running
        if (process.isNotEmpty() || running) {
            items += ChatRenderItem(
                message = turn.userMessage,
                key = "$stableTurnKey#header",
                contentType = TURN_HEADER_CONTENT_TYPE,
                turnHeader = TurnHeaderState(
                    key = stableTurnKey,
                    endMessageId = endAssistant?.id,
                    running = running,
                    expanded = expanded,
                ),
                turnProcess = process,
            )
        }
        items += buildTurnPersistentItems(turn.messages, resultId)
    }
    return items
}

internal fun flattenChatProcesses(items: List<ChatRenderItem>): List<ChatRenderItem> = buildList {
    for (item in items) {
        if (item.turnHeader == null) {
            add(item)
            continue
        }
        add(item.copy(turnProcess = emptyList()))
        if (!item.turnHeader.expanded) continue
        for (child in item.turnProcess) {
            val group = child.toolGroup
            if (group == null) {
                add(child)
            } else {
                add(child)
                if (child.groupExpanded) {
                    group.forEach { member ->
                        add(ChatRenderItem(
                            message = member,
                            key = member.id,
                            contentType = member.role.name,
                            groupMember = true,
                        ))
                    }
                }
            }
        }
    }
}

/** 一轮任务：轮首用户消息 + 其后的全部消息（助手 / 工具 / 压缩卡片等）。 */
internal class ChatTurn(
    val key: String,
    val userMessage: AgentUIMessage,
    val messages: List<AgentUIMessage>,
)

/**
 * 按「用户消息」切成轮。返回 (轮首之前的散消息, 轮列表)。
 *
 * 后台通知虽可能是 USER 角色，但它是系统注入的提示条而非用户输入，不作为轮起点（归入当前轮内容）。
 */
internal fun splitChatTurns(messages: List<AgentUIMessage>): Pair<List<AgentUIMessage>, List<ChatTurn>> {
    val leading = ArrayList<AgentUIMessage>()
    val turns = ArrayList<ChatTurn>()
    var user: AgentUIMessage? = null
    var body: MutableList<AgentUIMessage>? = null
    for (message in messages) {
        if (message.role == MessageRole.USER && !message.isBackgroundNotification && !message.isCompactionMarker) {
            user?.let { turns += ChatTurn(turnKeyOf(it.id), it, body?.toList().orEmpty()) }
            user = message
            body = ArrayList()
        } else {
            if (body == null) leading += message else body.add(message)
        }
    }
    user?.let { turns += ChatTurn(turnKeyOf(it.id), it, body?.toList().orEmpty()) }
    return leading to turns
}

/**
 * 该消息在整轮折叠里是否「常显」——不参与过程折叠，无论轮展开与否都显示。
 *
 * 仅限带附件的工具（sendFile / generateImage / editImage 产出的文件行）与任务结果卡片：文件行就是结果本身，
 * 结果卡片是用户主动命令插入的内容，折进「N 次工具调用」或整轮折叠都等于把产出物藏起来。
 * 后台通知与压缩卡片是过程性提示，随过程一起折叠（见 [isSystemCardInTurn]）。
 */
private fun AgentUIMessage.isPersistentInTurn(): Boolean =
    resultCard != null || (role == MessageRole.TOOL && attachments.isNotEmpty())

/**
 * 系统卡片或命令卡片（后台通知条 / 压缩标记·摘要·失败 / 任务结果）：不得被选为
 * 轮「结果」或轮末耗时锚点——压缩摘要是 ASSISTANT 角色，不排除会顶掉真正的回复正文。
 */
internal fun AgentUIMessage.isSystemCardInTurn(): Boolean =
    isCompactionMarker || isContextSummary || isCompactionFailure || isBackgroundNotification ||
        resultCard != null

/** 能否作为一轮的「结果」：最后一条有可见正文的普通助手消息（系统卡片不算，见 [isSystemCardInTurn]）。 */
internal fun AgentUIMessage.isResultCandidate(): Boolean =
    role == MessageRole.ASSISTANT && !isSystemCardInTurn() && content.hasVisibleContent()

/**
 * 轮内「过程」项（保持原序）：思考、连续工具调用分组、中间助手正文、后台通知条与压缩卡片。
 * 挂在轮头 item 内一起展开。
 *
 * 结果消息的思考归过程（抽为一个 [REASONING_CONTENT_TYPE] 项）；带附件工具常显、
 * 不进过程，由 [buildTurnPersistentItems] 单独产出。
 */
private fun buildTurnProcessItems(
    messages: List<AgentUIMessage>,
    resultId: String?,
    groupOverrides: Map<String, Boolean>,
): List<ChatRenderItem> {
    val out = ArrayList<ChatRenderItem>(messages.size)
    var i = 0
    while (i < messages.size) {
        val message = messages[i]
        if (message.isGroupableTool()) {
            var j = i
            while (j < messages.size && messages[j].isGroupableTool()) j++
            val members = messages.subList(i, j).toList()
            // 只有一条工具时不折成「1 次工具调用」，直接当普通工具行显示。
            if (members.size == 1) {
                out += messageRenderItems(members.first())
            } else {
                val key = toolGroupKey(members.first())
                out += ChatRenderItem(
                    message = members.first(),
                    key = key,
                    contentType = TOOL_GROUP_CONTENT_TYPE,
                    toolGroup = members,
                    groupExpanded = groupOverrides[key]
                        ?: members.firstNotNullOfOrNull { groupOverrides[toolGroupKey(it)] }
                        ?: members.any { groupOverrides[it.id] == true },
                )
            }
            i = j
            continue
        }
        when {
            message.isPersistentInTurn() -> Unit
            message.id == resultId -> {
                if (!message.reasoning.isNullOrEmpty()) {
                    out += ChatRenderItem(
                        message = message,
                        key = "${message.id}#reasoning",
                        contentType = REASONING_CONTENT_TYPE,
                    )
                }
            }
            else -> out += messageRenderItems(message)
        }
        i++
    }
    return out
}

/** 轮内「常显」项（保持原序）：结果正文（拆块，不重复渲染思考）与带附件的工具行。 */
private fun buildTurnPersistentItems(
    messages: List<AgentUIMessage>,
    resultId: String?,
): List<ChatRenderItem> {
    val out = ArrayList<ChatRenderItem>()
    for (message in messages) {
        if (message.id == resultId) {
            messageRenderItems(message).forEach { out += it.copy(reasoningVisible = false) }
        } else if (message.isPersistentInTurn()) {
            out += messageRenderItems(message)
        }
    }
    return out
}

/** 超过该长度（字符）的助手正文拆成多条有界 chunk。 */
private const val CHUNK_SPLIT_THRESHOLD_CHARS = 2_000

/** 每条 chunk 的目标字符预算：正文按 markdown 块打包，单块超出预算（如巨大表格）时
 *  按行硬切兜底，保证任意 chunk 高度有界（≈0.5-0.7 屏）。 */
private const val CHUNK_BUDGET_CHARS = 1_200

/**
 * 长正文拆块：以行为单位识别三类 markdown 块——代码围栏（整段）、表格（连续 | 行，
 * 整表保持完整）、普通段落（以空行分隔），然后按字符预算贪心打包成 chunk。
 * 超预算的单块按行拆分为多个块，宁可打断表格也不让某条 item 无界长高。
 */
internal fun splitLongContent(text: String): List<String> {
    val lines = text.lines()
    val rawBlocks = ArrayList<String>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                val fence = if (trimmed.startsWith("```")) "```" else "~~~"
                val sb = StringBuilder(line)
                var j = i + 1
                while (j < lines.size && !lines[j].trimStart().startsWith(fence)) {
                    sb.append('\n').append(lines[j]); j++
                }
                if (j < lines.size) {
                    sb.append('\n').append(lines[j]); j++
                }
                rawBlocks.add(sb.toString()); i = j
            }
            line.isBlank() -> i++
            trimmed.startsWith("|") -> {
                val sb = StringBuilder(line)
                var j = i + 1
                while (j < lines.size && lines[j].isNotBlank() && lines[j].trimStart().startsWith("|")) {
                    sb.append('\n').append(lines[j]); j++
                }
                rawBlocks.add(sb.toString()); i = j
            }
            else -> {
                val sb = StringBuilder(line)
                var j = i + 1
                while (j < lines.size && lines[j].isNotBlank() &&
                    !lines[j].trimStart().startsWith("```") &&
                    !lines[j].trimStart().startsWith("~~~") &&
                    !lines[j].trimStart().startsWith("|")
                ) {
                    sb.append('\n').append(lines[j]); j++
                }
                rawBlocks.add(sb.toString()); i = j
            }
        }
    }
    if (rawBlocks.isEmpty()) return listOf(text)

    // 超预算单块（如巨型表格/巨型段落）按行切成预算内的小块，兜底保证有界。
    // 代码块（``` / ~~~）作为不可分割的语法单元必须保持完整，绝不能按行拆碎，
    // 否则围栏闭合被破坏，后续片段会退化为普通正文、丢失高亮与复制，HTML 更会被预处理器误清洗。
    val blocks = ArrayList<String>()
    for (block in rawBlocks) {
        val isCodeBlock = block.trimStart().let { it.startsWith("```") || it.startsWith("~~~") }
        if (block.length <= CHUNK_BUDGET_CHARS || isCodeBlock) {
            blocks.add(block)
        } else {
            val piece = StringBuilder()
            var weight = 0
            for (ln in block.lines()) {
                if (weight > 0 && weight + 1 + ln.length > CHUNK_BUDGET_CHARS) {
                    blocks.add(piece.toString()); piece.setLength(0); weight = 0
                }
                piece.append(ln).append('\n'); weight += ln.length + 1
            }
            if (piece.isNotBlank()) blocks.add(piece.toString())
        }
    }

    val chunks = ArrayList<String>()
    val cur = StringBuilder()
    var weight = 0
    for (block in blocks) {
        val w = block.length + 2
        if (weight > 0 && weight + w > CHUNK_BUDGET_CHARS) {
            chunks.add(cur.toString()); cur.setLength(0); weight = 0
        }
        // 块间必须留空行：丢空行会让 markdown 语义粘连（段落 + 紧跟 --- 会被解析成 setext 标题，段落被夸成标题字号）。
        if (weight > 0) cur.append('\n')
        cur.append(block).append('\n'); weight += w
    }
    if (cur.isNotBlank()) chunks.add(cur.toString())
    return chunks
}

/** 角色切换确认状态（issue #442）：目标角色已绑定且绑定工作区与当前不同，需用户决定是否一起切工作区。 */
internal data class PendingRoleSwitch(
    val role: Role,
    val boundWorkspaceName: String,
    val boundWorkspaceLabel: String,
    val hasRunningSessions: Boolean
)


/**
 * 尾部流式条目的结构信息：条目增减、可见性或收尾状态变化时才更新，不含逐字增长的文字。
 * 仍在流式的最后一条条目里正文与思考为空串，其文字由打字机在列表项里提供。
 */
internal data class StreamingAssistantSlot(
    val messageId: String,
    val contentVisible: Boolean,
    val reasoningVisible: Boolean,
    val contentEmpty: Boolean,
    val settled: Boolean,
    val reasoningStartMs: Long?,
    val reasoningEndMs: Long?,
    val content: String,
    val reasoning: String
)

internal fun StreamingAssistantMessage.toSlot(): StreamingAssistantSlot {
    val live = !settled
    return StreamingAssistantSlot(
        messageId = messageId,
        contentVisible = content.hasVisibleContent(),
        reasoningVisible = reasoning.hasVisibleContent(),
        contentEmpty = content.isEmpty(),
        settled = settled,
        reasoningStartMs = reasoningStartMs,
        reasoningEndMs = reasoningEndMs,
        content = if (live) "" else content,
        reasoning = if (live && reasoningEndMs == null) "" else reasoning,
    )
}
