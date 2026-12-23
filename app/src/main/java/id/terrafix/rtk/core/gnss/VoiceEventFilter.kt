package id.terrafix.rtk.core.gnss

enum class VoiceMode { VOICE, BEEP, OFF }
enum class VoicePack { SURVEYOR_SHORT, INDONESIAN, ENGLISH }

enum class VoiceEvent {
    BT_SUCCESS,
    BT_DISCONNECTED,
    WIFI_CONNECTED,
    CORS_CONNECTED,
    CORS_LOST,
    FIX_NONE,
    FIX_SINGLE,
    FIX_DGPS,
    FIX_FLOAT,
    FIX_FIXED,
    BASE_STARTED,
    ROVER_READY,
    STATIC_STARTED,
    POINT_STORED,
    BASE_CHANGED,
    TOLERANCE_WARN,
    STAKEOUT_CLOSER,
    STAKEOUT_ON_TARGET
}

/**
 * Pure-Kotlin state stability filter preventing TTS spam on rapid FLOAT <-> FIXED flicker.
 */
class VoiceEventFilter(var debounceMs: Long = 2000L) {
    private var announcedFix: FixQuality? = null
    private var candidateFix: FixQuality? = null
    private var candidateSinceMs: Long = 0L

    fun reset() {
        announcedFix = null
        candidateFix = null
        candidateSinceMs = 0L
    }

    fun onFixTransition(newFix: FixQuality, nowMs: Long): VoiceEvent? {
        if (announcedFix == null) {
            announcedFix = newFix
            candidateFix = null
            return fixToEvent(newFix)
        }
        if (newFix == announcedFix) {
            candidateFix = null
            return null
        }
        if (candidateFix != newFix) {
            candidateFix = newFix
            candidateSinceMs = nowMs
            return null
        }
        if (nowMs - candidateSinceMs >= debounceMs) {
            announcedFix = newFix
            candidateFix = null
            return fixToEvent(newFix)
        }
        return null
    }

    companion object {
        fun fixToEvent(fix: FixQuality): VoiceEvent = when (fix) {
            FixQuality.NONE -> VoiceEvent.FIX_NONE
            FixQuality.SINGLE -> VoiceEvent.FIX_SINGLE
            FixQuality.DGPS -> VoiceEvent.FIX_DGPS
            FixQuality.FLOAT -> VoiceEvent.FIX_FLOAT
            FixQuality.FIXED -> VoiceEvent.FIX_FIXED
        }

        fun phraseFor(event: VoiceEvent, pack: VoicePack): String = when (pack) {
            VoicePack.SURVEYOR_SHORT -> when (event) {
                VoiceEvent.BT_SUCCESS -> "BT Success"
                VoiceEvent.BT_DISCONNECTED -> "BT Disconnected"
                VoiceEvent.WIFI_CONNECTED -> "Wi-Fi Connected"
                VoiceEvent.CORS_CONNECTED -> "CORS Connected"
                VoiceEvent.CORS_LOST -> "CORS Lost"
                VoiceEvent.FIX_NONE -> "No Signal"
                VoiceEvent.FIX_SINGLE -> "Single"
                VoiceEvent.FIX_DGPS -> "DGPS"
                VoiceEvent.FIX_FLOAT -> "Float"
                VoiceEvent.FIX_FIXED -> "Fix"
                VoiceEvent.BASE_STARTED -> "Base Started"
                VoiceEvent.ROVER_READY -> "Rover Ready"
                VoiceEvent.STATIC_STARTED -> "Static Started"
                VoiceEvent.POINT_STORED -> "Point Stored"
                VoiceEvent.BASE_CHANGED -> "Warning, Base Changed"
                VoiceEvent.TOLERANCE_WARN -> "Out of Tolerance"
                VoiceEvent.STAKEOUT_CLOSER -> "Closer"
                VoiceEvent.STAKEOUT_ON_TARGET -> "On Target"
            }
            VoicePack.INDONESIAN -> when (event) {
                VoiceEvent.BT_SUCCESS -> "Bluetooth tersambung"
                VoiceEvent.BT_DISCONNECTED -> "Bluetooth terputus"
                VoiceEvent.WIFI_CONNECTED -> "Wi-Fi tersambung"
                VoiceEvent.CORS_CONNECTED -> "CORS tersambung"
                VoiceEvent.CORS_LOST -> "CORS terputus"
                VoiceEvent.FIX_NONE -> "Tidak ada sinyal"
                VoiceEvent.FIX_SINGLE -> "Single"
                VoiceEvent.FIX_DGPS -> "DGPS"
                VoiceEvent.FIX_FLOAT -> "Float"
                VoiceEvent.FIX_FIXED -> "Fix"
                VoiceEvent.BASE_STARTED -> "Base aktif"
                VoiceEvent.ROVER_READY -> "Rover siap"
                VoiceEvent.STATIC_STARTED -> "Rekam statik mulai"
                VoiceEvent.POINT_STORED -> "Titik tersimpan"
                VoiceEvent.BASE_CHANGED -> "Peringatan, Base berubah"
                VoiceEvent.TOLERANCE_WARN -> "Di luar toleransi"
                VoiceEvent.STAKEOUT_CLOSER -> "Mendekat ke titik"
                VoiceEvent.STAKEOUT_ON_TARGET -> "Tepat di titik"
            }
            VoicePack.ENGLISH -> when (event) {
                VoiceEvent.BT_SUCCESS -> "Bluetooth connected"
                VoiceEvent.BT_DISCONNECTED -> "Bluetooth disconnected"
                VoiceEvent.WIFI_CONNECTED -> "Wi-Fi connected"
                VoiceEvent.CORS_CONNECTED -> "NTRIP connected"
                VoiceEvent.CORS_LOST -> "NTRIP disconnected"
                VoiceEvent.FIX_NONE -> "No GNSS solution"
                VoiceEvent.FIX_SINGLE -> "Autonomous Single"
                VoiceEvent.FIX_DGPS -> "Differential GPS"
                VoiceEvent.FIX_FLOAT -> "RTK Float"
                VoiceEvent.FIX_FIXED -> "RTK Fixed"
                VoiceEvent.BASE_STARTED -> "Base station started"
                VoiceEvent.ROVER_READY -> "Rover configured"
                VoiceEvent.STATIC_STARTED -> "Static recording started"
                VoiceEvent.POINT_STORED -> "Point saved"
                VoiceEvent.BASE_CHANGED -> "Warning, Base station changed"
                VoiceEvent.TOLERANCE_WARN -> "Tolerance exceeded"
                VoiceEvent.STAKEOUT_CLOSER -> "Getting closer"
                VoiceEvent.STAKEOUT_ON_TARGET -> "On target"
            }
        }
    }
}
