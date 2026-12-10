import io
p = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak\quickaccess\BubbleService.kt"
s = io.open(p, encoding="utf-8").read()
s = s.replace("        fun hide(hidden: Boolean) { instance?.setHidden(hidden) }",
              "        /** Remembered, so a button created later starts hidden while बिल्लू is on screen. */\n        @Volatile var appOnScreen = false\n        fun hide(hidden: Boolean) { appOnScreen = hidden; instance?.setHidden(hidden) }", 1)
s = s.replace("        runCatching { wm.addView(iv, lp); view = iv }.onFailure { stopSelf() }",
              "        if (appOnScreen) iv.visibility = android.view.View.GONE\n        runCatching { wm.addView(iv, lp); view = iv }.onFailure { stopSelf() }", 1)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("ok", "appOnScreen) iv" in s)
