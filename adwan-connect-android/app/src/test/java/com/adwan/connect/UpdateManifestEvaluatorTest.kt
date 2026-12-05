package com.adwan.connect

import com.adwan.connect.core.updater.UpdateManifestEvaluator
import com.adwan.connect.domain.model.AppUpdateInfo
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestEvaluatorTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parseUpdateJson_readsCompleteSchemaWithChecksumsAndNotes() {
        val raw = """
            {
              "versionCode": 102,
              "versionName": "1.1.1",
              "releaseDate": "2026-12-06",
              "releaseNotes": "Incoming call lock-screen & audio gain fixes.",
              "changelogAr": "إصلاح صوت المكالمات وشاشة القفل",
              "changelogEn": "Call audio boost & lock-screen ring fixes",
              "changelogTr": "Arama sesi ve kilit ekranı düzeltmeleri",
              "apkUrl": "https://github.com/MSTW223/Adwan-Connect/releases/download/v1.1.1/adwan-connect-v1.1.1-release.apk",
              "minimumSupportedVersion": 100,
              "sha256Checksum": "abcdef0123456789"
            }
        """.trimIndent()

        val info = json.decodeFromString<AppUpdateInfo>(raw)
        assertEquals(102, info.versionCode)
        assertEquals("1.1.1", info.versionName)
        assertEquals("2026-12-06", info.releaseDate)
        assertEquals(100, info.minimumSupportedVersion)
        assertEquals("abcdef0123456789", info.sha256Checksum)
    }

    @Test
    fun evaluator_identifiesUpdateAvailabilityAndMinimumVersionRequirement() {
        val (hasNewer1, belowMin1) = UpdateManifestEvaluator.isUpdateRequiredOrAvailable(
            installedVersionCode = 100,
            remoteVersionCode = 101,
            minimumSupportedVersion = 100
        )
        assertTrue(hasNewer1)
        assertFalse(belowMin1)

        val (hasNewer2, belowMin2) = UpdateManifestEvaluator.isUpdateRequiredOrAvailable(
            installedVersionCode = 101,
            remoteVersionCode = 101,
            minimumSupportedVersion = 100
        )
        assertFalse(hasNewer2)
        assertFalse(belowMin2)

        val (hasNewer3, belowMin3) = UpdateManifestEvaluator.isUpdateRequiredOrAvailable(
            installedVersionCode = 95,
            remoteVersionCode = 101,
            minimumSupportedVersion = 100
        )
        assertTrue(hasNewer3)
        assertTrue(belowMin3)
    }
}
