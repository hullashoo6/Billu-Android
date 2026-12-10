import io
R = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak"
def edit(rel, pairs):
    p = R + rel
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (rel, a[:70])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

edit(r"\ui\AssistantViewModel.kt", [
    ("    fun refreshRecognition() = c.speechIn.checkHindiSupport { st -> _state.update { it.copy(recognition = st) } }",
     """    /**
     * Checks offline Hindi speech support. If the phone can download the Hindi pack and does not
     * have it yet, the download is started automatically (from the first launch on): the phone's
     * own speech service downloads it, so this app still needs no internet permission.
     */
    fun refreshRecognition() = c.speechIn.checkHindiSupport { st ->
        _state.update { it.copy(recognition = st) }
        if (st.onDeviceAvailable && st.hindiInstalledOnDevice == false && st.hindiDownloadable == true && !autoPackRequested) {
            autoPackRequested = true
            if (c.speechIn.requestHindiModelDownload()) packDownloadStarted = true
        }
    }
    private var autoPackRequested = false
    /** True once this launch asked the phone to fetch the Hindi pack; the banner then says "downloading". */
    var packDownloadStarted = false
        private set"""),
])

edit(r"\ui\Screens.kt", [
    ('        pack && r.hindiDownloadable == true -> "हिंदी आवाज़-पैक चाहिए"',
     '        pack && vm.packDownloadStarted -> "हिंदी आवाज़-पैक डाउनलोड हो रहा है…"\n        pack && r.hindiDownloadable == true -> "हिंदी आवाज़-पैक चाहिए"'),
])

edit(r"\speech\WakeWordService.kt", [
    ('        private val WAKE_FORMS = listOf("बिल्लू", "बिल्लु", "बिलू", "बिल्लो")\n        private val GRAMMAR = WAKE_FORMS.joinToString(",", "[", "]") { "\\"$it\\"" }.dropLast(1) + ",\\"[unk]\\"]"',
     '        private val WAKE_FORMS = listOf("बिल्लू", "बिल्लु", "बिलू", "बिल्लो")\n        /** Near-misses get their own slot so the model need not force them onto the wake word (found on device: "बिल्ली"). */\n        private val DECOYS = listOf("बिल्ली", "बिल्ला", "बिजली", "बिल")\n        val GRAMMAR: String = (WAKE_FORMS + DECOYS).joinToString(",", "[", ",\\"[unk]\\"]") { "\\"$it\\"" }'),
    # partial results must show the name twice in a row before waking
    ('        override fun onPartialResult(hypothesis: String?) = check(hypothesis, "partial")',
     '        override fun onPartialResult(hypothesis: String?) {\n            val t = runCatching { JSONObject(hypothesis ?: return).optString("partial") }.getOrNull() ?: return\n            if (isWakeWord(t)) { if (++partialHits >= 2) wakeIfDue() } else partialHits = 0\n        }'),
    ('        if (!isWakeWord(text)) return\n        val now = System.currentTimeMillis()',
     '        partialHits = 0\n        if (!isWakeWord(text)) return\n        wakeIfDue()\n    }\n\n    private var partialHits = 0\n\n    private fun wakeIfDue() {\n        partialHits = 0\n        val now = System.currentTimeMillis()'),
])
print("ok")
