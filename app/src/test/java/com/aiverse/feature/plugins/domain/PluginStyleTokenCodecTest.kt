package com.aiverse.feature.plugins.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** 配置页写入的外观覆盖值：字段级合并、编解码与校验。 */
class PluginStyleTokenCodecTest {

    private fun parse(text: String) = PluginStyleTokenCodec.fromJson(
        Json.parseToJsonElement(text) as JsonObject
    )

    @Test
    fun fromJson_readsEveryField() {
        val tokens = parse(
            """
            {
              "chatInputRadius": 18, "cardRadius": 20, "buttonRadius": 6, "fieldRadius": 8,
              "bubbleRadius": 22, "imageRadius": 4,
              "userBubbleOpacity": 80, "assistantBubbleOpacity": 90, "chatPanelOpacity": 70,
              "topBarOpacity": 60, "drawerOpacity": 50,
              "bubbleUserColor": "primary", "bubbleUserTextColor": "#FF0000",
              "topBarColor": "#80FFFFFF", "topBarTextColor": "onSurface",
              "drawerColor": "cardSurface", "drawerTextColor": "onSurfaceVariant",
              "iconColor": "outline",
              "chatInputMinHeight": 56, "chatInputShadow": 0
            }
            """
        )
        assertEquals(18, tokens.chatInputRadius)
        assertEquals(20, tokens.cardRadius)
        assertEquals(6, tokens.buttonRadius)
        assertEquals(8, tokens.fieldRadius)
        assertEquals(22, tokens.bubbleRadius)
        assertEquals(4, tokens.imageRadius)
        assertEquals(80, tokens.userBubbleOpacity)
        assertEquals(90, tokens.assistantBubbleOpacity)
        assertEquals(70, tokens.chatPanelOpacity)
        assertEquals(60, tokens.topBarOpacity)
        assertEquals(50, tokens.drawerOpacity)
        assertEquals("primary", tokens.bubbleUserColor)
        assertEquals("#FF0000", tokens.bubbleUserTextColor)
        assertEquals("#80FFFFFF", tokens.topBarColor)
        assertEquals("onSurface", tokens.topBarTextColor)
        assertEquals("cardSurface", tokens.drawerColor)
        assertEquals("onSurfaceVariant", tokens.drawerTextColor)
        assertEquals("outline", tokens.iconColor)
        assertEquals(56, tokens.chatInputMinHeight)
        assertEquals(0, tokens.chatInputShadow)
    }

    @Test
    fun fromJson_emptyObjectIsBlank() {
        val tokens = parse("{}")
        assertTrue(PluginStyleTokenCodec.isBlank(tokens))
        assertEquals(0, PluginStyleTokenCodec.toJson(tokens).size)
    }

    @Test
    fun fromJson_roundTripsThroughJson() {
        val source = buildJsonObject {
            put("cardRadius", 24)
            put("drawerOpacity", 40)
            put("iconColor", "#123456")
        }
        val tokens = PluginStyleTokenCodec.fromJson(source)
        assertEquals(source, PluginStyleTokenCodec.toJson(tokens))
    }

    @Test
    fun fromJson_rejectsUnknownField() {
        assertInvalid("""{"cornerRadius": 8}""", "cornerRadius")
    }

    @Test
    fun fromJson_rejectsOutOfRange() {
        assertInvalid("""{"bubbleRadius": 49}""", "bubbleRadius")
        assertInvalid("""{"userBubbleOpacity": 9}""", "userBubbleOpacity")
        assertInvalid("""{"chatInputMinHeight": 161}""", "chatInputMinHeight")
        assertInvalid("""{"chatInputShadow": 41}""", "chatInputShadow")
        // 负数与超上限都拦，避免宿主拿到清单里不可能出现的值。
        assertInvalid("""{"cardRadius": -1}""", "cardRadius")
    }

    @Test
    fun fromJson_rejectsNonIntegerAndStringifiedNumbers() {
        assertInvalid("""{"cardRadius": 12.5}""", "cardRadius")
        assertInvalid("""{"cardRadius": "12"}""", "cardRadius")
        assertInvalid("""{"cardRadius": true}""", "cardRadius")
    }

    @Test
    fun fromJson_rejectsBadColor() {
        assertInvalid("""{"iconColor": "red"}""", "iconColor")
        assertInvalid("""{"iconColor": "#FFF"}""", "iconColor")
        assertInvalid("""{"iconColor": ""}""", "iconColor")
    }

    @Test
    fun mergeOver_overrideWinsPerField() {
        val base = PluginStyleTokensRef(cardRadius = 12, bubbleRadius = 10, iconColor = "outline")
        val override = PluginStyleTokensRef(cardRadius = 24)
        val merged = PluginStyleTokenCodec.mergeOver(base, override)
        assertEquals(24, merged.cardRadius)
        // 覆盖值没写的字段继续沿用清单声明。
        assertEquals(10, merged.bubbleRadius)
        assertEquals("outline", merged.iconColor)
    }

    @Test
    fun mergeOver_handlesMissingSides() {
        val only = PluginStyleTokensRef(cardRadius = 16)
        assertEquals(16, PluginStyleTokenCodec.mergeOver(null, only).cardRadius)
        assertEquals(16, PluginStyleTokenCodec.mergeOver(only, null).cardRadius)
        assertNull(PluginStyleTokenCodec.mergeOver(null, null).cardRadius)
    }

    private fun assertInvalid(json: String, field: String) {
        try {
            parse(json)
            fail("应拒绝非法覆盖值: $json")
        } catch (e: PluginHostException) {
            assertEquals("PARAM_INVALID", e.code)
            assertTrue("错误信息应指出字段 $field，实际: ${e.message}", e.message.contains(field))
        }
    }
}