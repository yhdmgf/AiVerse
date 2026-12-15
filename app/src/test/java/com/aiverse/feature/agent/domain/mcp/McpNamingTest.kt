package com.aiverse.feature.agent.domain.mcp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** MCP 命名：拼给模型的工具名必须符合 function-calling 规范（^[a-zA-Z0-9_-]{1,64}$）。 */
class McpNamingTest {

    private val functionCallingName = Regex("[a-zA-Z0-9_-]{1,64}")

    @Test
    fun nonAsciiServerName_isSanitizedToAscii() {
        val name = McpTool.buildNamespacedName("淘宝", "query")
        assertTrue(name, functionCallingName.matches(name))
    }

    @Test
    fun nonAsciiToolName_isSanitizedToAscii() {
        val name = McpTool.buildNamespacedName("github", "查询仓库")
        assertTrue(name, functionCallingName.matches(name))
    }

    @Test
    fun asciiNames_areKeptAsIs() {
        assertEquals("mcp__github__list-issues", McpTool.buildNamespacedName("github", "list-issues"))
    }

    @Test
    fun longName_staysWithinLimit() {
        val name = McpTool.buildNamespacedName("a".repeat(80), "b".repeat(80))
        assertEquals(64, name.length)
        assertTrue(name, functionCallingName.matches(name))
    }

    @Test
    fun serverNameValidation_acceptsChineseAndAscii() {
        assertTrue(McpServerConfig.isValidName("github"))
        assertTrue(McpServerConfig.isValidName("my-server_1"))
        assertTrue(McpServerConfig.isValidName("淘宝"))
        assertTrue(McpServerConfig.isValidName("我的-服务器_1"))
        assertFalse(McpServerConfig.isValidName("my server"))
        assertFalse(McpServerConfig.isValidName(""))
    }

    @Test
    fun chineseNames_withSameSanitizedForm_stillGetDistinctToolNames() {
        val taobao = McpTool.buildNamespacedName("淘宝", "查询")
        val jd = McpTool.buildNamespacedName("京东", "查询")
        assertTrue(taobao, functionCallingName.matches(taobao))
        assertTrue(jd, functionCallingName.matches(jd))
        assertNotEquals(taobao, jd)
    }

    @Test
    fun chineseToolNames_onSameServer_areDistinct() {
        val a = McpTool.buildNamespacedName("myserver", "读取文件")
        val b = McpTool.buildNamespacedName("myserver", "写入文件")
        assertNotEquals(a, b)
        assertTrue(a, functionCallingName.matches(a))
        assertTrue(b, functionCallingName.matches(b))
    }

    @Test
    fun chineseNames_areDeterministic() {
        assertEquals(
            McpTool.buildNamespacedName("淘宝", "查询"),
            McpTool.buildNamespacedName("淘宝", "查询")
        )
    }
}