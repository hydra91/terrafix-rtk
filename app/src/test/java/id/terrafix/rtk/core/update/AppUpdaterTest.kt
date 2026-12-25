package id.terrafix.rtk.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun comparesSemanticVersionsAccurately() {
        assertTrue(AppUpdater.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(AppUpdater.isNewerVersion("v1.2.0", "1.0.9"))
        assertTrue(AppUpdater.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(AppUpdater.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(AppUpdater.isNewerVersion("v0.9.5", "1.0.0"))
    }

    @Test
    fun parsesGithubLatestReleaseJsonWithApkAsset() {
        val sample = """
            {
              "tag_name": "v1.1.0",
              "body": "Perbaikan NTRIP & CORS\r\nTambah Peta",
              "assets": [
                {
                  "name": "TerraFix-RTK-v1.1.0.apk",
                  "browser_download_url": "https://github.com/hydra91/terrafix-rtk/releases/download/v1.1.0/TerraFix-RTK-v1.1.0.apk"
                }
              ]
            }
        """.trimIndent()
        val info = AppUpdater.parseLatestReleaseJson(sample)
        assertNotNull(info)
        assertEquals("v1.1.0", info!!.tagName)
        assertEquals("1.1.0", info.versionName)
        assertEquals("TerraFix-RTK-v1.1.0.apk", info.apkFileName)
        assertTrue(info.releaseNotes.contains("Perbaikan NTRIP"))
    }
}
