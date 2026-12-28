package com.aiverse.feature.plugins.runtime

import com.aiverse.feature.agent.data.remote.anthropic.AnthropicApi
import com.aiverse.feature.agent.data.remote.gemini.GeminiApi
import com.aiverse.feature.agent.data.remote.openai.OpenAIApi
import com.aiverse.feature.agent.domain.model.AgentContext
import com.aiverse.feature.agent.presentation.MessageRole
import com.aiverse.feature.agent.domain.model.AgentMessage
import com.aiverse.feature.agent.domain.session.ChatObservationEvents
import com.aiverse.feature.agent.domain.session.ExternalSessionObservation
import com.aiverse.feature.agent.domain.session.ObservationWorkspaceRef
import com.aiverse.feature.agent.domain.tool.AgentTool
import com.aiverse.feature.agent.domain.workflow.AgentEvent
import com.aiverse.feature.agent.domain.workflow.AgentWorkflow
import com.aiverse.feature.agent.domain.workflow.OptimizeResult
import com.aiverse.feature.plugins.domain.InstalledPlugin
import com.aiverse.feature.plugins.domain.PluginManager
import com.aiverse.feature.plugins.domain.session.PluginSessionSummary
import com.aiverse.feature.settings.data.auth.SubscriptionAuthManager
import com.aiverse.feature.settings.data.remote.ModelMetadataService
import com.aiverse.feature.settings.data.repository.GeneralSettingsRepository
import com.aiverse.feature.settings.data.repository.ProviderKeyRotator
import com.aiverse.feature.settings.domain.repository.AIProviderRepository
import io.mockk.every
import io.mockk.mockk
import java.nio.file.Files
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class PluginRemoteRunWorkflowPersistenceTest {

    private class RecordingObserver : ChatObservationEvents {
        val changed = mutableListOf<Pair<String, String?>>()
        override fun captureWorkspaceRef(): ObservationWorkspaceRef? = null
        override suspend fun sessionCreated(sessionId: String, source: String, workspacePath: String?) = Unit
        override suspend fun sessionSelected(previousSessionId: String?, sessionId: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun modelChanged(sessionId: String?, previousProviderId: String?, previousModel: String?, providerId: String?, model: String?, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun modeChanged(sessionId: String?, previousMode: String?, mode: String, source: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun reasoningEffortChanged(sessionId: String?, previousEffort: String?, effort: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun approvalChanged(sessionId: String?, requestId: String, kind: String, status: String) = Unit
        override suspend fun messagesChanged(sessionId: String, workspacePath: String?) {
            changed += sessionId to workspacePath
        }
        override suspend fun queueChanged(sessionId: String, workspacePath: String?) = Unit
        override suspend fun sessionDeleted(sessionId: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun sessionRewound(sessionId: String, messageId: String, option: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun messageEdited(sessionId: String, messageId: String, content: String?, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun messagesDeleted(sessionId: String, messageIds: List<String>, workspacePath: String?, external: ExternalSessionObservation?) = Unit
    }

    private class ScriptedWorkflow : AgentWorkflow {
        override fun executeEvents(userRequest: String, context: AgentContext, tools: List<AgentTool>): Flow<AgentEvent> = flowOf(
            AgentEvent.AssistantText(messageId = "assistant-1", content = "answer"),
            AgentEvent.ToolCallFinished(id = "call-1", toolName = "Bash", result = "done", isError = false, argsPreview = "ls")
        )
        override suspend fun compactSession(sessionId: String, onEvent: suspend (AgentEvent) -> Unit): Boolean = false
        override suspend fun generateTitle(sessionId: String, request: String): String? = null
        override suspend fun generateCommitMessage(diff: String): String? = null
        override suspend fun optimizeInput(sessionId: String, text: String, onDelta: suspend (String) -> Unit): OptimizeResult = OptimizeResult.NoChange
    }

    @Test
    fun startWorkflowPersistsMessagesAndEmitsMessagesChangedOnce() = runBlocking {
        val dir = Files.createTempDirectory("plugin-workflow-run").toFile()
        val observer = RecordingObserver()
        val activePlugin = mockk<InstalledPlugin>(relaxed = true) {
            every { id } returns "demo"
            every { isActive } returns true
        }
        val pluginManager = mockk<PluginManager>(relaxed = true) {
            every { plugins } returns MutableStateFlow(listOf(activePlugin))
        }
        val manager = PluginRemoteRunManager(
            providerRepository = mockk<AIProviderRepository>(relaxed = true),
            pluginManager = pluginManager,
            openAIApi = mockk<OpenAIApi>(relaxed = true),
            anthropicApi = mockk<AnthropicApi>(relaxed = true),
            geminiApi = mockk<GeminiApi>(relaxed = true),
            keyRotator = mockk<ProviderKeyRotator>(relaxed = true),
            modelMetadataService = mockk<ModelMetadataService>(relaxed = true),
            generalSettingsRepository = mockk<GeneralSettingsRepository>(relaxed = true),
            subscriptionAuthManager = mockk<SubscriptionAuthManager>(relaxed = true),
            workflowMessageStore = PluginSessionWorkflowMessageStore(dir),
            observationEvents = observer
        )
        val session = PluginSessionSummary(
            id = "demo:remote|s1",
            sessionId = "s1",
            sourceKey = "demo:remote",
            sourceTitle = "remote",
            pluginId = "demo",
            pluginName = "Demo",
            pluginVersion = "1.0.0",
            title = "Session",
            status = "idle",
            running = false,
            updatedAt = 1L,
            group = "g",
            hostName = "h",
            workspaceTitle = "w"
        )
        val context = AgentContext(
            currentFile = null,
            selectedCode = null,
            projectRoot = "/workspace",
            language = null,
            history = listOf(AgentMessage.UserMessage(content = "hi")),
            sessionId = session.id
        )
        val finished = MutableStateFlow(0)
        manager.startWorkflow(session, ScriptedWorkflow(), "hi", context, emptyList(), null) {
            finished.value += 1
        }
        withTimeout(3_000) {
            while (finished.value == 0) kotlinx.coroutines.yield()
        }

        val persisted = PluginSessionWorkflowMessageStore(dir).load("demo:remote", "s1")
        assertEquals(3, persisted.size)
        assertEquals(MessageRole.USER, persisted[0].role)
        assertEquals("hi", persisted[0].content)
        assertEquals(MessageRole.ASSISTANT, persisted[1].role)
        assertEquals("assistant-1", persisted[1].id)
        assertEquals(MessageRole.TOOL, persisted[2].role)
        assertEquals("workflow-tool-call-1", persisted[2].id)
        assertEquals(listOf(session.id to "/workspace"), observer.changed)
        assertEquals(listOf("assistant-1", "workflow-tool-call-1"), manager.states.value[session.id]?.settled?.map { it.id })
    }
}
