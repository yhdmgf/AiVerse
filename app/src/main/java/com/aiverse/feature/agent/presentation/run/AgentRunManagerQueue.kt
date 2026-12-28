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

// 从 AgentRunManager 拆出的扩展函数：请求队列、中止、压缩与清理

    internal fun AgentRunManager.enqueueAgentRequest(
        request: String,
        modelRequest: String = request,
        currentFile: String? = null,
        selectedCode: String? = null,
        projectRoot: String = "",
        inputImages: List<AgentImage> = emptyList(),
        inputAttachments: List<AgentAttachment> = emptyList(),
        isAutoTrigger: Boolean = false,
        persistUserMessage: Boolean = true,
        targetSessionId: String? = null,
        messageId: String? = null
    ) {
        val sid = targetSessionId ?: return
        val started = executeAgentRequestStream(
            request = request,
            modelRequest = modelRequest,
            currentFile = currentFile,
            selectedCode = selectedCode,
            projectRoot = projectRoot,
            inputImages = inputImages,
            inputAttachments = inputAttachments,
            targetSessionId = sid,
            isAutoTrigger = isAutoTrigger,
            persistUserMessage = persistUserMessage,
            messageId = messageId
        )
        if (started != null) return
        run {
            val req = QueuedRequest(
                id = messageId ?: UUID.randomUUID().toString(),
                request = request,
                modelRequest = modelRequest,
                currentFile = currentFile,
                selectedCode = selectedCode,
                projectRoot = projectRoot,
                inputImages = inputImages,
                inputAttachments = inputAttachments,
                isAutoTrigger = isAutoTrigger,
                persistUserMessage = persistUserMessage
            )
            val currentList = _queuedRequests.value[sid] ?: emptyList()
            _queuedRequests.update { it + (sid to (currentList + req)) }
        }
        publishQueueChanged(sid)
        // 入队期间阻塞方可能刚好结束并已走完消费队列的步骤，这里复查一次避免请求滞留。
        processNextInQueue(sid)
    }

    internal fun AgentRunManager.removeQueuedRequest(sessionId: String, id: String) {
        val queue = _queuedRequests.value[sessionId] ?: return
        _queuedRequests.update { it + (sessionId to queue.filterNot { it.id == id }) }
        publishQueueChanged(sessionId)
    }

    internal fun AgentRunManager.clearQueuedRequests(sessionId: String) {
        _queuedRequests.update { it + (sessionId to emptyList()) }
        publishQueueChanged(sessionId)
    }

    private fun AgentRunManager.publishQueueChanged(sessionId: String) {
        scope.launch { chatObservationEvents.queueChanged(sessionId) }
    }

    internal fun AgentRunManager.moveQueuedRequest(sessionId: String, fromIndex: Int, toIndex: Int) {
        val queue = _queuedRequests.value[sessionId] ?: return
        if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) return
        val reordered = queue.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
        _queuedRequests.update { it + (sessionId to reordered) }
    }

    internal fun AgentRunManager.updateQueuedRequest(sessionId: String, id: String, newText: String) {
        val text = newText.trim()
        if (text.isEmpty()) return
        val queue = _queuedRequests.value[sessionId] ?: return
        _queuedRequests.update { it + (
            sessionId to queue.map { req ->
                if (req.id != id) req
                else req.copy(request = text, modelRequest = syncQueuedModelRequest(req, text))
            }
            ) }
        publishQueueChanged(sessionId)
    }

    internal fun AgentRunManager.syncQueuedModelRequest(req: QueuedRequest, newText: String): String {
        if (req.modelRequest == req.request) return newText
        val prefix = req.request.trimEnd()
        return if (req.modelRequest.startsWith(prefix)) {
            newText.trimEnd() + req.modelRequest.removePrefix(prefix)
        } else {
            newText
        }
    }

    internal fun AgentRunManager.interjectQueuedRequest(sessionId: String, id: String) {
        val queue = _queuedRequests.value[sessionId] ?: return
        val req = queue.firstOrNull { it.id == id } ?: return
        _queuedRequests.update { it + (sessionId to queue.filterNot { it.id == id }) }
        val notification = PendingNotification(
            kind = AgentNotificationKind.USER_MESSAGE,
            sourceId = sessionId,
            title = "",
            outcome = NotificationOutcome.COMPLETED,
            message = req.request,
            userMessageId = req.id
        )
        val job = sessionJobs[sessionId]?.takeIf {
            it.isActive && !it.isCompleted && canInterruptPureTextStreaming(sessionId)
        }
        if (job == null) {
            deliverSystemEvent(sessionId, notification)
            return
        }
        // 先登记通知再取消：旧 job 的 finally 会 flushPendingNotifications，直接以插话内容开新一轮。
        agentNotificationCenter.enqueue(sessionId, notification)
        val newlyMarked = steeringInterruptJobs.add(job)
        job.cancel()
        if (job.isCompleted && newlyMarked) {
            // job 恰好在判定后自然结束，未走取消收尾，由这里补一次 flush，避免插话滞留在通知队列。
            steeringInterruptJobs.remove(job)
            flushPendingNotifications(sessionId)
        }
    }

    /**
     * 插件跨会话插话：目标会话空闲时按普通发送直接开一轮（保留排队语义）；
     * 忙碌时不进请求队列，改走用户插话通知——下一批工具结果搭车送达，本轮无工具调用则结束后开新一轮。
     */
    internal fun AgentRunManager.interjectMessage(request: AgentChatRequest.Send) {
        if (!isSessionBusy(request.sessionId)) {
            enqueueAgentRequest(
                request = request.text,
                projectRoot = request.workspacePath,
                inputAttachments = request.attachments,
                targetSessionId = request.sessionId,
                messageId = request.messageId
            )
            return
        }
        deliverSystemEvent(
            request.sessionId,
            PendingNotification(
                kind = AgentNotificationKind.USER_MESSAGE,
                sourceId = request.sessionId,
                title = "",
                outcome = NotificationOutcome.COMPLETED,
                message = request.text,
                userMessageId = request.messageId
            )
        )
    }

    internal fun AgentRunManager.canInterruptPureTextStreaming(sessionId: String): Boolean {
        val streaming = streamingAssistantStore.messages.value[sessionId]
        return LiveSteeringPolicy.canInterruptPureTextStreaming(
            hasActiveJob = sessionJobs[sessionId]?.isActive == true,
            isCancelling = sessionId in _cancellingSessions.value,
            isRunningCommand = sessionId in _runningCommandSessions.value,
            hasRunningTools = !_runningTools.value[sessionId].isNullOrEmpty(),
            hasPreparingTool = _preparingTools.value[sessionId] != null,
            hasPendingToolInteraction =
                toolPermissionManager.pendingForSession(sessionId) != null ||
                    askUserQuestionManager.pendingForSession(sessionId) != null ||
                    planApprovalManager.pendingForSession(sessionId) != null,
            state = _agentStates.value[sessionId] ?: AgentUIState.Idle,
            streamingSettled = streaming?.settled
        )
    }

    internal fun AgentRunManager.processNextInQueue(sessionId: String) {
        val queue = _queuedRequests.value[sessionId] ?: return
        val next = queue.firstOrNull() ?: return
        // 先准入再出队：会话仍被占用时请求留在队列里，由占用方结束时的 finally/onCommandFinished 继续消费。
        val started = executeAgentRequestStream(
            request = next.request,
            modelRequest = next.modelRequest,
            currentFile = next.currentFile,
            selectedCode = next.selectedCode,
            projectRoot = next.projectRoot,
            inputImages = next.inputImages,
            inputAttachments = next.inputAttachments,
            targetSessionId = sessionId,
            isAutoTrigger = next.isAutoTrigger,
            persistUserMessage = next.persistUserMessage,
            messageId = next.id
        ) ?: return
        _queuedRequests.update { it + (
            sessionId to queue.filterNot { it.id == next.id }
        ) }
        publishQueueChanged(sessionId)
    }

    /** 命令执行结束后的接续（斜杠命令在聊天页执行，结束后通知运行器消费队列）。 */
    internal fun AgentRunManager.onCommandFinished(sessionId: String) {
        _runningCommandSessions.update { it - sessionId }
        streamingAssistantStore.setCommandRunning(sessionId, false)
        flushPendingNotifications(sessionId)
        processNextInQueue(sessionId)
    }

    /** 登记命令占用；会话已被占用时不登记并返回 false，调用方应放弃本次命令。 */
    internal fun AgentRunManager.markCommandStarted(sessionId: String): Boolean {
        synchronized(sessionJobs) {
            if (isSessionBusy(sessionId)) return false
            _runningCommandSessions.update { it + sessionId }
        }
        streamingAssistantStore.setCommandRunning(sessionId, true)
        return true
    }

    /** 回滚前停止会话任务并清空运行态（队列、运行中工具、流式内容、压缩与重试提示）。 */
    internal fun AgentRunManager.suspendSessionForRewind(sessionId: String) {
        streamingAssistantStore.clearSession(sessionId)
        _queuedRequests.update { it + (sessionId to emptyList()) }
        agentNotificationCenter.clear(sessionId)
        sessionJobs[sessionId]?.cancel()
        sessionJobs.remove(sessionId)
        setAgentState(sessionId, AgentUIState.Idle)
        _runningTools.update { it - sessionId }
        setCompacting(sessionId, false)
        _contextUsages.update { it - sessionId }
        _compactionFailedSessions.update { it - sessionId }
        setRetryState(sessionId, null)
    }

    /** /compress：手动压缩当前会话上下文；结束后续跑队列。 */
    internal fun AgentRunManager.compactSession(sessionId: String) {
        if (!markCommandStarted(sessionId)) return
        scope.launch {
            clearStreamingAssistant(sessionId)
            setCompacting(sessionId, true)
            var failed = false
            try {
                val workflow = workflowForSession(sessionId)
                val changed = workflow.compactSession(sessionId) { event ->
                    when (event) {
                        is AgentEvent.CompactionStarted -> setCompacting(sessionId, true)
                        AgentEvent.CompactionFinished -> {
                            setCompacting(sessionId, false)
                            if (!failed) _contextUsages.value = _contextUsages.value - sessionId
                        }
                        is AgentEvent.CompactionFailed -> {
                            failed = true
                            setCompacting(sessionId, false)
                            messagePersistenceUseCase.persist(
                                sessionId = sessionId,
                                role = MessageRole.TOOL,
                                content = event.reason,
                                toolName = COMPACTION_FAILURE_TOOL_NAME,
                                isError = true
                            )
                        }
                        else -> {}
                    }
                }
                if (!failed && !changed) {
                    messagePersistenceUseCase.persist(
                        sessionId = sessionId,
                        role = MessageRole.ASSISTANT,
                        content = context.getString(R.string.agent_context_no_compaction)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FileLogger.e(AgentRunManager.TAG, "手动压缩失败: session=$sessionId", e)
                messagePersistenceUseCase.persist(
                    sessionId = sessionId,
                    role = MessageRole.ASSISTANT,
                    content = context.getString(R.string.agent_compaction_failed, e.message)
                )
            } finally {
                setCompacting(sessionId, false)
                onCommandFinished(sessionId)
            }
        }
    }

    internal fun AgentRunManager.stopAgentSession(sessionId: String) {
        val job = sessionJobs[sessionId]
        if (subAgentEventBus.release(sessionId)) {
            scope.launch {
                val sub = sessionUseCase.getSessionById(sessionId)
                val parentId = sub?.parentId
                if (parentId != null) {
                    notifyParentSubAgentStopped(
                        parentSessionId = parentId,
                        subSessionId = sessionId,
                        title = sub.title,
                        detail = context.getString(R.string.chat_subagent_stopped_detail)
                    )
                }
            }
        }
        val runningTools = _runningTools.value[sessionId]?.values?.toList() ?: emptyList()
        val pendingPermission = toolPermissionManager.pendingChatForSession(sessionId)
        val stoppedText = context.getString(R.string.agent_stopped_by_user)
        val pendingNotifs = agentNotificationCenter.pendingCount(sessionId)
        FileLogger.d(
            AgentRunManager.TAG,
            "stopAgent: sid=$sessionId runningTools=${runningTools.size} pendingPerm=${pendingPermission?.id} " +
                "pendingNotifs=$pendingNotifs state=${_agentStates.value[sessionId]}"
        )
        val stoppedAssistant = streamingAssistantStore.settlePartial(
            sessionId = sessionId,
            stoppedText = stoppedText,
            stoppedAt = System.currentTimeMillis(),
            hasRunningTools = runningTools.isNotEmpty()
        )
        stoppedAssistant?.reasoningStartMs?.let { start ->
            stoppedAssistant.reasoningEndMs?.minus(start)?.takeIf { it > 0 }?.let { duration ->
                _reasoningDurationEvents.tryEmit(ReasoningDurationEvent(stoppedAssistant.messageId, duration))
            }
        }
        job?.let { steeringInterruptJobs.remove(it) }
        if (job?.isActive == true) {
            // 先登记「取消中」再取消 job：job 结束回调里会清掉，顺序反了会漏掉这段真空期。
            _cancellingSessions.update { it + sessionId }
            job.cancel()
            scheduleStopWatchdog(sessionId, job)
        } else if (job != null && !job.isCompleted) {
            // 上一轮已经在「取消中」但迟迟没退出（典型：卡在不可中断的阻塞调用里）。
            // 用户再点一次停止时直接强制回收，否则下一条消息会永远停在「上一轮正在停止」。
            FileLogger.w(AgentRunManager.TAG, "stopAgent: sid=$sessionId 已在取消中但未结束，强制回收")
            forceReleaseSession(sessionId, job)
        }
        if (sessionJobs[sessionId]?.isActive != true) {
            setAgentState(sessionId, AgentUIState.Idle)
        }
        _runningTools.update { it - sessionId }
        setCompacting(sessionId, false)
        setRetryState(sessionId, null)
        scope.launch {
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
                    sessionId, stoppedAssistant.messageId, stoppedAssistant.content, stoppedAssistant.reasoning
                )
            }
            if (pendingPermission != null) {
                val msgId = "tool_${pendingPermission.id}"
                messagePersistenceUseCase.persist(
                    sessionId = sessionId,
                    role = MessageRole.TOOL,
                    content = stoppedText,
                    id = msgId,
                    toolCallId = pendingPermission.id,
                    toolName = pendingPermission.toolName,
                    isError = true
                )
            }
            setCompacting(sessionId, false)
            setRetryState(sessionId, null)
            processNextInQueue(sessionId)
        }
    }

    internal fun AgentRunManager.resetGoalEmptyTurns(sessionId: String) {
        goalEmptyTurnCounts.remove(sessionId)
    }

    internal fun AgentRunManager.clearContextUsage(sessionId: String) {
        _contextUsages.update { it - sessionId }
    }

    /**
     * 停止后的兜底：正常情况下 job 会立刻响应 cancel 并在 finally 里摘除自己；
     * 但如果它卡在不可中断的阻塞调用（阻塞 IO、底层没响应中断的库）里，
     * `isCompleted` 会一直是 false，会话被永久判为占用，队列里的消息再也发不出去。
     * 超过 [AgentRunManager.STOP_FORCE_RELEASE_MS] 仍未结束就强制回收，让后续消息能继续发。
     */
    internal fun AgentRunManager.scheduleStopWatchdog(sessionId: String, job: Job) {
        scope.launch {
            val finished = withTimeoutOrNull(AgentRunManager.STOP_FORCE_RELEASE_MS) {
                job.join()
                true
            } ?: false
            if (!finished) {
                FileLogger.w(
                    AgentRunManager.TAG,
                    "stopAgent: sid=$sessionId 在 ${AgentRunManager.STOP_FORCE_RELEASE_MS}ms 内仍未结束，强制回收运行态"
                )
                forceReleaseSession(sessionId, job)
            }
        }
    }

    /** 把卡死的 job 从会话上摘掉并放行队列；只回收仍是同一个 job 的会话，避免误伤新的一轮。 */
    internal fun AgentRunManager.forceReleaseSession(sessionId: String, job: Job) {
        synchronized(sessionJobs) {
            if (sessionJobs[sessionId] !== job) return
            sessionJobs.remove(sessionId)
        }
        job.cancel()
        _cancellingSessions.update { it - sessionId }
        streamingAssistantStore.abandonRun(sessionId, System.currentTimeMillis())
        _runningTools.update { it - sessionId }
        setPreparingTool(sessionId, null)
        setCompacting(sessionId, false)
        setRetryState(sessionId, null)
        setRequestQueueState(sessionId, null)
        setKeySwitchState(sessionId, null)
        setAgentState(sessionId, AgentUIState.Idle)
        processNextInQueue(sessionId)
    }

    internal fun AgentRunManager.stopAllAgents() {
        val jobs = sessionJobs.values.filter { it.isActive }
        agentNotificationCenter.clearAll()
        _queuedRequests.value = emptyMap()
        goalEmptyTurnCounts.clear()
        val activeSubIds = subAgentEventBus.activeSubSessionIds.value.toList()
        activeSubIds.forEach { subAgentEventBus.release(it) }
        activeSubIds.forEach { id ->
            if (_subAgentCards.value.containsKey(id)) {
                markSubAgentFinished(id, SubAgentCardStatus.STOPPED)
            }
            forgetSubAgent(id)
        }
        jobs.forEach { it.cancel() }
        sessionJobs.clear()
        _runningCommandSessions.value = emptySet()
        _cancellingSessions.value = emptySet()
        _agentStates.update { states -> states.mapValues { AgentUIState.Idle } }
        streamingAssistantStore.clearAll()
        _runningTools.value = emptyMap()
        _retryStates.value = emptyMap()
        releaseKeepalive()
    }

    internal fun AgentRunManager.clearSessionRuntimeState(sessionId: String) {
        streamingAssistantStore.clearSession(sessionId)
        subAgentEventBus.release(sessionId)
        forgetSubAgent(sessionId)
        agentNotificationCenter.clear(sessionId)
        _queuedRequests.update { it - sessionId }
        sessionJobs[sessionId]?.cancel()
        sessionJobs.remove(sessionId)
        _agentStates.update { it - sessionId }
        _runningTools.update { it - sessionId }
        _retryStates.update { it - sessionId }
    }
