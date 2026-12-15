package com.aiverse.feature.agent.domain.mcp

import kotlinx.serialization.Serializable

// 远程 HTTP（含 url）或本地 stdio（含 command）两种形态，由 isStdio 推断。
@Serializable
data class McpServerConfig(
    val name: String,
    val url: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val command: String? = null,
    val args: List<String> = emptyList(),
    val env: Map<String, String> = emptyMap(),
    val enabled: Boolean = true,
    val disabledTools: Set<String> = emptySet(),
    val auth: McpAuthConfig? = null,
    /** 远程传输形态：null / "http" 走流式 HTTP（新版规范），"sse" 走旧版 HTTP+SSE。 */
    val transport: String? = null
) {
    val isStdio: Boolean get() = !command.isNullOrBlank()

    /** 旧版「HTTP + SSE」传输：server 常见于 `.../sse`，只认 `event: endpoint` 会话那套协议。 */
    val isLegacySse: Boolean
        get() = transport?.equals(TRANSPORT_SSE, ignoreCase = true) == true

    companion object {
        /**
         * 名称只是别名，可以含中文等 Unicode 字母、数字（允许 `_` 与 `-`，不允许空格与符号）。
         * 它拼进 function-calling 工具名时由 [McpTool.buildNamespacedName] 转写成 ASCII 并补短哈希，
         * 所以中文名不会再被拒绝，也不会因为转写后同名而互相覆盖。
         */
        const val TRANSPORT_SSE = "sse"
        const val TRANSPORT_HTTP = "http"

        private val NAME_REGEX = Regex("[\\p{L}\\p{N}_-]+")

        fun isValidName(name: String): Boolean = NAME_REGEX.matches(name)
    }
}

/**
 * 远程 MCP server 的认证配置（仅 HTTP 形态有效）。目前只支持 OAuth；
 * 令牌与 client_secret 不入此结构，另存于 [com.aiverse.feature.agent.domain.mcp.auth.McpTokenStore]。
 */
@Serializable
data class McpAuthConfig(
    val type: String = TYPE_OAUTH,
    /** 预注册的 OAuth client_id；留空则尝试动态客户端注册。 */
    val clientId: String? = null,
    /** 覆盖发现到的授权服务器 issuer（例如资源元数据未声明时手动指定）。 */
    val authServer: String? = null,
    /** 显式请求的 scope；留空则按 401 挑战与元数据推导。 */
    val scopes: List<String>? = null
) {
    companion object {
        const val TYPE_OAUTH = "oauth"
    }
}
