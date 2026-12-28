package com.aiverse.feature.agent.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.agent.domain.model.ChatSession
import com.aiverse.feature.agent.domain.model.GoalStatus
import com.aiverse.feature.agent.domain.model.ReasoningEffort
import com.aiverse.feature.agent.domain.model.ServiceTier

@Entity(
    tableName = "chat_sessions",
    indices = [Index(value = ["workspacePath"])]
)
data class ChatSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val workspacePath: String = "",
    val mode: String = AgentMode.BUILD.name,
    /** 进入 PLAN 前的模式（如 AUTO）；退出 PLAN 时恢复，null 视为 BUILD。 */
    val modeBeforePlan: String? = null,
    /** 会话级持续目标文本；null 表示未设定目标。 */
    val goal: String? = null,
    /** goal 生命周期状态；[goal] 为 null 时无意义。 */
    val goalStatus: String? = null,
    val goalTurnCount: Int = 0,
    val goalStartInputTokens: Int = 0,
    val goalStartOutputTokens: Int = 0,
    val reasoningEffort: String = ReasoningEffort.MEDIUM.name,
    @ColumnInfo(defaultValue = "'STANDARD'")
    val serviceTier: String = ServiceTier.STANDARD.name,
    val providerId: String? = null,
    val model: String? = null,
    val totalInputTokens: Int = 0,
    val totalOutputTokens: Int = 0,
    val lastInputTokens: Int = 0,
    val isPinned: Boolean = false,
    /** 子代理会话：父会话 id；null 表示普通根会话。 */
    val parentId: String? = null,
    /** 子代理会话：派生子代理的类型（如 coder / researcher）；null 表示普通根会话。 */
    val subagentType: String? = null,
    /** 会话绑定的角色 id；null 表示默认角色（[com.aiverse.feature.agent.domain.model.Role.DEFAULT_ROLE_ID]）。 */
    val roleId: String? = null,
    /** 会话绑定的 Agent 工作流 ID；null 表示使用内置工作流。 */
    val workflowId: String? = null,
    /** 会话绑定的工作流持久化状态；null 表示无状态。 */
    val workflowState: String? = null,
    /** 会话选中的插件自定义模式键 `<插件ID>:<局部ID>`；null 表示使用内置模式。 */
    val customModeId: String? = null
) {
    fun toDomain(): ChatSession = ChatSession(
        id = id,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt,
        workspacePath = workspacePath,
        mode = runCatching { AgentMode.valueOf(mode) }.getOrDefault(AgentMode.BUILD),
        modeBeforePlan = modeBeforePlan?.let { runCatching { AgentMode.valueOf(it) }.getOrNull() },
        goal = goal,
        goalStatus = goalStatus?.let { runCatching { GoalStatus.valueOf(it) }.getOrNull() },
        goalTurnCount = goalTurnCount,
        goalStartInputTokens = goalStartInputTokens,
        goalStartOutputTokens = goalStartOutputTokens,
        reasoningEffort = runCatching { ReasoningEffort.valueOf(reasoningEffort) }.getOrDefault(ReasoningEffort.MEDIUM),
        serviceTier = ServiceTier.fromStored(serviceTier),
        providerId = providerId,
        model = model,
        totalInputTokens = totalInputTokens,
        totalOutputTokens = totalOutputTokens,
        lastInputTokens = lastInputTokens,
        isPinned = isPinned,
        parentId = parentId,
        subagentType = subagentType,
        roleId = roleId,
        workflowId = workflowId,
        workflowState = workflowState,
        customModeId = customModeId
    )

    companion object {
        fun fromDomain(session: ChatSession): ChatSessionEntity = ChatSessionEntity(
            id = session.id,
            title = session.title,
            createdAt = session.createdAt,
            updatedAt = session.updatedAt,
            workspacePath = session.workspacePath,
            mode = session.mode.name,
            modeBeforePlan = session.modeBeforePlan?.name,
            goal = session.goal,
            goalStatus = session.goalStatus?.name,
            goalTurnCount = session.goalTurnCount,
            goalStartInputTokens = session.goalStartInputTokens,
            goalStartOutputTokens = session.goalStartOutputTokens,
            reasoningEffort = session.reasoningEffort.name,
            serviceTier = session.serviceTier.name,
            providerId = session.providerId,
            model = session.model,
            totalInputTokens = session.totalInputTokens,
            totalOutputTokens = session.totalOutputTokens,
            lastInputTokens = session.lastInputTokens,
            isPinned = session.isPinned,
            parentId = session.parentId,
            subagentType = session.subagentType,
            roleId = session.roleId,
            workflowId = session.workflowId,
            workflowState = session.workflowState,
            customModeId = session.customModeId
        )
    }
}
