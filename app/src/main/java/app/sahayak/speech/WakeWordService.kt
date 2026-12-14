package app.sahayak.speech

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import app.sahayak.R
import app.sahayak.character.BilluAudioEffects
import app.sahayak.SahayakApplication
import app.sahayak.ui.QuickAssistActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import kotlin.math.sqrt

/**
 * Listens for the wake word "बिल्लू" — only while the phone is unlocked with the screen on.
 *
 * - Fully offline: a small Vosk Hindi model restricted to a tiny grammar, so only the wake
 *   word (and a garbage class) can ever be recognised. Audio never leaves this process and
 *   nothing is stored.
 * - One breath: "बिल्लू, सेटिंग खोल दो" works without a pause. The microphone is NOT released
 *   when the wake word is heard: the last ~1.5 s (rolling buffer) plus everything said next is
 *   streamed to the command recogniser as a [WakeUtterance] until the speaker stops.
 * - Barge-in: if बिल्लू is talking and the user says "बिल्लू …", the talking stops and the new
 *   request is taken (echo canceller on; its own sentences that contain its name are ignored).
 * - Screen off → microphone released and the model freed from memory. Unlock → reloaded.
 * - When the user taps the mic, the wake word releases the microphone; it resumes afterwards.
 * - Runs as a "microphone" foreground service with a visible notification, as Android requires;
 *   it can only be started while the app is on screen (Android 14 rule), never from boot.
 */
class WakeWordService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var model: Model? = null
    private var acquired = false
    /** True while the capture thread owns the microphone (main thread only). */
    private var listening = false
    @Volatile private var generation = 0
    private var paused = false
    private var loading = false
    @Volatile private var lastWake = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> { stopListening(); freeModel() }
                Intent.ACTION_USER_PRESENT -> ensureListening()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        registerReceiver(screenReceiver, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT) })
        val am = getSystemService(AudioManager::class.java)
        am.registerAudioRecordingCallback(recordingWatcher, main)
        if (Build.VERSION.SDK_INT >= 31) am.addOnModeChangedListener(mainExecutor, modeWatcher)
    }

    /**
     * Never competes for the microphone: as soon as any other recording starts (call, voice note,
     * video, another assistant), the wake word stops listening; it resumes when they have all ended.
     * A request being captured right after "बिल्लू" is finished first (it lasts a few seconds).
     */
    private var othersRecording = false
    @Volatile private var capturingRequest = false
    private val recordingWatcher = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<android.media.AudioRecordingConfiguration>) {
            val ours = if (listening) 1 else 0
            val others = configs.size > ours
            if (others == othersRecording) return
            othersRecording = others
            if (others) { if (!capturingRequest) stopListening() } else ensureListening()
        }
    }
    private val modeWatcher = AudioManager.OnModeChangedListener { if (inCall()) stopListening() else ensureListening() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { turnOff(); return START_NOT_STICKY }
        try {
            startInForeground()
        } catch (e: Exception) {
            // Android refuses a microphone service started from the background (e.g. a restart):
            // stay off until the user opens the app again.
            Log.w(TAG, "cannot start in foreground: ${e.javaClass.simpleName}")
            stopSelf(); return START_NOT_STICKY
        }
        ensureListening()
        return START_NOT_STICKY
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "\"बिल्लू\" सुनना", NotificationManager.IMPORTANCE_LOW).apply {
            description = "स्क्रीन चालू होने पर बिल्लू अपना नाम सुनने के लिए माइक इस्तेमाल करता है"; setShowBadge(false)
        })
        val stop = PendingIntent.getService(this, 3, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("बिल्लू आपका नाम सुनने को तैयार है")
            .setContentText("\"बिल्लू\" के साथ ही अपनी बात बोलिए। स्क्रीन बंद होते ही माइक बंद हो जाता है।")
            .addAction(Notification.Action.Builder(null, "बंद करें", stop).build()).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 30) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(NOTIF_ID, n)
    }

    private fun screenUsable(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        val km = getSystemService(KeyguardManager::class.java)
        return pm.isInteractive && !km.isKeyguardLocked
    }

    private fun inCall(): Boolean {
        val am = getSystemService(AudioManager::class.java)
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION || am.mode == AudioManager.MODE_RINGTONE
    }

    /** Starts listening if allowed: screen on and unlocked, not paused, not in a call. */
    fun ensureListening(): Boolean = main.post {
        if (paused || listening || othersRecording || !screenUsable() || inCall()) return@post
        val m = model
        if (m != null) { startCapture(m); return@post }
        if (loading) return@post
        loading = true
        // Copies the model out of the APK once (keyed by its uuid file), then loads it.
        acquired = true
        VoskModelHolder.acquire(this) { loaded ->
            loading = false
            if (loaded == null) { acquired = false; VoskModelHolder.release(); stopSelf(); return@acquire }
            model = loaded
            ensureListening() // Recheck lock, active calls and other recorders after async load.
        }
    }

    private fun startCapture(m: Model) {
        val rec = try { Recognizer(m, SAMPLE_RATE.toFloat(), GRAMMAR).apply { setWords(true) } } catch (e: Exception) {
            Log.w(TAG, "recognizer failed: ${e.message}"); return
        }
        val my = ++generation
        listening = true
        Thread({ captureLoop(rec, my) }, "billu-wake").start()
    }

    /**
     * Reads the microphone in 100 ms chunks. Before the wake word: feeds the tiny-grammar
     * recogniser and keeps a rolling pre-roll. After it: streams the request to a [WakeUtterance]
     * and ends it when the speaker has stopped (simple energy end-pointing).
     */
    @SuppressLint("MissingPermission") // the service only runs after RECORD_AUDIO was granted
    private fun captureLoop(rec: Recognizer, my: Int) {
        val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val ar = runCatching {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, CHUNK * 4))
        }.getOrNull()
        if (ar == null || ar.state != AudioRecord.STATE_INITIALIZED) {
            Log.w(TAG, "microphone not available")
            ar?.release(); runCatching { rec.close() }
            main.post { if (my == generation) listening = false }
            return
        }
        // Takes बिल्लू's own voice out of the microphone signal where the phone supports it (barge-in).
        val aec = if (AcousticEchoCanceler.isAvailable()) runCatching { AcousticEchoCanceler.create(ar.audioSessionId)?.also { it.enabled = true } }.getOrNull() else null
        val ring = ArrayDeque<ByteArray>()
        val buf = ByteArray(CHUNK)
        val detector = WakeDetector()
        var request: WakeUtterance? = null
        var reqStart = 0L
        var lastVoice = 0L
        var floor = 0.0
        try {
            ar.startRecording()
            while (my == generation) {
                val n = ar.read(buf, 0, buf.size)
                if (n < 0) break
                if (n == 0) continue
                val chunk = buf.copyOf(n)
                val level = rms(chunk, n)
                val r = request
                if (r == null) {
                    ring.addLast(chunk); if (ring.size > PREROLL_CHUNKS) ring.removeFirst()
                    val hitReason = detector.accept(rec, chunk, n, level)
                    floor = detector.floor
                    if (hitReason == null) continue
                    val hitRms = detector.hitRms
                    val now = SystemClock.elapsedRealtime()
                    if (ownSpeechHasName || now - lastWake < COOLDOWN_MS) {
                        if (app.sahayak.BuildConfig.DEBUG) Log.i(TAG, if (ownSpeechHasName) "ignored self speech" else "ignored repeat")
                        rec.reset()
                        continue
                    }
                    if (app.sahayak.BuildConfig.DEBUG) Log.i(TAG, "wake ($hitReason rms=${hitRms.toInt()} floor=${floor.toInt()})")
                    lastWake = now
                    rec.reset()
                    val u = WakeUtterance()
                    app.sahayak.ui.Diagnostics.wake(u)
                    ring.forEach { u.write(it) }; ring.clear()
                    request = u; capturingRequest = true; reqStart = now; lastVoice = 0L
                    main.post {
                        if (my == generation && screenUsable() && !inCall() && !paused) onWake(u) else {
                            app.sahayak.ui.Diagnostics.rejected(u)
                            u.cancel()
                        }
                    }
                } else {
                    if (r.cancelled) break
                    r.write(chunk, n)
                    val now = SystemClock.elapsedRealtime()
                    val since = now - reqStart
                    // The first moment after detection is usually the tail of "बिल्लू" itself.
                    if (since > 200 && level > maxOf(floor * 2.5, MIN_VOICE_RMS)) { lastVoice = now; r.speechAfterWake = true }
                    val finished = (r.speechAfterWake && now - lastVoice > END_SILENCE_MS) ||
                        (!r.speechAfterWake && since > WAIT_FOR_SPEECH_MS) || since > MAX_REQUEST_MS
                    if (finished) {
                        if (app.sahayak.BuildConfig.DEBUG) Log.i(TAG, "captureMs=$since followOn=${r.speechAfterWake}")
                        break
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "capture error: ${e.javaClass.simpleName}")
        } finally {
            if (my != generation) request?.cancel()
            request?.end()
            capturingRequest = false
            runCatching { ar.stop() }; ar.release(); aec?.release(); runCatching { rec.close() }
            main.post { if (my == generation) { listening = false; if (!paused) ensureListening() } }
        }
    }

    /** Use energy from the actual word, even if decoding finishes during silence. */
    internal class WakeDetector {
        private val recent = DoubleArray(12) // 1.2 seconds at 100 ms per chunk
        private var index = 0
        private var partialHits = 0
        var floor = 0.0
            private set
        var hitRms = 0.0
            private set

        fun accept(rec: Recognizer, chunk: ByteArray, n: Int, level: Double = rms(chunk, n)): String? {
            floor = when {
                floor == 0.0 -> level.coerceIn(1.0, MIN_WAKE_RMS)
                level < floor -> floor * 0.8 + level * 0.2
                else -> floor * 0.995 + level * 0.005
            }
            recent[index] = level
            index = (index + 1) % recent.size
            val final = rec.acceptWaveForm(chunk, n)
            val candidate = if (final) {
                partialHits = 0
                isConfirmedWakeResult(rec.result)
            } else {
                partialHits = if (isStrongPartial(text(rec.partialResult, "partial"))) partialHits + 1 else 0
                partialHits >= PARTIAL_HIT_CHUNKS
            }
            val peak = if (candidate) recent.maxOrNull() ?: 0.0 else 0.0
            if (final) recent.fill(0.0)
            if (peak < maxOf(floor * 2.5, MIN_WAKE_RMS)) return null
            hitRms = peak
            partialHits = 0
            recent.fill(0.0)
            return if (final) "final" else "partial"
        }
    }

    private fun onWake(u: WakeUtterance) {
        paused = true
        BilluAudioEffects.playWakeEarcon(this)
        BilluAudioEffects.pulsePurrHaptic(this, strong = true)
        val consumer = WakeHandoff.consumer
        when {
            consumer != null -> consumer(u) // a बिल्लू screen is open: it takes the request (and stops talking)
            Settings.canDrawOverlays(this) -> {
                WakeHandoff.offer(u)
                startActivity(Intent(this, QuickAssistActivity::class.java).setAction(ACTION_WAKE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            }
            else -> { u.cancel(); paused = false }
        }
        // Safety net: never stay deaf if nobody picked the request up.
        val owner = generation
        main.postDelayed({ if (owner == generation && paused && !held) { paused = false; ensureListening() } }, 20_000)
    }

    /** Someone else needs the microphone (main mic button, quick sheet). */
    private var held = false
    fun hold() = main.post { held = true; paused = true; stopListening() }
    fun release() = main.post { held = false; paused = false; ensureListening() }

    private fun stopListening() {
        generation++
        listening = false
    }

    private fun freeModel() { model = null; if (acquired) { acquired = false; VoskModelHolder.release() } }

    private fun turnOff() {
        scope.launch { (application as SahayakApplication).container.settings.update { it.copy(wakeWordEnabled = false) } }
        stopSelf()
    }

    override fun onDestroy() {
        stopListening(); freeModel()
        runCatching { unregisterReceiver(screenReceiver) }
        val am = getSystemService(AudioManager::class.java)
        runCatching { am.unregisterAudioRecordingCallback(recordingWatcher) }
        if (Build.VERSION.SDK_INT >= 31) runCatching { am.removeOnModeChangedListener(modeWatcher) }
        if (instance === this) instance = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "BilluWake"
        private const val CHANNEL = "wakeword"
        private const val NOTIF_ID = 78
        private const val SAMPLE_RATE = 16000
        /** 100 ms of 16 kHz 16-bit mono. */
        private const val CHUNK = 3200
        /** Rolling pre-roll kept before the wake word fires: 2.0 s. */
        private const val PREROLL_CHUNKS = 20
        private const val PARTIAL_HIT_CHUNKS = 4
        private const val COOLDOWN_MS = 2500L
        private const val END_SILENCE_MS = 750L
        private const val WAIT_FOR_SPEECH_MS = 3200L
        private const val MAX_REQUEST_MS = 12_000L
        private const val MIN_VOICE_RMS = 400.0
        private const val MIN_WAKE_RMS = 320.0
        private const val WAKE_MIN_CONF = 0.70
        const val ACTION_STOP = "app.sahayak.wake.STOP"
        const val ACTION_WAKE = "app.sahayak.action.WAKE"

        /** Strict wake forms only (short forms like "बिलू"/"बिल्लो" caused false triggers). */
        private val WAKE_FORMS = setOf("बिल्लू", "बिल्लु")
        private val WAKE_PREFIXES = setOf("अरे", "हे", "ओ")
        /** Competing phonetically close Hindi/English words absorb casual speech instead of matching "बिल्लू". */
        private val DECOYS = listOf(
            "बिल्ली", "बिल्ला", "बिजली", "बिल", "बिल्कुल",
            "बोलो", "बोला", "बोल", "चलो", "हलो", "हेलो",
            "मिली", "ब्लू", "भूल",
            "भी", "आलू", "बालू", "भालू", "चालू",
        )
        val GRAMMAR: String = (WAKE_FORMS + WAKE_PREFIXES + DECOYS).joinToString(",", "[", ",\"[unk]\"]") { "\"$it\"" }

        fun isWakeWord(text: String): Boolean = text.split(' ').any { it in WAKE_FORMS }

        /** Partial trigger requires clean wake token without competing decoy words inside the phrase. */
        fun isStrongPartial(partialText: String): Boolean {
            val raw = partialText.split(' ').filter { it.isNotBlank() }
            if (raw.isEmpty() || raw.size > 4) return false
            val words = raw.filter { it != "[unk]" }
            if (words.none { it in WAKE_FORMS }) return false
            return words.all { it in WAKE_FORMS || it in WAKE_PREFIXES }
        }

        /** Finalized Vosk result check with optional per-word confidence threshold. */
        fun isConfirmedWakeResult(jsonStr: String): Boolean {
            val obj = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return false
            val txt = obj.optString("text", "")
            val raw = txt.split(' ').filter { it.isNotBlank() }
            if (raw.isEmpty() || raw.size > 5) return false
            val words = raw.filter { it != "[unk]" }
            if (words.none { it in WAKE_FORMS }) return false
            if (!words.all { it in WAKE_FORMS || it in WAKE_PREFIXES }) return false
            val arr = obj.optJSONArray("result") ?: return true
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (item.optString("word") in WAKE_FORMS) {
                    return item.optDouble("conf", 1.0) >= WAKE_MIN_CONF
                }
            }
            return true
        }

        /** Set by [SpeechOutput] while बिल्लू is saying a sentence that contains its own name (no self-wake). */
        @Volatile var ownSpeechHasName = false

        private fun text(json: String?, key: String) = runCatching { JSONObject(json ?: "{}").optString(key) }.getOrDefault("")

        private fun rms(b: ByteArray, n: Int): Double {
            var sum = 0.0
            val samples = n / 2
            for (i in 0 until samples) { val v = ((b[2 * i].toInt() and 255) or (b[2 * i + 1].toInt() shl 8)).toShort().toDouble(); sum += v * v }
            return if (samples == 0) 0.0 else sqrt(sum / samples)
        }

        @Volatile private var instance: WakeWordService? = null

        fun start(ctx: Context) { runCatching { ctx.startForegroundService(Intent(ctx, WakeWordService::class.java)) } }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, WakeWordService::class.java)) }
        /** Release the microphone for our own recogniser; [resume] gives it back. */
        fun hold() { instance?.hold() }
        fun resume() { instance?.release() }
        fun running() = instance != null
    }
}
