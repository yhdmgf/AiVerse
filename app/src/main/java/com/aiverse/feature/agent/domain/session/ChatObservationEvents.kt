package com.aiverse.feature.agent.domain.session

/** 观察事件绑定的工作区标识；不同后端/路径生成稳定哈希。 */
data class ObservationWorkspaceRef(val key: String)

/** 外部会话事件的来源身份；会话摘要已移除时宿主仍可据此把事件路由给所属插件。 */
data class ExternalSessionObservation(val pluginId: String, val sourceKey: String)

/**
 * agent 向插件等观察者发布会话事件的领域端口。
 *
 * agent / domain / run 层只依赖该接口，具体实现由插件运行时提供并通过 Hilt 绑定。
 */
interface ChatObservationEvents {
    fun captureWorkspaceRef(): ObservationWorkspaceRef?

    suspend fun sessionCreated(sessionId: String, source: String = "user", workspacePath: String? = null)

    suspend fun sessionSelected(
        previousSessionId: String?,
        sessionId: String,
        workspacePath: String? = null,
        external: ExternalSessionObservation? = null
    )

    suspend fun modelChanged(
        sessionId: String?,
        previousProviderId: String?,
        previousModel: String?,
        providerId: String?,
        model: String?,
        workspacePath: String? = null,
        external: ExternalSessionObservation? = null
    )

    suspend fun modeChanged(
        sessionId: String?,
        previousMode: String?,
        mode: String,
        source: String = "user",
        workspacePath: String? = null,
        external: ExternalSessionObservation? = null
    )

    suspend fun reasoningEffortChanged(
        sessionId: String?,
        previousEffort: String?,
        effort: String,
        workspacePath: String? = null,
        external: ExternalSessionObservation? = null
    )

    suspend fun approvalChanged(
        sessionId: String?,
        requestId: String,
        kind: String,
        status: String
    )

    suspend fun messagesChanged(sessionId: String, workspacePath: String? = null)

    /** 会话待执行请求队列发生变化；不携带消息正文。 */
    suspend fun queueChanged(sessionId: String, workspacePath: String? = null)

    /** 本地会话删除成功后触发；级联删除的子会话逐个触发。 */
    suspend fun sessionDeleted(
        sessionId: String,
        workspacePath: String? = null,
        external: ExternalSessionObservation? = null
    )

    /** 会话回滚到某条消息后触发；[option] 取 `code` / `conversation` / `both`。 */
    suspend fun sessionRewound(
        sessionId: String,
        messageId: String,
        option: String,
        workspacePath: String? = null,
        external: ExternalSessionObservation? = null
    )

    /** 单条消息正文编辑成功后触发；外部会话额外携带编辑后的 [content]。 */
    suspend fun messageEdited(
        sessionId: String,
        messageId: String,
        content: String?,
        workspacePath: String? = null,
        external: ExternalSessionObservation? = null
    )

    /** 消息删除成功后触发；[messageIds] 包含删除用户消息时连带删除的后续消息。 */
    suspend fun messagesDeleted(
        sessionId: String,
        messageIds: List<String>,
        workspacePath: String? = null,
        external: ExternalSessionObservation? = null
    )
}

/** 测试/无观察者场景的空实现；生产由插件运行时实现并通过 Hilt 提供。 */
object NoOpChatObservationEvents : ChatObservationEvents {
    override fun captureWorkspaceRef(): ObservationWorkspaceRef? = null
    override suspend fun sessionCreated(sessionId: String, source: String, workspacePath: String?) = Unit
    override suspend fun sessionSelected(previousSessionId: String?, sessionId: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
    override suspend fun modelChanged(sessionId: String?, previousProviderId: String?, previousModel: String?, providerId: String?, model: String?, workspacePath: String?, external: ExternalSessionObservation?) = Unit
    override suspend fun modeChanged(sessionId: String?, previousMode: String?, mode: String, source: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
    override suspend fun reasoningEffortChanged(sessionId: String?, previousEffort: String?, effort: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
    override suspend fun approvalChanged(sessionId: String?, requestId: String, kind: String, status: String) = Unit
    override suspend fun messagesChanged(sessionId: String, workspacePath: String?) = Unit
    override suspend fun queueChanged(sessionId: String, workspacePath: String?) = Unit
    override suspend fun sessionDeleted(sessionId: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
    override suspend fun sessionRewound(sessionId: String, messageId: String, option: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
    override suspend fun messageEdited(sessionId: String, messageId: String, content: String?, workspacePath: String?, external: ExternalSessionObservation?) = Unit
    override suspend fun messagesDeleted(sessionId: String, messageIds: List<String>, workspacePath: String?, external: ExternalSessionObservation?) = Unit
}
