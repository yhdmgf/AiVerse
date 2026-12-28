package com.aiverse.feature.plugins.runtime

import com.aiverse.feature.agent.domain.container.BackendExecutionContext
import com.aiverse.feature.agent.domain.session.ChatObservationEvents
import com.aiverse.feature.agent.domain.session.ExternalSessionObservation
import com.aiverse.feature.agent.domain.session.ObservationWorkspaceRef
import com.aiverse.feature.agent.domain.session.SessionUseCase
import com.aiverse.feature.workspace.data.repository.WorkspaceRepository
import com.aiverse.feature.workspace.domain.model.Workspace
import java.security.MessageDigest
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 观察事件绑定的工作区；用稳定哈希与前台当前工作区比较，避免后台会话串到当前项目。 */
@Singleton
class PluginObservationEvents internal constructor(
    private val workspacesProvider: () -> WorkspaceRepository,
    private val sessionsProvider: () -> SessionUseCase?
) : ChatObservationEvents {
    @Inject
    constructor(
        workspaces: Lazy<WorkspaceRepository>,
        sessions: Lazy<SessionUseCase>
    ) : this({ workspaces.get() }, { sessions.get() })

    internal constructor(
        workspaces: WorkspaceRepository,
        sessions: SessionUseCase
    ) : this({ workspaces }, { sessions })

    private val workspaces: WorkspaceRepository get() = workspacesProvider()
    private val sessions: SessionUseCase? get() = sessionsProvider()

    internal data class Event(
        val name: String,
        val sessionId: String,
        val workspaceRef: ObservationWorkspaceRef,
        val payload: JsonObject,
        /** 会话已从 Room 删除、无法再反查归属时仍按发出时捕获的工作区派发。 */
        val sessionGone: Boolean = false,
        /** 旧会话没有工作区记录时用于校验归属的工作区路径。 */
        val workspacePath: String? = null,
        /** 外部会话来源身份；摘要已被移除时也能路由到所属插件。 */
        val external: ExternalSessionObservation? = null
    )

    internal data class PageEvent(
        val name: String,
        val payload: JsonObject,
        val workspaceRef: ObservationWorkspaceRef?
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val events = MutableSharedFlow<Event>(
        extraBufferCapacity = BUFFER_SIZE,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val pageEvents = MutableSharedFlow<PageEvent>(
        extraBufferCapacity = BUFFER_SIZE,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val dirtySessions = LinkedHashSet<Pair<String, ObservationWorkspaceRef>>()
    internal val changes = events.asSharedFlow()
    internal val pageChanges = pageEvents.asSharedFlow()

    internal fun hasPageObservers(): Boolean = pageEvents.subscriptionCount.value > 0

    /**
     * 后台运行绑定存在时使用绑定工作区；绑定没有工作区时返回 null（不回落前台），
     * 避免后台会话把事件发到 UI 当前打开的其他项目。
     */
    private fun captureBoundWorkspaceRef(): ObservationWorkspaceRef? {
        val binding = BackendExecutionContext.binding() ?: return null
        val workspace = binding.workspace ?: return null
        if (workspace.instanceId != binding.instanceId) return null
        return workspaceRefOf(workspace)
    }

    /** 当前工作区绑定；无当前工作区时返回 null，不隐式回落到其他项目。 */
    override fun captureWorkspaceRef(): ObservationWorkspaceRef? {
        if (BackendExecutionContext.binding() != null) return captureBoundWorkspaceRef()
        return workspaceRefOf(workspaces.current.value)
    }

    internal fun workspaceRefOf(workspace: Workspace?): ObservationWorkspaceRef? {
        if (workspace == null) return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(workspaceKeyInput(workspace).toByteArray())
        return ObservationWorkspaceRef(digest.joinToString("") { "%02x".format(it) })
    }

    internal fun workspaceKeyInput(workspace: Workspace): String =
        "${workspace.backendId}:${workspace.id}:${workspace.path}"

    /** 按会话所属工作区解析绑定；会话不存在或工作区不在当前列表时返回 null。 */
    suspend fun captureWorkspaceRefForSession(sessionId: String): ObservationWorkspaceRef? {
        if (BackendExecutionContext.binding() != null) return captureBoundWorkspaceRef()
        val session = sessions?.getSessionById(sessionId) ?: return null
        return workspaceRefOf(workspaces.workspaces.value.firstOrNull {
            it.path == session.workspacePath && it.available
        })
    }

    private fun workspaceRefOfPath(path: String): ObservationWorkspaceRef? {
        val normalized = path.trimEnd('/').ifEmpty { "/" }
        return workspaceRefOf(workspaces.workspaces.value.firstOrNull {
            it.path.trimEnd('/').ifEmpty { "/" } == normalized && it.available
        })
    }

    internal fun publishPage(name: String, payload: JsonObject, workspaceRef: ObservationWorkspaceRef? = null) {
        pageEvents.tryEmit(PageEvent(name, payload, workspaceRef))
    }

    override suspend fun sessionCreated(
        sessionId: String,
        source: String,
        workspacePath: String?
    ) {
        val ref = if (BackendExecutionContext.binding() != null) {
            captureBoundWorkspaceRef()
        } else {
            workspacePath?.let(::workspaceRefOfPath) ?: captureWorkspaceRefForSession(sessionId)
        } ?: return
        emit("chat.session.created", sessionId, ref) { put("source", source) }
    }

    override suspend fun sessionSelected(
        previousSessionId: String?,
        sessionId: String,
        workspacePath: String?,
        external: ExternalSessionObservation?
    ) {
        if (previousSessionId == sessionId) return
        val ref = resolveRef(sessionId, workspacePath) ?: return
        emit("chat.session.selected", sessionId, ref, external = external) {}
    }

    override suspend fun modelChanged(
        sessionId: String?,
        previousProviderId: String?,
        previousModel: String?,
        providerId: String?,
        model: String?,
        workspacePath: String?,
        external: ExternalSessionObservation?
    ) {
        if (sessionId.isNullOrBlank()) return
        if (previousProviderId == providerId && previousModel == model) return
        val ref = resolveRef(sessionId, workspacePath) ?: return
        emit("chat.model.changed", sessionId, ref, external = external) {
            put("previousProviderId", previousProviderId)
            put("previousModel", previousModel)
            put("providerId", providerId)
            put("model", model)
        }
    }

    override suspend fun modeChanged(
        sessionId: String?,
        previousMode: String?,
        mode: String,
        source: String,
        workspacePath: String?,
        external: ExternalSessionObservation?
    ) {
        if (sessionId.isNullOrBlank() || previousMode == mode) return
        val ref = resolveRef(sessionId, workspacePath) ?: return
        emit("chat.mode.changed", sessionId, ref, external = external) {
            put("previousMode", previousMode)
            put("mode", mode)
            put("source", source)
        }
    }

    override suspend fun reasoningEffortChanged(
        sessionId: String?,
        previousEffort: String?,
        effort: String,
        workspacePath: String?,
        external: ExternalSessionObservation?
    ) {
        if (sessionId.isNullOrBlank() || previousEffort == effort) return
        val ref = resolveRef(sessionId, workspacePath) ?: return
        emit("chat.reasoning_effort.changed", sessionId, ref, external = external) {
            put("previousEffort", previousEffort)
            put("effort", effort)
        }
    }

    override suspend fun approvalChanged(
        sessionId: String?,
        requestId: String,
        kind: String,
        status: String
    ) {
        if (sessionId.isNullOrBlank()) return
        val ref = captureWorkspaceRefForSession(sessionId) ?: return
        emit("chat.approval.changed", sessionId, ref) {
            put("requestId", requestId)
            put("kind", kind)
            put("status", status)
        }
    }

    override suspend fun sessionDeleted(
        sessionId: String,
        workspacePath: String?,
        external: ExternalSessionObservation?
    ) {
        val ref = resolveRef(sessionId, workspacePath) ?: return
        emit(
            "chat.session.deleted", sessionId, ref,
            sessionGone = true,
            workspacePath = workspacePath,
            external = external
        ) {}
    }

    override suspend fun sessionRewound(
        sessionId: String,
        messageId: String,
        option: String,
        workspacePath: String?,
        external: ExternalSessionObservation?
    ) {
        val ref = resolveRef(sessionId, workspacePath) ?: return
        emit("chat.session.rewound", sessionId, ref, external = external) {
            put("messageId", messageId)
            put("option", option)
        }
    }

    override suspend fun messageEdited(
        sessionId: String,
        messageId: String,
        content: String?,
        workspacePath: String?,
        external: ExternalSessionObservation?
    ) {
        val ref = resolveRef(sessionId, workspacePath) ?: return
        emit("chat.message.edited", sessionId, ref, external = external) {
            put("messageId", messageId)
            if (content != null) put("content", content)
        }
    }

    override suspend fun messagesDeleted(
        sessionId: String,
        messageIds: List<String>,
        workspacePath: String?,
        external: ExternalSessionObservation?
    ) {
        if (messageIds.isEmpty()) return
        val ref = resolveRef(sessionId, workspacePath) ?: return
        emit("chat.messages.deleted", sessionId, ref, external = external) {
            put("messageIds", JsonArray(messageIds.map(::JsonPrimitive)))
        }
    }

    /** 同一会话/工作区 80ms 内的高频消息变化合并为一次通知。 */
    override suspend fun messagesChanged(sessionId: String, workspacePath: String?) {
        val ref = resolveRef(sessionId, workspacePath) ?: return
        val key = sessionId to ref
        val schedule = synchronized(dirtySessions) {
            if (key in dirtySessions) return
            val wasEmpty = dirtySessions.isEmpty()
            if (dirtySessions.size == BUFFER_SIZE) dirtySessions.remove(dirtySessions.first())
            dirtySessions.add(key)
            wasEmpty
        }
        if (!schedule) return
        scope.launch {
            delay(MESSAGE_BATCH_MS)
            val batch = synchronized(dirtySessions) { dirtySessions.toList().also { dirtySessions.clear() } }
            batch.forEach { (id, workspaceRef) -> emit("chat.messages.changed", id, workspaceRef) {} }
        }
    }

    override suspend fun queueChanged(sessionId: String, workspacePath: String?) {
        val ref = resolveRef(sessionId, workspacePath) ?: return
        emit("chat.queue.changed", sessionId, ref) {}
    }

    private suspend fun resolveRef(sessionId: String, workspacePath: String?): ObservationWorkspaceRef? {
        if (BackendExecutionContext.binding() != null) return captureBoundWorkspaceRef()
        if (!workspacePath.isNullOrBlank()) workspaceRefOfPath(workspacePath)?.let { return it }
        return captureWorkspaceRefForSession(sessionId)
    }

    private fun emit(
        name: String,
        sessionId: String,
        workspaceRef: ObservationWorkspaceRef,
        sessionGone: Boolean = false,
        workspacePath: String? = null,
        external: ExternalSessionObservation? = null,
        fields: JsonObjectBuilder.() -> Unit
    ) {
        events.tryEmit(
            Event(
                name = name,
                sessionId = sessionId,
                workspaceRef = workspaceRef,
                payload = buildJsonObject {
                    put("sessionId", sessionId)
                    fields()
                },
                sessionGone = sessionGone,
                workspacePath = workspacePath,
                external = external
            )
        )
    }

    private companion object {
        const val BUFFER_SIZE = 128
        const val MESSAGE_BATCH_MS = 80L
    }
}
