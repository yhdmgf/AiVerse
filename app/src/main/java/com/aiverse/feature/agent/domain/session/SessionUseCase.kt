package com.aiverse.feature.agent.domain.session

import android.content.Context
import com.aiverse.R
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.agent.data.local.dao.AgentMessageDao
import com.aiverse.feature.agent.data.local.dao.ChatSessionDao
import com.aiverse.feature.agent.data.local.entity.ChatSessionEntity
import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.agent.domain.model.ChatSession
import com.aiverse.feature.agent.domain.model.GoalStatus
import com.aiverse.feature.agent.domain.model.ReasoningEffort
import com.aiverse.feature.agent.presentation.MessageRole
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionUseCase @Inject constructor(
    private val chatSessionDao: ChatSessionDao,
    private val agentMessageDao: AgentMessageDao,
    @param:ApplicationContext private val appContext: Context,
    private val observationEvents: ChatObservationEvents
) {
    companion object {
        private const val TAG = "SessionUseCase"
        const val TITLE_MAX = 20
        /** 工具占位行前缀：标记「执行中、结果未回」的孤儿，UI 与回放据此识别。 */
        const val PENDING_TOOL_MARKER = "[running]"
        /** 历史版本 emoji 前缀；冷启动收尾与回放仍需识别。 */
        const val LEGACY_PENDING_TOOL_MARKER = "\u23F3"
        /** 历史版本停止 emoji 前缀；UI 剥离结果文本时兼容。 */
        const val LEGACY_STOPPED_TOOL_MARKER = "\u23F9"
    }

    /** 冷启动收尾：上次进程被杀时若有工具正在执行，其占位行会永久显示「执行中」。 */
    suspend fun initColdStartCleanup() {
        runCatching {
            val n = listOf(PENDING_TOOL_MARKER, LEGACY_PENDING_TOOL_MARKER).sumOf { marker ->
                agentMessageDao.markPendingToolsInterrupted(
                    toolRole = MessageRole.TOOL.name,
                    pendingPrefix = "$marker%",
                    interruptedContent = appContext.getString(R.string.chat_tool_interrupted)
                )
            }
            if (n > 0) FileLogger.i(TAG, "冷启动收尾 $n 条残留「执行中」工具行为已中断")
        }.onFailure { FileLogger.e(TAG, "回收残留执行中工具行失败", it) }
    }

    fun newSessionEntity(
        workspacePath: String,
        providerId: String? = null,
        model: String? = null,
        reasoningEffort: String = ReasoningEffort.MEDIUM.name,
        roleId: String? = null,
        mode: AgentMode = AgentMode.BUILD
    ): ChatSessionEntity {
        val now = System.currentTimeMillis()
        return ChatSessionEntity(
            id = UUID.randomUUID().toString(),
            title = appContext.getString(R.string.chat_default_session_title),
            workspacePath = workspacePath,
            createdAt = now,
            updatedAt = now,
            mode = mode.name,
            providerId = providerId,
            model = model,
            reasoningEffort = reasoningEffort,
            roleId = roleId
        )
    }

    fun deriveTitle(request: String): String {
        val clean = request.trim().replace(Regex("\\s+"), " ")
        return if (clean.length <= TITLE_MAX) clean.ifBlank { appContext.getString(R.string.chat_session_fallback_title) }
        else clean.take(TITLE_MAX) + "…"
    }

    /** 删除会话及其全部子代理会话（消息 + 会话记录一并删除）。返回被删除的会话 id 列表。 */
    suspend fun deleteSession(id: String): List<String> {
        val root = chatSessionDao.getById(id)
        val deleted = mutableListOf(id)
        // 递归收集子会话（v1 仅一层，循环即可）
        val children = chatSessionDao.getSubSessionsByParentOnce(id)
        children.forEach { child ->
            agentMessageDao.deleteBySession(child.id)
            chatSessionDao.delete(child.id)
            deleted.add(child.id)
        }
        agentMessageDao.deleteBySession(id)
        chatSessionDao.delete(id)
        if (root != null) notifySessionDeleted(root)
        for (child in children) notifySessionDeleted(child)
        return deleted
    }

    private suspend fun notifySessionDeleted(session: ChatSessionEntity, fallbackPath: String? = null) {
        observationEvents.sessionDeleted(
            sessionId = session.id,
            workspacePath = session.workspacePath.ifBlank { fallbackPath },
            external = null
        )
    }

    /** 删除某工作区下的全部会话（含子代理会话）及其消息，返回删除的会话数。 */
    suspend fun deleteSessionsByWorkspace(workspacePath: String): Int {
        val sessions = chatSessionDao.getAllSessionsByWorkspaceOnce(workspacePath)
        if (sessions.isEmpty()) return 0
        sessions.forEach { session -> agentMessageDao.deleteBySession(session.id) }
        chatSessionDao.deleteByWorkspace(workspacePath)
        sessions.forEach { session -> notifySessionDeleted(session, workspacePath) }
        return sessions.size
    }

    suspend fun getFirstSessionOfWorkspace(workspacePath: String): ChatSessionEntity? {
        return chatSessionDao.getRootSessionsByWorkspaceOnce(workspacePath).firstOrNull()
    }

    /** 工作区里最近更新的根会话（忽略置顶），供启动时进入最近会话。 */
    suspend fun getMostRecentSessionOfWorkspace(workspacePath: String): ChatSessionEntity? {
        return chatSessionDao.getLatestRootSessionByWorkspace(workspacePath)
    }

    /** 工作区下可复用的空会话（从未发送过消息的根会话，取最近更新的一个），供「新建会话」直接切过去。 */
    suspend fun getEmptySessionOfWorkspace(workspacePath: String): ChatSessionEntity? {
        return chatSessionDao.getEmptyRootSessionByWorkspace(workspacePath)
    }

    /** 回收工作区下多余的空会话（从未发送过消息），保留 [keepId]；保证列表最多一个空会话。 */
    suspend fun recycleEmptySessions(workspacePath: String, keepId: String? = null): Int {
        var count = 0
        chatSessionDao.getRootSessionsByWorkspaceOnce(workspacePath).forEach { session ->
            if (session.id != keepId && !agentMessageDao.hasMessages(session.id)) {
                deleteSession(session.id)
                count++
            }
        }
        return count
    }

    /**
     * 把一批会话迁移到目标工作区，并回收目标工作区多余的空会话。
     *
     * 只搬根会话（parentId == null）且当前不在目标工作区的会话；子会话由 DAO 级联迁移以保持父子同工作区。
     * 搬完后对目标工作区做「最多保留一个空会话」回收，优先保留 [preferredEmptyId]（调用方已定位的空会话）。
     *
     * @param sessionIds 待迁移的会话 id
     * @param targetWorkspacePath 目标工作区路径
     * @param preferredEmptyId 迁移后目标工作区优先保留的空会话 id，可为 null
     * @return 搬迁前的会话快照（domain 模型），供 UI 回滚展示或提示
     */
    suspend fun moveSessionsToWorkspace(
        sessionIds: List<String>,
        targetWorkspacePath: String,
        preferredEmptyId: String? = null
    ): List<ChatSession> {
        // 只挑根会话且不在目标工作区的，子会话随父级联，不单独处理
        val roots = sessionIds.mapNotNull { chatSessionDao.getById(it) }
            .filter { it.parentId == null && it.workspacePath != targetWorkspacePath }
        if (roots.isEmpty()) return emptyList()
        // 先取搬迁前快照，供调用方展示「搬了什么」
        val snapshot = roots.map { it.toDomain() }
        chatSessionDao.moveSessionsToWorkspace(roots.map { it.id }, targetWorkspacePath)
        // 目标工作区可能因此出现多个空会话，回收多余的（优先保留调用方指定的那个）
        recycleEmptySessions(targetWorkspacePath, preferredEmptyId)
        return snapshot
    }

    /**
     * 创建子代理会话，继承父会话的 provider/model/reasoningEffort/workspacePath。
     * @param title 子会话标题（由 task 描述派生）
     * @param parentId 父会话 id
     * @param subagentType 子代理类型 id（自定义 agent 名，或默认通用子代理标识）
     * @param providerId 覆盖 provider；null 表示继承父会话
     * @param model 覆盖模型；null 表示继承父会话
     * @param reasoningEffort 覆盖思考强度；null 表示继承父会话
     * @param mode 覆盖运行模式；null 表示继承父会话（只能往更严的方向收，不能放大，见 [resolveChildMode]）
     */
    fun newSubSessionEntity(
        title: String,
        parentId: String,
        parent: ChatSessionEntity,
        subagentType: String,
        providerId: String? = null,
        model: String? = null,
        reasoningEffort: String? = null,
        mode: AgentMode? = null
    ): ChatSessionEntity {
        val now = System.currentTimeMillis()
        return ChatSessionEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            workspacePath = parent.workspacePath,
            createdAt = now,
            updatedAt = now,
            // 默认继承父会话 mode：权限引擎按会话 mode 判定写拦截，默认 BUILD 会让 PLAN
            // 模式下派出的子代理绕过只读限制，反过来 AUTO 模式的子代理又会弹授权窗打扰用户。
            mode = resolveChildMode(mode, parent.mode),
            providerId = providerId ?: parent.providerId,
            model = model ?: parent.model,
            reasoningEffort = reasoningEffort ?: parent.reasoningEffort,
            serviceTier = parent.serviceTier,
            parentId = parentId,
            subagentType = subagentType
        )
    }

    /**
     * 子会话实际生效的模式：默认继承父会话；自定义子代理的定义可覆盖，但只能更严、不能更宽。
     *
     * 若允许放大，PLAN 下派一个 `mode: build` 的子代理就能直接改文件——这正是业界把
     * 「子代理不继承父权限」列为安全漏洞的原因。父会话 mode 值异常时按继承处理。
     */
    internal fun resolveChildMode(requested: AgentMode?, parentMode: String): String {
        val parent = runCatching { AgentMode.valueOf(parentMode) }.getOrNull() ?: return parentMode
        return (requested ?: parent).limitedBy(parent).name
    }

    suspend fun upsertSession(entity: ChatSessionEntity) {
        chatSessionDao.upsert(entity)
    }

    suspend fun updateTitle(sessionId: String, title: String) {
        chatSessionDao.updateTitle(sessionId, title)
    }

    suspend fun updatePinned(sessionId: String, pinned: Boolean) {
        chatSessionDao.updatePinned(sessionId, pinned)
    }

    /** 切换会话使用的提供商与模型。 */
    suspend fun updateModel(sessionId: String, providerId: String?, model: String?) {
        chatSessionDao.updateModel(sessionId, providerId, model)
    }

    suspend fun touch(sessionId: String, timestamp: Long) {
        chatSessionDao.touch(sessionId, timestamp)
    }

    suspend fun getSessionById(id: String): ChatSessionEntity? {
        return chatSessionDao.getById(id)
    }

    suspend fun updateMode(sessionId: String, mode: String) {
        val s = chatSessionDao.getById(sessionId) ?: return
        val newMode = runCatching { AgentMode.valueOf(mode) }.getOrNull() ?: return
        val currentMode = runCatching { AgentMode.valueOf(s.mode) }.getOrNull()
        // 用户手动进入 PLAN 时同样记下进入前的模式，退出 PLAN 时恢复（与 AI 自切保持同一套语义）。
        val modeBeforePlan = when {
            newMode == AgentMode.PLAN && currentMode != AgentMode.PLAN -> currentMode?.name
            newMode == AgentMode.PLAN -> s.modeBeforePlan
            else -> null
        }
        chatSessionDao.upsert(s.copy(mode = newMode.name, modeBeforePlan = modeBeforePlan, customModeId = null))
    }

    /** 切换为插件自定义模式：基础权限语义落到 [baseMode]，自定义键一并入库。 */
    suspend fun updateCustomMode(sessionId: String, customModeId: String, baseMode: AgentMode) {
        val s = chatSessionDao.getById(sessionId) ?: return
        chatSessionDao.upsert(
            s.copy(
                mode = baseMode.name,
                modeBeforePlan = null,
                customModeId = customModeId
            )
        )
    }

    suspend fun updateProviderModel(sessionId: String, providerId: String?, model: String?) {
        chatSessionDao.updateProviderModel(sessionId, providerId, model)
    }

    suspend fun updateReasoningEffort(sessionId: String, effort: String) {
        val previous = chatSessionDao.getById(sessionId)?.reasoningEffort
        if (previous == effort) return
        chatSessionDao.updateReasoningEffort(sessionId, effort)
        observationEvents.reasoningEffortChanged(
            sessionId = sessionId,
            previousEffort = previous,
            effort = effort,
            workspacePath = chatSessionDao.getById(sessionId)?.workspacePath
        )
    }

    suspend fun updateServiceTier(sessionId: String, tier: String) {
        chatSessionDao.updateServiceTier(sessionId, tier)
    }

    /** 绑定/切换会话角色；[roleId] 为 null 表示切回默认角色。 */
    suspend fun updateRoleId(sessionId: String, roleId: String?) {
        chatSessionDao.updateRoleId(sessionId, roleId)
    }

    /** 绑定/切换会话 Agent 工作流；[workflowId] 为 null 表示回到内置工作流。 */
    suspend fun updateWorkflow(sessionId: String, workflowId: String?, workflowState: String? = null) {
        chatSessionDao.updateWorkflow(sessionId, workflowId, workflowState)
    }

    /**
     * 设定/覆盖会话 goal：重置轮次计数，并记录当前累计 token 作为消耗基线，状态置 ACTIVE。
     * [goal] 为 null/空白则清除目标。
     */
    suspend fun setGoal(sessionId: String, goal: String?, startInputTokens: Int, startOutputTokens: Int) {
        val trimmed = goal?.trim()?.takeIf { it.isNotEmpty() }
        if (trimmed == null) {
            chatSessionDao.updateGoal(sessionId, null, null, 0, 0)
        } else {
            chatSessionDao.updateGoal(sessionId, trimmed, GoalStatus.ACTIVE.name, startInputTokens, startOutputTokens)
        }
    }

    suspend fun updateGoalStatus(sessionId: String, status: GoalStatus?) {
        chatSessionDao.updateGoalStatus(sessionId, status?.name)
    }

    suspend fun incrementGoalTurn(sessionId: String) {
        chatSessionDao.incrementGoalTurn(sessionId)
    }

    suspend fun isSessionEmpty(sessionId: String): Boolean {
        return !agentMessageDao.hasMessages(sessionId)
    }
}
