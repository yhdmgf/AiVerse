package com.aiverse.feature.plugins.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginManifestContractTest {
    @Test fun uiSlotsContractHasFourteenUniqueSlots() {
        assertEquals(14, PluginUiSlots.ALL.size)
        listOf("settings.general", "settings.ai", "settings.environment", "settings.permissions", "settings.data", "settings.help")
            .forEach { assertTrue(it, PluginUiSlots.isSettingsSlot(it) && it in PluginUiSlots.ALL) }
        assertFalse(PluginUiSlots.isSettingsSlot(PluginUiSlots.DRAWER_FOOTER))
        assertFalse(PluginUiSlots.isSettingsSlot(PluginUiSlots.CHAT_HEADER_MENU))
        assertEquals(2, PluginUiSlots.MAX_ENTRIES_PER_PLUGIN)
    }

    @Test fun actionOnlyAndDataOnlySlotsAreDisjointSubsets() {
        assertEquals(setOf("files.tree.menu", "editor.selection.menu", "chat.input.toolbar"), PluginUiSlots.ACTION_ONLY)
        assertEquals(setOf("backup.data"), PluginUiSlots.DATA_ONLY)
        assertTrue(PluginUiSlots.ACTION_ONLY.all { it in PluginUiSlots.ALL })
        assertTrue(PluginUiSlots.DATA_ONLY.all { it in PluginUiSlots.ALL })
        assertTrue((PluginUiSlots.ACTION_ONLY intersect PluginUiSlots.DATA_ONLY).isEmpty())
    }

    @Test fun uiEntryKindsAndRuntimeTypesStayStable() {
        assertEquals(listOf("PAGE", "ACTION", "DATA"), PluginUiEntryKind.entries.map { it.name })
        assertEquals(setOf("javascript", "python"), PluginRuntimeTypes.ALL)
        assertTrue(PluginRuntimeTypes.ALL.size == 2)
        assertFalse("ruby" in PluginRuntimeTypes.ALL)
    }

    @Test fun hookModesHaveExactlyThreeValues() {
        assertEquals(setOf("observe", "transform", "review"), PluginHookModes.ALL)
        assertEquals(3, PluginHookModes.ALL.size)
        assertEquals("observe", PluginHookRef("id", PluginHookEvents.APP_STARTED, "h").mode)
        assertEquals("transform", PluginHookRef("id", PluginHookEvents.AGENT_HTTP_BEFORE, "h", PluginHookModes.TRANSFORM).mode)
    }

    @Test fun hookEventsTotalIs27AndAllUnique() {
        assertEquals(35, PluginHookEvents.ALL.size)
        assertEquals(35, PluginHookEvents.ALL.toSet().size)
        assertEquals(2, PluginHookEvents.BACKUP.size)
        assertEquals(4, PluginHookEvents.TRANSFORM.size)
        assertEquals(1, PluginHookEvents.REVIEW.size)
    }

    @Test fun everyTransformReviewAndBackupEventIsRegistered() {
        (PluginHookEvents.TRANSFORM + PluginHookEvents.REVIEW + PluginHookEvents.BACKUP).forEach {
            assertTrue("missing event $it", it in PluginHookEvents.ALL)
        }
        assertTrue(PluginHookEvents.TRANSFORM.all { it !in PluginHookEvents.REVIEW })
        assertTrue(PluginHookEvents.REVIEW.all { it !in PluginHookEvents.TRANSFORM })
        assertTrue(PluginHookEvents.BACKUP.all { it !in PluginHookEvents.TRANSFORM && it !in PluginHookEvents.REVIEW })
    }

    @Test fun sessionAndAgentEventNamesAreWireStable() {
        assertEquals("chat.session.created", PluginHookEvents.CHAT_SESSION_CREATED)
        assertEquals("chat.session.selected", PluginHookEvents.CHAT_SESSION_SELECTED)
        assertEquals("chat.model.changed", PluginHookEvents.CHAT_MODEL_CHANGED)
        assertEquals("chat.mode.changed", PluginHookEvents.CHAT_MODE_CHANGED)
        assertEquals("chat.messages.changed", PluginHookEvents.CHAT_MESSAGES_CHANGED)
        assertEquals("chat.approval.changed", PluginHookEvents.CHAT_APPROVAL_CHANGED)
        assertEquals("agent.run.started", PluginHookEvents.AGENT_RUN_STARTED)
        assertEquals("agent.run.finished", PluginHookEvents.AGENT_RUN_FINISHED)
        assertEquals("agent.tool.before", PluginHookEvents.AGENT_TOOL_BEFORE)
        assertEquals("agent.tool.after", PluginHookEvents.AGENT_TOOL_AFTER)
        assertEquals("agent.http.before", PluginHookEvents.AGENT_HTTP_BEFORE)
        assertEquals("agent.permission.review", PluginHookEvents.AGENT_PERMISSION_REVIEW)
        assertEquals("backup.export.before", PluginHookEvents.BACKUP_EXPORT_BEFORE)
        assertEquals("backup.import.finished", PluginHookEvents.BACKUP_IMPORT_FINISHED)
    }

    @Test fun providerFormatsAndBackupAndIconKinds() {
        assertEquals(setOf("openai", "anthropic", "gemini"), PluginProviderFormats.ALL)
        assertEquals(3, PluginProviderFormats.ALL.size)
        assertEquals(PluginContributionRef("a", "b"), PluginContributionRef("a", "b"))
        assertTrue(PluginContributionRef("a", "b") != PluginContributionRef("a", "c"))
        assertEquals(PluginMcpRef("m", "f"), PluginMcpRef("m", "f"))
        assertEquals(PluginShizukuRef("p"), PluginShizukuRef("p"))
        assertEquals(PluginSshRef("p"), PluginSshRef("p"))
        assertEquals(PluginBackupRef("p"), PluginBackupRef("p"))
        assertEquals(PluginModelAccessRef("p"), PluginModelAccessRef("p"))
    }

    @Test fun uiEntryRefKindDerivedFromSlotAndPage() {
        val title = LocalizedText.single("T")
        val page = PluginUiEntryRef(id = "e", slot = PluginUiSlots.CHAT_HEADER_MENU, title = title, page = "index.html")
        assertEquals(PluginUiEntryKind.PAGE, page.kind)
        assertFalse(page.confirm)
        assertEquals("book", page.icon)
        assertTrue(page.picker.isEmpty())
        val action = page.copy(page = null, handler = "h", confirm = true)
        assertEquals(PluginUiEntryKind.ACTION, action.kind)
        assertTrue(action.confirm)
        val data = page.copy(slot = PluginUiSlots.BACKUP_DATA)
        assertEquals(PluginUiEntryKind.DATA, data.kind)
        val whenRef = PluginUiEntryWhenRef()
        assertTrue(whenRef.extensions.isEmpty())
        val option = PluginPickerOptionRef(id = "v", label = "L")
        assertEquals("v", option.id)
        assertEquals("", option.description)
        assertEquals("content", PluginSheetHeightRef().mode)
        assertEquals(0.4f, PluginSheetHeightRef().initial)
    }
}
