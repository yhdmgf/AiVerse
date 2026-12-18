package com.aiverse.feature.backup.domain

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupMetadataTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun chatBackupDoesNotIncludeAppSettings() {
        val metadata = BackupMetadata(schemaVersion = 55, createdAt = 0)
        val restored = json.decodeFromString<BackupMetadata>(json.encodeToString(BackupMetadata.serializer(), metadata))
        assertFalse(restored.includesAppSettings)
    }

    @Test
    fun legacyMetadataInfersSettingsFromThemeMode() {
        assertTrue(json.decodeFromString<BackupMetadata>(
            """{"schemaVersion":55,"createdAt":0,"themeMode":"DARK"}"""
        ).includesAppSettings)
        assertFalse(json.decodeFromString<BackupMetadata>(
            """{"schemaVersion":55,"createdAt":0,"themeMode":null}"""
        ).includesAppSettings)
    }

    @Test
    fun explicitSettingsScopeOverridesLegacyInference() {
        assertFalse(json.decodeFromString<BackupMetadata>(
            """{"schemaVersion":55,"createdAt":0,"themeMode":"DARK","includesAppSettings":false}"""
        ).includesAppSettings)
    }

    @Test
    fun legacySnapshotPreservesSettingsScope() {
        assertFalse(BackupSnapshot(schemaVersion = 55, createdAt = 0).toMetadata().includesAppSettings)
        assertTrue(BackupSnapshot(schemaVersion = 55, createdAt = 0, themeMode = "AUTO").toMetadata().includesAppSettings)
    }

    @Test
    fun providerDtoRoundTripsSubscriptionLogin() {
        val dto = ProviderDto(
            id = "p1",
            name = "ChatGPT 订阅",
            type = "CHATGPT_SUBSCRIPTION",
            apiKey = "",
            baseUrl = "",
            defaultModel = "gpt-5",
            subscriptionAccessToken = "access-token",
            subscriptionRefreshToken = "refresh-token",
            subscriptionExpiresAt = 123456789L,
            subscriptionAccountId = "acct-1",
            subscriptionEmail = "user@example.com",
            subscriptionPlan = "plus"
        )
        val restored = json.decodeFromString<ProviderDto>(json.encodeToString(ProviderDto.serializer(), dto))
        assertEquals("access-token", restored.subscriptionAccessToken)
        assertEquals("refresh-token", restored.subscriptionRefreshToken)
        assertEquals(123456789L, restored.subscriptionExpiresAt)
        assertEquals("acct-1", restored.subscriptionAccountId)
        assertEquals("user@example.com", restored.subscriptionEmail)
        assertEquals("plus", restored.subscriptionPlan)
    }

    @Test
    fun legacyProviderWithoutSubscriptionFieldsDecodesToNull() {
        val restored = json.decodeFromString<ProviderDto>(
            """{"id":"p1","name":"API","type":"OPENAI","apiKey":"sk","baseUrl":"https://api.openai.com/","defaultModel":"gpt-4"}"""
        )
        assertNull(restored.subscriptionAccessToken)
        assertNull(restored.subscriptionRefreshToken)
        assertNull(restored.subscriptionExpiresAt)
    }
}
