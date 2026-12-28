package com.aiverse.feature.plugins.domain

import com.aiverse.feature.plugins.domain.PluginManifestParserTestFixtures.assertRejected
import com.aiverse.feature.plugins.domain.PluginManifestParserTestFixtures.success
import org.junit.Assert.assertEquals
import org.junit.Test

class PluginModeManifestTest {

    @Test
    fun modesOnlyContribution_isAcceptedWithoutRuntime() {
        val json = """
            {
              "manifestVersion": 1,
              "id": "aiverse.mode-manager",
              "name": "Mode Manager",
              "version": "1.0.0",
              "publisher": "aiverse",
              "repository": "https://github.com/yhdmgf/aiverse-plugins",
              "description": "Custom modes",
              "license": "MIT",
              "engines": {"pluginApi": "^1.1.0"},
              "contributes": {
                "modes": [
                  {
                    "id": "review",
                    "name": {"default": "Code Review", "zh-CN": "代码审查"},
                    "icon": "shield",
                    "baseMode": "plan",
                    "prompt": "content/review.md",
                    "toolsAllow": ["readFile", "search"],
                    "toolsDeny": ["writeFile"]
                  }
                ]
              }
            }
        """.trimIndent()

        val manifest = success(json)
        val mode = manifest.modes.single()
        assertEquals("review", mode.id)
        assertEquals("plan", mode.baseMode)
        assertEquals("content/review.md", mode.prompt)
        assertEquals(listOf("readFile", "search"), mode.toolsAllow)
        assertEquals(1, manifest.contributionCount)
    }

    @Test
    fun modeWithAutoBaseMode_isRejected() {
        val json = """
            {
              "manifestVersion": 1,
              "id": "demo.modes",
              "name": "Modes",
              "version": "1.0.0",
              "publisher": "demo",
              "repository": "https://example.com/demo/modes",
              "description": "Modes",
              "license": "MIT",
              "engines": {"pluginApi": "^1.1.0"},
              "contributes": {
                "modes": [
                  {"id": "autoish", "name": "Autoish", "baseMode": "auto"}
                ]
              }
            }
        """.trimIndent()

        assertRejected(json, PluginErrorCode.FIELD_INVALID)
    }
}
