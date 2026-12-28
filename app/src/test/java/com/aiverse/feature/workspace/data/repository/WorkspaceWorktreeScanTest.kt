package com.aiverse.feature.workspace.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WorkspaceWorktreeScanTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun scanLocalWorkspaceDirs_discoversWorktreesAndRepairsLinks() {
        val projects = tmp.newFolder("projects")
        val repo = File(projects, "repo").apply { mkdirs() }
        File(projects, "other").mkdirs()
        val worktree = File(repo, ".worktrees/feat").apply { mkdirs() }
        File(worktree, ".git").writeText("gitdir: /root/workspace/.git/worktrees/feat\n")
        val gitDir = File(repo, ".git/worktrees/feat").apply { mkdirs() }
        File(gitDir, "gitdir").writeText("/root/workspace/.worktrees/feat/.git\n")

        val list = WorkspaceRepository.scanLocalWorkspaceDirs(projects)

        assertEquals(listOf("other", "repo", "repo · feat"), list.map { it.name })
        val discovered = list.first { it.name == "repo · feat" }
        assertEquals(worktree.absolutePath, discovered.path)
        assertEquals(repo.absolutePath, discovered.worktreeParentPath)
        assertTrue(discovered.isWorktree)
        assertEquals(
            "gitdir: /root/projects/repo/.git/worktrees/feat\n",
            File(worktree, ".git").readText()
        )
        assertEquals(
            "/root/projects/repo/.worktrees/feat/.git\n",
            File(gitDir, "gitdir").readText()
        )
    }

    @Test
    fun mapRemoteWorkspaceEntries_marksWorktreeParent() {
        val list = WorkspaceRepository.mapRemoteWorkspaceEntries(
            listOf("repo", "repo/.worktrees/feat", "other"),
            "/srv/projects"
        )

        assertEquals(listOf("other", "repo", "repo · feat"), list.map { it.name })
        val discovered = list.first { it.name == "repo · feat" }
        assertEquals("/srv/projects/repo/.worktrees/feat", discovered.path)
        assertEquals("/srv/projects/repo", discovered.worktreeParentPath)
        assertTrue(discovered.isWorktree)
    }
}
