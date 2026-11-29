package com.aiverse.feature.plugins.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SemVer] 解析、版本比较与 [SemVerRange] 区间匹配。
 */
class SemVerTest {

    private fun v(text: String): SemVer = SemVer.parse(text)!!

    // ---------- parse ----------

    @Test
    fun parse_stableVersion() {
        val s = v("1.2.3")
        assertEquals(1, s.major)
        assertEquals(2, s.minor)
        assertEquals(3, s.patch)
        assertTrue(s.preRelease.isEmpty())
    }

    @Test
    fun parse_buildMetadata_isIgnored() {
        val s = v("1.2.3+build.456")
        assertEquals(1, s.major)
        assertEquals(2, s.minor)
        assertEquals(3, s.patch)
        assertTrue(s.preRelease.isEmpty())
    }

    @Test
    fun parse_prerelease_keepsIdentifiers() {
        val s = v("1.2.3-alpha.10")
        assertEquals(listOf("alpha", "10"), s.preRelease)
    }

    @Test
    fun parse_invalid_returnsNull() {
        assertNull(SemVer.parse("1.2"))
        assertNull(SemVer.parse("v1.2.3"))
        assertNull(SemVer.parse("1.2.03"))
        assertNull(SemVer.parse("not-a-version"))
    }

    // ---------- compare ----------

    @Test
    fun compare_patchHasLowestPrecedence() {
        assertTrue(v("1.2.3") < v("1.2.4"))
    }

    @Test
    fun compare_minorIsNumericNotLexical() {
        assertTrue(v("1.10.0") > v("1.9.0"))
    }

    @Test
    fun compare_stableVersionBeatsPrerelease() {
        assertTrue(v("1.0.0") > v("1.0.0-alpha"))
    }

    @Test
    fun compare_prereleaseNumericIdentifier_isNumeric() {
        assertTrue(v("1.0.0-alpha.10") > v("1.0.0-alpha.2"))
    }

    @Test
    fun compare_prereleaseAlphanumeric_isLexical() {
        assertTrue(v("1.0.0-alpha") < v("1.0.0-beta"))
    }

    @Test
    fun toString_preservesPrerelease() {
        assertEquals("1.2.3-alpha.1", v("1.2.3-alpha.1").toString())
    }

    // ---------- range ----------

    @Test
    fun caretRange_matchesCompatibleOnly() {
        val range = SemVerRange.parse("^1.2.3")!!
        assertTrue(range.matches(v("1.2.3")))
        assertTrue(range.matches(v("1.9.9")))
        assertFalse(range.matches(v("2.0.0")))
        assertFalse(range.matches(v("1.2.2")))
    }

    @Test
    fun tildeRange_matchesPatchOnly() {
        val range = SemVerRange.parse("~1.2.3")!!
        assertTrue(range.matches(v("1.2.9")))
        assertFalse(range.matches(v("1.3.0")))
    }

    @Test
    fun range_intersectsMultipleBounds() {
        val range = SemVerRange.parse(">=1.0.0 <2.0.0")!!
        assertTrue(range.matches(v("1.5.0")))
        assertFalse(range.matches(v("2.0.0")))
    }

    @Test
    fun range_exactEquality() {
        val range = SemVerRange.parse("=1.2.3")!!
        assertTrue(range.matches(v("1.2.3")))
        assertFalse(range.matches(v("1.2.4")))
    }

    @Test
    fun range_invalid_returnsNull() {
        assertNull(SemVerRange.parse("1.x"))
        assertNull(SemVerRange.parse(">=wat"))
        assertNull(SemVerRange.parse(""))
    }
}
