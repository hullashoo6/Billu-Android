package app.sahayak.speech

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

data class TtsStatus(
    val ready: Boolean = false,
    val hindiAvailable: Boolean = false,
    /** True when the chosen Hindi voice reports it needs no network connection. */
    val offlineVoice: Boolean = false,
    val voiceName: String? = null,
    val engine: String? = null,
)

/**
 * Hindi speech output with Android TextToSpeech.
 * - Prefers an hi-IN voice that does not require a network connection.
 * - Always paired with on-screen text; failures never block the command.
 * - Does not speak during a phone call, and uses assistant audio attributes so the system
 *   can duck/route it properly.
 */
class SpeechOutput(private val context: Context) {
    private var tts: TextToSpeech? = null
    private val _status = MutableStateFlow(TtsStatus())
    val status: StateFlow<TtsStatus> = _status
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking
    private var rate = 0.9f
    private var pending: String? = null

    fun init() {
        if (tts != null) return
        tts = TextToSpeech(context) { st ->
            if (st != TextToSpeech.SUCCESS) { _status.value = TtsStatus(ready = false); return@TextToSpeech }
            val t = tts ?: return@TextToSpeech
            val hindi = Locale.forLanguageTag("hi-IN")
            val avail = t.isLanguageAvailable(hindi)
            val ok = avail >= TextToSpeech.LANG_AVAILABLE
            if (ok) t.language = hindi
            val voice = runCatching {
                t.voices?.filter { it.locale.language == "hi" && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
                    ?.sortedWith(compareBy<Voice>({ it.isNetworkConnectionRequired }, { -it.quality }))?.firstOrNull()
            }.getOrNull()
            if (voice != null) runCatching { t.voice = voice }
            t.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            t.setSpeechRate(rate)
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { _speaking.value = true }
                override fun onDone(utteranceId: String?) { _speaking.value = false }
                @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { _speaking.value = false }
                override fun onError(utteranceId: String?, errorCode: Int) { _speaking.value = false }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { _speaking.value = false }
            })
            _status.value = TtsStatus(ready = true, hindiAvailable = ok, offlineVoice = voice?.isNetworkConnectionRequired == false,
                voiceName = voice?.name, engine = t.defaultEngine)
            pending?.let { pending = null; speak(it) }
        }
    }

    fun setRate(r: Float) { rate = r; tts?.setSpeechRate(r) }

    fun speak(text: String) {
        val t = tts
        if (t == null || !_status.value.ready) { pending = text; return }
        if (!_status.value.hindiAvailable) return
        if (inCall()) return
        t.speak(spokenForm(text), TextToSpeech.QUEUE_FLUSH, Bundle(), "u" + System.nanoTime())
    }

    fun stop() { runCatching { tts?.stop() }; _speaking.value = false }

    fun shutdown() { runCatching { tts?.shutdown() }; tts = null }

    private fun inCall(): Boolean {
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION
    }

    /** Opens the system screen to install TTS voice data (the user installs; we never download anything). */
    fun installDataIntent(): Intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    companion object {
        /** Makes text friendlier for Hindi TTS: drop emoji/symbols, read "%" as प्रतिशत. */
        fun spokenForm(s: String): String = s.replace("%", " प्रतिशत").replace("×", " गुणा ").replace("÷", " भाग ")
            .replace("−", " घटा ").replace("=", " बराबर ").replace(Regex("[‘’“”]"), "")
    }
}
