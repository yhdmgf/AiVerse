package com.aiverse.feature.agent.domain.mode

import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.plugins.domain.LocalizedText

/**
 * 插件贡献的工作模式。它不引入新的权限语义：权限判定使用 [baseMode] 对应的内置模式，
 * 自定义部分只有名称、图标、系统提示词和工具白名单/黑名单。
 */
data class CustomMode(
    val pluginId: String,
    val pluginName: LocalizedText,
    val localId: String,
    val name: LocalizedText,
    val description: LocalizedText,
    val icon: String,
    val baseMode: AgentMode,
    val prompt: String,
    val toolsAllow: Set<String> = emptySet(),
    val toolsDeny: Set<String> = emptySet()
) {
    /** 全局唯一键：`<插件ID>:<局部ID>`，写入会话的 customModeId。 */
    val key: String get() = "$pluginId:$localId"

    fun displayName(languageTag: String): String = name.resolve(languageTag)

    fun displayDescription(languageTag: String): String = description.resolve(languageTag)

    companion object {
        fun baseModeFromWire(raw: String?): AgentMode? = when (raw?.trim()?.lowercase()) {
            "build" -> AgentMode.BUILD
            "plan" -> AgentMode.PLAN
            "expert" -> AgentMode.EXPERT
            else -> null
        }
    }
}
