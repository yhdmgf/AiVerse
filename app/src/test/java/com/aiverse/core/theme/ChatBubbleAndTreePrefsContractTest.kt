package com.aiverse.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatBubbleAndTreePrefsContractTest {
    @Test fun bubbleStylesHaveNineUniqueIdsAndFallbackToClassicOutline() {
        assertEquals(9, ChatBubbleStyle.entries.size)
        assertEquals(9, ChatBubbleStyle.entries.map { it.id }.toSet().size)
        assertEquals(ChatBubbleStyle.NO_BUBBLE, ChatBubbleStyle.fromId("no_bubble"))
        assertEquals(ChatBubbleStyle.HEARTBEAT, ChatBubbleStyle.fromId("heartbeat"))
        assertEquals(ChatBubbleStyle.ORIGINAL, ChatBubbleStyle.fromId("original"))
        assertEquals(ChatBubbleStyle.CLASSIC_OUTLINE, ChatBubbleStyle.fromId(null))
        assertEquals(ChatBubbleStyle.CLASSIC_OUTLINE, ChatBubbleStyle.fromId(""))
        assertEquals(ChatBubbleStyle.CLASSIC_OUTLINE, ChatBubbleStyle.fromId("NO_BUBBLE"))
        assertEquals(ChatBubbleStyle.COMIC, ChatBubbleStyle.defaultFor(ChatBubbleRole.USER))
        assertEquals(ChatBubbleStyle.NO_BUBBLE, ChatBubbleStyle.defaultFor(ChatBubbleRole.ASSISTANT))
    }

    @Test fun fileTreePrefsDefaultMatchesLegacyBehavior() {
        val d = FileTreeDisplayPrefs.Default
        assertEquals(FileNameDisplay.SINGLE_LINE_SCROLL, d.fileNameDisplay)
        assertTrue(d.showHiddenFiles)
        assertEquals(FileTreeIndentDensity.STANDARD, d.indentDensity)
        assertTrue(d.mutedColoring)
        assertEquals(FileTreeDisplayPrefs(), d)
    }

    @Test fun fileNameDisplayIdsRoundTripAndUnknownFallsBack() {
        assertEquals(3, FileNameDisplay.entries.size)
        FileNameDisplay.entries.forEach { assertEquals(it, FileNameDisplay.fromId(it.id)) }
        assertEquals(FileNameDisplay.SINGLE_LINE_SCROLL, FileNameDisplay.fromId(null))
        assertEquals(FileNameDisplay.SINGLE_LINE_SCROLL, FileNameDisplay.fromId("two_lines "))
        assertEquals("single_line_scroll", FileNameDisplay.SINGLE_LINE_SCROLL.id)
        assertEquals("two_lines", FileNameDisplay.TWO_LINES.id)
        assertEquals("single_line_ellipsis", FileNameDisplay.SINGLE_LINE_ELLIPSIS.id)
    }

    @Test fun indentDensityIdsAndDpValues() {
        assertEquals(2, FileTreeIndentDensity.entries.size)
        assertEquals(10, FileTreeIndentDensity.COMPACT.indentDp)
        assertEquals(16, FileTreeIndentDensity.STANDARD.indentDp)
        assertEquals(FileTreeIndentDensity.COMPACT, FileTreeIndentDensity.fromId("compact"))
        assertEquals(FileTreeIndentDensity.STANDARD, FileTreeIndentDensity.fromId("standard"))
        assertEquals(FileTreeIndentDensity.STANDARD, FileTreeIndentDensity.fromId(null))
        assertEquals(FileTreeIndentDensity.STANDARD, FileTreeIndentDensity.fromId("huge"))
    }

    @Test fun fileTreePrefsCopyKeepsOtherSettings() {
        val changed = FileTreeDisplayPrefs.Default.copy(fileNameDisplay = FileNameDisplay.TWO_LINES, showHiddenFiles = false)
        assertEquals(FileNameDisplay.TWO_LINES, changed.fileNameDisplay)
        assertFalse(changed.showHiddenFiles)
        assertEquals(FileTreeIndentDensity.STANDARD, changed.indentDensity)
        assertTrue(changed.mutedColoring)
        assertEquals(FileTreeDisplayPrefs.Default, changed.copy(fileNameDisplay = FileNameDisplay.SINGLE_LINE_SCROLL, showHiddenFiles = true))
    }

    @Test fun pluginOverrideDefaultsAreAllNull() {
        val o = PluginStyleOverride()
        assertEquals(null, o.cardRadius); assertEquals(null, o.bubbleRadius); assertEquals(null, o.bubbleUserColor)
        assertEquals(null, o.topBarColor); assertEquals(null, o.drawerColor); assertEquals(null, o.iconColor); assertEquals(null, o.chatInput)
        assertEquals(null, o.userBubbleStyle); assertEquals(null, o.assistantBubbleStyle)
        assertEquals(o, o.copy())
        val c = ChatInputStyleOverride(minHeight = 48, cornerRadius = 12, shadow = 2)
        assertEquals(48, o.copy(chatInput = c).chatInput!!.minHeight)
        assertEquals(12, c.cornerRadius)
        assertEquals(null, ChatInputStyleOverride(null, null, null).shadow)
    }

    @Test fun pluginStyleColorTokensValidateSemanticNamesAndHex() {
        assertEquals(16, PluginStyleColorTokens.ALL.size)
        assertTrue("primary" in PluginStyleColorTokens.ALL)
        assertTrue("pageBackground" in PluginStyleColorTokens.ALL)
        PluginStyleColorTokens.ALL.forEach { assertTrue(it, PluginStyleColorTokens.isValidColor(it)) }
        assertTrue(PluginStyleColorTokens.isValidColor("#AABBCC"))
        assertTrue(PluginStyleColorTokens.isValidColor("#80AABBCC"))
        assertFalse(PluginStyleColorTokens.isValidColor("#ABC"))
        assertFalse(PluginStyleColorTokens.isValidColor("#GGGGGG"))
        assertFalse(PluginStyleColorTokens.isValidColor("AABBCC"))
        assertFalse(PluginStyleColorTokens.isValidColor("Primary"))
        assertFalse(PluginStyleColorTokens.isValidColor(""))
    }

    @Test fun bubbleRolesAreUserAndAssistant() {
        assertEquals(listOf(ChatBubbleRole.USER, ChatBubbleRole.ASSISTANT), ChatBubbleRole.entries)
    }
}
