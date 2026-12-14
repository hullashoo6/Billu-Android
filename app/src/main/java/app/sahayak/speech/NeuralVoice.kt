package app.sahayak.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.util.LinkedHashMap
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * बिल्लू's natural voice: an on-device neural Hindi voice (Piper "priyamvada", run by sherpa-onnx).
 * Nothing is sent anywhere. Licence of the voice data: CC BY-NC-SA 4.0 — personal, non-commercial
 * use only (see KNOWN_LIMITATIONS / licences in the docs).
 *
 * Cute sound: audio is generated a little slower and played a little faster, which raises the pitch
 * (younger, brighter voice) while keeping a natural speaking pace.
 */
class NeuralVoice(private val context: Context) {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "billu-voice").apply { priority = Thread.NORM_PRIORITY + 1 } }
    @Volatile private var tts: OfflineTts? = null
    @Volatile private var generation = 0L
    @Volatile private var track: AudioTrack? = null
    @Volatile var failed = false
        private set

    // In-memory LRU PCM cache for frequent short confirmations (zero ONNX delay on repeat turns).
    private val clipCache = object : LinkedHashMap<String, FloatArray>(20, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>?): Boolean = size > 16
    }

    /** Loads the model in the background so the first reply is quick. */
    fun prewarm() = worker.execute {
        val t = load() ?: return@execute
        val defaultSpeed = (1.0f / 1.25f).coerceIn(0.4f, 2.5f)
        for (phrase in PREWARM_PHRASES) {
            if (generation > 0L) break
            synthesizeCached(t, phrase, defaultSpeed)
        }
    }

    private fun load(): OfflineTts? {
        tts?.let { return it }
        if (failed) return null
        return try {
            val data = copyEspeakData()
            val local = File(context.filesDir,"voice43/model.onnx")
            val externalPack = context.assets.list(ASSET_DIR)?.contains("model.onnx") == false
            if(externalPack) {
                check(local.length()==63145178L)
                val tokens=File(local.parentFile,"tokens.txt")
                context.assets.open("$ASSET_DIR/tokens.txt").use { src -> tokens.outputStream().use { dst -> src.copyTo(dst) } }
            }
            val prefix=if(externalPack) local.parent!! else ASSET_DIR
            val cfg = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(model = "$prefix/model.onnx", tokens = "$prefix/tokens.txt", dataDir = data.absolutePath,
                        noiseScale = 0.62f, noiseScaleW = 0.8f, lengthScale = 1.0f),
                    numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 3), debug = false, provider = "cpu",
                ),
                maxNumSentences = 1,
            )
            val t0 = SystemClock.elapsedRealtime()
            OfflineTts(assetManager = if(externalPack) null else context.assets, config = cfg).also {
                tts = it
                Log.i(TAG, "voice loaded in ${SystemClock.elapsedRealtime() - t0} ms, rate ${it.sampleRate()}")
            }
        } catch (e: Throwable) {
            Log.w(TAG, "voice load failed: ${e.message}")
            failed = true; null
        }
    }

    /** espeak-ng needs real files; copied once from the APK (about 1 MB). */
    private fun copyEspeakData(): File {
        val dir = File(context.filesDir, "tts-hi/espeak-ng-data")
        val marker = File(dir, ".v1")
        if (marker.exists()) return dir
        dir.deleteRecursively()
        fun copy(asset: String, out: File) {
            val children = context.assets.list(asset).orEmpty()
            if (children.isEmpty()) {
                out.parentFile?.mkdirs()
                context.assets.open(asset).use { i -> out.outputStream().use { o -> i.copyTo(o) } }
            } else children.forEach { copy("$asset/$it", File(out, it)) }
        }
        copy("$ASSET_DIR/espeak-ng-data", dir)
        marker.writeText("1")
        return dir
    }

    private fun synthesizeCached(t: OfflineTts, sentence: String, genSpeed: Float): FloatArray {
        val key = "${sentence}|${(genSpeed * 100f).roundToInt()}"
        synchronized(clipCache) { clipCache[key]?.let { return it } }
        val pcm = t.generate(sentence, 0, genSpeed).samples
        if (sentence.length <= 45 && pcm.isNotEmpty() && pcm.size <= t.sampleRate() * 3) {
            synchronized(clipCache) { clipCache[key] = pcm }
        }
        return pcm
    }

    /**
     * Speaks [sentences] in order. [pitch] > 1 raises the voice (1.25 ≈ cute); [rate] is the
     * perceived speed. Callbacks run on the voice thread.
     */
    fun speak(sentences: List<String>, pitch: Float, rate: Float, onStart: () -> Unit, onPulse: () -> Unit, onDone: (played: Boolean) -> Unit) {
        val my = ++generation
        stopTrack()
        worker.execute {
            val t = load()
            if (t == null || my != generation) { onDone(false); return@execute }
            val baseRate = t.sampleRate()
            val playRate = (baseRate * pitch).toInt().coerceIn(8000, 96000)
            val genSpeed = (rate / pitch).coerceIn(0.4f, 2.5f) // keep the pace natural after raising pitch
            val minBuf = AudioTrack.getMinBufferSize(playRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val at = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(playRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(minBuf, playRate / 5 * 2))
                .setTransferMode(AudioTrack.MODE_STREAM).build()
            track = at
            var written = 0L
            var started = false
            try {
                for (s in sentences) {
                    if (my != generation) break
                    val pcm = synthesizeCached(t, s, genSpeed)
                    if (my != generation) break
                    if (pcm.isEmpty()) { Log.w(TAG, "no audio for a sentence"); if (!started) { failed = true; break } else continue }
                    if (!started) { at.play(); started = true; onStart() }
                    // 60 ms chunks: a loud chunk opens the cat's mouth.
                    val chunk = (baseRate * 0.06).toInt()
                    var i = 0
                    val shorts = ShortArray(chunk)
                    while (i < pcm.size && my == generation) {
                        val n = minOf(chunk, pcm.size - i)
                        var e = 0.0
                        for (k in 0 until n) { val v = pcm[i + k].coerceIn(-1f, 1f); e += v * v; shorts[k] = (v * 32767).toInt().toShort() }
                        if (sqrt(e / n) > 0.045) onPulse()
                        at.write(shorts, 0, n)
                        written += n
                        i += n
                    }
                    // short natural pause between sentences
                    if (my == generation) { val gap = ShortArray((baseRate * 0.16).toInt()); at.write(gap, 0, gap.size); written += gap.size }
                }
                if (started && my == generation) {
                    // wait until the last sample has actually been played
                    val deadline = SystemClock.elapsedRealtime() + 15000
                    while (my == generation && at.playbackHeadPosition < written && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(30)
                }
            } catch (e: Throwable) {
                Log.w(TAG, "speak failed: ${e.message}")
            } finally {
                runCatching { at.stop() }; runCatching { at.release() }
                if (track === at) track = null
                onDone(started)
            }
        }
    }

    fun stop() { generation++; stopTrack() }

    private fun stopTrack() { track?.let { runCatching { it.pause(); it.flush() } } }

    /** Frees the model (≈100 MB RAM) when the app leaves the screen. */
    fun release() {
        stop()
        worker.execute { tts?.let { runCatching { it.release() } }; tts = null }
    }

    companion object {
        private const val TAG = "BilluVoice"
        private const val ASSET_DIR = "tts-hi"
        private val PREWARM_PHRASES = listOf(
            "जी, बोलिए!",
            "मैं सुन रहा हूँ।",
            "समझ नहीं आया।",
            "फिर से बोलिए।",
            "टॉर्च चालू कर दी है।",
            "टॉर्च बंद कर दी है।",
        )
    }
}
