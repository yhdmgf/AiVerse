package com.aiverse.feature.agent.domain.prompt

import android.content.Context
import com.aiverse.feature.agent.domain.container.ContainerInstaller
import com.aiverse.feature.agent.domain.memory.MemoryRepository
import com.aiverse.feature.agent.domain.model.AgentContext
import com.aiverse.feature.agent.domain.skill.SkillRepository
import com.aiverse.feature.agent.domain.skill.SkillScope
import com.aiverse.feature.agent.domain.subagent.AgentDefinitionRepository
import com.aiverse.feature.settings.data.repository.ExecutionMode
import com.aiverse.feature.settings.data.repository.ExecutionModeHolder
import com.aiverse.feature.settings.data.repository.SkillInstallSettingsRepository
import com.aiverse.feature.workspace.domain.FileAccessProvider
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 项目规则经 [FileAccessProvider] 以容器路径读取（跟随当前执行后端），并按会话缓存。
 * 静态片段只保留两个规则变量，便于直接断言注入结果。
 */
class SystemPromptProviderProjectRulesTest {

    private val files = linkedMapOf<String, String>()
    private val probed = mutableListOf<String>()
    private val reads = mutableListOf<String>()
    private var readFailure: IOException? = null
    private var environment = ExecutionMode.LOCAL_PROOT
    private val root: File = Files.createTempDirectory("project-rules-test").toFile()

    private val provider: SystemPromptProvider by lazy { createProvider() }

    private val allRulePaths = listOf(
        "~/.aiverse/AGENTS.md", "~/.aiverse/CLAUDE.md",
        "~/workspace/AGENTS.md", "~/workspace/CLAUDE.md"
    )

    private fun createProvider(): SystemPromptProvider {
        val fileAccess = mockk<FileAccessProvider>()
        every { fileAccess.isFile(any()) } answers {
            probed += firstArg<String>()
            files.containsKey(firstArg<String>())
        }
        every { fileAccess.readFile(any()) } answers {
            reads += firstArg<String>()
            readFailure?.let { throw it }
            files[firstArg<String>()] ?: throw IOException("规则文件不存在: ${firstArg<String>()}")
        }
        val modeHolder = mockk<ExecutionModeHolder>()
        every { modeHolder.currentMode() } answers { environment }
        val catalog = mockk<PromptFragmentCatalog>()
        every { catalog.renderStatic(any()) } returns
            "G:{{AIVERSE_PROJECT_RULES_GLOBAL}}\nP:{{AIVERSE_PROJECT_RULES_PROJECT}}"
        val skillRepository = mockk<SkillRepository>()
        every { skillRepository.listSkills(any()) } returns emptyList()
        val skillInstallSettingsRepository = mockk<SkillInstallSettingsRepository>()
        every { skillInstallSettingsRepository.defaultInstallScopeFlow } returns flowOf(SkillScope.GLOBAL)
        val memoryRepository = mockk<MemoryRepository>()
        every { memoryRepository.listMemories(any()) } returns emptyList()
        val agentDefinitionRepository = mockk<AgentDefinitionRepository>()
        every { agentDefinitionRepository.listEnabled() } returns emptyList()
        every { agentDefinitionRepository.definitionsVersion } returns 0L
        val containerInstaller = mockk<ContainerInstaller>()
        every { containerInstaller.aiverseDir } returns root
        return SystemPromptProvider(
            context = mockk<Context>(relaxed = true),
            skillRepository = skillRepository,
            skillInstallSettingsRepository = skillInstallSettingsRepository,
            memoryRepository = memoryRepository,
            promptFragmentCatalog = catalog,
            containerInstaller = containerInstaller,
            agentDefinitionRepository = agentDefinitionRepository,
            executionModeHolder = modeHolder,
            fileAccess = fileAccess
        )
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun context(sessionId: String = "sess-1") = AgentContext(
        currentFile = null,
        selectedCode = null,
        projectRoot = "/host/workspaces/demo",
        language = null,
        sessionId = sessionId
    )

    @Test
    fun build_readsGlobalAndWorkspaceRulesViaContainerPaths() {
        files["~/.aiverse/CLAUDE.md"] = "全局规则"
        files["~/workspace/CLAUDE.md"] = "工作区规则"

        val prompt = provider.build(context())

        assertTrue(prompt.contains("G:全局规则"))
        assertTrue(prompt.contains("P:工作区规则"))
        assertEquals(allRulePaths, probed)
        assertEquals(listOf("~/.aiverse/CLAUDE.md", "~/workspace/CLAUDE.md"), reads)
    }

    @Test
    fun build_prefersAgentsFileOverClaudeFile() {
        files["~/workspace/AGENTS.md"] = "AGENTS 正文"
        files["~/workspace/CLAUDE.md"] = "CLAUDE 正文"

        val prompt = provider.build(context())

        assertTrue(prompt.contains("P:AGENTS 正文"))
        assertFalse(prompt.contains("CLAUDE 正文"))
        assertFalse(probed.contains("~/workspace/CLAUDE.md"))
    }

    @Test
    fun build_readsOncePerSession_andRereadsForNewSessionOrEnvironment() {
        files["~/workspace/CLAUDE.md"] = "第一版"
        provider.build(context("sess-1"))
        files["~/workspace/CLAUDE.md"] = "第二版"

        assertTrue(provider.build(context("sess-1")).contains("P:第一版"))
        assertEquals(listOf("~/workspace/CLAUDE.md"), reads)

        assertTrue(provider.build(context("sess-2")).contains("P:第二版"))

        environment = ExecutionMode.REMOTE_SSH
        files["~/workspace/CLAUDE.md"] = "第三版"
        assertTrue(provider.build(context("sess-2")).contains("P:第三版"))
        assertEquals(3, reads.size)
    }

    @Test
    fun build_doesNotReprobeWithinSessionWhenNoRuleFilesExist() {
        provider.build(context())
        provider.build(context())

        assertEquals(allRulePaths, probed)
    }

    @Test
    fun build_doesNotCacheReadFailure_andRetriesNextTurn() {
        files["~/workspace/CLAUDE.md"] = "工作区规则"
        readFailure = IOException("ssh down")
        assertFalse(provider.build(context()).contains("工作区规则"))

        readFailure = null
        assertTrue(provider.build(context()).contains("P:工作区规则"))
    }

    @Test
    fun build_truncatesRulesOver32000Chars() {
        files["~/workspace/CLAUDE.md"] = "a".repeat(32_100)

        val prompt = provider.build(context())

        assertTrue(prompt.contains("P:" + "a".repeat(32_000) + "\n…（规则过长，已截断）"))
    }
}