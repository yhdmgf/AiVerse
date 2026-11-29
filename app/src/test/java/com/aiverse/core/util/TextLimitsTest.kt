package com.aiverse.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [String.truncateToUtf8Bytes] 按 UTF-8 字节截断，多字节字符不会被切半。
 */
class TextLimitsTest {

    @Test
    fun nonPositiveLimit_returnsEmpty() {
        assertEquals("", "abc".truncateToUtf8Bytes(0))
        assertEquals("", "abc".truncateToUtf8Bytes(-3))
    }

    @Test
    fun ascii_truncatedByBytes() {
        assertEquals("ab", "abc".truncateToUtf8Bytes(2))
    }

    @Test
    fun cjk_truncatedOnWholeCharacter() {
        assertEquals("中", "中文".truncateToUtf8Bytes(3))
        assertEquals("", "中文".truncateToUtf8Bytes(2))
        assertEquals("中文", "中文".truncateToUtf8Bytes(6))
    }

    @Test
    fun emptyInput_remainsEmpty() {
        assertEquals("", "".truncateToUtf8Bytes(10))
    }
}
