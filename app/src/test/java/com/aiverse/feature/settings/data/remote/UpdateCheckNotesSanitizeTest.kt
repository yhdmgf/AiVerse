package com.aiverse.feature.settings.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateCheckNotesSanitizeTest {

    @Test
    fun stripsApkSummarySection() {
        val notes = """## 1.0.7-rc3

[English Release Notes](https://example.com/en.md)

- 修复问题

## APK 说明

| 包名 | ABI | 适用设备 |
|---|---|---|
| AiVerse-arm64-v1.0.7-rc3.apk | arm64-v8a | 新手机 |
"""
        assertEquals(
            "## 1.0.7-rc3\n\n[English Release Notes](https://example.com/en.md)\n\n- 修复问题",
            stripApkSummarySection(notes)
        )
    }

    @Test
    fun keepsNotesWhenNoApkSummary() {
        val notes = "- 修复问题\n\n> 升级说明"
        assertEquals(notes, stripApkSummarySection(notes))
    }

    @Test
    fun skipsDuplicateTagWhenBodyHasVersionHeading() {
        val update = VersionUpdate(
            tag = "v1.0.7-rc3",
            changelog = "## 1.0.7-rc3\n\n- 修复问题"
        )
        assertEquals("## 1.0.7-rc3\n\n- 修复问题", buildInAppChangelog(listOf(update)))
    }

    @Test
    fun neverGeneratesVersionTagForLegacyBodyWithoutHeading() {
        val update = VersionUpdate(
            tag = "v1.0.6",
            changelog = "- 修复问题"
        )
        assertEquals("- 修复问题", buildInAppChangelog(listOf(update)))
    }

    @Test
    fun stripsPlainApkSummaryHeading() {
        val notes = "## 1.0.7-rc4\n\n- 修复问题\n\nAPK 说明\n\n| 包名 | ABI |"
        assertEquals("## 1.0.7-rc4\n\n- 修复问题", stripApkSummarySection(notes))
    }

    @Test
    fun joinsMultipleVersions() {
        val updates = listOf(
            VersionUpdate("v1.0.7-rc3", "## 1.0.7-rc3\n\n- 新修复"),
            VersionUpdate("v1.0.7-rc2", "- 旧修复")
        )
        assertEquals(
            "## 1.0.7-rc3\n\n- 新修复\n\n- 旧修复",
            buildInAppChangelog(updates)
        )
    }
}
