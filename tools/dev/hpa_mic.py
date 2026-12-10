import io
p = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak\speech\WakeWordService.kt"
s = io.open(p, encoding="utf-8").read()
def rep(a, b):
    global s
    assert a in s, a[:60]
    s = s.replace(a, b, 1)

rep("""        registerReceiver(screenReceiver, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT) })
    }""", """        registerReceiver(screenReceiver, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT) })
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
            val mine = mySessionId
            val others = configs.any { it.clientAudioSessionId != mine }
            if (others == othersRecording) return
            othersRecording = others
            if (others) stopListening() else ensureListening()
        }
    }
    private val modeWatcher = AudioManager.OnModeChangedListener { if (inCall()) stopListening() else ensureListening() }
    @Volatile private var mySessionId = -1""")

rep("        if (paused || speech != null || !screenUsable() || inCall()) return@post",
    "        if (paused || speech != null || othersRecording || !screenUsable() || inCall()) return@post")

# Record our own session id so we can tell our recording from others'.
rep("""            speech = SpeechService(rec, SAMPLE_RATE).also { it.startListening(listener) }""",
    """            speech = SpeechService(rec, SAMPLE_RATE).also { it.startListening(listener) }
            // Our own capture is the one that appeared just now; remember its session.
            main.postDelayed({
                getSystemService(AudioManager::class.java).activeRecordingConfigurations
                    .lastOrNull()?.let { mySessionId = it.clientAudioSessionId }
            }, 300)""")

rep("""        runCatching { unregisterReceiver(screenReceiver) }""",
    """        runCatching { unregisterReceiver(screenReceiver) }
        val am = getSystemService(AudioManager::class.java)
        runCatching { am.unregisterAudioRecordingCallback(recordingWatcher) }
        if (Build.VERSION.SDK_INT >= 31) runCatching { am.removeOnModeChangedListener(modeWatcher) }""")
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("ok")
