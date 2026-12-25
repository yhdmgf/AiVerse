package com.aiverse.feature.settings.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContributorAvatarCacheTest {

    @Test
    fun expiresContributorAvatarAfterOneDay() {
        val day = 24L * 60 * 60 * 1000
        val now = 1_800_000_000_000L
        assertTrue(isContributorAvatarCacheFresh(now - 23 * 60 * 60 * 1000L, now))
        assertTrue(isContributorAvatarCacheFresh(now - day + 1, now))
        assertFalse(isContributorAvatarCacheFresh(now - day, now))
        assertFalse(isContributorAvatarCacheFresh(now - 2 * day, now))
        assertFalse(isContributorAvatarCacheFresh(0L, now))
    }
}
