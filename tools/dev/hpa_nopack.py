import io
R = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak"
def edit(rel, pairs):
    p = R + rel
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (rel, a[:70])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

# 1) No automatic pack download: on the Lava the phone's service answered a Hindi request by
#    queueing the English (India) pack. Our own offline Hindi model is used instead.
edit(r"\ui\AssistantViewModel.kt", [
 ("""        if (st.onDeviceAvailable && st.hindiInstalledOnDevice == false && st.hindiDownloadable == true && !autoPackRequested) {
            autoPackRequested = true
            if (c.speechIn.requestHindiModelDownload()) packDownloadStarted = true
        }""",
  """        // No automatic pack download: on a real phone (Lava LXX503) the system answered a Hindi
        // request by queueing its English (India) pack. बिल्लू's own offline Hindi model is used instead."""),
])

# 2) No banner/button for the phone's pack: our own model already covers Hindi offline.
edit(r"\ui\Screens.kt", [
 ("""        pack && vm.packDownloadStarted -> "बेहतर हिंदी पहचान का पैक डाउनलोड हो रहा है…"
        pack && r.hindiDownloadable == true -> "बेहतर हिंदी पहचान के लिए पैक"
        pack -> "बिना इंटरनेट हिंदी पैक इस फोन में नहीं है।"
""", ""),
 ("""        !r.onDeviceAvailable && !settings.allowOnlineRecognizer -> "बिना इंटरनेट आवाज़ पहचान नहीं मिली — लिखकर बताइए।"
""", ""),
])

# 3) The floating cat hides while बिल्लू's own screens are open.
edit(r"\quickaccess\BubbleService.kt", [
 ("    companion object {\n        private const val CHANNEL = \"bubble\"",
  "    /** Hidden while बिल्लू itself is on screen (it would cover our own UI). */\n    fun setHidden(hidden: Boolean) { view?.post { view?.visibility = if (hidden) android.view.View.GONE else android.view.View.VISIBLE } }\n\n    companion object {\n        @Volatile var instance: BubbleService? = null\n        fun hide(hidden: Boolean) { instance?.setHidden(hidden) }\n        private const val CHANNEL = \"bubble\""),
 ("    override fun onDestroy() {\n        view?.let", "    override fun onCreate() { super.onCreate(); instance = this }\n\n    override fun onDestroy() {\n        if (instance === this) instance = null\n        view?.let"),
])
edit(r"\ui\MainActivity.kt", [
 ("        vm.container().speechOut.init() // released by onTrimMemory while in the background\n",
  "        vm.container().speechOut.init() // released by onTrimMemory while in the background\n        app.sahayak.quickaccess.BubbleService.hide(true)\n"),
 ("    /** Only a fixed set of actions is honoured; extras from other apps are ignored. */",
  "    override fun onPause() {\n        super.onPause()\n        app.sahayak.quickaccess.BubbleService.hide(false)\n    }\n\n    /** Only a fixed set of actions is honoured; extras from other apps are ignored. */"),
])
print("ok")
