package com.aiverse.feature.agent.presentation

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.OpenableColumns
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aiverse.MainActivity
import com.aiverse.R
import com.aiverse.core.util.FileLogger
import com.aiverse.core.util.GitIgnoreMatcher
import com.aiverse.core.util.toUserMessage
import com.aiverse.core.util.formatCostUsd
import com.aiverse.feature.agent.data.local.dao.AgentMessageDao
import com.aiverse.feature.agent.domain.checkpoint.CheckpointManager
import com.aiverse.feature.agent.data.local.dao.CheckpointDao
import com.aiverse.feature.agent.data.local.dao.ChatSessionDao
import com.aiverse.feature.agent.data.local.dao.LlmCallRecordDao
import com.aiverse.feature.agent.data.local.dao.TodoItemDao
import com.aiverse.feature.scheduler.data.local.dao.ScheduledTaskDao
import com.aiverse.feature.scheduler.data.local.entity.ScheduledTaskEntity
import com.aiverse.feature.scheduler.domain.model.LogStatus
import com.aiverse.feature.scheduler.domain.model.ScheduledTask
import com.aiverse.feature.scheduler.domain.parser.ScheduleParser
import com.aiverse.feature.scheduler.data.repository.ScheduledTaskRepository
import com.aiverse.feature.agent.domain.model.TodoItem
import com.aiverse.feature.agent.data.local.entity.AgentMessageEntity
import com.aiverse.feature.agent.data.local.entity.ChatSessionEntity
import com.aiverse.feature.agent.domain.container.ContainerInitState
import com.aiverse.feature.agent.domain.container.ContainerOsDetector
import com.aiverse.feature.agent.domain.container.LinuxContainerEngine
import com.aiverse.feature.settings.domain.service.ModelCostCalculator
import com.aiverse.feature.settings.domain.repository.AIProviderRepository
import com.aiverse.feature.settings.data.repository.AgentSoundSettingsRepository
import com.aiverse.feature.settings.data.repository.ContainerSettingsRepository
import com.aiverse.feature.settings.data.repository.DefaultModelSettingsRepository
import com.aiverse.feature.settings.data.repository.ExecutionModeHolder
import com.aiverse.feature.settings.data.repository.GeneralSettingsRepository
import com.aiverse.feature.settings.data.repository.KeepaliveSettingsRepository
import com.aiverse.feature.settings.data.repository.LiveNotificationSettingsRepository
import com.aiverse.feature.settings.data.repository.ApprovalNotificationSettingsRepository
import com.aiverse.feature.settings.data.repository.ModelReasoningEffortRepository
import com.aiverse.feature.settings.data.repository.SchedulerToggleRepository
import com.aiverse.feature.settings.data.repository.TtsToggleRepository
import com.aiverse.feature.settings.data.remote.ModelMetadataService
import com.aiverse.feature.agent.domain.model.AgentMessage
import com.aiverse.feature.agent.domain.model.ChatSession
import com.aiverse.feature.agent.domain.model.CONTEXT_COMPACTION_MARKER
import com.aiverse.feature.agent.domain.model.ReasoningEffort
import com.aiverse.feature.agent.domain.model.ServiceTier
import com.aiverse.feature.agent.domain.provider.preferredOnLevel
import com.aiverse.feature.agent.domain.provider.reasoningCapabilityOf
import com.aiverse.feature.agent.domain.provider.reasoningLevelsForUi
import com.aiverse.feature.agent.domain.notification.AgentNotificationCenter
import com.aiverse.feature.agent.domain.notification.AgentNotificationFormatter
import com.aiverse.feature.agent.domain.mcp.McpManager
import com.aiverse.feature.agent.domain.subagent.AgentDefinition
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionRepository
import com.aiverse.feature.agent.domain.subagent.SubAgentEventBus
import com.aiverse.core.watch.FileChangeHub
import com.aiverse.core.watch.asDirtySignal
import com.aiverse.feature.agent.domain.subagent.SubAgentDigester
import com.aiverse.feature.agent.domain.workflow.AgentWorkflow
import com.aiverse.feature.agent.domain.workflow.AgentWorkflowRegistry
import com.aiverse.feature.plugins.runtime.PluginWorkspaceModelRegistry
import com.aiverse.feature.plugins.runtime.PluginChatDisplayService
import com.aiverse.feature.agent.domain.session.ChatObservationEvents
import com.aiverse.feature.terminal.domain.TabFinishedEvent
import com.aiverse.feature.terminal.domain.TerminalKeepaliveService
import com.aiverse.feature.terminal.domain.TerminalSessionManager
import com.aiverse.feature.terminal.domain.TerminalSessionProvider
import com.aiverse.feature.terminal.domain.takeTailLines
import com.aiverse.feature.workspace.data.repository.WorkspaceRepository
import com.aiverse.feature.workspace.domain.FileAccessProvider
import com.aiverse.feature.workspace.domain.RemoteServerPaths
import com.aiverse.feature.workspace.domain.UriPathResolver
import com.aiverse.feature.workspace.domain.WorkspacePathMapper
import com.aiverse.feature.workspace.domain.model.RemoteConnection
import com.aiverse.feature.workspace.domain.model.RemoteProtocol
import com.aiverse.feature.workspace.domain.repository.RemoteRepository
import com.aiverse.feature.agent.domain.tool.PendingToolPermission
import com.aiverse.feature.agent.domain.tool.ToolPermissionManager
import com.aiverse.feature.agent.domain.tool.ToolRegistry
import com.aiverse.feature.agent.domain.tool.mode.PlanApprovalManager
import com.aiverse.feature.agent.domain.tool.question.AskUserQuestionManager
import com.aiverse.feature.agent.domain.tool.picker.AskPickerManager
import com.aiverse.feature.agent.domain.tool.picker.PendingPicker
import com.aiverse.feature.agent.domain.tool.picker.PickerAnswer
import com.aiverse.feature.agent.domain.session.AgentChatRequestBus
import com.aiverse.feature.agent.domain.session.AgentRunStateStore
import com.aiverse.feature.agent.domain.session.SessionUseCase
import com.aiverse.feature.agent.domain.session.SessionSelectionStore
import com.aiverse.feature.agent.domain.session.MessagePersistenceUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import com.aiverse.feature.backup.domain.BackupManager
import com.aiverse.feature.agent.domain.command.SlashCommand
import com.aiverse.feature.agent.domain.command.ResultRecord
import com.aiverse.feature.agent.domain.command.TaskResultScope
import com.aiverse.feature.agent.domain.command.collectTaskResults
import com.aiverse.feature.agent.domain.command.encodeTaskResultCard
import com.aiverse.feature.agent.domain.command.SlashCommandRegistry
import com.aiverse.feature.agent.domain.command.SlashCommandRegistry.ResolvedCommand
import com.aiverse.feature.agent.domain.command.SlashNavTarget
import com.aiverse.feature.agent.domain.mention.FileMentionRepository
import com.aiverse.feature.agent.domain.mention.FileMentionState
import com.aiverse.feature.agent.domain.skill.Skill
import com.aiverse.feature.agent.presentation.notification.AgentLiveNotificationManager
import com.aiverse.feature.agent.presentation.notification.AgentApprovalNotificationManager
import com.aiverse.feature.agent.presentation.run.AgentRunManager
import com.aiverse.feature.agent.presentation.run.ReasoningDurationEvent

import com.aiverse.feature.agent.presentation.notification.AgentApprovalNotificationManager.ApprovalKind
import com.aiverse.feature.agent.presentation.component.toolRunningLabelRes
import com.aiverse.feature.agent.presentation.component.formatTokenCount
import com.aiverse.feature.plugins.domain.session.PluginMessageBlock
import com.aiverse.feature.plugins.domain.session.PluginSessionAttachment
import com.aiverse.feature.plugins.domain.session.PluginSessionMessage
import com.aiverse.feature.plugins.domain.session.PluginSessionGroup
import com.aiverse.feature.plugins.domain.session.PluginSessionSummary
import com.aiverse.feature.plugins.presentation.PluginSessionUiMapper
import com.aiverse.feature.plugins.runtime.PluginEventBus
import com.aiverse.feature.plugins.runtime.PluginProviderIds
import com.aiverse.feature.plugins.runtime.PluginRemoteRunManager
import com.aiverse.feature.plugins.runtime.PluginSessionEventBus
import com.aiverse.feature.plugins.runtime.PluginSessionRegistry
import com.aiverse.feature.plugins.runtime.PluginSessionSourceService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.nio.file.FileAlreadyExistsException
import java.util.Calendar
import java.util.UUID
import javax.inject.Inject
import android.widget.Toast
import android.os.SystemClock
import androidx.core.content.FileProvider
import com.aiverse.core.tts.TtsController
import com.aiverse.feature.agent.data.local.dao.RoleDao
import com.aiverse.feature.settings.domain.model.AIProviderConfig
import com.aiverse.feature.settings.domain.model.BalanceConfig
import com.aiverse.feature.settings.domain.model.ModelMetadata
import com.aiverse.feature.settings.domain.model.ProviderType
import com.aiverse.feature.settings.domain.model.modelMetadataKey
import com.aiverse.feature.settings.data.repository.AppearanceSettingsRepository
import com.aiverse.feature.settings.data.repository.BalanceSettingsRepository
import com.aiverse.feature.settings.data.remote.BalanceFetcher
import com.aiverse.feature.settings.data.repository.DefaultRoleSettingsRepository
import com.aiverse.feature.settings.data.repository.ExecutionMode
import com.aiverse.feature.settings.data.repository.InputBarPrefs
import com.aiverse.feature.settings.data.repository.InputBarSettingsRepository
import com.aiverse.feature.settings.data.repository.StartupSessionMode
import com.aiverse.feature.agent.domain.model.AgentContext
import com.aiverse.feature.agent.domain.model.AgentImage
import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.agent.domain.model.GoalStatus
import com.aiverse.feature.agent.domain.model.Role
import com.aiverse.feature.agent.domain.notification.AgentNotificationKind
import com.aiverse.feature.agent.domain.notification.NotificationOutcome
import com.aiverse.feature.agent.domain.notification.PendingNotification
import com.aiverse.feature.agent.domain.permission.PermissionChoice
import com.aiverse.feature.agent.domain.permission.ToolPermissionPolicyEngine
import com.aiverse.feature.agent.domain.subagent.SubAgentEvent
import com.aiverse.feature.agent.domain.subagent.SubAgentDigest
import com.aiverse.feature.agent.domain.subagent.SubAgentEventType
import com.aiverse.feature.workspace.domain.FileEntry
import com.aiverse.feature.workspace.domain.isValidFileEntryName
import com.aiverse.feature.agent.domain.workflow.AgentEvent
import com.aiverse.feature.agent.domain.workflow.OptimizeResult
import com.aiverse.feature.agent.domain.mode.CustomMode
import com.aiverse.feature.agent.domain.repository.InstalledAppRepository
import java.io.BufferedOutputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import com.aiverse.feature.agent.domain.tool.mode.PlanApprovalChoice
import com.aiverse.feature.agent.domain.tool.mode.PlanApprovalRequest
import com.aiverse.feature.agent.domain.tool.question.PendingUserQuestion
import com.aiverse.feature.agent.domain.tool.question.UserQuestionAnswer
import com.aiverse.feature.agent.domain.session.AgentChatRequest
import com.aiverse.feature.agent.domain.command.SlashCommandContext
import com.aiverse.feature.agent.presentation.AgentAttachment
import com.aiverse.feature.agent.presentation.component.BalanceCapsuleState
import com.aiverse.feature.agent.presentation.component.PendingUploadAttachment
import com.aiverse.feature.agent.presentation.component.dedupKey
import com.aiverse.feature.agent.presentation.component.RewindOption
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import com.aiverse.feature.agent.presentation.run.acknowledgeRenderedAssistant
import com.aiverse.feature.agent.presentation.run.clearContextUsage
import com.aiverse.feature.agent.presentation.run.clearSessionRuntimeState
import com.aiverse.feature.agent.presentation.run.compactSession
import com.aiverse.feature.agent.presentation.run.enqueueAgentRequest
import com.aiverse.feature.agent.presentation.run.hasActiveSessions
import com.aiverse.feature.agent.presentation.run.interjectQueuedRequest
import com.aiverse.feature.agent.presentation.run.isSessionRunning
import com.aiverse.feature.agent.presentation.run.markCommandStarted
import com.aiverse.feature.agent.presentation.run.moveQueuedRequest
import com.aiverse.feature.agent.presentation.run.notifyParentSubAgentStopped
import com.aiverse.feature.agent.presentation.run.onCommandFinished
import com.aiverse.feature.agent.presentation.run.removeQueuedRequest
import com.aiverse.feature.agent.presentation.run.resetGoalEmptyTurns
import com.aiverse.feature.agent.presentation.run.setSelectedLocalSession
import com.aiverse.feature.plugins.data.PluginModeStore
import com.aiverse.feature.agent.presentation.run.start
import com.aiverse.feature.agent.presentation.run.stopAgentSession
import com.aiverse.feature.agent.presentation.run.stopAllAgents
import com.aiverse.feature.agent.presentation.run.suspendSessionForRewind
import com.aiverse.feature.agent.presentation.run.updateQueuedRequest

/** 插件会话流式增量（仅当前打开会话的 assistant 未完成内容）。 */
internal data class PluginStreaming(
    val sessionId: String,
    val text: String = "",
    val reasoning: String = "",
    val active: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
/** [AIAgentViewModel.userQuestionDrafts] 的单个问题草稿，按 question.id 存放在 ViewModel。 */
data class UserQuestionDraft(
    val selected: Map<Int, List<String>> = emptyMap(),
    val customTexts: Map<Int, String> = emptyMap(),
    val expanded: Boolean = true
)

internal const val DRAFT_PERSIST_DEBOUNCE_MS = 400L

@HiltViewModel
class AIAgentViewModel @Inject constructor(
    internal val agentWorkflow: AgentWorkflow,
    internal val toolRegistry: ToolRegistry,
    internal val agentMessageDao: AgentMessageDao,
    internal val chatSessionDao: ChatSessionDao,
    internal val llmCallRecordDao: LlmCallRecordDao,
    internal val modelCostCalculator: ModelCostCalculator,
    internal val aiProviderRepository: AIProviderRepository,
    internal val defaultModelSettingsRepository: DefaultModelSettingsRepository,
    internal val pluginWorkspaceModelRegistry: PluginWorkspaceModelRegistry,
    internal val defaultRoleSettingsRepository: DefaultRoleSettingsRepository,
    internal val modelReasoningEffortRepository: ModelReasoningEffortRepository,
    internal val modelMetadataService: ModelMetadataService,
    internal val toolPermissionManager: ToolPermissionManager,
    internal val askUserQuestionManager: AskUserQuestionManager,
    internal val askPickerManager: AskPickerManager,
    internal val containerEngine: LinuxContainerEngine,
    internal val sessionUseCase: SessionUseCase,
    internal val sessionSelectionStore: SessionSelectionStore,
    internal val messagePersistenceUseCase: MessagePersistenceUseCase,
    internal val planApprovalManager: PlanApprovalManager,
    internal val terminalSessionManager: TerminalSessionManager,
    internal val terminalSessionProvider: TerminalSessionProvider,
    internal val slashCommandRegistry: SlashCommandRegistry,
    internal val fileMentionRepository: FileMentionRepository,
    internal val checkpointManager: CheckpointManager,
    internal val checkpointDao: CheckpointDao,
    internal val backupManager: BackupManager,
    internal val mcpManager: McpManager,
    internal val agentSoundSettings: AgentSoundSettingsRepository,
    internal val containerSettingsRepository: ContainerSettingsRepository,
    internal val containerOsDetector: ContainerOsDetector,
    internal val generalSettingsRepository: GeneralSettingsRepository,
    internal val pluginChatDisplayService: PluginChatDisplayService,
    internal val chatObservationEvents: ChatObservationEvents,
    internal val workflowRegistry: AgentWorkflowRegistry,
    internal val keepaliveSettings: KeepaliveSettingsRepository,
    internal val liveNotificationSettings: LiveNotificationSettingsRepository,
    internal val agentLiveNotificationManager: AgentLiveNotificationManager,
    internal val approvalNotificationSettings: ApprovalNotificationSettingsRepository,
    internal val agentApprovalNotificationManager: AgentApprovalNotificationManager,
    internal val subAgentEventBus: SubAgentEventBus,
    internal val agentNotificationCenter: AgentNotificationCenter,
    internal val agentDefinitionRepository: AgentDefinitionRepository,
    internal val pluginModeStore: PluginModeStore,
    internal val todoItemDao: TodoItemDao,
    internal val scheduledTaskDao: ScheduledTaskDao,
    internal val scheduledTaskRepository: ScheduledTaskRepository,
    internal val schedulerToggleRepository: SchedulerToggleRepository,
    internal val ttsToggleRepository: TtsToggleRepository,
    val fileAccess: FileAccessProvider,
    internal val fileChangeHub: FileChangeHub,
    internal val executionModeHolder: ExecutionModeHolder,
    internal val agentRunManager: AgentRunManager,
    internal val inputBarSettingsRepository: InputBarSettingsRepository,
    internal val balanceSettingsRepository: BalanceSettingsRepository,
    internal val appearanceSettingsRepository: AppearanceSettingsRepository,
    internal val balanceFetcher: BalanceFetcher,
    val ttsController: TtsController,
    val installedAppRepository: InstalledAppRepository,
    internal val roleDao: RoleDao,
    internal val workspaceRepository: WorkspaceRepository,
    internal val remoteRepository: RemoteRepository,
    internal val syncSettingsRepository: com.aiverse.feature.settings.data.repository.SyncSettingsRepository,
    internal val pluginSessionSourceService: PluginSessionSourceService,
    internal val pluginSessionRegistry: PluginSessionRegistry,
    internal val pluginEventBus: PluginEventBus,
    internal val pluginRemoteRunManager: PluginRemoteRunManager,
    internal val pluginSessionEventBus: PluginSessionEventBus,

    @param:ApplicationContext internal val context: Context
) : ViewModel(), SlashCommandContext {

    /** 未落库的流式文本草稿：会话 id -> 当前文本。 */
    internal val _streamingTexts = MutableStateFlow<Map<String, String?>>(emptyMap())

    internal val streamingAssistantOwner = Any()
    internal val _currentSessionId = MutableStateFlow<String?>(null)
    val currentSessionId: StateFlow<String?> = _currentSessionId.asStateFlow()

    override fun onCleared() {
        flushPendingDraftPersists()
        agentRunManager.setSelectedLocalSession(streamingAssistantOwner, null)
        super.onCleared()
    }

    // ── 插件会话（PluginSessionSourceService）──
    // 插件会话只在内存中展示：消息不写 Room，也不经过本地 AgentRunManager。

    /** 插件会话列表，按 pluginId 分组且保持 registry 的返回顺序（由 service.sessionGroups 推送）。 */
    internal val _pluginSessionGroups = MutableStateFlow<List<PluginSessionGroup>>(emptyList())
    val pluginSessionGroups: StateFlow<List<PluginSessionGroup>> = _pluginSessionGroups.asStateFlow()

    /** 当前打开的插件会话；非空时 [messagesState] / [currentSessionState] 切换到插件数据源。 */
    internal val _activePluginSession = MutableStateFlow<PluginSessionSummary?>(null)
    val activePluginSession: StateFlow<PluginSessionSummary?> = _activePluginSession.asStateFlow()

    /** 插件会话消息快照；仅在插件会话激活时参与 [messagesState]。 */
    internal val _pluginMessagesState = MutableStateFlow(
        ChatMessagesState(sessionId = null, messages = emptyList(), loaded = false)
    )

    /** 插件会话加载/发送错误；通过 [agentState] 复用现有错误横幅展示。 */
    internal val _pluginSessionError = MutableStateFlow<String?>(null)
    val pluginSessionError: StateFlow<String?> = _pluginSessionError.asStateFlow()

    /** 进入插件会话前的本地会话 id，close 时原样恢复（之前为空则恢复为 null）。 */
    internal var localSessionIdBeforePlugin: String? = null

    /** 插件会话更早一页的游标；只存在内存里，不落库。 */
    internal var pluginNextCursor: JsonElement? = null

    /** 当前插件会话已加载的原始消息，用于校验历史附件身份与声明大小。 */
    internal var pluginRawMessages: List<PluginSessionMessage> = emptyList()

    /** 每次打开/切换插件会话递增，旧代际加载出的附件缓存与点击回调全部失效。 */
    internal var pluginSelectionGeneration = 0L

    /** 插件会话当前选中的 provider/model（仅内存，插件会话不对应 Room 行）。 */
    internal val _pluginSessionProviderModel = MutableStateFlow<Pair<String?, String?>>(null to null)

    /** 打开/上拉加载插件消息的协程；切会话时取消，避免迟到结果覆盖新状态。 */
    internal var pluginLoadJob: Job? = null

    /** 插件发送串行化：同一会话连续发送按顺序提交，避免并发刷新互相覆盖消息快照。 */
    internal val pluginSendMutex = Mutex()

    /** 插件会话流式增量（来自插件 plugin.event）；仅当前打开的会话生效。 */
    internal val _pluginStreaming = MutableStateFlow<PluginStreaming?>(null)

    /** 插件通过 host API 主动设置的“正在思考”文案；仅当前插件会话生效。 */
    val pluginThinkingLabel: StateFlow<String?> = combine(
        _activePluginSession,
        pluginSessionRegistry.thinking
    ) { session, labels ->
        session?.let { labels[it.id] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 朗读能力总开关：关闭后隐藏回复朗读按钮并停止自动朗读，已存配置保留。 */
    internal val _ttsEnabled = MutableStateFlow(false)
    val ttsEnabled: StateFlow<Boolean> = _ttsEnabled.asStateFlow()

    /** 当前订阅的插件事件取消器。 */
    internal var pluginEventUnsubscribe: (() -> Unit)? = null
    /** 当前跟随的插件会话 opaque id（用于 unfollow 对账）。 */
    internal var pluginStreamSessionId: String? = null
    /** 当前跟随会话所属的 sourceKey（用于 unfollow）。 */
    internal var pluginStreamSourceKey: String? = null
    internal var pluginGenericEventJob: Job? = null
    internal var pluginSnapshotRevision: Long? = null

    val agentStates: StateFlow<Map<String, AgentUIState>> = agentRunManager.agentStates

    val completedSessions: StateFlow<Set<String>> = agentRunManager.completedSessions

    /** 当前会话是否处于「已点停止、上一轮仍在收尾」的真空期。 */
    val isCancelling: StateFlow<Boolean> = combine(
        _currentSessionId, agentRunManager.cancellingSessions
    ) { id, sessions ->
        id != null && id in sessions
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val subAgentCards: StateFlow<Map<String, SubAgentCardState>> = agentRunManager.subAgentCards

    val agentState: StateFlow<AgentUIState> = combine(
        _activePluginSession,
        _currentSessionId,
        agentRunManager.agentStates,
        _pluginSessionError,
        pluginRemoteRunManager.states
    ) { pluginSession, id, states, pluginError, remoteStates ->
        if (pluginSession != null) {
            val remote = remoteStates[pluginSession.id]
            (pluginError ?: remote?.error)?.let { AgentUIState.Error(it) }
                ?: if (remote?.running == true) AgentUIState.Streaming else AgentUIState.Idle
        } else if (id == null) {
            AgentUIState.Idle
        } else {
            states[id] ?: AgentUIState.Idle
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AgentUIState.Idle)

    internal val _messageLimit = MutableStateFlow<Map<String, Int>>(emptyMap())
    internal val defaultLimit = 30
    /** 分页上限天花板：整页消息会常驻内存，到达上限后不再补载。 */
    internal val maxMessageLimit = 1500
    internal val loadedMessageLimits = mutableMapOf<String, Int>()

    /** 聊天记录搜索：命中条数上限、输入防抖、片段上下文宽度、定位时预留的分页余量。 */
    internal val chatSearchLimit = 50
    internal val chatSearchDebounceMs = 300L
    internal val snippetContext = 40
    internal val messageLimitMargin = 5

    /**
     * 各会话各自的输入草稿，按会话区分持久化到磁盘：进程重启后草稿依然保留。
     * 以前是全局单一一份，在 A 打了半截话切到 B 那半截话会跟着跑过去。
     */
    internal val draftPrefs = context.getSharedPreferences("agent_input_drafts", Context.MODE_PRIVATE)
    internal val _inputDrafts = MutableStateFlow<Map<String, String>>(
        draftPrefs.all.mapNotNull { (k, v) ->
            (v as? String)?.takeIf { it.isNotEmpty() }?.let { k to it }
        }.toMap()
    )
    /** 草稿落盘防抖：逐字输入只合并写一次磁盘，避免每次按键都整段写入 SharedPreferences（issue #710）。 */
    internal val pendingDraftPersists = mutableMapOf<String, String?>()
    internal var draftPersistJob: Job? = null

    val inputDraft: StateFlow<String> = _currentSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf("") else _inputDrafts.map { it[id].orEmpty() }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** 外部请求在输入框光标/选区处插入文本：信号每次递增触发一次插入，输入框执行后回调 [consumeDraftInsert] 消费（#482/#582）。 */
    internal val _draftInsertSignal = MutableStateFlow(0)
    val draftInsertSignal: StateFlow<Int> = _draftInsertSignal.asStateFlow()
    internal val _draftInsertText = MutableStateFlow("")
    val draftInsertText: StateFlow<String> = _draftInsertText.asStateFlow()

    /**
     * 聊天输入框是否挂在屏幕上：只有挂载时才能做光标插入，否则信号会一直躺着，
     * 等用户下次进聊天页才消费——那时候插的可能是另一个会话（#641）。
     */
    @Volatile
    internal var chatInputMounted = false

    /**
     * 工具调用（分组头与单条工具卡片）的手动展开态：key = 分组 key（`toolgroup:<组内首条消息 id>`）
     * 或单条消息 id。
     *
     * 放在 ViewModel 而不是组合里：窄窗下打开设置 / 终端 / Git / 编辑器都是全屏路由，聊天页整棵
     * 组合被 dispose，`remember` 的 map 与按 message.id 的 remember 会一起丢——展开过的工具
     * 一离开视线（滚出屏幕被回收、切页返回）就缩回默认态。这里按 App 进程的内存保留，
     * 会话间互不影响（key 取消息 id，全局唯一），不落盘。
     */
    val toolExpansionOverrides = mutableStateMapOf<String, Boolean>()

    /**
     * askUserQuestion 面板的草稿状态：key = 问题 id。
     *
     * 放在 ViewModel 而不是面板内部：面板是 LazyColumn 末尾的一个 item，向上滚动回看历史时会被
     * 回收，`remember` 里的已选选项、「其他」文本和折叠态会归零。这里按进程内存保留，直到问题被
     * 确认 / 补充 / 忽略。
     */
    val userQuestionDrafts = mutableStateMapOf<String, UserQuestionDraft>()

    /**
     * 整轮任务折叠（外层「执行中 / 已完成」头）的手动展开态：key = `turn:<轮首消息 id>`。
     *
     * 与 [toolExpansionOverrides] 同款：按 App 进程内存保留、不落盘。没记录时按「末轮运行中默认展开、
     * 其余默认收起」推默认值（见 AIChatPanel.buildChatItems 的 activeTurnKey）；一旦用户手动点过，
     * 就以其选择为准，任务完成自动收起也不会覆盖它。
     */
    val turnExpansionOverrides = mutableStateMapOf<String, Boolean>()

    val turnMessageKeys = mutableMapOf<String, MutableMap<String, String>>()

    /**
     * 思考过程展开态的手动选择：key = 助手消息 id。与 [toolExpansionOverrides] 同款（进程内存、不落盘），
     * 使思考卡片划出视口回收、切页返回后仍保持展开/收起。
     */
    val reasoningExpansionOverrides = mutableStateMapOf<String, Boolean>()
    val reasoningScrollStates = mutableMapOf<String, androidx.compose.foundation.lazy.LazyListState>()

    /** 思考过程耗时（毫秒）：key = 助手消息 id。记录流式思考的实际耗时，供落库后的卡片展示一位小数秒数。 */
    val reasoningDurations = mutableStateMapOf<String, Long>()

    /** 单次模型调用的速度采样：key = 助手消息 id。只在内存里，历史消息没有这份数据时 UI 自动隐藏。 */
    val modelCallTimings = mutableStateMapOf<String, com.aiverse.feature.agent.presentation.run.ModelCallTimingEvent>()

    /** 容器初始化实时进度（解压/部署/装包），AI 页底部气泡展示。 */
    val containerInit: StateFlow<ContainerInitState> = containerEngine.initProgress

    internal val _currentWorkspace = MutableStateFlow<String>("")

    /** 从侧边栏点击其他工作区的会话时，切区落地后优先选中的会话（工作区路径 to 会话 id）。 */
    internal var pendingSessionOnWorkspaceSwitch: Pair<String, String>? = null

    val sessions: StateFlow<List<ChatSession>> = _currentWorkspace
        .flatMapLatest { path ->
            if (path.isBlank()) flowOf(emptyList())
            else chatSessionDao.getRootSessionsByWorkspace(path)
                .map { list -> list.map { it.toDomain() } }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val allSessionsFlow = chatSessionDao.getAllSessionsFlow()

    /**
     * 侧边栏按可见工作区分组：每个工作区带自己的根会话，置顶会话排前、其余按更新时间降序。
     * 只列当前执行后端返回且可用的工作区；会话按 workspacePath 归属，切区时仍立即可见。
     */
    val workspaceSessionGroups: StateFlow<List<WorkspaceSessionGroup>> =
        combine(workspaceRepository.workspaces, allSessionsFlow) { workspaces, entities ->
            val sessionsByPath = entities.asSequence()
                .filter { it.parentId == null }
                .map { it.toDomain() }
                .groupBy { it.workspacePath }
            workspaces.filter { it.available }.map { ws ->
                WorkspaceSessionGroup(
                    workspace = ws,
                    sessions = sessionsByPath[ws.path].orEmpty().sortedWith(
                        compareByDescending<ChatSession> { it.isPinned }.thenByDescending { it.updatedAt }
                    )
                )
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * 所有根会话的子代理，按父会话 id 分组，供侧边栏会话行就地展开。
     * 用全量查询而非逐行惰加载：同一张表一次读完，避开每展开一行开一个 Flow 的订阅风暴。
     */
    val subSessionsByParent: StateFlow<Map<String, List<ChatSession>>> =
        combine(workspaceRepository.workspaces, allSessionsFlow) { workspaces, list ->
            val paths = workspaces.filter { it.available }.map { it.path }.toSet()
            list.filter { it.parentId != null && it.workspacePath in paths }
                .groupBy({ it.parentId!! }, { it.toDomain() })
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    // ── 聊天记录全局搜索（限当前工作区）──
    internal val _chatSearchQuery = MutableStateFlow("")
    val chatSearchQuery: StateFlow<String> = _chatSearchQuery.asStateFlow()

    /** 待定位的消息（会话 id to 消息 id）；聊天页滚动到位或确认无法定位后消费清除。 */
    internal val _pendingScrollMessage = MutableStateFlow<Pair<String, String>?>(null)
    val pendingScrollMessage: StateFlow<Pair<String, String>?> = _pendingScrollMessage.asStateFlow()

    /**
     * 搜索状态：工作区与关键词变化时防抖后查询，命中映射为带片段的 UI 模型。
     * 查询走 IO 调度器，避免 LIKE 全表扫描卡住主线程。
     */
    val chatSearchState: StateFlow<ChatSearchState> =
        combine(_currentWorkspace, _chatSearchQuery) { ws, q -> ws to q }
            .debounce(chatSearchDebounceMs)
            .flatMapLatest { (workspace, query) ->
                val keyword = query.trim()
                if (workspace.isBlank() || keyword.isEmpty()) {
                    flowOf(ChatSearchState(query = query))
                } else {
                    flow {
                        emit(ChatSearchState(query = query, loading = true))
                        val hits = withContext(Dispatchers.IO) {
                            agentMessageDao.searchInWorkspace(
                                workspace,
                                escapeLike(keyword),
                                chatSearchLimit
                            ).map { m ->
                                ChatSearchHit(
                                    sessionId = m.sessionId,
                                    sessionTitle = m.sessionTitle,
                                    messageId = m.messageId,
                                    snippet = buildSnippet(m.content, keyword),
                                    timestamp = m.timestamp
                                )
                            }
                        }
                        emit(ChatSearchState(query = query, hits = hits))
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, ChatSearchState())

    /** 文件树「+」添加的本机文件夹记录：宿主真实路径 + 目录选择器 URI。 */
    @Serializable
    internal data class LocalFolderPref(val hostPath: String, val uri: String)

    /** 本机文件夹根的持久化（重启保留）。 */
    internal val localFolderPrefs =
        context.getSharedPreferences("file_tree_local_folders", Context.MODE_PRIVATE)

    /** 文件树「+」添加的本机文件夹根，按添加顺序排在容器根之后。 */
    internal val _localFolders = MutableStateFlow(readLocalFolders())

    /** 在「连接与同步」里勾选显示到文件树的 SSH 服务器根；与执行模式无关。 */
    internal val _remoteFileTreeConnections = MutableStateFlow<List<RemoteConnection>>(emptyList())

    /** 侧边栏「文件」Tab 已展开的目录集合（容器路径）。含工作区根：根也可折叠，默认展开；按工作区持久化。 */
    internal val _expandedPaths = MutableStateFlow(setOf(WorkspacePathMapper.CONTAINER_ROOT))

    /** 文件树展开状态按工作区持久化（重启保留）；key 为工作区路径，值为已展开的容器路径集合。 */
    internal val expansionPrefs = context.getSharedPreferences("file_tree_expansion", Context.MODE_PRIVATE)

    val expandedPaths: StateFlow<Set<String>> = _expandedPaths.asStateFlow()

    /** 正在展开、等待列目录返回的目录路径（远程 SSH 下 listFiles 可能耗时数秒）；UI 在该行显示等待动画。 */
    internal val _expandingPath = MutableStateFlow<String?>(null)
    val expandingPath: StateFlow<String?> = _expandingPath.asStateFlow()

    /** 正在执行写操作（新建/重命名/删除/复制/移动）的条目路径集合；UI 在对应行与工具栏显示等待动画。 */
    internal val _fileOpPaths = MutableStateFlow<Set<String>>(emptySet())
    val fileOpPaths: StateFlow<Set<String>> = _fileOpPaths.asStateFlow()

    /** 当前可见文件树；由 [browseCommands] 串行驱动的增量构建更新，不再随展开/折叠整树重读。 */
    internal val _browseState = MutableStateFlow<FileBrowseState>(FileBrowseState.Loading)

    /** UI 是否有人在看文件树（[browseState] 的订阅生命周期）；为假时停掉全部目录监听。 */
    @Volatile
    internal var browseSubscribed = false

    /**
     * 扁平化的可见文件树。只在侧边栏有订阅时工作：退到后台 5 秒后停掉 inotify 与兜底轮询，
     * 回到前台整树重读一次（后台期间目录可能已被改过）。
     */
    val browseState: StateFlow<FileBrowseState> = _browseState
        .onStart {
            browseSubscribed = true
            browseCommands.trySend(BrowseReload(full = true))
        }
        .onCompletion {
            browseSubscribed = false
            browseCommands.trySend(BrowseReload())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FileBrowseState.Loading)

    /**
     * 文件树目录列表的缓存（容器路径 → 已去重排序的条目）。文件树只在这里读盘/走网络：
     * 展开一个目录只重读它自己，折叠只按缓存重算可见节点，写操作只重读受影响的父目录。
     *
     * 缓存与监听状态只在 [browseCommandLoop] 所在协程里读写；对外方法只投递命令，不直接碰缓存。
     */
    internal val browseListings = HashMap<String, List<FileEntry>>()

    /** 最近一次读取失败的目录 → 原因；成功后移除。行内标红用它，工作区根读不到且没有旧列表时整 tab 报错。 */
    internal val browseDirErrors = HashMap<String, String?>()

    /** 已失效、下次访问要重读的目录；[browseDirtyAll] 为真时整树重读（手动刷新、切工作区）。 */
    internal val browseDirtyDirs = mutableSetOf<String>()
    internal var browseDirtyAll = false

    /** 工作区根 .gitignore 的模式缓存：随工作区根目录一起重读，展开子目录时无需再读。 */
    internal var browseIgnorePatterns: List<String> = emptyList()

    /** 已展开目录 → 变更监听协程；展开集变化时按需增删，不整体重挂。 */
    internal val browseWatchJobs = HashMap<String, Job>()

    /**
     * 文件树作用域：工作区 / 容器 profile / 执行模式。任一变化，目录内容就是另一批文件，
     * 缓存要丢弃重读（展开集按工作区各自持久化）。
     */
    internal data class BrowseScope(val workspace: String, val profileId: String, val mode: ExecutionMode)

    internal var browseScope: BrowseScope? = null

    /** 容器根行的显示信息（名称、系统图标）；与 [browseScopeFlow] 同步更新，供命令协程组装节点。 */
    @Volatile
    internal var browseContainerRoot = FileTreeRoot.Container(label = "", osId = null, remote = false)

    /** 文件树命令：重读 [paths] 或整树（[full]）后重算可见节点；两者皆空时只按缓存重排（折叠）。 */
    internal data class BrowseReload(val paths: Set<String> = emptySet(), val full: Boolean = false)

    internal val browseCommands = Channel<BrowseReload>(Channel.UNLIMITED)

    /** 工作区 / 容器 profile / 执行模式，附带容器根节点的显示信息。 */
    internal val browseScopeFlow: Flow<Pair<BrowseScope, FileTreeRoot.Container>> = combine(
        _currentWorkspace,
        containerSettingsRepository.activeProfileFlow,
        executionModeHolder.mode,
        containerOsDetector.osMap
    ) { workspace, profile, mode, osMap ->
        BrowseScope(workspace, profile.id, mode) to FileTreeRoot.Container(
            label = profile.name,
            osId = osMap[profile.id],
            remote = mode == ExecutionMode.REMOTE_SSH
        )
    }

    // region 文件复制 / 剪切 / 粘贴

    /** 文件浏览剪切板：复制或剪切后暂存源条目，供粘贴到其它目录。 */
    internal val _browseClipboard = MutableStateFlow<BrowseClipboard?>(null)
    val browseClipboard: StateFlow<BrowseClipboard?> = _browseClipboard.asStateFlow()

    /** 粘贴冲突（目标已存在同名项）待用户确认覆盖。持有源路径与目标目录，确认后调 [pasteBrowseEntryOverwrite]。 */
    internal val _pasteConflict = MutableStateFlow<Pair<String, String>?>(null)
    val pasteConflict: StateFlow<Pair<String, String>?> = _pasteConflict.asStateFlow()

    // endregion

    // region 上传（系统选择器 → 当前目录）

    /** 待上传的单个文件：URI 已解析出显示名。 */
    internal data class UploadFile(val uri: Uri, val name: String)

    /** 覆盖确认后要执行的上传动作；与粘贴冲突共用同一个确认弹窗。只在主线程读写。 */
    internal var pendingUploadAction: ((Boolean) -> Unit)? = null

    /**
     * 当前会话完整信息（根会话与子会话通用；null 表示尚未解析出会话）。
     * 插件会话返回一个不落库的合成 ChatSession，仅供顶栏标题等只读展示。
     */
    val currentSessionState: StateFlow<ChatSession?> = combine(
        _currentSessionId,
        _activePluginSession
    ) { id, pluginSession -> id to pluginSession }
        .flatMapLatest { (id, pluginSession) ->
            when {
                pluginSession != null -> flowOf(PluginSessionUiMapper.toChatSession(pluginSession))
                id == null -> flowOf(null)
                else -> chatSessionDao.getByIdFlow(id).map { it?.toDomain() }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * 当前会话的消息状态：插件会话激活时收集内存中的插件消息快照（完全不查 Room）；
     * 否则保持原有 Room/AgentMessageDao 分页流，行为不变。
     */
    val messagesState: StateFlow<ChatMessagesState> = combine(
        _activePluginSession,
        _currentSessionId,
        _messageLimit
    ) { pluginSession, id, limitMap ->
        Triple(pluginSession, id, limitMap[id] ?: defaultLimit)
    }
        .flatMapLatest { (pluginSession, id, limit) ->
            if (pluginSession != null) {
                combine(_pluginMessagesState, _pluginStreaming, pluginRemoteRunManager.states) { state, stream, remoteStates ->
                    val base = state.messages
                    val overlay = if (stream != null && stream.active
                        && stream.sessionId == pluginSession.sessionId
                        && (stream.text.isNotEmpty() || stream.reasoning.isNotEmpty())
                    ) {
                        base + AgentUIMessage(
                            id = "plugin-stream-${pluginSession.id}",
                            role = MessageRole.ASSISTANT,
                            content = stream.text,
                            timestamp = System.currentTimeMillis(),
                            reasoning = stream.reasoning.ifBlank { null }
                        )
                    } else {
                        base
                    }
                    val remote = remoteStates[pluginSession.id]
                    val remoteAssistant = remote?.assistant?.takeIf { it.content.isNotEmpty() || it.reasoning.isNotEmpty() }?.let { current ->
                        AgentUIMessage(
                            id = current.messageId,
                            role = MessageRole.ASSISTANT,
                            content = current.content,
                            timestamp = System.currentTimeMillis(),
                            reasoning = current.reasoning.ifBlank { null }
                        )
                    }
                    val withAssistant = if (remoteAssistant != null) {
                        overlay.filterNot { it.id == remoteAssistant.id } + remoteAssistant
                    } else overlay
                    val settled = remote?.settled.orEmpty()
                    state.copy(
                        messages = com.aiverse.feature.plugins.runtime.mergePersistedWorkflowMessages(
                            withAssistant,
                            settled
                        )
                    )
                }
            } else if (id == null) {
                flowOf(ChatMessagesState(null, emptyList(), loaded = false))
            } else {
                agentMessageDao.getMessagesBySessionPaged(id, limit).map { list ->
                    ChatMessagesState(
                        sessionId = id,
                        messages = list.asSequence()
                            .filterNot {
                                it.role == MessageRole.ASSISTANT.name &&
                                    !it.content.hasVisibleContent() &&
                                    it.reasoning.isNullOrEmpty()
                            }
                            .map { entity -> entity.toUIMessage() }
                            .toList(),
                        loaded = true,
                        hasMore = list.size >= limit && limit < maxMessageLimit,
                        isLoadingMore = false,
                        limit = limit
                    )
                }.flowOn(Dispatchers.Default)
                    .onEach { loadedMessageLimits[id] = limit }
            }
        }.combine(pluginChatDisplayService.displays) { state, displays ->
            if (displays.isEmpty()) state else state.copy(
                messages = state.messages.map { message ->
                    val display = displays[message.id]
                    if (message.role == MessageRole.ASSISTANT && display != null) message.copy(displayContent = display) else message
                }
            )
        }.onEach { state ->
            pluginChatDisplayService.setSession(state.sessionId)
            state.messages.forEach { message ->
                if (message.role == MessageRole.ASSISTANT && message.content.isNotBlank()) {
                    pluginChatDisplayService.request(
                        sessionId = state.sessionId,
                        messageId = message.id,
                        text = message.content,
                        active = state.sessionId != null && state.loaded
                    )
                }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ChatMessagesState(null, emptyList(), loaded = false))

    /**
     * 当前会话粘住消息（#807）：直接查全表的 isPinned 行，不受 [messagesState] 最近 N 条分页限制，
     * 这样刷新/重启后更早的粘住标签仍在，点击时再由 locateMessage 抬高分页上限定位。
     * 插件 / 外部会话不提供粘住，始终为空。
     */
    val pinnedMessages: StateFlow<List<AgentUIMessage>> = combine(
        _activePluginSession,
        _currentSessionId
    ) { pluginSession, id -> pluginSession to id }
        .flatMapLatest { (pluginSession, id) ->
            if (pluginSession != null || id == null) {
                flowOf(emptyList())
            } else {
                agentMessageDao.getPinnedMessagesBySession(id).map { list ->
                    list.sortedBy { it.timestamp }.map { it.toUIMessage() }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val runningTool: StateFlow<List<RunningToolOutput>> = combine(
        _currentSessionId, agentRunManager.runningTools, pluginRemoteRunManager.states
    ) { id, tools, remote ->
        if (id == null) emptyList()
        else remote[id]?.tools?.values?.toList() ?: tools[id]?.values?.toList() ?: emptyList()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val autoExpandReasoning: StateFlow<Boolean> = generalSettingsRepository.autoExpandReasoningFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val preparingTool: StateFlow<String?> = combine(_currentSessionId, agentRunManager.preparingTools) { id, tools ->
        if (id == null) null else tools[id]
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val contextUsages: StateFlow<Map<String, AgentEvent.ContextUsage>> = agentRunManager.contextUsages

    val llmCallEvents: SharedFlow<LlmCallEvent> = agentRunManager.llmCallEvents

    val isCompacting: StateFlow<Boolean> = combine(_currentSessionId, agentRunManager.compactingSessions) { id, compacting ->
        compacting[id] == true
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val streamingAssistant: StateFlow<StreamingAssistantMessage?> = combine(
        _currentSessionId, agentRunManager.streamingAssistants, pluginRemoteRunManager.states
    ) { id, assistants, remote ->
        if (id == null) null else remote[id]?.assistant ?: assistants[id]
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val retryState: StateFlow<RetryState?> = combine(
        _currentSessionId, agentRunManager.retryStates, pluginRemoteRunManager.states
    ) { id, states, remote ->
        if (id == null) null else remote[id]?.retry ?: states[id]
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val requestQueueState: StateFlow<RequestQueueState?> = combine(
        _currentSessionId, agentRunManager.requestQueueStates
    ) { id, states ->
        if (id == null) null else states[id]
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val keySwitchState: StateFlow<KeySwitchState?> = combine(_currentSessionId, agentRunManager.keySwitchStates) { id, states ->
        if (id == null) null else states[id]
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // 多会话并行时按当前会话过滤（与下方 pendingUserQuestion 同款）：只展示属于当前会话的
    // 授权请求，避免 A 会话挂起的弹窗串到 B 会话、在错的面板上批准另一会话的工具权限。
    // 侧边栏「等待授权」指示灯仍走未过滤的 awaitingPermissionSessionIds，全部会话照常点亮。
    val pendingToolPermission: StateFlow<PendingToolPermission?> = combine(
        _currentSessionId,
        toolPermissionManager.pendingRequest
    ) { id, request ->
        request?.takeIf { it.sessionId == id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 当前展示的授权弹窗所属会话标题（多会话并行时供弹窗标注归属）。会话不存在时回退空串。 */
    val pendingToolPermissionSessionTitle: StateFlow<String> = combine(
        toolPermissionManager.pendingRequest,
        sessions,
        subSessionsByParent
    ) { req, roots, subs ->
        val sid = req?.sessionId.orEmpty()
        if (sid.isBlank()) return@combine ""
        val title = roots.firstOrNull { it.id == sid }?.title
            ?: subs.values.asSequence().flatten().firstOrNull { it.id == sid }?.title
        title.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** 当前展示的计划审批面板所属会话标题（多会话并行时供面板标注归属，避免批错会话）。 */
    val pendingPlanApprovalSessionTitle: StateFlow<String> = combine(
        planApprovalManager.pendingApproval,
        sessions,
        subSessionsByParent
    ) { req, roots, subs ->
        val sid = req?.sessionId.orEmpty()
        if (sid.isBlank()) return@combine ""
        val title = roots.firstOrNull { it.id == sid }?.title
            ?: subs.values.asSequence().flatten().firstOrNull { it.id == sid }?.title
        title.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** 正在等待用户授权的会话 id 集合，供侧边栏会话行点亮橙色指示灯。 */
    val awaitingPermissionSessionIds: StateFlow<Set<String>> = toolPermissionManager.awaitingSessionIds

    val pendingUserQuestion: StateFlow<PendingUserQuestion?> = combine(
        _currentSessionId,
        askUserQuestionManager.pendingQuestion
    ) { id, question ->
        question?.takeIf { it.sessionId == id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val queuedRequests: StateFlow<List<QueuedRequest>> = combine(_currentSessionId, agentRunManager.queuedRequests) { id, queues ->
        if (id == null) emptyList() else queues[id] ?: emptyList()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // 计划审批面板同款按当前会话过滤：只展示属于当前会话的审批请求，避免 A 的计划面板
    // 出现在 B 上、在错的面板点「批准并实施」批到另一会话的计划（Issue #218）。
    // 侧边栏指示灯仍走未过滤的 approvalSessionIds，全部待批会话照常点亮。
    val pendingPlanApproval: StateFlow<PlanApprovalRequest?> = combine(
        _currentSessionId,
        planApprovalManager.pendingApproval
    ) { id, approval ->
        approval?.takeIf { it.sessionId == id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 宿主单选选择器：按当前会话过滤（与 pendingUserQuestion 同款）。 */
    val pendingPicker: StateFlow<PendingPicker?> = combine(
        _currentSessionId,
        askPickerManager.pendingPicker
    ) { id, picker ->
        picker?.takeIf { it.sessionId == id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 当前正阻塞等待用户审批的会话 id 集合（工具授权 / 提问 / 选择器 / 计划审批）。 */
    val approvalSessionIds: StateFlow<Set<String>> = combine(
        awaitingPermissionSessionIds,
        askUserQuestionManager.pendingQuestion,
        askPickerManager.pendingPicker,
        planApprovalManager.pendingApproval
    ) { awaiting, question, picker, plan ->
        buildSet {
            addAll(awaiting)
            question?.sessionId?.takeIf { it.isNotBlank() }?.let { add(it) }
            picker?.sessionId?.takeIf { it.isNotBlank() }?.let { add(it) }
            plan?.sessionId?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** 是否有正在运行、可被打断的 agent 任务。 */
    val isRunning: Boolean get() {
        val sid = _currentSessionId.value ?: return false
        return agentRunManager.isSessionRunning(sid)
    }

    internal companion object {
        const val TAG = "AIAgentViewModel"

        /** 文件浏览排序：目录在前，同类按名称不区分大小写。 */
        val BROWSE_ORDER: Comparator<FileEntry> =
            compareByDescending<FileEntry> { it.isDirectory }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }

        /** 写文件会连珠触发多个 inotify 事件，合并后再重读目录。 */
        const val BROWSE_DEBOUNCE_MS = 300L

        /** 插件会话每页消息数（与独立插件会话面板保持一致）。 */
        const val PLUGIN_SESSION_PAGE_SIZE = 50

        /** 外部会话历史附件按块回读的上限与单块大小（与 PluginSessionSourceService 保持一致）。 */
        const val PLUGIN_ATTACHMENT_CHUNK_BYTES = 256 * 1024
        const val MAX_PLUGIN_ATTACHMENT_BYTES = 32L * 1024 * 1024

        /** 发送后首次刷新延迟与轮询间隔/次数：插件 sendMessage 只代表入队。 */
        const val PLUGIN_SEND_REFRESH_DELAY_MS = 700L
        const val PLUGIN_SEND_POLL_INTERVAL_MS = 1_200L
        const val PLUGIN_SEND_REFRESH_ATTEMPTS = 8

        /** PluginSessionPage.status 的运行中取值。 */
        const val PLUGIN_STATUS_RUNNING = "running"

        /** 流式增量草稿的节流间隔：避免每个 delta 都刷新一次 UI。 */
        const val OPTIMIZE_DELTA_THROTTLE_MS = 100L

        /** 会话目标文本长度上限，避免 system 提示词过长。 */
        const val MAX_GOAL_CHARS = 2000

        /** 当前容器在容器内的根路径，对应宿主上的 rootfs 目录（随当前 profile 变化）。 */
        const val CONTAINER_FS_ROOT = "/"

        /** 文件树本机文件夹根的持久化 key 与编解码器。 */
        const val LOCAL_FOLDERS_KEY = "folders"
        val localFolderJson = Json { ignoreUnknownKeys = true }
    }

    /**
     * 当前会话中属于「⚡ 插入排队消息」（Issue #122）的用户消息 id 集合。
     *
     * 内存态、不落盘：仅供 AIChatPanel 在忙碌时跳过这些插入消息来锚定「当前展开轮」，
     * 避免插入消息落库后成为消息列表新轮首、把 activeTurnKey 从 AI 正在跑的轮迁移走，
     * 造成「AI 当前轮被折叠、思考/工具过程消失」的纯视觉假象。
     * 随会话切换清空（见 init 中 [_currentSessionId] 的收集）。
     */
    internal val _interjectedMessageIds = MutableStateFlow<Set<String>>(emptySet())

    val interjectedMessageIds: StateFlow<Set<String>> = _interjectedMessageIds.asStateFlow()

    val currentSessionTodoItems: StateFlow<List<TodoItem>> = _currentSessionId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else todoItemDao.getBySession(id).map { entities -> entities.map { it.toDomain() } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * 消息导航时间线的全量消息源：与聊天列表分页（[messagesState]）解耦，打开浮窗时一次性取全会话消息，
     * 不受「最近 N 条」限制。过滤掉「纯工具调用」的空助手行后转为 UI 模型。
     */
    internal val _timelineMessages = MutableStateFlow<List<AgentUIMessage>>(emptyList())

    val timelineMessages: StateFlow<List<AgentUIMessage>> = _timelineMessages.asStateFlow()

    /** 时间线所属会话 id，用于丢弃打开浮窗后已切走会话的过期查询结果。 */

    /** 时间线所属会话 id，用于丢弃打开浮窗后已切走会话的过期查询结果。 */
    internal val _timelineSession = MutableStateFlow<String?>(null)

    /** 打开消息导航浮窗时加载全量会话消息；会话已切走则丢弃结果。 */

    /**
     * 消息流内的失败错误（Issue #55/#100）：按消息 id 关联（id → 错误文本），id 可以是
     * 「失败那轮最后一条助手回复」的消息 id，或失败发生在助手产出前时「触发失败的用户消息」的 id；
     * UI 在对应消息下方渲染错误气泡并随消息流滚动，取代原先常驻输入框上方的横幅。
     */

    /**
     * 消息流内的失败错误（Issue #55/#100）：按消息 id 关联（id → 错误文本），id 可以是
     * 「失败那轮最后一条助手回复」的消息 id，或失败发生在助手产出前时「触发失败的用户消息」的 id；
     * UI 在对应消息下方渲染错误气泡并随消息流滚动，取代原先常驻输入框上方的横幅。
     */
    internal val _messageErrors = MutableStateFlow<Map<String, String>>(emptyMap())

    val messageErrors: StateFlow<Map<String, String>> = _messageErrors.asStateFlow()

    /**
     * 连用户消息都关联不到的失败（如内部续跑轮失败）的兜底：按会话关联（sessionId → 错误文本），
     * UI 渲染在当前会话消息流末尾（Issue #100：产出前失败优先挂触发它的用户消息下）。
     */

    /**
     * 连用户消息都关联不到的失败（如内部续跑轮失败）的兜底：按会话关联（sessionId → 错误文本），
     * UI 渲染在当前会话消息流末尾（Issue #100：产出前失败优先挂触发它的用户消息下）。
     */
    internal val _unattachedErrors = MutableStateFlow<Map<String, String>>(emptyMap())

    val unattachedErrors: StateFlow<Map<String, String>> = _unattachedErrors.asStateFlow()

    /**
     * 各会话「最后一轮是否正常完成」：只有正常收尾（收到完成标记）才在轮末回复下挂「复制 / 更多」
     * 按钮；主动暂停 / 出错 / 未开始都不挂，避免按钮挂在半截输出上。
     */

    /** 关闭当前会话末尾的未关联错误气泡。 */

    /**
     * 一次已处理的失败记录（去重 + 清理用）。
     * @param messageId 关联到的「触发失败消息」id；null 表示无关联（走会话末尾兜底）。
     * @param message 失败文案。
     */
    internal data class HandledAgentError(val messageId: String?, val message: String)

    internal val handledAgentErrors = mutableMapOf<String, HandledAgentError>()

    /**
     * 收集 AgentRunManager 的会话错误状态（LLM 调用失败、工具批处理异常等），
     * 把错误文本填充到 [unattachedErrors]，供 AIChatPanel 的 ErrorBubble 展示。
     * （B2a 运行器重构后填充点缺失，导致模型调用失败等错误一直不显示。）
     */
    init {
        initializeErrorStateCollectors()
    }

    /**
     * 失败文案：服务端给了类型码（如拒答/上下文超限）时用本地化说明，
     * 并附上服务端的具体理由（如果有）；无类型码时直接展示原错误文本。
     */

    /** 优化输入进行中的 Job；连点先 cancel 再重新 launch，单 Job 防并发。 */
    internal var optimizeJob: Job? = null
    /** 优化输入是否进行中（驱动按钮 loading/停止态）。按会话隔离：A 优化中切到 B，B 不显示转圈。 */
    internal val _optimizingSessionId = MutableStateFlow<String?>(null)

    val isOptimizing: StateFlow<Boolean> = _currentSessionId
        .combine(_optimizingSessionId) { current, optimizing ->
            current != null && current == optimizing
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    /** 优化输入的一次性事件（成功/失败），UI 收集后展示 Snackbar。 */

    /** 优化输入的一次性事件（成功/失败），UI 收集后展示 Snackbar。 */
    internal val _optimizeEvents = MutableSharedFlow<OptimizeEvent>(extraBufferCapacity = 4)

    val optimizeEvents: SharedFlow<OptimizeEvent> = _optimizeEvents.asSharedFlow()

    /** 切换模型后思考档位被自动收敛的一次性事件：UI 收集后提示一次（见 convergeReasoningEffortAfterModelSwitch）。 */
    internal val _reasoningConvergedEvents = MutableSharedFlow<ReasoningEffort>(extraBufferCapacity = 4)

    val reasoningConvergedEvents: SharedFlow<ReasoningEffort> = _reasoningConvergedEvents.asSharedFlow()

    /** 斜杠命令触发的一次性导航事件：UI 收集后调用对应 `onOpen*` 回调。 */
    internal val _navEvents = MutableSharedFlow<SlashNavTarget>(extraBufferCapacity = 4)

    val navEvents: SharedFlow<SlashNavTarget> = _navEvents.asSharedFlow()
    /**
     * 最近一次成功回填前的旧草稿，按会话区分（sessionId → 优化前原文），键为优化发生时的会话。
     * 按会话 key 天然隔离：切换会话无需额外清理（Issue #118 跨会话撤销串扰修复）。
     */

    /**
     * 最近一次成功回填前的旧草稿，按会话区分（sessionId → 优化前原文），键为优化发生时的会话。
     * 按会话 key 天然隔离：切换会话无需额外清理（Issue #118 跨会话撤销串扰修复）。
     */
    internal val _optimizedOriginals = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    /** 当前会话是否存在可撤销的「优化输入」回填：为 true 时输入栏常驻显示撤销小按钮（不再用成功 Snackbar）。 */

    /** 当前会话是否存在可撤销的「优化输入」回填：为 true 时输入栏常驻显示撤销小按钮（不再用成功 Snackbar）。 */
    val canUndoOptimize: StateFlow<Boolean> = _currentSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(false) else _optimizedOriginals.map { it[id]?.isNotEmpty() == true }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * 「优化输入」：把当前输入框草稿交给模型润色后回填（空草稿不发请求，失败保留原文本）。
     * 配置了优化输入专用模型则用之，否则跟随当前聊天模型（见 AgentWorkflow.optimizeInput）。
     */

    /** 取消正在进行的「优化输入」任务（按钮停止态）。 */

    /** 撤销当前会话最近一次「优化输入」回填，恢复被覆盖的旧草稿。 */

    /**
     * 各会话各自的待发送附件，按会话区分存在内存里（与草稿同一作用域）。
     * 以前放在聊天页 composable 的 remember，切到设置页再回来附件就被销毁；现在提到会话级 ViewModel，
     * 切页 / 切会话都在（草稿文字不走，附件也不走）。content uri 落盘从简，暂只保进程内存活期间。
     */
    internal val _pendingAttachments = MutableStateFlow<Map<String, List<PendingUploadAttachment>>>(emptyMap())

    internal val pendingAttachments: StateFlow<List<PendingUploadAttachment>> = _currentSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else _pendingAttachments.map { it[id].orEmpty() }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 整体替换当前会话的待发送附件（rewind 回填用）。 */

    /** 清空当前会话的待发送附件（发送成功后）。 */

    /**
     * 工具调用（分组头与单条工具卡片）的手动展开态：key = 分组 key（`toolgroup:<组内首条消息 id>`）
     * 或单条消息 id。
     *
     * 放在 ViewModel 而不是组合里：窄窗下打开设置 / 终端 / Git / 编辑器都是全屏路由，聊天页整棵
     * 组合被 dispose，`remember` 的 map 与按 message.id 的 remember 会一起丢——展开过的工具
     * 一离开视线（滚出屏幕被回收、切页返回）就缩回默认态。这里按 App 进程的内存保留，
     * 会话间互不影响（key 取消息 id，全局唯一），不落盘。
     */

    val streamingText: StateFlow<String?> = _currentSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(null)
            else _streamingTexts.map { it[id] }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    internal val _reasoningTimings = MutableStateFlow<Map<String, Pair<Long, Long?>>>(emptyMap())

    val reasoningTiming: StateFlow<Pair<Long, Long?>?> = _currentSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(null) else _reasoningTimings.map { it[id] }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    internal val _streamingReasonings = MutableStateFlow<Map<String, String?>>(emptyMap())

    val streamingReasoning: StateFlow<String?> = _currentSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(null)
            else _streamingReasonings.map { it[id] }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 按 sessionId 维护的重试状态；流式恢复或结束后置 null。 */

    /** 待高亮的消息 id（定位成功后短暂高亮，方便确认）；null 表示无高亮。 */
    internal val _highlightedMessageId = MutableStateFlow<String?>(null)

    val highlightedMessageId: StateFlow<String?> = _highlightedMessageId.asStateFlow()

    /** 清除消息高亮（由聊天流在短暂展示后调用）。 */

    /**
     * 定位到指定会话的某条消息：切到该会话，把该会话分页上限抬到足够包含目标消息，登记待定位消息并高亮。
     * 实际滚动由聊天页在消息就绪后完成。
     */

    /**
     * 打开一条搜索命中：定位并高亮对应消息。搜索词与结果保留，重开侧边栏仍停在结果列表。
     */

    /**
     * 当前工作区的根会话（含消息数，按最后更新时间倒序），供历史记录页展示。
     */
    val historySessions: StateFlow<List<HistorySessionItem>> = _currentWorkspace
        .flatMapLatest { path ->
            if (path.isBlank()) flowOf(emptyList())
            else agentMessageDao.getRootSessionsWithCountByWorkspace(path)
                .map { list ->
                    list.map { r ->
                        HistorySessionItem(
                            sessionId = r.sessionId,
                            title = r.title,
                            messageCount = r.messageCount,
                            updatedAt = r.updatedAt
                        )
                    }
                }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 删除当前工作区全部对话（会话与其消息），供历史记录页「删除所有」二次确认后调用。 */

    /** 转义 LIKE 通配符，配合 SQL 里的 ESCAPE '!'（转义字符本身需最先处理）。 */

    /** 文件树同级排序方式（内存态，重启回默认按名称）。 */
    internal val _browseSortMode = MutableStateFlow(BrowseSortMode.NAME)

    val browseSortMode: StateFlow<BrowseSortMode> = _browseSortMode.asStateFlow()

    /** 设置文件树同级排序方式。 */

    /** 文件树展开状态按工作区持久化（重启保留）；key 为工作区路径，值为已展开的容器路径集合。 */

    // region 批量移动 / 分享 / 导入 / 导出

    /** 批量剪切板：多选后复制或剪切多条，供粘贴到目标目录。 */
    internal val _browseBatchCut = MutableStateFlow<Set<String>>(emptySet())

    val browseBatchCut: StateFlow<Set<String>> = _browseBatchCut.asStateFlow()
    /** 批量剪切板类型：true=剪切（移动，粘贴后删源）；false=复制（粘贴不删源）。 */

    /** 批量剪切板类型：true=剪切（移动，粘贴后删源）；false=复制（粘贴不删源）。 */
    internal val _browseBatchCutIsCut = MutableStateFlow(true)

    /** 多选剪切：把 [paths] 存入批量剪切板（类型=移动），清空单条剪切板避免混淆。 */

    /** 多选复制：把 [paths] 存入批量剪切板（类型=复制），清空单条剪切板避免混淆。 */

    /** 把批量剪切板内容粘贴到 [targetDir]；复制不删源，移动粘贴后删源；逐条处理，部分失败不影响其余。 */

    /** 分享条目：单文件直接 FileProvider 授权；多文件/文件夹打包 zip 后分享。 */

    /** 导入：从 SAF Uri 列表读取并写入 [targetDir]。返回导入成功数。 */

    /** 导出：把 [paths] 打包 zip 写入 SAF 目标 [destUri]。 */

    // endregion

    val currentSessionMode: StateFlow<AgentMode> = currentSessionState.map { it?.mode ?: AgentMode.BUILD }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AgentMode.BUILD)

    /** 当前启用的插件自定义模式列表（随插件启停、插件配置页保存刷新）。 */
    val customModes: StateFlow<List<CustomMode>> = pluginModeStore.modes

    /** 当前会话选中的自定义模式；插件停用/卸载或删除模式后为 null，会话自动回退到基础模式。 */
    val currentCustomMode: StateFlow<CustomMode?> = combine(currentSessionState, pluginModeStore.modes) { session, modes ->
        session?.customModeId?.let { key -> modes.firstOrNull { it.key == key } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 主动重读插件数据目录里的 modes.json（配置页保存后菜单打开时调用）。 */
    fun refreshCustomModes() = pluginModeStore.refresh()

    /** 可选 Agent 工作流（内置 + 已启用插件注册的 workflows）。 */
    val workflows: StateFlow<List<com.aiverse.feature.agent.domain.workflow.WorkflowDescriptor>> = workflowRegistry.workflows

    /** 当前会话绑定的工作流 id；null 表示内置工作流。 */
    val currentSessionWorkflowId: StateFlow<String?> = combine(
        currentSessionState,
        _activePluginSession
    ) { session, pluginSession -> pluginSession?.workflowId ?: session?.workflowId }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 当前会话的持续目标（goal）快照；null 表示未设定目标。 */

    /** 当前会话的持续目标（goal）快照；null 表示未设定目标。 */
    val currentSessionGoal: StateFlow<SessionGoalUi?> = currentSessionState
        .map { s ->
            s?.goal?.takeIf { it.isNotBlank() }?.let {
                SessionGoalUi(it, s.goalStatus ?: GoalStatus.ACTIVE, s.goalTurnCount)
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 当前会话的思考强度（默认 MEDIUM）。 */

    /** 当前会话的思考强度（默认 MEDIUM）。 */
    val currentSessionReasoningEffort: StateFlow<ReasoningEffort> =
        currentSessionState.map { it?.reasoningEffort ?: ReasoningEffort.MEDIUM }
            .stateIn(viewModelScope, SharingStarted.Eagerly, ReasoningEffort.MEDIUM)

    /** 当前会话的 OpenAI/Codex 服务档位（默认 STANDARD）。 */
    val currentSessionServiceTier: StateFlow<ServiceTier> =
        currentSessionState.map { it?.serviceTier ?: ServiceTier.STANDARD }
            .stateIn(viewModelScope, SharingStarted.Eagerly, ServiceTier.STANDARD)

    /** 当前会话绑定的 providerId/model（null 表示未绑定，回退全局 active provider）。 */
    val currentSessionProviderModel: StateFlow<Pair<String?, String?>> = combine(
        currentSessionState,
        _activePluginSession,
        _pluginSessionProviderModel
    ) { session, pluginSession, pluginModel ->
        if (pluginSession != null) pluginModel
        else (session?.providerId ?: "") to (session?.model ?: "")
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Pair(null, null))

    /**
     * 当前会话的消息状态：会话切换时自动切换到对应历史，并携带所属会话 id 与 loaded 标志，
     * 使 UI 能区分「切换/冷启动加载中」与「空会话」——避免先闪 Welcome 或上一个会话的消息再突然刷新。
     * 过滤掉「纯工具调用」的空助手行（content 为空、仅用于回放配对，不应显示为气泡）。
     */

    internal val _webSearchEnabled = MutableStateFlow(inputBarSettingsRepository.webSearchEnabled)

    val webSearchEnabled: StateFlow<Boolean> = _webSearchEnabled.asStateFlow()

    /** 各提供商余额状态（providerId -> state），仅供适配余额查询的提供商存在。 */

    /** 各提供商余额状态（providerId -> state），仅供适配余额查询的提供商存在。 */
    internal val _balanceStates = MutableStateFlow<Map<String, BalanceCapsuleState>>(emptyMap())

    val balanceStates: StateFlow<Map<String, BalanceCapsuleState>> = _balanceStates.asStateFlow()

    /** 取某提供商余额状态；不适配（非 deepseek/硅基流动）或当前未开启时仍返回（UI 可显示胶囊）。 */

    /** 切换某提供商「获取余额」开关（胶囊左右滑动）。 */

    /** 刷新某提供商余额（点击胶囊；显示由模型编辑页「余额信息」开关决定，不再受 config.enabled 拦截）。 */

    /** 保存某提供商余额配置（自定义弹窗保存）。 */

    /** 输入框快捷栏可开关项快照（订阅仓库单一真源，设置页改动即时生效）。 */

    /** 输入框快捷栏可开关项快照（订阅仓库单一真源，设置页改动即时生效）。 */
    val inputBarPrefs: StateFlow<InputBarPrefs> = inputBarSettingsRepository.inputBarPrefs

    /** 自动压缩触发阈值（上下文窗口百分比），订阅仓库单一真源，设置页改动即时生效。 */

    /** 自动压缩触发阈值（上下文窗口百分比），订阅仓库单一真源，设置页改动即时生效。 */
    val compactionThresholdPercent: StateFlow<Int> = generalSettingsRepository.compactionThresholdPercentFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 85)

    /** 切换联网搜索工具启用状态（输入框快捷栏开关）。 */

    /** 当前展示的提问面板所属会话标题（多会话并行时供面板标注归属）。会话不存在时回退空串。 */
    val pendingUserQuestionSessionTitle: StateFlow<String> = combine(
        pendingUserQuestion,
        sessions,
        subSessionsByParent
    ) { req, roots, subs ->
        val sid = req?.sessionId.orEmpty()
        if (sid.isBlank()) return@combine ""
        val title = roots.firstOrNull { it.id == sid }?.title
            ?: subs.values.asSequence().flatten().firstOrNull { it.id == sid }?.title
        title.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** 正在等待用户回答问题的会话 id 集合，供侧边栏会话行点亮指示灯。 */
    val awaitingQuestionSessionIds: StateFlow<Set<String>> = askUserQuestionManager.awaitingSessionIds

    init {
        initializeRuntime()
    }

    // region 插件会话（sessionSource + 远程流式）

    /**
     * 输入框附件 → 插件会话附件：只留元信息与一个可读路径。
     * 优先工作区内的 containerPath（远程工作区也能被插件侧 FileAccess 解析），
     * 没有时退回本地缓存文件的绝对路径。
     */
    internal fun List<AgentAttachment>.toPluginSessionAttachments(): List<PluginSessionAttachment> =
        mapNotNull { attachment ->
            val path = attachment.containerPath.ifBlank { attachment.localPath }
            if (path.isBlank()) return@mapNotNull null
            PluginSessionAttachment(
                name = attachment.fileName,
                mimeType = attachment.mimeType,
                sizeBytes = attachment.sizeBytes,
                path = path
            )
        }

    // endregion

    // region 会话管理

    /** 输入框 `@` 文件引用菜单状态。 */
    internal val _fileMentionState = MutableStateFlow<FileMentionState>(FileMentionState.Idle)
    val fileMentionState: StateFlow<FileMentionState> = _fileMentionState.asStateFlow()

    internal var fileMentionJob: Job? = null

    /**
     * 暴露给 UI：输入框 `/` 菜单展示的命令列表（内置命令 + 已启用技能）。
     *
     * 定时任务插件关闭时移除 `/schedule`，与发送侧门控保持一致（#429）。
     */
    val slashCommands: StateFlow<List<SlashCommand>> =
        combine(
            slashCommandRegistry.commands,
            schedulerToggleRepository.enabledFlow
        ) { commands, schedulerEnabled ->
            SlashCommandRegistry.filterByBuiltinToggles(commands, schedulerEnabled)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** /init —— 触发 agent 回合，分析代码库并生成/改进项目规则文件。 */
    override fun initProject(prompt: String) { initProjectImpl(prompt) }

    /** /help —— 触发 agent 回合，智能检索官网文档并附来源回答。 */
    override fun showHelp(prompt: String) { showHelpImpl(prompt) }

    /** 技能触发 —— 把技能正文作为本轮指令执行。 */
    override fun runSkill(skill: Skill, args: String) { runSkillImpl(skill, args) }

    /** /usage —— 以 Markdown 表格输出今日与累计的调用次数、token 用量与预估费用。 */
    override fun showUsage() { showUsageImpl() }

    /** /result —— 汇总最近一轮或整个会话的文件改动与失败工具调用，并插入结果卡片。 */
    override fun showTaskResult(rawArgs: String) { showTaskResultImpl(rawArgs) }

    /** /goal —— 管理当前会话的持续目标。 */
    override fun setSessionGoal(rawArgs: String) { setSessionGoalImpl(rawArgs) }

    /** /schedule —— 管理定时任务（#318 P1）。 */
    override fun manageScheduledTask(rawArgs: String) { manageScheduledTaskImpl(rawArgs) }

    /** /new —— 新建当前会话。 */
    override fun openNewSession() { openNewSessionImpl() }

    /** /web-search —— 切换联网搜索开关。 */
    override fun toggleWebSearchCommand() { toggleWebSearchCommandImpl() }

    /** 导航类命令：把目标转成一次性导航事件，由面板/主页接到现有打开回调。 */
    override fun requestNavigation(target: SlashNavTarget) { requestNavigationImpl(target) }

    /** /export —— 导出当前会话全量消息为 Markdown，落到工作区 `.aiverse/export/`。 */
    override fun exportCurrentSession() { exportCurrentSessionImpl() }

    /** /git 子命令：把仓库协作操作指令转交 agent 回合执行。 */
    override fun runGitAction(instruction: String) { runGitActionImpl(instruction) }

    internal data class UsageSummary(
        val calls: Int,
        val inputTokens: Long,
        val outputTokens: Long,
        val cachedInputTokens: Long,
        val costUsd: Double
    )

    /** /compress —— 手动触发当前会话的上下文压缩。 */
    override fun compactCurrentSession() { compactCurrentSessionImpl() }

    // endregion

    // Checkpoint Rewind 选中的目标消息 id
    internal val _targetRewindMessageId = MutableStateFlow<String?>(null)
    val targetRewindMessageId: StateFlow<String?> = _targetRewindMessageId.asStateFlow()

    /**
     * 最近一次「回滚代码」因文件已被其他会话/用户改过而跳过的文件清单（逻辑路径）。
     *
     * 用一次性状态而不是事件流：UI 消费后调用 [clearRewindConflicts] 置空，避免重组时重复提示。
     */
    internal val _rewindConflicts = MutableStateFlow<List<String>>(emptyList())
    val rewindConflicts: StateFlow<List<String>> = _rewindConflicts.asStateFlow()

    // endregion

}