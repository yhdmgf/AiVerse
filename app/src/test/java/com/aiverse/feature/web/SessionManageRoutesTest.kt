package com.aiverse.feature.web

import com.aiverse.feature.agent.data.local.dao.RoleDao
import com.aiverse.feature.agent.data.local.entity.ChatSessionEntity
import com.aiverse.feature.agent.domain.model.AgentMode
import com.aiverse.feature.agent.domain.session.ChatObservationEvents
import com.aiverse.feature.agent.domain.session.ExternalSessionObservation
import com.aiverse.feature.agent.domain.session.ObservationWorkspaceRef
import com.aiverse.feature.agent.domain.session.SessionUseCase
import com.aiverse.feature.settings.data.repository.GeneralSettingsRepository
import com.aiverse.feature.web.routes.sessionManageRoutes
import com.aiverse.feature.workspace.data.repository.WorkspaceRepository
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionManageRoutesTest {

    private class RecordingObservationEvents : ChatObservationEvents {
        val created = mutableListOf<Triple<String, String, String?>>()
        override fun captureWorkspaceRef(): ObservationWorkspaceRef? = null
        override suspend fun sessionCreated(sessionId: String, source: String, workspacePath: String?) {
            created += Triple(sessionId, source, workspacePath)
        }
        override suspend fun sessionSelected(previousSessionId: String?, sessionId: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun modelChanged(sessionId: String?, previousProviderId: String?, previousModel: String?, providerId: String?, model: String?, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun modeChanged(sessionId: String?, previousMode: String?, mode: String, source: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun reasoningEffortChanged(sessionId: String?, previousEffort: String?, effort: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun approvalChanged(sessionId: String?, requestId: String, kind: String, status: String) = Unit
        override suspend fun messagesChanged(sessionId: String, workspacePath: String?) = Unit
        override suspend fun queueChanged(sessionId: String, workspacePath: String?) = Unit
        override suspend fun sessionDeleted(sessionId: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun sessionRewound(sessionId: String, messageId: String, option: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun messageEdited(sessionId: String, messageId: String, content: String?, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun messagesDeleted(sessionId: String, messageIds: List<String>, workspacePath: String?, external: ExternalSessionObservation?) = Unit
    }

    @Test
    fun createSessionEmitsSessionCreatedUserEvent() = testApplication {
        val sessionUseCase = mockk<SessionUseCase>(relaxed = true)
        val workspaceRepository = mockk<WorkspaceRepository>(relaxed = true)
        val roleDao = mockk<RoleDao>(relaxed = true)
        val settings = mockk<GeneralSettingsRepository>(relaxed = true)
        val observer = RecordingObservationEvents()
        val entity = ChatSessionEntity(
            id = "web-session-1",
            title = "New",
            createdAt = 1L,
            updatedAt = 1L,
            workspacePath = "/workspace/demo"
        )
        every { workspaceRepository.currentPath() } returns "/workspace/demo"
        coEvery { settings.newSessionMode() } returns AgentMode.BUILD
        every {
            sessionUseCase.newSessionEntity(
                workspacePath = "/workspace/demo",
                providerId = null,
                model = null,
                reasoningEffort = "MEDIUM",
                roleId = null,
                mode = AgentMode.BUILD
            )
        } returns entity
        coEvery { sessionUseCase.upsertSession(entity) } returns Unit

        application {
            install(ContentNegotiation) { json() }
            routing {
                sessionManageRoutes(sessionUseCase, workspaceRepository, roleDao, settings, observer)
            }
        }

        val response = client.post("/api/sessions") {
            contentType(ContentType.Application.Json)
            setBody("{}")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(listOf(Triple("web-session-1", "user", "/workspace/demo")), observer.created)
        coVerify(exactly = 1) { sessionUseCase.upsertSession(entity) }
    }
}
