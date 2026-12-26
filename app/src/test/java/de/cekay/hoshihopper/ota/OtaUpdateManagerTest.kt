package de.cekay.hoshihopper.ota

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaUpdateManagerTest {

    @Test
    fun `parses ota-manifest json and detects newer commit build`() {
        val sample = """
            {
              "versionCode": 105,
              "versionName": "0.2.105",
              "title": "Build #105 (v0.2.105)",
              "notes": "Tweak gravity in Cave 2 (a1b2c3d)",
              "apkFileName": "hoshi-hopper.apk",
              "apkSizeBytes": 4123456,
              "apkDownloadUrl": "https://github.com/cekay79/hoshi-hopper/raw/ota/hoshi-hopper.apk",
              "publishedAt": "2026-12-26T18:30:00Z"
            }
        """.trimIndent()

        val updateAvailable = OtaUpdateManager.parseManifestOrReleaseJson(sample, currentVersionCode = 104)
        assertTrue(updateAvailable.isUpdateAvailable)
        assertEquals(105, updateAvailable.remoteVersionCode)
        assertEquals("0.2.105", updateAvailable.remoteVersionName)

        val upToDate = OtaUpdateManager.parseManifestOrReleaseJson(sample, currentVersionCode = 105)
        assertFalse(upToDate.isUpdateAvailable)
    }
}
