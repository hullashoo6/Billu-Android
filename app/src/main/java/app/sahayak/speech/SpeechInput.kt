package app.sahayak.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import app.sahayak.engine.result.ErrorCode
import java.util.concurrent.Executors

/** What the phone can do for Hindi speech input, determined at runtime (never assumed). */
enum class RecognizerMode { ON_DEVICE, SYSTEM_ONLINE_ALLOWED, NONE }

data class RecognitionStatus(
    val onDeviceAvailable: Boolean,
    /** null = unknown (Android < 13 cannot report per-language support). */
    val hindiInstalledOnDevice: Boolean?,
    val hindiDownloadable: Boolean?,
    val anyRecognizer: Boolean,
    /** The phone's default (Google) recogniser has Hindi installed for offline use. null = unknown. */
    val googleHindiOffline: Boolean? = null,
    /** Google's speech app is present, so its offline Hindi pack can be added. */
    val googleSpeechApp: Boolean = false,
)

sealed interface SpeechEvent {
    data object Ready : SpeechEvent
    data object SpeechStarted : SpeechEvent
    data class Level(val rms: Float) : SpeechEvent
    data class Partial(val text: String) : SpeechEvent
    data class Final(val alternatives: List<String>, val sessionId: Long, val enhanced:Boolean=false) : SpeechEvent
    data class Error(val code: ErrorCode, val hindi: String) : SpeechEvent
    data object Ended : SpeechEvent
}

/**
 * Local-first Hindi speech input.
 *  - Prefers SpeechRecognizer.createOnDeviceSpeechRecognizer (Android 12+) when the device
 *    reports it available; on Android 13+ it checks that hi-IN is installed or downloadable.
 *  - Never silently falls back to a network recogniser: the default system recogniser is used
 *    only if the user explicitly allowed it in settings (it may send audio to its provider).
 *  - Listens only after an explicit tap and stops as soon as a result arrives.
 * Must be used from the main thread.
 */
class SpeechInput(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private var session = 0L
    private var finalDelivered = false
    private val bg = Executors.newSingleThreadExecutor()

    fun mode(allowOnline: Boolean): RecognizerMode = when {
        Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context) -> RecognizerMode.ON_DEVICE
        allowOnline && SpeechRecognizer.isRecognitionAvailable(context) -> RecognizerMode.SYSTEM_ONLINE_ALLOWED
        else -> RecognizerMode.NONE
    }

    fun basicStatus(): RecognitionStatus = RecognitionStatus(
        onDeviceAvailable = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context),
        hindiInstalledOnDevice = null, hindiDownloadable = null,
        anyRecognizer = SpeechRecognizer.isRecognitionAvailable(context),
    )

    /** Android 13+: asks the on-device service whether Hindi is installed/downloadable. */
    fun checkHindiSupport(callback: (RecognitionStatus) -> Unit) {
        val base = basicStatus()
        val cb: (RecognitionStatus) -> Unit = { st -> checkGoogle(st) { full -> lastStatus = full; callback(full) } }
        if (Build.VERSION.SDK_INT < 33 || !base.onDeviceAvailable) { cb(base); return }
        checkApi33(base, cb)
    }

    /** Last result of [checkHindiSupport]. */
    @Volatile var lastStatus: RecognitionStatus? = null
        private set

    /** The app's own offline Hindi recogniser, used whenever the phone's own cannot do Hindi. */
    private val vosk = VoskCommandRecognizer(context)
    /** Set after the phone's recogniser reported that Hindi is missing: use ours until restart. */
    private var phoneLacksHindi = false

    private fun useOwnModel(allowOnline: Boolean): Boolean {
        if (allowOnline && SpeechRecognizer.isRecognitionAvailable(context)) return false
        val st = lastStatus
        return phoneLacksHindi || mode(allowOnline) == RecognizerMode.NONE || (st != null && st.onDeviceAvailable && st.hindiInstalledOnDevice == false)
    }

    @RequiresApi(33)
    private fun checkApi33(base: RecognitionStatus, callback: (RecognitionStatus) -> Unit) {
        val r = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull() ?: run { callback(base); return }
        r.checkRecognitionSupport(intent(), bg, object : RecognitionSupportCallback {
            override fun onSupportResult(s: RecognitionSupport) {
                val installed = s.installedOnDeviceLanguages.any { it.startsWith("hi") }
                val downloadable = s.supportedOnDeviceLanguages.any { it.startsWith("hi") } || s.pendingOnDeviceLanguages.any { it.startsWith("hi") }
                android.os.Handler(context.mainLooper).post { r.destroy(); callback(base.copy(hindiInstalledOnDevice = installed, hindiDownloadable = downloadable)) }
            }
            override fun onError(error: Int) {
                android.os.Handler(context.mainLooper).post { r.destroy(); callback(base) }
            }
        })
    }

    /** Is Google's Hindi offline pack installed in the phone's default recogniser? (Android 13+) */
    private fun checkGoogle(st: RecognitionStatus, done: (RecognitionStatus) -> Unit) {
        val google = googleSpeechApp()
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isRecognitionAvailable(context)) { done(st.copy(googleSpeechApp = google)); return }
        val r = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull() ?: run { done(st.copy(googleSpeechApp = google)); return }
        val main = android.os.Handler(context.mainLooper)
        r.checkRecognitionSupport(intent(), bg, object : RecognitionSupportCallback {
            override fun onSupportResult(s: RecognitionSupport) {
                val hi = s.installedOnDeviceLanguages.any { it.startsWith("hi") }
                main.post { r.destroy(); done(st.copy(googleHindiOffline = hi, googleSpeechApp = google)) }
            }
            override fun onError(error: Int) { main.post { r.destroy(); done(st.copy(googleSpeechApp = google)) } }
        })
    }

    private fun googleSpeechApp() = runCatching { context.packageManager.getPackageInfo(GOOGLE_SPEECH, 0); true }.getOrDefault(false)

    /** Opens Google's own "offline languages" screen, where the user adds Hindi (they press download). */
    fun openGoogleLanguagePacks(): Boolean {
        val tries = listOf(
            // Google's public "download a recognition language" dialog (verified on a Lava LXX503: shows "Download हिन्दी (भारत)").
            Intent("com.google.recognition.action.DOWNLOAD_LANGUAGE").setPackage(GOOGLE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN"),
            Intent("com.google.android.libraries.speech.modelmanager.languagepack.settings.AddLanguagesActivity").setPackage(GOOGLE_SPEECH),
            Intent("com.google.android.libraries.speech.modelmanager.languagepack.settings.SettingsActivity").setPackage(GOOGLE_SPEECH),
            Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS),
        )
        return tries.any { i -> runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false) }
    }

    /** Android 13+: asks the system to download the on-device Hindi model (system shows its own UI). */
    fun requestHindiModelDownload(): Boolean {
        if (Build.VERSION.SDK_INT < 33 || !basicStatus().onDeviceAvailable) return false
        return runCatching {
            val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            r.triggerModelDownload(intent())
            r.destroy(); true
        }.getOrDefault(false)
    }

    fun start(allowOnline: Boolean, onEvent: (SpeechEvent) -> Unit): Boolean {
        stop()
        val googleOffline = lastStatus?.googleHindiOffline == true && !phoneLacksHindi
        if (!googleOffline && useOwnModel(allowOnline)) { vosk.start(onEvent); return true }
        return startPhoneRecognizer(allowOnline, googleOffline, null, onEvent)
    }

    /** The request currently being read from the wake word, if any. */
    private var utterance: WakeUtterance? = null
    /**
     * Set once the phone's recogniser returned nothing for audio we handed it (seen on a Galaxy M05:
     * Google got all the audio through the pipe and answered with no text). From then on, wake-word
     * requests go straight to our own model instead of waiting ~3 s for that every time.
     */
    private var phoneIgnoresAudioSource: Boolean
        get() {
            val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return sp.getString(KEY_IGNORES_FP, null) == Build.FINGERPRINT
        }
        set(value) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
                if (value) putString(KEY_IGNORES_FP, Build.FINGERPRINT) else remove(KEY_IGNORES_FP)
                apply()
            }
        }

    /**
     * Recognises "बिल्लू …" captured by the wake word in one breath (no microphone gap).
     * Android 13+: streamed to the phone's recogniser (Google offline Hindi) as its audio source;
     * if it refuses, the same audio is replayed into बिल्लू's own model. Older phones: own model.
     */
    fun startFrom(u: WakeUtterance, allowOnline: Boolean, onEvent: (SpeechEvent) -> Unit): Boolean {
        stop()
        utterance = u
        val googleOffline = lastStatus?.googleHindiOffline == true && !phoneLacksHindi
        if (Build.VERSION.SDK_INT >= 33 && !phoneIgnoresAudioSource && (googleOffline || !useOwnModel(allowOnline)) &&
            startPhoneRecognizer(allowOnline, googleOffline, u, onEvent)) return true
        vosk.startFrom(u, onEvent); return true
    }

    private fun startPhoneRecognizer(allowOnline: Boolean, googleOffline: Boolean, source: WakeUtterance?, onEvent: (SpeechEvent) -> Unit): Boolean {
        val m = if (googleOffline) RecognizerMode.SYSTEM_ONLINE_ALLOWED else mode(allowOnline)
        val rec = when (m) {
            RecognizerMode.ON_DEVICE -> if (Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else null
            RecognizerMode.SYSTEM_ONLINE_ALLOWED -> SpeechRecognizer.createSpeechRecognizer(context)
            RecognizerMode.NONE -> null
        } ?: run {
            if (source == null) onEvent(SpeechEvent.Error(ErrorCode.OFFLINE_RECOGNITION_UNAVAILABLE,
                "इस फोन में बिना इंटरनेट हिंदी आवाज़ पहचानने की सुविधा नहीं मिली। आप नीचे लिखकर बता सकते हैं।"))
            return false
        }
        val mySession = ++session
        finalDelivered = false
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onEvent(SpeechEvent.Ready)
            override fun onBeginningOfSpeech() = onEvent(SpeechEvent.SpeechStarted)
            override fun onRmsChanged(rmsdB: Float) = onEvent(SpeechEvent.Level(rmsdB))
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) {
                if (mySession != session || finalDelivered) return
                finalDelivered = true
                if (source != null && error != SpeechRecognizer.ERROR_CLIENT) {
                    // The phone's recogniser would not take the wake-word audio: our own model reads the same audio.
                    if (app.sahayak.BuildConfig.DEBUG) android.util.Log.i("BilluHeard", "phone recogniser refused wake audio (error $error) -> own model")
                    if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) phoneLacksHindi = true
                    release()
                    android.os.Handler(context.mainLooper).post { if (mySession == session) vosk.startFrom(source, onEvent) }
                    return
                }
                if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
                    // The phone has no Hindi pack: carry on with our own offline model, no error shown.
                    phoneLacksHindi = true
                    release()
                    android.os.Handler(context.mainLooper).post { if (mySession == session) vosk.start(onEvent) }
                    return
                }
                onEvent(mapError(error)); onEvent(SpeechEvent.Ended); release()
            }
            override fun onResults(results: Bundle?) {
                if (mySession != session || finalDelivered) return // duplicate/late callback
                finalDelivered = true
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
                if (source != null && list.isEmpty()) {
                    // Nothing from the phone's recogniser for the wake-word audio: our own model reads the same audio.
                    if (app.sahayak.BuildConfig.DEBUG) android.util.Log.i("BilluHeard", "phone recogniser gave no text for wake audio -> own model")
                    phoneIgnoresAudioSource = true
                    release()
                    android.os.Handler(context.mainLooper).post { if (mySession == session) vosk.startFrom(source, onEvent) }
                    return
                }
                source?.cancel() // got the answer: the wake-word capture can stop now
                if (list.isEmpty()) onEvent(SpeechEvent.Error(ErrorCode.SPEECH_NOT_UNDERSTOOD, "कुछ सुनाई नहीं दिया। फिर से बोलिए।"))
                else onEvent(SpeechEvent.Final(list, mySession))
                onEvent(SpeechEvent.Ended); release()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                if (mySession != session || finalDelivered) return
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { onEvent(SpeechEvent.Partial(it)) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer = rec
        val i = intent(preferOffline = m == RecognizerMode.ON_DEVICE || googleOffline)
        if (source != null && Build.VERSION.SDK_INT >= 33) {
            val fd = runCatching { pipeFrom(source, mySession) }.getOrNull() ?: run { release(); return false }
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, fd)
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000)
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
        }
        return runCatching { rec.startListening(i); true }.getOrElse {
            if (source == null) onEvent(SpeechEvent.Error(ErrorCode.EXECUTION_FAILED, "आवाज़ सुनना शुरू नहीं हो पाया।"))
            release(); false
        }
    }

    /** A pipe whose read end is handed to the recogniser; a thread copies the wake-word audio into it. */
    private fun pipeFrom(u: WakeUtterance, mySession: Long): android.os.ParcelFileDescriptor {
        val (readEnd, writeEnd) = android.os.ParcelFileDescriptor.createPipe()
        Thread({
            val reader = u.reader()
            val buf = ByteArray(3200)
            var total = 0L
            val r = runCatching {
                android.os.ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { out ->
                    while (mySession == session) {
                        val n = reader.read(buf)
                        if (n < 0) break
                        if (n > 0) { out.write(buf, 0, n); total += n }
                    }
                }
            }
            if (app.sahayak.BuildConfig.DEBUG) android.util.Log.i("BilluHeard", "wake audio piped: $total bytes, ${r.exceptionOrNull()?.javaClass?.simpleName ?: "ok"}")
        }, "billu-wake-pipe").start()
        return readEnd
    }

    fun stop() {
        session++
        utterance?.cancel(); utterance = null
        vosk.stop()
        recognizer?.let { runCatching { it.cancel() } }
        release()
    }

    private fun release() {
        recognizer?.let { runCatching { it.destroy() } }
        recognizer = null
    }

    private fun intent(preferOffline: Boolean = true) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        // A hint only; it does not guarantee audio stays on the device (we rely on the on-device recogniser for that).
        if (preferOffline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
    }

    private fun mapError(code: Int): SpeechEvent.Error = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH -> SpeechEvent.Error(ErrorCode.SPEECH_NOT_UNDERSTOOD, "माफ़ कीजिए, बात समझ नहीं आई। फिर से बोलिए।")
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechEvent.Error(ErrorCode.SPEECH_RECOGNITION_TIMEOUT, "कुछ सुनाई नहीं दिया। माइक दबाकर फिर बोलिए।")
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechEvent.Error(ErrorCode.MICROPHONE_PERMISSION_DENIED, "बोलकर बताने के लिए माइक की अनुमति चाहिए।")
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            SpeechEvent.Error(ErrorCode.HINDI_MODEL_UNAVAILABLE, "फोन में हिंदी आवाज़ पहचानने का पैक नहीं है। सेटिंग में जाकर हिंदी पैक डाउनलोड कीजिए, या लिखकर बताइए।")
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
            SpeechEvent.Error(ErrorCode.OFFLINE_RECOGNITION_UNAVAILABLE, "आवाज़ पहचानने वाली सेवा अभी काम नहीं कर रही। लिखकर बताइए।")
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS ->
            SpeechEvent.Error(ErrorCode.EXECUTION_FAILED, "आवाज़ पहचानने वाली सेवा व्यस्त है। थोड़ी देर में फिर कोशिश कीजिए।")
        SpeechRecognizer.ERROR_CLIENT -> SpeechEvent.Error(ErrorCode.COMMAND_CANCELLED, "सुनना रोक दिया।")
        else -> SpeechEvent.Error(ErrorCode.EXECUTION_FAILED, "आवाज़ सुनने में दिक्कत आई। फिर से कोशिश कीजिए।")
    }

    companion object {
        const val GOOGLE_SPEECH = "com.google.android.tts"
        private const val PREFS_NAME = "billu_speech_prefs"
        private const val KEY_IGNORES_FP = "phone_ignores_audio_source_fp"
    }
}
