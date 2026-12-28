package com.aiverse.feature.agent.domain.session

import com.aiverse.feature.agent.data.local.dao.ChatSessionDao
import com.aiverse.feature.agent.domain.permission.PermissionChoice
import com.aiverse.feature.agent.domain.tool.PendingToolPermission
import com.aiverse.feature.agent.domain.tool.ToolPermissionManager
import com.aiverse.feature.agent.domain.tool.mode.PlanApprovalChoice
import com.aiverse.feature.agent.domain.tool.mode.PlanApprovalManager
import com.aiverse.feature.agent.domain.tool.question.AskUserQuestionManager
import com.aiverse.feature.agent.domain.tool.question.PendingUserQuestion
import com.aiverse.feature.agent.domain.tool.question.QuestionItem
import com.aiverse.feature.agent.domain.tool.question.QuestionOption
import com.aiverse.feature.agent.domain.tool.question.SingleAnswer
import com.aiverse.feature.agent.domain.tool.question.UserQuestionAnswer
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ObservationTriggerTest {

    private class RecordingObserver : ChatObservationEvents {
        val approvals = mutableListOf<Triple<String, String, String>>()
        override fun captureWorkspaceRef(): ObservationWorkspaceRef? = null
        override suspend fun sessionCreated(sessionId: String, source: String, workspacePath: String?) = Unit
        override suspend fun sessionSelected(previousSessionId: String?, sessionId: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun modelChanged(sessionId: String?, previousProviderId: String?, previousModel: String?, providerId: String?, model: String?, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun modeChanged(sessionId: String?, previousMode: String?, mode: String, source: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun reasoningEffortChanged(sessionId: String?, previousEffort: String?, effort: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun approvalChanged(sessionId: String?, requestId: String, kind: String, status: String) {
            approvals += Triple(kind, requestId, status)
        }
        override suspend fun messagesChanged(sessionId: String, workspacePath: String?) = Unit
        override suspend fun queueChanged(sessionId: String, workspacePath: String?) = Unit
        override suspend fun sessionDeleted(sessionId: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun sessionRewound(sessionId: String, messageId: String, option: String, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun messageEdited(sessionId: String, messageId: String, content: String?, workspacePath: String?, external: ExternalSessionObservation?) = Unit
        override suspend fun messagesDeleted(sessionId: String, messageIds: List<String>, workspacePath: String?, external: ExternalSessionObservation?) = Unit
    }

    private fun permission(id: String, session: String) = PendingToolPermission(
        id = id,
        toolName = "Bash",
        title = "t",
        summary = "",
        details = "",
        argsPreview = "",
        sessionId = session
    )

    @Test
    fun toolPermission_publishesPendingResolvedAndTracksMultipleRequests() = runTest {
        val observer = RecordingObserver()
        val manager = ToolPermissionManager(observer)

        val first = async { manager.awaitApproval(permission("r1", "s1")) }
        val second = async { manager.awaitApproval(permission("r2", "s2")) }
        runCurrent()
        assertEquals(listOf("pending", "pending"), observer.approvals.map { it.third })

        manager.resolve("r1", PermissionChoice.ONCE)
        assertEquals(PermissionChoice.ONCE, first.await())
        manager.resolve("r2", PermissionChoice.ONCE)
        assertEquals(PermissionChoice.ONCE, second.await())
        assertEquals(listOf("pending", "pending", "resolved", "resolved"), observer.approvals.map { it.third })
        assertEquals(listOf("tool", "tool", "tool", "tool"), observer.approvals.map { it.first })
    }

    @Test
    fun toolPermission_cancellationPublishesCancelled() = runTest {
        val observer = RecordingObserver()
        val manager = ToolPermissionManager(observer)
        val pending = async { manager.awaitApproval(permission("r1", "s1")) }
        runCurrent()
        pending.cancelAndJoin()
        assertEquals(listOf("pending", "cancelled"), observer.approvals.map { it.third })
    }

    @Test
    fun planApproval_publishesPlanKindAndAllStatuses() = runTest {
        val observer = RecordingObserver()
        val manager = PlanApprovalManager(mockk<ChatSessionDao>(relaxed = true), observer)
        val pending = async { manager.awaitApproval("plan", "s1") }
        runCurrent()
        val id = manager.pendingApproval.value!!.id
        manager.resolve(id, PlanApprovalChoice.APPROVE)
        assertEquals(PlanApprovalChoice.APPROVE, pending.await())
        assertEquals(listOf("plan" to "pending", "plan" to "resolved"), observer.approvals.map { it.first to it.third })

        val cancelled = async { manager.awaitApproval("plan2", "s1") }
        runCurrent()
        cancelled.cancelAndJoin()
        assertEquals("cancelled", observer.approvals.last().third)
    }

    @Test
    fun askQuestion_publishesQuestionKindAndAllStatuses() = runTest {
        val observer = RecordingObserver()
        val manager = AskUserQuestionManager(observer)
        val question = PendingUserQuestion(
            id = "q1",
            questions = listOf(QuestionItem(
                question = "pick",
                header = "Q",
                options = listOf(QuestionOption("a", ""))
            )),
            sessionId = "s1"
        )
        val pending = async { manager.awaitAnswer(question) }
        runCurrent()
        manager.resolve("q1", UserQuestionAnswer(listOf(SingleAnswer("pick", listOf("a")))))
        pending.await()
        assertEquals(listOf("question" to "pending", "question" to "resolved"), observer.approvals.map { it.first to it.third })

        val cancelled = async { manager.awaitAnswer(question.copy(id = "q2")) }
        runCurrent()
        cancelled.cancelAndJoin()
        assertEquals("cancelled", observer.approvals.last().third)
    }
}
