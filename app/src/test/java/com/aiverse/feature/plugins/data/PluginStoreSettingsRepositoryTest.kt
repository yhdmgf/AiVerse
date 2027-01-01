package com.aiverse.feature.plugins.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PluginStoreSettingsRepositoryTest {
    private val defaultMirror = "https://v6.gh-proxy.org/"

    @Test
    fun resolveMirror_usesDefaultWhenUnset() {
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror(null))
    }

    @Test
    fun resolveMirror_blankMeansDirect() {
        assertEquals("", PluginStoreSettingsRepository.resolveMirror(""))
        assertEquals("", PluginStoreSettingsRepository.resolveMirror("   "))
    }

    @Test
    fun resolveMirrorKeepsRulesMirrorPresets() {
        assertEquals("gitee.com", PluginStoreSettingsRepository.GITEE_MIRROR)
        assertEquals("gitcode.com", PluginStoreSettingsRepository.GITCODE_MIRROR)
        assertEquals(
            PluginStoreSettingsRepository.GITEE_MIRROR,
            PluginStoreSettingsRepository.resolveMirror(PluginStoreSettingsRepository.GITEE_MIRROR)
        )
        assertEquals(
            PluginStoreSettingsRepository.GITCODE_MIRROR,
            PluginStoreSettingsRepository.resolveMirror(PluginStoreSettingsRepository.GITCODE_MIRROR)
        )
        assertEquals(
            PluginStoreSettingsRepository.GITEE_MIRROR,
            PluginStoreSettingsRepository.resolveMirror("https://raw.giteeusercontent.com/yhdmgf/aiverserules/raw/main/")
        )
        assertEquals(
            PluginStoreSettingsRepository.GITCODE_MIRROR,
            PluginStoreSettingsRepository.resolveMirror(PluginRulesMirror.GITCODE_BASE)
        )
    }

    @Test
    fun resolveMirror_migratesLegacyGitCodeApiUrlToRawUrl() {
        assertEquals(
            PluginStoreSettingsRepository.GITCODE_MIRROR,
            PluginStoreSettingsRepository.resolveMirror(PluginRulesMirror.LEGACY_GITCODE_API_BASE)
        )
    }

    @Test
    fun resolveMirror_keepsCustomValue() {
        val custom = "https://mirror.example.com/https://github.com/"
        assertEquals(custom, PluginStoreSettingsRepository.resolveMirror(" $custom "))
    }

    @Test
    fun effectiveMirror_forcesDefaultOnlyWhenThirdPartySourceEnabled() {
        assertEquals(
            PluginStoreSettingsRepository.DEFAULT_DOWNLOAD_MIRROR,
            PluginStoreSettingsRepository.effectiveMirror("gitee.com", hasEnabledThirdPartySource = true)
        )
        assertEquals(
            PluginStoreSettingsRepository.DEFAULT_DOWNLOAD_MIRROR,
            PluginStoreSettingsRepository.effectiveMirror("gitcode.com", hasEnabledThirdPartySource = true)
        )
        assertEquals(
            "",
            PluginStoreSettingsRepository.effectiveMirror("", hasEnabledThirdPartySource = true)
        )
        assertEquals(
            PluginStoreSettingsRepository.DEFAULT_DOWNLOAD_MIRROR,
            PluginStoreSettingsRepository.effectiveMirror(PluginStoreSettingsRepository.DEFAULT_DOWNLOAD_MIRROR, hasEnabledThirdPartySource = true)
        )
        assertEquals(
            "gitee.com",
            PluginStoreSettingsRepository.effectiveMirror("gitee.com", hasEnabledThirdPartySource = false)
        )
    }

    @Test
    fun resolveMirror_fallsBackToDefaultForRetiredHost() {
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror("https://gh-proxy.xyz/"))
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror("https://cdn.gh-proxy.xyz/http://github.com"))
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror("https://v6.gh-proxy.org/"))
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror("https://v6.gh-proxy.org/https://github.com/"))
    }
}
