package id.terrafix.rtk.core.license

import org.junit.Assert.*
import org.junit.Test

class LicenseManagerTest {
    @Test
    fun deviceIdAndActivationCodeAreDeterministicAndBoundToDevice() {
        val id1 = LicenseManager.computeDeviceId("android-abc-123")
        val id2 = LicenseManager.computeDeviceId("android-xyz-999")
        assertTrue(id1.matches(Regex("TFX-[A-F0-9]{4}-[A-F0-9]{4}")))
        assertNotEquals(id1, id2)

        val code1 = LicenseManager.computeActivationCode(id1)
        assertTrue(code1.matches(Regex("[A-F0-9]{4}-[A-F0-9]{4}-[A-F0-9]{4}")))
        assertTrue(LicenseManager.verifyActivationCode(id1, code1))
        assertTrue(LicenseManager.verifyActivationCode(id1, code1.lowercase().replace("-", "")))
        assertFalse(LicenseManager.verifyActivationCode(id2, code1))
    }

    @Test
    fun trialExpiresAfter48HoursAndResistsClockRollback() {
        val dev = LicenseManager.computeDeviceId("test-device")
        val start = 1_700_000_000_000L
        val after24h = start + 24L * 3600_000L
        val after49h = start + 49L * 3600_000L

        val s1 = LicenseManager.evaluateStatus(dev, start, after24h, after24h, null)
        assertTrue(s1 is LicenseStatus.TrialActive)

        val s2 = LicenseManager.evaluateStatus(dev, start, after49h, after49h, null)
        assertTrue(s2 is LicenseStatus.TrialExpired)

        // Clock rolled back to start, but lastSeen is after49h -> still expired!
        val sRollback = LicenseManager.evaluateStatus(dev, start, after49h, start, null)
        assertTrue(sRollback is LicenseStatus.TrialExpired)

        // Valid activation code unlocks permanently
        val token = LicenseManager.computeActivationCode(dev)
        val sPro = LicenseManager.evaluateStatus(dev, start, after49h, after49h, token)
        assertTrue(sPro is LicenseStatus.ProActive)
    }
}
