package com.aiverse.feature.plugins.presentation

import com.aiverse.feature.plugins.data.index.PluginIndexPlugin
import com.aiverse.feature.plugins.data.index.PluginIndexSource
import com.aiverse.feature.plugins.domain.LocalizedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginStoreDedupeAndConfirmTest {

    @Test
    fun sameIdKeepsHighestVersionAcrossSources() {
        val low = item("official", "demo.same", "1.0.0")
        val high = item("custom", "demo.same", "1.2.0")
        val other = item("official", "demo.other", "1.0.0")

        val result = dedupeStoreItemsById(listOf(low, other, high))

        assertEquals(listOf(high, other), result)
        assertEquals("custom", result.first().source.id)
    }

    @Test
    fun sameVersionKeepsFirstOccurrence() {
        val first = item("official", "demo.same", "1.0.0")
        val duplicate = item("custom", "demo.same", "1.0.0")

        assertEquals(listOf(first), dedupeStoreItemsById(listOf(first, duplicate)))
    }

    @Test
    fun lowerVersionDoesNotReplaceHigherVersion() {
        val high = item("official", "demo.same", "2.0.0")
        val low = item("custom", "demo.same", "1.9.9")

        assertEquals(listOf(high), dedupeStoreItemsById(listOf(high, low)))
    }

    @Test
    fun unparseableVersionFallsBackToZero() {
        val missing = item("official", "demo.same", null)
        val valid = item("custom", "demo.same", "0.1.0")
        val invalid = item("other", "demo.same", "not-a-version")

        assertEquals(listOf(valid), dedupeStoreItemsById(listOf(missing, valid, invalid)))
        assertEquals(listOf(missing), dedupeStoreItemsById(listOf(missing, invalid)))
    }

    @Test
    fun confirmRecordSkipsRetryWithinThirtySecondsOnly() {
        val tracker = UnofficialInstallConfirmTracker()
        tracker.markConfirmed("demo.same", 1_000L)

        assertTrue(tracker.canSkip("demo.same", 1_000L))
        assertTrue(tracker.canSkip("demo.same", 30_999L))
        assertFalse(tracker.canSkip("demo.same", 31_000L))
        assertFalse(tracker.canSkip("demo.other", 2_000L))
    }

    @Test
    fun confirmRecordCanBeRenewedAndExpiresIndependentlyPerId() {
        val tracker = UnofficialInstallConfirmTracker()
        tracker.markConfirmed("demo.a", 1_000L)
        tracker.markConfirmed("demo.b", 10_000L)
        tracker.markConfirmed("demo.a", 20_000L)

        assertTrue(tracker.canSkip("demo.a", 49_999L))
        assertTrue(tracker.canSkip("demo.b", 39_999L))
        assertFalse(tracker.canSkip("demo.b", 40_000L))
        assertFalse(tracker.canSkip("demo.a", 50_000L))
    }

    private fun item(source: String, id: String, version: String?) = PluginStoreItem(
        plugin = PluginIndexPlugin(
            id = id,
            name = LocalizedText.single(id),
            description = LocalizedText.single(id),
            author = "demo",
            repository = "https://github.com/demo/plugins",
            version = version
        ),
        source = PluginIndexSource(source, source, "https://example.test/$source/index.json", false),
        installedVersion = null,
        updateAvailable = false,
        compatible = true,
        official = false
    )
}
