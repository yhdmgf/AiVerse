package com.aiverse.feature.agent.presentation

import com.aiverse.feature.agent.domain.mode.CustomMode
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
import com.aiverse.feature.agent.domain.session.ExternalSessionObservation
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
import com.aiverse.feature.plugins.domain.session.PluginSessionSummary
import com.aiverse.feature.plugins.runtime.PluginChatDisplayService
import com.aiverse.feature.plugins.runtime.PluginObservationEvents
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
import com.aiverse.feature.plugins.domain.session.PluginSessionAttachment
import com.aiverse.feature.plugins.domain.session.PluginSessionGroup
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
import com.aiverse.feature.agent.presentation.run.start
import com.aiverse.feature.agent.presentation.run.stopAgentSession
import com.aiverse.feature.agent.presentation.run.stopAllAgents
import com.aiverse.feature.agent.presentation.run.suspendSessionForRewind
import com.aiverse.feature.agent.presentation.run.updateQueuedRequest

// 从 AIAgentViewModel 拆出的扩展函数：会话生命周期、队列、权限与消息操作

    internal fun AIAgentViewModel.acknowledgeRenderedAssistant(sessionId: String, messageId: String) {
        agentRunManager.acknowledgeRenderedAssistant(sessionId, messageId)
    }

    internal fun AIAgentViewModel.hasRunningSessionsInCurrentWorkspace(): Boolean =
        agentRunManager.hasActiveSessions(
            sessions.value.map { it.id } + subSessionsByParent.value.values.flatten().map { it.id }
        )

    internal fun AIAgentViewModel.readLocalFolders(): List<AIAgentViewModel.LocalFolderPref> {
        val raw = localFolderPrefs.getString(AIAgentViewModel.LOCAL_FOLDERS_KEY, null) ?: return emptyList()
        return runCatching { AIAgentViewModel.localFolderJson.decodeFromString<List<AIAgentViewModel.LocalFolderPref>>(raw) }
            .getOrElse {
                FileLogger.w(AIAgentViewModel.TAG, "本机文件夹记录解析失败", it)
                emptyList()
            }
    }

    internal fun AIAgentViewModel.saveLocalFolders(folders: List<AIAgentViewModel.LocalFolderPref>) {
        localFolderPrefs.edit()
            .putString(AIAgentViewModel.LOCAL_FOLDERS_KEY, AIAgentViewModel.localFolderJson.encodeToString(folders))
            .apply()
    }

    /** 删除当前工作区全部对话（会话与其消息），供历史记录页「删除所有」二次确认后调用。 */
    internal fun AIAgentViewModel.deleteAllHistory() = viewModelScope.launch {
        val workspace = _currentWorkspace.value
        if (workspace.isBlank()) return@launch
        withContext(Dispatchers.IO) {
            agentMessageDao.deleteByWorkspace(workspace)
            chatSessionDao.deleteByWorkspace(workspace)
        }
    }

    /** 消费插件会话请求：发送/停止由运行器处理，切会话/写草稿/删除仍由聊天页执行。 */
    internal suspend fun AIAgentViewModel.handleUiRequest(request: AgentChatRequest) {
        when (request) {
            is AgentChatRequest.Select -> selectSession(request.sessionId)
            is AgentChatRequest.SetDraft -> {
                // 插件会话激活时写本地草稿等同于切回本地会话：先退出插件状态。
                if (request.sessionId != null) leavePluginSessionForLocalSwitch()
                val target = request.sessionId ?: _currentSessionId.value ?: ensureSession()
                if (target.isBlank() || sessionUseCase.getSessionById(target) == null) return
                updateSelectedSessionId(target)
                if (request.insertAtCursor && target == _currentSessionId.value) {
                    // 当前会话：光标/选区在输入框内，ViewModel 取不到，交给输入框在原位插入；
                    // 有选区替换选区，写完光标停在插入内容末尾。
                    _draftInsertText.value = request.text
                    _draftInsertSignal.value = _draftInsertSignal.value + 1
                } else {
                    val next = if (request.append) {
                        val existing = _inputDrafts.value[target].orEmpty()
                        if (existing.isBlank()) request.text else existing.trimEnd() + "\n\n" + request.text
                    } else {
                        request.text
                    }
                    updateInputDraft(next)
                }
            }
            is AgentChatRequest.Delete -> deleteSession(request.sessionId)
            is AgentChatRequest.Send, is AgentChatRequest.Stop -> Unit
        }
    }

    internal fun AIAgentViewModel.enqueueAgentRequest(
        request: String,
        modelRequest: String = request,
        currentFile: String? = null,
        selectedCode: String? = null,
        projectRoot: String = "",
        inputImages: List<AgentImage> = emptyList(),
        inputAttachments: List<AgentAttachment> = emptyList(),
        isAutoTrigger: Boolean = false,
        persistUserMessage: Boolean = true,
        targetSessionId: String? = null
    ): Boolean {
        // 选中的插件工作流不具备附件能力时拦截发送：不消费草稿/附件，由调用方保留输入。
        if ((inputAttachments.isNotEmpty() || inputImages.isNotEmpty()) && currentSessionRejectsAttachments()) {
            return false
        }
        // 插件会话由插件自己的 Agent 循环负责：不启动本地 AgentRunManager/workflow，
        // 只把用户文本转交给 sessionSource.sendMessage / 远端流式。
        val pluginSession = _activePluginSession.value
        if (pluginSession != null) {
            // 插件会话由插件自己的 Agent 循环接管：文本与附件元信息一起交给插件。
            sendPluginMessage(pluginSession, request.ifBlank { modelRequest }, inputAttachments)
            return true
        }
        if (request.trimStart().startsWith("/")) {
            val sid = targetSessionId ?: _currentSessionId.value
            val resolved = slashCommandRegistry.resolve(request)
            if (resolved != null && sid != null) {
                runResolvedCommand(resolved, request, sid)
                return true
            }
        }
        agentRunManager.enqueueAgentRequest(
            request = request,
            modelRequest = modelRequest,
            currentFile = currentFile,
            selectedCode = selectedCode,
            projectRoot = projectRoot,
            inputImages = inputImages,
            inputAttachments = inputAttachments,
            isAutoTrigger = isAutoTrigger,
            persistUserMessage = persistUserMessage,
            targetSessionId = targetSessionId ?: _currentSessionId.value
        )
        return true
    }

    /** 从当前会话队列移除指定条目（队列面板删除按钮）。 */
    internal fun AIAgentViewModel.removeQueuedRequest(id: String) {
        _currentSessionId.value?.let { agentRunManager.removeQueuedRequest(it, id) }
    }

    /** 调整当前会话队列条目的顺序（队列面板拖拽排序）。 */
    internal fun AIAgentViewModel.moveQueuedRequest(fromIndex: Int, toIndex: Int) {
        _currentSessionId.value?.let { agentRunManager.moveQueuedRequest(it, fromIndex, toIndex) }
    }

    /** 编辑当前会话队列条目的文本（队列面板编辑）。 */
    internal fun AIAgentViewModel.updateQueuedRequest(id: String, newText: String) {
        _currentSessionId.value?.let { agentRunManager.updateQueuedRequest(it, id, newText) }
    }

    /**
     * 把当前会话队列中某条消息立即插入正在运行的轮次：从队列移除，转成用户插话通知交给
     * 运行器的统一分发——忙碌时搭车注入本批工具结果，空闲时作为新一轮用户消息发送。
     */
    internal fun AIAgentViewModel.interjectQueuedRequest(id: String) {
        _currentSessionId.value?.let { agentRunManager.interjectQueuedRequest(it, id) }
    }

    /**
     * 执行斜杠命令：先把命令文本作为用户消息落库（进入对话上下文），再按类型派发——
     * 内置命令走本地动作，技能则把其正文作为本轮指令触发 agent 回合。
     * 执行期间标记为命令占用（防新消息并行执行），结束后接续队列中排队的下一条。
     */
    internal fun AIAgentViewModel.runResolvedCommand(resolved: ResolvedCommand, input: String, sessionId: String) {
        viewModelScope.launch {
            if (!agentRunManager.markCommandStarted(sessionId)) return@launch
            try {
                messagePersistenceUseCase.persist(sessionId, MessageRole.USER, input)
                sessionUseCase.touch(sessionId, messagePersistenceUseCase.nextTimestamp())
                when (resolved) {
                    is ResolvedCommand.Action -> resolved.handler.execute(this@runResolvedCommand, resolved.args)
                    is ResolvedCommand.SkillCommand -> runSkill(resolved.skill, resolved.args)
                }
            } finally {
                agentRunManager.onCommandFinished(sessionId)
            }
        }
    }

    internal fun AIAgentViewModel.resolveToolPermission(id: String, choice: PermissionChoice) {
        toolPermissionManager.resolve(id, choice)
    }

    internal fun AIAgentViewModel.resolveUserQuestion(id: String, answer: UserQuestionAnswer) {
        askUserQuestionManager.resolve(id, answer)
    }

    /** 用户在宿主选择器中选定某项，或取消（[answer] 为 canceled）。 */
    internal fun AIAgentViewModel.resolvePicker(id: String, answer: PickerAnswer) {
        askPickerManager.resolve(id, answer)
    }

    /** 停止当前工作区所有正在运行的 AI 会话并关闭所有终端标签（切换工作区前调用）。 */
    internal fun AIAgentViewModel.stopAllAndCloseTerminal() {
        stopAllAgents()
        terminalSessionManager.tabs.value.map { it.id }.forEach { terminalSessionManager.closeTab(it) }
    }

    /** 停止当前工作区所有正在运行的 AI 会话（切换工作区前调用）。 */
    internal fun AIAgentViewModel.stopAllAgents() {
        agentRunManager.stopAllAgents()
    }

    /**
     * 主动打断当前会话正在运行的 agent：取消协程（会一并取消挂起的网络请求与容器命令进程），
     * 并把「执行中」的工具占位行收尾为「已停止」，避免悬挂的 spinner 与孤儿记录。
     */
    internal fun AIAgentViewModel.stopAgent() {
        val sessionId = _currentSessionId.value ?: return
        stopAgentSession(sessionId)
    }

    /**
     * 停止指定会话的 AI 任务（子代理停止/用户手动停止共用）。
     * 取消 job 并把未完成的流式内容落库为「已停止」；队列下一条照常执行。
     */
    internal fun AIAgentViewModel.stopAgentSession(sessionId: String) {
        val plugin = _activePluginSession.value?.takeIf { it.id == sessionId }
        if (plugin != null) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    pluginSessionSourceService.interruptSession(plugin.sourceKey, plugin.sessionId)
                    pluginRemoteRunManager.stop(sessionId)
                    loadPluginPage(plugin, null, false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _pluginSessionError.value = e.message ?: e.javaClass.simpleName
                }
            }
            return
        }
        agentRunManager.stopAgentSession(sessionId)
    }

    /**
     * 清掉一个会话的全部运行时状态（并发名额、通知队列、待发请求、job、流式/工具占位）。
     * UI 删除与 task(action="del") 共用的收尾：不清的话，取消中 job 的 finally 会对着
     * 已删除的会话补送通知或执行队列下一条——白烧一轮 LLM、往不存在的会话落孤儿消息。
     */
    internal fun AIAgentViewModel.clearSessionRuntimeState(sessionId: String) {
        agentRunManager.clearSessionRuntimeState(sessionId)
        _inputDrafts.value = _inputDrafts.value - sessionId
        persistDraftNow(sessionId, null)
    }

    /** 新建会话；工作区里已有空会话时直接切过去复用（当前会话为空则优先），避免堆积空会话。 */
    internal fun AIAgentViewModel.newSession() = viewModelScope.launch {
        // 先退出插件会话再切本地，避免把外部会话 id 当可复用空会话。
        leavePluginSessionForLocalSwitch()
        val ws = _currentWorkspace.value
        if (ws.isBlank()) return@launch
        val curId = _currentSessionId.value
        // 复用前先校验归属工作区：当前会话为空但已被改绑到别的工作区（或角色绑定落点≠当前区）时不能复用，
        // 否则新会话停在旧工作区、侧边栏看不到（与 createAndSelectSession 的切区逻辑保持一致）。
        val cur = curId?.let { sessionUseCase.getSessionById(it) }
        val reusableId = if (cur != null && cur.workspacePath == ws && sessionUseCase.isSessionEmpty(cur.id)) {
            cur.id
        } else {
            // getEmptySessionOfWorkspace 已按 ws 过滤，天然只返回当前工作区的空会话。
            sessionUseCase.getEmptySessionOfWorkspace(ws)?.id
        }
        if (reusableId != null) {
            // 显式固定了初始模式时，复用的空会话同步成该模式；「记住上次选择」不动它。
            syncExplicitDefaultMode(reusableId)
            updateSelectedSessionId(reusableId)
            return@launch
        }
        // 新会话时异步重连未连接的 MCP server，让 manageMcp 新增的配置真正生效；
        // 不阻塞会话创建——MCP 环境未就绪/超时时不能卡住「新建会话」。
        mcpManager.reconnectUnconnectedAsync()
        createAndSelectSession(ws)
    }

    internal fun AIAgentViewModel.setCurrentSessionId(id: String) {

        if (_currentSessionId.value == id) return
        updateSelectedSessionId(id)
    }

    /** 为当前会话绑定/切换 Agent 工作流；null 或内置 id 表示回到内置工作流。 */
    internal fun AIAgentViewModel.setSessionWorkflow(workflowId: String?) {
        val raw = workflowId?.trim()?.takeIf { it.isNotEmpty() }
        val normalized = workflowRegistry.normalizeWorkflowId(raw)
        if (normalized != null && workflowRegistry.findDescriptor(normalized) == null) return
        val pluginSession = _activePluginSession.value
        if (pluginSession != null) {
            val descriptor = normalized?.let { workflowRegistry.findDescriptor(it) }
            // 外部会话只能绑定自己插件声明的工作流。
            if (normalized != null && descriptor?.pluginId != pluginSession.pluginId) return
            _activePluginSession.value = pluginSession.copy(workflowId = normalized)
            pluginSessionSourceService.updateWorkflowId(pluginSession.sourceKey, pluginSession.sessionId, normalized)
            return
        }
        viewModelScope.launch {
            persistLocalSessionWorkflow(normalized)
        }
    }

    /** 本地会话工作流写回；独立为 suspend 方法便于单测验证持久化行为。 */
    internal suspend fun AIAgentViewModel.persistLocalSessionWorkflow(normalized: String?) {
        val sid = _currentSessionId.value ?: return
        val session = sessionUseCase.getSessionById(sid) ?: return
        if (session.workflowId == normalized) return
        sessionUseCase.updateWorkflow(sid, normalized, workflowState = null)
    }

    /** 当前会话（本地或外部插件会话）是否声明了插件附件读取工作流。 */
    internal fun AIAgentViewModel.currentSessionUsesPluginAttachmentWorkflow(): Boolean {
        val pluginSession = _activePluginSession.value
        val workflowId = pluginSession?.let(::validPluginWorkflowId)
            ?: if (pluginSession == null) currentSessionState.value?.workflowId else null
        if (workflowId.isNullOrBlank()) return false
        return com.aiverse.feature.agent.domain.workflow.PluginAttachmentPolicy
            .usesAttachmentWorkflow(workflowRegistry.findDescriptor(workflowId))
    }

    /** 当前会话明确选中了不支持附件的插件工作流时应在附件入口/入队前拒绝，保留输入草稿。 */
    internal fun AIAgentViewModel.currentSessionRejectsAttachments(): Boolean {
        val pluginSession = _activePluginSession.value
        val workflowId = pluginSession?.let(::validPluginWorkflowId)
            ?: if (pluginSession == null) currentSessionState.value?.workflowId else null
        if (workflowId.isNullOrBlank()) return false
        val descriptor = workflowRegistry.findDescriptor(workflowId) ?: return pluginSession == null
        return com.aiverse.feature.agent.domain.workflow.PluginAttachmentPolicy
            .rejectsWorkflowAttachments(descriptor)
    }

    internal fun AIAgentViewModel.validPluginWorkflowId(session: PluginSessionSummary): String? {
        val id = session.workflowId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val descriptor = workflowRegistry.findDescriptor(id) ?: return null
        return id.takeIf { descriptor.pluginId == session.pluginId }
    }

    internal fun AIAgentViewModel.setSessionMode(mode: AgentMode) {
        val pluginSession = _activePluginSession.value
        if (pluginSession != null) {
            val previous = pluginSession.mode?.let { runCatching { AgentMode.valueOf(it) }.getOrNull() } ?: AgentMode.BUILD
            if (previous == mode) return
            _activePluginSession.value = pluginSession.copy(mode = mode.name)
            viewModelScope.launch {
                chatObservationEvents.modeChanged(
                    pluginSession.id,
                    previous.name,
                    mode.name,
                    source = "user",
                    workspacePath = _currentWorkspace.value,
                    external = ExternalSessionObservation(pluginSession.pluginId, pluginSession.sourceKey)
                )
            }
            return
        }
        val sid = _currentSessionId.value ?: return
        viewModelScope.launch {
            val session = sessionUseCase.getSessionById(sid)
            val previous = session?.mode
                ?.let { runCatching { AgentMode.valueOf(it) }.getOrNull() } ?: AgentMode.BUILD
            // 自定义模式的基础模式可能恰好等于用户点选的内置模式，这时仍要清掉 customModeId 才算真正切回内置模式。
            if (previous == mode && session?.customModeId == null) return@launch
            sessionUseCase.updateMode(sid, mode.name)
            chatObservationEvents.modeChanged(sid, previous.name, mode.name, source = "user")
            // 只有用户在工具栏的主动切换才计入「上次选择」；AI 经 planMode 进出 PLAN 与 goal 强切 BUILD 都不算。
            generalSettingsRepository.rememberUserMode(mode)
            // 工作期间切换：把新模式作为系统事件投递给运行中的 agent，本轮即时生效（见 StatefulAgentWorkflow）。
            // 连续切换时队列只保留最新一次，AI 只看到最终模式而非中间状态。
            // 空闲时无需投递——下一轮开轮会按新模式注入一次提醒。
            if (agentRunManager.isSessionRunning(sid)) {
                agentNotificationCenter.enqueue(
                    sid,
                    PendingNotification(
                        kind = AgentNotificationKind.MODE_CHANGE,
                        sourceId = "user",
                        title = mode.name,
                        outcome = NotificationOutcome.COMPLETED,
                        newMode = mode
                    )
                )
            }
        }
    }

    internal fun AIAgentViewModel.setSessionCustomMode(mode: CustomMode) {
        // 插件会话只支持宿主基础模式；自定义模式作用于本地会话。
        if (_activePluginSession.value != null) return
        val sid = _currentSessionId.value ?: return
        viewModelScope.launch {
            val session = sessionUseCase.getSessionById(sid) ?: return@launch
            val previous = session.mode.let { runCatching { AgentMode.valueOf(it) }.getOrNull() } ?: AgentMode.BUILD
            if (previous == mode.baseMode && session.customModeId == mode.key) return@launch
            sessionUseCase.updateCustomMode(sid, mode.key, mode.baseMode)
            chatObservationEvents.modeChanged(sid, previous.name, mode.baseMode.name, source = "user")
            generalSettingsRepository.rememberUserMode(mode.baseMode)
            if (agentRunManager.isSessionRunning(sid)) {
                agentNotificationCenter.enqueue(
                    sid,
                    PendingNotification(
                        kind = AgentNotificationKind.MODE_CHANGE,
                        sourceId = "user",
                        title = mode.key,
                        outcome = NotificationOutcome.COMPLETED,
                        newMode = mode.baseMode
                    )
                )
            }
        }
    }

    internal fun AIAgentViewModel.setSessionReasoningEffort(effort: ReasoningEffort) {
        val pluginSession = _activePluginSession.value
        if (pluginSession != null) {
            val previous = pluginSession.reasoningEffort
            if (previous.equals(effort.name, ignoreCase = true)) return
            _activePluginSession.value = pluginSession.copy(reasoningEffort = effort.name)
            pluginSessionSourceService.updateReasoningEffort(pluginSession.sourceKey, pluginSession.sessionId, effort.name)
            viewModelScope.launch {
                chatObservationEvents.reasoningEffortChanged(
                    pluginSession.id,
                    previous,
                    effort.name,
                    workspacePath = _currentWorkspace.value,
                    external = ExternalSessionObservation(pluginSession.pluginId, pluginSession.sourceKey)
                )
            }
            return
        }
        val sid = _currentSessionId.value ?: return
        viewModelScope.launch {
            sessionUseCase.updateReasoningEffort(sid, effort.name)
            // 同步记忆到模型级默认档位，供后续新建会话沿用
            val s = sessionUseCase.getSessionById(sid)?.toDomain()
            val pid = s?.providerId
            val model = s?.model
            if (!pid.isNullOrBlank() && !model.isNullOrBlank()) {
                modelReasoningEffortRepository.set(pid, model, effort.name)
            }
        }
    }

    internal fun AIAgentViewModel.setSessionServiceTier(tier: ServiceTier) {
        val sid = _currentSessionId.value ?: return
        viewModelScope.launch {
            sessionUseCase.updateServiceTier(sid, tier.name)
        }
    }

    internal fun AIAgentViewModel.setSessionProviderModel(providerId: String, model: String) {
        val pluginSession = _activePluginSession.value
        if (pluginSession != null) {
            val expected = pluginSession.providerId?.let {
                PluginProviderIds.idOf(pluginSession.pluginId, it)
            }
            // 远程插件会话的 provider 由插件固定，不允许换；本地内存会话只记 model。
            if (pluginSession.executionMode == "remote" && providerId != expected) return
            val previous = _pluginSessionProviderModel.value
            _pluginSessionProviderModel.value = providerId to model
            _activePluginSession.value = pluginSession.copy(model = model)
            viewModelScope.launch {
                chatObservationEvents.modelChanged(
                    pluginSession.id,
                    previous.first,
                    previous.second,
                    providerId,
                    model,
                    workspacePath = _currentWorkspace.value,
                    external = ExternalSessionObservation(pluginSession.pluginId, pluginSession.sourceKey)
                )
            }
            return
        }
        val sid = _currentSessionId.value ?: return
        viewModelScope.launch {
            val previous = sessionUseCase.getSessionById(sid)
            sessionUseCase.updateProviderModel(sid, providerId, model)
            chatObservationEvents.modelChanged(
                sid,
                previous?.providerId,
                previous?.model,
                providerId,
                model
            )
            agentRunManager.clearContextUsage(sid)
            // 空会话中的选择视为「新会话默认模型」，供下次新建会话沿用
            if (sessionUseCase.isSessionEmpty(sid)) {
                defaultModelSettingsRepository.setDefaultModel(providerId, model)
            }
            convergeReasoningEffortAfterModelSwitch(sid, providerId, model)
        }
    }

    /**
     * 切换模型后让会话思考档位跟随新模型收敛：当前档位不再被新模型支持时，
     * 自动落到受支持的档位并提示一次；能力未知（中转站改名 / 自定义模型）时不强改，交给用户自选。
     *
     * 能力解析与 UI 弹层同源（[reasoningCapabilityOf]），保证「滑块能选什么」与「这里认不认当前档位」一致。
     */
    internal suspend fun AIAgentViewModel.convergeReasoningEffortAfterModelSwitch(
        sessionId: String,
        providerId: String?,
        model: String?
    ) {
        if (providerId.isNullOrBlank() || model.isNullOrBlank()) return
        val provider = aiProviderRepository.getProviderById(providerId) ?: return
        val metadata = runCatching {
            modelMetadataService.resolve(providerId, provider.type, model)
        }.getOrNull() ?: return
        val capability = reasoningCapabilityOf(provider, model, mapOf(modelMetadataKey(providerId, model) to metadata))
        // 能力未知时保留用户档位（滑块此时列全部档位），不做断言。
        if (!capability.isKnown) return
        val session = sessionUseCase.getSessionById(sessionId)?.toDomain() ?: return
        val current = session.reasoningEffort
        val supported = capability.reasoningLevelsForUi()
        if (current in supported) return
        val target = capability.preferredOnLevel() ?: ReasoningEffort.AUTO
        sessionUseCase.updateReasoningEffort(sessionId, target.name)
        _reasoningConvergedEvents.tryEmit(target)
    }

    /**
     * 用户批准计划，唤醒 workflow 继续在 BUILD 模式执行。
     * 绑定请求 id：多会话下面板展示的可能是较早挂起的请求，隐式取队列头会批错对象；
     * 过期 id（已被通知路径解决）在 Manager 侧是 no-op。
     */
    internal fun AIAgentViewModel.approvePlanAndBuild(id: String) {
        planApprovalManager.resolve(id, PlanApprovalChoice.APPROVE)
    }

    /**
     * 从侧边栏切换会话：目标会话在其他工作区时先切工作区，待工作区落点逻辑选会话时直接选中它；
     * 在当前工作区时走原有 selectSession，不触发切区重建。
     */
    internal fun AIAgentViewModel.selectSessionInWorkspace(workspacePath: String, sessionId: String) {
        if (workspacePath.isBlank() || workspacePath == _currentWorkspace.value) {
            selectSession(sessionId)
            return
        }
        pendingSessionOnWorkspaceSwitch = workspacePath to sessionId
        setWorkspace(workspacePath)
    }

    internal fun AIAgentViewModel.selectSession(id: String) {
        val pluginSession = _activePluginSession.value
        if (pluginSession != null) {
            leavePluginSessionForLocalSwitch()
            // 目标就是插件外部 id：已经退出插件模式，恢复到进入前的本地会话即可。
            if (id == pluginSession.id) return
        }
        if (_currentSessionId.value == id) return
        updateSelectedSessionId(id)
    }

    internal fun AIAgentViewModel.deleteSessions(ids: Set<String>) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        val allDeletedIds = mutableSetOf<String>()
        ids.forEach { id ->
            val deletedSession = sessionUseCase.getSessionById(id)
            if (deletedSession?.parentId != null) {
                subAgentEventBus.release(id)
            }
            checkpointManager.clearSessionCheckpoints(id)
            val deleted = sessionUseCase.deleteSession(id)
            allDeletedIds.addAll(deleted)
        }

        allDeletedIds.forEach { sid ->
            clearSessionRuntimeState(sid)
        }

        if (_currentSessionId.value in allDeletedIds) {
            val ws = _currentWorkspace.value
            if (ws.isBlank()) {
                updateSelectedSessionId(null)
            } else {
                val remaining = sessionUseCase.getFirstSessionOfWorkspace(ws)
                if (remaining != null) {
                    updateSelectedSessionId(remaining.id)
                } else {
                    updateSelectedSessionId(createAndUpsertSession(ws))
                }
            }
        }
    }

    internal fun AIAgentViewModel.deleteSession(id: String) = viewModelScope.launch {
        // 删掉运行中的子代理时先取它的父会话与标题（删库后就取不到了），稍后告知父代理。
        // 删的是父会话时无需通知（父会话本身也没了），但级联删掉的子会话仍要交回并发槽位。
        val deletedSession = sessionUseCase.getSessionById(id)
        val stoppedSubAgent = deletedSession?.takeIf { it.parentId != null && subAgentEventBus.release(id) }

        checkpointManager.clearSessionCheckpoints(id)
        val deletedIds = sessionUseCase.deleteSession(id)

        deletedIds.forEach { sid ->
            clearSessionRuntimeState(sid)
        }

        if (_currentSessionId.value in deletedIds) {
            val ws = _currentWorkspace.value
            if (ws.isBlank()) {
                updateSelectedSessionId(null)
            } else {
                val remaining = sessionUseCase.getFirstSessionOfWorkspace(ws)
                if (remaining != null) {
                    updateSelectedSessionId(remaining.id)
                } else {
                    updateSelectedSessionId(createAndUpsertSession(ws))
                }
            }
        }

        stoppedSubAgent?.let { sub ->
            agentRunManager.notifyParentSubAgentStopped(
                parentSessionId = sub.parentId!!,
                subSessionId = sub.id,
                title = sub.title,
                detail = context.getString(R.string.chat_subagent_deleted_detail)
            )
        }
    }

    /** UI 已展示过冲突提示，清空以免重复弹。 */
    internal fun AIAgentViewModel.clearRewindConflicts() {
        _rewindConflicts.value = emptyList()
    }

    internal fun AIAgentViewModel.openRewindMenu(messageId: String) {
        _targetRewindMessageId.value = messageId
    }

    internal fun AIAgentViewModel.dismissRewindMenu() {
        _targetRewindMessageId.value = null
    }

    internal fun AIAgentViewModel.executeRewindOption(
        messageId: String,
        option: RewindOption,
        onFillPrompt: (String, List<AgentAttachment>) -> Unit
    ) = viewModelScope.launch {
        val pluginSession = _activePluginSession.value
        if (pluginSession != null) {
            dismissRewindMenu()
            val external = ExternalSessionObservation(pluginSession.pluginId, pluginSession.sourceKey)
            val workspacePath = _currentWorkspace.value
            if (option == RewindOption.RESTORE_CODE) {
                chatObservationEvents.sessionRewound(
                    sessionId = pluginSession.id,
                    messageId = messageId,
                    option = "code",
                    workspacePath = workspacePath,
                    external = external
                )
                return@launch
            }
            val result = rewindPluginMessage(pluginSession, messageId)
            if (result != null) {
                chatObservationEvents.sessionRewound(
                    sessionId = pluginSession.id,
                    messageId = messageId,
                    option = "conversation",
                    workspacePath = workspacePath,
                    external = external
                )
                if (_currentSessionId.value == pluginSession.id) {
                    withContext(Dispatchers.Main) { onFillPrompt(result.content, result.attachments) }
                }
            }
            return@launch
        }
        val sessionId = _currentSessionId.value ?: return@launch
        dismissRewindMenu()

        // 1. 停止当前正在运行的 Agent 任务及后续排队，清空运行态
        agentRunManager.suspendSessionForRewind(sessionId)
        checkpointManager.setActiveCheckpointId(sessionId, null)

        val checkpoint = checkpointDao.getCheckpointBySessionAndMessage(sessionId, messageId)
        val targetMsgEntity = agentMessageDao.getMessageById(messageId) ?: return@launch
        if (targetMsgEntity.isCompactionMarker || targetMsgEntity.isContextSummary) return@launch
        val attachments = targetMsgEntity.toUIMessage().attachments

        var codeRestored = false
        var conversationRewound = false
        when (option) {
            RewindOption.RESTORE_CODE_AND_CONVERSATION -> {
                if (checkpoint != null) {
                    val result = checkpointManager.restoreCodeToCheckpoint(sessionId, checkpoint.id)
                    _rewindConflicts.value = result.skipped
                    codeRestored = true
                }
                messagePersistenceUseCase.rewindConversation(sessionId, targetMsgEntity.timestamp)
                conversationRewound = true
                withContext(Dispatchers.Main) { onFillPrompt(targetMsgEntity.content, attachments) }
            }
            RewindOption.RESTORE_CONVERSATION -> {
                messagePersistenceUseCase.rewindConversation(sessionId, targetMsgEntity.timestamp)
                conversationRewound = true
                withContext(Dispatchers.Main) { onFillPrompt(targetMsgEntity.content, attachments) }
            }
            RewindOption.RESTORE_CODE -> {
                if (checkpoint != null) {
                    val result = checkpointManager.restoreCodeToCheckpoint(sessionId, checkpoint.id)
                    _rewindConflicts.value = result.skipped
                    codeRestored = true
                }
            }
        }
        if (codeRestored || conversationRewound) {
            val optionName = when {
                codeRestored && conversationRewound -> "both"
                conversationRewound -> "conversation"
                else -> "code"
            }
            val workspacePath = sessionUseCase.getSessionById(sessionId)?.workspacePath ?: _currentWorkspace.value
            chatObservationEvents.sessionRewound(
                sessionId = sessionId,
                messageId = messageId,
                option = optionName,
                workspacePath = workspacePath,
                external = null
            )
        }
    }

    /** 重命名会话标题。仅更新 title，不改 updatedAt，列表顺序保持不变。 */
    internal fun AIAgentViewModel.renameSession(id: String, newTitle: String) = viewModelScope.launch {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return@launch
        sessionUseCase.updateTitle(id, trimmed)
    }

    /** 置顶/取消置顶会话。置顶后排在列表最前（置顶分组），不改 updatedAt。 */
    internal fun AIAgentViewModel.togglePinSession(id: String) = viewModelScope.launch {
        val pinned = sessions.value.find { it.id == id }?.isPinned ?: return@launch
        sessionUseCase.updatePinned(id, !pinned)
    }

    /** 导出单个会话为无密码备份格式（tar.gz），流式写入 [output]（调用方打开，本方法负责关闭）。成功回调 true，失败回调 false。 */
    internal fun AIAgentViewModel.exportSession(sessionId: String, output: OutputStream, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        try {
            backupManager.exportSession(sessionId, output)
            onResult(true)
        } catch (e: Exception) {
            FileLogger.e("AIAgentViewModel", "exportSession failed", e)
            onResult(false)
        } finally {
            runCatching { output.close() }
        }
    }

    /**
     * 批量导出会话：一次 SAF 选择位置后打成 zip，包内每条仍是单条导出的 tar.gz 格式。
     * 先写缓存临时包，全部成功后再拷到 [output]，避免中途某条失败留下半个压缩包。
     */
    internal fun AIAgentViewModel.exportSessions(sessionIds: Set<String>, output: OutputStream, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        if (sessionIds.isEmpty()) {
            onResult(false)
            return@launch
        }
        // viewModelScope 默认 Main：建临时包、写 zip、整包拷到 SAF 输出流都必须在 IO 线程，
        // 否则会话/消息一多就会卡 UI，极端情况触发 ANR。结果回调再切回主线程。
        val success = withContext(Dispatchers.IO) {
            val temp = runCatching { File.createTempFile("aiverse-sessions-", ".zip", context.cacheDir) }.getOrNull()
                ?: return@withContext false
            try {
                val allSessions = sessions.value + subSessionsByParent.value.values.flatten()
                ZipOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { zip ->
                    var index = 0
                    sessionIds.forEach { id ->
                        val title = allSessions.firstOrNull { it.id == id }?.title.orEmpty()
                        val safeTitle = title.trim()
                            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
                            .trim('_')
                            .take(60)
                            .ifBlank { "session" }
                        index++
                        val entryName = "AiVerse-session-${safeTitle}-${id.take(8)}-${index}.tar.gz"
                        zip.putNextEntry(ZipEntry(entryName))
                        try {
                            backupManager.exportSession(id, zip)
                        } finally {
                            runCatching { zip.closeEntry() }
                        }
                    }
                }
                FileInputStream(temp).use { it.copyTo(output) }
                true
            } catch (e: Exception) {
                FileLogger.e("AIAgentViewModel", "exportSessions failed", e)
                false
            } finally {
                runCatching { temp.delete() }
                runCatching { output.close() }
            }
        }
        onResult(success)
    }

    internal suspend fun AIAgentViewModel.ensureSession(): String {
        _currentSessionId.value?.let { return it }
        val ws = _currentWorkspace.value
        if (ws.isBlank()) return ""
        val id = sessionUseCase.getFirstSessionOfWorkspace(ws)?.id ?: createAndUpsertSession(ws)
        updateSelectedSessionId(id)
        return id
    }

    /** 新建会话并落库，返回 id。 */
    internal suspend fun AIAgentViewModel.createAndUpsertSession(workspacePath: String): String {
        val s = createSession(workspacePath)
        sessionUseCase.upsertSession(s)
        chatObservationEvents.sessionCreated(s.id, "user", workspacePath)
        return s.id
    }

    /** 显式固定了新会话初始模式时，把复用的空会话同步成该模式；「记住上次选择」或无变化时不动。 */
    internal suspend fun AIAgentViewModel.syncExplicitDefaultMode(sessionId: String) {
        val explicit = generalSettingsRepository.explicitSessionMode() ?: return
        val session = sessionUseCase.getSessionById(sessionId) ?: return
        val current = runCatching { AgentMode.valueOf(session.mode) }.getOrNull()
        if (current != null && current != explicit) {
            sessionUseCase.updateMode(sessionId, explicit.name)
        }
    }

    /**
     * 新建会话并选中，返回 id。新建会话一律落在传入的当前工作区：
     * 角色绑定只作为推荐值展示，不再改写会话落点（#309 弱绑定）。
     */
    internal suspend fun AIAgentViewModel.createAndSelectSession(workspacePath: String): String {
        val id = createAndUpsertSession(workspacePath)
        updateSelectedSessionId(id)
        return id
    }

    /**
     * 创建新会话并按「新会话默认模型」绑定 provider/model、按「新会话默认模式」设定初始模式；
     * 未设置默认模型时回退全局 active provider。所有新建会话的入口（冷启动、新建、删除兜底、ensureSession）都走这里。
     */
    internal suspend fun AIAgentViewModel.createSession(workspacePath: String): ChatSessionEntity {
        val workspace = workspaceRepository.workspaceForPath(workspacePath)
        val workspaceDefault = workspace?.let {
            pluginWorkspaceModelRegistry.defaultModelFor(it.instanceId.ifBlank { it.backendId }, it.id)
        }
        val providerId = workspaceDefault?.providerId?.takeIf { it.isNotBlank() }
            ?: defaultModelSettingsRepository.getDefaultProviderId().takeIf { it.isNotBlank() }
        val model = workspaceDefault?.model?.takeIf { it.isNotBlank() }
            ?: defaultModelSettingsRepository.getDefaultModel().takeIf { it.isNotBlank() }
        val effort = if (providerId != null && model != null) {
            modelReasoningEffortRepository.get(providerId, model) ?: ReasoningEffort.MEDIUM.name
        } else {
            ReasoningEffort.MEDIUM.name
        }
        val roleId = defaultRoleSettingsRepository.getDefaultRoleId()
        // 角色绑定工作区降级为推荐值：新建会话一律跟当前工作区，不再被绑定拽走（#309）。
        // 角色与工作区两个入口互不干扰；需要换区由用户自己切工作区。
        return sessionUseCase.newSessionEntity(
            workspacePath = workspacePath,
            providerId = providerId,
            model = model,
            reasoningEffort = effort,
            roleId = roleId,
            mode = generalSettingsRepository.newSessionMode()
        )
    }

    internal fun AIAgentViewModel.updateMessageContent(messageId: String, newContent: String) = viewModelScope.launch {
        val pluginSession = _activePluginSession.value
        if (pluginSession != null) {
            if (editPluginMessage(messageId, newContent)) {
                chatObservationEvents.messageEdited(
                    sessionId = pluginSession.id,
                    messageId = messageId,
                    content = newContent,
                    workspacePath = _currentWorkspace.value,
                    external = ExternalSessionObservation(pluginSession.pluginId, pluginSession.sourceKey)
                )
            }
            return@launch
        }
        try {
            val message = agentMessageDao.getMessageById(messageId)
            messagePersistenceUseCase.updateContent(messageId, newContent)
            if (message != null && message.content != newContent) {
                val workspacePath = sessionUseCase.getSessionById(message.sessionId)?.workspacePath
                    ?: _currentWorkspace.value
                chatObservationEvents.messageEdited(
                    sessionId = message.sessionId,
                    messageId = messageId,
                    content = null,
                    workspacePath = workspacePath,
                    external = null
                )
            }
        } catch (e: Exception) {
            FileLogger.e(AIAgentViewModel.TAG, "更新消息失败", e)
        }
    }

    /**
     * 粘住 / 取消粘住一条消息（#807）。上限与幂等由 DAO 事务兜底；插件会话不提供粘住。
     * [onResult] 回传是否成功（达到 8 条上限或消息已不存在时为 false）。
     */
    internal fun AIAgentViewModel.setMessagePinned(
        messageId: String,
        pinned: Boolean,
        onResult: (Boolean) -> Unit = {}
    ) = viewModelScope.launch {
        if (_activePluginSession.value != null) {
            onResult(false)
            return@launch
        }
        try {
            val message = agentMessageDao.getMessageById(messageId)
            if (message == null) {
                onResult(false)
                return@launch
            }
            val ok = if (pinned) {
                val role = runCatching { MessageRole.valueOf(message.role) }.getOrNull()
                val eligible = (role == MessageRole.USER || role == MessageRole.ASSISTANT) &&
                    !message.isCompactionMarker && !message.isContextSummary &&
                    !(role == MessageRole.USER && message.content.startsWith(BACKGROUND_NOTIFICATION_PREFIX))
                eligible && agentMessageDao.pinMessageIfUnderLimit(
                    sessionId = message.sessionId,
                    messageId = messageId,
                    maxPinned = MAX_PINNED_MESSAGES
                )
            } else {
                agentMessageDao.updateMessagePinned(messageId, message.sessionId, false) > 0
            }
            onResult(ok)
        } catch (e: Exception) {
            FileLogger.e(AIAgentViewModel.TAG, "更新消息粘住状态失败", e)
            onResult(false)
        }
    }

    internal fun AIAgentViewModel.deleteMessage(messageId: String) = viewModelScope.launch {
        val pluginSession = _activePluginSession.value
        if (pluginSession != null) {
            val deletedIds = deletePluginMessage(messageId)
            if (!deletedIds.isNullOrEmpty()) {
                chatObservationEvents.messagesDeleted(
                    sessionId = pluginSession.id,
                    messageIds = deletedIds,
                    workspacePath = _currentWorkspace.value,
                    external = ExternalSessionObservation(pluginSession.pluginId, pluginSession.sourceKey)
                )
            }
            return@launch
        }
        try {
            val msg = agentMessageDao.getMessageById(messageId)
            val deletedIds = if (msg != null && msg.role == MessageRole.USER.name) {
                listOf(msg.id) + agentMessageDao.getMessageIdsAfterTimestamp(msg.sessionId, msg.timestamp)
            } else {
                listOfNotNull(msg?.id)
            }
            if (msg != null && msg.role == MessageRole.USER.name) {
                agentMessageDao.deleteMessagesAfterTimestamp(msg.sessionId, msg.timestamp)
            }
            agentMessageDao.deleteMessageById(messageId)
            if (msg != null) {
                val workspacePath = sessionUseCase.getSessionById(msg.sessionId)?.workspacePath
                    ?: _currentWorkspace.value
                chatObservationEvents.messagesDeleted(
                    sessionId = msg.sessionId,
                    messageIds = deletedIds,
                    workspacePath = workspacePath,
                    external = null
                )
            }
        } catch (e: Exception) {
            FileLogger.e(AIAgentViewModel.TAG, "删除消息失败", e)
        }
    }

    /**
     * 从指定消息处分叉新会话：复制该消息（含）之前的全部消息，标题「Fork of 原标题」，
     * 复制 provider/model/mode/思考档位/目标等配置，token 计数按复制消息重算，不复制
     * checkpoint/todo/LLM 调用记录（分叉是干净副本），完成后切换到新会话。
     *
     * 截断点按 timestamp 取前缀，与 rewind 同口径；被上下文压缩吞掉的旧消息 UI 不展示、
     * 选不中，分叉点必在压缩摘要之后，摘要行按时间戳自然随副本带走，回放上下文完整。
     */
    internal fun AIAgentViewModel.forkFromMessage(messageId: String) = viewModelScope.launch {
        val sourceId = _currentSessionId.value ?: return@launch
        try {
            val target = agentMessageDao.getMessageById(messageId) ?: return@launch
            if (target.sessionId != sourceId) return@launch
            if (target.isCompactionMarker || target.isContextSummary) return@launch
            val source = chatSessionDao.getById(sourceId) ?: return@launch

            val copied = trimIncompleteTurnTail(
                agentMessageDao.getMessagesBySessionOnce(sourceId).filter { it.timestamp <= target.timestamp }
            )
            if (copied.isEmpty()) return@launch

            val now = System.currentTimeMillis()
            val fork = source.copy(
                id = UUID.randomUUID().toString(),
                title = context.getString(R.string.chat_fork_title, source.title),
                createdAt = now,
                updatedAt = now,
                goalTurnCount = 0,
                goalStartInputTokens = 0,
                goalStartOutputTokens = 0,
                totalInputTokens = copied.sumOf { it.inputTokens },
                totalOutputTokens = copied.sumOf { it.outputTokens },
                lastInputTokens = 0,
                isPinned = false,
                parentId = null,
                subagentType = null
            )
            chatSessionDao.upsert(fork)
            agentMessageDao.insertAll(
                copied.map {
                    it.copy(id = UUID.randomUUID().toString(), sessionId = fork.id, isPinned = false)
                }
            )
            selectSession(fork.id)
        } catch (e: Exception) {
            FileLogger.e(AIAgentViewModel.TAG, "分叉会话失败", e)
        }
    }

    /**
     * 截齐尾部不完整的轮次：末尾是 TOOL 行（配对的 assistant 工具调用被截走）或带
     * toolCalls 的 ASSISTANT 行（工具结果在截断点之后）时从末尾逐行丢弃，保证副本
     * 以完整轮次收尾——否则回放时出现悬挂 tool_use，Anthropic 等端点会直接 400。
     */
    internal fun AIAgentViewModel.trimIncompleteTurnTail(messages: List<AgentMessageEntity>): List<AgentMessageEntity> {
        var result = messages
        while (result.isNotEmpty()) {
            val last = result.last()
            val incomplete = last.role == MessageRole.TOOL.name ||
                (last.role == MessageRole.ASSISTANT.name && !last.toolCallsJson.isNullOrBlank())
            if (!incomplete) break
            result = result.dropLast(1)
        }
        return result
    }
