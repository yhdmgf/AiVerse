package com.aiverse.feature.plugins.runtime

import com.aiverse.feature.agent.data.local.entity.ChatSessionEntity
import com.aiverse.feature.agent.domain.session.SessionUseCase
import com.aiverse.feature.plugins.domain.PluginHookEvents
import com.aiverse.feature.plugins.domain.PluginHookModes
import com.aiverse.feature.workspace.data.repository.WorkspaceRepository
import com.aiverse.feature.workspace.domain.model.Workspace
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginObservationAndHookMatrixTest {
    private val wsA = Workspace(name = "a", path = "/a", id = "a", backendId = "local")
    private val wsB = Workspace(name = "b", path = "/b", id = "b", backendId = "local")
    private val workspaceRepository = mockk<WorkspaceRepository>().apply {
        every { current } returns MutableStateFlow(wsA)
        every { workspaces } returns MutableStateFlow(listOf(wsA, wsB))
    }
    private val sessions = mockk<SessionUseCase>().apply {
        coEvery { getSessionById(any()) } answers {
            val id = firstArg<String>()
            if (id == "missing") null else mockk<ChatSessionEntity>(relaxed = true) {
                every { workspacePath } returns if (id == "s-b" || id == "external-3") "/b" else "/a"
            }
        }
    }
    private val events = PluginObservationEvents(workspaceRepository, sessions)
    @Test
    fun hookEventSurfaceMatrix_containsExactlySupportedEvents() {
        assertEquals(35, PluginHookEvents.ALL.size)
        assertEquals("app.started", PluginHookEvents.APP_STARTED)
        assertTrue(PluginHookEvents.APP_STARTED in PluginHookEvents.ALL)
        assertEquals("app.foreground.changed", PluginHookEvents.APP_FOREGROUND_CHANGED)
        assertTrue(PluginHookEvents.APP_FOREGROUND_CHANGED in PluginHookEvents.ALL)
        assertEquals("workspace.changed", PluginHookEvents.WORKSPACE_CHANGED)
        assertTrue(PluginHookEvents.WORKSPACE_CHANGED in PluginHookEvents.ALL)
        assertEquals("chat.session.created", PluginHookEvents.CHAT_SESSION_CREATED)
        assertTrue(PluginHookEvents.CHAT_SESSION_CREATED in PluginHookEvents.ALL)
        assertEquals("chat.session.selected", PluginHookEvents.CHAT_SESSION_SELECTED)
        assertTrue(PluginHookEvents.CHAT_SESSION_SELECTED in PluginHookEvents.ALL)
        assertEquals("chat.model.changed", PluginHookEvents.CHAT_MODEL_CHANGED)
        assertTrue(PluginHookEvents.CHAT_MODEL_CHANGED in PluginHookEvents.ALL)
        assertEquals("chat.mode.changed", PluginHookEvents.CHAT_MODE_CHANGED)
        assertTrue(PluginHookEvents.CHAT_MODE_CHANGED in PluginHookEvents.ALL)
        assertEquals("chat.messages.changed", PluginHookEvents.CHAT_MESSAGES_CHANGED)
        assertTrue(PluginHookEvents.CHAT_MESSAGES_CHANGED in PluginHookEvents.ALL)
        assertEquals("chat.approval.changed", PluginHookEvents.CHAT_APPROVAL_CHANGED)
        assertTrue(PluginHookEvents.CHAT_APPROVAL_CHANGED in PluginHookEvents.ALL)
        assertEquals("chat.message.display", PluginHookEvents.CHAT_MESSAGE_DISPLAY)
        assertTrue(PluginHookEvents.CHAT_MESSAGE_DISPLAY in PluginHookEvents.ALL)
        assertEquals("agent.run.started", PluginHookEvents.AGENT_RUN_STARTED)
        assertTrue(PluginHookEvents.AGENT_RUN_STARTED in PluginHookEvents.ALL)
        assertEquals("agent.run.finished", PluginHookEvents.AGENT_RUN_FINISHED)
        assertTrue(PluginHookEvents.AGENT_RUN_FINISHED in PluginHookEvents.ALL)
        assertEquals("agent.request.started", PluginHookEvents.AGENT_REQUEST_STARTED)
        assertTrue(PluginHookEvents.AGENT_REQUEST_STARTED in PluginHookEvents.ALL)
        assertEquals("agent.request.finished", PluginHookEvents.AGENT_REQUEST_FINISHED)
        assertTrue(PluginHookEvents.AGENT_REQUEST_FINISHED in PluginHookEvents.ALL)
        assertEquals("agent.tool.started", PluginHookEvents.AGENT_TOOL_STARTED)
        assertTrue(PluginHookEvents.AGENT_TOOL_STARTED in PluginHookEvents.ALL)
        assertEquals("agent.tool.finished", PluginHookEvents.AGENT_TOOL_FINISHED)
        assertTrue(PluginHookEvents.AGENT_TOOL_FINISHED in PluginHookEvents.ALL)
        assertEquals("agent.compaction", PluginHookEvents.AGENT_COMPACTION)
        assertTrue(PluginHookEvents.AGENT_COMPACTION in PluginHookEvents.ALL)
        assertEquals("agent.tool.before", PluginHookEvents.AGENT_TOOL_BEFORE)
        assertTrue(PluginHookEvents.AGENT_TOOL_BEFORE in PluginHookEvents.ALL)
        assertEquals("agent.tool.after", PluginHookEvents.AGENT_TOOL_AFTER)
        assertTrue(PluginHookEvents.AGENT_TOOL_AFTER in PluginHookEvents.ALL)
        assertEquals("agent.http.before", PluginHookEvents.AGENT_HTTP_BEFORE)
        assertTrue(PluginHookEvents.AGENT_HTTP_BEFORE in PluginHookEvents.ALL)
        assertEquals("agent.permission.review", PluginHookEvents.AGENT_PERMISSION_REVIEW)
        assertTrue(PluginHookEvents.AGENT_PERMISSION_REVIEW in PluginHookEvents.ALL)
        assertEquals("plugin.installed", PluginHookEvents.PLUGIN_INSTALLED)
        assertTrue(PluginHookEvents.PLUGIN_INSTALLED in PluginHookEvents.ALL)
        assertEquals("plugin.uninstalled", PluginHookEvents.PLUGIN_UNINSTALLED)
        assertTrue(PluginHookEvents.PLUGIN_UNINSTALLED in PluginHookEvents.ALL)
        assertEquals("plugin.enabled", PluginHookEvents.PLUGIN_ENABLED)
        assertTrue(PluginHookEvents.PLUGIN_ENABLED in PluginHookEvents.ALL)
        assertEquals("plugin.disabled", PluginHookEvents.PLUGIN_DISABLED)
        assertTrue(PluginHookEvents.PLUGIN_DISABLED in PluginHookEvents.ALL)
        assertEquals("backup.export.before", PluginHookEvents.BACKUP_EXPORT_BEFORE)
        assertTrue(PluginHookEvents.BACKUP_EXPORT_BEFORE in PluginHookEvents.ALL)
        assertEquals("backup.import.finished", PluginHookEvents.BACKUP_IMPORT_FINISHED)
        assertTrue(PluginHookEvents.BACKUP_IMPORT_FINISHED in PluginHookEvents.ALL)
        assertEquals(setOf("agent.tool.before", "agent.tool.after", "agent.http.before", "chat.message.display"), PluginHookEvents.TRANSFORM)
        assertEquals(setOf("agent.permission.review"), PluginHookEvents.REVIEW)
        assertEquals(setOf("backup.export.before", "backup.import.finished"), PluginHookEvents.BACKUP)
        assertEquals(setOf("observe", "transform", "review"), PluginHookModes.ALL)
        assertTrue(PluginHookModes.ALL.all { it.isNotBlank() })
        assertTrue(PluginHookEvents.ALL.all { it.contains(".") })
        assertEquals(PluginHookEvents.ALL.size, PluginHookEvents.ALL.toSet().size)
    }
    @Test
    fun approvalChangedMatrix_kindsStatusesAndRequestIdsAreAllDelivered() = runTest {
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-1", "plan", "pending")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-1\"", event.payload["requestId"].toString())
            assertEquals("\"plan\"", event.payload["kind"].toString())
            assertEquals("\"pending\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-2", "plan", "pending")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-2\"", event.payload["requestId"].toString())
            assertEquals("\"plan\"", event.payload["kind"].toString())
            assertEquals("\"pending\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-1", "plan", "resolved")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-1\"", event.payload["requestId"].toString())
            assertEquals("\"plan\"", event.payload["kind"].toString())
            assertEquals("\"resolved\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-2", "plan", "resolved")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-2\"", event.payload["requestId"].toString())
            assertEquals("\"plan\"", event.payload["kind"].toString())
            assertEquals("\"resolved\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-1", "plan", "cancelled")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-1\"", event.payload["requestId"].toString())
            assertEquals("\"plan\"", event.payload["kind"].toString())
            assertEquals("\"cancelled\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-2", "plan", "cancelled")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-2\"", event.payload["requestId"].toString())
            assertEquals("\"plan\"", event.payload["kind"].toString())
            assertEquals("\"cancelled\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-1", "question", "pending")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-1\"", event.payload["requestId"].toString())
            assertEquals("\"question\"", event.payload["kind"].toString())
            assertEquals("\"pending\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-2", "question", "pending")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-2\"", event.payload["requestId"].toString())
            assertEquals("\"question\"", event.payload["kind"].toString())
            assertEquals("\"pending\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-1", "question", "resolved")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-1\"", event.payload["requestId"].toString())
            assertEquals("\"question\"", event.payload["kind"].toString())
            assertEquals("\"resolved\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-2", "question", "resolved")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-2\"", event.payload["requestId"].toString())
            assertEquals("\"question\"", event.payload["kind"].toString())
            assertEquals("\"resolved\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-1", "question", "cancelled")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-1\"", event.payload["requestId"].toString())
            assertEquals("\"question\"", event.payload["kind"].toString())
            assertEquals("\"cancelled\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-2", "question", "cancelled")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-2\"", event.payload["requestId"].toString())
            assertEquals("\"question\"", event.payload["kind"].toString())
            assertEquals("\"cancelled\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-1", "tool_permission", "pending")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-1\"", event.payload["requestId"].toString())
            assertEquals("\"tool_permission\"", event.payload["kind"].toString())
            assertEquals("\"pending\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-2", "tool_permission", "pending")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-2\"", event.payload["requestId"].toString())
            assertEquals("\"tool_permission\"", event.payload["kind"].toString())
            assertEquals("\"pending\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-1", "tool_permission", "resolved")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-1\"", event.payload["requestId"].toString())
            assertEquals("\"tool_permission\"", event.payload["kind"].toString())
            assertEquals("\"resolved\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-2", "tool_permission", "resolved")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-2\"", event.payload["requestId"].toString())
            assertEquals("\"tool_permission\"", event.payload["kind"].toString())
            assertEquals("\"resolved\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-1", "tool_permission", "cancelled")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-1\"", event.payload["requestId"].toString())
            assertEquals("\"tool_permission\"", event.payload["kind"].toString())
            assertEquals("\"cancelled\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.approvalChanged("s-a", "req-2", "tool_permission", "cancelled")
            val event = capture.await()
            assertEquals("chat.approval.changed", event.name)
            assertEquals("\"req-2\"", event.payload["requestId"].toString())
            assertEquals("\"tool_permission\"", event.payload["kind"].toString())
            assertEquals("\"cancelled\"", event.payload["status"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
    }
    @Test
    fun modeChangedMatrix_sourcesAndTransitionsAreAllDelivered() = runTest {
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "BUILD", "PLAN", source = "user", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"BUILD\"", event.payload["previousMode"].toString())
            assertEquals("\"PLAN\"", event.payload["mode"].toString())
            assertEquals("\"user\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "PLAN", "BUILD", source = "user", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"PLAN\"", event.payload["previousMode"].toString())
            assertEquals("\"BUILD\"", event.payload["mode"].toString())
            assertEquals("\"user\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "BUILD", "AUTO", source = "user", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"BUILD\"", event.payload["previousMode"].toString())
            assertEquals("\"AUTO\"", event.payload["mode"].toString())
            assertEquals("\"user\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "AUTO", "EXPERT", source = "user", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"AUTO\"", event.payload["previousMode"].toString())
            assertEquals("\"EXPERT\"", event.payload["mode"].toString())
            assertEquals("\"user\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "PLAN", "AUTO", source = "user", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"PLAN\"", event.payload["previousMode"].toString())
            assertEquals("\"AUTO\"", event.payload["mode"].toString())
            assertEquals("\"user\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "EXPERT", "BUILD", source = "user", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"EXPERT\"", event.payload["previousMode"].toString())
            assertEquals("\"BUILD\"", event.payload["mode"].toString())
            assertEquals("\"user\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "BUILD", "PLAN", source = "agent", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"BUILD\"", event.payload["previousMode"].toString())
            assertEquals("\"PLAN\"", event.payload["mode"].toString())
            assertEquals("\"agent\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "PLAN", "BUILD", source = "agent", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"PLAN\"", event.payload["previousMode"].toString())
            assertEquals("\"BUILD\"", event.payload["mode"].toString())
            assertEquals("\"agent\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "BUILD", "AUTO", source = "agent", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"BUILD\"", event.payload["previousMode"].toString())
            assertEquals("\"AUTO\"", event.payload["mode"].toString())
            assertEquals("\"agent\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "AUTO", "EXPERT", source = "agent", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"AUTO\"", event.payload["previousMode"].toString())
            assertEquals("\"EXPERT\"", event.payload["mode"].toString())
            assertEquals("\"agent\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "PLAN", "AUTO", source = "agent", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"PLAN\"", event.payload["previousMode"].toString())
            assertEquals("\"AUTO\"", event.payload["mode"].toString())
            assertEquals("\"agent\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "EXPERT", "BUILD", source = "agent", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"EXPERT\"", event.payload["previousMode"].toString())
            assertEquals("\"BUILD\"", event.payload["mode"].toString())
            assertEquals("\"agent\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "BUILD", "PLAN", source = "goal", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"BUILD\"", event.payload["previousMode"].toString())
            assertEquals("\"PLAN\"", event.payload["mode"].toString())
            assertEquals("\"goal\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "PLAN", "BUILD", source = "goal", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"PLAN\"", event.payload["previousMode"].toString())
            assertEquals("\"BUILD\"", event.payload["mode"].toString())
            assertEquals("\"goal\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "BUILD", "AUTO", source = "goal", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"BUILD\"", event.payload["previousMode"].toString())
            assertEquals("\"AUTO\"", event.payload["mode"].toString())
            assertEquals("\"goal\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "AUTO", "EXPERT", source = "goal", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"AUTO\"", event.payload["previousMode"].toString())
            assertEquals("\"EXPERT\"", event.payload["mode"].toString())
            assertEquals("\"goal\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "PLAN", "AUTO", source = "goal", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"PLAN\"", event.payload["previousMode"].toString())
            assertEquals("\"AUTO\"", event.payload["mode"].toString())
            assertEquals("\"goal\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.modeChanged("s-a", "EXPERT", "BUILD", source = "goal", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.mode.changed", event.name)
            assertEquals("\"EXPERT\"", event.payload["previousMode"].toString())
            assertEquals("\"BUILD\"", event.payload["mode"].toString())
            assertEquals("\"goal\"", event.payload["source"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
    }
    @Test
    fun noOpAndInvalidObservationInputs_neverEmitEvents() = runTest {
        val captures = listOf(
            async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() },
            async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
        )
        yield()
        events.modeChanged("s-a", "BUILD", "BUILD", source = "user")
        events.modelChanged("s-a", "p", "m", "p", "m")
        events.modelChanged(null, "p", "m", "p2", "m2")
        events.modeChanged(" ", "BUILD", "PLAN", source = "user")
        events.sessionSelected("s-a", "s-a")
        val first = kotlinx.coroutines.withTimeoutOrNull(100) { captures[0].await() }
        assertNull(first)
        captures.forEach { it.cancel() }
        assertFalse(events.hasPageObservers())
        assertEquals(0, events.pageChanges.replayCache.size)
        events.publishPage("x", kotlinx.serialization.json.JsonObject(emptyMap()))
        assertEquals(0, events.pageChanges.replayCache.size)
        assertTrue(events.workspaceKeyInput(wsA).contains("/a"))
        assertTrue(events.workspaceRefOf(wsA) != events.workspaceRefOf(wsB))
        assertNull(events.workspaceRefOf(null))
        assertEquals(events.workspaceRefOf(wsA), events.workspaceRefOf(wsA.copy(name = "renamed")))
        assertNotNull(events.captureWorkspaceRef())
        assertEquals(events.captureWorkspaceRef(), events.captureWorkspaceRefForSession("s-a"))
        assertEquals(events.workspaceRefOf(wsB), events.captureWorkspaceRefForSession("s-b"))
        assertNull(events.captureWorkspaceRefForSession("missing"))
    }
    @Test
    fun sessionLifecycleMatrix_sourceAndWorkspacePayloadsMatch() = runTest {
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.sessionCreated("s-a", source = "user", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.session.created", event.name)
            assertEquals("\"user\"", event.payload["source"].toString())
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.sessionCreated("external-x", source = "plugin", workspacePath = "/b")
            val event = capture.await()
            assertEquals("chat.session.created", event.name)
            assertEquals("\"plugin\"", event.payload["source"].toString())
            assertEquals("\"external-x\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsB), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.sessionCreated("s-bg", source = "subagent", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.session.created", event.name)
            assertEquals("\"subagent\"", event.payload["source"].toString())
            assertEquals("\"s-bg\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.sessionCreated("s-b", source = "user", workspacePath = "/b")
            val event = capture.await()
            assertEquals("chat.session.created", event.name)
            assertEquals("\"user\"", event.payload["source"].toString())
            assertEquals("\"s-b\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsB), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.sessionSelected("prev-0", "s-a", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.session.selected", event.name)
            assertEquals("\"s-a\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.sessionSelected("prev-1", "s-b", workspacePath = "/b")
            val event = capture.await()
            assertEquals("chat.session.selected", event.name)
            assertEquals("\"s-b\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsB), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.sessionSelected("prev-2", "external-2", workspacePath = "/a")
            val event = capture.await()
            assertEquals("chat.session.selected", event.name)
            assertEquals("\"external-2\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsA), event.workspaceRef)
        }
        run {
            val capture = async(start = CoroutineStart.UNDISPATCHED) { events.changes.first() }
            yield()
            events.sessionSelected("prev-3", "external-3", workspacePath = "/b")
            val event = capture.await()
            assertEquals("chat.session.selected", event.name)
            assertEquals("\"external-3\"", event.payload["sessionId"].toString())
            assertEquals(events.workspaceRefOf(wsB), event.workspaceRef)
        }
    }
}
