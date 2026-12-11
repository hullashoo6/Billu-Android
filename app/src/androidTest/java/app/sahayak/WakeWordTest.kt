package app.sahayak

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sahayak.speech.WakeWordService
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.StorageService
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Checks the offline wake-word model with real Hindi speech made by the phone's own TTS voice:
 * "बिल्लू" must wake it; ordinary sentences must not. Logged under "SahayakQA".
 */
@RunWith(AndroidJUnit4::class)
class WakeWordTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    private fun loadModel(): Model {
        var m: Model? = null; var err: Exception? = null
        val l = CountDownLatch(1)
        StorageService.unpack(ctx, "model-hi", "model", { m = it; l.countDown() }, { err = it; l.countDown() })
        l.await(120, TimeUnit.SECONDS)
        return m ?: throw AssertionError("model: ${err?.message}")
    }

    private fun tts(): TextToSpeech {
        val l = CountDownLatch(1); var ok = false
        lateinit var t: TextToSpeech
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync {
            t = TextToSpeech(ctx) { s -> ok = s == TextToSpeech.SUCCESS; l.countDown() }
        }
        l.await(15, TimeUnit.SECONDS)
        assumeTrue("no TTS", ok)
        assumeTrue("no Hindi TTS", t.isLanguageAvailable(Locale.forLanguageTag("hi-IN")) >= TextToSpeech.LANG_AVAILABLE)
        t.language = Locale.forLanguageTag("hi-IN")
        return t
    }

    private fun synth(t: TextToSpeech, text: String): File {
        val f = File(ctx.cacheDir, "w${text.hashCode()}.wav")
        val l = CountDownLatch(1)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { l.countDown() }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { l.countDown() }
        })
        t.synthesizeToFile(text, Bundle(), f, "s")
        l.await(20, TimeUnit.SECONDS)
        return f
    }

    /** Reads a PCM16 mono WAV and resamples it to 16 kHz little-endian bytes for Vosk. */
    private fun pcm16k(f: File): ByteArray {
        RandomAccessFile(f, "r").use { r ->
            val all = ByteArray(r.length().toInt()); r.readFully(all)
            fun le32(i: Int) = (all[i].toInt() and 255) or ((all[i + 1].toInt() and 255) shl 8) or ((all[i + 2].toInt() and 255) shl 16) or ((all[i + 3].toInt() and 255) shl 24)
            var p = 12; var rate = 16000; var dataAt = 44; var dataLen = all.size - 44
            while (p + 8 <= all.size) {
                val id = String(all, p, 4); val len = le32(p + 4)
                if (id == "fmt ") rate = le32(p + 12)
                if (id == "data") { dataAt = p + 8; dataLen = minOf(len, all.size - dataAt); break }
                p += 8 + len
            }
            val n = dataLen / 2
            val src = ShortArray(n) { i -> ((all[dataAt + 2 * i].toInt() and 255) or (all[dataAt + 2 * i + 1].toInt() shl 8)).toShort() }
            val outN = (n.toLong() * 16000 / rate).toInt()
            val out = ByteArray(outN * 2 + 32000) // + 1 s of silence so the decoder finishes
            for (i in 0 until outN) {
                val pos = i.toDouble() * rate / 16000; val a = pos.toInt(); val fr = pos - a
                val v = (src[minOf(a, n - 1)] * (1 - fr) + src[minOf(a + 1, n - 1)] * fr).toInt()
                out[2 * i] = v.toByte(); out[2 * i + 1] = (v shr 8).toByte()
            }
            return out
        }
    }

    private fun heard(model: Model, audio: ByteArray): String {
        val rec = Recognizer(model, 16000f, WakeWordService.GRAMMAR)
        val sb = StringBuilder()
        var i = 0
        while (i < audio.size) {
            val len = minOf(3200, audio.size - i)
            if (rec.acceptWaveForm(audio.copyOfRange(i, i + len), len)) sb.append(JSONObject(rec.result).optString("text")).append(' ')
            i += len
        }
        sb.append(JSONObject(rec.finalResult).optString("text"))
        rec.close()
        return sb.toString().trim()
    }

    /**
     * Commands spoken (by the phone's Hindi voice) → our offline model → engine. This is the path
     * used when the phone has no Hindi pack. Logged per sentence; the score is reported honestly.
     */
    @Test fun offlineModelUnderstandsCommands() {
        val model = loadModel()
        val t = tts()
        val engine = (ctx as SahayakApplication).container.engine
        val cases = listOf(
            "टॉर्च जला दो" to "flashlight.on", "टॉर्च बंद करो" to "flashlight.off", "आवाज़ कम करो" to "audio.volume_down",
            "बैटरी कितनी है" to "device.battery_level", "पाँच मिनट का टाइमर लगाओ" to "timer.start", "कैमरा खोलो" to "camera.open",
            "मम्मी को फोन लगाओ" to "calls.contact", "कल सुबह सात बजे का अलार्म लगाओ" to "alarm.set", "अभी कितने बजे हैं" to "device.time",
            "फोन धीमा चल रहा है" to "device.phone_slow", "व्हाट्सएप खोलो" to "apps.open", "ब्राइटनेस बढ़ाओ" to "display.brightness_up",
        )
        var ok = 0
        for ((s, want) in cases) {
            val audio = pcm16k(synth(t, s))
            // Same two readings as the app: free, and limited to बिल्लू's vocabulary; keep the better one.
            fun read(rec: Recognizer): String {
                var i = 0; val sb = StringBuilder()
                while (i < audio.size) { val len = minOf(3200, audio.size - i); if (rec.acceptWaveForm(audio.copyOfRange(i, i + len), len)) sb.append(JSONObject(rec.result).optString("text")).append(' '); i += len }
                sb.append(JSONObject(rec.finalResult).optString("text")); rec.close()
                return sb.toString().replace("[unk]", "").replace(Regex("\\s+"), " ").trim()
            }
            val alts = listOf(read(Recognizer(model, 16000f, app.sahayak.speech.VoskCommandRecognizer.grammar())), read(Recognizer(model, 16000f))).filter { it.isNotBlank() }
            engine.clearPending()
            val heard = alts.maxByOrNull { a -> engine.recognize(a).best.let { if (it.intent.id == "unknown") 0.0 else it.score } } ?: ""
            val got = engine.recognize(heard).best.intent.id
            val pass = got == want; if (pass) ok++
            Log.i("SahayakQA", "cmd «$s» → heard «$heard» → $got ${if (pass) "OK" else "MISS (want $want)"}")
        }
        Log.i("SahayakQA", "offline commands $ok/${cases.size}")
        t.shutdown(); model.close()
        assertTrue("offline commands $ok/${cases.size}", ok >= cases.size / 2)
    }

    @Test fun wakesOnBilluButNotOnOtherSpeech() {
        val model = loadModel()
        val t = tts()
        val wake = listOf("बिल्लू", "बिल्लू, टॉर्च जला दो", "अरे बिल्लू")
        val other = listOf(
            "टॉर्च जला दो", "आज मौसम कैसा है", "मम्मी को फोन लगाओ",
            "बिल्ली दूध पी रही है", "पाँच मिनट का टाइमर लगाओ",
            "बिल्कुल ठीक है", "बोलो क्या हाल है", "हलो कैसे हो", "चलो घर चलते हैं",
        )
        var hits = 0; var falseAlarms = 0
        for (s in wake) { val h = heard(model, pcm16k(synth(t, s))); val ok = WakeWordService.isStrongPartial(h) || WakeWordService.isWakeWord(h); if (ok) hits++
            Log.i("SahayakQA", "wake «$s» → «$h» ${if (ok) "WOKE" else "missed"}") }
        for (s in other) { val h = heard(model, pcm16k(synth(t, s))); val bad = WakeWordService.isStrongPartial(h); if (bad) falseAlarms++
            Log.i("SahayakQA", "other «$s» → «$h» ${if (bad) "FALSE-WAKE" else "ok"}") }
        Log.i("SahayakQA", "wake hits=$hits/${wake.size} falseAlarms=$falseAlarms/${other.size}")
        t.shutdown(); model.close()
        assertTrue("wake hits $hits", hits >= 2)
        assertTrue("false alarms $falseAlarms", falseAlarms == 0)
    }

    // ------------------------------------------------------------------ one breath: "बिल्लू <command>"
    private val oneBreath = listOf("बिल्लू, सेटिंग खोल दो", "बिल्लू टॉर्च जला दो", "बिल्लू बैटरी कितनी है",
        "बिल्लू कैमरा खोलो", "बिल्लू आवाज़ कम करो", "बिल्लू पाँच मिनट का टाइमर लगाओ")

    /** Streams [audio] into a [WakeUtterance] at real-time speed, like the wake-word service does. */
    private fun liveUtterance(audio: ByteArray): app.sahayak.speech.WakeUtterance {
        val u = app.sahayak.speech.WakeUtterance()
        Thread {
            var i = 0
            while (i < audio.size && !u.cancelled) { val len = minOf(3200, audio.size - i); u.write(audio.copyOfRange(i, i + len)); i += len; Thread.sleep(100) }
            u.end()
        }.start()
        return u
    }

    private fun recognizeOneBreath(start: (app.sahayak.speech.WakeUtterance, (app.sahayak.speech.SpeechEvent) -> Unit) -> Unit, label: String): Int {
        val t = tts()
        val engine = (ctx as SahayakApplication).container.engine
        var ok = 0
        for (s in oneBreath) {
            val want = engine.recognize(engine.stripWakeWord(s)).best.intent.id
            val u = liveUtterance(pcm16k(synth(t, s)))
            val l = CountDownLatch(1); var alts: List<String> = emptyList(); var err: String? = null
            val t0 = android.os.SystemClock.elapsedRealtime()
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync {
                start(u) { ev ->
                    when (ev) {
                        is app.sahayak.speech.SpeechEvent.Final -> { alts = ev.alternatives; l.countDown() }
                        is app.sahayak.speech.SpeechEvent.Error -> { err = ev.hindi; l.countDown() }
                        else -> Unit
                    }
                }
            }
            l.await(30, TimeUnit.SECONDS)
            val ms = android.os.SystemClock.elapsedRealtime() - t0
            engine.clearPending()
            val heard = alts.maxByOrNull { a -> engine.recognize(engine.stripWakeWord(a)).best.let { if (it.intent.id == "unknown") 0.0 else it.score } } ?: ""
            val got = engine.recognize(engine.stripWakeWord(heard)).best.intent.id
            // A leading "नहीं" would be the misheard name and could read as "don't": not acceptable.
            val pass = got == want && want != "unknown" && !heard.startsWith("नहीं") && !heard.startsWith("नही"); if (pass) ok++
            Log.i("SahayakQA", "$label «$s» → heard «$heard» (${ms} ms${err?.let { ", error $it" } ?: ""}) → $got ${if (pass) "OK" else "MISS (want $want)"}")
        }
        Log.i("SahayakQA", "$label one-breath $ok/${oneBreath.size}")
        t.shutdown()
        return ok
    }

    /** Own offline model reading a wake-word capture: the words after "बिल्लू" must not be lost. */
    @Test fun oneBreathWithOwnModel() {
        val rec = app.sahayak.speech.VoskCommandRecognizer(ctx)
        val ok = recognizeOneBreath({ u, cb -> rec.startFrom(u, cb) }, "own-model")
        assertTrue("one-breath own model $ok/${oneBreath.size}", ok >= oneBreath.size / 2)
    }

    /** The app's real path: phone recogniser with the capture as its audio source (Android 13+), else own model. */
    @Test fun oneBreathWithAppPath() {
        val input = app.sahayak.speech.SpeechInput(ctx)
        val l = CountDownLatch(1)
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync { input.checkHindiSupport { st -> Log.i("SahayakQA", "status $st"); l.countDown() } }
        l.await(15, TimeUnit.SECONDS)
        val ok = recognizeOneBreath({ u, cb -> input.startFrom(u, false, cb) }, "app-path")
        assertTrue("one-breath app path $ok/${oneBreath.size}", ok >= oneBreath.size / 2)
    }
}
