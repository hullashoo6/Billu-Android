package app.sahayak.speech

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import app.sahayak.engine.matching.KnownApps
import app.sahayak.engine.number.HindiNumbers
import app.sahayak.engine.text.Lexicon
import app.sahayak.engine.text.TextNormalizer
import kotlin.math.log10
import android.os.Handler
import android.os.Looper
import android.util.Log
import app.sahayak.engine.result.ErrorCode
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.StorageService

/**
 * The app's own offline Hindi model (Vosk small Hindi), shared by the wake word and by
 * command recognition. Loaded on first use; freed when nobody needs it (e.g. screen off).
 */
object VoskModelHolder {
    private val main = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var loading = false
    private val waiting = ArrayList<(Model?) -> Unit>()
    private var users = 0

    /** Gets the model (loading it if needed) on the main thread. Pair every call with [release]. */
    fun acquire(context: Context, cb: (Model?) -> Unit) = main.post {
        users++
        model?.let { cb(it); return@post }
        waiting += cb
        if (loading) return@post
        loading = true
        StorageService.unpack(context.applicationContext, "model-hi", "model", { m ->
            loading = false; model = m
            val ws = waiting.toList(); waiting.clear(); ws.forEach { it(m) }
        }, { e ->
            loading = false; Log.w("BilluVosk", "model load failed: ${e.message}")
            val ws = waiting.toList(); waiting.clear(); ws.forEach { it(null) }
        })
    }

    fun release() = main.post {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0 && !loading) { model?.let { runCatching { it.close() } }; model = null }
    }
}

/**
 * Hindi command recognition with the bundled offline model. Used when the phone's own
 * recogniser has no Hindi pack (or is missing), so speaking always works without internet.
 *
 * One microphone stream feeds two recognisers:
 *  - a free one (any Hindi word, needed for names and message text), and
 *  - one limited to बिल्लू's own vocabulary (commands, numbers, app names), which fixes most
 *    near-misses ("आवास" → "आवाज़", "तेरी" → "बैटरी").
 * Both readings are returned as alternatives; the ViewModel keeps the one the engine understands best.
 */
class VoskCommandRecognizer(private val context: Context) {
    @Volatile private var running = false
    private var thread: Thread? = null
    private var holding = false
    private var session = 0L
    private val main = Handler(Looper.getMainLooper())

    @SuppressLint("MissingPermission") // the caller checks RECORD_AUDIO before starting
    fun start(onEvent: (SpeechEvent) -> Unit) {
        stop()
        val my = ++session
        holding = true
        onEvent(SpeechEvent.Partial("…"))
        VoskModelHolder.acquire(context) { model ->
            if (my != session) return@acquire
            if (model == null) {
                onEvent(SpeechEvent.Error(ErrorCode.OFFLINE_RECOGNITION_UNAVAILABLE, "आवाज़ पहचानने वाला मॉडल खुल नहीं पाया। लिखकर बताइए।"))
                onEvent(SpeechEvent.Ended); stop(); return@acquire
            }
            running = true
            val post: (SpeechEvent) -> Unit = { ev -> main.post { if (my == session) onEvent(ev) } }
            thread = Thread({ listen(model, my, post) }, "billu-asr").also { it.start() }
            onEvent(SpeechEvent.Ready)
        }
    }

    private fun listen(model: org.vosk.Model, my: Long, post: (SpeechEvent) -> Unit) {
        val free = Recognizer(model, RATE)
        val biased = runCatching { Recognizer(model, RATE, grammar()) }.getOrNull()
        val min = AudioRecord.getMinBufferSize(RATE.toInt(), AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = runCatching { AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE.toInt(), AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 6400) * 2) }.getOrNull()
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            post(SpeechEvent.Error(ErrorCode.EXECUTION_FAILED, "माइक खुल नहीं पाया। थोड़ी देर बाद फिर कोशिश कीजिए।")); post(SpeechEvent.Ended)
            free.close(); biased?.close(); rec?.release(); return
        }
        val buf = ByteArray(3200) // 100 ms
        val started = SystemClock.elapsedRealtime()
        var heard = false
        var lastPartial = ""
        var freeText = ""; var biasedText = ""
        try {
            rec.startRecording()
            while (running && my == session) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) continue
                var rms = 0.0
                for (i in 0 until n / 2) { val v = ((buf[2 * i].toInt() and 255) or (buf[2 * i + 1].toInt() shl 8)).toShort().toDouble(); rms += v * v }
                post(SpeechEvent.Level((10 * log10(rms / (n / 2) + 1) - 40).toFloat()))
                biased?.acceptWaveForm(buf, n)
                if (free.acceptWaveForm(buf, n)) {
                    freeText = text(free.result, "text")
                    if (freeText.isNotBlank()) break       // end of the spoken sentence
                } else {
                    val p = text(free.partialResult, "partial")
                    if (p.isNotBlank()) { heard = true; if (p != lastPartial) { lastPartial = p; post(SpeechEvent.Partial(p)) } }
                }
                val elapsed = SystemClock.elapsedRealtime() - started
                if (!heard && elapsed > 7000) break
                if (elapsed > 15000) break
            }
            if (freeText.isBlank()) freeText = text(free.finalResult, "text")
            biasedText = biased?.let { text(it.finalResult, "text").replace("[unk]", "").replace(Regex("\\s+"), " ").trim() } ?: ""
        } finally {
            runCatching { rec.stop() }; rec.release(); free.close(); biased?.close()
        }
        if (my != session) return
        val alts = listOf(biasedText, freeText).filter { it.isNotBlank() }.distinct()
        if (alts.isEmpty()) post(SpeechEvent.Error(ErrorCode.SPEECH_RECOGNITION_TIMEOUT, "कुछ सुनाई नहीं दिया। माइक दबाकर फिर बोलिए।"))
        else post(SpeechEvent.Final(alts, my))
        post(SpeechEvent.Ended)
        main.post { if (my == session) releaseModel() }
    }

    fun stop() {
        session++
        running = false
        thread = null
        releaseModel()
    }

    private fun releaseModel() { if (holding) { holding = false; VoskModelHolder.release() } }

    private fun text(json: String?, key: String) = runCatching { JSONObject(json ?: "{}").optString(key) }.getOrDefault("").trim()

    companion object {
        private const val RATE = 16000f
        /** बिल्लू's own words; built once. Words missing from the model are skipped by Vosk. */
        private val GRAMMAR by lazy {
            val words = (Lexicon.vocabulary() + HindiNumbers.vocabulary() +
                KnownApps.all.flatMap { it.hindiName.split(' ') + it.aliases.flatMap { a -> a.split(' ') } })
                .filter { it.isNotBlank() && TextNormalizer.isDevanagari(it) && !it.contains('"') }
                .toSortedSet()
            words.joinToString(",", "[", ",\"[unk]\"]") { "\"$it\"" }
        }
        fun grammar(): String = GRAMMAR
    }
}
