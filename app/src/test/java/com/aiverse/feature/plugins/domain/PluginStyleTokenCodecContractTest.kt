package com.aiverse.feature.plugins.domain

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginStyleTokenCodecContractTest {
    private fun assertHostError(code: String, block: () -> Unit) {
        val e = runCatching(block).exceptionOrNull()
        assertTrue(e is PluginHostException)
        assertEquals(code, (e as PluginHostException).code)
    }

    @Test fun rangesMatchDocumentedBounds() {
        assertEquals(0..48, PluginStyleTokenCodec.RADIUS_RANGE)
        assertEquals(10..100, PluginStyleTokenCodec.OPACITY_RANGE)
        assertEquals(0..160, PluginStyleTokenCodec.SIZE_RANGE)
        assertEquals(0..40, PluginStyleTokenCodec.SHADOW_RANGE)
        assertEquals(13, PluginStyleTokenCodec.NUMERIC_KEYS.size)
        assertEquals(7, PluginStyleTokenCodec.COLOR_KEYS.size)
        assertEquals(2, PluginStyleTokenCodec.BUBBLE_STYLE_KEYS.size)
        assertEquals(22, PluginStyleTokenCodec.ALL_KEYS.size)
    }

    @Test fun emptyTokensAreBlankAndSerializeEmpty() {
        val t = PluginStyleTokensRef.empty()
        assertTrue(PluginStyleTokenCodec.isBlank(t))
        assertTrue(PluginStyleTokenCodec.toJson(t).isEmpty())
    }

    @Test fun populatedTokensAreNotBlank() {
        assertFalse(PluginStyleTokenCodec.isBlank(PluginStyleTokensRef(cardRadius = 12)))
        assertFalse(PluginStyleTokenCodec.isBlank(PluginStyleTokensRef(iconColor = "#fff")))
        assertFalse(PluginStyleTokenCodec.isBlank(PluginStyleTokensRef(chatInputShadow = 0)))
    }

    @Test fun allNumericFieldsRoundTripJson() {
        val t = PluginStyleTokensRef(
            chatInputRadius = 1, cardRadius = 2, buttonRadius = 3, fieldRadius = 4,
            bubbleRadius = 5, imageRadius = 6, userBubbleOpacity = 10, assistantBubbleOpacity = 100,
            chatPanelOpacity = 50, topBarOpacity = 60, drawerOpacity = 70,
            chatInputMinHeight = 0, chatInputShadow = 40
        )
        val json = PluginStyleTokenCodec.toJson(t)
        assertEquals(13, json.size)
        assertEquals(t, PluginStyleTokenCodec.fromJson(json))
        assertEquals(JsonPrimitive(10), json["userBubbleOpacity"])
        assertEquals(JsonPrimitive(100), json["assistantBubbleOpacity"])
    }

    @Test fun allColorFieldsRoundTripJson() {
        val t = PluginStyleTokensRef(
            bubbleUserColor = "primary", bubbleUserTextColor = "#ffffffff",
            topBarColor = "secondary", topBarTextColor = "surface", drawerColor = "#112233",
            drawerTextColor = "#ff112233", iconColor = "#AABBCC"
        )
        val json = PluginStyleTokenCodec.toJson(t)
        assertEquals(7, json.size)
        assertEquals(t, PluginStyleTokenCodec.fromJson(json))
        assertEquals("secondary", (json["topBarColor"] as JsonPrimitive).content)
    }

    @Test fun bubbleStyleFieldsRoundTripJsonAndMerge() {
        val t = PluginStyleTokensRef(userBubbleStyle = "comic", assistantBubbleStyle = "soft_shadow")
        val json = PluginStyleTokenCodec.toJson(t)
        assertEquals(2, json.size)
        assertEquals(t, PluginStyleTokenCodec.fromJson(json))
        val merged = PluginStyleTokenCodec.mergeOver(
            PluginStyleTokensRef(userBubbleStyle = "comic", assistantBubbleStyle = "no_bubble"),
            PluginStyleTokensRef(assistantBubbleStyle = "fresh_green")
        )
        assertEquals("comic", merged.userBubbleStyle)
        assertEquals("fresh_green", merged.assistantBubbleStyle)
    }

    @Test fun invalidBubbleStyleIdsAreRejected() {
        listOf("", "COMIC", "bubble", "round").forEach { bad ->
            assertHostError("PARAM_INVALID") {
                PluginStyleTokenCodec.fromJson(JsonObject(mapOf("userBubbleStyle" to JsonPrimitive(bad))))
            }
            assertHostError("PARAM_INVALID") {
                PluginStyleTokenCodec.fromJson(JsonObject(mapOf("assistantBubbleStyle" to JsonPrimitive(bad))))
            }
        }
        assertHostError("PARAM_INVALID") {
            PluginStyleTokenCodec.fromJson(JsonObject(mapOf("userBubbleStyle" to JsonPrimitive(1))))
        }
    }

    @Test fun everyChatBubbleStyleIdIsAccepted() {
        listOf("no_bubble", "classic_outline", "soft_shadow", "minimal_white", "dark_mode", "comic", "fresh_green", "heartbeat", "original")
            .forEach { id ->
                assertEquals(id, PluginStyleTokenCodec.fromJson(buildJsonObject { put("userBubbleStyle", id) }).userBubbleStyle)
                assertEquals(id, PluginStyleTokenCodec.fromJson(buildJsonObject { put("assistantBubbleStyle", id) }).assistantBubbleStyle)
            }
    }

    @Test fun unknownKeyIsRejectedWithFieldName() {
        val e = runCatching { PluginStyleTokenCodec.fromJson(JsonObject(mapOf("wat" to JsonPrimitive(1)))) }.exceptionOrNull()
        assertTrue(e is PluginHostException)
        assertEquals("PARAM_INVALID", (e as PluginHostException).code)
        assertTrue(e.message!!.contains("wat"))
    }

    @Test fun numericFieldsRejectStringNonIntAndOutOfRange() {
        assertHostError("PARAM_INVALID") { PluginStyleTokenCodec.fromJson(JsonObject(mapOf("cardRadius" to JsonPrimitive("12")))) }
        assertHostError("PARAM_INVALID") { PluginStyleTokenCodec.fromJson(JsonObject(mapOf("cardRadius" to JsonPrimitive("x")))) }
        assertHostError("PARAM_INVALID") { PluginStyleTokenCodec.fromJson(JsonObject(mapOf("cardRadius" to JsonPrimitive(49)))) }
        assertHostError("PARAM_INVALID") { PluginStyleTokenCodec.fromJson(JsonObject(mapOf("cardRadius" to JsonPrimitive(-1)))) }
        assertHostError("PARAM_INVALID") { PluginStyleTokenCodec.fromJson(JsonObject(mapOf("userBubbleOpacity" to JsonPrimitive(9)))) }
        assertHostError("PARAM_INVALID") { PluginStyleTokenCodec.fromJson(JsonObject(mapOf("userBubbleOpacity" to JsonPrimitive(101)))) }
    }

    @Test fun numericBoundariesAreAccepted() {
        assertEquals(0, PluginStyleTokenCodec.fromJson(buildJsonObject { put("cardRadius", 0) }).cardRadius)
        assertEquals(48, PluginStyleTokenCodec.fromJson(buildJsonObject { put("cardRadius", 48) }).cardRadius)
        assertEquals(10, PluginStyleTokenCodec.fromJson(buildJsonObject { put("userBubbleOpacity", 10) }).userBubbleOpacity)
        assertEquals(100, PluginStyleTokenCodec.fromJson(buildJsonObject { put("userBubbleOpacity", 100) }).userBubbleOpacity)
        assertEquals(0, PluginStyleTokenCodec.fromJson(buildJsonObject { put("chatInputMinHeight", 0) }).chatInputMinHeight)
        assertEquals(160, PluginStyleTokenCodec.fromJson(buildJsonObject { put("chatInputMinHeight", 160) }).chatInputMinHeight)
        assertEquals(40, PluginStyleTokenCodec.fromJson(buildJsonObject { put("chatInputShadow", 40) }).chatInputShadow)
    }

    @Test fun invalidColorValuesRejected() {
        listOf("", "red", "#12", "#12345", "#GGGGGG", "#1234567").forEach { bad ->
            assertHostError("PARAM_INVALID") {
                PluginStyleTokenCodec.fromJson(JsonObject(mapOf("iconColor" to JsonPrimitive(bad))))
            }
        }
    }

    @Test fun mergeOverPrefersOverrideFieldByField() {
        val base = PluginStyleTokensRef(cardRadius = 10, buttonRadius = 8, iconColor = "accent")
        val over = PluginStyleTokensRef(cardRadius = 20, fieldRadius = 6)
        val m = PluginStyleTokenCodec.mergeOver(base, over)
        assertEquals(20, m.cardRadius)
        assertEquals(8, m.buttonRadius)
        assertEquals(6, m.fieldRadius)
        assertEquals("accent", m.iconColor)
        assertNull(m.chatInputRadius)
    }

    @Test fun mergeOverHandlesNullsAndZeroAsExplicitOverride() {
        val base = PluginStyleTokensRef(cardRadius = 10)
        assertEquals(base, PluginStyleTokenCodec.mergeOver(base, null))
        assertEquals(base, PluginStyleTokenCodec.mergeOver(null, base))
        assertTrue(PluginStyleTokenCodec.isBlank(PluginStyleTokenCodec.mergeOver(null, null)))
        val zero = PluginStyleTokenCodec.mergeOver(base, PluginStyleTokensRef(cardRadius = 0))
        assertEquals(0, zero.cardRadius)
    }
}
