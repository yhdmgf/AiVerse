package com.aiverse.feature.agent.presentation.run

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.aiverse.MainActivity
import com.aiverse.R
import com.aiverse.core.util.FileLogger
import com.aiverse.core.util.toUserMessage
import com.aiverse.feature.agent.data.local.dao.AgentMessageDao
import com.aiverse.feature.agent.data.local.dao.ChatSessionDao
import com.aiverse.feature.agent.domain.checkpoint.CheckpointManager
import com.aiverse.feature.agent.domain.container.LinuxContainerEngine
import com.aiverse.feature.agent.domain.container.BackendExecutionContext
import com.aiverse.feature.agent.domain.container.ExecutionBackendRegistry
import com.aiverse.feature.agent.data.local.dao.RoleDao
import com.aiverse.feature.agent.domain.model.Role
import com.aiverse.feature.agent.domain.model.AgentContext
import com.aiverse.feature.agent.domain.model.AgentFileAttachment
import com.aiverse.feature.agent.domain.model.AgentImage
import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.agent.domain.model.GoalStatus
import com.aiverse.feature.agent.domain.notification.AgentNotificationCenter
import com.aiverse.feature.agent.domain.notification.AgentNotificationFormatter
import com.aiverse.feature.agent.domain.notification.AgentNotificationKind
import com.aiverse.feature.agent.domain.notification.NotificationOutcome
import com.aiverse.feature.agent.domain.notification.PendingNotification
import com.aiverse.feature.agent.domain.subagent.AgentDefinition
import com.aiverse.feature.plugins.runtime.PluginWorkspaceModelRegistry
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionRepository
import com.aiverse.feature.agent.domain.subagent.SubAgentDigest
import com.aiverse.feature.agent.domain.subagent.SubAgentDigester
import com.aiverse.feature.agent.domain.subagent.SubAgentEvent
import com.aiverse.feature.agent.domain.subagent.SubAgentEventBus
import com.aiverse.feature.agent.domain.subagent.SubAgentEventType
import com.aiverse.feature.agent.domain.session.AgentChatRequest
import com.aiverse.feature.agent.domain.session.AgentChatRequestBus
import com.aiverse.feature.agent.domain.session.AgentRunStateStore
import com.aiverse.feature.agent.domain.session.ChatObservationEvents
import com.aiverse.feature.agent.domain.session.MessagePersistenceUseCase
import com.aiverse.feature.agent.domain.session.SessionUseCase
import com.aiverse.feature.agent.domain.tool.ToolPermissionManager
import com.aiverse.feature.agent.domain.permission.PermissionRulesRepository
import com.aiverse.feature.agent.domain.tool.ToolRegistry
import com.aiverse.feature.plugins.data.PluginModeStore
import com.aiverse.feature.agent.domain.tool.mode.PlanApprovalManager
import com.aiverse.feature.agent.domain.tool.question.AskUserQuestionManager
import com.aiverse.feature.agent.domain.workflow.AgentEvent
import com.aiverse.feature.agent.domain.workflow.AgentWorkflow
import com.aiverse.feature.agent.domain.workflow.AgentWorkflowRegistry
import com.aiverse.feature.agent.presentation.AgentAttachment
import com.aiverse.feature.agent.presentation.AgentUIState
import com.aiverse.feature.agent.presentation.BACKGROUND_NOTIFICATION_PREFIX
import com.aiverse.feature.agent.presentation.COMPACTION_FAILURE_TOOL_NAME
import com.aiverse.feature.agent.presentation.KeySwitchState
import com.aiverse.feature.agent.presentation.LlmCallEvent
import com.aiverse.feature.agent.presentation.MessageRole
import com.aiverse.feature.agent.presentation.WorkflowStatus
import com.aiverse.feature.agent.presentation.hasVisibleContent
import com.aiverse.feature.agent.presentation.QueuedRequest
import com.aiverse.feature.agent.presentation.RequestQueueState
import com.aiverse.feature.agent.presentation.RetryState
import com.aiverse.feature.agent.presentation.RunningToolOutput
import com.aiverse.feature.agent.presentation.StreamingAssistantMessage
import com.aiverse.feature.agent.presentation.SubAgentCardState
import com.aiverse.feature.agent.presentation.SubAgentCardStatus
import com.aiverse.feature.agent.presentation.notification.AgentApprovalNotificationManager
import com.aiverse.feature.agent.presentation.notification.AgentApprovalNotificationManager.ApprovalKind
import com.aiverse.feature.agent.presentation.notification.AgentLiveNotificationManager
import com.aiverse.feature.agent.presentation.component.toolRunningLabelRes
import com.aiverse.feature.settings.data.repository.AgentSoundSettingsRepository
import com.aiverse.feature.settings.data.repository.ApprovalNotificationSettingsRepository
import com.aiverse.feature.settings.data.repository.DefaultModelSettingsRepository
import com.aiverse.feature.settings.data.repository.GeneralSettingsRepository
import com.aiverse.feature.settings.data.repository.LiveNotificationSettingsRepository
import com.aiverse.feature.terminal.domain.TabFinishedEvent
import com.aiverse.feature.workspace.data.repository.WorkspaceRepository
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import com.aiverse.feature.terminal.domain.TerminalKeepaliveService
import com.aiverse.feature.terminal.domain.TerminalSessionProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** 一轮思考耗时：UI 内存态，由聊天页收到后写入自己的 map。 */
data class ReasoningDurationEvent(val messageId: String, val durationMs: Long)

/** 单次模型调用的速度采样：在回复底部展示首内容块耗时与平均生成速度，并随消息落库。 */
data class ModelCallTimingEvent(
    val messageId: String,
    val ttfbMs: Long,
    val generationMs: Long,
    val outputTokens: Int
)

/**
 * 进程级 AI 执行器：承载 agent 运行态与执行协程，不随 Activity 重建销毁。
 *
 * 聊天页在 Activity 重建后通过 ViewModel 重新订阅这里的 StateFlow，接上进行中的流式输出与工具进度；
 * 进程被杀时运行态随之丢失（不在本类处理）。
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@Singleton
class AgentRunManager @Inject constructor(
    internal val workflowRegistry: AgentWorkflowRegistry,
    internal val toolRegistry: ToolRegistry,
    internal val agentMessageDao: AgentMessageDao,
    internal val chatSessionDao: ChatSessionDao,
    internal val toolPermissionManager: ToolPermissionManager,
    internal val permissionRulesRepository: PermissionRulesRepository,
    internal val askUserQuestionManager: AskUserQuestionManager,
    internal val containerEngine: LinuxContainerEngine,
    internal val sessionUseCase: SessionUseCase,
    internal val messagePersistenceUseCase: MessagePersistenceUseCase,
    internal val checkpointManager: CheckpointManager,
    internal val defaultModelSettingsRepository: DefaultModelSettingsRepository,
    internal val pluginWorkspaceModelRegistry: PluginWorkspaceModelRegistry,
    internal val agentChatRequestBus: AgentChatRequestBus,
    internal val agentRunStateStore: AgentRunStateStore,
    internal val planApprovalManager: PlanApprovalManager,
    internal val terminalSessionProvider: TerminalSessionProvider,
    internal val agentSoundSettings: AgentSoundSettingsRepository,
    internal val generalSettingsRepository: GeneralSettingsRepository,
    internal val liveNotificationSettings: LiveNotificationSettingsRepository,
    internal val agentLiveNotificationManager: AgentLiveNotificationManager,
    internal val approvalNotificationSettings: ApprovalNotificationSettingsRepository,
    internal val agentApprovalNotificationManager: AgentApprovalNotificationManager,
    internal val subAgentEventBus: SubAgentEventBus,
    internal val agentNotificationCenter: AgentNotificationCenter,
    internal val agentDefinitionRepository: AgentDefinitionRepository,
    internal val pluginModeStore: PluginModeStore,
    internal val roleDao: RoleDao,
    internal val workspaceRepository: WorkspaceRepository,
    internal val backendRegistry: ExecutionBackendRegistry,
    internal val chatObservationEvents: ChatObservationEvents,
    @ApplicationContext internal val context: Context
) {

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    internal val sessionJobs = mutableMapOf<String, Job>()
    /** 因「立即插入给 AI」而被主动取消的流式任务，用于取消收尾时保留已产出的部分回复。 */
    internal val steeringInterruptJobs: MutableSet<Job> = ConcurrentHashMap.newKeySet<Job>()
    internal val chatRequestConsumerId = UUID.randomUUID().toString()
    internal val goalEmptyTurnCounts = ConcurrentHashMap<String, Int>()


    /** 工具调用传入参数（argsPreview）按落库消息 id 暂存。 */
    internal val toolArgsByMsgId = ConcurrentHashMap<String, String>()

    internal val wakeLock by lazy {
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AiVerse:AgentWorkflow")
            .apply { setReferenceCounted(false) }
    }

    /** 保护运行期保活会话登记的锁。 */
    internal val keepaliveHoldLock = Any()

    /** 是否已向终端常驻服务登记本组件的会话。acquire 每轮 run 都会调用，登记必须幂等。 */
    internal var keepaliveSessionHeld = false

    internal var wakeLockRenewJob: Job? = null

    @Volatile
    internal var started = false

    internal val _agentStates = MutableStateFlow<Map<String, AgentUIState>>(emptyMap())
    val agentStates: StateFlow<Map<String, AgentUIState>> = _agentStates.asStateFlow()

    internal val _completedSessions = MutableStateFlow<Set<String>>(emptySet())
    val completedSessions: StateFlow<Set<String>> = _completedSessions.asStateFlow()

    internal val _subAgentCards = MutableStateFlow<Map<String, SubAgentCardState>>(emptyMap())
    val subAgentCards: StateFlow<Map<String, SubAgentCardState>> = _subAgentCards.asStateFlow()

    /** 子会话 id -> 已发出的终态通知数，即该子代理第几次运行；被 send 唤醒续跑后递增。 */
    internal val subAgentRunCounters = ConcurrentHashMap<String, Int>()

    internal val _runningTools = MutableStateFlow<Map<String, Map<String, RunningToolOutput>>>(emptyMap())
    val runningTools: StateFlow<Map<String, Map<String, RunningToolOutput>>> = _runningTools.asStateFlow()

    internal val _preparingTools = MutableStateFlow<Map<String, String>>(emptyMap())
    val preparingTools: StateFlow<Map<String, String>> = _preparingTools.asStateFlow()

    internal val _compactingSessions = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val compactingSessions: StateFlow<Map<String, Boolean>> = _compactingSessions.asStateFlow()
    internal val _compactionFailedSessions = MutableStateFlow<Set<String>>(emptySet())

    internal val _contextUsages = MutableStateFlow<Map<String, AgentEvent.ContextUsage>>(emptyMap())
    val contextUsages: StateFlow<Map<String, AgentEvent.ContextUsage>> = _contextUsages.asStateFlow()

    internal val _llmCallEvents = MutableSharedFlow<LlmCallEvent>(extraBufferCapacity = 16)
    val llmCallEvents: SharedFlow<LlmCallEvent> = _llmCallEvents.asSharedFlow()

    internal val _reasoningDurationEvents = MutableSharedFlow<ReasoningDurationEvent>(extraBufferCapacity = 32)
    val reasoningDurationEvents: SharedFlow<ReasoningDurationEvent> = _reasoningDurationEvents.asSharedFlow()

    internal val _modelCallTimingEvents = MutableSharedFlow<ModelCallTimingEvent>(extraBufferCapacity = 64)
    val modelCallTimingEvents: SharedFlow<ModelCallTimingEvent> = _modelCallTimingEvents.asSharedFlow()

    internal val streamingAssistantStore = StreamingAssistantStore()
    val streamingAssistants: StateFlow<Map<String, StreamingAssistantMessage>> = streamingAssistantStore.messages



    internal val _retryStates = MutableStateFlow<Map<String, RetryState?>>(emptyMap())
    val retryStates: StateFlow<Map<String, RetryState?>> = _retryStates.asStateFlow()

    internal val _requestQueueStates = MutableStateFlow<Map<String, RequestQueueState>>(emptyMap())
    val requestQueueStates: StateFlow<Map<String, RequestQueueState>> = _requestQueueStates.asStateFlow()


    internal val _keySwitchStates = MutableStateFlow<Map<String, KeySwitchState?>>(emptyMap())
    val keySwitchStates: StateFlow<Map<String, KeySwitchState?>> = _keySwitchStates.asStateFlow()

    internal val _queuedRequests = MutableStateFlow<Map<String, List<QueuedRequest>>>(emptyMap())
    val queuedRequests: StateFlow<Map<String, List<QueuedRequest>>> = _queuedRequests.asStateFlow()

    internal val _runningCommandSessions = MutableStateFlow<Set<String>>(emptySet())
    val runningCommandSessions: StateFlow<Set<String>> = _runningCommandSessions.asStateFlow()

    /**
     * 已点「停止」但 job 尚未真正退出的会话。
     *
     * 用户停止时 UI 立刻切到 Idle，准入判定却不能跟着立刻放行：旧 job 的 finally 还在落库，
     * 放行新 run 会重现同会话并发多个 run。这段真空期里进来的请求照常入队，由 [processNextInQueue]
     * 在旧 job 结束时消费，队列面板据此展示「正在停止上一轮」，避免用户误以为消息被丢弃。
     */
    internal val _cancellingSessions = MutableStateFlow<Set<String>>(emptySet())
    val cancellingSessions: StateFlow<Set<String>> = _cancellingSessions.asStateFlow()

    /** UI 请求（切换会话/写草稿/删除会话）：运行器不持有 UI 状态，转发给聊天页处理。 */
    internal val _uiRequests = MutableSharedFlow<AgentChatRequest>(extraBufferCapacity = 32)
    val uiRequests: SharedFlow<AgentChatRequest> = _uiRequests.asSharedFlow()

























































    internal fun TabFinishedEvent.toPendingNotification() = PendingNotification(
        kind = AgentNotificationKind.BACKGROUND_TASK,
        sourceId = tabId,
        title = title,
        outcome = if (exitCode == 0) NotificationOutcome.COMPLETED else NotificationOutcome.FAILED,
        command = command,
        exitCode = exitCode,
        tailOutput = tailOutput
    )








    internal companion object {
        const val TAG = "AgentRunManager"
        const val AGENT_COMPLETE_CHANNEL = "agent_complete"
        const val AGENT_COMPLETE_NOTIFICATION_ID = 100
        const val MAX_SUBAGENT_CARDS = 50
        const val MAX_GOAL_EMPTY_TURNS = 3
        const val KEEPALIVE_TIMEOUT_MS = 60 * 60 * 1000L
        const val WAKE_LOCK_RENEW_MARGIN_MS = 10 * 60 * 1000L
        /** agent 运行期在保活服务里的会话 key，所有运行中的会话共用。 */
        const val KEEPALIVE_SESSION_KEY = "agent"

        /** 点停止后等 job 自行收尾的上限；超过就强制回收，避免会话永久占用、队列卡死。 */
        const val STOP_FORCE_RELEASE_MS = 15_000L
        val TASK_NOTIFICATION_TITLE_REGEX = Regex("<title>([^<]+)</title>")

        /** 服务端指名思考参数的关键词（`effort` 单独出现较宽，与「不被接受」语义合用才成立）。 */
        internal val REASONING_PARAM_KEYWORDS = listOf(
            "reasoning_effort", "reasoning.effort", "thinking_level", "thinkinglevel",
            "thinking_budget", "thinkingbudget", "reasoning", "thinking", "effort"
        )

        /** 「该取值不被接受」语义：覆盖 invalid / unsupported / not supported / unrecognized 等写法。 */
        internal val REJECTION_KEYWORDS = listOf(
            "unsupported", "not supported", "not a valid", "invalid", "unrecognized", "unknown value"
        )
    }
}
