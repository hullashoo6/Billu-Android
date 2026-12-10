package app.sahayak.speech

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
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

/** A Hindi voice the user can pick. Only voices that work without internet are offered. */
data class VoiceChoice(val name: String, val label: String, val quality: Int)

/**
 * Hindi speech output with Android TextToSpeech.
 * - Picks the highest-quality installed hi-IN voice that needs no network (or the user's choice).
 * - Speaks sentence by sentence with short natural pauses, at a warm, slightly lifted pitch.
 * - Publishes word starts ([wordPulse]) so the cat's mouth can move in time with the voice.
 * - Does not speak during a phone call; uses assistant audio attributes.
 */
class SpeechOutput(private val context: Context) {
    private var tts: TextToSpeech? = null
    private val _status = MutableStateFlow(TtsStatus())
    val status: StateFlow<TtsStatus> = _status
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking
    /** Uptime (ms) of the latest spoken word start; the UI turns this into mouth movement. */
    private val _wordPulse = MutableStateFlow(0L)
    val wordPulse: StateFlow<Long> = _wordPulse
    private val _voices = MutableStateFlow<List<VoiceChoice>>(emptyList())
    val voices: StateFlow<List<VoiceChoice>> = _voices

    private var rate = 0.95f
    private var pitch = 1.25f
    /** बिल्लू's natural on-device neural voice; the phone's TTS is the fallback. */
    private val neural = NeuralVoice(context)
    private var useNeural = true
    private var utterance = 0L
    private var preferredVoice = ""
    private var pending: Pair<String, Float?>? = null
    private var lastUtterance: String? = null

    fun init() {
        if (useNeural) neural.prewarm()
        if (tts != null) return
        tts = TextToSpeech(context) { st ->
            if (st != TextToSpeech.SUCCESS) { _status.value = TtsStatus(ready = false); return@TextToSpeech }
            val t = tts ?: return@TextToSpeech
            val hindi = Locale.forLanguageTag("hi-IN")
            val ok = t.isLanguageAvailable(hindi) >= TextToSpeech.LANG_AVAILABLE
            if (ok) t.language = hindi
            t.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            t.setSpeechRate(rate)
            t.setPitch(pitch)
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { _speaking.value = true; _wordPulse.value = SystemClock.uptimeMillis() }
                override fun onDone(utteranceId: String?) { if (utteranceId == lastUtterance) speakingOff() }
                @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { speakingOff() }
                override fun onError(utteranceId: String?, errorCode: Int) { speakingOff() }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { speakingOff() }
                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    _wordPulse.value = SystemClock.uptimeMillis()
                }
            })
            _voices.value = offlineHindiVoices(t)
            val voice = applyVoice(t)
            _status.value = TtsStatus(ready = true, hindiAvailable = ok || voice != null, offlineVoice = voice?.isNetworkConnectionRequired == false,
                voiceName = voice?.name, engine = t.defaultEngine)
            pending?.let { (text, p) -> pending = null; speak(text, p) }
        }
    }

    private fun offlineHindiVoices(t: TextToSpeech): List<VoiceChoice> = runCatching {
        t.voices.orEmpty()
            .filter { it.locale.language == "hi" && !it.isNetworkConnectionRequired && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
            .sortedByDescending { it.quality }
            .mapIndexed { i, v -> VoiceChoice(v.name, "आवाज़ ${i + 1}" + if (v.quality >= Voice.QUALITY_HIGH) " (साफ़)" else "", v.quality) }
    }.getOrDefault(emptyList())

    /** The user's voice if still installed, otherwise the best offline Hindi voice. */
    private fun applyVoice(t: TextToSpeech): Voice? {
        val all = runCatching { t.voices.orEmpty() }.getOrDefault(emptySet())
        val chosen = all.firstOrNull { it.name == preferredVoice && !it.isNetworkConnectionRequired }
            ?: all.filter { it.locale.language == "hi" && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
                .sortedWith(compareBy<Voice>({ it.isNetworkConnectionRequired }, { -it.quality }, { it.latency })).firstOrNull()
        if (chosen != null) runCatching { t.voice = chosen }
        return chosen
    }

    fun configure(rate: Float, pitch: Float, voiceName: String, natural: Boolean = true) {
        this.rate = rate; this.pitch = pitch
        if (natural && !useNeural) neural.prewarm()
        useNeural = natural
        tts?.setSpeechRate(rate); tts?.setPitch(pitch)
        if (voiceName != preferredVoice) {
            preferredVoice = voiceName
            tts?.let { t -> applyVoice(t)?.let { v -> _status.value = _status.value.copy(voiceName = v.name, offlineVoice = !v.isNetworkConnectionRequired) } }
        }
    }

    fun setRate(r: Float) { rate = r; tts?.setSpeechRate(r) }

    /**
     * Speaks [text] sentence by sentence with short pauses. [pitchOverride] is used by the
     * cat's "नकल" (mimic) mode, which repeats the user in a squeaky voice.
     */
    fun speak(text: String, pitchOverride: Float? = null) {
        // While बिल्लू says its own name, the wake word ignores it (no waking itself up).
        WakeWordService.ownSpeechHasName = NAME.containsMatchIn(text)
        if (useNeural && !neural.failed) {
            if (inCall()) return
            runCatching { tts?.stop() }
            val my = ++utterance
            _speaking.value = true
            neural.speak(sentences(spokenForm(text)), pitchOverride ?: pitch, if (pitchOverride != null) rate * 1.1f else rate,
                onStart = { _wordPulse.value = SystemClock.uptimeMillis() },
                onPulse = { _wordPulse.value = SystemClock.uptimeMillis() },
                onDone = { played ->
                    if (my != utterance) return@speak
                    if (played) speakingOff()
                    else android.os.Handler(context.mainLooper).post { if (my == utterance) speakWithPhoneVoice(text, pitchOverride) }
                })
            return
        }
        speakWithPhoneVoice(text, pitchOverride)
    }

    /** The phone's own text-to-speech voice (fallback, and for previewing those voices). */
    fun speakWithPhoneVoice(text: String, pitchOverride: Float? = null) {
        val t = tts
        if (t == null || !_status.value.ready) { pending = text to pitchOverride; return }
        if (!_status.value.hindiAvailable) return
        if (inCall()) return
        WakeWordService.ownSpeechHasName = NAME.containsMatchIn(text)
        t.setPitch(pitchOverride ?: pitch)
        t.setSpeechRate(if (pitchOverride != null) (rate * 1.1f).coerceAtMost(1.6f) else rate)
        val parts = sentences(spokenForm(text))
        parts.forEachIndexed { i, s ->
            val id = "u" + System.nanoTime() + "_" + i
            if (i == parts.lastIndex) lastUtterance = id
            t.speak(s, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), id)
            if (i < parts.lastIndex) t.playSilentUtterance(180, TextToSpeech.QUEUE_ADD, "p" + System.nanoTime())
        }
    }

    fun stop() { utterance++; neural.stop(); runCatching { tts?.stop() }; speakingOff() }

    private fun speakingOff() {
        _speaking.value = false
        // Echo of the last words can linger a moment in the room.
        android.os.Handler(context.mainLooper).postDelayed({ if (!_speaking.value) WakeWordService.ownSpeechHasName = false }, 400)
    }

    /** True when बिल्लू's own natural voice is in use (not the phone's). */
    fun naturalVoiceActive() = useNeural && !neural.failed

    fun shutdown() { neural.release(); runCatching { tts?.shutdown() }; tts = null; _status.value = TtsStatus() }

    private fun inCall(): Boolean {
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION
    }

    /** Opens the system screen to install voice data (the user installs; we never download anything). */
    fun installDataIntent(): Intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    companion object {
        private val NAME = Regex("बिल्ल|बिलू")
        /** Makes text friendlier for Hindi TTS: symbols read as words, quotes dropped. */
        fun spokenForm(s: String): String = s.replace("%", " प्रतिशत").replace("×", " गुणा ").replace("÷", " भाग ")
            .replace("−", " घटा ").replace("=", " बराबर ").replace("✓", "").replace(Regex("[‘’“”\"`]"), "")
            .replace(Regex("\\s+"), " ").trim()

        /** Splits at sentence ends so each sentence gets a natural pause. */
        fun sentences(s: String): List<String> =
            s.split(Regex("(?<=[।?!.])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(s) }
    }
}
