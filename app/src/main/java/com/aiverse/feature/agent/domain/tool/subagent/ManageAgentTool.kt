package com.aiverse.feature.agent.domain.tool.subagent

import android.content.Context
import com.aiverse.R
import com.aiverse.core.util.FileLogger
import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.agent.domain.model.ReasoningEffort
import com.aiverse.feature.agent.domain.subagent.AgentDefinition
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionForm
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionRepository
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionScope
import com.aiverse.feature.agent.domain.subagent.AgentSaveError
import com.aiverse.feature.agent.domain.subagent.InjectPart
import com.aiverse.feature.agent.domain.tool.AgentTool
import com.aiverse.feature.agent.domain.tool.ParameterType
import com.aiverse.feature.agent.domain.tool.PendingToolPermission
import com.aiverse.feature.agent.domain.tool.ToolCapability
import com.aiverse.feature.agent.domain.tool.ToolParameter
import com.aiverse.feature.agent.domain.tool.ToolPermissionPolicy
import com.aiverse.feature.agent.domain.tool.ToolResult
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * 让 AI 管理自定义子代理定义（`agents/<name>.md`）：列出、创建、编辑、删除与禁用/启用。
 *
 * 形态对齐 [com.aiverse.feature.agent.domain.tool.skill.ManageSkillTool]。读写统一走
 * [AgentDefinitionRepository]，与设置页同一条路径：`definitionsVersion` 自增后，主代理
 * 提示词里的「可用子代理」清单随之失效重建，新建的定义在当前会话后续轮次即可派发。
 */
class ManageAgentTool @Inject constructor(
    private val agentRepository: AgentDefinitionRepository,
    @param:ApplicationContext private val appContext: Context
) : AgentTool() {
    private companion object {
        const val TAG = "ManageAgentTool"
    }

    /** 参数校验失败：携带给模型看的错误文案，不走 IO_FAILED 兜底。 */
    private class InvalidArgument(message: String) : Exception(message)

    override val name = "manageAgent"
    override val description: String
        get() = appContext.getString(R.string.tool_agent_description)
    override val permissionPolicy = ToolPermissionPolicy.ASK
    override val capabilities = setOf(ToolCapability.MODIFY_AGENT_CONFIG)

    override fun effectiveCapabilities(args: Map<String, JsonElement>): Set<ToolCapability> {
        return when (args["action"]?.jsonPrimitive?.contentOrNull) {
            "list" -> setOf(ToolCapability.READ_AGENT_CONFIG)
            else -> capabilities
        }
    }

    override val parameters: Map<String, ToolParameter> = mapOf(
        "action" to ToolParameter(
            name = "action",
            type = ParameterType.STRING,
            description = "操作类型：list=列出子代理；create=新建；edit=编辑；delete=删除；disable=禁用/启用",
            enum = listOf("list", "create", "edit", "delete", "disable")
        ),
        "name" to ToolParameter(
            name = "name",
            type = ParameterType.STRING,
            description = "子代理名称（同时用作文件名，最长 40 字符，不能含 / \\ : * ? \" < > | 或控制字符）。create 为新建名；edit 为要编辑的现有名称；delete/disable 为目标名称",
            required = false
        ),
        "new_name" to ToolParameter(
            name = "new_name",
            type = ParameterType.STRING,
            description = "编辑时用于改名的目标名称（仅 edit 可选；省略表示不改名）",
            required = false
        ),
        "description" to ToolParameter(
            name = "description",
            type = ParameterType.STRING,
            description = "何时该派这个子代理，会注入主代理提示词供其选择（create 建议填写；edit 省略则保留原值）",
            required = false
        ),
        "provider" to ToolParameter(
            name = "provider",
            type = ParameterType.STRING,
            description = "绑定的提供商 provider id（可选；省略或传空字符串表示继承父会话）",
            required = false
        ),
        "model" to ToolParameter(
            name = "model",
            type = ParameterType.STRING,
            description = "绑定的模型名（可选；省略或传空字符串表示继承父会话）。写死 model 后模型档位 tier 对该子代理不生效",
            required = false
        ),
        "reasoningEffort" to ToolParameter(
            name = "reasoningEffort",
            type = ParameterType.STRING,
            description = "思考强度（可选；省略或传空字符串表示继承父会话）",
            enum = ReasoningEffort.entries.map { it.apiValue },
            required = false
        ),
        "mode" to ToolParameter(
            name = "mode",
            type = ParameterType.STRING,
            description = "运行模式（可选；省略或传空字符串表示继承父会话；子代理实际模式只能比父会话更严，不能放大）",
            enum = AgentMode.entries.map { it.name.lowercase() },
            required = false
        ),
        "tools" to ToolParameter(
            name = "tools",
            type = ParameterType.ARRAY,
            description = "工具白名单（字符串数组；空数组表示继承全量工具；edit 省略则保留原值；支持 mcp__server__* 形式的通配）",
            required = false
        ),
        "disallowedTools" to ToolParameter(
            name = "disallowedTools",
            type = ParameterType.ARRAY,
            description = "工具黑名单（字符串数组，先于白名单生效；edit 省略则保留原值）",
            required = false
        ),
        "inject" to ToolParameter(
            name = "inject",
            type = ParameterType.ARRAY,
            description = "要注入子代理提示词的片段（字符串数组，可选值 base、mainRules、skills、memory、projectRules；create 省略默认 [base, skills, memory, projectRules]；空数组或 [none] 表示都不注入；edit 省略则保留原值）",
            required = false
        ),
        "prompt" to ToolParameter(
            name = "prompt",
            type = ParameterType.STRING,
            description = "子代理自身的系统提示词正文（create 必填；edit 省略则保留原值）",
            required = false
        ),
        "scope" to ToolParameter(
            name = "scope",
            type = ParameterType.STRING,
            description = "配置作用域：global（全局 ~/.aiverse/agents/，默认）或 project（当前工作区 .aiverse/agents/，同名时项目级优先）",
            enum = listOf("global", "project"),
            required = false
        ),
        "enabled" to ToolParameter(
            name = "enabled",
            type = ParameterType.BOOLEAN,
            description = "是否启用（仅 disable 操作必填）：true=启用，false=禁用",
            required = false
        )
    )

    override fun buildPermissionRequest(
        callId: String,
        args: Map<String, JsonElement>,
        argsPreview: String
    ): PendingToolPermission {
        val action = args["action"]?.jsonPrimitive?.contentOrNull ?: "unknown"
        val name = args["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "未指定"
        val scope = resolveScope(args)
        val scopeLabel = scopeLabel(scope)
        val summary = when (action) {
            "create" -> "创建子代理：$name（$scopeLabel）"
            "edit" -> "编辑子代理：$name（$scopeLabel）"
            "delete" -> "删除子代理：$name（$scopeLabel）"
            "disable" -> "设置子代理状态：$name（$scopeLabel）"
            "list" -> "列出子代理"
            else -> "管理子代理"
        }
        return PendingToolPermission(
            id = callId,
            toolName = this.name,
            title = appContext.getString(R.string.tool_agent_confirm_title),
            summary = summary,
            details = "操作：$action\n子代理：$name\n作用域：$scopeLabel\n该操作会修改自定义子代理定义，保存后当前会话后续轮次即可生效。\n注意：禁用名单按名字取全局与项目并集。",
            argsPreview = argsPreview
        )
    }

    override suspend fun execute(args: Map<String, JsonElement>): ToolResult {
        val action = args["action"]?.jsonPrimitive?.contentOrNull
            ?: return ToolResult.Error("缺少必需参数：action")
        val scope = resolveScope(args)
        val scopeLabel = scopeLabel(scope)

        return try {
            when (action) {
                "list" -> listAgents()
                "create" -> createAgent(args, scope, scopeLabel)
                "edit" -> editAgent(args, scope, scopeLabel)
                "delete" -> deleteAgent(args, scope, scopeLabel)
                "disable" -> setDisabled(args, scopeLabel)
                else -> ToolResult.Error("未知的 action：$action")
            }
        } catch (e: InvalidArgument) {
            ToolResult.Error(e.message ?: appContext.getString(R.string.tool_agent_invalid_args))
        } catch (e: Exception) {
            FileLogger.e(TAG, "manage_agent 执行失败: ${e.message}", e)
            ToolResult.Error(appContext.getString(R.string.tool_agent_io_failed))
        }
    }

    /** 列出全部生效定义（含来源作用域与是否禁用），同名项目级优先。 */
    private fun listAgents(): ToolResult {
        val disabled = agentRepository.disabledNames()
        val root = buildJsonObject {
            putJsonArray("agents") {
                agentRepository.listAll().forEach { entry ->
                    val def = entry.definition
                    add(buildJsonObject {
                        put("name", def.name)
                        put("description", def.description)
                        put("scope", scopeToken(entry.scope))
                        put("disabled", def.name.lowercase() in disabled)
                        def.providerId?.let { put("provider", it) }
                        def.model?.let { put("model", it) }
                        def.reasoningEffort?.let { put("reasoningEffort", it) }
                        def.mode?.let { put("mode", it.name.lowercase()) }
                        putJsonArray("tools") { def.allowedTools.forEach { add(JsonPrimitive(it)) } }
                        putJsonArray("disallowedTools") { def.disallowedTools.forEach { add(JsonPrimitive(it)) } }
                        putJsonArray("inject") { def.inject.forEach { add(JsonPrimitive(it.token)) } }
                    })
                }
            }
        }
        return ToolResult.Success(root)
    }

    private fun createAgent(
        args: Map<String, JsonElement>,
        scope: AgentDefinitionScope,
        scopeLabel: String
    ): ToolResult {
        val name = requiredName(args) ?: return ToolResult.Error("create 缺少必需参数：name")
        val prompt = args["prompt"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (prompt.isBlank()) return ToolResult.Error(appContext.getString(R.string.tool_agent_empty_prompt))
        val description = args["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

        val form = AgentDefinitionForm(
            name = name,
            description = description,
            providerId = optionalText(args, "provider"),
            model = optionalText(args, "model"),
            reasoningEffort = parseReasoningEffort(args),
            mode = parseMode(args),
            allowedTools = parseStringArray(args, "tools") ?: emptyList(),
            disallowedTools = parseStringArray(args, "disallowedTools") ?: emptyList(),
            inject = parseInject(args) ?: AgentDefinition.DEFAULT_INJECT,
            prompt = prompt
        )
        val error = agentRepository.save(form, scope)
        return error?.let { saveError(it, name) }
            ?: ToolResult.Success(JsonPrimitive(appContext.getString(R.string.tool_agent_created, scopeLabel, name)))
    }

    private fun editAgent(
        args: Map<String, JsonElement>,
        scope: AgentDefinitionScope,
        scopeLabel: String
    ): ToolResult {
        val originalName = requiredName(args) ?: return ToolResult.Error("edit 缺少必需参数：name")
        val existing = agentRepository.listAll().firstOrNull {
            it.scope == scope && it.definition.name.equals(originalName, ignoreCase = true)
        }?.definition
            ?: return ToolResult.Error(appContext.getString(R.string.tool_agent_not_found, scopeLabel, originalName))

        val newName = args["new_name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        val targetName = newName ?: originalName

        val prompt = if ("prompt" in args) {
            args["prompt"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        } else {
            existing.prompt
        }
        if (prompt.isBlank()) return ToolResult.Error(appContext.getString(R.string.tool_agent_empty_prompt))
        val description = if ("description" in args) {
            args["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        } else {
            existing.description
        }

        val form = AgentDefinitionForm(
            name = targetName,
            description = description,
            providerId = if ("provider" in args) optionalText(args, "provider") else existing.providerId,
            model = if ("model" in args) optionalText(args, "model") else existing.model,
            reasoningEffort = if ("reasoningEffort" in args) parseReasoningEffort(args) else existing.reasoningEffort,
            mode = if ("mode" in args) parseMode(args) else existing.mode,
            allowedTools = parseStringArray(args, "tools") ?: existing.allowedTools,
            disallowedTools = parseStringArray(args, "disallowedTools") ?: existing.disallowedTools,
            inject = parseInject(args) ?: existing.inject,
            prompt = prompt
        )
        val error = agentRepository.save(form, scope, originalName = originalName)
        return error?.let { saveError(it, targetName) }
            ?: ToolResult.Success(JsonPrimitive(appContext.getString(R.string.tool_agent_updated, scopeLabel, targetName)))
    }

    private fun deleteAgent(
        args: Map<String, JsonElement>,
        scope: AgentDefinitionScope,
        scopeLabel: String
    ): ToolResult {
        val name = requiredName(args) ?: return ToolResult.Error("delete 缺少必需参数：name")
        val ok = agentRepository.delete(name, scope)
        return if (ok) {
            ToolResult.Success(JsonPrimitive(appContext.getString(R.string.tool_agent_deleted, scopeLabel, name)))
        } else {
            ToolResult.Error(appContext.getString(R.string.tool_agent_not_found, scopeLabel, name))
        }
    }

    /**
     * 禁用/启用：禁用名单按名字存于 agents.json，生效集合取全局与项目的并集。
     * 因此在一个作用域解除禁用后，另一作用域若仍禁用同名项，该子代理仍保持禁用。
     */
    private fun setDisabled(
        args: Map<String, JsonElement>,
        scopeLabel: String
    ): ToolResult {
        val name = requiredName(args) ?: return ToolResult.Error("disable 缺少必需参数：name")
        val exists = agentRepository.listAll().any { it.definition.name.equals(name, ignoreCase = true) }
        if (!exists) return ToolResult.Error(appContext.getString(R.string.tool_agent_not_found, scopeLabel, name))
        val enabled = args["enabled"]?.jsonPrimitive?.booleanOrNull
            ?: return ToolResult.Error("disable 缺少必需参数：enabled")
        val scope = resolveScope(args)
        agentRepository.setDisabled(name, disabled = !enabled, scope)
        if (enabled && agentRepository.isDisabled(name)) {
            return ToolResult.Success(JsonPrimitive(appContext.getString(R.string.tool_agent_enable_blocked, scopeLabel, name)))
        }
        val res = if (enabled) R.string.tool_agent_set_enabled else R.string.tool_agent_set_disabled
        return ToolResult.Success(JsonPrimitive(appContext.getString(res, scopeLabel, name)))
    }

    private fun requiredName(args: Map<String, JsonElement>): String? =
        args["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }

    /** 可选文本参数：缺省或空白返回 null（表示继承父会话 / 清除该字段）。 */
    private fun optionalText(args: Map<String, JsonElement>, key: String): String? {
        val element = args[key] ?: return null
        if (element is JsonNull) return null
        val primitive = element as? JsonPrimitive
            ?: throw InvalidArgument(appContext.getString(R.string.tool_agent_invalid_args))
        if (!primitive.isString) throw InvalidArgument(appContext.getString(R.string.tool_agent_invalid_args))
        return primitive.content.trim().takeIf { it.isNotBlank() }
    }

    private fun parseReasoningEffort(args: Map<String, JsonElement>): String? {
        val raw = optionalText(args, "reasoningEffort") ?: return null
        val value = raw.lowercase()
        val allowed = ReasoningEffort.entries.map { it.apiValue }
        if (value !in allowed) {
            throw InvalidArgument(
                appContext.getString(
                    R.string.tool_agent_invalid_enum,
                    "reasoningEffort",
                    raw,
                    allowed.joinToString(", ")
                )
            )
        }
        return value
    }

    private fun parseMode(args: Map<String, JsonElement>): AgentMode? {
        val raw = optionalText(args, "mode") ?: return null
        val mode = AgentMode.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        if (mode == null) {
            throw InvalidArgument(
                appContext.getString(
                    R.string.tool_agent_invalid_enum,
                    "mode",
                    raw,
                    AgentMode.entries.joinToString(", ") { it.name.lowercase() }
                )
            )
        }
        return mode
    }

    /** 解析字符串数组参数；参数缺省返回 null，存在但格式不合法抛出 [InvalidArgument]。 */
    private fun parseStringArray(args: Map<String, JsonElement>, key: String): List<String>? {
        if (key !in args) return null
        if (args[key] is JsonNull) return null
        val array = args[key] as? JsonArray
            ?: throw InvalidArgument(appContext.getString(R.string.tool_agent_invalid_array, key))
        return array.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    /** 解析 inject 片段；参数缺省返回 null，空数组或 [none] 返回空集（表示不注入任何片段）。 */
    private fun parseInject(args: Map<String, JsonElement>): Set<InjectPart>? {
        val tokens = parseStringArray(args, "inject") ?: return null
        if (tokens.isEmpty() || (tokens.size == 1 && tokens.first().equals("none", ignoreCase = true))) {
            return emptySet()
        }
        return tokens.map { token ->
            InjectPart.fromToken(token) ?: throw InvalidArgument(
                appContext.getString(
                    R.string.tool_agent_invalid_inject,
                    token,
                    InjectPart.entries.joinToString(", ") { it.token }
                )
            )
        }.toSet()
    }

    private fun saveError(error: AgentSaveError, name: String): ToolResult = when (error) {
        AgentSaveError.INVALID_NAME -> ToolResult.Error(appContext.getString(R.string.tool_agent_invalid_name, name))
        AgentSaveError.EMPTY_PROMPT -> ToolResult.Error(appContext.getString(R.string.tool_agent_empty_prompt))
        AgentSaveError.NAME_CONFLICT -> ToolResult.Error(appContext.getString(R.string.tool_agent_name_conflict, name))
        AgentSaveError.IO_FAILED -> ToolResult.Error(appContext.getString(R.string.tool_agent_io_failed))
    }

    private fun resolveScope(args: Map<String, JsonElement>): AgentDefinitionScope =
        when (args["scope"]?.jsonPrimitive?.contentOrNull) {
            "project", "PROJECT" -> AgentDefinitionScope.PROJECT
            else -> AgentDefinitionScope.GLOBAL
        }

    private fun scopeToken(scope: AgentDefinitionScope): String =
        if (scope == AgentDefinitionScope.PROJECT) "project" else "global"

    private fun scopeLabel(scope: AgentDefinitionScope): String =
        appContext.getString(if (scope == AgentDefinitionScope.PROJECT) R.string.mcp_scope_project else R.string.mcp_scope_global)
}