package id.terrafix.rtk.core.gnss

import id.terrafix.rtk.core.geodesy.EcefCoord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceAndBaseGuardTest {

    @Test
    fun rapidFloatFixFlickerWithin2000msSuppressed() {
        val filter = VoiceEventFilter(debounceMs = 2000L)
        assertEquals(VoiceEvent.FIX_FLOAT, filter.onFixTransition(FixQuality.FLOAT, 0L))
        // Rapid flicker within 2000ms should not fire
        assertNull(filter.onFixTransition(FixQuality.FIXED, 500L))
        assertNull(filter.onFixTransition(FixQuality.FLOAT, 900L))
        assertNull(filter.onFixTransition(FixQuality.FIXED, 1500L))
        // Still within 2000ms of candidate start (1500ms)
        assertNull(filter.onFixTransition(FixQuality.FIXED, 3000L))
        // Stable past 2000ms -> emits FIX_FIXED once
        assertEquals(VoiceEvent.FIX_FIXED, filter.onFixTransition(FixQuality.FIXED, 3600L))
        // Subsequent FIXED does not re-emit
        assertNull(filter.onFixTransition(FixQuality.FIXED, 6000L))
    }

    @Test
    fun voicePacksMatchSurveyorShortIndonesianAndEnglish() {
        assertEquals("BT Success", VoiceEventFilter.phraseFor(VoiceEvent.BT_SUCCESS, VoicePack.SURVEYOR_SHORT))
        assertEquals("Single", VoiceEventFilter.phraseFor(VoiceEvent.FIX_SINGLE, VoicePack.SURVEYOR_SHORT))
        assertEquals("Float", VoiceEventFilter.phraseFor(VoiceEvent.FIX_FLOAT, VoicePack.SURVEYOR_SHORT))
        assertEquals("Fix", VoiceEventFilter.phraseFor(VoiceEvent.FIX_FIXED, VoicePack.SURVEYOR_SHORT))
        assertEquals("Bluetooth tersambung", VoiceEventFilter.phraseFor(VoiceEvent.BT_SUCCESS, VoicePack.INDONESIAN))
        assertEquals("Titik tersimpan", VoiceEventFilter.phraseFor(VoiceEvent.POINT_STORED, VoicePack.INDONESIAN))
        assertEquals("RTK Fixed", VoiceEventFilter.phraseFor(VoiceEvent.FIX_FIXED, VoicePack.ENGLISH))
    }

    @Test
    fun baseChangeMonitorDetectsIdChangeAndArpShiftAbove5cm() {
        val monitor = BaseChangeMonitor(thresholdMeters = 0.05)
        assertNull(monitor.evaluate(BaseArpInfo(10, EcefCoord(1000.0, 2000.0, 3000.0))))
        // Small noise 2 cm -> OK
        assertNull(monitor.evaluate(BaseArpInfo(10, EcefCoord(1000.02, 2000.0, 3000.0))))
        // Shift 12 cm -> Alert!
        val shiftAlert = monitor.evaluate(BaseArpInfo(10, EcefCoord(1000.12, 2000.0, 3000.0)))
        assertNotNull(shiftAlert)
        // Base ID change -> Alert!
        monitor.resetBaseline()
        assertNull(monitor.evaluate(BaseArpInfo(10, EcefCoord(1000.0, 2000.0, 3000.0))))
        val idAlert = monitor.evaluate(BaseArpInfo(11, EcefCoord(1000.0, 2000.0, 3000.0)))
        assertNotNull(idAlert)
    }
}
