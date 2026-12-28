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
import com.aiverse.feature.agent.domain.permission.deniedWholeTools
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
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionRepository
import com.aiverse.feature.agent.domain.subagent.SubAgentDigest
import com.aiverse.feature.agent.domain.subagent.SubAgentDigester
import com.aiverse.feature.agent.domain.subagent.SubAgentEvent
import com.aiverse.feature.agent.domain.subagent.SubAgentEventBus
import com.aiverse.feature.agent.domain.subagent.SubAgentEventType
import com.aiverse.feature.agent.domain.session.AgentChatRequest
import com.aiverse.feature.agent.domain.session.AgentChatRequestBus
import com.aiverse.feature.agent.domain.session.AgentRunStateStore
import com.aiverse.feature.agent.domain.session.MessagePersistenceUseCase
import com.aiverse.feature.agent.domain.session.SessionUseCase
import com.aiverse.feature.agent.domain.tool.ToolPermissionManager
import com.aiverse.feature.agent.domain.tool.ToolRegistry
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
import com.aiverse.feature.settings.data.repository.KeepaliveSettingsRepository
import com.aiverse.feature.settings.data.repository.LiveNotificationSettingsRepository
import com.aiverse.feature.terminal.domain.TabFinishedEvent
import com.aiverse.feature.workspace.data.repository.WorkspaceRepository
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import com.aiverse.feature.terminal.domain.TerminalKeepaliveService
import com.aiverse.feature.terminal.domain.TerminalSessionManager
import com.aiverse.feature.terminal.domain.TerminalSessionProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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

// 从 AgentRunManager 拆出的扩展函数：Chat 请求执行流与目标续跑

    internal suspend fun AgentRunManager.handleAgentChatRequest(request: AgentChatRequest) {
        when (request) {
            is AgentChatRequest.Send -> {
                if (sessionUseCase.getSessionById(request.sessionId) == null) return
                if (request.interject) {
                    interjectMessage(request)
                } else {
                    enqueueAgentRequest(
                        request = request.text,
                        projectRoot = request.workspacePath,
                        inputAttachments = request.attachments,
                        targetSessionId = request.sessionId,
                        messageId = request.messageId
                    )
                }
            }
            is AgentChatRequest.Stop -> stopAgentSession(request.sessionId)
            is AgentChatRequest.Select,
            is AgentChatRequest.SetDraft,
            is AgentChatRequest.Delete -> _uiRequests.tryEmit(request)
        }
    }

    internal fun AgentRunManager.executeAgentRequestStream(
        request: String,
        modelRequest: String = request,
        currentFile: String? = null,
        selectedCode: String? = null,
        projectRoot: String = "",
        inputImages: List<AgentImage> = emptyList(),
        inputAttachments: List<AgentAttachment> = emptyList(),
        targetSessionId: String? = null,
        isAutoTrigger: Boolean = false,
        persistUserMessage: Boolean = true,
        skipTitleUpdate: Boolean = false,
        notificationSeqs: List<Long> = emptyList(),
        messageId: String? = null
    ): Job? {
        val sessionId = targetSessionId ?: return null
        val runToken = Any()
        // 把本轮后台运行固定在工作区快照上：观察事件、工作区解析不再跟随 UI 前台切换。
        val boundWorkspace = workspaceRepository.workspaceForPath(projectRoot)
        val boundBackend = boundWorkspace
            ?.backendId
            ?.takeIf { it.isNotBlank() }
            ?.let { backendRegistry.get(it) }
        val launchContext: CoroutineContext = boundWorkspace
            ?.let { BackendExecutionContext.bind(it, boundBackend) }
            ?: EmptyCoroutineContext
        val job = scope.launch(launchContext, start = CoroutineStart.LAZY) {
        coroutineContext[Job]?.let { sessionJobs[sessionId] = it }
        val currentSession = sessionUseCase.getSessionById(sessionId)
        if (currentSession != null && (currentSession.providerId.isNullOrBlank() || currentSession.model.isNullOrBlank())) {
            val workspaceDefault = boundWorkspace?.let {
                pluginWorkspaceModelRegistry.defaultModelFor(it.instanceId.ifBlank { it.backendId }, it.id)
            }
            val defaultProviderId = workspaceDefault?.providerId?.takeIf { it.isNotBlank() }
                ?: defaultModelSettingsRepository.getDefaultProviderId().takeIf { it.isNotBlank() }
            val defaultModel = workspaceDefault?.model?.takeIf { it.isNotBlank() }
                ?: defaultModelSettingsRepository.getDefaultModel().takeIf { it.isNotBlank() }
            if (defaultProviderId != null && defaultModel != null) {
                sessionUseCase.updateProviderModel(sessionId, defaultProviderId, defaultModel)
            }
        }

        FileLogger.d(AgentRunManager.TAG, "stream start: sid=$sessionId prevState=${_agentStates.value[sessionId]} isAutoTrigger=$isAutoTrigger")
        setAgentState(sessionId, AgentUIState.Streaming)
        acquireKeepalive()

        val isSubSession = currentSession?.parentId != null
        var turnSucceeded = false
        var goalActiveAtTurn = false
        var turnHadActivity = false
        var pendingTitleRequest: (() -> Unit)? = null
        fun startPendingTitle() {
            val start = pendingTitleRequest ?: return
            pendingTitleRequest = null
            start()
        }
        val isGoalTurn = !persistUserMessage
        var runStatus = "success"
        var runError: String? = null
        var interruptedForSteeringRun = false
        try {
            agentRunStateStore.started(sessionId)
            var failed = false
            val historyStartedNs = System.nanoTime()
            FileLogger.memoryCheckpoint(
                AgentRunManager.TAG,
                "history.start",
                details = "operation=$historyStartedNs requestChars=${request.length} attachments=${inputAttachments.size}"
            )
            val history = messagePersistenceUseCase.buildHistory(sessionId, SessionUseCase.PENDING_TOOL_MARKER)
            FileLogger.memoryCheckpoint(
                AgentRunManager.TAG,
                "history.ready",
                elapsedMs = (System.nanoTime() - historyStartedNs) / 1_000_000,
                details = "operation=$historyStartedNs messages=${history.size}"
            )
            val isFirst = history.isEmpty()

            val userMsgId = messageId ?: UUID.randomUUID().toString()
            if (!persistUserMessage) {
                // 目标续跑等内部轮次：不落库、不建检查点。
            } else if (!isAutoTrigger) {
                if (notificationSeqs.isEmpty()) {
                    messagePersistenceUseCase.persist(
                        sessionId, MessageRole.USER, request, id = userMsgId, attachments = inputAttachments
                    )
                } else {
                    withContext(kotlinx.coroutines.NonCancellable) {
                        messagePersistenceUseCase.persist(
                            sessionId, MessageRole.USER, request, id = userMsgId, attachments = inputAttachments
                        )
                        agentNotificationCenter.ack(sessionId, notificationSeqs)
                    }
                }
                checkpointManager.createCheckpoint(sessionId, userMsgId, request)
                if (isFirst && !skipTitleUpdate) {
                    sessionUseCase.updateTitle(sessionId, sessionUseCase.deriveTitle(request))
                    pendingTitleRequest = {
                        scope.launch {
                            workflowForSession(sessionId).generateTitle(sessionId, request)?.let {
                                sessionUseCase.updateTitle(sessionId, it)
                            }
                        }
                    }
                }
            } else {
                messagePersistenceUseCase.persist(
                    sessionId, MessageRole.USER, modelRequest, id = userMsgId, attachments = inputAttachments
                )
            }
            messagePersistenceUseCase.invalidateHistory(sessionId)
            sessionUseCase.touch(sessionId, messagePersistenceUseCase.nextTimestamp())

            val sessionEntity = sessionUseCase.getSessionById(sessionId)
            val sessionDomain = sessionEntity?.toDomain()
            val customMode = withContext(Dispatchers.IO) {
                if (sessionDomain?.customModeId != null) pluginModeStore.refreshNow()
                pluginModeStore.modeFor(sessionDomain?.customModeId)
            }
            val mode = customMode?.baseMode ?: sessionDomain?.mode ?: AgentMode.BUILD
            val agentDefinition = withContext(Dispatchers.IO) {
                sessionEntity?.takeIf { it.parentId != null }
                    ?.subagentType
                    ?.let { agentDefinitionRepository.findIncludingDisabled(it) }
            }

            // 查询会话绑定角色的身份正文（issue #168）：roleId 为 null 时使用默认角色
            val roleIdentity = withContext(Dispatchers.IO) {
                val roleId = sessionDomain?.roleId ?: Role.DEFAULT_ROLE_ID
                roleDao.getById(roleId)?.identityPrompt?.trim()?.takeIf { it.isNotEmpty() }
            }

            val agentContext = AgentContext(
                currentFile = currentFile,
                selectedCode = selectedCode,
                projectRoot = projectRoot,
                language = currentFile?.let { detectLanguage(it) },
                history = history,
                inputImages = inputImages,
                inputAttachments = inputAttachments.map {
                    AgentFileAttachment(
                        fileName = it.fileName,
                        containerPath = it.containerPath,
                        localPath = it.localPath,
                        mimeType = it.mimeType,
                        sizeBytes = it.sizeBytes,
                        isImage = it.isImage
                    )
                },
                providerId = sessionDomain?.providerId,
                model = sessionDomain?.model,
                sessionId = sessionId,
                inputMessageId = userMsgId,
                lastInputTokens = sessionEntity?.lastInputTokens ?: 0,
                mode = mode,
                modeBeforePlan = sessionDomain?.modeBeforePlan,
                goal = sessionDomain?.goal,
                goalStatus = sessionDomain?.goalStatus,
                reasoningEffort = sessionDomain?.reasoningEffort?.apiValue,
                serviceTier = sessionDomain?.serviceTier?.wireValue,
                agentDefinition = agentDefinition,
                roleIdentity = roleIdentity,
                workflowState = sessionDomain?.workflowState,
                customModePrompt = customMode?.prompt,
                customModeName = customMode?.displayName(java.util.Locale.getDefault().toLanguageTag())
            )

            val allTools = toolRegistry.getAvailableTools()
            val isSub = isSubSession
            val goalActive = sessionDomain?.goalStatus == GoalStatus.ACTIVE
            goalActiveAtTurn = goalActive
            val disabledWholeTools = withContext(Dispatchers.IO) {
                permissionRulesRepository.loadEffectiveForCurrentProject().deniedWholeTools()
            }
            val tools = when {
                agentDefinition != null -> {
                    val allowed = agentDefinition.filterToolNames(allTools.map { it.name }).toSet()
                    allTools.filter { it.name in allowed }
                }
                isSub -> allTools.filterNot { it.name == AgentDefinition.NESTED_TOOL }
                else -> allTools.filterNot { it.name == AgentDefinition.PARENT_MESSAGE_TOOL }
            }.let { list ->
                if (goalActive) list.filterNot { it.name == "planMode" }
                else list.filterNot { it.name == "goalStatus" }
            }.filterNot { it.name in disabledWholeTools }.let { list ->
                val custom = customMode
                if (custom == null) {
                    list
                } else {
                    list.filter { tool ->
                        // 自定义模式不允许通过 planMode 改写会话模式，避免 customModeId 与基础模式脱节。
                        tool.name != "planMode" &&
                            (custom.toolsAllow.isEmpty() || tool.name in custom.toolsAllow) &&
                            tool.name !in custom.toolsDeny
                    }
                }
            }

            var currentAssistantMessageId: String? = null
            var currentReasoningStart: Long? = null
            var currentReasoningEnd: Long? = null
            fun startAssistantMessage(messageId: String) {
                if (currentAssistantMessageId == messageId) return
                currentAssistantMessageId = messageId
                currentReasoningStart = null
                currentReasoningEnd = null
            }
            fun finishReasoning() {
                val start = currentReasoningStart ?: return
                if (currentReasoningEnd == null) {
                    val end = System.currentTimeMillis()
                    currentReasoningEnd = end
                    streamingAssistantStore.updateIfPresent(sessionId, currentAssistantMessageId) {
                        it.copy(reasoningStartMs = start, reasoningEndMs = end)
                    }
                }
            }
            val activeWorkflow = runCatching { workflowRegistry.resolve(currentSession?.workflowId) }
                .getOrDefault(workflowRegistry.resolve(null))
            activeWorkflow.executeEvents(
                userRequest = modelRequest,
                context = agentContext,
                tools = tools
            ).collect { event ->
                when (event) {
                    is AgentEvent.RequestQueued -> setRequestQueueState(sessionId, RequestQueueState(event.requestsAhead))
                    is AgentEvent.ModelCallTiming -> _modelCallTimingEvents.tryEmit(
                        ModelCallTimingEvent(event.messageId, event.ttfbMs, event.generationMs, event.outputTokens)
                    )
                    AgentEvent.RequestStarted -> setRequestQueueState(sessionId, null)
                    is AgentEvent.AssistantDelta -> {
                        setRequestQueueState(sessionId, null)
                        startPendingTitle()
                        startAssistantMessage(event.messageId)
                        if (event.accumulated.hasVisibleContent()) {
                            finishReasoning()
                            turnHadActivity = true
                        }
                        setRetryState(sessionId, null)
                        setKeySwitchState(sessionId, null)
                        updateStreamingAssistant(sessionId, event.messageId) {
                            it.copy(content = event.accumulated)
                        }
                    }
                    is AgentEvent.ReasoningDelta -> {
                        setRequestQueueState(sessionId, null)
                        startPendingTitle()
                        startAssistantMessage(event.messageId)
                        setRetryState(sessionId, null)
                        setKeySwitchState(sessionId, null)
                        if (currentReasoningStart == null) {
                            currentReasoningStart = System.currentTimeMillis()
                            currentReasoningEnd = null
                        }
                        updateStreamingAssistant(sessionId, event.messageId) {
                            it.copy(
                                reasoning = event.accumulated,
                                reasoningStartMs = currentReasoningStart,
                                reasoningEndMs = currentReasoningEnd
                            )
                        }
                    }
                    is AgentEvent.ToolCallPreparing -> {
                        finishReasoning()
                        setPreparingTool(sessionId, event.toolName)
                    }
                    is AgentEvent.Retrying -> {
                        clearStreamingAssistant(sessionId)
                        currentAssistantMessageId = null
                        currentReasoningStart = null
                        currentReasoningEnd = null
                        setRetryState(sessionId, RetryState(event.attempt, event.maxRetries, event.error))
                        setKeySwitchState(sessionId, null)
                    }
                    is AgentEvent.KeySwitched -> {
                        clearStreamingAssistant(sessionId)
                        currentAssistantMessageId = null
                        currentReasoningStart = null
                        currentReasoningEnd = null
                        setKeySwitchState(sessionId, KeySwitchState(event.newIndex, event.total))
                    }
                    is AgentEvent.CompactionStarted -> {
                        clearStreamingAssistant(sessionId)
                        currentAssistantMessageId = null
                        currentReasoningStart = null
                        currentReasoningEnd = null
                        setRetryState(sessionId, null)
                        setKeySwitchState(sessionId, null)
                        setCompacting(sessionId, true)
                        _compactionFailedSessions.update { it - sessionId }
                    }
                    AgentEvent.CompactionFinished -> {
                        setCompacting(sessionId, false)
                        val failed = sessionId in _compactionFailedSessions.value
                        if (!failed) _contextUsages.value = _contextUsages.value - sessionId
                        _compactionFailedSessions.update { it - sessionId }
                    }
                    is AgentEvent.ContextUsage -> {
                        _contextUsages.update { it + (sessionId to event) }
                    }
                    is AgentEvent.CompactionFailed -> {
                        setCompacting(sessionId, false)
                        _compactionFailedSessions.update { it + sessionId }
                        messagePersistenceUseCase.persist(
                            sessionId,
                            MessageRole.TOOL,
                            event.reason,
                            toolName = COMPACTION_FAILURE_TOOL_NAME,
                            isError = true
                        )
                    }
                    is AgentEvent.AssistantText -> {
                        startAssistantMessage(event.messageId)
                        finishReasoning()
                        val normalized = if (event.content.hasVisibleContent()) event.content else ""
                        val reasoning = event.reasoning.takeIf { it.hasVisibleContent() }
                        val msgId = event.messageId
                        val reasoningDuration = currentReasoningStart?.let { start ->
                            currentReasoningEnd?.minus(start)
                        }
                        updateStreamingAssistant(sessionId, msgId) {
                            it.copy(
                                content = normalized,
                                reasoning = reasoning.orEmpty(),
                                settled = true,
                                persisted = false,
                                reasoningStartMs = currentReasoningStart,
                                reasoningEndMs = currentReasoningEnd
                            )
                        }
                        currentReasoningStart = null
                        currentReasoningEnd = null

                        if (event.toolCalls.isEmpty()) {
                            setPreparingTool(sessionId, null)
                        }

                        if (reasoningDuration != null && reasoningDuration > 0) {
                            _reasoningDurationEvents.tryEmit(ReasoningDurationEvent(msgId, reasoningDuration))
                        }
                        messagePersistenceUseCase.persist(
                            sessionId,
                            MessageRole.ASSISTANT,
                            normalized,
                            id = msgId,
                            toolCalls = event.toolCalls,
                            reasoning = reasoning,
                            signature = event.signature.ifEmpty { null },
                            thinkingBlocksJson = event.thinkingBlocksJson.ifEmpty { null },
                            attachments = event.attachments,
                            inputTokens = event.inputTokens,
                            outputTokens = event.outputTokens,
                            cachedInputTokens = event.cachedInputTokens
                        )
                        streamingAssistantStore.markPersisted(sessionId, msgId, normalized, reasoning.orEmpty())
                        if (event.inputTokens > 0 || event.outputTokens > 0) {
                            _llmCallEvents.tryEmit(
                                LlmCallEvent(sessionId, event.inputTokens, event.outputTokens, event.cachedInputTokens)
                            )
                            runCatching {
                                chatSessionDao.addTokenUsage(sessionId, event.inputTokens, event.outputTokens)
                                if (event.inputTokens > 0) {
                                    chatSessionDao.updateLastInputTokens(sessionId, event.inputTokens)
                                }
                            }
                        } else {
                            _llmCallEvents.tryEmit(LlmCallEvent(sessionId, 0, 0, 0))
                        }
                        event.persisted?.complete(Unit)
                    }
                    is AgentEvent.ToolCallStarted -> {
                        turnHadActivity = true
                        val msgId = "tool_${event.id}"
                        setPreparingTool(sessionId, null)
                        toolArgsByMsgId[msgId] = event.argsPreview
                        messagePersistenceUseCase.persist(
                            sessionId,
                            MessageRole.TOOL,
                            "${SessionUseCase.PENDING_TOOL_MARKER} ${context.getString(R.string.agent_tool_executing, event.toolName)}",
                            id = msgId,
                            toolCallId = event.id,
                            toolName = event.toolName,
                            toolArgs = event.argsPreview,
                            isError = false
                        )
                        setRunningTool(
                            sessionId,
                            msgId,
                            RunningToolOutput(msgId, "", event.toolName, event.argsPreview)
                        )
                    }
                    is AgentEvent.ToolCallProgress -> {
                        val msgId = "tool_${event.id}"
                        setRunningTool(
                            sessionId,
                            msgId,
                            RunningToolOutput(
                                msgId,
                                event.accumulated,
                                event.toolName,
                                toolArgsByMsgId[msgId] ?: ""
                            )
                        )
                    }
                    is AgentEvent.ToolCallFinished -> {
                        val msgId = "tool_${event.id}"
                        messagePersistenceUseCase.persist(
                            sessionId,
                            MessageRole.TOOL,
                            event.result,
                            id = msgId,
                            toolCallId = event.id,
                            toolName = event.toolName,
                            toolArgs = event.argsPreview ?: toolArgsByMsgId[msgId],
                            isError = event.isError,
                            attachments = event.attachments
                        )
                        toolArgsByMsgId.remove(msgId)
                        removeRunningTool(sessionId, msgId)
                        event.persisted?.complete(Unit)
                    }
                    is AgentEvent.Failed -> {
                        setRequestQueueState(sessionId, null)
                        // Issue #446：失败也是终态，与 Completed 一样清空重试/换 Key 提示，避免残留旧状态。
                        setRetryState(sessionId, null)
                        setKeySwitchState(sessionId, null)
                        failed = true
                        setCompacting(sessionId, false)
                        // Issue #237：能关联到触发失败的用户消息（userMsgId 已落库）时，把错误气泡挂到
                        // 该消息下方；内部续跑轮（persistUserMessage=false）userMsgId 不落库、无法关联，
                        // 传 null 走会话末尾兜底气泡（否则按 messageId 找不到渲染 item，气泡不会显示）。
                        setAgentState(
                            sessionId,
                            AgentUIState.Error(
                                describeFailure(event),
                                messageId = userMsgId.takeIf { persistUserMessage }
                            )
                        )
                        if (isSub) {
                            sessionUseCase.getSessionById(sessionId)?.parentId?.let { parentId ->
                                subAgentEventBus.emit(
                                    SubAgentEvent(
                                        subSessionId = sessionId,
                                        parentSessionId = parentId,
                                        type = SubAgentEventType.FAILED,
                                        detail = event.error,
                                        errorCode = event.reasonCode
                                    )
                                )
                            }
                        }
                    }
                    AgentEvent.Completed -> {
                        setRequestQueueState(sessionId, null)
                        setRetryState(sessionId, null)
                        setKeySwitchState(sessionId, null)
                        setCompacting(sessionId, false)
                        if (isSub) {
                            sessionUseCase.getSessionById(sessionId)?.parentId?.let { parentId ->
                                subAgentEventBus.emit(
                                    SubAgentEvent(
                                        subSessionId = sessionId,
                                        parentSessionId = parentId,
                                        type = SubAgentEventType.COMPLETED
                                    )
                                )
                            }
                        }
                        val inForeground = ProcessLifecycleOwner.get().lifecycle.currentState
                            .isAtLeast(Lifecycle.State.STARTED)
                        if (!inForeground && agentSoundSettings.isEnabled()) {
                            showAgentCompletedNotification(modelRequest)
                        }
                    }
                    is AgentEvent.ModeChanged -> {
                    }
                    is AgentEvent.WorkflowStateChanged -> {
                        runCatching { sessionUseCase.updateWorkflow(sessionId, currentSession?.workflowId, event.state) }
                    }
                }
            }
            turnSucceeded = true

            sessionUseCase.touch(sessionId, messagePersistenceUseCase.nextTimestamp())
            val finishedState = _agentStates.value[sessionId]
            if (!failed && (finishedState is AgentUIState.Loading || finishedState is AgentUIState.Streaming)) {
                setAgentState(sessionId, AgentUIState.Result(WorkflowStatus.SUCCESS))
                _completedSessions.value = _completedSessions.value + sessionId
            }

        } catch (e: CancellationException) {
            val cancelledJob = coroutineContext[Job]
            val interruptedForSteering = cancelledJob != null && steeringInterruptJobs.remove(cancelledJob)
            interruptedForSteeringRun = interruptedForSteering
            val cancelledState = _agentStates.value[sessionId]
            val isOwnJob = sessionJobs[sessionId] == cancelledJob
            FileLogger.d(
                AgentRunManager.TAG,
                "stream cancelled: sid=$sessionId isOwnJob=$isOwnJob steering=$interruptedForSteering state=$cancelledState"
            )
            if (isOwnJob && (cancelledState is AgentUIState.Loading || cancelledState is AgentUIState.Streaming)) {
                setAgentState(sessionId, AgentUIState.Idle)
                _completedSessions.value = _completedSessions.value - sessionId
            }
            if (interruptedForSteering) {
                // 插话取消：保留已产出的部分回复/工具输出并标记已中止，先落库再让 finally 启动新一轮。
                val stoppedText = context.getString(R.string.agent_interrupted_by_new_message)
                val runningTools = _runningTools.value[sessionId]?.values?.toList() ?: emptyList()
                val stoppedAssistant = streamingAssistantStore.settlePartial(
                    sessionId = sessionId,
                    stoppedText = stoppedText,
                    stoppedAt = System.currentTimeMillis(),
                    hasRunningTools = runningTools.isNotEmpty()
                )
                if (stoppedAssistant != null) {
                    stoppedAssistant.reasoningStartMs?.let { start ->
                        stoppedAssistant.reasoningEndMs?.minus(start)?.takeIf { it > 0 }?.let { duration ->
                            _reasoningDurationEvents.tryEmit(
                                ReasoningDurationEvent(stoppedAssistant.messageId, duration)
                            )
                        }
                    }
                }
                runCatching {
                    withContext(NonCancellable) {
                        if (runningTools.isNotEmpty()) {
                            runningTools.forEach { running ->
                                val partial = running.text.trimEnd()
                                val content = if (partial.isNotEmpty()) "$partial\n\n$stoppedText" else stoppedText
                                messagePersistenceUseCase.persist(
                                    sessionId = sessionId,
                                    role = MessageRole.TOOL,
                                    content = content,
                                    id = running.messageId,
                                    toolCallId = running.messageId.removePrefix("tool_"),
                                    toolName = running.toolName.ifBlank { null },
                                    toolArgs = running.toolArgs.ifBlank { toolArgsByMsgId[running.messageId] ?: "" },
                                    isError = true
                                )
                                toolArgsByMsgId.remove(running.messageId)
                            }
                        } else if (stoppedAssistant != null) {
                            messagePersistenceUseCase.persist(
                                sessionId = sessionId,
                                role = MessageRole.ASSISTANT,
                                content = stoppedAssistant.content,
                                id = stoppedAssistant.messageId,
                                reasoning = stoppedAssistant.reasoning.ifEmpty { null }
                            )
                            streamingAssistantStore.markPersisted(
                                sessionId,
                                stoppedAssistant.messageId,
                                stoppedAssistant.content,
                                stoppedAssistant.reasoning
                            )
                        }
                    }
                }.onFailure {
                    FileLogger.e(AgentRunManager.TAG, "persist steering partial failed: sid=$sessionId", it)
                }
            }
            if (goalActiveAtTurn) {
                scope.launch {
                    runCatching { sessionUseCase.updateGoalStatus(sessionId, GoalStatus.PAUSED) }
                }
            }
            runStatus = "cancelled"
            throw e
        } catch (e: Exception) {
            FileLogger.e(AgentRunManager.TAG, "executeAgentRequestStream 失败: request=$request", e)
            runStatus = "error"
            runError = e.toUserMessage(context)
            setAgentState(sessionId, AgentUIState.Error(e.toUserMessage(context)))
            _completedSessions.value = _completedSessions.value - sessionId
            if (isSubSession) {
                sessionUseCase.getSessionById(sessionId)?.parentId?.let { parentId ->
                    subAgentEventBus.emit(
                        SubAgentEvent(
                            subSessionId = sessionId,
                            parentSessionId = parentId,
                            type = SubAgentEventType.FAILED,
                            detail = e.toUserMessage(context)
                        )
                    )
                }
            }
        } finally {
            startPendingTitle()
            val isOwnJob = sessionJobs[sessionId] == coroutineContext[Job]
            FileLogger.d(AgentRunManager.TAG, "stream finally: sid=$sessionId isOwnJob=$isOwnJob state=${_agentStates.value[sessionId]}")
            if (isSubSession) subAgentEventBus.release(sessionId)
            if (isOwnJob) {
                // 先摘除再消费队列是正确性前提：isSessionBusy 按 job 是否完成判定占用，
                // 与下面 processNextInQueue 的先后不要调换。
                sessionJobs.remove(sessionId)
                streamingAssistantStore.finishRun(sessionId, runToken, System.currentTimeMillis())
            }
            _runningTools.update { it - sessionId }
            setPreparingTool(sessionId, null)
            setCompacting(sessionId, false)
            setRetryState(sessionId, null)
            setRequestQueueState(sessionId, null)
            setKeySwitchState(sessionId, null)

            val finishState = _agentStates.value[sessionId]
            val finishStatus = when {
                runStatus != "success" -> runStatus
                finishState is AgentUIState.Error -> "error"
                else -> "success"
            }
            val finishError = runError ?: (finishState as? AgentUIState.Error)?.message
            agentRunStateStore.finished(sessionId, finishStatus, finishError)

            val currentState = _agentStates.value[sessionId]
            if (currentState !is AgentUIState.Error &&
                currentState !is AgentUIState.Loading &&
                currentState !is AgentUIState.Streaming
            ) {
                setAgentState(sessionId, AgentUIState.Idle)
            }
            val canContinue = currentState !is AgentUIState.Loading && currentState !is AgentUIState.Streaming
            if (notificationSeqs.isEmpty() ||
                agentNotificationCenter.peek(sessionId).none { it.seq in notificationSeqs }
            ) {
                if (runStatus == "cancelled" && !interruptedForSteeringRun) {
                    // 用户手动停止保持异步收尾，避免抢在 stopAgentSession 将部分回复落库前启动下一轮。
                    flushPendingNotifications(sessionId)
                } else {
                    // 同步启动待发送通知（包括插话），保证它先于普通队列开启新一轮，避免异步启动被队列抢先。
                    runCatching {
                        withContext(NonCancellable) { flushPendingNotificationsNow(sessionId) }
                    }.onFailure {
                        FileLogger.e(AgentRunManager.TAG, "flushPendingNotifications failed: sid=$sessionId", it)
                    }
                }
            }
            if (canContinue && !isSessionBusy(sessionId)) {
                if (turnSucceeded) runCatching { maybeQueueGoalContinuation(sessionId, isGoalTurn, turnHadActivity) }
                processNextInQueue(sessionId)
            }
            if (activeSessionIds().isEmpty()) {
                releaseKeepalive()
            }
        }
        }
        // LAZY job 在 start() 前 isActive 为 false，登记与启动必须在同一把锁内完成，其他入口才不会在空档里误判空闲。
        synchronized(sessionJobs) {
            if (isSessionBusy(sessionId)) {
                job.cancel()
                return null
            }
            sessionJobs[sessionId] = job
            streamingAssistantStore.startRun(sessionId, runToken)
            job.invokeOnCompletion {
                _cancellingSessions.update { it - sessionId }
                steeringInterruptJobs.remove(job)
                streamingAssistantStore.finishRun(sessionId, runToken)
            }
            job.start()
        }
        return job
    }

    internal suspend fun AgentRunManager.maybeQueueGoalContinuation(sessionId: String, isGoalTurn: Boolean, hadActivity: Boolean) {
        val session = sessionUseCase.getSessionById(sessionId) ?: return
        val goal = session.goal?.takeIf { it.isNotBlank() } ?: return
        if (session.goalStatus != GoalStatus.ACTIVE.name) return
        if (!_queuedRequests.value[sessionId].isNullOrEmpty()) return
        if (isGoalTurn) {
            if (hadActivity) {
                goalEmptyTurnCounts.remove(sessionId)
            } else {
                val n = (goalEmptyTurnCounts[sessionId] ?: 0) + 1
                if (n >= AgentRunManager.MAX_GOAL_EMPTY_TURNS) {
                    goalEmptyTurnCounts.remove(sessionId)
                    sessionUseCase.updateGoalStatus(sessionId, GoalStatus.BLOCKED)
                    persistGoalNotice(
                        sessionId,
                        context.getString(R.string.goal_blocked_no_progress_notice, AgentRunManager.MAX_GOAL_EMPTY_TURNS) +
                            context.getString(R.string.goal_resume_or_clear_hint)
                    )
                    return
                }
                goalEmptyTurnCounts[sessionId] = n
            }
        }
        val maxTurns = generalSettingsRepository.goalMaxTurns()
        val maxTokens = generalSettingsRepository.goalMaxTokens()
        val usedTokens = (session.totalInputTokens - session.goalStartInputTokens).coerceAtLeast(0) +
            (session.totalOutputTokens - session.goalStartOutputTokens).coerceAtLeast(0)
        if (session.goalTurnCount >= maxTurns || usedTokens >= maxTokens) {
            sessionUseCase.updateGoalStatus(sessionId, GoalStatus.EXHAUSTED)
            persistGoalNotice(
                sessionId,
                context.getString(R.string.goal_budget_exhausted_notice, maxTurns, maxTokens) +
                    context.getString(R.string.goal_resume_or_clear_hint)
            )
            return
        }
        sessionUseCase.incrementGoalTurn(sessionId)
        enqueueGoalTurn(sessionId, session.workspacePath, buildGoalPrompt(goal, session.goalTurnCount + 1))
    }

    internal fun AgentRunManager.enqueueGoalTurn(sessionId: String, workspacePath: String, prompt: String) {
        enqueueAgentRequest(
            request = prompt,
            modelRequest = prompt,
            projectRoot = workspacePath,
            isAutoTrigger = true,
            persistUserMessage = false,
            targetSessionId = sessionId
        )
    }

    internal fun AgentRunManager.buildGoalPrompt(goal: String, turn: Int): String =
        "【目标自主循环 · 第 $turn 轮】继续推进目标：$goal\n" +
            "按系统提示中的完成审计与受阻审计规则决定是否调用 goalStatus；未达成则直接继续下一步。"

    internal suspend fun AgentRunManager.persistGoalNotice(sid: String, text: String) {
        sessionUseCase.touch(sid, messagePersistenceUseCase.nextTimestamp())
        messagePersistenceUseCase.persist(sid, MessageRole.ASSISTANT, text, isContextExcluded = true)
    }

    internal fun AgentRunManager.detectLanguage(filePath: String): String {
        return when (filePath.substringAfterLast(".").lowercase()) {
            "kt", "kotlin" -> "kotlin"
            "java" -> "java"
            "dart" -> "dart"
            "py" -> "python"
            "js" -> "javascript"
            "ts" -> "typescript"
            "tsx" -> "typescript"
            "jsx" -> "javascript"
            "go" -> "go"
            "rs" -> "rust"
            else -> "text"
        }
    }
