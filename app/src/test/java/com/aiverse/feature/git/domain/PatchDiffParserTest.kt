package com.aiverse.feature.git.domain

import com.aiverse.core.util.LineDiff
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [PatchDiffParser] unified diff 行解析：行号按 hunk 头推进，标记行不产生差异行。
 */
class PatchDiffParserTest {

    private fun add(text: String, newLine: Int?) =
        PatchLine(LineDiff.LineType.ADD, text, null, newLine)

    private fun remove(text: String, oldLine: Int?) =
        PatchLine(LineDiff.LineType.REMOVE, text, oldLine, null)

    private fun context(text: String, oldLine: Int?, newLine: Int?) =
        PatchLine(LineDiff.LineType.CONTEXT, text, oldLine, newLine)

    @Test
    fun parsesHunk_lineNumbersAdvanceByType() {
        val patch = """
            @@ -1,3 +1,3 @@
             ctx-1
            -old-1
            +new-1
             ctx-2
        """.trimIndent()

        assertEquals(
            listOf(
                context("ctx-1", 1, 1),
                remove("old-1", 2),
                add("new-1", 2),
                context("ctx-2", 3, 3)
            ),
            PatchDiffParser.parsePatch(patch)
        )
    }

    @Test
    fun emptyPatch_returnsEmpty() {
        assertEquals(emptyList<PatchLine>(), PatchDiffParser.parsePatch(""))
    }

    @Test
    fun patchWithoutHunkHeader_returnsEmpty() {
        val patch = """
            some plain text
            that has no @@ header
        """.trimIndent()
        assertEquals(emptyList<PatchLine>(), PatchDiffParser.parsePatch(patch))
    }

    @Test
    fun noNewlineMarker_producesNoRow() {
        val patch = """
            @@ -1,2 +1,2 @@
             ctx-1
            -old-1
            +new-1
            \ No newline at end of file
        """.trimIndent()

        val rows = PatchDiffParser.parsePatch(patch)
        assertEquals(3, rows.size)
        assertEquals(LineDiff.LineType.ADD, rows[2].type)
    }
}
