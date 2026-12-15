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

    fun start(onEvent: (SpeechEvent) -> Unit) = begin(onEvent, null)

    /** Recognises a request captured by the wake word ("बिल्लू …") instead of opening the microphone. */
    fun startFrom(u: WakeUtterance, onEvent: (SpeechEvent) -> Unit) = begin(onEvent, u)

    private fun begin(onEvent: (SpeechEvent) -> Unit, source: WakeUtterance?) {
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
            thread = Thread({ listen(model, my, post, source) }, "billu-asr").also { it.start() }
            onEvent(SpeechEvent.Ready)
        }
    }

    /**
     * [source] null = the microphone (ends at the first pause after speech).
     * [source] set = a request already being captured by the wake word: it is read to its end,
     * and a pause after "बिल्लू" does not end it (segments are joined).
     */
    @SuppressLint("MissingPermission") // the caller checks RECORD_AUDIO before starting
    private fun listen(model: org.vosk.Model, my: Long, post: (SpeechEvent) -> Unit, source: WakeUtterance?) {
        val free = Recognizer(model, RATE)
        val biased = runCatching { Recognizer(model, RATE, if (source != null) GRAMMAR_WITH_WAKE else grammar()) }.getOrNull()
        val reader = source?.reader()
        val rec = if (reader != null) null else {
            val min = AudioRecord.getMinBufferSize(RATE.toInt(), AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val r = runCatching { AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE.toInt(), AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 6400) * 2) }.getOrNull()
            if (r == null || r.state != AudioRecord.STATE_INITIALIZED) {
                post(SpeechEvent.Error(ErrorCode.EXECUTION_FAILED, "माइक खुल नहीं पाया। थोड़ी देर बाद फिर कोशिश कीजिए।")); post(SpeechEvent.Ended)
                free.close(); biased?.close(); r?.release(); return
            }
            r
        }
        val pcm = ByteArray(480000)
        var used=0
        val buf = ByteArray(3200) // 100 ms
        val started = SystemClock.elapsedRealtime()
        var heard = false
        var lastPartial = ""
        val freeSegs = ArrayList<String>(); val biasedSegs = ArrayList<String>()
        try {
            rec?.startRecording()
            while (running && my == session) {
                val n = if (reader != null) reader.read(buf) else rec!!.read(buf, 0, buf.size)
                if (n < 0) break          // end of the wake-word request
                if (n == 0) { if (SystemClock.elapsedRealtime() - started > 15000) break; continue }
                if(used+n<=pcm.size)buf.copyInto(pcm,used,0,n)
                used+=n
                var rms = 0.0
                for (i in 0 until n / 2) { val v = ((buf[2 * i].toInt() and 255) or (buf[2 * i + 1].toInt() shl 8)).toShort().toDouble(); rms += v * v }
                post(SpeechEvent.Level((10 * log10(rms / (n / 2) + 1) - 40).toFloat()))
                if (biased != null && biased.acceptWaveForm(buf, n)) clean(text(biased.result, "text")).takeIf { it.isNotBlank() }?.let { biasedSegs += it }
                if (free.acceptWaveForm(buf, n)) {
                    val seg = text(free.result, "text")
                    if (seg.isNotBlank()) {
                        freeSegs += seg
                        if (reader == null) break       // microphone: end of the spoken sentence
                    }
                } else {
                    val p = (freeSegs + text(free.partialResult, "partial")).joinToString(" ").trim()
                    if (p.isNotBlank()) { heard = true; if (p != lastPartial) { lastPartial = p; post(SpeechEvent.Partial(p)) } }
                }
                val elapsed = SystemClock.elapsedRealtime() - started
                if (reader == null && !heard && elapsed > 7000) break
                if (elapsed > 15000) break
            }
            text(free.finalResult, "text").takeIf { it.isNotBlank() }?.let { freeSegs += it }
            biased?.let { b -> clean(text(b.finalResult, "text")).takeIf { it.isNotBlank() }?.let { biasedSegs += it } }
        } finally {
            rec?.let { runCatching { it.stop() }; it.release() }; free.close(); biased?.close()
            source?.cancel() // we have what we need: the wake-word capture may stop
        }
        val freeText = freeSegs.joinToString(" ").trim().let { if (source != null) dropMisheardWake(it) else it }
        val biasedText = biasedSegs.joinToString(" ").trim().let { if (source != null) dropMisheardWake(it) else it }
        val baseline=clarifyTrick(model,pcm,used,listOf(biasedText,freeText).filter { it.isNotBlank() }.distinct())
        val proposed=try {
            if(my==session && app.sahayak.ui.Guard.needsSecondPass(freeText)) {
                app.sahayak.ui.Vaani.hear(context,pcm,used)
            } else null
        } finally { pcm.fill(0) }
        if (my != session) return
        // Limit the initial comparison to fresh, read-only questions.
        val alts=if(proposed!=null) listOf(proposed)+baseline else baseline
        if (alts.isEmpty()) post(SpeechEvent.Error(ErrorCode.SPEECH_RECOGNITION_TIMEOUT, "कुछ सुनाई नहीं दिया। माइक दबाकर फिर बोलिए।"))
        else post(SpeechEvent.Final(alts, my, proposed!=null))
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

    private fun clean(s: String) = s.replace("[unk]", "").replace(Regex("\\s+"), " ").trim()

    private fun text(json: String?, key: String) = runCatching { JSONObject(json ?: "{}").optString(key) }.getOrDefault("").trim()

    companion object {
        private const val RATE = 16000f
        /** बिल्लू's own words; built once. Words missing from the model are skipped by Vosk. */
        private val GRAMMAR by lazy {
            val words = (Lexicon.vocabulary() + app.sahayak.ui.BilluDialogue.vocabulary + HindiNumbers.vocabulary() +
                KnownApps.all.flatMap { it.hindiName.split(' ') + it.aliases.flatMap { a -> a.split(' ') } })
                .filter { it.isNotBlank() && TextNormalizer.isDevanagari(it) && !it.contains('"') }
                .toSortedSet()
            words.joinToString(",", "[", ",\"[unk]\"]") { "\"$it\"" }
        }
        fun grammar(): String = GRAMMAR
        // Re-listen only to ambiguous single words. This pass cannot create device commands.
        internal fun clarifyTrick(model: Model, pcm:ByteArray, used:Int, alts:List<String>):List<String> {
            if (alts.isEmpty() || alts.first() !in setOf("जांचो","जाँचो","नाचों","नाचो","नाच")
                || alts.any { " " in it || it in setOf("मत","नहीं","नही","बंद","रुको") } || used<=0) return alts
            if (alts.first() in setOf("नाच","नाचो")) return alts
            val heard=runCatching {
                Recognizer(model,16000f,"""["नाच","नाचो","नाच ओ","ना चो","नाचा","डांस","दौड़","रुको","बंद","मत","[unk]"]""").use {
                    it.acceptWaveForm(pcm,used)
                    JSONObject(it.finalResult).optString("text").trim()
                }
            }.getOrNull()
            return if (heard in setOf("नाच","नाचो","नाच ओ","ना चो","नाचा","डांस")) listOf("नाचो")+alts else alts
        }

        private val WAKE_WORDS = listOf("बिल्लू", "बिल्लु", "बिलू", "बिल्लो")
        /** For audio that starts with the wake word: the vocabulary reading also knows "बिल्लू". */
        private val GRAMMAR_WITH_WAKE by lazy { GRAMMAR.removePrefix("[").let { "[" + WAKE_WORDS.joinToString(",") { w -> "\"$w\"" } + "," + it } }

        /**
         * The free model does not know the word "बिल्लू" and writes it as something else — on device
         * "नहीं …", "नई यू …", "बिल्ली …". Audio from the wake word always starts with the name, so such a
         * leading word is the misheard name, never a real "नहीं" (which would wrongly read as "don't").
         */
        fun dropMisheardWake(text: String): String {
            val t = text.split(' ').filter { it.isNotBlank() }.toMutableList()
            var i = 0
            if (t.isNotEmpty() && t[0] in setOf("अरे", "हे", "ओ")) i = 1
            if (i < t.size && (t[i] in WAKE_WORDS || t[i] in MISHEARD_WAKE)) {
                i++
                if (i < t.size && t[i] in setOf("यू", "ऊ", "लू")) i++
            }
            return t.drop(i).joinToString(" ")
        }
        private val MISHEARD_WAKE = setOf("नहीं", "नही", "नई", "बिल्ली", "बिल", "बिल्ला", "विल्लू", "बिलु")
    }
}
