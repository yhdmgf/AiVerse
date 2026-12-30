package com.aiverse.feature.plugins.data.index

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginGiteeMirrorTest {
    @Test
    fun mapsOfficialIndexAndStatsToGiteeRaw() {
        assertEquals(
            "https://raw.giteeusercontent.com/yhdmgf/aiverserules/raw/main/index.json",
            PluginGiteeMirror.alternateUrl("https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json")
        )
        assertEquals(
            "https://raw.giteeusercontent.com/yhdmgf/aiverserules/raw/main/data/stats.json",
            PluginGiteeMirror.alternateUrl("https://raw.githubusercontent.com/yhdmgf/aiverserules/data/stats.json")
        )
        assertNull(
            PluginGiteeMirror.alternateUrl("https://raw.githubusercontent.com/other/repo/main/index.json")
        )
    }

    @Test
    fun buildsPackageAndLogoUrls() {
        assertEquals(
            "https://raw.giteeusercontent.com/yhdmgf/aiverserules/raw/main/plugins/aiverse.plugin-dev/1.0.7/aiverse.plugin-dev_1.0.7.zip",
            PluginGiteeMirror.packageUrl("aiverse.plugin-dev", "1.0.7")
        )
        assertEquals(
            "https://raw.giteeusercontent.com/yhdmgf/aiverserules/raw/main/icons/aiverse.plugin-dev/icon.png",
            PluginGiteeMirror.logoUrl(
                "aiverse.plugin-dev",
                "https://raw.githubusercontent.com/yhdmgf/aiverse-plugins/main/aiverse.plugin-dev/assets/icon.png"
            )
        )
    }
}
