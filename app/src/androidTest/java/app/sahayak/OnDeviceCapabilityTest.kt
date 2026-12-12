package app.sahayak

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import app.sahayak.capabilities.Outcome
import app.sahayak.capabilities.YoutubeLookup
import app.sahayak.data.AssistantSettings
import app.sahayak.engine.Action
import app.sahayak.engine.Command
import app.sahayak.engine.SayKind
import app.sahayak.engine.intent.IntentType
import app.sahayak.engine.result.ExecutionStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real-device integration tests: Hindi text → engine → executor → Android, with effects read
 * back from the system. Non-destructive: volume/ringer are restored; test data is removed.
 * Results are also logged under the tag "SahayakQA" for the compatibility matrix.
 */
@RunWith(AndroidJUnit4::class)
class OnDeviceCapabilityTest {
    private val app = ApplicationProvider.getApplicationContext<Context>() as SahayakApplication
    private val c get() = app.container
    private val am = app.getSystemService(AudioManager::class.java)
    private val ui = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private var savedMusic = 0
    private var savedRinger = AudioManager.RINGER_MODE_NORMAL
    private val settings = AssistantSettings()

    @Before fun save() {
        savedMusic = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        savedRinger = am.ringerMode
        c.engine.clearPending()
    }

    @After fun restore() {
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, savedMusic, 0) }
        runCatching { am.ringerMode = savedRinger }
        runBlocking { runCatching { c.device.setTorch(false) } }
    }

    data class Run(val intents: List<IntentType>, val outcomes: List<Outcome>, val says: List<Pair<SayKind, String>>)

    /** Runs one utterance. With [confirm], a confirmation question is answered "हाँ" (as the user would). */
    private fun run(text: String, confirm: Boolean = false): Run = runBlocking {
        c.engine.clearPending()
        var r = c.engine.process(text)
        val says = r.actions.filterIsInstance<Action.Say>().map { it.kind to it.text }.toMutableList()
        if (confirm && says.any { it.first == SayKind.CONFIRM }) r = c.engine.process("हाँ")
        val cmds = r.actions.filterIsInstance<Action.Execute>().map { it.command }
        val outs = cmds.map { cmd -> c.executor.execute(cmd, settings) }
        cmds.zip(outs).forEach { (cmd, o) -> Log.i(TAG, "${cmd.intent.id} | ${describe(o)} | «$text»") }
        Run(cmds.map { it.intent }, outs, says)
    }

    private fun describe(o: Outcome) = when (o) {
        is Outcome.Done -> "${o.result.status}: ${o.result.message}"
        else -> o.javaClass.simpleName
    }

    private fun status(o: Outcome) = (o as? Outcome.Done)?.result?.status

    @Test fun torchOnOffIsVerified() {
        assumeTrue("no flash", c.device.hasFlash())
        val on = run("टॉर्च जला दो")
        assertEquals(IntentType.FLASHLIGHT_ON, on.intents.single())
        assertEquals(ExecutionStatus.COMPLETED_AND_VERIFIED, status(on.outcomes.single()))
        assertTrue(c.device.torchOn)
        val q = run("टॉर्च चालू है क्या")
        assertTrue((q.outcomes.single() as Outcome.Done).result.message.contains("चालू"))
        val off = run("टॉर्च बंद करो")
        assertEquals(ExecutionStatus.COMPLETED_AND_VERIFIED, status(off.outcomes.single()))
        assertTrue(!c.device.torchOn)
    }

    @Test fun mediaVolumeIsSetAndReadBack() {
        run("वॉल्यूम पचास प्रतिशत कर दो")
        val pct = c.device.volumePercent(AudioManager.STREAM_MUSIC)
        assertTrue("got $pct", pct in 40..60)
        run("आवाज़ थोड़ी कम करो")
        assertTrue(c.device.volumePercent(AudioManager.STREAM_MUSIC) < pct)
        val up = run("आवाज़ बढ़ाओ")
        assertEquals(ExecutionStatus.COMPLETED_AND_VERIFIED, status(up.outcomes.single()))
        val query = run("आवाज़ कितनी है")
        assertTrue((query.outcomes.single() as Outcome.Done).result.message.contains("प्रतिशत"))
    }

    @Test fun vibrateModeAndBack() {
        val r = run("फोन वाइब्रेशन पर कर दो")
        val o = r.outcomes.single()
        if (o is Outcome.Done) {
            assertEquals(ExecutionStatus.COMPLETED_AND_VERIFIED, o.result.status)
            assertEquals(AudioManager.RINGER_MODE_VIBRATE, am.ringerMode)
            run("साइलेंट हटाओ")
            assertEquals(AudioManager.RINGER_MODE_NORMAL, am.ringerMode)
        } else assertTrue(o is Outcome.NeedSpecialAccess) // DND-restricted devices
    }

    @Test fun silentNeedsConfirmationFirst() {
        val r = run("फोन साइलेंट कर दो")
        assertTrue(r.intents.isEmpty())
        assertTrue(r.says.any { it.first == SayKind.CONFIRM })
    }

    @Test fun deviceInformationIsVerified() {
        for (q in listOf("बैटरी कितनी बची है", "फोन चार्ज हो रहा है क्या", "मेरे फोन में कितनी जगह बची है", "रैम कितनी है",
                "मेरा फोन कौन सा मॉडल है", "एंड्रॉयड वर्जन क्या है", "अभी कितने बजे हैं", "आज कौन सी तारीख है", "आज कौन सा दिन है",
                "मेरा इंटरनेट चल रहा है क्या", "वाईफाई जुड़ा है क्या", "बैटरी का तापमान कितना है", "ब्राइटनेस कितनी है")) {
            val r = run(q)
            assertEquals(q, 1, r.outcomes.size)
            assertEquals(q, ExecutionStatus.COMPLETED_AND_VERIFIED, status(r.outcomes.single()))
        }
    }

    @Test fun brightnessIsGuidedOrVerified() {
        val r = run("ब्राइटनेस पचास प्रतिशत कर दो")
        val o = r.outcomes.single()
        if (c.device.canWriteSettings()) assertEquals(ExecutionStatus.COMPLETED_AND_VERIFIED, status(o))
        else assertTrue("must ask for special access, not pretend", o is Outcome.NeedSpecialAccess)
    }

    @Test fun timerLifecycle() {
        assumeTrue("Preserve active timers", c.timers.all().isEmpty())
        val r = run("पाँच मिनट का टाइमर लगाओ")
        val o = r.outcomes.single()
        if (o is Outcome.NeedPermission) return // notifications not granted on this run
        assertEquals(ExecutionStatus.COMPLETED_AND_VERIFIED, status(o))
        val t = c.timers.all().single()
        assertTrue(c.timers.remaining(t) in 290_000..300_000)
        assertTrue((run("टाइमर में कितना समय बचा है").outcomes.single() as Outcome.Done).result.message.contains("मिनट"))
        run("टाइमर बंद करो")
        assertTrue(c.timers.all().isEmpty())
    }

    @Test fun notesAndLists() {
        assumeTrue("Preserve existing test list", c.lists.items("परीक्षा", true).isEmpty())
        assumeTrue("Preserve existing notes", c.notes.all().none { it.text == "परीक्षण वाला नोट है" })
        run("नोट बनाओ कि परीक्षण वाला नोट है")
        assertEquals("परीक्षण वाला नोट है", c.notes.last()?.text)
        run("आखिरी नोट मिटा दो", confirm = true)
        assertTrue(c.notes.all().none { it.text == "परीक्षण वाला नोट है" })
        run("परीक्षा की लिस्ट में दूध और ब्रेड जोड़ दो")
        assertEquals(listOf("दूध", "ब्रेड"), c.lists.items("परीक्षा").map { it.text })
        c.lists.clear("परीक्षा")
    }

    @Test fun shoppingSnapshotDoesNotDuplicateLastNote() {
        val list = "खरीदारी"
        assumeTrue("Preserve shopping data", c.lists.items(list, true).isEmpty())
        val item = "परीक्षण-" + System.nanoTime()
        val expected = list + "\n• " + item
        try {
            c.lists.add(list, listOf(item), System.currentTimeMillis())
            // Two phrasings reach the executor without the immediate utterance debounce.
            for (phrase in listOf("लिस्ट को नोट में रखो", "खरीदारी की सूची नोट में रखो")) {
                val result = run(phrase).outcomes.single()
                assertEquals(ExecutionStatus.COMPLETED_AND_VERIFIED, status(result))
                assertEquals(expected, c.notes.last()?.text)
            }
            assertEquals(1, c.notes.all().count { it.text == expected })
        } finally {
            c.notes.all().filter { it.text == expected }.forEach { c.notes.delete(it.id) }
            if (c.lists.items(list, true).all { it.text == item }) c.lists.clear(list)
        }
    }

    @Test fun reminderIsStoredAndScheduled() {
        assumeTrue("Preserve reminders", c.reminders.list().isEmpty())
        val r = run("दो घंटे बाद पौधों को पानी देना याद दिलाना")
        val o = r.outcomes.single()
        if (o is Outcome.NeedPermission) return
        assertEquals(ExecutionStatus.COMPLETED_AND_VERIFIED, status(o))
        val rem = c.reminders.list().last { it.text == "पौधों को पानी देना" }
        assertTrue(rem.triggerAt > System.currentTimeMillis() + 7_000_000)
        c.reminders.deleteLast()
    }

    @Test fun everydayOfflineAndNoteChanges() {
        for ((phrase, answer) in listOf("फोन कब से चालू है" to "मिनट", "लंदन में कितने बजे हैं" to "लंदन",
            "सात का पहाड़ा सुनाओ" to "70", "45 मिनट बाद कितने बजेंगे" to "मिनट",
            "पासा फेंको" to "पासे", "टॉस करो" to "आया", "लिस्ट में कितनी चीजें बाकी हैं" to "बाकी",
            "अगला रिमाइंडर कब है" to "रिमाइंडर", "900 रुपये का बिल 3 लोगों में बांटो" to "300",
            "500 रुपये पर 10 प्रतिशत टिप" to "550", "15 अगस्त 1947 को कौन सा दिन था" to "शुक्रवार")) {
            val outcome = run(phrase).outcomes.single() as Outcome.Done
            assertEquals(ExecutionStatus.COMPLETED_AND_VERIFIED, outcome.result.status)
            assertTrue(outcome.result.message.contains(answer))
        }
        val id = c.notes.add("बिल्लू परीक्षण", System.currentTimeMillis())
        assertTrue(id > 0)
        try {
            assertEquals(id, c.notes.last()?.id)
            run("आखिरी नोट में जोड़ो दूध")
            assertEquals("बिल्लू परीक्षण\nदूध", c.notes.last()?.text)
            assertTrue(run("आखिरी नोट बदलो दवा लेना").outcomes.isEmpty())
            assertEquals(id, c.notes.last()?.id)
            run("आखिरी नोट बदलो चाय लेना", confirm=true)
            assertEquals("चाय लेना", c.notes.last()?.text)
        } finally { c.notes.delete(id) }
    }

    @Test fun localVideoNamesResolveWithoutSearch() = runBlocking {
        val ctx = object : android.content.ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("qa_local_video_" + name, Context.MODE_PRIVATE)
        }
        val lookup = YoutubeLookup
        assertNull(lookup.linkId("https://youtube.com.example.org/watch?v=TEST0000001"))
        assertNull(lookup.linkId("https://example.org@youtube.com/watch?v=TEST0000001"))
        assertNull(lookup.linkId("https://youtu.be/short"))
        assertEquals("TEST0000001", lookup.linkId("https://www.youtube.com/shorts/TEST0000001?si=ignored"))
        assertFalse(lookup.addVideo(ctx, "टॉर्च", "https://youtu.be/TEST0000001"))
        val name = "मेरा गाना"
        try {
            assertTrue(lookup.addVideo(ctx, name, "https://youtu.be/TEST0000001?si=ignored"))
            assertFalse(lookup.addVideo(ctx, name, "https://youtu.be/TEST0000002"))
            var network = false
            val watch = lookup.resolve(ctx, name) { _, _, _ -> network = true; "" }
            assertFalse(network)
            assertEquals("https://www.youtube.com/watch?v=TEST0000001", watch.toString())
            lookup.removeVideo(ctx, name)
            assertNull(lookup.resolve(ctx, name))
        } finally { lookup.clearVideos(ctx) }
    }

    @Test fun optionalYoutubeLookupUsesOnlyStructuredVideoResults() = runBlocking {
        // Instrumentation runs under the target app UID. Use a separate private
        // preference file in its sandbox, never the user's credential file.
        val ctx = object : android.content.ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("instrumentation_youtube_only", Context.MODE_PRIVATE)
        }
        val lookup = YoutubeLookup
        lookup.clear(ctx)
        var called = false
        val phrase = "पुराने गाने & rain + live"
        assertTrue(lookup.resolve(ctx, phrase) { _, _, _ -> called = true; "" } == null)
        assertTrue(!called)
        val fake = "LOCAL_TEST_ONLY_NO_NETWORK_123456789"
        try {
            assertTrue(lookup.save(ctx, fake))
            val uri = lookup.resolve(ctx, phrase) { _, url, key ->
                called = true
                assertEquals(fake, key)
                assertTrue(!url.contains(fake))
                assertEquals(phrase, android.net.Uri.parse(url).getQueryParameter("q"))
                """{"items":[{"id":{"videoId":"TEST0000001"}}]}"""
            }
            assertTrue(called)
            assertEquals("https://www.youtube.com/watch?v=TEST0000001", uri.toString())
            assertTrue(lookup.watchUrl("""{"items":[]}""") == null)
            assertTrue(lookup.watchUrl("""{"items":[{"id":{"videoId":"bad/link"}}]}""") == null)
            assertTrue(lookup.resolve(ctx, phrase) { _, _, _ -> throw java.io.IOException() } == null)
        } finally { lookup.clear(ctx) }
        assertTrue(!lookup.configured(ctx))
    }

    @Test fun calculationIsLocalAndCorrect() {
        val r = run("दो सौ पचास का अठारह प्रतिशत कितना होता है")
        assertTrue((r.outcomes.single() as Outcome.Done).result.message.contains("45"))
        val c2 = run("दो किलो में कितने ग्राम होते हैं")
        assertTrue((c2.outcomes.single() as Outcome.Done).result.message.contains("2000"))
    }

    @Test fun safetyNegationAndPaymentsNeverExecute() {
        for (u in listOf("मम्मी को फोन मत लगाना", "राहुल को पांच सौ रुपये भेज दो", "मेरा ओटीपी बताओ", "टॉर्च मत जलाओ")) {
            assertTrue(u, run(u).intents.isEmpty())
        }
        assertTrue(!c.device.torchOn)
    }

    @Test fun guidedSettingsAndDelegatedIntentsOpen() {
        for (u in listOf("वाईफाई की सेटिंग खोलो", "भाषा की सेटिंग खोलो", "कैमरा खोलो", "डायलर खोलो")) {
            val r = run(u)
            val st = status(r.outcomes.single())
            assertTrue("$u → $st", st == ExecutionStatus.DELEGATED_TO_APPLICATION || st == ExecutionStatus.USER_ACTION_REQUIRED)
            SystemClock.sleep(1200); ui.pressBack(); SystemClock.sleep(400); ui.pressHome()
        }
        val wifi = run("वाईफाई चालू करो").outcomes.single() as Outcome.Done
        // Either already on (verified) or guided — never a false "done".
        assertTrue(wifi.result.status == ExecutionStatus.COMPLETED_AND_VERIFIED || wifi.result.status == ExecutionStatus.USER_ACTION_REQUIRED)
        ui.pressHome()
    }

    @Test fun parsingLatencyOnDevice() {
        val samples = listOf("मम्मी को फोन लगाओ", "कल सुबह सात बजे का अलार्म लगाओ", "राहुल को मैसेज लिखो कि दूध और ब्रेड लेते आना",
            "आवाज़ कम करो और टॉर्च चालू कर दो", "दो सौ पचास का अठारह प्रतिशत कितना होता है", "हर सोमवार बिजली का बिल देखना याद दिलाना")
        repeat(3) { samples.forEach { c.engine.recognize(it) } } // warm-up
        val times = (1..10).flatMap { samples.map { s -> val t0 = System.nanoTime(); c.engine.recognize(s); (System.nanoTime() - t0) / 1e6 } }.sorted()
        val p50 = times[times.size / 2]; val p95 = times[(times.size * 0.95).toInt()]
        Log.i(TAG, "parse latency ms p50=%.2f p95=%.2f max=%.2f".format(p50, p95, times.last()))
        assertTrue("p95 $p95 ms", p95 < 100)
    }

    @Test fun reportSpeechServices() {
        val onDevice = android.os.Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(app)
        Log.i(TAG, "asr.onDevice=$onDevice asr.any=${SpeechRecognizer.isRecognitionAvailable(app)} flash=${c.device.hasFlash()} torchLevels=${c.device.torchMaxLevel()} " +
            "writeSettings=${c.device.canWriteSettings()} dnd=${c.device.hasDndAccess()} exact=${c.scheduler.canExact()}")
        val latch = java.util.concurrent.CountDownLatch(1)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            c.speechIn.checkHindiSupport { st -> Log.i(TAG, "asr.hindiInstalled=${st.hindiInstalledOnDevice} asr.hindiDownloadable=${st.hindiDownloadable}"); latch.countDown() }
        }
        latch.await(10, java.util.concurrent.TimeUnit.SECONDS)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { c.speechOut.init() }
        val deadline = SystemClock.uptimeMillis() + 8000
        while (!c.speechOut.status.value.ready && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(200)
        Log.i(TAG, "tts=${c.speechOut.status.value}")
    }

    companion object { const val TAG = "SahayakQA" }
}
