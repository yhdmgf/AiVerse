package com.aiverse.feature.plugins.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PluginStoreSettingsRepositoryTest {
    private val defaultMirror = "https://gh.aivapp.cn/"

    @Test
    fun resolveMirror_usesDefaultWhenUnsetOrBlank() {
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror(null))
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror(""))
        assertEquals(defaultMirror, PluginStoreSettingsRepository.resolveMirror("   "))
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
