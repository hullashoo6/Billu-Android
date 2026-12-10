package app.sahayak.speech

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
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Log
import app.sahayak.R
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
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

/**
 * Listens for the wake word "बिल्लू" — only while the phone is unlocked with the screen on.
 *
 * - Fully offline: a small Vosk Hindi model restricted to a tiny grammar, so only the wake
 *   word (and a garbage class) can ever be recognised. Audio never leaves this process and
 *   nothing is stored.
 * - Screen off → microphone released and the model freed from memory. Unlock → reloaded.
 * - When the user taps the mic, or the quick sheet is listening, the wake word releases the
 *   microphone so the main recogniser gets it; it resumes afterwards.
 * - Runs as a "microphone" foreground service with a visible notification, as Android requires;
 *   it can only be started while the app is on screen (Android 14 rule), never from boot.
 */
class WakeWordService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var model: Model? = null
    private var acquired = false
    private var speech: SpeechService? = null
    private var paused = false
    private var loading = false
    private var lastWake = 0L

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
     */
    private var othersRecording = false
    private val recordingWatcher = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<android.media.AudioRecordingConfiguration>) {
            val ours = if (speech != null) 1 else 0
            val others = configs.size > ours
            if (others == othersRecording) return
            othersRecording = others
            if (others) stopListening() else ensureListening()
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
            .setContentText("\"बिल्लू\" बोलिए। स्क्रीन बंद होते ही माइक बंद हो जाता है।")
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
    fun ensureListening() = main.post {
        if (paused || speech != null || othersRecording || !screenUsable() || inCall()) return@post
        val m = model
        if (m != null) { startRecognizer(m); return@post }
        if (loading) return@post
        loading = true
        // Copies the model out of the APK once (keyed by its uuid file), then loads it.
        acquired = true
        VoskModelHolder.acquire(this) { loaded ->
            loading = false
            if (loaded == null) { acquired = false; VoskModelHolder.release(); stopSelf(); return@acquire }
            model = loaded
            if (!paused && screenUsable()) startRecognizer(loaded)
        }
    }

    private fun startRecognizer(m: Model) {
        try {
            val rec = Recognizer(m, SAMPLE_RATE, GRAMMAR)
            speech = SpeechService(rec, SAMPLE_RATE).also { it.startListening(listener) }
        } catch (e: Exception) {
            Log.w(TAG, "recognizer failed: ${e.message}")
            speech = null
        }
    }

    private val listener = object : RecognitionListener {
        override fun onPartialResult(hypothesis: String?) {
            val t = runCatching { JSONObject(hypothesis ?: return).optString("partial") }.getOrNull() ?: return
            if (isWakeWord(t)) { if (++partialHits >= 2) wakeIfDue() } else partialHits = 0
        }
        override fun onResult(hypothesis: String?) = check(hypothesis, "text")
        override fun onFinalResult(hypothesis: String?) = check(hypothesis, "text")
        override fun onError(exception: Exception?) { Log.w(TAG, "error: ${exception?.message}"); stopListening() }
        override fun onTimeout() { stopListening(); ensureListening() }
    }

    private fun check(json: String?, key: String) {
        val text = runCatching { JSONObject(json ?: return).optString(key) }.getOrNull() ?: return
        partialHits = 0
        if (!isWakeWord(text)) return
        wakeIfDue()
    }

    private var partialHits = 0

    private fun wakeIfDue() {
        partialHits = 0
        val now = System.currentTimeMillis()
        if (now - lastWake < 2500) return
        lastWake = now
        onWake()
    }

    private fun onWake() {
        stopListening() // free the microphone for the real recogniser
        paused = true
        runCatching {
            getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
        }
        if (Settings.canDrawOverlays(this)) {
            startActivity(Intent(this, QuickAssistActivity::class.java).setAction(ACTION_WAKE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        } else {
            paused = false; ensureListening()
        }
        // Safety net: never stay deaf if the sheet did not open.
        main.postDelayed({ if (paused && !held) { paused = false; ensureListening() } }, 20_000)
    }

    /** Someone else needs the microphone (main mic button, quick sheet). */
    private var held = false
    fun hold() = main.post { held = true; paused = true; stopListening() }
    fun release() = main.post { held = false; paused = false; ensureListening() }

    private fun stopListening() {
        speech?.let { s -> runCatching { s.stop() }; runCatching { s.shutdown() } }
        speech = null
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
        private const val SAMPLE_RATE = 16000f
        const val ACTION_STOP = "app.sahayak.wake.STOP"
        const val ACTION_WAKE = "app.sahayak.action.WAKE"

        /** Only these words can be recognised; everything else is "[unk]". */
        private val WAKE_FORMS = listOf("बिल्लू", "बिल्लु", "बिलू", "बिल्लो")
        /** Near-misses get their own slot so the model need not force them onto the wake word (found on device: "बिल्ली"). */
        private val DECOYS = listOf("बिल्ली", "बिल्ला", "बिजली", "बिल")
        val GRAMMAR: String = (WAKE_FORMS + DECOYS).joinToString(",", "[", ",\"[unk]\"]") { "\"$it\"" }

        fun isWakeWord(text: String): Boolean = text.split(' ').any { it in WAKE_FORMS }

        @Volatile private var instance: WakeWordService? = null

        fun start(ctx: Context) { runCatching { ctx.startForegroundService(Intent(ctx, WakeWordService::class.java)) } }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, WakeWordService::class.java)) }
        /** Release the microphone for our own recogniser; [resume] gives it back. */
        fun hold() { instance?.hold() }
        fun resume() { instance?.release() }
        fun running() = instance != null
    }
}
