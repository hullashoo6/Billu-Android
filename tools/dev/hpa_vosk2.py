import io
R = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak"
def edit(rel, pairs):
    p = R + rel
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (rel, a[:70])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

edit(r"\speech\SpeechInput.kt", [
 # remember the last Hindi check
 ("    fun checkHindiSupport(callback: (RecognitionStatus) -> Unit) {\n        val base = basicStatus()\n        if (Build.VERSION.SDK_INT < 33 || !base.onDeviceAvailable) { callback(base); return }\n        checkApi33(base, callback)\n    }",
  "    fun checkHindiSupport(callback: (RecognitionStatus) -> Unit) {\n        val base = basicStatus()\n        val cb: (RecognitionStatus) -> Unit = { st -> lastStatus = st; callback(st) }\n        if (Build.VERSION.SDK_INT < 33 || !base.onDeviceAvailable) { cb(base); return }\n        checkApi33(base, cb)\n    }\n\n    /** Last result of [checkHindiSupport]. */\n    @Volatile var lastStatus: RecognitionStatus? = null\n        private set\n\n    /** The app's own offline Hindi recogniser, used whenever the phone's own cannot do Hindi. */\n    private val vosk = VoskCommandRecognizer(context)\n    /** Set after the phone's recogniser reported that Hindi is missing: use ours until restart. */\n    private var phoneLacksHindi = false\n\n    private fun useOwnModel(allowOnline: Boolean): Boolean {\n        if (allowOnline && SpeechRecognizer.isRecognitionAvailable(context)) return false\n        val st = lastStatus\n        return phoneLacksHindi || mode(allowOnline) == RecognizerMode.NONE || (st != null && st.onDeviceAvailable && st.hindiInstalledOnDevice == false)\n    }"),
 # route to vosk
 ("    fun start(allowOnline: Boolean, onEvent: (SpeechEvent) -> Unit): Boolean {\n        stop()\n        val m = mode(allowOnline)",
  "    fun start(allowOnline: Boolean, onEvent: (SpeechEvent) -> Unit): Boolean {\n        stop()\n        if (useOwnModel(allowOnline)) { vosk.start(onEvent); return true }\n        val m = mode(allowOnline)"),
 # language-missing error from the phone: switch to our model and retry transparently
 ("            override fun onError(error: Int) {\n                if (mySession != session || finalDelivered) return\n                finalDelivered = true\n                onEvent(mapError(error)); onEvent(SpeechEvent.Ended); release()\n            }",
  "            override fun onError(error: Int) {\n                if (mySession != session || finalDelivered) return\n                finalDelivered = true\n                if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {\n                    // The phone has no Hindi pack: carry on with our own offline model, no error shown.\n                    phoneLacksHindi = true\n                    release()\n                    android.os.Handler(context.mainLooper).post { if (mySession == session) vosk.start(onEvent) }\n                    return\n                }\n                onEvent(mapError(error)); onEvent(SpeechEvent.Ended); release()\n            }"),
 ("    fun stop() {\n        session++\n", "    fun stop() {\n        session++\n        vosk.stop()\n"),
])

edit(r"\speech\WakeWordService.kt", [
 ("    private var model: Model? = null\n", "    private var model: Model? = null\n    private var acquired = false\n"),
 ("        StorageService.unpack(this, \"model-hi\", \"model\", { loaded ->\n            loading = false; model = loaded\n            if (!paused && screenUsable()) startRecognizer(loaded)\n        }, { e -> loading = false; Log.w(TAG, \"model load failed: ${e.message}\"); stopSelf() })",
  "        acquired = true\n        VoskModelHolder.acquire(this) { loaded ->\n            loading = false\n            if (loaded == null) { acquired = false; VoskModelHolder.release(); stopSelf(); return@acquire }\n            model = loaded\n            if (!paused && screenUsable()) startRecognizer(loaded)\n        }"),
 ("    private fun freeModel() { model?.let { runCatching { it.close() } }; model = null }",
  "    private fun freeModel() { model = null; if (acquired) { acquired = false; VoskModelHolder.release() } }"),
])

# Banner: our own model always works, so the pack is now an optional upgrade.
edit(r"\ui\Screens.kt", [
 ('        pack && vm.packDownloadStarted -> "हिंदी आवाज़-पैक डाउनलोड हो रहा है…"\n        pack && r.hindiDownloadable == true -> "हिंदी आवाज़-पैक चाहिए"',
  '        pack && vm.packDownloadStarted -> "बेहतर हिंदी पहचान का पैक डाउनलोड हो रहा है…"\n        pack && r.hindiDownloadable == true -> "बेहतर हिंदी पहचान के लिए पैक"'),
])
print("ok")
