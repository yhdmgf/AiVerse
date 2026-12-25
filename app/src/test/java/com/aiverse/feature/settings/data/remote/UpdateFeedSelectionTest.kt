package com.aiverse.feature.settings.data.remote

import com.aiverse.feature.settings.data.repository.UpdateChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateFeedSelectionTest {

    @Test
    fun stableChannelLoadsStableManifestFirst() {
        assertEquals(
            listOf(
                "https://dl.aivapp.cn/stable.json",
                "https://api.github.com/repos/yhdmgf/AiVerse/releases?per_page=50"
            ),
            updateFeedUrls(UpdateChannel.STABLE)
        )
    }

    @Test
    fun previewChannelLoadsRcManifestFirst() {
        assertEquals(
            listOf(
                "https://dl.aivapp.cn/rc.json",
                "https://api.github.com/repos/yhdmgf/AiVerse/releases?per_page=50"
            ),
            updateFeedUrls(UpdateChannel.LATEST)
        )
    }

    @Test
    fun singleEntryManifestIsAcceptedWithoutFallback() {
        val body = """[{"tag_name":"v1.0.7","name":"v1.0.7","body":"## 1.0.7","prerelease":false,"assets":[]}]"""
        val parsed = parseReleaseFeed(body)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.size())
        assertEquals("v1.0.7", parsed[0].asJsonObject.get("tag_name").asString)
    }

    @Test
    fun singleObjectManifestIsRejected() {
        assertNull(parseReleaseFeed("""{"schema":1,"version":"2.3.3+12231739"}"""))
    }
}