package com.aiverse.feature.settings.data.remote

import com.aiverse.feature.settings.data.repository.UpdateChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateFeedSelectionTest {

    private val githubUrl = "https://api.github.com/repos/yhdmgf/AiVerse/releases?per_page=50"
    private val gitcodeStableUrl =
        "https://api.gitcode.com/api/v5/repos/aiverse/aiverse-update/raw/stable.json"
    private val gitcodeRcUrl =
        "https://api.gitcode.com/api/v5/repos/aiverse/aiverse-update/raw/rc.json"
    private val giteeStableUrl =
        "https://raw.giteeusercontent.com/yhdmgf/aiverse-update/raw/main/stable.json"
    private val giteeRcUrl =
        "https://raw.giteeusercontent.com/yhdmgf/aiverse-update/raw/main/rc.json"
    private val dlStableUrl = "https://dl.aivapp.cn/stable.json"
    private val dlRcUrl = "https://dl.aivapp.cn/rc.json"

    @Test
    fun stableChannelLoadsFixedFourSourceOrder() {
        assertEquals(
            listOf(githubUrl, gitcodeStableUrl, giteeStableUrl, dlStableUrl),
            updateFeedUrls(UpdateChannel.STABLE)
        )
    }

    @Test
    fun previewChannelLoadsFixedFourSourceOrder() {
        assertEquals(
            listOf(githubUrl, gitcodeRcUrl, giteeRcUrl, dlRcUrl),
            updateFeedUrls(UpdateChannel.LATEST)
        )
    }

    @Test
    fun fourFeedSourcesUseFiveSecondTimeoutForTwentySecondTotal() {
        assertEquals(5L, UPDATE_FEED_TIMEOUT_SECONDS)
        assertEquals(20L, updateFeedUrls(UpdateChannel.STABLE).size * UPDATE_FEED_TIMEOUT_SECONDS)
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