package id.terrafix.rtk.core.gnss

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import java.util.Locale

class VoicePromptEngine(context: Context) {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 85) }.getOrNull()
    private val filter = VoiceEventFilter()

    @Volatile var mode: VoiceMode = VoiceMode.VOICE
    @Volatile var pack: VoicePack = VoicePack.SURVEYOR_SHORT
    @Volatile var debounceMs: Long = 2000L
        set(value) {
            field = value
            filter.debounceMs = value
        }

    private var lastStakeBeepMs = 0L

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            applyLocale()
        }
    }

    private fun applyLocale() {
        val locale = if (pack == VoicePack.INDONESIAN) Locale("id", "ID") else Locale.US
        tts?.language = locale
    }

    fun onFixState(fix: FixQuality) {
        val event = filter.onFixTransition(fix, System.currentTimeMillis()) ?: return
        announce(event)
    }

    fun resetFixFilter() = filter.reset()

    fun announce(event: VoiceEvent) {
        when (mode) {
            VoiceMode.OFF -> return
            VoiceMode.BEEP -> playToneFor(event)
            VoiceMode.VOICE -> {
                if (ttsReady) {
                    applyLocale()
                    val text = VoiceEventFilter.phraseFor(event, pack)
                    tts?.speak(text, TextToSpeech.QUEUE_ADD, null, event.name)
                } else {
                    playToneFor(event)
                }
            }
        }
    }

    fun testVoice(testPack: VoicePack = pack, testMode: VoiceMode = mode) {
        val prevPack = pack
        val prevMode = mode
        pack = testPack
        mode = testMode
        if (testMode == VoiceMode.VOICE && ttsReady) {
            applyLocale()
            val sample = listOf(
                VoiceEvent.BT_SUCCESS,
                VoiceEvent.FIX_SINGLE,
                VoiceEvent.FIX_FLOAT,
                VoiceEvent.FIX_FIXED
            ).joinToString(", ") { VoiceEventFilter.phraseFor(it, testPack) }
            tts?.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "TEST_VOICE")
        } else if (testMode == VoiceMode.BEEP) {
            tone?.startTone(ToneGenerator.TONE_PROP_ACK, 200)
        }
        pack = prevPack
        mode = prevMode
    }

    fun playStakeoutProximity(distMeters: Double) {
        if (mode == VoiceMode.OFF) return
        val now = System.currentTimeMillis()
        val interval = when {
            distMeters <= 0.05 -> 250L
            distMeters <= 0.30 -> 500L
            distMeters <= 1.0 -> 1000L
            else -> 2500L
        }
        if (now - lastStakeBeepMs < interval) return
        lastStakeBeepMs = now
        if (distMeters <= 0.05) {
            tone?.startTone(ToneGenerator.TONE_PROP_ACK, 180)
        } else if (distMeters <= 1.0) {
            tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
        }
    }

    private fun playToneFor(event: VoiceEvent) {
        val t = when (event) {
            VoiceEvent.FIX_FIXED, VoiceEvent.BT_SUCCESS, VoiceEvent.POINT_STORED -> ToneGenerator.TONE_PROP_ACK
            VoiceEvent.BASE_CHANGED, VoiceEvent.BT_DISCONNECTED, VoiceEvent.TOLERANCE_WARN -> ToneGenerator.TONE_SUP_ERROR
            else -> ToneGenerator.TONE_PROP_BEEP
        }
        tone?.startTone(t, 160)
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tone?.release()
    }
}
