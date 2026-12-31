package com.aiverse.feature.plugins.presentation

import org.junit.Assert.assertEquals
import org.junit.Test

class PluginImportInputTest {

    @Test
    fun classifiesRepositoryAddressesAndReleasePages() {
        assertEquals(
            PluginImportInput.Repository("https://github.com/yhdmgf/AiVerse"),
            classifyPluginImportInput("yhdmgf/AiVerse")
        )
        assertEquals(
            PluginImportInput.Repository("https://github.com/yhdmgf/AiVerse"),
            classifyPluginImportInput("https://github.com/yhdmgf/AiVerse/releases/tag/v1.0.0")
        )
        assertEquals(
            PluginImportInput.Repository("https://github.com/yhdmgf/AiVerse"),
            classifyPluginImportInput("https://github.com/yhdmgf/AiVerse/tree/main")
        )
    }

    @Test
    fun classifiesDirectPluginAndReleaseAssetLinks() {
        val releaseAsset = "https://github.com/yhdmgf/AiVerse/releases/download/v1.0.0/yhdmgf.demo_1.0.0.zip"
        assertEquals(PluginImportInput.DirectLink(releaseAsset), classifyPluginImportInput(releaseAsset))
        assertEquals(
            PluginImportInput.DirectLink("https://example.com/plugins/demo.zip?token=abc"),
            classifyPluginImportInput("https://example.com/plugins/demo.zip?token=abc")
        )
        assertEquals(
            PluginImportInput.DirectLink("https://aka.doubaocdn.com/s/fMRCRpOsFV"),
            classifyPluginImportInput("https://aka.doubaocdn.com/s/fMRCRpOsFV")
        )
    }

    @Test
    fun rejectsUnsupportedInput() {
        assertEquals(PluginImportInput.Invalid, classifyPluginImportInput(""))
        assertEquals(PluginImportInput.Invalid, classifyPluginImportInput("not a link"))
        assertEquals(PluginImportInput.Invalid, classifyPluginImportInput("ftp://example.com/plugin.zip"))
    }
}