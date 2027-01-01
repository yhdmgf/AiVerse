package com.aiverse.feature.settings.data.remote

import com.aiverse.feature.settings.data.repository.UpdateChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateFeedSelectionTest {

    private val githubUrl = "https://api.github.com/repos/yhdmgf/AiVerse/releases?per_page=50"
    private val gitcodeStableUrl =
        "https://raw.gitcode.com/aiverse/aiverse-update/raw/main/stable.json"
    private val gitcodeRcUrl =
        "https://raw.gitcode.com/aiverse/aiverse-update/raw/main/rc.json"
    private val dlStableUrl = "https://dl.aivapp.cn/stable.json"
    private val dlRcUrl = "https://dl.aivapp.cn/rc.json"

    @Test
    fun stableChannelLoadsGithubFirstByDefault() {
        assertEquals(
            listOf(githubUrl, gitcodeStableUrl, dlStableUrl),
            updateFeedUrls(UpdateChannel.STABLE)
        )
    }

    @Test
    fun previewChannelLoadsGithubFirstByDefault() {
        assertEquals(
            listOf(githubUrl, gitcodeRcUrl, dlRcUrl),
            updateFeedUrls(UpdateChannel.LATEST)
        )
    }

    @Test
    fun mirrorOnLoadsGitcodeFirstThenDlThenGithub() {
        assertEquals(
            listOf(gitcodeStableUrl, dlStableUrl, githubUrl),
            updateFeedUrls(UpdateChannel.STABLE, useMirror = true)
        )
        assertEquals(
            listOf(gitcodeRcUrl, dlRcUrl, githubUrl),
            updateFeedUrls(UpdateChannel.LATEST, useMirror = true)
        )
    }

    @Test
    fun threeFeedSourcesUseSixSecondTimeoutForEighteenSecondTotal() {
        assertEquals(6L, UPDATE_FEED_TIMEOUT_SECONDS)
        assertEquals(18L, updateFeedUrls(UpdateChannel.STABLE).size * UPDATE_FEED_TIMEOUT_SECONDS)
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