package com.aiverse.feature.plugins.presentation

import android.app.Application
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
class PluginImportIntentTest {

    @Test
    fun parsesPluginDeepLink() {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("aiverse://plugin?url=https%3A%2F%2Fexample.com%2Fdemo.zip")
        )

        assertEquals(
            PluginImportRequest.Url("https://example.com/demo.zip"),
            parsePluginImportRequest(intent)
        )
    }

    @Test
    fun parsesPluginDirectLinkOpenedFromOtherApp() {
        val url = "https://example.com/releases/demo_1.0.0.zip?download=1"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))

        assertEquals(PluginImportRequest.Url(url), parsePluginImportRequest(intent))
    }

    @Test
    fun parsesPluginDirectLinkWithHttpScheme() {
        val url = "http://192.168.1.10:8080/plugins/demo.zip"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))

        assertEquals(PluginImportRequest.Url(url), parsePluginImportRequest(intent))
    }

    @Test
    fun parsesZipOpenedFromFileManager() {
        val uri = Uri.parse("content://downloads/all_downloads/42")
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/zip")

        assertEquals(PluginImportRequest.File(uri), parsePluginImportRequest(intent))
    }

    @Test
    fun parsesZipSharedThroughExtraStream() {
        val uri = Uri.parse("content://com.example.provider/plugin.zip")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
        }

        assertEquals(PluginImportRequest.File(uri), parsePluginImportRequest(intent))
    }

    @Test
    fun fallsBackToClipDataWhenSenderOmitsExtraStream() {
        val uri = Uri.parse("content://com.example.provider/plugin.zip")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            clipData = ClipData.newRawUri("plugin", uri)
        }

        assertEquals(PluginImportRequest.File(uri), parsePluginImportRequest(intent))
    }

    @Test
    fun parsesLinkSharedAsPlainText() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "推荐这个插件：https://example.com/plugins/demo.zip，直接安装就行")
        }

        assertEquals(
            PluginImportRequest.Url("https://example.com/plugins/demo.zip"),
            parsePluginImportRequest(intent)
        )
    }

    @Test
    fun parsesLinkFromSharedClipDataWhenExtraTextMissing() {
        val url = "https://aka.doubaocdn.com/s/fMRCRpOsFV"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            clipData = ClipData.newPlainText("link", url)
        }

        assertEquals(PluginImportRequest.Url(url), parsePluginImportRequest(intent))
    }

    @Test
    fun parsesSharedPluginDeepLink() {
        val target = "https://example.com/demo.zip"
        val deepLink = "aiverse://plugin?url=${Uri.encode(target)}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "打开 $deepLink")
        }

        assertEquals(PluginImportRequest.Url(target), parsePluginImportRequest(intent))
    }

    @Test
    fun ignoresSharedTextWithoutLink() {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "只是一段普通文字")
        }

        assertNull(parsePluginImportRequest(intent))
    }

    @Test
    fun ignoresUnrelatedIntents() {
        assertNull(parsePluginImportRequest(Intent(Intent.ACTION_MAIN)))
        assertNull(
            parsePluginImportRequest(
                Intent(Intent.ACTION_VIEW, Uri.parse("aiverse://auth/confirmed"))
            )
        )
    }
}
