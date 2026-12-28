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

// 从 AgentRunManager 拆出的扩展函数：子代理生命周期与消息投递

    internal fun AgentRunManager.markSubAgentRunning(subSessionId: String, parentSessionId: String? = null) {
        scope.launch {
            val session = runCatching { sessionUseCase.getSessionById(subSessionId) }.getOrNull()
            _subAgentCards.update { it + (
                subSessionId to SubAgentCardState(
                    subSessionId = subSessionId,
                    agentName = session?.subagentType?.takeIf { it.isNotBlank() && it != "subagent" },
                    title = session?.title.orEmpty(),
                    status = SubAgentCardStatus.RUNNING,
                    startedAt = System.currentTimeMillis(),
                    parentSessionId = parentSessionId ?: session?.parentId
                )
                ) }
        }
    }

    internal fun AgentRunManager.markSubAgentFinished(
        subSessionId: String,
        status: SubAgentCardStatus,
        digest: SubAgentDigest? = null
    ) {
        val previous = _subAgentCards.value[subSessionId]
        val startedAt = previous?.startedAt ?: System.currentTimeMillis()
        _subAgentCards.update { it + (
            subSessionId to SubAgentCardState(
                subSessionId = subSessionId,
                agentName = previous?.agentName,
                title = previous?.title.orEmpty(),
                status = status,
                excerpt = digest?.excerpt ?: previous?.excerpt,
                changedFiles = digest?.changedFiles?.takeIf { it.isNotEmpty() } ?: previous?.changedFiles.orEmpty(),
                elapsedMs = System.currentTimeMillis() - startedAt,
                startedAt = startedAt,
                parentSessionId = previous?.parentSessionId
            )
            ) }
        _subAgentCards.update { all ->
            if (all.size <= AgentRunManager.MAX_SUBAGENT_CARDS) all
            else all.entries.sortedByDescending { it.value.startedAt }
                .take(AgentRunManager.MAX_SUBAGENT_CARDS).associate { it.key to it.value }
        }
    }

    internal suspend fun AgentRunManager.spawnSubAgentWorkflow(event: SubAgentEvent) {
        val parentSession = sessionUseCase.getSessionById(event.parentSessionId)
        if (parentSession == null) {
            FileLogger.w(AgentRunManager.TAG, "子代理父会话不存在: ${event.parentSessionId}")
            subAgentEventBus.release(event.subSessionId)
            return
        }
        if (sessionUseCase.getSessionById(event.subSessionId) == null) {
            FileLogger.w(AgentRunManager.TAG, "子代理会话已被删除，跳过启动: ${event.subSessionId}")
            subAgentEventBus.release(event.subSessionId)
            return
        }
        if (sessionJobs[event.subSessionId]?.isActive == true) return

        executeAgentRequestStream(
            request = event.detail,
            projectRoot = parentSession.workspacePath,
            targetSessionId = event.subSessionId,
            skipTitleUpdate = true
        )
    }

    internal fun AgentRunManager.enqueueSubAgentNotification(event: SubAgentEvent) {
        scope.launch {
            val title = sessionUseCase.getSessionById(event.subSessionId)?.title ?: "子代理"
            val digest = if (event.type == SubAgentEventType.COMPLETED) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        SubAgentDigester.digest(agentMessageDao.getMessagesBySessionOnce(event.subSessionId))
                    }
                        .onFailure { FileLogger.w(AgentRunManager.TAG, "子代理结果摘要提取失败: ${event.subSessionId}", it) }
                        .getOrNull()
                }
            } else {
                null
            }
            markSubAgentFinished(
                subSessionId = event.subSessionId,
                status = if (event.type == SubAgentEventType.FAILED) {
                    SubAgentCardStatus.FAILED
                } else {
                    SubAgentCardStatus.COMPLETED
                },
                digest = digest
            )
            notifyParentSubAgentFinished(
                parentSessionId = event.parentSessionId,
                subSessionId = event.subSessionId,
                title = title,
                outcome = if (event.type == SubAgentEventType.FAILED) {
                    NotificationOutcome.FAILED
                } else {
                    NotificationOutcome.COMPLETED
                },
                detail = event.detail.takeIf { it.isNotBlank() && event.type == SubAgentEventType.FAILED },
                resultExcerpt = digest?.excerpt,
                changedFiles = digest?.changedFiles.orEmpty(),
                changedFileCount = digest?.changedFileCount,
                errorCode = event.errorCode,
                runIndex = nextSubAgentRun(event.subSessionId)
            )
        }
    }

    internal suspend fun AgentRunManager.deliverMessageToSubAgent(event: SubAgentEvent) {
        val senderTitle = sessionUseCase.getSessionById(event.parentSessionId)?.title ?: context.getString(R.string.chat_main_session_title)
        deliverAgentMessage(
            recipientSessionId = event.subSessionId,
            senderSessionId = event.parentSessionId,
            senderTitle = senderTitle,
            message = event.detail,
            fromParent = true
        )
    }

    internal suspend fun AgentRunManager.deliverMessageToParent(event: SubAgentEvent) {
        val senderTitle = sessionUseCase.getSessionById(event.subSessionId)?.title ?: "子代理"
        deliverAgentMessage(
            recipientSessionId = event.parentSessionId,
            senderSessionId = event.subSessionId,
            senderTitle = senderTitle,
            message = event.detail,
            fromParent = false
        )
    }

    internal suspend fun AgentRunManager.deliverMessageToPeer(event: SubAgentEvent) {
        val targetId = event.targetSubSessionId.takeIf { it.isNotBlank() } ?: return
        val senderTitle = sessionUseCase.getSessionById(event.subSessionId)?.title ?: "子代理"
        deliverAgentMessage(
            recipientSessionId = targetId,
            senderSessionId = event.subSessionId,
            senderTitle = senderTitle,
            message = event.detail,
            fromParent = false
        )
    }

    internal suspend fun AgentRunManager.deliverAgentMessage(
        recipientSessionId: String,
        senderSessionId: String,
        senderTitle: String,
        message: String,
        fromParent: Boolean
    ) {
        if (message.isBlank()) return
        if (sessionUseCase.getSessionById(recipientSessionId) == null) return
        val item = PendingNotification(
            kind = AgentNotificationKind.AGENT_MESSAGE,
            sourceId = senderSessionId,
            title = senderTitle,
            outcome = NotificationOutcome.COMPLETED,
            message = message,
            fromParent = fromParent
        )
        deliverSystemEvent(recipientSessionId, item)
    }

    internal suspend fun AgentRunManager.notifyParentSubAgentStopped(
        parentSessionId: String,
        subSessionId: String,
        title: String,
        detail: String
    ) {
        notifyParentSubAgentFinished(
            parentSessionId = parentSessionId,
            subSessionId = subSessionId,
            title = title,
            outcome = NotificationOutcome.STOPPED,
            detail = detail,
            runIndex = nextSubAgentRun(subSessionId)
        )
    }

    internal suspend fun AgentRunManager.notifyParentSubAgentFinished(
        parentSessionId: String,
        subSessionId: String,
        title: String,
        outcome: NotificationOutcome,
        detail: String?,
        resultExcerpt: String? = null,
        changedFiles: List<String> = emptyList(),
        changedFileCount: Int? = null,
        errorCode: String? = null,
        runIndex: Int? = null
    ) {
        val item = PendingNotification(
            kind = AgentNotificationKind.SUBAGENT,
            sourceId = subSessionId,
            title = title,
            outcome = outcome,
            detail = detail,
            resultExcerpt = resultExcerpt,
            changedFiles = changedFiles,
            changedFileCount = changedFileCount,
            errorCode = errorCode,
            runIndex = runIndex
        )
        deliverSystemEvent(parentSessionId, item)
    }

    /** 同一子代理每次终态通知分配一个递增的运行序号；父代理据此把 error 与唤醒后的 completed 对上账。 */
    internal fun AgentRunManager.nextSubAgentRun(subSessionId: String): Int =
        subAgentRunCounters.merge(subSessionId, 1) { a, b -> a + b } ?: 1

    /** 子会话已删除或全部停止时清掉运行序号，避免按 id 累计到不存在的会话上。 */
    internal fun AgentRunManager.forgetSubAgent(subSessionId: String) {
        subAgentRunCounters.remove(subSessionId)
    }

    internal fun AgentRunManager.handleBackgroundCommandFinished(event: TabFinishedEvent) {
        val sessionId = event.sourceSessionId ?: return
        val jobActive = sessionJobs[sessionId]?.isActive == true
        FileLogger.d(
            AgentRunManager.TAG,
            "handleBgFinished: eventSid=$sessionId jobActive=$jobActive state=${_agentStates.value[sessionId]}"
        )
        deliverSystemEvent(sessionId, event.toPendingNotification())
    }

    internal fun AgentRunManager.deliverSystemEvent(sessionId: String, item: PendingNotification) {
        agentNotificationCenter.enqueue(sessionId, item)
        flushPendingNotifications(sessionId)
    }

    internal fun AgentRunManager.flushPendingNotifications(sessionId: String) {
        if (isSessionBusy(sessionId)) return
        if (agentNotificationCenter.peek(sessionId).isEmpty()) return
        scope.launch { flushPendingNotificationsNow(sessionId) }
    }

    /**
     * 在当前协程内直接启动下一轮通知，确保旧轮收尾时插话通知优先于普通队列启动，
     * 避免异步 launch 与 processNextInQueue 竞争导致后一条排队消息抢先执行。
     */
    internal suspend fun AgentRunManager.flushPendingNotificationsNow(sessionId: String) {
        if (isSessionBusy(sessionId)) return
        val items = agentNotificationCenter.peek(sessionId)
        if (items.isEmpty()) return
        FileLogger.d(
            AgentRunManager.TAG,
            "flushPendingNotifications: sid=$sessionId items=${items.size} state=${_agentStates.value[sessionId]}"
        )
        val workspacePath = sessionUseCase.getSessionById(sessionId)?.workspacePath.orEmpty()
        val userMessageId = items.singleOrNull()
            ?.takeIf { it.kind == AgentNotificationKind.USER_MESSAGE }
            ?.userMessageId
        executeAgentRequestStream(
            request = AgentNotificationFormatter.buildMessage(items),
            projectRoot = workspacePath,
            targetSessionId = sessionId,
            notificationSeqs = items.map { it.seq },
            messageId = userMessageId
        )
    }
