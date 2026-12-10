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

    @Test fun wakesOnBilluButNotOnOtherSpeech() {
        val model = loadModel()
        val t = tts()
        val wake = listOf("बिल्लू", "बिल्लू, टॉर्च जला दो", "अरे बिल्लू")
        val other = listOf("टॉर्च जला दो", "आज मौसम कैसा है", "मम्मी को फोन लगाओ", "बिल्ली दूध पी रही है", "पाँच मिनट का टाइमर लगाओ")
        var hits = 0; var falseAlarms = 0
        for (s in wake) { val h = heard(model, pcm16k(synth(t, s))); val ok = WakeWordService.isWakeWord(h); if (ok) hits++
            Log.i("SahayakQA", "wake «$s» → «$h» ${if (ok) "WOKE" else "missed"}") }
        for (s in other) { val h = heard(model, pcm16k(synth(t, s))); val bad = WakeWordService.isWakeWord(h); if (bad) falseAlarms++
            Log.i("SahayakQA", "other «$s» → «$h» ${if (bad) "FALSE-WAKE" else "ok"}") }
        Log.i("SahayakQA", "wake hits=$hits/${wake.size} falseAlarms=$falseAlarms/${other.size}")
        t.shutdown(); model.close()
        assertTrue("wake hits $hits", hits >= 2)
        assertTrue("false alarms $falseAlarms", falseAlarms <= 1)
    }
}
