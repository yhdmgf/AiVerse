package com.aiverse.feature.plugins.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginRulesMirrorTest {
    @Test
    fun recognizesGiteeBaseAndIndexUrl() {
        assertEquals(
            PluginRulesMirror.Kind.GITEE,
            PluginRulesMirror.kindOf("gitee.com")
        )
        assertEquals(
            PluginRulesMirror.Kind.GITEE,
            PluginRulesMirror.kindOf("https://gitee.com")
        )
        assertEquals(
            PluginRulesMirror.Kind.GITEE,
            PluginRulesMirror.kindOf("https://gitee.com/")
        )
        assertEquals(
            PluginRulesMirror.Kind.GITEE,
            PluginRulesMirror.kindOf("https://raw.giteeusercontent.com/yhdmgf/aiverserules/raw/main/")
        )
        assertEquals(
            PluginRulesMirror.Kind.GITEE,
            PluginRulesMirror.kindOf("https://raw.giteeusercontent.com/yhdmgf/aiverserules/raw/main/index.json")
        )
    }

    @Test
    fun recognizesGitCodeRawUrlAndLegacyApiUrl() {
        assertEquals(
            "https://raw.gitcode.com/aiverse/aiverserules/raw/main/index.json",
            PluginRulesMirror.indexUrl(PluginRulesMirror.Kind.GITCODE)
        )
        assertEquals(
            PluginRulesMirror.Kind.GITCODE,
            PluginRulesMirror.kindOf("gitcode.com")
        )
        assertEquals(
            PluginRulesMirror.Kind.GITCODE,
            PluginRulesMirror.kindOf("https://gitcode.com")
        )
        assertEquals(
            PluginRulesMirror.Kind.GITCODE,
            PluginRulesMirror.kindOf("https://raw.gitcode.com/aiverse/aiverserules/raw/main/index.json")
        )
        assertEquals(
            PluginRulesMirror.Kind.GITCODE,
            PluginRulesMirror.kindOf(PluginRulesMirror.LEGACY_GITCODE_API_BASE)
        )
        assertNull(PluginRulesMirror.kindOf("https://v6.gh-proxy.org/"))
    }

    @Test
    fun mapsGitCodeRawUrlToSameMirrorApiFallback() {
        assertEquals(
            PluginRulesMirror.GITCODE_API_BASE + "plugins/demo.plugin/1.2.3/demo.plugin_1.2.3.zip",
            PluginRulesMirror.gitCodeApiFallback(
                "https://raw.gitcode.com/aiverse/aiverserules/raw/main/plugins/demo.plugin/1.2.3/demo.plugin_1.2.3.zip"
            )
        )
        assertNull(PluginRulesMirror.gitCodeApiFallback("https://raw.giteeusercontent.com/yhdmgf/aiverserules/raw/main/index.json"))
    }

    @Test
    fun mapsOfficialIndexStatsPackageAndLogoToMirror() {
        for (kind in PluginRulesMirror.Kind.entries) {
            val base = PluginRulesMirror.baseUrl(kind)
            assertEquals(
                base + "index.json",
                PluginRulesMirror.officialContentUrl(
                    kind,
                    "https://raw.githubusercontent.com/yhdmgf/aiverserules/main/index.json"
                )
            )
            assertEquals(
                base + "data/stats.json",
                PluginRulesMirror.officialContentUrl(
                    kind,
                    "https://raw.githubusercontent.com/yhdmgf/aiverserules/data/stats.json"
                )
            )
            val packageBase = if (kind == PluginRulesMirror.Kind.GITCODE) {
                PluginRulesMirror.GITCODE_API_BASE
            } else {
                base
            }
            assertEquals(
                packageBase + "plugins/demo.plugin/1.2.3/demo.plugin_1.2.3.zip",
                PluginRulesMirror.packageUrl(kind, "demo.plugin", "1.2.3")
            )
            assertEquals(
                base + "icons/demo.plugin/icon.png",
                PluginRulesMirror.logoUrl(
                    kind,
                    "demo.plugin",
                    "https://raw.githubusercontent.com/yhdmgf/aiverse-plugins/main/demo.plugin/assets/icon.png"
                )
            )
        }
    }

    @Test
    fun leavesOtherGithubRepositoriesUnmapped() {
        assertNull(
            PluginRulesMirror.officialContentUrl(
                PluginRulesMirror.Kind.GITEE,
                "https://raw.githubusercontent.com/demo/plugins/main/index.json"
            )
        )
        assertNull(
            PluginRulesMirror.officialContentUrl(
                PluginRulesMirror.Kind.GITCODE,
                "https://raw.githubusercontent.com/yhdmgf/aiverserules/dev/index.json"
            )
        )
    }
}
