package com.aiverse.feature.plugins.runtime

import android.content.Context
import com.aiverse.R
import com.aiverse.feature.agent.data.local.dao.AgentMessageDao
import com.aiverse.feature.agent.data.local.dao.ChatSessionDao
import com.aiverse.feature.agent.data.local.entity.AgentMessageEntity
import com.aiverse.feature.agent.data.local.entity.ChatSessionEntity
import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.agent.domain.model.ReasoningEffort
import com.aiverse.feature.agent.domain.permission.PermissionChoice
import com.aiverse.feature.agent.domain.session.AgentChatRequest
import com.aiverse.feature.agent.domain.session.AgentChatRequestBus
import com.aiverse.feature.agent.domain.session.AgentRunSnapshot
import com.aiverse.feature.agent.domain.session.AgentRunStateStore
import com.aiverse.feature.agent.domain.session.ChatObservationEvents
import com.aiverse.feature.agent.domain.session.ChatQueuePort
import com.aiverse.feature.agent.domain.session.MessagePersistenceUseCase
import com.aiverse.feature.agent.domain.session.SessionUseCase
import com.aiverse.feature.agent.domain.tool.PendingToolPermission
import com.aiverse.feature.agent.domain.tool.ToolCall
import com.aiverse.feature.agent.domain.tool.ToolPermissionManager
import com.aiverse.feature.agent.domain.tool.mode.PlanApprovalChoice
import com.aiverse.feature.agent.domain.tool.mode.PlanApprovalManager
import com.aiverse.feature.agent.domain.tool.mode.PlanApprovalRequest
import com.aiverse.feature.agent.domain.tool.question.AskUserQuestionManager
import com.aiverse.feature.agent.domain.tool.question.QuestionItem
import com.aiverse.feature.agent.domain.tool.question.QuestionOption
import com.aiverse.feature.agent.domain.tool.question.QuestionResolution
import com.aiverse.feature.agent.domain.tool.question.PendingUserQuestion
import com.aiverse.feature.agent.domain.tool.question.SingleAnswer
import com.aiverse.feature.agent.domain.tool.question.UserQuestionAnswer
import com.aiverse.feature.agent.domain.tool.picker.AskPickerManager
import com.aiverse.feature.agent.domain.tool.picker.PendingPicker
import com.aiverse.feature.agent.domain.tool.picker.PickerOption
import com.aiverse.feature.agent.presentation.AgentAttachment
import com.aiverse.feature.plugins.domain.PluginHostException
import com.aiverse.feature.plugins.domain.PluginHostPaths
import com.aiverse.feature.plugins.domain.PluginManager
import com.aiverse.feature.settings.data.repository.DefaultModelSettingsRepository
import com.aiverse.feature.settings.data.repository.GeneralSettingsRepository
import com.aiverse.feature.settings.data.repository.ModelReasoningEffortRepository
import com.aiverse.feature.workspace.data.repository.WorkspaceRepository
import com.aiverse.feature.workspace.domain.FileAccessProvider
import com.aiverse.feature.workspace.domain.PathHomeResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.net.URLConnection

/**
 * 插件会话与消息能力。读取范围限定当前工作区；发送消息仍由聊天页 ViewModel 执行，
 * 因此与手动输入共享工具授权、PLAN/AUTO 模式、hooks、通知与队列语义，不会绕过宿主审批。
 *
 * `send` / `stop` / `open` 需要聊天页 ViewModel 存活（App 主界面存在时即满足）；
 * 只创建会话或读取列表、消息不依赖 UI。
 */
@Singleton
class PluginChatService @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val pluginManager: PluginManager,
    private val workspaceRepository: WorkspaceRepository,
    private val sessionUseCase: SessionUseCase,
    private val chatSessionDao: ChatSessionDao,
    private val agentMessageDao: AgentMessageDao,
    private val defaultModelSettingsRepository: DefaultModelSettingsRepository,
    private val modelReasoningEffortRepository: ModelReasoningEffortRepository,
    private val requestBus: AgentChatRequestBus,
    private val runStateStore: AgentRunStateStore,
    private val toolPermissionManager: ToolPermissionManager,
    private val askUserQuestionManager: AskUserQuestionManager,
    private val planApprovalManager: PlanApprovalManager,
    private val askPickerManager: AskPickerManager,
    private val observationEvents: ChatObservationEvents,
    private val chatQueuePort: ChatQueuePort,
    private val messagePersistenceUseCase: MessagePersistenceUseCase,
    private val fileAccess: FileAccessProvider,
    private val homeResolver: PathHomeResolver,
    private val generalSettingsRepository: GeneralSettingsRepository,
    private val executionChannelResolver: PluginExecutionChannelResolver
) {

    /** 插件原生问答的待答表（key = 插件 + 会话 + 请求 id），用于幂等与撤回。 */
    private val questionLock = Any()
    private val pendingQuestions = LinkedHashMap<QuestionRequestKey, PendingQuestionRequest>()

    /** 已完成的问答，按 requestId 保留一小段时间做幂等回执（上游 `already_resolved`）。 */
    private val completedQuestions = LinkedHashMap<QuestionRequestKey, CompletedQuestionRequest>()

    suspend fun listSessions(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val includeSubagents = optionalBoolean(params, "includeSubagents") ?: false
        val limit = optionalInt(params, "limit", DEFAULT_LIST_LIMIT, 1, MAX_LIST_LIMIT)
        val sessions = if (includeSubagents) {
            chatSessionDao.getAllSessionsByWorkspaceOnce(workspace)
        } else {
            chatSessionDao.getRootSessionsByWorkspaceOnce(workspace)
        }.take(limit)
        return buildJsonObject {
            put("sessions", JsonArray(sessions.map { sessionJson(it) }))
        }
    }

    suspend fun createSession(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val title = optionalString(params, "title")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.also { if (it.length > MAX_TITLE_CHARS) throw paramInvalid("title too long") }
            ?: context.getString(R.string.chat_default_session_title)
        val mode = parseMode(params["mode"])
        val providerId = defaultModelSettingsRepository.getDefaultProviderId().takeIf { it.isNotBlank() }
        val model = defaultModelSettingsRepository.getDefaultModel().takeIf { it.isNotBlank() }
        val effort = if (providerId != null && model != null) {
            modelReasoningEffortRepository.get(providerId, model) ?: ReasoningEffort.MEDIUM.name
        } else {
            ReasoningEffort.MEDIUM.name
        }
        val session = sessionUseCase.newSessionEntity(
            workspacePath = workspace,
            providerId = providerId,
            model = model,
            reasoningEffort = effort
        ).copy(title = title, mode = mode.name)
        sessionUseCase.upsertSession(session)
        observationEvents.sessionCreated(session.id, source = "plugin", workspacePath = workspace)
        return buildJsonObject {
            put("session", sessionJson(session))
        }
    }

    suspend fun listMessages(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val limit = optionalInt(params, "limit", DEFAULT_MESSAGE_LIMIT, 1, MAX_MESSAGE_LIMIT)
        val before = optionalLong(params, "before")
        val after = optionalLong(params, "after")
        if (before != null && after != null) throw paramInvalid("before and after are mutually exclusive")

        // 多取一条用于判断是否还有更早/更多消息；返回前按时间正序。
        val rows = agentMessageDao.getMessagesPageDescending(
            sessionId = session.id,
            before = before,
            after = after,
            limit = limit + 1
        )
        val hasMoreRows = rows.size > limit
        var usedChars = 0
        var truncatedByBudget = false
        val kept = mutableListOf<AgentMessageEntity>()
        for (message in rows.take(limit)) {
            val cost = message.content.length + (message.toolName?.length ?: 0) +
                (message.reasoning?.length ?: 0) + (message.toolCallsJson?.length ?: 0) +
                (message.attachmentsJson?.length ?: 0)
            if (kept.isNotEmpty() && usedChars + cost > MAX_LISTED_MESSAGE_CHARS) {
                truncatedByBudget = true
                break
            }
            kept.add(message)
            usedChars += cost
        }
        return buildJsonObject {
            put("sessionId", session.id)
            put("messages", JsonArray(kept.asReversed().map { messageJson(it) }))
            put("hasMore", hasMoreRows || truncatedByBudget)
        }
    }

    suspend fun sendMessage(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val text = PluginHostPaths.requireString(params, "text")
        if (text.isBlank()) throw paramInvalid("text is blank")
        if (text.length > MAX_MESSAGE_CHARS) throw paramInvalid("text too long")
        val messageId = UUID.randomUUID().toString()
        val interject = optionalBoolean(params, "interject") ?: false
        submit(
            AgentChatRequest.Send(
                sessionId = session.id,
                text = text,
                workspacePath = session.workspacePath,
                messageId = messageId,
                interject = interject
            )
        )
        return buildJsonObject {
            put("sessionId", session.id)
            put("messageId", messageId)
            put("accepted", true)
        }
    }

    suspend fun listQueuedMessages(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val queued = chatQueuePort.list(session.id)
        return buildJsonObject {
            put("sessionId", session.id)
            put("messages", JsonArray(queued.map { item ->
                buildJsonObject {
                    put("messageId", item.id)
                    put("text", item.text)
                    put("createdAt", item.createdAt)
                    put("position", item.position)
                }
            }))
        }
    }

    suspend fun cancelMessage(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val all = optionalBoolean(params, "all") ?: false
        val messageId = optionalString(params, "messageId")?.trim()?.takeIf { it.isNotEmpty() }
        if (!all && messageId == null) throw paramInvalid("messageId or all is required")
        val cancelled = if (all) {
            chatQueuePort.cancelAll(session.id)
        } else if (chatQueuePort.cancel(session.id, messageId!!)) {
            1
        } else {
            throw PluginHostException("MESSAGE_NOT_FOUND", "queued message not found: $messageId")
        }
        return buildJsonObject {
            put("sessionId", session.id)
            put("cancelled", cancelled)
        }
    }

    suspend fun editMessage(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val messageId = PluginHostPaths.requireString(params, "messageId").trim()
        val text = PluginHostPaths.requireString(params, "text")
        if (text.isBlank()) throw paramInvalid("text is blank")
        if (text.length > MAX_MESSAGE_CHARS) throw paramInvalid("text too long")
        if (chatQueuePort.edit(session.id, messageId, text)) {
            return buildJsonObject {
                put("sessionId", session.id)
                put("messageId", messageId)
                put("queued", true)
                put("ok", true)
            }
        }
        val message = agentMessageDao.getMessageById(messageId)
            ?.takeIf { it.sessionId == session.id }
            ?: throw PluginHostException("MESSAGE_NOT_FOUND", "message not found: $messageId")
        if (!message.role.equals("USER", ignoreCase = true)) {
            throw PluginHostException("MESSAGE_NOT_EDITABLE", "only user messages can be edited")
        }
        messagePersistenceUseCase.updateContent(messageId, text)
        messagePersistenceUseCase.invalidateHistory(session.id)
        observationEvents.messageEdited(
            sessionId = session.id,
            messageId = messageId,
            content = null,
            workspacePath = session.workspacePath
        )
        return buildJsonObject {
            put("sessionId", session.id)
            put("messageId", messageId)
            put("queued", false)
            put("ok", true)
        }
    }

    suspend fun sendFile(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val path = PluginHostPaths.requireString(params, "path").trim()
        if (path.isBlank()) throw paramInvalid("path is blank")
        val name = optionalString(params, "name")?.trim()?.takeIf { it.isNotEmpty() }
        val mimeType = optionalString(params, "mimeType")?.trim()?.takeIf { it.isNotEmpty() }
        val maxBytes = generalSettingsRepository.sendFileMaxSizeMb() * 1024L * 1024L
        data class StagedFile(
            val localFile: File,
            val fileName: String,
            val size: Long,
            val deleteAfterUse: Boolean
        )
        val staged = executionChannelResolver.withChannel(params["channel"]) { context ->
            withContext(Dispatchers.IO) {
                val sourceAccess = fileAccess
                val resolvedPath = PluginHostPaths(
                    fileAccess = sourceAccess,
                    homeResolver = homeResolver,
                    workspaceRoot = { context.workspaceRoot },
                    pluginId = pluginId
                ).resolveForAccess(path)
                if (!sourceAccess.exists(resolvedPath) || !sourceAccess.isFile(resolvedPath)) {
                    throw PluginHostException("NOT_FOUND", "not a file: $path")
                }
                val size = sourceAccess.fileSize(resolvedPath)
                if (size > maxBytes) throw PluginHostException("TOO_LARGE", "file too large: $path")
                StagedFile(
                    localFile = sourceAccess.copyToLocal(resolvedPath),
                    fileName = sanitizeFileName(name ?: path.substringAfterLast('/').ifBlank { "file" }),
                    size = size,
                    deleteAfterUse = context.isRemote
                )
            }
        }
        val targetPath = uniqueAttachmentPath(fileAccess, staged.fileName)
        val effectiveMime = mimeType ?: guessMimeType(staged.fileName)
        try {
            withContext(Dispatchers.IO) {
                staged.localFile.inputStream().use { input ->
                    fileAccess.writeStream(targetPath, input, overwrite = true)
                }
            }
        } finally {
            if (staged.deleteAfterUse) staged.localFile.delete()
        }
        val attachment = AgentAttachment(
            fileName = staged.fileName,
            containerPath = targetPath,
            localPath = fileAccess.copyToLocal(targetPath).absolutePath,
            mimeType = effectiveMime,
            sizeBytes = staged.size,
            isImage = effectiveMime.startsWith("image/")
        )
        val text = optionalString(params, "text")?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.plugin_chat_received_file, attachment.fileName, attachment.containerPath)
        val messageId = UUID.randomUUID().toString()
        submit(
            AgentChatRequest.Send(
                sessionId = session.id,
                text = text,
                workspacePath = session.workspacePath,
                messageId = messageId,
                attachments = listOf(attachment)
            )
        )
        return buildJsonObject {
            put("sessionId", session.id)
            put("messageId", messageId)
            put("fileName", attachment.fileName)
            put("path", attachment.containerPath)
            put("sizeBytes", attachment.sizeBytes)
            put("accepted", true)
        }
    }

    suspend fun setDraft(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = optionalString(params, "sessionId")?.trim()?.takeIf { it.isNotEmpty() }
        if (sessionId != null) requireSession(sessionId, workspace)
        val text = optionalString(params, "text") ?: throw paramInvalid("text required")
        if (text.length > MAX_MESSAGE_CHARS) throw paramInvalid("text too long")
        val append = optionalBoolean(params, "append") ?: false
        val insertAtCursor = optionalString(params, "at")?.trim() == "cursor"
        submit(AgentChatRequest.SetDraft(sessionId, text, append, insertAtCursor))
        return buildJsonObject {
            sessionId?.let { put("sessionId", it) }
            put("accepted", true)
        }
    }

    /**
     * 宿主单选选择器（`askUser.pick`，issue #483）：插件给出标题与选项，宿主渲染单选面板，
     * 选中后回传选项 id；取消 / 未决场景回 `canceled: true`，不向插件抛 reject。
     */
    suspend fun askPick(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val requestedVersion = (params["version"] as? JsonPrimitive)?.longOrNull ?: 1L
        if (requestedVersion > PICK_PROTOCOL_VERSION) {
            return buildJsonObject { put("status", "UNSUPPORTED") }
        }
        val title = optionalString(params, "title")?.trim().orEmpty().ifBlank { "Select" }
        if (title.length > MAX_PICK_TITLE) throw paramInvalid("title too long")
        val rawOptions = params["options"] as? JsonArray
            ?: throw paramInvalid("options must be an array")
        if (rawOptions.isEmpty()) throw paramInvalid("options must not be empty")
        if (rawOptions.size > MAX_PICK_OPTIONS) throw paramInvalid("too many options")
        val options = rawOptions.map { element ->
            val obj = element as? JsonObject ?: throw paramInvalid("option must be an object")
            val id = PluginHostPaths.requireString(obj, "id").trim()
            if (id.isEmpty() || id.length > 100) throw paramInvalid("option id invalid")
            val label = PluginHostPaths.requireString(obj, "label").trim()
            if (label.isEmpty() || label.length > 200) throw paramInvalid("option label invalid")
            val description = (obj["description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (description.length > 500) throw paramInvalid("option description too long")
            PickerOption(id, label, description)
        }
        if (options.map { it.id }.distinct().size != options.size) {
            throw paramInvalid("duplicate option id")
        }
        val requestId = "plugin-pick-${UUID.randomUUID()}"
        val request = PendingPicker(requestId, title, options, sessionId = session.id, pluginId = pluginId)
        val answer = askPickerManager.awaitPick(request)
        return buildJsonObject {
            if (answer.canceled) {
                put("canceled", true)
            } else {
                answer.selected?.let { put("selected", it) }
            }
        }
    }

    /**
     * 插件向用户发起原生结构化问答（`host.sessions.requestQuestion`）。
     *
     * 协议约定：`requestId` 幂等、`questions` 支持一次多问、`timeoutMs` 超时、
     * 结果按 `status`（answered / cancelled / dismissed / timeout）返回，不向插件抛 reject。
     * 卡片复用模型侧同一套 [AskUserQuestionManager] 与面板，因此天然按会话过滤、队首回填。
     */
    suspend fun requestQuestion(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        // 上游插件传的是 `sourceKey|sessionId` 复合 id，这里取后半段落到本机会话。
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim().substringAfterLast('|')
        val session = requireSession(sessionId, workspace)
        val requestId = parseQuestionRequestId(params)
        val questions = parseQuestionItems(params["questions"])
        val timeoutMs = parseQuestionTimeout(params)
        val key = QuestionRequestKey(pluginId, session.id, requestId)
        val localId = "plugin-ask-${UUID.randomUUID()}"
        synchronized(questionLock) {
            pruneCompletedQuestions()
            completedQuestions[key]?.let { done ->
                return buildJsonObject {
                    put("requestId", requestId)
                    put("sessionId", session.id)
                    put("status", STATUS_ALREADY_RESOLVED)
                    put("previousStatus", done.status.wire)
                    done.reason?.let { put("reason", it) }
                }
            }
            if (pendingQuestions.containsKey(key)) {
                throw PluginHostException(
                    "REQUEST_EXISTS",
                    "question request is already waiting: $requestId"
                )
            }
            if (pendingQuestions.values.count { it.sessionId == session.id } >= MAX_PENDING_QUESTIONS) {
                throw PluginHostException("QUESTION_LIMIT", "too many pending questions")
            }
            pendingQuestions[key] = PendingQuestionRequest(localId = localId, sessionId = session.id)
        }
        var lastStatus = QuestionStatus.DISMISSED
        try {
            val answer = withTimeoutOrNull(timeoutMs) {
                askUserQuestionManager.awaitAnswer(
                    PendingUserQuestion(id = localId, questions = questions, sessionId = session.id)
                )
            }
            val status = when {
                answer == null -> QuestionStatus.TIMEOUT
                answer.resolution == QuestionResolution.SUBMITTED -> QuestionStatus.ANSWERED
                answer.resolution == QuestionResolution.SUPPLEMENT -> QuestionStatus.DISMISSED
                else -> QuestionStatus.CANCELLED
            }
            lastStatus = status
            return buildJsonObject {
                put("requestId", requestId)
                put("sessionId", session.id)
                put("status", status.wire)
                if (status == QuestionStatus.ANSWERED && answer != null) {
                    put(
                        "answers",
                        JsonArray(
                            answer.answers.map { item ->
                                buildJsonObject {
                                    put("question", item.question)
                                    put("selected", JsonArray(item.selected.map { JsonPrimitive(it) }))
                                    item.customText?.let { put("customText", it) }
                                }
                            }
                        )
                    )
                }
                if (status == QuestionStatus.CANCELLED) put("reason", REASON_REQUEST_CANCELLED)
            }
        } finally {
            synchronized(questionLock) {
                pendingQuestions.remove(key)
                completedQuestions[key] = CompletedQuestionRequest(
                    status = lastStatus,
                    reason = if (lastStatus == QuestionStatus.CANCELLED) REASON_REQUEST_CANCELLED else null,
                    at = System.currentTimeMillis()
                )
                while (completedQuestions.size > MAX_COMPLETED_QUESTIONS) {
                    completedQuestions.remove(completedQuestions.keys.first())
                }
            }
        }
    }

    /** 插件撤回尚未回答的提问（`host.sessions.cancelQuestion`）。 */
    suspend fun cancelQuestion(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim().substringAfterLast('|')
        val session = requireSession(sessionId, workspace)
        val requestId = parseQuestionRequestId(params)
        val key = QuestionRequestKey(pluginId, session.id, requestId)
        val pending = synchronized(questionLock) { pendingQuestions[key] }
        return buildJsonObject {
            put("requestId", requestId)
            put("sessionId", session.id)
            if (pending == null) {
                put("status", "not_found")
                put("cancelled", false)
            } else {
                askUserQuestionManager.resolve(
                    pending.localId,
                    UserQuestionAnswer(answers = emptyList(), resolution = QuestionResolution.IGNORED)
                )
                put("status", QuestionStatus.CANCELLED.wire)
                put("cancelled", true)
            }
        }
    }

    suspend fun stop(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        submit(AgentChatRequest.Stop(session.id))
        return buildJsonObject {
            put("sessionId", session.id)
            put("accepted", true)
        }
    }

    suspend fun openSession(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        submit(AgentChatRequest.Select(session.id))
        return buildJsonObject {
            put("sessionId", session.id)
            put("accepted", true)
        }
    }

    suspend fun getSession(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        return buildJsonObject { put("session", sessionJson(session)) }
    }

    /** 插件侧切换会话模型；不传 providerId 时按模型名在当前提供商里找。 */
    suspend fun setModel(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val providerId = PluginHostPaths.requireString(params, "providerId").trim()
        val model = PluginHostPaths.requireString(params, "model").trim()
        if (providerId.isEmpty()) throw paramInvalid("providerId is blank")
        if (model.isEmpty()) throw paramInvalid("model is blank")
        sessionUseCase.updateModel(session.id, providerId, model)
        return buildJsonObject {
            put("ok", true)
            put("session", sessionJson(session.copy(providerId = providerId, model = model)))
        }
    }

    suspend fun renameSession(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val title = PluginHostPaths.requireString(params, "title").trim()
        if (title.isEmpty()) throw paramInvalid("title is blank")
        if (title.length > MAX_TITLE_CHARS) throw paramInvalid("title too long")
        sessionUseCase.updateTitle(session.id, title)
        return buildJsonObject {
            put("ok", true)
            put("session", sessionJson(session.copy(title = title)))
        }
    }

    suspend fun pinSession(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val pinned = (params["pinned"] as? JsonPrimitive)?.booleanOrNull
            ?: throw paramInvalid("pinned must be a boolean")
        sessionUseCase.updatePinned(session.id, pinned)
        return buildJsonObject {
            put("ok", true)
            put("session", sessionJson(session.copy(isPinned = pinned)))
        }
    }

    suspend fun deleteSession(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        submit(AgentChatRequest.Delete(session.id))
        return buildJsonObject {
            put("sessionId", session.id)
            put("accepted", true)
        }
    }

    suspend fun getRunState(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        return buildJsonObject {
            put("sessionId", session.id)
            put("run", runJson(runStateStore.snapshot(session.id)))
            put("queuedCount", chatQueuePort.list(session.id).size)
        }
    }

    suspend fun waitForRun(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val timeoutMs = (optionalLong(params, "timeoutMs") ?: DEFAULT_WAIT_TIMEOUT_MS)
            .coerceIn(MIN_WAIT_TIMEOUT_MS, MAX_WAIT_TIMEOUT_MS)
        val snapshot = runStateStore.awaitIdle(session.id, timeoutMs)
        return buildJsonObject {
            put("sessionId", session.id)
            put("timedOut", snapshot?.running == true)
            put("run", runJson(snapshot))
        }
    }

    suspend fun listApprovals(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val tool = toolPermissionManager.pendingForSession(session.id)
        val question = askUserQuestionManager.pendingQuestion.value
            ?.takeIf { it.sessionId == session.id }
        val plan = planApprovalManager.pendingForSession(session.id)
        return buildJsonObject {
            put("sessionId", session.id)
            put("tool", tool?.let(::toolApprovalJson) ?: JsonNull)
            put("question", question?.let(::questionJson) ?: JsonNull)
            put("plan", plan?.let(::planApprovalJson) ?: JsonNull)
        }
    }

    suspend fun resolveToolApproval(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val requestId = PluginHostPaths.requireString(params, "requestId").trim()
        val pending = toolPermissionManager.pendingForSession(session.id)
            ?.takeIf { it.id == requestId }
            ?: throw PluginHostException("APPROVAL_NOT_FOUND", "tool approval not found: $requestId")
        val choice = when (PluginHostPaths.requireString(params, "choice").trim().lowercase()) {
            "once", "allow" -> PermissionChoice.ONCE
            "always" -> {
                if (pending.rememberablePatterns.isEmpty()) {
                    throw PluginHostException("NOT_REMEMBERABLE", "this approval cannot be remembered")
                }
                PermissionChoice.ALWAYS
            }
            "reject", "deny" -> PermissionChoice.REJECT
            else -> throw paramInvalid("unknown approval choice")
        }
        toolPermissionManager.resolve(requestId, choice)
        return buildJsonObject { put("ok", true) }
    }

    suspend fun resolveQuestion(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val requestId = PluginHostPaths.requireString(params, "requestId").trim()
        askUserQuestionManager.pendingQuestion.value
            ?.takeIf { it.id == requestId && it.sessionId == session.id }
            ?: throw PluginHostException("APPROVAL_NOT_FOUND", "question not found: $requestId")
        val rawAnswers = params["answers"] as? JsonArray
            ?: throw paramInvalid("answers must be an array")
        val answers = rawAnswers.map { element ->
            val item = element as? JsonObject ?: throw paramInvalid("answer must be an object")
            val question = PluginHostPaths.requireString(item, "question").trim()
            val selected = (item["selected"] as? JsonArray)?.map { value ->
                (value as? JsonPrimitive)?.contentOrNull
                    ?: throw paramInvalid("selected must contain strings")
            } ?: emptyList()
            val customText = (item["customText"] as? JsonPrimitive)?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?.also { if (it.length > MAX_CUSTOM_ANSWER_CHARS) throw paramInvalid("customText too long") }
            SingleAnswer(question = question, selected = selected, customText = customText)
        }
        askUserQuestionManager.resolve(requestId, UserQuestionAnswer(answers))
        return buildJsonObject { put("ok", true) }
    }

    suspend fun resolvePlanApproval(pluginId: String, params: JsonObject): JsonElement {
        ensureActive(pluginId)
        val workspace = requireWorkspace()
        val sessionId = PluginHostPaths.requireString(params, "sessionId").trim()
        val session = requireSession(sessionId, workspace)
        val requestId = PluginHostPaths.requireString(params, "requestId").trim()
        planApprovalManager.pendingForSession(session.id)?.takeIf { it.id == requestId }
            ?: throw PluginHostException("APPROVAL_NOT_FOUND", "plan approval not found: $requestId")
        val choice = when (PluginHostPaths.requireString(params, "choice").trim().lowercase()) {
            "approve" -> PlanApprovalChoice.APPROVE
            "refine", "reject" -> PlanApprovalChoice.REFINE
            else -> throw paramInvalid("unknown plan approval choice")
        }
        planApprovalManager.resolve(requestId, choice)
        return buildJsonObject { put("ok", true) }
    }

    private fun toolApprovalJson(pending: PendingToolPermission): JsonObject = buildJsonObject {
        put("id", pending.id)
        put("toolName", pending.toolName)
        put("title", pending.title)
        put("summary", pending.summary)
        put("details", capText(pending.details, MAX_APPROVAL_DETAIL_CHARS))
        put("argsPreview", capText(pending.argsPreview, MAX_APPROVAL_DETAIL_CHARS))
        put("sessionId", pending.sessionId)
        put("rememberablePatterns", JsonArray(pending.rememberablePatterns.map { JsonPrimitive(it) }))
        pending.rememberDisabledReason?.let { put("rememberDisabledReason", it) }
    }

    private fun questionJson(pending: PendingUserQuestion): JsonObject = buildJsonObject {
        put("id", pending.id)
        put("sessionId", pending.sessionId)
        put("questions", JsonArray(pending.questions.map { item ->
            buildJsonObject {
                put("question", item.question)
                put("header", item.header)
                put("multiSelect", item.multiSelect)
                put("options", JsonArray(item.options.map { option ->
                    buildJsonObject {
                        put("label", option.label)
                        put("description", option.description)
                    }
                }))
            }
        }))
    }

    private fun planApprovalJson(pending: PlanApprovalRequest): JsonObject = buildJsonObject {
        put("id", pending.id)
        pending.sessionId?.let { put("sessionId", it) }
        put("reason", capText(pending.reason, MAX_APPROVAL_DETAIL_CHARS))
    }

    private fun runJson(snapshot: AgentRunSnapshot?): JsonObject = buildJsonObject {
        if (snapshot == null) {
            put("running", false)
            put("status", "idle")
            return@buildJsonObject
        }
        put("running", snapshot.running)
        put("status", snapshot.status)
        snapshot.error?.let { put("error", it) }
        snapshot.startedAt?.let { put("startedAt", it) }
        snapshot.finishedAt?.let { put("finishedAt", it) }
    }

    private fun submit(request: AgentChatRequest) {
        if (!requestBus.isAttached) {
            throw PluginHostException("CHAT_UI_UNAVAILABLE", "chat UI is not available")
        }
        if (!requestBus.submit(request)) {
            throw PluginHostException("CHAT_BUSY", "chat request queue is full")
        }
    }

    private fun ensureActive(pluginId: String) {
        pluginManager.ensureLoaded()
        pluginManager.plugins.value.firstOrNull { it.id == pluginId && it.isActive }
            ?: throw PluginHostException("PLUGIN_INACTIVE", "plugin is not active: $pluginId")
    }

    private fun requireWorkspace(): String {
        val current = workspaceRepository.current.value
        if (current == null || current.path.isBlank()) {
            throw PluginHostException("WORKSPACE_UNAVAILABLE", "no active workspace")
        }
        return current.path
    }

    private suspend fun requireSession(sessionId: String, workspace: String): ChatSessionEntity {
        if (sessionId.isBlank()) throw paramInvalid("missing sessionId")
        val session = sessionUseCase.getSessionById(sessionId)
            ?: throw PluginHostException("SESSION_NOT_FOUND", "session not found: $sessionId")
        if (!sameWorkspace(session.workspacePath, workspace)) {
            throw PluginHostException("SESSION_FORBIDDEN", "session is outside the current workspace")
        }
        return session
    }

    private fun sameWorkspace(left: String, right: String): Boolean =
        left.trimEnd('/') == right.trimEnd('/')

    private fun parseMode(value: JsonElement?): AgentMode {
        val raw = (value as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase() ?: return AgentMode.BUILD
        return when (raw) {
            "build" -> AgentMode.BUILD
            "plan" -> AgentMode.PLAN
            "auto" -> AgentMode.AUTO
            else -> throw paramInvalid("unknown mode: $raw")
        }
    }

    private fun optionalString(params: JsonObject, key: String): String? {
        val raw = params[key] ?: return null
        return (raw as? JsonPrimitive)?.contentOrNull
            ?: throw paramInvalid("$key must be a string")
    }

    private fun optionalBoolean(params: JsonObject, key: String): Boolean? {
        val raw = params[key] ?: return null
        return (raw as? JsonPrimitive)?.booleanOrNull
            ?: throw paramInvalid("$key must be a boolean")
    }

    private fun optionalLong(params: JsonObject, key: String): Long? {
        val raw = params[key] ?: return null
        return (raw as? JsonPrimitive)?.longOrNull
            ?: throw paramInvalid("$key must be a number")
    }

    private fun optionalInt(params: JsonObject, key: String, default: Int, min: Int, max: Int): Int {
        val value = optionalLong(params, key) ?: return default
        return value.coerceIn(min.toLong(), max.toLong()).toInt()
    }

    private fun paramInvalid(message: String): PluginHostException =
        PluginHostException("PARAM_INVALID", message)

    private fun sessionJson(session: ChatSessionEntity): JsonObject = buildJsonObject {
        put("id", session.id)
        put("title", session.title)
        put("createdAt", session.createdAt)
        put("updatedAt", session.updatedAt)
        put("mode", session.mode.lowercase())
        put("isPinned", session.isPinned)
        session.parentId?.let { put("parentId", it) }
        session.subagentType?.let { put("subagentType", it) }
        session.providerId?.let { put("providerId", it) }
        session.model?.let { put("model", it) }
        session.goal?.let { put("goal", it) }
        session.goalStatus?.let { put("goalStatus", it.lowercase()) }
        put("reasoningEffort", session.reasoningEffort.lowercase())
        put("totalInputTokens", session.totalInputTokens)
        put("totalOutputTokens", session.totalOutputTokens)
        put("lastInputTokens", session.lastInputTokens)
    }

    private fun messageJson(message: AgentMessageEntity): JsonObject = buildJsonObject {
        put("id", message.id)
        put("role", message.role.lowercase())
        put("content", message.content)
        put("timestamp", message.timestamp)
        message.toolName?.let { put("toolName", it) }
        put("isError", message.isError)
        put("isCompacted", message.isCompacted)
        put("isContextSummary", message.isContextSummary)
        put("isCompactionMarker", message.isCompactionMarker)
        put("inputTokens", message.inputTokens)
        put("outputTokens", message.outputTokens)
        put("cachedInputTokens", message.cachedInputTokens)
        message.reasoning?.takeIf { it.isNotBlank() }?.let { reasoning ->
            val capped = capText(reasoning, MAX_REASONING_CHARS)
            put("reasoning", capped)
            if (capped.length < reasoning.length) put("reasoningTruncated", true)
        }
        parseToolCalls(message.toolCallsJson)?.let { put("toolCalls", it) }
        parseAttachments(message.attachmentsJson)?.let { put("attachments", it) }
    }

    private fun parseToolCalls(raw: String?): JsonArray? {
        if (raw.isNullOrBlank()) return null
        val calls = runCatching { JSON.decodeFromString<List<ToolCall>>(raw) }.getOrNull() ?: return null
        return JsonArray(calls.take(MAX_TOOL_CALLS).map { call ->
            buildJsonObject {
                put("id", call.id)
                put("name", call.name)
                val arguments = JsonObject(call.arguments)
                val encoded = arguments.toString()
                if (encoded.length <= MAX_TOOL_ARGS_CHARS) {
                    put("arguments", arguments)
                } else {
                    put("arguments", encoded.take(MAX_TOOL_ARGS_CHARS))
                    put("argumentsTruncated", true)
                }
            }
        })
    }

    private fun parseAttachments(raw: String?): JsonArray? {
        if (raw.isNullOrBlank()) return null
        val attachments = runCatching { JSON.decodeFromString<List<AgentAttachment>>(raw) }.getOrNull()
            ?: return null
        return JsonArray(attachments.take(MAX_ATTACHMENTS).map { attachment ->
            buildJsonObject {
                put("fileName", attachment.fileName)
                put("containerPath", attachment.containerPath)
                put("mimeType", attachment.mimeType)
                put("sizeBytes", attachment.sizeBytes)
                put("isImage", attachment.isImage)
            }
        })
    }

    private fun capText(value: String, max: Int): String =
        if (value.length <= max) value else value.take(max)

    private fun uniqueAttachmentPath(access: FileAccessProvider, fileName: String): String {
        val root = "~/workspace/.aiverse/attachments"
        var candidate = "$root/$fileName"
        var index = 1
        while (access.exists(candidate)) {
            val dot = fileName.lastIndexOf('.')
            val stem = if (dot > 0) fileName.substring(0, dot) else fileName
            val extension = if (dot > 0) fileName.substring(dot) else ""
            candidate = "$root/${stem}_$index$extension"
            index++
        }
        return candidate
    }

    private fun sanitizeFileName(raw: String): String = raw
        .map { if (it.code < 32 || it in "\\/:*?\"<>|") '_' else it }
        .joinToString("")
        .trim()
        .trim('.')
        .ifBlank { "file" }
        .take(160)

    private fun guessMimeType(fileName: String): String {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return when (extension) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "txt", "md", "kt", "java", "js", "ts", "json", "xml", "html", "css", "py", "sh", "gradle", "kts" -> "text/plain"
            else -> URLConnection.guessContentTypeFromName(fileName) ?: "application/octet-stream"
        }
    }

    private fun parseQuestionRequestId(params: JsonObject): String {
        val value = PluginHostPaths.requireString(params, "requestId").trim()
        if (value.isEmpty()) throw paramInvalid("requestId must be a non-empty string")
        if (value.length > MAX_REQUEST_ID_CHARS) throw paramInvalid("requestId is too long")
        return value
    }

    private fun parseQuestionTimeout(params: JsonObject): Long {
        val raw = (params["timeoutMs"] as? JsonPrimitive)?.longOrNull ?: return DEFAULT_QUESTION_TIMEOUT_MS
        return raw.coerceIn(MIN_QUESTION_TIMEOUT_MS, MAX_QUESTION_TIMEOUT_MS)
    }

    private fun parseQuestionItems(element: JsonElement?): List<QuestionItem> {
        val array = element as? JsonArray ?: throw paramInvalid("questions must be an array")
        if (array.isEmpty()) throw paramInvalid("questions must not be empty")
        if (array.size > MAX_QUESTION_ITEMS) throw paramInvalid("too many questions")
        return array.mapIndexed { index, raw ->
            val obj = raw as? JsonObject
                ?: throw paramInvalid("questions[$index] must be an object")
            val text = (obj["question"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (text.isEmpty()) throw paramInvalid("questions[$index].question is required")
            if (text.length > MAX_QUESTION_CHARS) throw paramInvalid("questions[$index].question is too long")
            val header = (obj["header"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                .take(MAX_QUESTION_HEADER_CHARS)
            val multiSelect = (obj["multiSelect"] as? JsonPrimitive)?.booleanOrNull ?: false
            val optionArray = obj["options"] as? JsonArray
                ?: throw paramInvalid("questions[$index].options must be an array")
            if (optionArray.size !in MIN_QUESTION_OPTIONS..MAX_QUESTION_OPTIONS) {
                throw paramInvalid("questions[$index].options must contain 2-4 items")
            }
            val labels = HashSet<String>(optionArray.size)
            val options = optionArray.mapIndexed { optionIndex, optionRaw ->
                val option = optionRaw as? JsonObject
                    ?: throw paramInvalid("questions[$index].options[$optionIndex] must be an object")
                val label = (option["label"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (label.isEmpty() || label.length > MAX_QUESTION_OPTION_LABEL) {
                    throw paramInvalid("questions[$index].options[$optionIndex].label is invalid")
                }
                if (!labels.add(label)) throw paramInvalid("duplicate option label: $label")
                val description = (option["description"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (description.length > MAX_QUESTION_OPTION_DESCRIPTION) {
                    throw paramInvalid("questions[$index].options[$optionIndex].description is too long")
                }
                QuestionOption(label = label, description = description)
            }
            QuestionItem(
                question = text,
                header = header,
                options = options,
                multiSelect = multiSelect
            )
        }
    }

    private enum class QuestionStatus(val wire: String) {
        ANSWERED("answered"),
        DISMISSED("dismissed"),
        CANCELLED("cancelled"),
        TIMEOUT("timeout")
    }

    private data class QuestionRequestKey(
        val pluginId: String,
        val sessionId: String,
        val requestId: String
    )

    private data class CompletedQuestionRequest(
        val status: QuestionStatus,
        val reason: String?,
        val at: Long
    )

    private fun pruneCompletedQuestions() {
        val now = System.currentTimeMillis()
        val iterator = completedQuestions.entries.iterator()
        while (iterator.hasNext()) {
            if (now - iterator.next().value.at > COMPLETED_QUESTION_RETENTION_MS) iterator.remove() else break
        }
    }

    private data class PendingQuestionRequest(
        val localId: String,
        val sessionId: String
    )

    private companion object {
        const val DEFAULT_LIST_LIMIT = 50
        const val MAX_LIST_LIMIT = 200
        const val DEFAULT_MESSAGE_LIMIT = 50
        const val MAX_MESSAGE_LIMIT = 200
        const val MAX_TITLE_CHARS = 100
        const val MAX_MESSAGE_CHARS = 32_000
        const val MAX_LISTED_MESSAGE_CHARS = 1_000_000
        const val MAX_REASONING_CHARS = 8_000
        const val MAX_TOOL_CALLS = 50
        const val MAX_TOOL_ARGS_CHARS = 4_000
        const val MAX_ATTACHMENTS = 20
        const val MAX_APPROVAL_DETAIL_CHARS = 4_000
        const val MAX_CUSTOM_ANSWER_CHARS = 2_000
        const val MAX_QUESTION_CHARS = 500
        const val MAX_QUESTION_HEADER_CHARS = 64
        const val MIN_QUESTION_OPTIONS = 2
        const val MAX_QUESTION_OPTIONS = 4
        const val MAX_QUESTION_OPTION_LABEL = 200
        const val MAX_QUESTION_OPTION_DESCRIPTION = 1_000
        const val MAX_QUESTION_ITEMS = 4
        const val MAX_REQUEST_ID_CHARS = 200
        const val MAX_PENDING_QUESTIONS = 3
        const val DEFAULT_QUESTION_TIMEOUT_MS = 300_000L
        const val MIN_QUESTION_TIMEOUT_MS = 5_000L
        const val MAX_QUESTION_TIMEOUT_MS = 600_000L
        const val REASON_REQUEST_CANCELLED = "request_cancelled"
        const val STATUS_ALREADY_RESOLVED = "already_resolved"
        const val MAX_COMPLETED_QUESTIONS = 128
        const val COMPLETED_QUESTION_RETENTION_MS = 60_000L
        const val PICK_PROTOCOL_VERSION = 1L
        const val MAX_PICK_OPTIONS = 20
        const val MAX_PICK_TITLE = 200
        const val DEFAULT_WAIT_TIMEOUT_MS = 120_000L
        const val MIN_WAIT_TIMEOUT_MS = 1_000L
        const val MAX_WAIT_TIMEOUT_MS = 600_000L
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
