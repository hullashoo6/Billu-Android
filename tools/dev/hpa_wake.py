import io
R = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main"
def edit(rel, pairs):
    p = R + rel
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (rel, a[:60])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

# ---- settings field
edit(r"\java\app\sahayak\data\SettingsStore.kt", [
    ("    val tapGuidance: Boolean = true,\n)", "    val tapGuidance: Boolean = true,\n    /** Listen for \"बिल्लू\" while the screen is on and unlocked. Off until the user turns it on. */\n    val wakeWordEnabled: Boolean = false,\n)"),
    ("        val GUIDE = booleanPreferencesKey(\"tap_guidance\")\n", "        val GUIDE = booleanPreferencesKey(\"tap_guidance\")\n        val WAKE = booleanPreferencesKey(\"wake_word\")\n"),
    ("        tapGuidance = p[K.GUIDE] ?: true,\n", "        tapGuidance = p[K.GUIDE] ?: true,\n        wakeWordEnabled = p[K.WAKE] ?: false,\n"),
    ("        p[K.GUIDE] = n.tapGuidance\n", "        p[K.GUIDE] = n.tapGuidance\n        p[K.WAKE] = n.wakeWordEnabled\n"),
])

# ---- ViewModel: release the wake-word mic while our recogniser listens; start service if enabled
edit(r"\java\app\sahayak\ui\AssistantViewModel.kt", [
    ("            if (s.bubbleEnabled) BubbleService.start(getApplication<Application>())\n",
     "            if (s.bubbleEnabled) BubbleService.start(getApplication<Application>())\n            if (s.wakeWordEnabled && hasMicPermission()) WakeWordService.start(getApplication<Application>())\n"),
    ("        val ok = c.speechIn.start(settings.value.allowOnlineRecognizer) { ev -> onSpeechEvent(ev) }\n",
     "        WakeWordService.hold() // the wake-word listener gives up the microphone first\n        val ok = c.speechIn.start(settings.value.allowOnlineRecognizer) { ev -> onSpeechEvent(ev) }\n        if (!ok) WakeWordService.resume()\n"),
    ("import app.sahayak.quickaccess.BubbleService\n", "import app.sahayak.quickaccess.BubbleService\nimport app.sahayak.speech.WakeWordService\n"),
])
p = R + r"\java\app\sahayak\ui\AssistantViewModel.kt"
s = io.open(p, encoding="utf-8").read()
# resume the wake word whenever listening ends, however it ends
s = s.replace("            is SpeechEvent.Final -> { _state.update { it.copy(partial = \"\", micLevel = 0f) }; submit(ev.alternatives.first()) }",
              "            is SpeechEvent.Final -> { _state.update { it.copy(partial = \"\", micLevel = 0f) }; WakeWordService.resume(); submit(ev.alternatives.first()) }")
s = s.replace("            is SpeechEvent.Error -> { _state.update { it.copy(phase = Phase.IDLE, partial = \"\", micLevel = 0f) }; say(ev.hindi, ExecutionStatus.FAILED) }",
              "            is SpeechEvent.Error -> { _state.update { it.copy(phase = Phase.IDLE, partial = \"\", micLevel = 0f) }; WakeWordService.resume(); say(ev.hindi, ExecutionStatus.FAILED) }")
s = s.replace("            SpeechEvent.Ended -> _state.update { if (it.phase == Phase.LISTENING) it.copy(phase = Phase.IDLE, micLevel = 0f) else it }",
              "            SpeechEvent.Ended -> { WakeWordService.resume(); _state.update { if (it.phase == Phase.LISTENING) it.copy(phase = Phase.IDLE, micLevel = 0f) else it } }")
s = s.replace("    fun stopListening() { c.speechIn.stop(); _state.update { it.copy(phase = Phase.IDLE, partial = \"\", micLevel = 0f) } }",
              "    fun stopListening() { c.speechIn.stop(); WakeWordService.resume(); _state.update { it.copy(phase = Phase.IDLE, partial = \"\", micLevel = 0f) } }\n\n    private fun hasMicPermission() = androidx.core.content.ContextCompat.checkSelfPermission(getApplication(), android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED\n\n    /** Turns the \"बिल्लू\" wake word on/off. Needs the mic and, to pop up over other apps, the overlay permission. */\n    fun setWakeWord(on: Boolean): Boolean {\n        val app = getApplication<Application>()\n        if (on && !hasMicPermission()) { requests.value = UiRequest.MicPermission; return false }\n        updateSettings { it.copy(wakeWordEnabled = on) }\n        if (on) WakeWordService.start(app) else WakeWordService.stop(app)\n        return true\n    }")
assert "WakeWordService.resume(); submit" in s and "fun setWakeWord" in s
io.open(p, "w", encoding="utf-8", newline="\n").write(s)

# ---- Quick sheet: on wake, listen; on leaving, give the mic back
edit(r"\java\app\sahayak\ui\QuickAssistActivity.kt", [
    ("    /** Opening the sheet means \"I want to talk\": start listening straight away. */",
     "    override fun onStop() {\n        super.onStop()\n        if (vm.state.value.phase == Phase.LISTENING) vm.stopListening()\n        app.sahayak.speech.WakeWordService.resume()\n        if (!isChangingConfigurations) finish() // the sheet is one-shot; the next wake opens a fresh one\n    }\n\n    /** Opening the sheet means \"I want to talk\": start listening straight away. */"),
])

# ---- Settings toggle
edit(r"\java\app\sahayak\ui\Screens.kt", [
    ("            item { ToggleRow(\"कहाँ दबाना है, बोलकर बताना\"",
     "            item {\n                val canOverlay = android.provider.Settings.canDrawOverlays(ctx)\n                ToggleRow(\"\\\"बिल्लू\\\" बोलकर जगाएँ\",\n                    \"स्क्रीन चालू और फोन खुला हो तो बस \\\"बिल्लू\\\" बोलिए — बिल्लू किसी भी ऐप के ऊपर खुल जाएगा। स्क्रीन बंद होते ही माइक बंद। इसमें थोड़ी बैटरी लगती है और माइक का हरा निशान दिखता है।\" +\n                        if (!canOverlay) \" (पहले 'दूसरे ऐप्स के ऊपर दिखाएँ' की अनुमति देनी होगी।)\" else \"\",\n                    s.wakeWordEnabled) { v ->\n                    if (v && !android.provider.Settings.canDrawOverlays(ctx)) {\n                        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,\n                            android.net.Uri.parse(\"package:\" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))\n                        vm.speakGuide(\"खुली हुई सूची में 'बिल्लू' के आगे वाला बटन चालू कीजिए, फिर पीछे आकर यह बटन दोबारा दबाइए।\")\n                    } else vm.setWakeWord(v)\n                }\n            }\n            item { ToggleRow(\"कहाँ दबाना है, बोलकर बताना\""),
])

# ---- Manifest
edit(r"\AndroidManifest.xml", [
    ("    <uses-permission android:name=\"android.permission.FOREGROUND_SERVICE_SPECIAL_USE\" />\n",
     "    <uses-permission android:name=\"android.permission.FOREGROUND_SERVICE_SPECIAL_USE\" />\n    <!-- \"बिल्लू\" wake word: microphone service, only while the screen is on and unlocked, only if turned on. -->\n    <uses-permission android:name=\"android.permission.FOREGROUND_SERVICE_MICROPHONE\" />\n"),
    ("        <service\n            android:name=\".quickaccess.BubbleService\"",
     "        <service\n            android:name=\".speech.WakeWordService\"\n            android:exported=\"false\"\n            android:foregroundServiceType=\"microphone\" />\n\n        <service\n            android:name=\".quickaccess.BubbleService\""),
])
print("ok")
