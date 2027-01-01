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
    fun resolveMirror_keepsCustomValue() {
        val custom = "https://mirror.example.com/https://github.com/"
        assertEquals(custom, PluginStoreSettingsRepository.resolveMirror(" $custom "))
    }

    @Test
    fun resolveMirror_fallsBackToDefaultForRetiredHost() {
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror("https://gh-proxy.xyz/"))
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror("https://cdn.gh-proxy.xyz/http://github.com"))
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror("https://v6.gh-proxy.org/"))
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror("https://v6.gh-proxy.org/https://github.com/"))
    }
}
