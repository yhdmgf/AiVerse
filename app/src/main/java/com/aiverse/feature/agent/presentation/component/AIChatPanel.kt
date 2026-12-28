package com.aiverse.feature.agent.presentation.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.aiverse.core.ui.liquidGlassTopBar
import com.aiverse.core.ui.liquidGlassActive
import com.aiverse.core.ui.layerBackdropIf
import com.aiverse.core.theme.LocalSurfaceGlassStyle
import com.aiverse.core.theme.LocalLiquidGlassStyle
import com.aiverse.feature.agent.domain.command.SlashNavTarget
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import com.aiverse.core.theme.Radius
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.aiverse.core.ui.AppAlertDialog as AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aiverse.R
import com.aiverse.core.theme.pluginTopBarBackground
import com.aiverse.core.theme.LocalUIDensityTokens
import com.aiverse.core.theme.Spacing
import com.aiverse.core.tts.LocalTtsController
import com.aiverse.core.util.FileLogger
import com.aiverse.core.ui.expandEnter
import com.aiverse.core.ui.expandExit
import com.aiverse.core.ui.ImageViewerHost
import com.aiverse.core.ui.appImageLoader
import com.aiverse.core.ui.LocalImageViewer
import com.aiverse.core.ui.LocalMediaViewer
import com.aiverse.core.ui.MediaPlayerHost
import com.aiverse.core.ui.PdfViewerHost
import com.aiverse.core.ui.isPdfFile
import com.aiverse.core.ui.pdfViewerRequest
import com.aiverse.core.ui.pdfFileResolver
import com.aiverse.core.ui.rememberMediaViewerState
import com.aiverse.core.ui.rememberPdfViewerState
import com.aiverse.core.ui.readableContentMaxWidth
import com.aiverse.core.ui.rememberImageViewerState
import com.aiverse.core.ui.rememberViewerDecodeSpec
import com.aiverse.feature.agent.domain.tool.question.QuestionResolution
import com.aiverse.feature.agent.domain.tool.question.UserQuestionAnswer
import com.aiverse.feature.agent.domain.tool.picker.PickerAnswer
import com.aiverse.feature.agent.domain.container.ContainerProfile
import com.aiverse.feature.agent.domain.container.RootfsSource
import com.aiverse.feature.agent.domain.dashboard.DashboardRefreshReason
import com.aiverse.feature.agent.presentation.dashboard.ChatPluginDashboardsViewModel
import com.aiverse.feature.agent.presentation.AgentUIMessage
import com.aiverse.feature.agent.presentation.AgentUIState
import com.aiverse.feature.agent.presentation.AIAgentViewModel
import com.aiverse.feature.agent.presentation.loadExternalAttachment
import com.aiverse.feature.agent.presentation.isExternalAttachmentCurrent
import com.aiverse.feature.agent.presentation.UserQuestionDraft
import com.aiverse.feature.agent.presentation.AgentAttachment
import com.aiverse.feature.agent.presentation.MessageRole
import com.aiverse.feature.agent.presentation.OptimizeEvent
import com.aiverse.feature.agent.presentation.QueuedRequest
import com.aiverse.feature.agent.presentation.hasVisibleContent
import com.aiverse.feature.agent.presentation.StreamingAssistantMessage
import com.aiverse.feature.agent.presentation.component.LocalChatFileAccess
import com.aiverse.feature.agent.domain.model.Role
import com.aiverse.feature.agent.domain.model.ReasoningEffort
import com.aiverse.feature.agent.presentation.RoleSwitcherViewModel
import com.aiverse.feature.agent.domain.model.InstalledApp
import com.aiverse.feature.onboarding.domain.OnboardingStep
import com.aiverse.feature.onboarding.presentation.onboardingTarget
import com.aiverse.feature.settings.presentation.SettingsViewModel
import com.aiverse.feature.settings.domain.model.DashboardContext
import com.aiverse.feature.plugins.domain.PluginUiSlots
import com.aiverse.feature.plugins.domain.newmodel.PluginPage
import com.aiverse.feature.plugins.domain.newmodel.PluginUiEntry
import com.aiverse.feature.plugins.domain.toFormValuesJson
import com.aiverse.feature.plugins.presentation.PluginActionCardSheetHost
import com.aiverse.feature.plugins.presentation.PluginActionCardState
import com.aiverse.feature.plugins.presentation.PluginActionConfirmDialog
import com.aiverse.feature.plugins.presentation.PluginChatPageHost
import com.aiverse.feature.plugins.presentation.PluginEntryContext
import com.aiverse.feature.plugins.presentation.PluginPageShell
import com.aiverse.feature.plugins.presentation.PluginTipBanner
import com.aiverse.feature.plugins.presentation.PluginsViewModel
import com.aiverse.feature.plugins.presentation.chatSlotEntries
import com.aiverse.feature.plugins.presentation.currentLanguageTag
import com.aiverse.feature.settings.domain.model.ProviderDashboardState
import com.aiverse.feature.settings.domain.model.ProviderType
import com.aiverse.feature.settings.domain.model.modelMetadataKey
import com.aiverse.feature.workspace.domain.WorkspacePathMapper
import com.aiverse.feature.workspace.presentation.WorkspaceViewModel
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.aiverse.feature.agent.presentation.dismissMessageError
import com.aiverse.feature.agent.presentation.dismissUnattachedError
import com.aiverse.feature.agent.presentation.openMessageTimeline
import com.aiverse.feature.agent.presentation.acknowledgeRenderedAssistant
import com.aiverse.feature.agent.presentation.addPendingAttachment
import com.aiverse.feature.agent.presentation.addPendingAttachmentIfAbsent
import com.aiverse.feature.agent.presentation.currentSessionRejectsAttachments
import com.aiverse.feature.agent.presentation.approvePlanAndBuild
import com.aiverse.feature.agent.presentation.cancelOptimize
import com.aiverse.feature.agent.presentation.clearGoal
import com.aiverse.feature.agent.presentation.clearHighlightedMessage
import com.aiverse.feature.agent.presentation.clearInputDraft
import com.aiverse.feature.agent.presentation.clearPendingAttachments
import com.aiverse.feature.agent.presentation.clearRewindConflicts
import com.aiverse.feature.agent.presentation.clearUndoOptimize
import com.aiverse.feature.agent.presentation.consumeDraftInsert
import com.aiverse.feature.agent.presentation.consumePendingScroll
import com.aiverse.feature.agent.presentation.deleteMessage
import com.aiverse.feature.agent.presentation.dismissFileMention
import com.aiverse.feature.agent.presentation.dismissRewindMenu
import com.aiverse.feature.agent.presentation.enqueueAgentRequest
import com.aiverse.feature.agent.presentation.executeRewindOption
import com.aiverse.feature.agent.presentation.forkFromMessage
import com.aiverse.feature.agent.presentation.pinnableMessageIds
import com.aiverse.feature.agent.presentation.pinnedTagLabel
import com.aiverse.feature.agent.presentation.hasRunningSessionsInCurrentWorkspace
import com.aiverse.feature.agent.presentation.interjectQueuedRequest
import com.aiverse.feature.agent.presentation.loadMoreMessages
import com.aiverse.feature.agent.presentation.locateMessage
import com.aiverse.feature.agent.presentation.matchFileMentions
import com.aiverse.feature.agent.presentation.moveQueuedRequest
import com.aiverse.feature.agent.presentation.newSession
import com.aiverse.feature.agent.presentation.openRewindMenu
import com.aiverse.feature.agent.presentation.optimizeInput
import com.aiverse.feature.agent.presentation.refinePlan
import com.aiverse.feature.agent.presentation.refreshSlashCommands
import com.aiverse.feature.agent.presentation.removePendingAttachment
import com.aiverse.feature.agent.presentation.removeQueuedRequest
import com.aiverse.feature.agent.presentation.renameSession
import com.aiverse.feature.agent.presentation.requestFileMention
import com.aiverse.feature.agent.presentation.resolvePicker
import com.aiverse.feature.agent.presentation.resolveToolPermission
import com.aiverse.feature.agent.presentation.resolveUserQuestion
import com.aiverse.feature.agent.presentation.selectSession
import com.aiverse.feature.agent.presentation.setChatInputMounted
import com.aiverse.feature.agent.presentation.setGoalPaused
import com.aiverse.feature.agent.presentation.setMessagePinned
import com.aiverse.feature.agent.presentation.setPendingAttachments
import com.aiverse.feature.agent.presentation.setReasoningExpanded
import com.aiverse.feature.agent.presentation.setSessionMode
import com.aiverse.feature.agent.presentation.setSessionCustomMode
import com.aiverse.feature.agent.presentation.setSessionWorkflow
import com.aiverse.feature.agent.presentation.setSessionProviderModel
import com.aiverse.feature.agent.presentation.setSessionReasoningEffort
import com.aiverse.feature.agent.presentation.setSessionServiceTier
import com.aiverse.feature.agent.presentation.setToolExpanded
import com.aiverse.feature.agent.presentation.setTurnExpanded
import com.aiverse.feature.agent.presentation.setUserQuestionCustomText
import com.aiverse.feature.agent.presentation.setUserQuestionExpanded
import com.aiverse.feature.agent.presentation.setUserQuestionSelection
import com.aiverse.feature.agent.presentation.stopAgent
import com.aiverse.feature.agent.presentation.stopAgentSession
import com.aiverse.feature.agent.presentation.stopAllAndCloseTerminal
import com.aiverse.feature.agent.presentation.streamingReasoningKey
import com.aiverse.feature.agent.presentation.toggleWebSearch
import com.aiverse.feature.agent.presentation.undoOptimize
import com.aiverse.feature.agent.presentation.updateInputDraft
import com.aiverse.feature.agent.presentation.updateMessageContent
import com.aiverse.feature.agent.presentation.updateQueuedRequest
import com.aiverse.feature.settings.presentation.loadAllModelMetadata
import com.aiverse.feature.settings.presentation.refreshProviderDashboard
import com.aiverse.feature.settings.presentation.resolveModelMetadata
import com.aiverse.feature.settings.presentation.runModelTest

private const val MESSAGE_HIGHLIGHT_TOTAL_MS = 1_000L
private const val MESSAGE_HIGHLIGHT_FADE_MS = 300

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AIChatPanel(
    viewModel: AIAgentViewModel,
    onNavigateToTerminal: () -> Unit = {},
    onNavigateToGit: () -> Unit = {},
    onNavigateToBrowser: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    settingsViewModel: SettingsViewModel? = null,
    workspaceViewModel: WorkspaceViewModel? = null,
    onOpenDrawer: () -> Unit,
    /** 液态玻璃档：宿主挂载的消息内容层 LayerBackdrop，供顶栏采样身后滚动内容做真实模糊/折射。 */
    contentBackdrop: LayerBackdrop? = null,
    /** 侧栏角色入口点击后递增；>0 时打开角色切换抽屉。 */
    openRoleSwitcherSignal: Int = 0,
    /** 侧栏角色入口信号已被消费，父层需复位，避免导航返回重组时把旧信号当成新请求自动弹层。 */
    onRoleSwitcherSignalConsumed: () -> Unit = {},
    showMenuButton: Boolean = true,
    /** 大屏右栏当前开的是终端 / Git 时，顶栏对应图标高亮。 */
    terminalActive: Boolean = false,
    gitActive: Boolean = false,
    browserActive: Boolean = false,
    currentFile: String? = null,
    selectedCode: String? = null,
    onboardingStep: OnboardingStep? = null,
    onSelectModelInOnboarding: (() -> Unit)? = null,
    onDismissModelSheetInOnboarding: (() -> Unit)? = null,
    /** 长按模型图标 → AI 供应商设置页。 */
    onOpenProviders: () -> Unit = {},
    /** 长按输入框联网搜索图标时打开搜索提供商设置页。 */
    onOpenSearchProviders: () -> Unit = {},
    /** MCP 图标 → MCP 服务器设置页。 */
    onOpenMcp: () -> Unit = {},
    /** /skills 命令 → 技能管理设置页。 */
    onOpenSkills: () -> Unit = {},
    /** 长按「优化输入」图标 → 默认模型配置页。 */
    onOpenOptimizeModelSettings: () -> Unit = {},
    /** 附件「应用内预览」：打开编辑器并直接进预览模式（容器路径）。 */
    onOpenInEditor: (String) -> Unit = {},
    /** 「管理角色」入口：跳设置页角色管理。 */
    onOpenRoles: () -> Unit = {},
    /** 待升级插件数量：>0 时在底部悬浮层展示「可更新」提示条。 */
    pluginUpdateCount: Int = 0,
    /** 提示条「去安装」→ 插件管理页。 */
    onOpenPlugins: () -> Unit = {},
    /** 提示条关闭：本次启动不再提示。 */
    onDismissPluginUpdate: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // 聊天页在前台才允许「发送至聊天」按光标插入，否则外部入口会退回末尾追加（#641）。
    DisposableEffect(viewModel) {
        viewModel.setChatInputMounted(true)
        onDispose { viewModel.setChatInputMounted(false) }
    }
    val agentState by viewModel.agentState.collectAsStateWithLifecycle()
    // Issue #55：失败错误作为消息流的一部分渲染，而非悬浮在输入框上方。
    // messageErrors 按失败回复的助手消息 id 关联；unattachedErrors 按会话关联（失败发生在任何助手内容产出前）。
    val messageErrors by viewModel.messageErrors.collectAsStateWithLifecycle()
    val unattachedErrors by viewModel.unattachedErrors.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val messages = messagesState.messages
    val activePluginSession by viewModel.activePluginSession.collectAsStateWithLifecycle()
    val pinnedMessages by viewModel.pinnedMessages.collectAsStateWithLifecycle()
    // Issue #122：当前会话中「⚡ 插入排队消息」的用户消息 id 集合。忙碌时跳过它们锚定当前轮，
    // 避免插入消息落库成为新轮首后把 activeTurnKey 从 AI 正在跑的轮迁移走（视觉假象）。
    val interjectedMessageIds by viewModel.interjectedMessageIds.collectAsStateWithLifecycle()
    // 消息导航浮窗的全量消息源：打开浮窗时一次性取全会话消息，不受聊天列表分页限制。
    val timelineMessages by viewModel.timelineMessages.collectAsStateWithLifecycle()
    val pendingScroll by viewModel.pendingScrollMessage.collectAsStateWithLifecycle()
    val highlightedMessageId by viewModel.highlightedMessageId.collectAsStateWithLifecycle()
    // 子代理卡片：状态与动作经 CompositionLocal 下发给 task 工具行，避免逐层透传。
    val subAgentCards by viewModel.subAgentCards.collectAsStateWithLifecycle()

    val currentSessionId by viewModel.currentSessionId.collectAsStateWithLifecycle()
    // 消息流常驻状态行（issue #43）：只取当前会话派发的子代理（按父会话 id 关联），按派发先后排序。
    // 与工具详情卡片复用同一份 [SubAgentCardState]，仅把状态提升到消息流一层常显。
    val currentSubAgentStates = remember(subAgentCards, currentSessionId) {
        subAgentCards.values
            .filter { it.parentSessionId != null && it.parentSessionId == currentSessionId }
            .sortedBy { it.startedAt }
    }
    val inputBarPrefs by viewModel.inputBarPrefs.collectAsStateWithLifecycle()
    val compactionThresholdPercent by viewModel.compactionThresholdPercent.collectAsStateWithLifecycle()
    val webSearchEnabled by viewModel.webSearchEnabled.collectAsStateWithLifecycle()
    val currentSessionState by viewModel.currentSessionState.collectAsStateWithLifecycle()
    val currentSession = currentSessionState
    // 角色切换（issue #110）：顶栏入口 + 角色切换抽屉；不改 AIAgentViewModel 的 roleIdentity 接线。
    val roleSwitcherViewModel: RoleSwitcherViewModel =
        androidx.hilt.navigation.compose.hiltViewModel()
    val roleSheetRoles by roleSwitcherViewModel.sheetRoles.collectAsStateWithLifecycle()
    val sessionRoleId = currentSession?.roleId
    val currentRole = remember(roleSheetRoles, sessionRoleId) {
        roleSwitcherViewModel.resolveCurrentRole(sessionRoleId, roleSheetRoles)
    }
    var showRoleSwitcher by remember { mutableStateOf(false) }
    var pendingRoleSwitch by remember { mutableStateOf<PendingRoleSwitch?>(null) }
    val workspaces = workspaceViewModel?.workspaces?.collectAsStateWithLifecycle()?.value.orEmpty()
    // 侧栏底部角色入口（issue #271）通过信号复用同一个角色抽屉，避免两处各养一份弹层状态。
    LaunchedEffect(openRoleSwitcherSignal) {
        if (openRoleSwitcherSignal > 0) {
            showRoleSwitcher = true
            // 消费后立刻复位：否则离开会话页再返回时 remember 归零、信号仍 >0，会被误判为新请求。
            onRoleSwitcherSignalConsumed()
        }
    }
    val sessionTitle = currentSession?.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chat_default_session_title)
    val sessionInputTokens = currentSession?.totalInputTokens ?: 0
    val sessionOutputTokens = currentSession?.totalOutputTokens ?: 0
    val sessionLastInputTokens = currentSession?.lastInputTokens ?: 0
    val contextUsages by viewModel.contextUsages.collectAsStateWithLifecycle()
    val messagesReady = messagesState.loaded && messagesState.sessionId == currentSessionId
    // 粘住（#807）只在本地会话提供；插件 / 外部会话隐藏入口与左缘标签栏。
    val pinsEnabled = activePluginSession == null && messagesReady && currentSessionId != null
    val context = LocalContext.current
    val isCompacting by viewModel.isCompacting.collectAsStateWithLifecycle()
    val retryState by viewModel.retryState.collectAsStateWithLifecycle()
    val requestQueueState by viewModel.requestQueueState.collectAsStateWithLifecycle()
    val keySwitchState by viewModel.keySwitchState.collectAsStateWithLifecycle()
    val preparingTool by viewModel.preparingTool.collectAsStateWithLifecycle()
    // 面板只需要知道「有没有工具在跑」这一个布尔值；逐字输出由工具行和分组头各自订阅。
    val hasRunningTool by viewModel.runningTool
        .map { it.isNotEmpty() }
        .distinctUntilChanged()
        .collectAsStateWithLifecycle(initialValue = viewModel.runningTool.value.isNotEmpty())

    // 流式尾部拆成「结构」与「文字」两部分：条目的增减、可见性与收尾状态进入组合，
    // 只在这些状态翻转时变化；逐字增长的正文 / 思考与打字进度只在协程和尾部列表项里读取。
    // 模型每个 delta 都会发射一次，若在面板作用域里取值，整个聊天面板会跟着每秒重组几十次。
    val renderedIds = remember(messages) { messages.mapTo(HashSet()) { it.id } }
    var slotsState by remember(currentSessionId) {
        mutableStateOf<List<StreamingAssistantSlot>>(emptyList())
    }
    // 交棒判定需要上一轮各条目的全文，完整列表只在协程里维护，不进入组合。
    val retainedAssistants = remember(currentSessionId) { mutableListOf<StreamingAssistantMessage>() }
    val liveContent = remember(currentSessionId) { mutableStateOf("") }
    val liveReasoning = remember(currentSessionId) { mutableStateOf("") }
    LaunchedEffect(viewModel.streamingAssistant, currentSessionId, renderedIds, messagesReady) {
        viewModel.streamingAssistant.collect { current ->
            val reconciled = reconcileStreamingAssistants(
                retainedAssistants.toList(), current, messages, currentSessionId
            )
            retainedAssistants.clear()
            retainedAssistants.addAll(reconciled)
            // 保留多条未落库回复时，尾部打字机只跟最后一条。
            val last = reconciled.lastOrNull()
            liveReasoning.value = last?.reasoning.orEmpty()
            liveContent.value = last?.content.orEmpty()
            val next = reconciled.map { it.toSlot() }
            if (next != slotsState) slotsState = next
            if (current != null && canAcknowledgeStreamingAssistant(
                    current, reconciled, messages, currentSessionId, messagesReady
                )
            ) {
                viewModel.acknowledgeRenderedAssistant(current.sessionId, current.messageId)
            }
        }
    }
    // 占位与落库消息共用同一个列表键，二者必须在同一帧互斥：协程里的结构更新晚于本帧组合，
    // 落库消息已经进入列表而占位还没撤走的那一帧会撞键。这里按当前已落库的消息同步过滤。
    val slots = remember(slotsState, renderedIds) {
        slotsState.filter { it.messageId !in renderedIds }
    }
    val lastStreamingAssistant = slots.lastOrNull()
    // 流式期间跟随最后一条流式助手；思考计时取自该条助手的思考起止（运行器维护）。
    val reasoningTiming = lastStreamingAssistant?.reasoningStartMs?.let { start ->
        start to lastStreamingAssistant.reasoningEndMs
    }
    val showStreaming = slots.any { it.contentVisible }
    val showReasoning = slots.any { it.reasoningVisible }

    // 等待模型或工具执行时的状态文案：在协程里从流取值并只在字符串变化时写入 State，
    // 面板作用域不订阅工具的每次进度；读取发生在尾部状态提示项里。
    val thinkingLabel = produceState(
        initialValue = context.getString(R.string.chat_status_thinking),
        viewModel.runningTool,
        viewModel.pluginThinkingLabel,
        viewModel.preparingTool
    ) {
        combine(
            viewModel.runningTool,
            viewModel.pluginThinkingLabel,
            viewModel.preparingTool
        ) { tools, pluginLabel, preparing ->
            val activeTool = tools.lastOrNull()?.takeIf { it.toolName.isNotBlank() }
            pluginLabel
                ?: activeTool?.let { context.getString(toolRunningLabelRes(it.toolName, it.toolArgs)) }
                ?: preparing?.let { context.getString(toolRunningLabelRes(it)) }
                ?: context.getString(R.string.chat_status_thinking)
        }.collect { value = it }
    }
    val allPendingPermission by viewModel.pendingToolPermission.collectAsStateWithLifecycle()
    // PhoneControl 同时由悬浮确认窗和前台面板处理：resolve 幂等，谁先点都生效。
    val pendingPermission = allPendingPermission
    val pendingPermissionSessionTitle by viewModel.pendingToolPermissionSessionTitle.collectAsStateWithLifecycle()
    val pendingQuestion by viewModel.pendingUserQuestion.collectAsStateWithLifecycle()
    val pendingPicker by viewModel.pendingPicker.collectAsStateWithLifecycle()
    val pendingQuestionSessionTitle by viewModel.pendingUserQuestionSessionTitle.collectAsStateWithLifecycle()
    val planApproval by viewModel.pendingPlanApproval.collectAsStateWithLifecycle()
    val currentTodoItems by viewModel.currentSessionTodoItems.collectAsStateWithLifecycle()
    val queuedRequests by viewModel.queuedRequests.collectAsStateWithLifecycle()
    val isCancelling by viewModel.isCancelling.collectAsStateWithLifecycle()
    val targetRewindMessageId by viewModel.targetRewindMessageId.collectAsStateWithLifecycle()
    val rewindConflicts by viewModel.rewindConflicts.collectAsStateWithLifecycle()
    val providers = (settingsViewModel?.providers?.collectAsStateWithLifecycle()?.value ?: emptyList()).filter { it.isEnabled }
    val modelMetadata = settingsViewModel?.modelMetadata?.collectAsStateWithLifecycle()?.value.orEmpty()
    val sessionProviderModel by viewModel.currentSessionProviderModel.collectAsStateWithLifecycle()
    val defaultProviderId = settingsViewModel?.defaultModelProviderId?.collectAsStateWithLifecycle()?.value ?: ""
    val defaultModelName = settingsViewModel?.defaultModel?.collectAsStateWithLifecycle()?.value ?: ""
    // 新对话页快捷入口：settingsViewModel 为 null 时优雅降级为空列表（WelcomeState 不显示网格）。
    val welcomeEntries = settingsViewModel?.welcomeEntries?.collectAsStateWithLifecycle()?.value ?: emptyList()
    // 背景图是否开启：开启时 Scaffold 容器透明让背景图透出，未开启时用实色背景。
    val chatBackgroundEnabled = settingsViewModel?.appearanceConfiguration?.collectAsStateWithLifecycle()?.value?.backgroundPath != null
    // 未绑定会话回退：新会话默认模型（主页空会话中选择后记忆），未设置则为 null（UI 显示默认图标/顶栏模型名留空）。
    val defaultFallbackProvider = providers
        .find { it.id == defaultProviderId }
        ?.takeIf { it.hasUsableApiKey }
        ?.let { if (defaultModelName.isNotBlank() && defaultModelName in it.models) it.copy(selectedModel = defaultModelName) else it }
    val activeProvider = run {
        val (boundProviderId, boundModel) = sessionProviderModel
        if (!boundProviderId.isNullOrBlank()) {
            // 与 workflow.resolveProviderConfig 保持一致：绑定 provider 须启用且已填 apiKey，否则回退默认模型
            providers.find { it.id == boundProviderId }
                ?.takeIf { it.hasUsableApiKey }
                // 绑定模型已被移出列表时绑定失效，回退默认模型（与 workflow.resolveProviderConfig 一致）
                ?.takeIf { boundModel.isNullOrBlank() || boundModel in it.models }
                ?.let {
                    if (!boundModel.isNullOrBlank()) it.copy(selectedModel = boundModel) else it
                } ?: defaultFallbackProvider
        } else {
            defaultFallbackProvider
        }
    }
    val currentWorkspace = workspaceViewModel?.current?.collectAsStateWithLifecycle()?.value
    val projectRoot = currentWorkspace?.path ?: ""
    val currentMode by viewModel.currentSessionMode.collectAsStateWithLifecycle()
    val currentCustomMode by viewModel.currentCustomMode.collectAsStateWithLifecycle()
    val customModes by viewModel.customModes.collectAsStateWithLifecycle()
    val workflows by viewModel.workflows.collectAsStateWithLifecycle()
    val currentWorkflowId by viewModel.currentSessionWorkflowId.collectAsStateWithLifecycle()
    val currentGoal by viewModel.currentSessionGoal.collectAsStateWithLifecycle()
    val slashCommands by viewModel.slashCommands.collectAsStateWithLifecycle()
    val fileMentionState by viewModel.fileMentionState.collectAsStateWithLifecycle()

    val inputText by viewModel.inputDraft.collectAsStateWithLifecycle()
    val draftInsertSignal by viewModel.draftInsertSignal.collectAsStateWithLifecycle()
    val draftInsertText by viewModel.draftInsertText.collectAsStateWithLifecycle()
    // 输入 "/" 打开命令菜单时重扫技能，反映磁盘上技能的增删改。
    LaunchedEffect(inputText) {
        if (inputText == "/") viewModel.refreshSlashCommands()
    }
    // 待发送附件提到会话级 ViewModel（与草稿同作用域）：切页 / 切会话都在，不再随 composable 销毁。
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    var uploadingCount by remember { mutableStateOf(0) }
    var messageForMenu by remember { mutableStateOf<AgentUIMessage?>(null) }
    var pinFly by remember { mutableStateOf<PinnedFlyState?>(null) }
    var visiblePinnedMessageIds by remember(currentSessionId) { mutableStateOf<Set<String>>(emptySet()) }
    // 粘住飞行起点：记录可见消息项在根坐标里的位置；只在点击粘住时读取，不参与重组。
    val messageBubbleBounds = remember(currentSessionId) { mutableMapOf<String, Rect>() }
    val contentRootBounds = remember { arrayOfNulls<Rect>(1) }
    var editingMessage by remember { mutableStateOf<AgentUIMessage?>(null) }
    var queuedEditing by remember { mutableStateOf<QueuedRequest?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(currentSessionId) { pinFly = null }
    //「消息导航按钮」偏好：关闭后列表侧边不再出现上下跳转按钮。
    val showMessageJumper by
        (settingsViewModel?.showMessageJumper?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(true) })
    // 跳转保护期：从点下按钮到跳转结束，这段时间内不允许「在底部」监测把 followBottom
    // 重新打开，否则贴底校准循环（它在 listState.isScrollInProgress 为 true 时就被唤醒）
    // 会在下一帧把视口拽回底部，表现就是「跳上去又自己回来」或「动画停在一半」。
    // 按钮的显示窗口（滚动时出现、停下后淡出、连点重新计时）由 ChatMessageJumper 自己管，
    // 这里不再把 listState.isScrollInProgress 当 effect key——那样每次滚动开始/结束都会
    // 重组整个 AIChatPanel，是快速滚动掉帧的主要放大器（同下方「加载更多」处的说明）。
    
    // 消息时间线浮窗（顶栏 ··· 菜单「消息导航」入口）：显示当前会话各条消息，点某条滚动定位。
    var showMessageTimeline by remember { mutableStateOf(false) }
    // 打开浮窗时加载当前会话的全量消息（见 [AIAgentViewModel.openMessageTimeline]）。
    LaunchedEffect(showMessageTimeline, currentSessionId) {
        val sessionId = currentSessionId
        if (showMessageTimeline && sessionId != null) {
            viewModel.openMessageTimeline(sessionId)
        }
    }
    // 消息未就绪时的加载提示：本地读库通常几十毫秒，立刻显示反而闪一下，等一小会儿还没就绪才提示。
    var showMessagesLoading by remember(currentSessionId) { mutableStateOf(false) }
    LaunchedEffect(currentSessionId, messagesReady) {
        if (messagesReady) {
            showMessagesLoading = false
            return@LaunchedEffect
        }
        delay(MESSAGES_LOADING_HINT_DELAY_MS)
        showMessagesLoading = true
    }
    // 顶栏滚动留白：首帧测量前用兜底估算值，实测 ChatHeader 高度后改为动态值，
    // 让消息列表顶部预留出悬浮顶栏的高度，首条消息不钻到顶栏下（issue #194）。
    // 与下方 inputBarBottomReserveDp 同一套「兜底→实测」模式。
    val chatHeaderBottomReserveDp = 88.dp
    var headerHeightPx by remember { mutableStateOf(0f) }
    val headerReserveDp = with(LocalDensity.current) {
        (if (headerHeightPx > 0f) headerHeightPx else chatHeaderBottomReserveDp.toPx()).toDp()
    }
    // 贴底滚动留白：首帧测量前用兜底值（约输入框 + 间距），实测悬浮层高度后改为动态值，
    // 横幅/面板/输入框任何形态下最后一条消息都停在悬浮层上方不被遮挡。
    val inputBarBottomReserveDp = 156.dp
    var floatingLayerHeightPx by remember { mutableStateOf(0) }
    val inputBarReservePx = with(LocalDensity.current) {
        val floatingGapPx = LocalUIDensityTokens.current.sm.toPx()
        (if (floatingLayerHeightPx > 0) floatingLayerHeightPx + floatingGapPx
        else inputBarBottomReserveDp.toPx()).toInt()
    }
    // 缓存按会话隔离：切会话时重建，避免旧会话的 AST 与新会话消息串味（保留预算也随会话重置）。
    val markdownCache = remember(currentSessionId) { MarkdownRenderCache() }
    // 工具调用（分组头 / 单条工具行）的手动展开态：放在 ViewModel 里，切页、滚出视口回收后仍保留。
    // key = 分组 key（`toolgroup:<组内首条消息 id>`）或单条消息 id。
    val toolExpansionOverrides = viewModel.toolExpansionOverrides
    // 快照：读一次 map 让组合订阅到它的变化，同时给下面的 remember 一个可比较的 key。
    val toolGroupOverrideSnapshot = toolExpansionOverrides.toMap()
    // 整轮折叠的手动展开态，同款快照。
    val turnExpansionOverrides = viewModel.turnExpansionOverrides
    val turnOverrideSnapshot = turnExpansionOverrides.toMap()
    // 思考卡片的展开态，同款快照。
    val reasoningExpansionOverrides = viewModel.reasoningExpansionOverrides
    val reasoningOverrideSnapshot = reasoningExpansionOverrides.toMap()
    // 「思考自动展开」偏好：没有手动展开/收起记录的思考卡片默认展开。
    val autoExpandReasoning by viewModel.autoExpandReasoning.collectAsStateWithLifecycle()
    // 「显示令牌吞吐量统计」偏好：只影响气泡下方速度串的渲染，不参与计算与落库。
    val showTurnSpeedStats by
        (settingsViewModel?.showTurnSpeedStats?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(true) })
    val scope = rememberCoroutineScope()
    // 「粘贴图片直接上传」偏好（issue #432）：关闭时落盘后弹预览确认抽屉，开启时直接进待发送附件。
    val pasteImageDirectUpload =
        settingsViewModel?.pasteImageDirectUpload?.collectAsStateWithLifecycle()?.value ?: true
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    // 粘贴已落盘但尚未确认发送的图片；抽屉关闭且未发送时由 onPasteDismiss 清理。
    var pendingPaste by remember { mutableStateOf<List<UploadedWorkspaceFile>>(emptyList()) }
    var showPasteSheet by remember { mutableStateOf(false) }
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    // 页面首次出现时焦点会被下发给第一个可聚焦节点，聊天页里就是输入框，表现为光标常亮、
    // 输入法却不弹（#510）。这里主动释放一次，光标留给用户点击输入框时再出现。
    // force 绕过焦点捕获与自定义 Exit 重定向，确保真正释放到 root，不被重定向回原节点。
    LaunchedEffect(Unit) {
        // 焦点下发发生在窗口获焦之后、与首次组合同属一帧，等一帧再清，避免被随后的下发覆盖。
        androidx.compose.runtime.withFrameNanos { }
        focusManager.clearFocus(force = true)
    }

    // 聊天页插件槽位：顶栏「···」菜单与空态建议区；提示条在输入框上方单独挂载。
    val pluginsViewModel: PluginsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val pluginDashboardsViewModel: ChatPluginDashboardsViewModel =
        androidx.hilt.navigation.compose.hiltViewModel()
    LaunchedEffect(currentSessionId) { pluginDashboardsViewModel.bindSession(currentSessionId) }
    val sessionCallSummary by pluginDashboardsViewModel.sessionSummary.collectAsStateWithLifecycle()
    val pluginDashboards by pluginDashboardsViewModel.items.collectAsStateWithLifecycle()
    val installedPlugins by pluginsViewModel.plugins.collectAsStateWithLifecycle()
    val pluginLanguageTag = currentLanguageTag()
    val headerPluginEntries = remember(installedPlugins) {
        chatSlotEntries(installedPlugins, PluginUiSlots.CHAT_HEADER_MENU)
    }
    val toolbarPluginEntries = remember(installedPlugins) {
        chatSlotEntries(installedPlugins, PluginUiSlots.CHAT_INPUT_TOOLBAR)
    }
    val welcomePluginEntries = remember(installedPlugins) {
        chatSlotEntries(installedPlugins, PluginUiSlots.CHAT_WELCOME)
    }
    var activePluginPage by remember { mutableStateOf<PluginPage?>(null) }
    var pendingPluginAction by remember { mutableStateOf<PluginUiEntry?>(null) }
    var actionCard by remember { mutableStateOf<PluginActionCardState?>(null) }
    val dashboardContextRef = remember { mutableStateOf<DashboardContext?>(null) }
    val openPluginPage: (PluginPage) -> Unit = { activePluginPage = it }
    val executePluginAction: (PluginUiEntry) -> Unit = { entry ->
        val entryContext = PluginEntryContext(
            sessionId = currentSessionId,
            dashboardContext = dashboardContextRef.value?.toPluginArgs()
        )
        pluginsViewModel.runUiAction(
            entry = entry,
            entryContext = entryContext,
            onMessage = { message ->
                if (!message.isNullOrBlank()) {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            },
            onResult = { result ->
                result.card?.let { actionCard = PluginActionCardState(entry, entryContext, it) }
            }
        )
    }
    val runPluginAction: (PluginUiEntry) -> Unit = { entry ->
        if (entry.confirm) pendingPluginAction = entry else executePluginAction(entry)
    }
    // 工具栏卡片弹层打开期间跟随面板的自动刷新时机静默重拉，并换上最新会话上下文；手动 / 按钮触发的单面板刷新不重拉。
    LaunchedEffect(actionCard?.entry?.key) {
        val current = actionCard ?: return@LaunchedEffect
        var inFlight = false
        pluginDashboardsViewModel.refreshEvents.collect { event ->
            if (inFlight) return@collect
            inFlight = true
            pluginsViewModel.runUiAction(
                entry = current.entry,
                entryContext = current.entryContext.copy(dashboardContext = event.context.toPluginArgs()),
                onMessage = { message ->
                    if (!message.isNullOrBlank()) {
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
                onResult = { result ->
                    inFlight = false
                    result.card?.let { card ->
                        if (actionCard?.entry?.key == current.entry.key) actionCard = actionCard?.copy(card = card)
                    }
                }
            )
        }
    }

    activePluginPage?.let { page ->
        PluginPageShell(
            page = page,
            onClose = { activePluginPage = null }
        ) { setSheetHeight ->
            PluginChatPageHost(
                page = page,
                pluginsViewModel = pluginsViewModel,
                sessionId = currentSessionId,
                onClose = { activePluginPage = null },
                modifier = Modifier.fillMaxSize(),
                onSheetHeight = setSheetHeight
            )
        }
    }
    pendingPluginAction?.let { entry ->
        PluginActionConfirmDialog(
            entry = entry,
            languageTag = pluginLanguageTag,
            onConfirm = {
                pendingPluginAction = null
                executePluginAction(entry)
            },
            onDismiss = { pendingPluginAction = null }
        )
    }
    PluginActionCardSheetHost(
        state = actionCard,
        onDismiss = { actionCard = null },
        onSubmit = { actionId, formValues ->
            val current = actionCard ?: return@PluginActionCardSheetHost
            actionCard = current.copy(busy = true)
            pluginsViewModel.runUiAction(
                entry = current.entry,
                entryContext = current.entryContext.copy(
                    dashboardContext = dashboardContextRef.value?.toPluginArgs() ?: current.entryContext.dashboardContext
                ),
                onMessage = { message ->
                    if (!message.isNullOrBlank()) {
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
                extraArgs = buildJsonObject {
                    put("kind", "action")
                    put("action", buildJsonObject { put("id", actionId) })
                    put("formValues", formValues.toFormValuesJson())
                },
                onResult = { result ->
                    val updated = actionCard ?: return@runUiAction
                    actionCard = result.card?.let { updated.copy(card = it, busy = false) }
                        ?: updated.copy(busy = false)
                }
            )
        }
    )

    // 回滚代码时若有文件因「快照后被改过」被跳过，必须告知用户——静默跳过等于把数据丢失
    // 换成了无声的失败。展示后立即清空状态，避免重组时重复弹。
    LaunchedEffect(rewindConflicts) {
        val skipped = rewindConflicts
        if (skipped.isEmpty()) return@LaunchedEffect
        val shown = skipped.take(MAX_REWIND_CONFLICT_LINES)
        val more = skipped.size - shown.size
        val listText = shown.joinToString("\n") + (if (more > 0) "\n" + context.getString(R.string.chat_rewind_more, more) else "")
        val message = if (skipped.size == 1) {
            context.getString(R.string.checkpoint_skipped_single, listText)
        } else {
            context.getString(R.string.checkpoint_skipped_multiple, skipped.size, listText)
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        viewModel.clearRewindConflicts()
    }

    val isBusy = agentState is AgentUIState.Loading || agentState is AgentUIState.Streaming
    // 整轮是否仍在进行：agentState 在多步任务的「流式→工具→流式」衔接处可能短暂回落到
    // Idle/Result（如工具执行间隙、轮次边界），此时仅靠 isBusy 会误判本轮已结束。
    // 只要仍有流式文本、运行中/准备中的工具或压缩在途，本轮就未真正收尾；
    // 以「busy 或 仍有在途工作」作为整轮进行中信号，保证本轮结束前所有朗读按钮都不出现。
    // 用已剔除落库消息的 slots 而不是原始 slotsState：落库消息和流式占位短暂并存时，
    // 原始 slotsState 会残留，导致回答结束后输入框仍显示停止按钮与排队提示。
    val turnInProgress = isBusy || slots.isNotEmpty() || hasRunningTool ||
        preparingTool != null || isCompacting
    // 自动朗读：整轮回复真正完成（turnInProgress 下降沿）且开关开启时，朗读最后一条助手消息。
    val autoRead by viewModel.ttsController.autoReadFlow.collectAsStateWithLifecycle(initialValue = false)
    val ttsEnabled by viewModel.ttsEnabled.collectAsStateWithLifecycle(initialValue = false)
    val prevBusyForTts = remember { mutableStateOf(false) }
    LaunchedEffect(turnInProgress) {
        if (prevBusyForTts.value && !turnInProgress && autoRead && ttsEnabled) {
            val last = messages.lastOrNull {
                it.role == MessageRole.ASSISTANT && it.content.hasVisibleContent()
            }
            if (last != null) viewModel.ttsController.play(last.id, last.content)
        }
        prevBusyForTts.value = turnInProgress
    }
    LaunchedEffect(Unit) {
        viewModel.ttsController.errorMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }
    // 拆块 + 工具分组：超长助手消息展开成多条有界 item（单条滚动轴、外观连续），
    // 连续的工具调用折成一个「N 次工具调用」分组；chatItems 的顺序即 LazyColumn item 顺序。
    // 提到这里（而不是 LazyColumn 分支内）是因为分页与「布局是否对应当前消息」的判定要用它：
    // 分组会让 item 数 ≠ 消息数 + 1，不能再拿消息数当期望值。
    // 末轮且 agent 忙 = 当前正在跑的那一轮：它的折叠头默认展开（显示「执行中」），收工后自动收起。
    val turnKeyHistory = remember(currentSessionId) {
        currentSessionId?.let { viewModel.turnMessageKeys.getOrPut(it) { mutableMapOf() } }
            ?: mutableMapOf()
    }
    val stableTurnKeys = remember(messages, currentSessionId, messagesReady) {
        if (messagesReady) {
            reconcileTurnKeys(messages, turnKeyHistory, currentSessionId)
        } else {
            emptyMap()
        }
    }
    SideEffect { turnKeyHistory.putAll(stableTurnKeys) }
    // Issue #122：忙碌时以「最后一条非 ⚡ 插入消息」作为当前展开轮的锚点。插入的排队消息落库后
    // 会成为消息列表新轮首，若按 messages.lastOrNull() 取轮 key，会把 activeTurnKey 从 AI 正在跑的
    // 轮迁移到插入消息的空新轮，导致原当前轮 running/expanded 变 false 被折叠、思考/工具过程被隐藏
    // （纯视觉假象，AI 并未真断流）。跳过插入消息，当前轮保持展开。
    val activeTurnKey = if (isBusy) {
        messages.lastOrNull { it.id !in interjectedMessageIds }?.let { stableTurnKeys[it.id] }
    } else null
    // 长会话里重建整张列表要遍历全部消息（拆轮、分组、拆块），在主线程上做会卡住每次落库与补载历史。
    // 超过阈值后流式增量改在后台算、算完前继续显示上一版；但用户手动展开/收起覆盖或运行轮切换
    // 必须当帧同步呈现，避免先播局部高度变化、后台算完后再突然插入/移除整批过程项。
    val chatItemsInputs = ChatItemsInputs(
        messages = messages,
        toolOverrides = toolGroupOverrideSnapshot,
        turnOverrides = turnOverrideSnapshot,
        activeTurnKey = activeTurnKey,
        currentSessionId = currentSessionId,
        stableTurnKeys = stableTurnKeys,
    )
    val chatItemsKey = remember(chatItemsInputs) { Any() }
    val buildItemsFor: (ChatItemsInputs) -> List<ChatRenderItem> = { input ->
        flattenChatProcesses(buildChatItems(
            messages = input.messages,
            groupOverrides = input.toolOverrides,
            turnOverrides = input.turnOverrides,
            activeTurnKey = input.activeTurnKey,
            sessionId = input.currentSessionId,
            turnKeys = input.stableTurnKeys,
        ))
    }
    val useAsyncItems = messages.size > ASYNC_CHAT_ITEMS_THRESHOLD
    var asyncItems by remember { mutableStateOf<AsyncChatItems?>(null) }
    LaunchedEffect(chatItemsInputs, useAsyncItems) {
        if (!useAsyncItems) return@LaunchedEffect
        val built = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            buildItemsFor(chatItemsInputs)
        }
        asyncItems = AsyncChatItems(chatItemsInputs, built)
    }
    val readyAsyncItems = asyncItems?.takeIf {
        useAsyncItems &&
            it.inputs.currentSessionId == currentSessionId &&
            !hasStructuralOverrideChange(chatItemsInputs, it.inputs)
    }
    val chatItems = readyAsyncItems?.items ?: remember(chatItemsKey) { buildItemsFor(chatItemsInputs) }
    // 视口里可见的粘住消息 id（#807）：对应左缘标签放大加描边高亮。
    LaunchedEffect(listState, chatItems, pinnedMessages, currentSessionId) {
        val pinnedIds = pinnedMessages.mapTo(HashSet()) { it.id }
        if (pinnedIds.isEmpty()) {
            visiblePinnedMessageIds = emptySet()
            return@LaunchedEffect
        }
        snapshotFlow {
            val visible = mutableSetOf<String>()
            val layout = listState.layoutInfo
            for (item in layout.visibleItemsInfo) {
                if (item.index in chatItems.indices) {
                    val id = chatItems[item.index].message.id
                    if (id in pinnedIds) visible += id
                }
            }
            visible
        }.distinctUntilChanged().collect { visiblePinnedMessageIds = it }
    }
    // 每轮任务的总耗时（用户发送 → 本轮 AI 收工）与 token 合计，都只挂在轮末助手气泡下方
    val taskDurations = remember(messages, isBusy) {
        computeTaskDurations(messages, lastTurnFinished = !isBusy)
    }
    val turnUsages = remember(messages, isBusy) {
        computeTurnUsage(messages, lastTurnFinished = !isBusy)
    }
    val reasoningDurations = viewModel.reasoningDurations
    // 速度采样只在内存里，按消息 id 记录；历史消息缺数据时不显示，不做假数据。
    val modelCallTimings = viewModel.modelCallTimings
    val turnSpeeds = remember(messages, isBusy, modelCallTimings.size) {
        computeTurnSpeeds(messages, lastTurnFinished = !isBusy, timings = modelCallTimings)
    }
    // 方案 A：每轮正常收尾的最终回复（包括历史所有轮次的回复）均挂操作行（复制/更多），
    // 彻底解决依赖内存集合导致重启 App 后历史消息丢失操作按钮的 Bug。
    // 仅在最新一轮正在生成（isBusy == true）时暂不挂出，避免生成中途按钮乱跳。
    val actionableMessageIds = remember(messages, isBusy) {
        val (leading, turns) = splitChatTurns(messages)
        val ids = mutableSetOf<String>()
        leading.filter { it.rendersActionRow() }.forEach { ids += it.id }
        for (i in turns.indices) {
            val turn = turns[i]
            val isLastTurn = i == turns.lastIndex
            val turnFinished = !isLastTurn || !isBusy
            if (turnFinished) {
                val resultMsg = turn.messages.lastOrNull { it.isResultCandidate() && it.rendersActionRow() }
                    ?: turn.messages.lastOrNull { it.rendersActionRow() }
                if (resultMsg != null) {
                    ids += resultMsg.id
                }
            }
        }
        ids
    }
    // 朗读按钮口径同 actionableMessageIds：只挂每轮「结论」（最后一条 isResultCandidate 的助手消息），
    // 多步工具调用轮的中间助手正文不再各自挂喇叭。isBusy 期间最新一轮暂不挂，避免生成中途按钮乱跳。
    // leading 段（轮首前散消息，如欢迎语）不挂：保持「只有结论才挂」的一致口径。
    // 每一轮的结论回复（最后一条有可见正文的助手消息）。朗读按钮与消息导航按钮共用这一口径。
    val resultMessageIds = remember(messages, isBusy) {
        val (_, turns) = splitChatTurns(messages)
        val ids = mutableSetOf<String>()
        for (i in turns.indices) {
            val turn = turns[i]
            val turnFinished = i != turns.lastIndex || !isBusy
            if (turnFinished) {
                turn.messages.lastOrNull { it.isResultCandidate() }?.let { ids += it.id }
            }
        }
        ids
    }
    val pinnableIds = remember(messages, resultMessageIds, pinsEnabled) {
        if (pinsEnabled) pinnableMessageIds(messages, resultMessageIds) else emptySet()
    }
    val speakableMessageIds: Set<String> = if (ttsEnabled) resultMessageIds else emptySet()
    val activeModel = activeProvider?.effectiveModel.orEmpty()
    val activeModelMetadata = activeProvider?.let { modelMetadata[modelMetadataKey(it.id, activeModel)] }
    // 上下文用量明细：点击快捷栏圆环弹出；分类按当前会话消息快照估算。
    val contextUsageDetail = remember(currentSessionId, activeModelMetadata, contextUsages, messages, sessionInputTokens, sessionLastInputTokens) {
        val contextLimit = activeModelMetadata?.let {
            com.aiverse.feature.settings.domain.model.ModelContextPolicy.effectiveInputBudget(it)
        } ?: 0
        val usage = contextUsages[currentSessionId]
        // 有真实 ContextUsage 事件用事件值；无事件时用会话 DB 记录的真实 lastInputTokens
        //（重开/回放历史是准确值）；仅真实值也为 0（新会话/发送前）且消息非空才退回消息快照估算。
        val used = usage?.inputTokens?.takeIf { it > 0 }
            ?: sessionLastInputTokens.takeIf { it > 0 }
            ?: 0
        val estimated = usage?.estimated ?: (currentSessionId != null && used == 0)
        // 首次进入会话（历史消息尚未加载 / 无事件 / 无真实用量）时返回 usedTokens=0 的明细而非 null：
        // 与顶栏圆环的兜底一致（圆环 messages 空时 progress=0），且保证明细卡可展开（组件层不再硬编码 0 兜底），
        // 避免 detail 为 null 时明细卡显示 0% 但圆环有进度的不一致。
        if (contextLimit > 0 && currentSessionId != null) {
            if (used > 0 || messages.isNotEmpty()) {
                ContextUsageEstimator.estimate(messages, used, contextLimit, estimated)
            } else {
                ContextUsageDetail(
                    usedTokens = 0,
                    budgetTokens = contextLimit,
                    fileTokens = 0, mcpTokens = 0, thinkingTokens = 0, otherTokens = 0,
                    estimated = true
                )
            }
        } else null
    }
    val canUploadFiles = projectRoot.isNotBlank() && activeModelMetadata?.supportsTools == true
    val canUploadImages = projectRoot.isNotBlank()
    var showAppUploadSheet by remember { mutableStateOf(false) }
    var showSketchCanvas by remember { mutableStateOf(false) }
    val reasoningEffort by viewModel.currentSessionReasoningEffort.collectAsStateWithLifecycle()
    val serviceTier by viewModel.currentSessionServiceTier.collectAsStateWithLifecycle()
    // 顶栏副行只读展示「模型名 / 档位」；不思考时省略档位（issue #271）。
    val reasoningEffortLabel = reasoningEffort
        ?.takeIf { it != ReasoningEffort.NONE }
        ?.let { stringResource(reasoningEffortLabelRes(it)) }

    // 上下文用量占比与「是否估算」标记：驱动顶栏用量圆环（原在快捷栏，现固定顶栏）。
    val contextTokenEstimated = contextUsages[currentSessionId]?.estimated
        ?: (currentSessionId != null &&
            (contextUsages[currentSessionId]?.inputTokens?.takeIf { it > 0 }
                ?: sessionLastInputTokens.takeIf { it > 0 } ?: 0) == 0)
    val contextTokenProgress = run {
        val contextLimit = activeModelMetadata?.let {
            com.aiverse.feature.settings.domain.model.ModelContextPolicy.effectiveInputBudget(it)
        } ?: 0
        // 上下文用量：优先用最近一次真实 ContextUsage 事件（流式预测/实际，随每轮更新）；
        // 无事件时用会话 DB 记录的真实 lastInputTokens（重开/回放历史准确值）；
        // 仅真实值也为 0（新会话/发送前）且消息非空时才退回消息快照估算（estimateTotal）。
        val usedTokens = contextUsages[currentSessionId]?.inputTokens?.takeIf { it > 0 }
            ?: sessionLastInputTokens.takeIf { it > 0 }
            ?: 0
        val effectiveUsed = if (usedTokens > 0) usedTokens
        else if (messages.isNotEmpty()) ContextUsageEstimator.estimateTotal(messages) else 0
        if (contextLimit > 0) (effectiveUsed.toFloat() / contextLimit).coerceIn(0f, 1f) else 0f
    }

    val providerDashboards by (settingsViewModel?.providerDashboards?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(emptyMap()) })
    val currentDashboardState = activeProvider?.let { providerDashboards[it.id] } ?: ProviderDashboardState.Idle

    // 键盘弹出时收起面板，避免输入框被挤压
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val imeVisible = imeBottomPx > 0

    // 余额/待办面板展开状态：展开时叠加面板联动折叠，避免输入框被双重顶开
    var dashboardExpanded by rememberSaveable { mutableStateOf(false) }
    var todoExpanded by rememberSaveable { mutableStateOf(false) }
    // ProviderDashboardBar 仅在有面板脚本的 provider 下渲染（见 ChatInputBar）。无该栏时
    // dashboardExpanded 可能残留 true：面板曾展开后随 provider 切换/脚本移除而卸载，LaunchedEffect
    // 上报链路中断无法复位，直接拿它做 forceCollapse 会把授权/询问/计划面板永久压成收起态。
    // 故叠加可见性，只在面板当前可见且展开时才折叠叠加面板。
    val dashboardBarVisible = activeProvider?.dashboardScriptPath?.isNotBlank() == true
    val dashboardCollapseActive = (dashboardExpanded && dashboardBarVisible) || (todoExpanded && currentTodoItems.isNotEmpty())

    fun buildDashboardContext(
        lastInput: Int = 0,
        lastOutput: Int = 0,
        lastCached: Int = 0,
        refreshReason: String = ""
    ): DashboardContext {
        val curSessionId = currentSessionId.orEmpty()
        val agentStateStr = when (agentState) {
            is AgentUIState.Idle -> "idle"
            is AgentUIState.Loading -> "loading"
            is AgentUIState.Streaming -> "streaming"
            is AgentUIState.Result -> "result"
            is AgentUIState.Error -> "error"
        }
        // 未显式传最近 token（切会话/任务完成/手动刷新等场景）时，从最后一条含 token 的助手消息兜底：
        // 否则面板的「最近输入/输出/缓存」会显示 0。llm 事件触发的刷新仍用事件带的实时值（更及时）。
        val lastTokenMsg = messages.asReversed().firstOrNull {
            it.role == MessageRole.ASSISTANT && (it.inputTokens > 0 || it.outputTokens > 0)
        }
        val effLastInput = if (lastInput > 0) lastInput else (lastTokenMsg?.inputTokens ?: 0)
        val effLastOutput = if (lastOutput > 0) lastOutput else (lastTokenMsg?.outputTokens ?: 0)
        val effLastCached = if (lastCached > 0) lastCached else (lastTokenMsg?.cachedInputTokens ?: 0)
        return DashboardContext(
            model = activeModel,
            // 面板脚本在容器内执行，工作区路径必须是容器视角（~/workspace）；宿主真实路径在容器内不存在
            workspacePath = WorkspacePathMapper.CONTAINER_ROOT,
            workspaceName = if (projectRoot.isNotBlank()) File(projectRoot).name else "",
            sessionId = curSessionId,
            lastInputTokens = effLastInput,
            lastOutputTokens = effLastOutput,
            lastCachedTokens = effLastCached,
            totalInputTokens = currentSession?.totalInputTokens ?: 0,
            totalOutputTokens = currentSession?.totalOutputTokens ?: 0,
            modelContextTokens = activeModelMetadata?.contextTokens ?: 0,
            // inputTokens 留空表示输入窗口与总窗口共享（#576），这里回退到总窗口，避免给插件传 0。
            modelMaxInputTokens = activeModelMetadata?.inputTokens?.takeIf { it > 0 }
                ?: activeModelMetadata?.contextTokens ?: 0,
            modelMaxOutputTokens = activeModelMetadata?.outputTokens ?: 0,
            modelInputCostUsdPerM = activeModelMetadata?.inputCostUsdPerM ?: 0.0,
            modelOutputCostUsdPerM = activeModelMetadata?.outputCostUsdPerM ?: 0.0,
            modelCacheReadCostUsdPerM = activeModelMetadata?.cacheReadCostUsdPerM ?: 0.0,
            modelSupportsTools = activeModelMetadata?.supportsTools ?: false,
            modelSupportsVision = activeModelMetadata?.supportsVision ?: false,
            modelSupportsReasoning = activeModelMetadata?.supportsReasoning ?: false,
            messageCount = messages.size,
            agentState = agentStateStr,
            sessionMode = currentMode.name.lowercase(),
            reasoningEffort = reasoningEffort.apiValue,
            totalCachedTokens = (sessionCallSummary?.cachedInputTokens ?: 0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            callCount = sessionCallSummary?.calls ?: 0,
            modelDurationMillis = sessionCallSummary?.totalDurationMillis ?: 0L,
            avgTtfbMillis = sessionCallSummary?.avgTtfbMillis ?: 0.0,
            outputTokensPerSecond = sessionCallSummary?.outputTokensPerSecond ?: 0.0,
            // 刚切换到本进程还没发过请求的会话时运行态没有估算，用最近一次请求返回的输入 token 近似。
            contextUsedTokens = currentSessionId?.let { contextUsages[it]?.inputTokens }?.takeIf { it > 0 } ?: effLastInput,
            contextLimitTokens = currentSessionId?.let { contextUsages[it]?.inputBudget }?.takeIf { it > 0 }
                ?: activeModelMetadata?.let { com.aiverse.feature.settings.domain.model.ModelContextPolicy.effectiveInputBudget(it) } ?: 0,
            userTurnCount = messages.count { it.role == MessageRole.USER },
            refreshReason = refreshReason
        )
    }

    SideEffect { dashboardContextRef.value = buildDashboardContext() }

    // 首次进入、切换提供商、切换脚本路径或切换会话时拉取一次面板。
    // 会话切换时等 currentSession / messages 都落到新会话（sessionReady）再刷新：
    // 否则 buildDashboardContext 读到的是切换瞬间的旧会话快照，面板会显示旧数据或空 token。
    val sessionReady = currentSession?.id == currentSessionId && messagesReady
    LaunchedEffect(activeProvider?.id, activeProvider?.dashboardScriptPath, currentSessionId, sessionReady) {
        val provider = activeProvider ?: return@LaunchedEffect
        if (provider.dashboardScriptPath.isBlank()) return@LaunchedEffect
        if (!sessionReady) return@LaunchedEffect
        val context = buildDashboardContext(refreshReason = "session")
        settingsViewModel?.refreshProviderDashboard(provider, context = context, force = true)
    }

    // 每次单次 LLM 请求返回时，立即带上最新 Token 与上下文实时刷新面板
    // 注意：LaunchedEffect(Unit) 只启动一次，collect 闭包会捕获首次组合时的变量快照，
    // 必须用 rememberUpdatedState 取最新值，否则会话累计 Token/消息数等永远停留在旧值。
    val latestBuildDashboardContext by rememberUpdatedState(
        { lastInput: Int, lastOutput: Int, lastCached: Int, refreshReason: String ->
            buildDashboardContext(lastInput, lastOutput, lastCached, refreshReason)
        }
    )
    val latestActiveProvider by rememberUpdatedState(activeProvider)
    LaunchedEffect(Unit) {
        viewModel.llmCallEvents.collect { callEvent ->
            val provider = latestActiveProvider ?: return@collect
            if (provider.dashboardScriptPath.isBlank()) return@collect
            val context = latestBuildDashboardContext(
                callEvent.inputTokens,
                callEvent.outputTokens,
                callEvent.cachedTokens,
                "llm"
            )
            settingsViewModel?.refreshProviderDashboard(provider, context = context, force = true)
        }
    }

    // 插件自定义面板：与供应商面板对齐的刷新时机（会话就绪、LLM 请求返回、一轮结束）；
    // 是否响应由各面板的 refreshOn 决定。最新上下文回填给 ViewModel，供面板内按钮使用。
    val pluginDashboardDefs by pluginDashboardsViewModel.definitions.collectAsStateWithLifecycle()
    val pluginDashboardKeys = remember(pluginDashboardDefs) { pluginDashboardDefs.map { it.key } }
    SideEffect {
        if (pluginDashboardKeys.isNotEmpty()) {
            pluginDashboardsViewModel.updateContext(buildDashboardContext())
        }
    }
    LaunchedEffect(pluginDashboardKeys, currentSessionId, sessionReady) {
        if (!sessionReady || pluginDashboardDefs.isEmpty()) return@LaunchedEffect
        pluginDashboardsViewModel.refresh(
            DashboardRefreshReason.SESSION,
            buildDashboardContext(refreshReason = "session")
        )
    }
    val latestPluginDashboardContext by rememberUpdatedState(
        { lastInput: Int, lastOutput: Int, lastCached: Int, refreshReason: String ->
            buildDashboardContext(lastInput, lastOutput, lastCached, refreshReason)
        }
    )
    LaunchedEffect(Unit) {
        viewModel.llmCallEvents.collect { callEvent ->
            pluginDashboardsViewModel.refresh(
                DashboardRefreshReason.LLM,
                latestPluginDashboardContext(
                    callEvent.inputTokens,
                    callEvent.outputTokens,
                    callEvent.cachedTokens,
                    "llm"
                )
            )
        }
    }
    var lastPluginAgentState by remember { mutableStateOf<AgentUIState?>(null) }
    LaunchedEffect(agentState) {
        val prev = lastPluginAgentState
        lastPluginAgentState = agentState
        val wasBusy = prev is AgentUIState.Loading || prev is AgentUIState.Streaming
        val nowDone = agentState !is AgentUIState.Loading && agentState !is AgentUIState.Streaming
        if (wasBusy && nowDone) {
            pluginDashboardsViewModel.refresh(
                DashboardRefreshReason.DONE,
                latestPluginDashboardContext(0, 0, 0, "done")
            )
        }
    }

    // 「优化输入」状态与一次性事件：按钮 loading/停止态 + 失败 Snackbar（成功改为输入栏常驻撤销小按钮，见 canUndoOptimize）。
    val isOptimizing by viewModel.isOptimizing.collectAsStateWithLifecycle()
    val optimizeSnackbarHostState = remember { SnackbarHostState() }
    // 切换模型后思考档位被自动收敛的提示：复用「优化输入」同一个 Snackbar 宿主（同一时刻只显示一条，后到者排队）。
    LaunchedEffect(Unit) {
        viewModel.reasoningConvergedEvents.collect {
            optimizeSnackbarHostState.showSnackbar(
                message = context.getString(R.string.chat_reasoning_level_unsupported),
                duration = SnackbarDuration.Short
            )
        }
    }
    LaunchedEffect(Unit) {
        viewModel.optimizeEvents.collect { event ->
            when (event) {
                // 成功不再用 Snackbar：撤销改为输入栏常驻小按钮（见 canUndoOptimize），此处仅兜底消费事件。
                OptimizeEvent.Success -> Unit
                is OptimizeEvent.Failure -> {
                    optimizeSnackbarHostState.showSnackbar(
                        message = context.getString(R.string.chat_optimize_failed),
                        duration = SnackbarDuration.Short
                    )
                }
            }
        }
    }

    // 聊天内模型选择抽屉的外部打开信号：斜杠命令 /models 触发时递增，由输入栏模型按钮接住打开。
    var modelSheetSignal by remember { mutableStateOf(0) }
    // 聊天内思考强度弹层 / 工作区抽屉的外部打开信号，同理由输入栏对应组件接住。
    var thinkingSheetSignal by remember { mutableStateOf(0) }
    var folderSheetSignal by remember { mutableStateOf(0) }

    // 斜杠命令触发的导航事件：映射到现有面板/页面打开回调。
    LaunchedEffect(Unit) {
        viewModel.navEvents.collect { target ->
            when (target) {
                SlashNavTarget.MCP -> onOpenMcp()
                SlashNavTarget.SKILLS -> onOpenSkills()
                SlashNavTarget.MODELS -> modelSheetSignal++
                SlashNavTarget.THINKING -> thinkingSheetSignal++
                SlashNavTarget.WORKSPACE -> folderSheetSignal++
                SlashNavTarget.TERMINAL -> onNavigateToTerminal()
                SlashNavTarget.GIT -> onNavigateToGit()
                SlashNavTarget.WEB_SEARCH_PROVIDERS -> onOpenSearchProviders()
            }
        }
    }

    // AI 一轮任务完成后刷新面板：让脚本拿到最终 agentState（result/idle/error），
    // 否则面板状态会一直停在「生成中」。busy→非busy 每轮只发生一次（Result 后再置 Idle 属
    // 非busy→非busy，不会重复触发），故这里触发的刷新恰好落在最终状态上。
    var lastAgentStateForPanel by remember { mutableStateOf<AgentUIState?>(null) }
    LaunchedEffect(agentState) {
        val prev = lastAgentStateForPanel
        lastAgentStateForPanel = agentState
        val wasBusy = prev is AgentUIState.Loading || prev is AgentUIState.Streaming
        val nowDone = agentState !is AgentUIState.Loading && agentState !is AgentUIState.Streaming
        if (wasBusy && nowDone) {
            val provider = latestActiveProvider ?: return@LaunchedEffect
            if (provider.dashboardScriptPath.isBlank()) return@LaunchedEffect
            val context = latestBuildDashboardContext(0, 0, 0, "done")
            settingsViewModel?.refreshProviderDashboard(provider, context = context, force = true)
        }
    }

    LaunchedEffect(activeProvider?.type, activeModel) {
        val provider = activeProvider ?: return@LaunchedEffect
        if (activeModel.isNotBlank()) {
            settingsViewModel?.resolveModelMetadata(provider.id, provider.type, listOf(activeModel))
        }
    }

    // 主页模型选择面板复用 ModelSelectionSheet，能力 Tag 依赖全量模型元数据；
    // 仅 resolve 当前激活模型会导致未选过的模型无 Tag（设置页进入时已全量加载，主页补齐）。
    // providers 异步加载，首次组合时为空，需等非空后再解析（providers 后续变化也会触发，成本低有缓存）。
    LaunchedEffect(providers) {
        if (providers.isNotEmpty()) {
            settingsViewModel?.loadAllModelMetadata()
        }
    }

    fun rejectAttachmentIfWorkflowUnsupported(): Boolean {
        if (!viewModel.currentSessionRejectsAttachments()) return false
        Toast.makeText(context, context.getString(R.string.chat_attachment_workflow_unsupported), Toast.LENGTH_SHORT).show()
        return true
    }

    /**
     * 逐个把 uri 落盘到工作区附件目录，返回（成功列表，失败消息列表）。
     * 不弹任何提示、不写待发送列表：由调用方决定后续（选图直接入附件、粘贴图片先预览确认）。
     */
    suspend fun uploadUrisToWorkspace(
        uris: List<Uri>,
        images: Boolean
    ): Pair<List<UploadedWorkspaceFile>, List<String>> {
        val uploaded = mutableListOf<UploadedWorkspaceFile>()
        val failures = mutableListOf<String>()
        uploadingCount = uris.size
        try {
            uris.forEach { uri ->
                runCatching {
                    copyUriToWorkspace(context, uri, viewModel.fileAccess, includeImageData = images)
                }.onSuccess { uploaded += it }.onFailure { error ->
                    FileLogger.w(
                        ATTACHMENT_LOG_TAG,
                        "读取选中文件失败 uri=$uri scheme=${uri.scheme} " +
                            "authority=${uri.authority} mime=${runCatching { context.contentResolver.getType(uri) }.getOrNull()}",
                        error
                    )
                    failures += (error.message ?: uploadFallbackError(context))
                }
            }
        } finally {
            uploadingCount = 0
        }
        return uploaded to failures
    }

    fun handlePickedAttachments(uris: List<Uri>, images: Boolean) {
        if (uris.isEmpty()) return
        if (rejectAttachmentIfWorkflowUnsupported()) return
        if (projectRoot.isBlank()) {
            Toast.makeText(context, emptyWorkspaceMessage(context), Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasAttachmentSlots(pendingAttachments.size)) {
            Toast.makeText(context, maxAttachmentMessage(context, MAX_PENDING_ATTACHMENTS), Toast.LENGTH_SHORT).show()
            return
        }
        val selected = selectedAttachments(uris, pendingAttachments.size)
        scope.launch {
            val (uploaded, failures) = uploadUrisToWorkspace(selected, images)
            if (viewModel.currentSessionRejectsAttachments()) {
                uploaded.forEach { cleanupUploadedFile(viewModel.fileAccess, it) }
                Toast.makeText(context, context.getString(R.string.chat_attachment_workflow_unsupported), Toast.LENGTH_SHORT).show()
                return@launch
            }
            // 同内容附件幂等追加：已存在则跳过，不重复占用名额（issue #448）。
            val addedCount = uploaded.count {
                viewModel.addPendingAttachmentIfAbsent(it.toPendingAttachment())
            }
            val duplicateCount = uploaded.size - addedCount
            val successCount = addedCount
            // 结果提示：全失败展示首个错误；有文件被上限截断或上传失败时用 partial 文案；全成功用 success 文案。
            val skipped = uris.size - selected.size
            when {
                successCount == 0 && failures.isNotEmpty() ->
                    Toast.makeText(context, failures.first(), Toast.LENGTH_LONG).show()
                skipped > 0 || failures.isNotEmpty() ->
                    Toast.makeText(context, partialUploadMessage(context, successCount), Toast.LENGTH_LONG).show()
                else ->
                    Toast.makeText(context, uploadSuccessMessage(context, successCount), Toast.LENGTH_SHORT).show()
            }
            if (duplicateCount > 0) {
                Toast.makeText(context, duplicateAttachmentMessage(context), Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * 粘贴剪贴板图片（issue #432）：两个入口（长按菜单「粘贴图片」/ 输入框聚焦时剪贴板变化）共用。
     *
     * 非图片剪贴板直接忽略，不干扰系统默认的文本粘贴；落盘成功后按偏好分两路：
     * 「粘贴图片直接上传」开启时直接进待发送附件，关闭时弹预览确认抽屉。
     */
    fun handleClipboardImagePaste(fromMenu: Boolean = false) {
        val manager = clipboardManager ?: return
        val uris = clipboardImageUris(context, manager)
        if (uris.isEmpty()) {
            // 剪贴板监听是自动触发的，非图片时静默，不干扰默认文本粘贴；
            // 用户从长按菜单主动点「粘贴图片」时则必须给反馈，否则看起来像点了没反应。
            if (fromMenu) {
                Toast.makeText(context, clipboardImageFailedMessage(context), Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (rejectAttachmentIfWorkflowUnsupported()) return
        if (projectRoot.isBlank()) {
            Toast.makeText(context, emptyWorkspaceMessage(context), Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasAttachmentSlots(pendingAttachments.size)) {
            Toast.makeText(context, maxAttachmentMessage(context, MAX_PENDING_ATTACHMENTS), Toast.LENGTH_SHORT).show()
            return
        }
        val selected = selectedAttachments(uris, pendingAttachments.size)
        scope.launch {
            val (uploaded, failures) = uploadUrisToWorkspace(selected, images = true)
            if (viewModel.currentSessionRejectsAttachments()) {
                uploaded.forEach { cleanupUploadedFile(viewModel.fileAccess, it) }
                Toast.makeText(context, context.getString(R.string.chat_attachment_workflow_unsupported), Toast.LENGTH_SHORT).show()
                return@launch
            }
            failures.forEach { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
            if (uploaded.isEmpty()) return@launch
            // 从输入框按钮主动点进来时不做二次确认，直接进待发送附件；
            // 偏好只作用于剪贴板自动侦测与其它隐式入口。
            if (pasteImageDirectUpload || fromMenu) {
                // 同内容附件幂等追加，已存在则跳过不占名额（issue #448）。
                val addedCount = uploaded.count {
                    viewModel.addPendingAttachmentIfAbsent(it.toPendingAttachment())
                }
                val duplicateCount = uploaded.size - addedCount
                if (addedCount > 0) {
                    Toast.makeText(context, uploadSuccessMessage(context, addedCount), Toast.LENGTH_SHORT).show()
                }
                if (duplicateCount > 0) {
                    Toast.makeText(context, duplicateAttachmentMessage(context), Toast.LENGTH_SHORT).show()
                }
            } else {
                // 重复粘贴时上一轮未确认的文件会没人管：先收下旧列表再清，避免落盘文件泄漏。
                val stale = pendingPaste
                // 与已选附件、待确认列表按内容去重；重复项不落进新列表，直接清理。
                val existingKeys = pendingAttachments.map { it.dedupKey() }.toMutableSet()
                existingKeys += pendingPaste.map { it.dedupKey() }
                val fresh = mutableListOf<UploadedWorkspaceFile>()
                var duplicateCount = 0
                uploaded.forEach { file ->
                    if (!existingKeys.add(file.dedupKey())) {
                        duplicateCount++
                        cleanupUploadedFile(viewModel.fileAccess, file)
                        return@forEach
                    }
                    fresh.add(file)
                }
                pendingPaste = fresh
                stale.forEach { cleanupUploadedFile(viewModel.fileAccess, it) }
                if (fresh.isNotEmpty()) {
                    showPasteSheet = true
                }
                if (duplicateCount > 0) {
                    Toast.makeText(context, duplicateAttachmentMessage(context), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /** 粘贴大段文本（issue #710）：写入 txt 附件加入待发送列表，不进入输入框状态。 */
    fun handlePastedLargeText(text: String) {
        if (text.isEmpty()) return
        if (rejectAttachmentIfWorkflowUnsupported()) return
        if (projectRoot.isBlank()) {
            Toast.makeText(context, emptyWorkspaceMessage(context), Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasAttachmentSlots(pendingAttachments.size)) {
            Toast.makeText(context, maxAttachmentMessage(context, MAX_PENDING_ATTACHMENTS), Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            runCatching { savePastedTextAttachment(text, viewModel.fileAccess) }
                .onSuccess { attachment ->
                    if (viewModel.addPendingAttachment(attachment)) {
                        Toast.makeText(context, context.getString(R.string.chat_pasted_text_as_attachment), Toast.LENGTH_SHORT).show()
                    } else {
                        cleanupPendingAttachment(viewModel.fileAccess, attachment)
                        Toast.makeText(context, context.getString(R.string.chat_attachment_workflow_unsupported), Toast.LENGTH_SHORT).show()
                    }
                }
                .onFailure {
                    Toast.makeText(context, uploadFallbackError(context), Toast.LENGTH_LONG).show()
                }
        }
    }

    /** 关闭粘贴确认抽屉：未发送，落盘文件全部清理（容器侧 + 宿主副本）。 */
    fun dismissPasteSheet() {
        showPasteSheet = false
        val toClean = pendingPaste
        pendingPaste = emptyList()
        if (toClean.isEmpty()) return
        scope.launch {
            toClean.forEach { cleanupUploadedFile(viewModel.fileAccess, it) }
        }
    }

    /** 确认发送：先把文件移交给待发送附件，再清空待确认列表（清空后不会被清理逻辑误删）。 */
    fun confirmPasteSheet() {
        val toSend = pendingPaste
        pendingPaste = emptyList()
        showPasteSheet = false
        val rejected = toSend.filterNot { viewModel.addPendingAttachment(it.toPendingAttachment()) }
        if (rejected.isNotEmpty()) {
            Toast.makeText(context, context.getString(R.string.chat_attachment_workflow_unsupported), Toast.LENGTH_SHORT).show()
            scope.launch { rejected.forEach { cleanupUploadedFile(viewModel.fileAccess, it) } }
        }
    }

    // 导出已安装应用为附件：单 APK 直传，含分包先打 .apks(zip)。落盘后与其它附件一样进入待发送列表。
    fun handleExportApp(app: InstalledApp) {
        if (rejectAttachmentIfWorkflowUnsupported()) return
        if (projectRoot.isBlank()) {
            Toast.makeText(context, emptyWorkspaceMessage(context), Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasAttachmentSlots(pendingAttachments.size)) {
            Toast.makeText(context, maxAttachmentMessage(context, MAX_PENDING_ATTACHMENTS), Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            Toast.makeText(
                context,
                context.getString(R.string.chat_upload_app_exporting, app.label),
                Toast.LENGTH_SHORT
            ).show()
            runCatching { exportInstalledApp(context, app, viewModel.fileAccess) }
                .onSuccess { attachment ->
                    if (!viewModel.addPendingAttachment(attachment)) {
                        cleanupPendingAttachment(viewModel.fileAccess, attachment)
                        Toast.makeText(context, context.getString(R.string.chat_attachment_workflow_unsupported), Toast.LENGTH_SHORT).show()
                        return@onSuccess
                    }
                    val messageRes = if (app.hasSplits) {
                        R.string.chat_upload_app_split_hint
                    } else {
                        null
                    }
                    if (messageRes != null) {
                        Toast.makeText(context, context.getString(messageRes), Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, uploadSuccessMessage(context, 1), Toast.LENGTH_SHORT).show()
                    }
                }
                .onFailure {
                    Toast.makeText(
                        context,
                        context.getString(R.string.chat_upload_app_export_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        handlePickedAttachments(uris, images = false)
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        handlePickedAttachments(uris, images = true)
    }

    // 拍照：输出到 cache 临时文件（FileProvider 授权 uri），拍完按图片附件处理。
    var cameraPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = cameraPhotoUri
        cameraPhotoUri = null
        if (success && uri != null) {
            handlePickedAttachments(listOf(uri), images = true)
        }
    }
    fun takePhoto() {
        val photoFile = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
        val uri = runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
        }.getOrNull()
        if (uri == null) {
            Toast.makeText(context, context.getString(R.string.chat_camera_file_failed), Toast.LENGTH_SHORT).show()
            return
        }
        cameraPhotoUri = uri
        takePictureLauncher.launch(uri)
    }

    // 打字机渲染进度：持有在 LazyColumn 之外，尾巴 item 滚出视口被 dispose 后进度不丢。
    // active 跟随流式助手未 settled：流式刚结束而落库消息尚未出现的短窗口里继续撑住底部气泡，
    // 彻底杜绝「字快打完了突然整段蒸发消失（空白闪回）」或「思考块突然消失又冒出」。
    val typewriter = rememberTypewriterStreamingText(
        text = liveContent,
        active = lastStreamingAssistant != null && !lastStreamingAssistant.settled,
        sessionKey = lastStreamingAssistant?.messageId
    )
    val typewriterRenderText = typewriter.text
    // 思考过程同样走打字机：与回复文本共用同一速率自适应逻辑。
    // 正文开始输出即视为思考结束：思考打字机立即收尾，避免思考还没打完、正文已开始导致两者叠着慢慢打。
    val typewriterReasoning = rememberTypewriterStreamingText(
        text = liveReasoning,
        active = lastStreamingAssistant != null && !lastStreamingAssistant.settled &&
            lastStreamingAssistant.reasoningEndMs == null && lastStreamingAssistant.contentEmpty,
        sessionKey = lastStreamingAssistant?.messageId
    )
    val typewriterReasoningText = typewriterReasoning.text

    // 自动滚动跟随
    // 两个状态都必须 saveable：窄窗打开编辑器 / 终端 / Git / 设置都是全屏路由，聊天页整棵组合
    // 被 dispose。用普通 remember 的话返回时 positionedSession 归 null（当成换了会话重新贴底）、
    // followBottom 归 true（校准循环把恢复出的位置拉回底部），浏览历史的位置就丢了。
    var positionedSession by rememberSaveable { mutableStateOf<String?>(null) }
    var followBottom by rememberSaveable { mutableStateOf(true) }
    var userScrollGesture by remember { mutableStateOf(false) }
    var pointerDown by remember { mutableStateOf(false) }
    var nestedFling by remember { mutableStateOf(false) }
    val userScrollConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    userScrollGesture = true
                    followBottom = false
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                nestedFling = true
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                nestedFling = false
                return Velocity.Zero
            }
        }
    }

    // key 必须带上 inputBarReservePx：闭包捕获的是创建时的值，用无 key 的 remember 会让
    // 判定永远停在首帧的兜底留白（156dp）上，面板展开把悬浮层顶高后仍按旧安全区算。
    val isAtBottom by remember(inputBarReservePx) {
        derivedStateOf {
            val layout = listState.layoutInfo
            // 列表还没测量（首帧、或消息未就绪期间 LazyColumn 未挂载）时 layoutInfo 为空、
            // canScrollForward 恒 false。此时不能判「在底部」——从别的页面返回的首帧会因此
            // 恢复跟随，把 listState 刚恢复出的滚动位置拉回底部。
            val lastVisible = layout.visibleItemsInfo.lastOrNull()
                ?: return@derivedStateOf false
            if (!listState.canScrollForward) return@derivedStateOf true
            val lastIndex = layout.totalItemsCount - 1
            // 到底 = 最后内容底部停在安全区（悬浮层上沿）附近，而非视口底：
            // 判定更严格，避免用户拖走一小段后仍被判「在底部」而恢复跟随、立即被拉回。
            val safeBottom = layout.viewportEndOffset - inputBarReservePx
            lastVisible.index >= lastIndex &&
                (lastVisible.offset + lastVisible.size) <= safeBottom + AUTO_SCROLL_TOLERANCE_PX
        }
    }

    // 「在顶部」判定，与 isAtBottom 同一套写法：首条内容上沿停在视口上沿附近即算在顶。
    // 列表未测量（visibleItemsInfo 为空）时一律返回 false，交给 fadeActive 走保守分支启用离屏。
    val isAtTop by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val firstVisible = layout.visibleItemsInfo.firstOrNull()
                ?: return@derivedStateOf false
            if (!listState.canScrollBackward) return@derivedStateOf true
            firstVisible.index == 0 && firstVisible.offset >= layout.viewportStartOffset - AUTO_SCROLL_TOLERANCE_PX
        }
    }

    // 恢复跟随的唯一被动入口：真实滚动手势（userScrollGesture）结束、手指与惯性都停下后防抖判定一次。
    // 内容自动收缩、markdown 重排版或展开动画造成的 isAtBottom 瞬时不触发这里。
    LaunchedEffect(pointerDown, userScrollGesture, nestedFling, listState.isScrollInProgress) {
        if (!pointerDown && userScrollGesture && !nestedFling && !listState.isScrollInProgress) {
            delay(150)
            if (!pointerDown && userScrollGesture && !nestedFling && !listState.isScrollInProgress) {
                followBottom = isAtBottom
                userScrollGesture = false
            }
        }
    }

    // 用户开始拖拽：停止跟随。恢复跟随统一由上面的真实手势收尾入口处理，避免内容自动变化误触发。
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                userScrollGesture = true
                followBottom = false
            }
        }
    }

    // 贴底定位（发送消息、切换会话）：直接滚到锚点——scrollToItem 的目标 offset 使
    // 最后一项底部恰好停在悬浮层上方（contentPadding 预留 reserve，滚到该位置即列表
    // 可滚的最底部，无需依赖动画与逐步对齐）。
    val snapToBottom: suspend () -> Unit = {
        val lastIndex = listState.layoutInfo.totalItemsCount - 1
        if (lastIndex >= 0) {
            // 滚到列表可滚最底部：scrollToItem 的 offset 会被 clamp 到 maxScroll，
            // 最后一项底部恰好停在 contentPadding 底部（= 悬浮层上沿预留），无需手算项高度。
            listState.scrollToItem(lastIndex, Int.MAX_VALUE)
        }
    }

    // 底部预留变化（键盘弹起/收起、悬浮层顶高）后补一次贴底校准：预留更新前已在底部的会话，
    // 预留稳定后消息要回到输入框上方，避免抬起的输入框盖住最后一条消息（issue #347，#290 残留场景）。
    LaunchedEffect(inputBarReservePx) {
        if (followBottom && !userScrollGesture) {
            snapToBottom()
        }
    }

    // 锚点式常驻校准循环：锚点 = 最后内容底部恰好停在悬浮层（输入框）上沿。
    // scrollToItem(最后一项, Int.MAX_VALUE) 会被 LazyColumn clamp 到可滚的最底部
    // （contentPadding 底部预留 reserve 保证），即最后一项底部停在悬浮层上沿，
    // 数学上任何时刻都成立——消息足够时，最后一条消息永不落入输入框之下，
    // 且不依赖“最后可见项 == 最后一项”的高度假设（高度跳变时也不会算错目标）。
    // 每帧检查最后可见项：最后内容被增长推下（底部超安全区）或有内容被推出视口下方
    // （最后可见项不是最后一项，即跟丢）时，滚回锚点；md 异步解析的高度跳变也会在
    // 下一帧被检测到，不存在信号与渲染错位。
    // 只向下校准：内容变矮（流式结束、折叠）时保持当前位置，避免「往回滚」与拉锯。
    // reserve 经 State 传递：下面这个 lambda 只创建一次，直接捕获局部 Int 会一直用首帧的兜底值。
    val reservePxState = rememberUpdatedState(inputBarReservePx)
    val busyState = rememberUpdatedState(isBusy)
    val calibrateToAnchor: suspend () -> Unit = remember(listState) {
        {
            // 无向下滚动空间（内容不满屏或已滚到锚点）：最后内容必然在安全区上方，无需校准。
            if (followBottom && !userScrollGesture && listState.canScrollForward) {
                val layout = listState.layoutInfo
                val lastIndex = layout.totalItemsCount - 1
                if (lastIndex >= 0) {
                    val lastVisible = layout.visibleItemsInfo.lastOrNull()
                    val safeBottom = layout.viewportEndOffset - reservePxState.value
                    // 最后一项被推出视口下方（跟丢）或最后内容底部越过安全区：滚回锚点。
                    // 用户在别处浏览时 followBottom 已为 false，不会走到这里。
                    val lost = lastVisible == null || lastVisible.index < lastIndex
                    val pushedDown = lastVisible != null &&
                        lastVisible.offset + lastVisible.size > safeBottom + AUTO_SCROLL_TOLERANCE_PX
                    if (lost || pushedDown) listState.scrollToItem(lastIndex, Int.MAX_VALUE)
                }
            }
        }
    }

    // 全列表只由这一个协程执行 scrollToItem 校准：此前另有流式长度旁路协程并发调用，
    // MutateMutex 会让后到的 scrollToItem 取消正在执行的对方；这里区分被抢占取消与协程取消。
    LaunchedEffect(listState, messagesReady) {
        if (!messagesReady) return@LaunchedEffect
        suspend fun calibrateSafely() {
            try {
                calibrateToAnchor()
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
            }
        }
        snapshotFlow { followBottom && (busyState.value || listState.isScrollInProgress) }
            .collectLatest { active ->
                if (active) {
                    while (true) {
                        withFrameNanos { }
                        calibrateSafely()
                    }
                } else if (followBottom) {
                    // 收工那一刻内容未必已稳定（md 异步解析往往落在后面），再兜一小段再收手。
                    val deadline = System.nanoTime() + CALIBRATE_TAIL_MS * 1_000_000L
                    while (System.nanoTime() < deadline && followBottom) {
                        withFrameNanos { }
                        calibrateSafely()
                    }
                }
            }
    }

    // 键盘几何变化信号旁路（#290）：统一为「拉起与回弹」。
    // - 原本在底部跟随：键盘弹起 / 收起只校准到底部锚点，不改变阅读位置；
    // - 正在翻历史（followBottom=false）：按键盘高度平移视口，键盘弹起内容整体上移、
    //   收起再按同一 delta 回弹，避免输入框直接盖住当前阅读内容，也不强制滚到底。
    // 常驻校准循环只认 busy / 拖拽，idle 时不会启动，所以这里单独监听 ime inset。
    LaunchedEffect(listState, messagesReady) {
        if (!messagesReady) return@LaunchedEffect
        var lastImeBottomPx = imeBottomPx
        snapshotFlow { imeBottomPx }
            .distinctUntilChanged()
            .collect { now ->
                val delta = now - lastImeBottomPx
                lastImeBottomPx = now
                if (delta == 0) return@collect
                if (followBottom && !userScrollGesture) {
                    calibrateToAnchor()
                } else if (!followBottom) {
                    // LazyColumn 正 delta 向列表后方滚，内容整体上移；收起时负 delta 回弹。
                    runCatching { listState.scrollBy(delta.toFloat()) }
                }
            }
    }

    val sendMessage: () -> Unit = send@{
        val text = inputText.trim()
        if (text.isNotEmpty() || pendingAttachments.isNotEmpty()) {
            val attachments = pendingAttachments
            val modelSupportsVision = activeModelMetadata?.supportsVision == true
            val promptAttachments = if (modelSupportsVision) attachments.filterNot { it.isImage } else attachments
            val modelRequest = appendAttachmentsToRequest(context, text, promptAttachments)
            val images = if (modelSupportsVision) attachments.toAgentImages() else emptyList()
            // 统一走队列：AI 忙时入队（等本轮结束后自动发送下一条），空闲时直接发送。
            // 斜杠命令在 ViewModel 内（agent workflow 之前）分流执行，无需在此区分。
            val accepted = viewModel.enqueueAgentRequest(
                request = text,
                modelRequest = modelRequest,
                currentFile = currentFile,
                selectedCode = selectedCode,
                projectRoot = projectRoot,
                inputImages = images,
                inputAttachments = attachments.toAgentAttachments()
            )
            // 工作流不支持附件时 ViewModel 拒绝发送：保留输入框草稿与待发送附件。
            if (!accepted) return@send
            viewModel.clearInputDraft()
            viewModel.clearPendingAttachments()
            followBottom = true
            scope.launch {
                kotlinx.coroutines.delay(0)
                snapToBottom()
            }
            // 走到这说明请求已成功提交到发送流程（enqueue 未抛异常）。此时被优化前的旧草稿
            // 已无恢复意义，清除撤销快照以免撤销按钮常驻。放在 enqueue 之后：若 enqueue 抛异常，
            // 则保留快照，用户仍可撤回优化前草稿（失败路径由 ViewModel 的发送失败事件处理，不走到这里）。
            viewModel.clearUndoOptimize()
        }
    }

    // 高亮消息短暂展示后自动清除（定位跳转后方便确认）：淡入 + 停留 + 淡出合计 1 秒。
    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(MESSAGE_HIGHLIGHT_TOTAL_MS - MESSAGE_HIGHLIGHT_FADE_MS)
            viewModel.clearHighlightedMessage()
        }
    }

    // 切换会话 / 打开搜索命中：优先定位到目标消息，否则贴底并恢复跟随。
    // chatItems 不再作为 key：分页/流式追加会重启此效果并取消尚在执行中的 scrollToItem。
    // 消息内容通过 UpdatedState 读取最新值，仅会话切换、加载就绪、新定位请求或分页上限变化时重启。
    val latestChatItems = rememberUpdatedState(chatItems)
    val latestMessages = rememberUpdatedState(messages)
    val latestHasMore = rememberUpdatedState(messagesState.hasMore)
    val latestPinnedMessages = rememberUpdatedState(pinnedMessages)
    LaunchedEffect(currentSessionId, messagesReady, pendingScroll, messagesState.limit) {
        if (!messagesReady) return@LaunchedEffect
        val pending = pendingScroll
        if (pending != null && pending.first == currentSessionId) {
            val index = findChatMessageIndex(latestChatItems.value, pending.second)
            if (index >= 0) {
                // 等一帧让 LazyColumn 按新会话完成重组，再瞬移到目标消息。
                withFrameNanos { }
                followBottom = false
                try {
                    listState.scrollToItem(index)
                } catch (e: CancellationException) {
                    // 定位协程被新的定位/分页取消时交给新协程；仅当自身被取消才继续抛出。
                    if (!currentCoroutineContext().isActive) throw e
                }
                positionedSession = currentSessionId
                viewModel.consumePendingScroll()
            } else {
                // 已加载的消息里存在却找不到可渲染项：说明它事后被折叠进了过程项，立即提示；
                // 不在已加载列表里则等分页补齐，直到没有更多历史仍找不到时再区分
                // 「超出 1500 条加载上限」和已删除，不静默吞掉粘住标签的点击（#807）。
                val targetId = pending.second
                val inLoadedMessages = latestMessages.value.any { it.id == targetId }
                if (inLoadedMessages) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.chat_pinned_missing_folded),
                        Toast.LENGTH_SHORT
                    ).show()
                    viewModel.consumePendingScroll()
                } else if (!latestHasMore.value) {
                    val hintRes = if (latestPinnedMessages.value.any { it.id == targetId }) {
                        R.string.chat_pinned_missing_limit
                    } else {
                        R.string.chat_pinned_missing_deleted
                    }
                    Toast.makeText(context, context.getString(hintRes), Toast.LENGTH_SHORT).show()
                    viewModel.consumePendingScroll()
                }
            }
            return@LaunchedEffect
        }
        if (positionedSession != currentSessionId) {
            // 等一帧让 LazyColumn 按新会话完成重组，再滚到锚点（maxScroll）。
            withFrameNanos { }
            try {
                snapToBottom()
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
            }
            positionedSession = currentSessionId
            followBottom = true
        }
    }

    // 展开/收起一条 item（工具卡片、工具分组头）之后**不做任何主动滚动**：就地展开、就地收起，
    // 视口一动不动；只暂停贴底跟随（用户滚回底部时由 isAtBottom 监测自动恢复）。
    //
    // 从前这里会按「让 item 底部露出安全区」重定位视口，还带一条「item 完全不可见就 scrollToItem」
    // 的兜底；卡片比一屏高时前者算出的目标被夹到 0，后者干脆把 item 顶到视口顶——两条路径都会让
    // 被点的那一行整条跳到顶部（概率性出现，取决于点的那一刻布局稳定到哪一帧）。这个跳动比
    // 「展开后底部被输入框挡一点」难接受得多，整段重定位逻辑去掉。
    val onToolItemToggled: () -> Unit = { followBottom = false }

    // 顶部快到头时加载更多历史。绝不能把 firstVisibleItemIndex 作为组合期读取的 effect key：
    // fling 中 index 每跨一个 item 就变一次，会让整个 AIChatPanel 大函数随之重组、连带全部可见
    // item 重组，是快速滚动掉帧（进而 fling 补偿跳变、抽搐）的主要放大器。改为在协程内用
    // snapshotFlow 观察 index，组合体完全不读它。
    // 触发信号里带上分页上限：消息按条数分页，一轮长过程折叠后整页补载可能一个可见项都不增加，
    // index 不再变化；只监听 index 会卡在这里，要用户上下晃动才能再触发一页。
    // 上限纳入信号后，每页补载完成都会重新判断，仍在顶部就连续补载。
    val latestMessagesState = rememberUpdatedState(messagesState)
    LaunchedEffect(listState, messagesReady) {
        if (!messagesReady) return@LaunchedEffect
        snapshotFlow {
            val ms = latestMessagesState.value
            Triple(listState.firstVisibleItemIndex <= 3 && ms.hasMore && !ms.isLoadingMore, ms.sessionId, ms.limit)
        }
            .distinctUntilChanged()
            .collect { (shouldLoad, _, _) ->
                if (shouldLoad) viewModel.loadMoreMessages()
            }
    }

    val connectionState = settingsViewModel?.connectionState?.collectAsStateWithLifecycle()?.value
    // 顶栏「SSH: 未连接 / ↑↓」只看当前激活 profile 的真实类型，不再看可能过期的 execution_mode。
    // 内置 Alpine 等本地 rootfs 永远不显示这一行；只有 RemoteSsh 才渲染。
    val activeProfileId = settingsViewModel?.activeProfileId?.collectAsStateWithLifecycle()?.value
    val allProfiles = settingsViewModel?.profiles?.collectAsStateWithLifecycle()?.value.orEmpty()
    // 激活 id 在列表中找不到时按本地内置容器处理，绝不回退到列表第一项：列表首项可能是用户
    // 建的自定义远程 profile，回退过去会让本地模式凭空渲染远程顶栏（#414 回归）。
    val activeProfile = allProfiles.firstOrNull { it.id == activeProfileId }
        ?: ContainerProfile.BUILTIN_ALPINE
    val isRemote = activeProfile.rootfsSource is RootfsSource.RemoteSsh
    // 顶栏「SSH + TokenStats」只在远程 profile 且连接真正建立后显示。远程未连接时由消息区的
    // RemoteConnectingPlaceholder 承担提示，避免空会话/本地模式顶部常驻一条「SSH: 未连接」。
    val showRemoteStatus = isRemote &&
        connectionState == com.aiverse.feature.agent.domain.container.ConnectionState.CONNECTED

    val markdownImageTransformer = remember(viewModel.fileAccess) {
        MarkdownImageTransformer(viewModel.fileAccess)
    }
    val imageViewerState = rememberImageViewerState()
    // 当前会话已加载消息里的图片按消息顺序汇总成画廊（issue #775）：用户与 AI 图片不区分发送方，
    // 缺失文件也保留占位；外部插件附件没有本地源，不纳入。
    val chatImageGallery = remember(messages) { buildChatImageGallery(messages) }
    val viewerDecodeSpec = rememberViewerDecodeSpec()
    val viewerImageContext = LocalContext.current
    val viewerImageLoader = viewerImageContext.appImageLoader
    val chatImageLoad = remember(viewModel.fileAccess, viewerDecodeSpec, viewerImageLoader) {
        chatImageLoader(
            viewerImageContext,
            viewerImageLoader,
            viewModel.fileAccess,
            viewerDecodeSpec.maxEdge,
            viewerDecodeSpec.maxPixels
        )
    }
    // 应用内音视频播放器（issue #91）：取源统一走 FileAccessProvider.copyToLocal，远程 SSH 会先下载。
    val mediaViewerState = rememberMediaViewerState()
    val mediaFileResolve = remember(viewModel.fileAccess) { mediaFileResolver(viewModel.fileAccess) }
    // 应用内 PDF 查看器（issue #176）：取源同走 FileAccessProvider.copyToLocal，远程 SSH 先整份下载。
    val pdfViewerState = rememberPdfViewerState()
    val pdfFileResolve = remember(viewModel.fileAccess) { pdfFileResolver(viewModel.fileAccess) }

    // 文件卡片点击：可预览文档（md / html / txt 等）弹「预览 / 用其他应用打开」；
    // 其余非图片直接系统打开。重取/拷贝需要在 IO 线程跑（远程模式要下载），故由这里注入协程。
    var attachmentSheet by remember { mutableStateOf<AgentAttachment?>(null) }
    val attachmentOpener = remember(viewModel.fileAccess, context) {
        AttachmentOpener { attachment ->
            if (attachment.hasExternalSource) {
                scope.launch {
                    val file = viewModel.loadExternalAttachment(attachment)
                    if (file == null || !viewModel.isExternalAttachmentCurrent(attachment)) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.chat_attachment_load_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        openSentAttachment(
                            context,
                            attachment.copy(localPath = file.absolutePath, containerPath = ""),
                            viewModel.fileAccess
                        )
                    }
                }
            } else {
                when {
                    isChatPreviewableDocument(attachment.fileName, attachment.mimeType) -> attachmentSheet = attachment
                    isPdfFile(attachment.fileName, attachment.mimeType) -> pdfViewerState.show(
                        pdfViewerRequest(attachment.fileName, attachment.containerPath, attachment.localPath)
                    )
                    else -> scope.launch { openSentAttachment(context, attachment, viewModel.fileAccess) }
                }
            }
        }
    }

    // 过程始终按独立列表项组合，追加工具时不切换布局结构。
    @Composable
    fun RenderChatItem(item: ChatRenderItem) {
        val header = item.turnHeader
        val group = item.toolGroup
        when {
            header != null -> {
                TurnCollapseHeader(
                    running = header.running,
                    durationMs = header.endMessageId?.let { taskDurations[it] },
                    expanded = header.expanded,
                    onToggle = {
                        viewModel.setTurnExpanded(header.key, !header.expanded)
                        onToolItemToggled()
                    }
                )
            }
            item.contentType == REASONING_CONTENT_TYPE -> {
                // 助手的思考抽为过程项：展开态交给宿主持久化，划出视口/切页返回仍保持。
                ReasoningBubble(
                    text = item.message.reasoning.orEmpty(),
                    cache = markdownCache,
                    durationMs = reasoningDurations[item.message.id],
                    expandedOverride = reasoningOverrideSnapshot[item.message.id],
                    defaultExpanded = autoExpandReasoning,
                    onExpandedChange = {
                        viewModel.setReasoningExpanded(item.message.id, it)
                        onToolItemToggled()
                    },
                    scrollState = viewModel.reasoningScrollStates.getOrPut(item.message.id) { newReasoningScrollState() },
                )
            }
            group != null -> {
                val runningTools by viewModel.runningTool.collectAsStateWithLifecycle()
                val runningIds = remember(runningTools) { runningTools.mapTo(HashSet()) { it.messageId } }
                ToolCallGroupHeader(
                    count = group.size,
                    running = group.any { it.id in runningIds || it.isToolRunning(null) },
                    expanded = item.groupExpanded,
                    onToggle = {
                        viewModel.setToolExpanded(item.key, !item.groupExpanded)
                        onToolItemToggled()
                    }
                )
            }
            else -> {
                val message = item.message
                // 只有工具行才订阅实时输出流；普通消息项不读取它，流式期间可跳过重组。
                val live = if (message.role == MessageRole.TOOL) {
                    val runningTools by viewModel.runningTool.collectAsStateWithLifecycle()
                    runningTools.firstOrNull { it.messageId == message.id }?.text
                } else {
                    null
                }
                // 定位跳转后的短暂高亮：只动画 alpha，避免从半透明主题色插值到黑色 Transparent
                // 时中间帧发黑，出现「蓝色 → 黑 → 白」的闪黑。
                val highlighted = message.id == highlightedMessageId
                val highlightBase = MaterialTheme.colorScheme.primaryContainer
                val highlightAlpha by animateFloatAsState(
                    targetValue = if (highlighted) {
                        0.30f
                    } else {
                        0f
                    },
                    animationSpec = tween(durationMillis = MESSAGE_HIGHLIGHT_FADE_MS),
                    label = "message-highlight"
                )
                // 用 Column 让回复正文与错误气泡上下顺序排列（Box 会层叠导致错误卡片压住正文，issue #86），高亮背景保留。
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(highlightBase.copy(alpha = highlightAlpha), RoundedCornerShape(Radius.md))
                ) {
                CompositionLocalProvider(LocalTtsController provides viewModel.ttsController) {
                AgentMessageItem(
                    message = message,
                    showActions = message.id in actionableMessageIds,
                    speakable = message.id in speakableMessageIds,
                    liveOutput = live,
                    markdownCache = markdownCache,
                    contentSlice = item.slice,
                    isChunkHeader = item.isChunkHeader,
                    isChunkFooter = item.isChunkFooter,
                    // 该消息仍在生成中（AI 思考/流式）：隐藏朗读按钮，回答完毕才显示。
                    messageInProgress = isBusy && message.id == messages.lastOrNull()?.id,
                    // 整轮回复仍在进行中（turnInProgress）：整轮期间隐藏所有朗读按钮，待整轮结束才显示。
                    turnBusy = turnInProgress,
                    reasoningVisible = item.reasoningVisible,
                    contentPadding = if (item.groupMember) ToolGroupMemberPadding else PaddingValues(0.dp),
                    onRewindClick = { viewModel.openRewindMenu(it) },
                    onMoreClick = { messageForMenu = it },
                    toolExpandedOverride = toolGroupOverrideSnapshot[message.id],
                    onToolExpandedChange = { isExpanded -> viewModel.setToolExpanded(message.id, isExpanded) },
                    onToolToggle = onToolItemToggled,
                    reasoningExpandedOverride = reasoningOverrideSnapshot[message.id],
                    reasoningDefaultExpanded = autoExpandReasoning,
                    onReasoningExpandedChange = {
                        viewModel.setReasoningExpanded(message.id, it)
                        onToolItemToggled()
                    },
                    reasoningDurationMs = reasoningDurations[message.id],
                    turnUsage = turnUsages[message.id],
                    turnSpeed = if (showTurnSpeedStats) turnSpeeds[message.id] else null
                )
                // Issue #55/#237：失败错误落在对应消息下方（仅分块末块渲染一次），随消息流滚动；
                // #237 起该 messageId 也可能是「触发失败的用户消息」id（见 AgentUIState.Error.messageId）。
                if (item.isChunkFooter) {
                    messageErrors[message.id]?.let { errorText ->
                        ErrorBubble(
                            message = errorText,
                            onDismiss = { viewModel.dismissMessageError(message.id) }
                        )
                    }
                }
                }
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalMarkdownImageTransformer provides markdownImageTransformer,
        LocalImageViewer provides imageViewerState,
        LocalChatImageGallery provides chatImageGallery,
        LocalMediaViewer provides mediaViewerState,
        LocalChatFileAccess provides viewModel.fileAccess,
        LocalAttachmentOpener provides attachmentOpener,
        LocalSubAgentCardHost provides SubAgentCardHost(
            states = subAgentCards,
            onOpen = { id -> viewModel.selectSession(id) },
            onStop = { id -> viewModel.stopAgentSession(id) }
        )
    ) {
        Scaffold(
        // 背景图启用时容器透明，让下层 ChatBackground（背景图+蒙版）透出（issue #75）；
        // 未启用时保持实色背景，与无背景图时的既有视觉一致。防透字由内容层顶/底渐隐负责（issue #269）。
        containerColor = if (chatBackgroundEnabled) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.background
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Box(
            modifier = modifier
                .fillMaxSize()
        ) {
        // 大屏正文列限宽居中：铺满整个平板宽度会让一行文字过长、气泡横跨全屏，读起来很累。
        // 窄窗下 readableContentMaxWidth() 返回 Dp.Unspecified，widthIn 不产生任何约束。
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = readableContentMaxWidth())
                .fillMaxSize()
        ) {
            val t = LocalUIDensityTokens.current
            // 内容层：消息列表延伸到屏幕底部，输入框悬浮其上，滚动时卡片可滑入输入框后面
            // 顶/底渐隐（issue #269）：用一个离屏层 + BlendMode.DstIn 同时擦除内容本身的顶部与底部，
            // 替代原先「顶栏渐变 scrim + 输入框颜色蒙版」两套铺色逻辑。顶栏与输入框是本 Column 的
            // 兄弟节点、在其之后绘制，不会被擦除。
            // P4：渐变的起止偏移（startY/endY）直接烘焙进 brush，draw 阶段不再新建 brush、只复用缓存。
            // 注意 startY/endY 是 Brush.verticalGradient 的参数（DrawScope.drawRect 并无此参数），
            // 因此这里在组合期用 LocalDensity 换算像素并缓存；顶栏实测高度 / 输入区留白变化时才重建。
            val density = LocalDensity.current
            // 顶部：屏幕顶端全透明 → 顶栏下沿(+一小段缓冲)恢复不透明，滚进来的内容越靠上越淡；
            // 缓冲用密度 token（标准档 4~8dp 区间）避免硬边，不引入新私有 dp。
            val headerPx = if (headerHeightPx > 0f) headerHeightPx
            else with(density) { chatHeaderBottomReserveDp.toPx() }
            // 渐隐到顶栏下沿 + 缓冲恢复不透明：缓冲值参与密度缩放，边界随顶栏实测高度变化重建。
            val topEndPx = with(density) { headerPx + t.sm.toPx() }
            val topFadeBrush = remember(topEndPx) {
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0f),
                    topEndPx to Color.Black.copy(alpha = 1f)
                )
            }
            // P3：按需离屏。全屏 CompositingStrategy.Offscreen 每帧都要一块全屏缓冲，成本高。
            // 滚动中恒启用，保证滚进顶/底带的内容始终被淡出；只有内容同时贴顶且贴底
            //（无滚动空间 / 已滚到两端、没有内容落在渐隐带里）时才跳过离屏。
            // 长对话停在中间时两端都有内容，fadeActive 仍为 true，这是正确行为，不是漏优化。
            val fadeActive = headerHeightPx <= 0f || listState.isScrollInProgress || !isAtTop || !isAtBottom
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { if (fadeActive) compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        if (!fadeActive) return@drawWithContent
                        if (size.height <= 0f) return@drawWithContent
                        // 只画到渐隐带内，减少一次全屏 overdraw。
                        drawRect(
                            brush = topFadeBrush,
                            size = Size(size.width, topEndPx.coerceAtMost(size.height)),
                            blendMode = BlendMode.DstIn
                        )
                        // 底部：擦除方向相反，输入框上沿仍不透明 → 屏幕最底(含导航栏/手势条)全透明，
                        // 滑入输入区的内容被擦除。范围沿用 inputBarReservePx（已含悬浮层实测高度 + 键盘跟随），
                        // 终点画到 size.height，导航栏那条区域落在全透段内，绝不露内容。
                        // P2：小屏 + 键盘弹起 + 顶部横幅（上传/插件更新）同时展开时，inputBarReservePx 可能
                        // 吃掉几乎整列高度。此时既不能留负数起点（渐变区间被拉满），也不能从 0 起画（整列
                        // 被淡到几乎看不见），而是直接放弃底部渐隐：没有可读的正文区，渐隐也守不住任何内容。
                        val bottomTop = size.height - inputBarReservePx.toFloat()
                        if (bottomTop > topEndPx) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    bottomTop to Color.Black.copy(alpha = 1f),
                                    size.height to Color.Black.copy(alpha = 0f)
                                ),
                                topLeft = Offset(0f, bottomTop),
                                size = Size(size.width, size.height - bottomTop),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
                    // 液态玻璃档：把消息内容录进 LayerBackdrop（记录的是未渐隐擦除的原始内容），
                    // 悬浮顶栏据此做真实背景模糊 + 透镜折射，滚动消息从玻璃下穿过。
                    .layerBackdropIf(contentBackdrop, liquidGlassActive())
            ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { contentRootBounds[0] = it.boundsInRoot() }
                    // 点消息区空白处收起光标与输入法（#510）：Compose 不像原生 View 体系那样
                    // 因点击非可聚焦区域自动清焦点，需要手动补。子元素的 clickable 先消费 down，
                    // 消息内按钮、复制与长按选词不受影响。
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                            }
                        )
                    }
            ) {
                if (!messagesReady) {
                    // 远程模式连接未就绪时显示连接状态占位，避免空白或旧工作区记录闪烁
                    if (isRemote && connectionState != null && connectionState != com.aiverse.feature.agent.domain.container.ConnectionState.CONNECTED) {
                        RemoteConnectingPlaceholder(state = connectionState)
                    } else if (showMessagesLoading) {
                        // 本地模式读库偏慢时的占位：以前这里什么都不画，切会话会先闪一下空白。
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (messages.isEmpty()) {
                    WelcomeState(
                        bottomReserve = with(LocalDensity.current) { inputBarReservePx.toDp() },
                        modifier = Modifier.fillMaxSize(),
                        welcomeEntries = welcomeEntries,
                        onNavigateToTerminal = onNavigateToTerminal,
                        onNavigateToGit = onNavigateToGit,
                        onNavigateToBrowser = onNavigateToBrowser,
                        onNavigateToHistory = onNavigateToHistory,
                        onFillPrompt = { prompt ->
                            // 仅当输入框为空时填入提示词（不自动发送）。
                            if (inputText.isBlank()) {
                                viewModel.updateInputDraft(prompt)
                            }
                        },
                        pluginEntries = welcomePluginEntries,
                        pluginLanguageTag = pluginLanguageTag,
                        onOpenPluginPage = openPluginPage,
                        onRunPluginAction = runPluginAction
                    )
                } else {
                    val t = LocalUIDensityTokens.current
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(userScrollConnection)
                            .pointerInput(listState) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    pointerDown = true
                                    try {
                                        do {
                                            val event = awaitPointerEvent(PointerEventPass.Final)
                                        } while (event.changes.any { it.pressed })
                                    } finally {
                                        pointerDown = false
                                    }
                                }
                            },
                        contentPadding = PaddingValues(
                            start = t.lg,
                            end = t.lg,
                            // 顶部预留悬浮顶栏高度（issue #194）：列表延伸到顶栏区域，
                            // 首条消息停在顶栏下方，滚动时内容可从顶栏底下穿过。
                            // 顶栏高度之外只留 8dp 呼吸空间，避免副标题到首条消息留白偏大（issue #343）。
                            top = headerReserveDp + t.sm,
                            bottom = with(LocalDensity.current) { inputBarReservePx.toDp() }
                        )
                    ) {
                        itemsIndexed(chatItems, key = { _, item -> item.key }, contentType = { _, item -> item.contentType }) { _, item ->
                            val messageId = item.message.id
                            Box(
                                modifier = Modifier.onGloballyPositioned { coordinates ->
                                    messageBubbleBounds[messageId] = coordinates.boundsInRoot()
                                }
                            ) {
                                RenderChatItem(item)
                            }
                        }
                        // 无法关联到具体回复的失败（失败发生在任何助手内容产出前，如鉴权/连接失败）：
                        // 渲染在当前会话消息流末尾，同样可折叠/复制/关闭（Issue #55）。
                        // item 恒久挂载、内容用 AnimatedVisibility 增删，避免 totalItemsCount 突变导致视口上跳。
                        val unattachedErrorText = unattachedErrors[currentSessionId]
                        item(key = TRAILING_KEY_ERROR, contentType = "trailingError") {
                            val lastErrorText = rememberLastNonNull(unattachedErrorText)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = unattachedErrorText != null,
                                enter = expandEnter(),
                                exit = expandExit()
                            ) {
                                lastErrorText?.let { text ->
                                    ErrorBubble(
                                        message = text,
                                        onDismiss = {
                                            currentSessionId?.let { viewModel.dismissUnattachedError(it) }
                                        }
                                    )
                                }
                            }
                        }
                        // 阻塞式确认面板内嵌进会话流：权限 / askUserQuestion / 计划审批三类必须等用户确认
                        // 才能继续的面板，渲染在最后一条消息之后、尾巴 item 之前，作为可滚动内容的一部分。
                        // 键盘弹起时列表可滚动，面板不再与输入框争固定高度（旧的底部悬浮层会把按钮压瘪）。
                        // 排序固定为 权限 → 询问 → 计划：权限是工具执行的安全闸门优先级最高，
                        // askUserQuestion 往往是回答后立刻触发的下一道闸门，计划审批发生在整轮计划完成后、最靠后。
                        // item 恒久挂载、内容用 AnimatedVisibility 增删：totalItemsCount 不突增突减，
                        // 不会把 firstVisibleItemIndex 向下 clamp 导致视口上跳（与尾巴 item 同一考虑）。
                        // 非阻塞展示（StatusBanner / UploadingBanner / 待办 / 数据面板）仍留在底部悬浮层，不动。
                        item(key = TRAILING_KEY_PERMISSION, contentType = "blockingPanel") {
                            val permissionForPanel = rememberLastNonNull(pendingPermission)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = pendingPermission != null,
                                enter = expandEnter(),
                                exit = expandExit()
                            ) {
                                permissionForPanel?.let { request ->
                                    ToolPermissionPanel(
                                        request = request,
                                        onChoice = { choice -> viewModel.resolveToolPermission(request.id, choice) },
                                        sessionTitle = pendingPermissionSessionTitle,
                                        forceCollapse = dashboardCollapseActive,
                                        isScrolling = listState.isScrollInProgress
                                    )
                                }
                            }
                        }
                        item(key = TRAILING_KEY_QUESTION, contentType = "blockingPanel") {
                            // pendingQuestion 已由 ViewModel 按 currentSessionId 过滤（当前会话队首问题）。
                            // 显示内容按 question.id 去重（[rememberLastNonNullKeyed]），
                            // 避免 resolve 后的退出动画期间快速写入下一道问题时复用旧内容反复弹。
                            val questionForPanel = rememberLastNonNullKeyed(
                                key = pendingQuestion?.id,
                                value = pendingQuestion
                            )
                            androidx.compose.animation.AnimatedVisibility(
                                visible = pendingQuestion != null,
                                enter = expandEnter(),
                                exit = expandExit()
                            ) {
                                questionForPanel?.let { question ->
                                    val draft = viewModel.userQuestionDrafts[question.id] ?: UserQuestionDraft()
                                    AskUserQuestionPanel(
                                        question = question,
                                        selectedMap = draft.selected,
                                        customTexts = draft.customTexts,
                                        expanded = draft.expanded,
                                        onSelectionChanged = { index, selected ->
                                            viewModel.setUserQuestionSelection(question.id, index, selected)
                                        },
                                        onCustomTextChanged = { index, text ->
                                            viewModel.setUserQuestionCustomText(question.id, index, text)
                                        },
                                        onExpandedChange = { expanded ->
                                            viewModel.setUserQuestionExpanded(question.id, expanded)
                                        },
                                        onConfirm = { answer ->
                                            // 面板可能在退出动画中仍短暂展示已消费的旧问题：
                                            // 仅当它仍是当前会话队首时才回传答案，防止误答下一道或他会话的问题。
                                            if (pendingQuestion?.id == question.id) {
                                                viewModel.resolveUserQuestion(question.id, answer)
                                            }
                                        },
                                        // 「补充」：未选预设选项，稍后补充——保持 SUPPLEMENT 语义
                                        onSkip = {
                                            if (pendingQuestion?.id == question.id) {
                                                viewModel.resolveUserQuestion(
                                                    question.id,
                                                    UserQuestionAnswer(emptyList(), QuestionResolution.SUPPLEMENT)
                                                )
                                            }
                                        },
                                        // 「忽略」：直接结束本次提问，工具以「被忽略」语义结束
                                        onIgnore = {
                                            if (pendingQuestion?.id == question.id) {
                                                viewModel.resolveUserQuestion(
                                                    question.id,
                                                    UserQuestionAnswer(emptyList(), QuestionResolution.IGNORED)
                                                )
                                            }
                                        },
                                        sessionTitle = pendingQuestionSessionTitle,
                                        forceCollapse = dashboardCollapseActive
                                    )
                                }
                            }
                        }
                        item(key = TRAILING_KEY_PICKER, contentType = "blockingPanel") {
                            val pickerForPanel = rememberLastNonNull(pendingPicker)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = pendingPicker != null,
                                enter = expandEnter(),
                                exit = expandExit()
                            ) {
                                pickerForPanel?.let { picker ->
                                    AskPickerPanel(
                                        request = picker,
                                        onConfirm = { selected ->
                                            if (pendingPicker?.id == picker.id) {
                                                viewModel.resolvePicker(
                                                    picker.id,
                                                    PickerAnswer(selected = selected)
                                                )
                                            }
                                        },
                                        onCancel = {
                                            if (pendingPicker?.id == picker.id) {
                                                viewModel.resolvePicker(
                                                    picker.id,
                                                    PickerAnswer(canceled = true)
                                                )
                                            }
                                        },
                                        forceCollapse = dashboardCollapseActive
                                    )
                                }
                            }
                        }
                        item(key = TRAILING_KEY_PLAN, contentType = "blockingPanel") {
                            val planApprovalSessionTitle by viewModel.pendingPlanApprovalSessionTitle
                                .collectAsStateWithLifecycle()
                            val planForPanel = rememberLastNonNull(planApproval)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = planApproval != null,
                                enter = expandEnter(),
                                exit = expandExit()
                            ) {
                                planForPanel?.let { state ->
                                    PlanApprovalPanel(
                                        state = state,
                                        onApprove = { viewModel.approvePlanAndBuild(state.id) },
                                        onRefine = { viewModel.refinePlan(state.id) },
                                        forceCollapse = dashboardCollapseActive,
                                        sessionTitle = planApprovalSessionTitle
                                    )
                                }
                            }
                        }
                        // 忙碌状态指示器：在没有正文/思考流式输出、未在压缩、未被权限弹窗或询问挂起时展示。
                        // 工具正在执行或模型正在准备工具时，文案会由 thinkingLabel 动态呈现为对应场景（如「正在读取文件」）；
                        // 既无流式又无具体工具时兜底显示「正在思考」。
                        val showToolPreparation = shouldShowToolPreparation(
                            preparingTool = preparingTool,
                            isBusy = isBusy,
                            isCompacting = isCompacting,
                            awaitingUserInput = pendingPermission != null || pendingQuestion != null,
                        )
                        val showThinking = !showReasoning && !showStreaming && !isCompacting && isBusy && pendingPermission == null && pendingQuestion == null
                        val showRetrying = retryState != null && isBusy && !isCompacting && !showStreaming && !showReasoning
                        val showKeySwitched = keySwitchState != null && isBusy && !isCompacting && !showStreaming && !showReasoning
                        val showQueued = requestQueueState != null && isBusy && !isCompacting && !showStreaming && !showReasoning
                        val tailKind = when {
                            showStreaming -> TailKind.STREAMING
                            isCompacting -> TailKind.COMPACTING
                            showQueued -> TailKind.QUEUED
                            showKeySwitched -> TailKind.KEY_SWITCHED
                            showRetrying -> TailKind.RETRYING
                            showThinking -> TailKind.THINKING
                            else -> TailKind.NONE
                        }
                        // 尾巴 item：思考气泡与状态尾巴合并进同一个永久挂载的 item，二者都不按状态增删。
                        // 思考开始/结束或流式开始/结束若让 totalItemsCount 突增突减，LazyColumn 会把
                        // firstVisibleItemIndex 向下 clamp → 视口上跳（旧症状2根因）。item 数量恒为 1，
                        // anchor 不会被 clamp：showReasoning 时渲染思考气泡（内部自带折叠），否则为空；
                        // tailKind 为 NONE 时尾巴为空 Box（0 高度）。流结束落库后跟随 effect 会把新消息贴底。
                        // key 必须带 tailKind：固定 key + 固定 contentType 时 Compose 会把这一个 item
                        // 当成「没变」而复用旧的测量结果。上下文超限触发自动压缩恢复时，流式思考项的
                        // messageId 会被换新，旧项消失、新项在它位置插入，沿用旧测量会把这条状态提示
                        // 永久卡在列表底部，直到页面重建才恢复。把 tailKind 编进 key/contentType，
                        // 状态一变就重建该节点。
                        item(key = TRAILING_KEY_ACTIVE_PREFIX + tailKind, contentType = "tail:$tailKind") {
                            Column {
                                if (showReasoning) {
                                    // 流式实时：默认收起，折叠行跟着正在写的那一行滚动；点开看全文
                                    val reasoningLive = reasoningTiming != null && reasoningTiming?.second == null &&
                                        !showStreaming && preparingTool == null
                                    ReasoningBubble(
                                        text = typewriterReasoningText.value,
                                        cache = markdownCache,
                                        showTimer = reasoningLive,
                                        durationMs = reasoningTiming?.let { (start, end) -> end?.minus(start) },
                                        timerStartMs = reasoningTiming?.first,
                                        preRendered = true,
                                        sessionKey = currentSessionId,
                                        live = reasoningLive,
                                        expandedOverride = currentSessionId?.let {
                                            reasoningOverrideSnapshot[viewModel.streamingReasoningKey(it)]
                                        },
                                        defaultExpanded = autoExpandReasoning,
                                        onExpandedChange = { expanded ->
                                            currentSessionId?.let {
                                                viewModel.setReasoningExpanded(viewModel.streamingReasoningKey(it), expanded)
                                            }
                                            onToolItemToggled()
                                        },
                                        scrollState = currentSessionId?.let { sid ->
                                            viewModel.reasoningScrollStates.getOrPut(viewModel.streamingReasoningKey(sid)) { newReasoningScrollState() }
                                        } ?: newReasoningScrollState(),
                                        streamingCacheKey = lastStreamingAssistant?.messageId?.let { "$it:reasoning" },
                                    )
                                }
                                when (tailKind) {
                                    TailKind.THINKING -> ThinkingBubble(label = thinkingLabel.value)
                                    TailKind.QUEUED -> ThinkingBubble(
                                        label = stringResource(R.string.chat_status_request_queued, requestQueueState?.requestsAhead ?: 1)
                                    )
                                    TailKind.STREAMING -> StreamingBubble(
                                        text = typewriterRenderText.value,
                                        cache = markdownCache,
                                        streamingCacheKey = lastStreamingAssistant?.messageId?.let { "$it:content" },
                                    )
                                    TailKind.COMPACTING -> CompactionProgressBubble()
                                    TailKind.RETRYING -> {
                                        val rs = retryState
                                        if (rs != null) RetryingBubble(rs.attempt, rs.maxRetries, rs.error) else Box(Modifier)
                                    }
                                    TailKind.KEY_SWITCHED -> {
                                        val ks = keySwitchState
                                        if (ks != null) KeySwitchedBubble(ks.newIndex, ks.total) else Box(Modifier)
                                    }
                                    TailKind.NONE -> Box(Modifier)
                                }
                                // 工具参数仍在生成时，保留的思考或正文不能遮掉进度反馈。
                                if (showToolPreparation && (tailKind == TailKind.NONE || tailKind == TailKind.STREAMING)) {
                                    ThinkingBubble(label = thinkingLabel.value)
                                }
                            }
                        }
                    }
                    // 消息导航按钮：列表侧边一列跳转按钮（最上方 / 上一条 / 下一条 / 最下方），
                    // 位置与列表同层居中，滚动时才出现，开关在偏好设置里。
                    // 跳转前必须退出贴底跟随：跟随中的常驻校准循环会在下一帧把视口拉回锚点
                    // （最后一条消息底部），表现为「跳到顶部/上一条后自己弹回底部」。
                    // 「上一条 / 下一条」只停在对话正文上：你发的消息和结论回复。整轮折叠头、思考块、
                    // 工具卡片与分组都不是落脚点，即使某一轮处于展开状态也会被略过。结论回复与朗读按钮
                    // 同一口径（见 resultMessageIds）；超长回复拆成多块时停在首块。
                    val isMessageAnchor = remember(chatItems, resultMessageIds) {
                        { item: ChatRenderItem ->
                            if (item.turnHeader != null || item.toolGroup != null || item.groupMember ||
                                item.contentType == REASONING_CONTENT_TYPE
                            ) {
                                false
                            } else {
                                val m = item.message
                                !m.isBackgroundNotification && !m.isCompactionMarker && !m.isContextSummary &&
                                    !m.isCompactionFailure && m.resultCard == null &&
                                    when (m.role) {
                                        MessageRole.USER -> true
                                        MessageRole.ASSISTANT -> item.isChunkHeader && m.id in resultMessageIds
                                        else -> false
                                    }
                            }
                        }
                    }
                    ChatMessageJumper(
                        enabled = showMessageJumper,
                        bottomContentPadding = with(LocalDensity.current) { inputBarReservePx.toDp() },
                        state = listState,
                        items = chatItems,
                        isAnchor = isMessageAnchor,
                        onJumpStart = { followBottom = false },
                        onJumpToBottom = { followBottom = true }
                    )
                    // 左缘粘住标签栏（#807）：悬浮在列表之上，不占正文布局宽度。
                    if (pinsEnabled && pinnedMessages.isNotEmpty()) {
                        PinnedMessageRail(
                            pins = pinnedMessages,
                            visibleMessageIds = visiblePinnedMessageIds,
                            bottomContentPadding = with(LocalDensity.current) { inputBarReservePx.toDp() },
                            onPinClick = { pin ->
                                val sid = currentSessionId
                                if (sid != null) {
                                    followBottom = false
                                    viewModel.locateMessage(sid, pin.id)
                                }
                            },
                            onPinLongPress = { pin ->
                                viewModel.setMessagePinned(pin.id, false) { success ->
                                    if (success) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.chat_pin_unpinned),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                    // 粘住瞬间的小标签飞行动效（#807）：从气泡操作行飞到左缘标签位，约 200ms。
                    PinnedFlyOverlay(
                        state = pinFly,
                        onFinished = { pinFly = null },
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }
            }
            } // 内容层结束

            // 悬浮顶栏（issue #194）：不再占用 Scaffold topBar 槽位，改为叠加在消息列表上方，
            // 列表顶部 contentPadding 已预留其高度，滚动时内容可从顶栏底下穿过（与输入框表现一致）。
            // issue #269：顶栏默认不铺任何颜色，也不再随滚动整体淡出。原先的渐变 scrim 与把整块顶栏
            // 淡到 0.4 的 headerAlpha 会发白发糊、标题跟着变淡，现已全部删除；顶栏标题/图标/胶囊
            // 始终保持原色，滚过的消息改由内容层的顶部渐隐负责淡出（见上方内容层 drawWithContent）。
            // 这里仅保留一个透明容器用于测量顶栏真实高度（headerHeightPx），驱动内容渐隐顶部边界。
            // 可选着色：默认不铺色；仅当插件声明 topBarColor 时铺一层全强度纯色（不渐变、不随滚动淡出），
            // 避免回到 issue #269 的发白蒙版。
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    // 顶栏空白处只消费点击、不消费拖动：避免点击穿透到下层被遮住的消息按钮（#339）；
                    // detectTapGestures 不拦截竖滑，列表仍可在顶栏区域上下滚动（#194 观感不变）。
                    // 点击同时收起光标与输入法，与点消息区空白处一致（#510）。
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                            }
                        )
                    }
                    .onSizeChanged { headerHeightPx = it.height.toFloat() }
                    // 液态玻璃档：顶栏直接采样消息内容层（或回退强色罩），保证标题与模型名清晰可读。
                    .then(
                        if (LocalLiquidGlassStyle.current) {
                            Modifier.liquidGlassTopBar(backdrop = contentBackdrop)
                        } else {
                            Modifier
                        }
                    )
            ) {
            Column(modifier = Modifier.fillMaxWidth()) {
            ChatHeader(
                sessionTitle = sessionTitle,
                modelName = activeProvider?.effectiveModel,
                inputTokens = sessionInputTokens,
                outputTokens = sessionOutputTokens,
                onOpenDrawer = {
                    keyboardController?.hide()
                    onOpenDrawer()
                },
                onNewChat = { viewModel.newSession() },
                onNavigateToTerminal = onNavigateToTerminal,
                onNavigateToGit = onNavigateToGit,
                onNavigateToBrowser = onNavigateToBrowser,
                currentMode = currentMode,
                onToggleMode = { viewModel.setSessionMode(it) },
                connectionState = connectionState?.takeIf { showRemoteStatus },
                showMenuButton = showMenuButton,
                terminalActive = terminalActive,
                gitActive = gitActive,
                browserActive = browserActive,
                sessionId = currentSessionId,
                onRenameSession = { id, title -> viewModel.renameSession(id, title) },
                providerId = activeProvider?.id.orEmpty(),
                providers = providers,
                modelMetadata = modelMetadata,
                onSelectModel = { p, m -> viewModel.setSessionProviderModel(p, m) },
                runModelTest = settingsViewModel?.let { svm -> { p, m -> svm.runModelTest(p, m) } },
                tokenProgress = contextTokenProgress,
                tokenEstimated = contextTokenEstimated,
                contextUsageDetail = contextUsageDetail,
                compactionThresholdPercent = compactionThresholdPercent,
                onCompactContext = { viewModel.compactCurrentSession() },
                onOpenMessageTimeline = { showMessageTimeline = true },
                currentRole = currentRole,
                onOpenRoleSwitcher = { showRoleSwitcher = true },
                workflows = workflows,
                currentWorkflowId = currentWorkflowId,
                onSelectWorkflow = { viewModel.setSessionWorkflow(it) },
                reasoningEffortLabel = reasoningEffortLabel,
                pluginHeaderEntries = headerPluginEntries,
                pluginLanguageTag = pluginLanguageTag,
                onOpenPluginPage = openPluginPage,
                onRunPluginAction = runPluginAction,
                topBarColor = pluginTopBarBackground()
            )
            // 子代理状态行（issue #43）挂在顶栏容器里，而不是内容层顶部：
            // 顶栏自 #194 起悬浮在内容之上，放在内容层会被整条盖住，看起来像被删掉了。
            // 放进顶栏容器后高度参与 headerHeightPx 实测，消息列表的顶部留白会自动排到它下面。
            if (currentSubAgentStates.isNotEmpty()) {
                val subAgentAlpha by animateFloatAsState(
                    targetValue = if (listState.isScrollInProgress) 0.4f else 1f,
                    animationSpec = tween(200),
                    label = "sub-agent-row-alpha"
                )
                SubAgentStatusRow(
                    states = currentSubAgentStates,
                    onOpen = { id -> viewModel.selectSession(id) },
                    onStop = { id -> viewModel.stopAgentSession(id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            top = Spacing.xs,
                            bottom = Spacing.xs
                        )
                        .graphicsLayer { alpha = subAgentAlpha }
                )
            }
            } // 顶栏容器内容 Column 结束
            } // 顶栏透明容器 Box 结束（默认不铺色，仅测量 headerHeightPx；插件声明时才铺色）

            // 悬浮层：错误气泡 / 面板 / 输入框（原先的底部颜色蒙版已删，防透字改由内容层底部渐隐负责）
            val floatingPanelAlpha by animateFloatAsState(
                targetValue = if (listState.isScrollInProgress) 0.4f else 1f,
                animationSpec = tween(200),
                label = "floating-panel-alpha"
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // 实测悬浮层实际高度作为滚动留白，横幅/面板/输入框任何形态都不遮挡最后一条
                    .onGloballyPositioned { if (it.size.height > 0) floatingLayerHeightPx = it.size.height }
            ) {

            // 退场动画期间 uploadingCount 已归零，直接读会淡出一个「正在上传 0 个文件」，
            // 与 StatusBanner 同样用非空记忆值兜住退场。
            val lastUploadingCount = rememberLastNonNull(uploadingCount.takeIf { it > 0 })
            AnimatedVisibility(
                visible = uploadingCount > 0,
                modifier = Modifier.graphicsLayer { alpha = floatingPanelAlpha },
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                lastUploadingCount?.let { UploadingBanner(count = it) }
            }

            // 插件「待升级」提示条：与 UploadingBanner 同在底部非阻塞悬浮层，不遮挡输入框。
            AnimatedVisibility(
                visible = pluginUpdateCount > 0,
                modifier = Modifier.graphicsLayer { alpha = floatingPanelAlpha },
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                PluginUpdateBanner(
                    count = pluginUpdateCount,
                    onOpenPlugins = onOpenPlugins,
                    onDismiss = onDismissPluginUpdate
                )
            }

            // 阻塞式确认面板（权限 / askUserQuestion / 计划审批）已内嵌进上方会话流末尾，
            // 不再挤在输入框上方——键盘弹起时它们可随列表滚动，不再被压缩高度。

            // 「优化输入」/「思考档位收敛」Snackbar：显示在输入框上方，不遮挡消息与输入框。
            SnackbarHost(hostState = optimizeSnackbarHostState)

            // 插件 host.tip 提示条：队首一条，关闭/执行动作后自动露出下一条。
            PluginTipBanner()

            ChatInputBar(
                value = inputText,
                onValueChange = viewModel::updateInputDraft,
                onSend = sendMessage,
                enterToSend = settingsViewModel?.enterToSend?.collectAsStateWithLifecycle()?.value ?: false,
                onStop = { viewModel.stopAgent() },
                isBusy = turnInProgress,
                workspaceViewModel = workspaceViewModel,
                hasRunningSessions = { viewModel.hasRunningSessionsInCurrentWorkspace() },
                onSwitchWorkspaceConfirmed = { viewModel.stopAllAndCloseTerminal() },
                activeProvider = activeProvider,
                providers = providers,
                modelMetadata = modelMetadata,
                onSelectModel = { p, m ->
                    viewModel.setSessionProviderModel(p, m)
                },
                currentMode = currentMode,
                onToggleMode = { viewModel.setSessionMode(it) },
                currentCustomMode = currentCustomMode,
                customModes = customModes,
                onToggleCustomMode = { viewModel.setSessionCustomMode(it) },
                onRefreshCustomModes = { viewModel.refreshCustomModes() },
                currentGoal = currentGoal,
                onSetGoalPaused = { viewModel.setGoalPaused(it) },
                onClearGoal = { viewModel.clearGoal() },
                reasoningEffort = reasoningEffort,
                onReasoningEffortChange = { viewModel.setSessionReasoningEffort(it) },
                serviceTier = serviceTier,
                onServiceTierChange = { viewModel.setSessionServiceTier(it) },
                showServiceTier = activeProvider?.type == ProviderType.OPENAI ||
                    activeProvider?.type == ProviderType.CHATGPT_SUBSCRIPTION,
                pendingAttachments = pendingAttachments,
                onRemoveAttachment = viewModel::removePendingAttachment,
                canUploadFiles = canUploadFiles,
                canUploadImages = canUploadImages,
                onUploadFile = { filePicker.launch(arrayOf("*/*")) },
                onUploadApp = { showAppUploadSheet = true },
                onUploadImage = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onTakePhoto = ::takePhoto,
                onUploadCanvas = { showSketchCanvas = true },
                onPasteLargeText = { handlePastedLargeText(it) },
                slashCommands = slashCommands,
                fileMentionState = fileMentionState,
                onFileMentionOpen = viewModel::requestFileMention,
                onFileMentionDismiss = viewModel::dismissFileMention,
                matchFileMentions = viewModel::matchFileMentions,
                isStoppingPreviousRun = isCancelling,
                queuedRequests = queuedRequests,
                onRemoveQueued = { viewModel.removeQueuedRequest(it) },
                onMoveQueued = { from, to -> viewModel.moveQueuedRequest(from, to) },
                onEditQueued = { queuedEditing = it },
                onInterjectQueued = { viewModel.interjectQueuedRequest(it) },
                dashboardState = currentDashboardState,
                todoItems = currentTodoItems,
                sessionId = currentSessionId.orEmpty(),
                onTodoExpandedChange = { todoExpanded = it },
                forceCollapseDashboard = pendingPermission != null || pendingQuestion != null || planApproval != null,
                imeVisible = imeVisible,
                onDashboardExpandedChange = { dashboardExpanded = it },
                onRefreshDashboard = {
                    activeProvider?.let {
                        val context = buildDashboardContext(refreshReason = "manual")
                        settingsViewModel?.refreshProviderDashboard(it, context = context, force = true)
                    }
                },
                onRefreshDashboardByButton = {
                    activeProvider?.let {
                        val context = buildDashboardContext(refreshReason = "button")
                        settingsViewModel?.refreshProviderDashboard(it, context = context, force = true)
                    }
                },
                pluginDashboardItems = pluginDashboards,
                pluginLanguageTag = pluginLanguageTag,
                onRefreshPluginDashboard = { key ->
                    pluginDashboardsViewModel.refresh(
                        DashboardRefreshReason.MANUAL,
                        buildDashboardContext(refreshReason = "manual"),
                        only = key
                    )
                },
                onRefreshPluginDashboardByButton = { key ->
                    pluginDashboardsViewModel.refresh(
                        DashboardRefreshReason.BUTTON,
                        buildDashboardContext(refreshReason = "button"),
                        only = key
                    )
                },
                onPluginDashboardSubmit = { key, actionId, formValues ->
                    pluginDashboardsViewModel.submit(key, actionId, formValues)
                },
                toolbarPluginEntries = toolbarPluginEntries,
                onPluginEntry = runPluginAction,
                isScrolling = listState.isScrollInProgress,
                forceOpenModelSheet = onboardingStep == OnboardingStep.SIMULATE_CHOOSE_MODEL,
                modelSheetOpenSignal = modelSheetSignal,
                thinkingSheetOpenSignal = thinkingSheetSignal,
                folderSheetOpenSignal = folderSheetSignal,
                draftInsertSignal = draftInsertSignal,
                draftInsertText = draftInsertText,
                onDraftInsertConsumed = { viewModel.consumeDraftInsert() },
                onSelectModelInOnboarding = onSelectModelInOnboarding,
                onModelSheetDismiss = onDismissModelSheetInOnboarding,
                onOpenProviders = onOpenProviders,
                onOpenSearchProviders = onOpenSearchProviders,
                onOpenMcp = onOpenMcp,
                onOptimizeInput = { viewModel.optimizeInput() },
                onCancelOptimize = { viewModel.cancelOptimize() },
                isOptimizing = isOptimizing,
                canUndoOptimize = viewModel.canUndoOptimize.collectAsStateWithLifecycle().value,
                onUndoOptimize = { viewModel.undoOptimize() },
                onOpenOptimizeModelSettings = onOpenOptimizeModelSettings,
                onOpenInEditor = onOpenInEditor,
                // 粘贴剪贴板图片（issue #432）：长按菜单是用户主动操作，取不到图要提示；
                // 剪贴板监听是自动触发，非图片时静默，不干扰默认文本粘贴。
                onPasteImageFromMenu = { handleClipboardImagePaste(fromMenu = true) },
                onClipboardImageChanged = { handleClipboardImagePaste(fromMenu = false) },
                // 主页模型弹层的「测试」按钮：直接复用设置页的连通性测试链路，状态由弹层自己持有。
                onRunModelTest = settingsViewModel?.let { svm -> { p, m -> svm.runModelTest(p, m) } },
                inputBarPrefs = inputBarPrefs,
                onToggleWebSearch = { viewModel.toggleWebSearch() },
                webSearchEnabled = webSearchEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .onboardingTarget(OnboardingStep.SEND_MESSAGE)
            )
            } // 悬浮层结束

            // 「上传应用」弹层：列出已安装应用，选中后导出为附件（与文件/图片附件同链路）。
            if (showAppUploadSheet) {
                AppUploadSheet(
                    repository = viewModel.installedAppRepository,
                    onDismiss = { showAppUploadSheet = false },
                    onExport = { app ->
                        showAppUploadSheet = false
                        handleExportApp(app)
                    }
                )
            }

            // 手绘画布：确认后导出 PNG 落附件目录，进当前会话附件预览（#325）。
            if (showSketchCanvas) {
                SketchCanvasDialog(
                    onDismiss = { showSketchCanvas = false },
                    onConfirm = { bitmap ->
                        showSketchCanvas = false
                        if (rejectAttachmentIfWorkflowUnsupported()) {
                            return@SketchCanvasDialog
                        }
                        if (projectRoot.isBlank()) {
                            Toast.makeText(context, emptyWorkspaceMessage(context), Toast.LENGTH_SHORT).show()
                            return@SketchCanvasDialog
                        }
                        if (!hasAttachmentSlots(pendingAttachments.size)) {
                            Toast.makeText(context, maxAttachmentMessage(context, MAX_PENDING_ATTACHMENTS), Toast.LENGTH_SHORT).show()
                            return@SketchCanvasDialog
                        }
                        scope.launch {
                            runCatching { saveSketchAttachment(bitmap, viewModel.fileAccess) }
                                .onSuccess {
                                    if (viewModel.addPendingAttachment(it)) {
                                        Toast.makeText(context, uploadSuccessMessage(context, 1), Toast.LENGTH_SHORT).show()
                                    } else {
                                        cleanupPendingAttachment(viewModel.fileAccess, it)
                                        Toast.makeText(context, context.getString(R.string.chat_attachment_workflow_unsupported), Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .onFailure {
                                    Toast.makeText(context, uploadFallbackError(context), Toast.LENGTH_LONG).show()
                                }
                        }
                    }
                )
            }

            // 授权确认面板已内嵌进会话流末尾（见上方 LazyColumn 的 __permission__ item），
            // 不再单独绝对定位悬浮在输入框上方。
            //
            // 「回到底部」老悬浮按钮已移除：消息导航按钮里的「滚到最下方」已覆盖同一用途，
            // 两者同时在场会重复占位。

            targetRewindMessageId?.let { targetId ->
                val targetMsg = messages.find { it.id == targetId }
                RewindOptionsBottomSheet(
                    promptSnippet = targetMsg?.content ?: "",
                    onOptionSelected = { option ->
                        viewModel.executeRewindOption(targetId, option) { text, attachments ->
                            viewModel.updateInputDraft(text)
                            viewModel.setPendingAttachments(attachments.map { it.toPendingAttachment() })
                        }
                    },
                    onDismissRequest = { viewModel.dismissRewindMenu() }
                )
            }

            messageForMenu?.let { message ->
                val clipboard = LocalClipboard.current
                val pinDensity = LocalDensity.current
                val copyScope = rememberCoroutineScope()
                val favoriteViewModel: com.aiverse.feature.agent.presentation.FavoriteViewModel =
                    androidx.hilt.navigation.compose.hiltViewModel()
                MessageActionsBottomSheet(
                    message = message,
                    onDismiss = { messageForMenu = null },
                    onEditClick = { editingMessage = message },
                    onCopyClick = {
                        copyScope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("message", message.content)))
                        }
                    },
                    onFavoriteClick = {
                        favoriteViewModel.add(message.content)
                        Toast.makeText(context, context.getString(R.string.favorites_added), Toast.LENGTH_SHORT).show()
                    },
                    onForkClick = { viewModel.forkFromMessage(message.id) },
                    onDeleteClick = { viewModel.deleteMessage(message.id) },
                    canPin = pinsEnabled && (message.id in pinnableIds || message.isPinned),
                    isPinned = message.isPinned,
                    onPinClick = {
                        if (message.isPinned) {
                            viewModel.setMessagePinned(message.id, false) { success ->
                                if (success) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.chat_pin_unpinned),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        } else {
                            val density = pinDensity
                            val bounds = contentRootBounds[0]
                            val rect = messageBubbleBounds[message.id]
                            val from = if (bounds != null && rect != null) {
                                Offset(
                                    x = (rect.right - bounds.left - with(density) { 26.dp.toPx() })
                                        .coerceAtLeast(with(density) { 12.dp.toPx() }),
                                    y = (rect.bottom - bounds.top - with(density) { 16.dp.toPx() })
                                        .coerceAtLeast(0f)
                                )
                            } else {
                                Offset(
                                    x = (bounds?.width ?: 0f) * 0.75f,
                                    y = (bounds?.height ?: 0f) * 0.5f
                                )
                            }
                            val to = Offset(
                                x = with(density) { 4.dp.toPx() },
                                y = ((bounds?.height ?: 0f) * 0.5f - with(density) { 16.dp.toPx() })
                                    .coerceAtLeast(0f)
                            )
                            val label = pinnedTagLabel(
                                content = message.content,
                                attachments = message.attachments,
                                imageLabel = context.getString(R.string.chat_pinned_image_label),
                                attachmentLabel = context.getString(R.string.chat_pinned_attachment_label),
                                fallbackLabel = context.getString(R.string.chat_pinned_fallback_label)
                            )
                            val color = pinnedTagColor(
                                pinnedMessages.count { it.timestamp <= message.timestamp }
                            )
                            val flyKey = System.nanoTime()
                            viewModel.setMessagePinned(message.id, true) { success ->
                                if (success) {
                                    pinFly = PinnedFlyState(
                                        key = flyKey,
                                        label = label,
                                        color = color,
                                        from = from,
                                        to = to
                                    )
                                } else {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.chat_pin_limit_reached),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    },
                    // 图片操作从图片卡下方搬到「更多」菜单（#304）：与复制 / 重试 / 更多同级。
                    onSaveImage = { attachment ->
                        scope.launch { saveImageAttachment(context, attachment, viewModel.fileAccess) }
                    },
                    onShareImage = { attachment ->
                        scope.launch { shareAttachment(context, attachment, viewModel.fileAccess) }
                    },
                    onInsertImage = { attachment ->
                        // 读盘 + base64 放 IO 线程（远程临时副本可能已失效，
                        // toPendingAttachment 内部会按 containerPath 兜底），完成后写入当前会话待发送列表。
                        scope.launch {
                            val pending = attachment.toPendingAttachment()
                            val added = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                viewModel.addPendingAttachment(pending)
                            }
                            if (!added) {
                                Toast.makeText(context, context.getString(R.string.chat_attachment_workflow_unsupported), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }

            editingMessage?.let { message ->
                EditMessageDialog(
                    initialText = message.content,
                    onDismiss = { editingMessage = null },
                    onConfirm = { newContent ->
                        viewModel.updateMessageContent(message.id, newContent)
                        editingMessage = null
                    }
                )
            }

            queuedEditing?.let { req ->
                EditMessageDialog(
                    initialText = req.request,
                    onDismiss = { queuedEditing = null },
                    onConfirm = { newContent ->
                        viewModel.updateQueuedRequest(req.id, newContent)
                        queuedEditing = null
                    }
                )
            }
        }
        }
    }

        // Dialog 是独立 window、不占父布局尺寸，挂在 Scaffold 之后即可覆盖整屏 ——
        // 平板双栏下不会只盖住聊天列，也不会被 MainActivity 画在最上层的全局背景水印压住。
        if (showMessageTimeline) {
            MessageTimelineSheet(
                messages = timelineMessages,
                onDismiss = { showMessageTimeline = false },
                onSelectMessage = { message ->
                    val sid = currentSessionId
                    showMessageTimeline = false
                    if (sid != null) viewModel.locateMessage(sid, message.id)
                }
            )
        }
        // 角色切换抽屉（issue #110 / #442）：点顶栏或侧栏角色入口打开；切换即写回会话 roleId（切回默认置 null）。
        if (showRoleSwitcher) {
            val sid = currentSessionId
            RoleSheet(
                roles = roleSheetRoles,
                currentSessionRoleId = sessionRoleId,
                workspaces = workspaces,
                onSelectRole = { role ->
                    val boundWorkspace = role.workspaceId?.let { id ->
                        workspaces.firstOrNull { it.name == id }
                    }
                    val currentName = currentWorkspace?.name
                    if (boundWorkspace != null && currentName != null && boundWorkspace.name != currentName) {
                        // 绑定工作区与当前不同：先确认是否与角色一起切工作区（含运行会话停止提示，不叠两层弹窗）。
                        pendingRoleSwitch = PendingRoleSwitch(
                            role = role,
                            boundWorkspaceName = boundWorkspace.name,
                            boundWorkspaceLabel = boundWorkspace.displayLabel,
                            hasRunningSessions = viewModel.hasRunningSessionsInCurrentWorkspace()
                        )
                    } else if (sid != null) {
                        roleSwitcherViewModel.switchSessionRole(
                            sessionId = sid,
                            roleId = if (role.id == Role.DEFAULT_ROLE_ID) null else role.id
                        )
                    }
                    showRoleSwitcher = false
                },
                onManageRoles = {
                    showRoleSwitcher = false
                    onOpenRoles()
                },
                onDismiss = { showRoleSwitcher = false }
            )
        }
        // 角色切换确认（issue #442）：与角色抽屉同层挂载；取消只清状态，选「一起切换」时先停会话再切工作区与角色。
        pendingRoleSwitch?.let { pending ->
            AlertDialog(
                onDismissRequest = { pendingRoleSwitch = null },
                title = { Text(stringResource(R.string.role_switch_confirm_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.role_switch_confirm_bound, pending.boundWorkspaceLabel))
                        if (pending.hasRunningSessions) {
                            Spacer(Modifier.height(Spacing.sm))
                            Text(stringResource(R.string.role_switch_confirm_running))
                        }
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        TextButton(onClick = {
                            val sid = currentSessionId
                            if (pending.hasRunningSessions) {
                                viewModel.stopAllAndCloseTerminal()
                            }
                            workspaceViewModel?.selectWorkspace(pending.boundWorkspaceName)
                            if (sid != null) {
                                roleSwitcherViewModel.switchSessionRole(
                                    sessionId = sid,
                                    roleId = if (pending.role.id == Role.DEFAULT_ROLE_ID) null else pending.role.id
                                )
                            }
                            pendingRoleSwitch = null
                        }) {
                            Text(stringResource(R.string.role_switch_together))
                        }
                        TextButton(onClick = {
                            val sid = currentSessionId
                            if (sid != null) {
                                roleSwitcherViewModel.switchSessionRole(
                                    sessionId = sid,
                                    roleId = if (pending.role.id == Role.DEFAULT_ROLE_ID) null else pending.role.id
                                )
                            }
                            pendingRoleSwitch = null
                        }) {
                            Text(stringResource(R.string.role_switch_only_role))
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRoleSwitch = null }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            )
        }
        attachmentSheet?.let { attachment ->
            AttachmentOpenSheet(
                fileName = attachment.fileName,
                onPreview = { onOpenInEditor(attachment.containerPath.ifBlank { attachment.localPath }) },
                onOpenExternal = {
                    scope.launch { openSentAttachment(context, attachment, viewModel.fileAccess) }
                },
                onDismiss = { attachmentSheet = null }
            )
        }
        // 粘贴图片确认抽屉（issue #432）：与其它抽屉同层挂载，不占 Scaffold 布局尺寸。
        if (showPasteSheet) {
            PasteImageConfirmSheet(
                files = pendingPaste,
                onDismiss = { dismissPasteSheet() },
                onSend = { confirmPasteSheet() },
                onPreview = { uploaded ->
                    imageViewerState.show(uploaded.toPendingAttachment().toViewerRequest())
                }
            )
        }
        ImageViewerHost(state = imageViewerState, load = chatImageLoad, peek = motionAwarePeek(viewModel.fileAccess))
        MediaPlayerHost(state = mediaViewerState, resolve = mediaFileResolve)
        PdfViewerHost(state = pdfViewerState, resolve = pdfFileResolve)
    }
}
