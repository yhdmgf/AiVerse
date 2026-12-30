package com.aiverse.feature.plugins.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PluginStoreSettingsRepositoryTest {
    @Test
    fun resolveMirror_isEmptyWhenUnsetOrBlank() {
        assertEquals("", PluginStoreSettingsRepository.resolveMirror(null))
        assertEquals("", PluginStoreSettingsRepository.resolveMirror(""))
        assertEquals("", PluginStoreSettingsRepository.resolveMirror("   "))
    }

    @Test
    fun resolveMirror_keepsCustomValue() {
        val custom = "https://mirror.example.com/https://github.com/"
        assertEquals(custom, PluginStoreSettingsRepository.resolveMirror(" $custom "))
    }

    @Test
    fun resolveMirror_retiresOldBuiltInDefaults() {
        assertEquals("", PluginStoreSettingsRepository.resolveMirror("https://gh-proxy.xyz/"))
        assertEquals("", PluginStoreSettingsRepository.resolveMirror("https://cdn.gh-proxy.xyz/http://github.com"))
        assertEquals("", PluginStoreSettingsRepository.resolveMirror("https://v6.gh-proxy.org/"))
        assertEquals("", PluginStoreSettingsRepository.resolveMirror("https://v6.gh-proxy.org/https://github.com/"))
    }
}
