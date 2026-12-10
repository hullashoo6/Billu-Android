import io
R = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak"
def edit(rel, pairs):
    p = R + rel
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (rel, a[:70])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

edit(r"\speech\SpeechOutput.kt", [
 ("    private var rate = 0.95f\n    private var pitch = 1.05f\n",
  "    private var rate = 0.95f\n    private var pitch = 1.25f\n    /** बिल्लू's natural on-device neural voice; the phone's TTS is the fallback. */\n    private val neural = NeuralVoice(context)\n    private var useNeural = true\n    private var utterance = 0L\n"),
 ("    fun init() {\n        if (tts != null) return\n",
  "    fun init() {\n        if (useNeural) neural.prewarm()\n        if (tts != null) return\n"),
 ("    fun configure(rate: Float, pitch: Float, voiceName: String) {\n        this.rate = rate; this.pitch = pitch\n",
  "    fun configure(rate: Float, pitch: Float, voiceName: String, natural: Boolean = true) {\n        this.rate = rate; this.pitch = pitch\n        if (natural && !useNeural) neural.prewarm()\n        useNeural = natural\n"),
 ("    fun speak(text: String, pitchOverride: Float? = null) {\n        val t = tts\n",
  """    fun speak(text: String, pitchOverride: Float? = null) {
        if (useNeural && !neural.failed) {
            if (inCall()) return
            runCatching { tts?.stop() }
            val my = ++utterance
            _speaking.value = true
            neural.speak(sentences(spokenForm(text)), pitchOverride ?: pitch, if (pitchOverride != null) rate * 1.1f else rate,
                onStart = { _wordPulse.value = SystemClock.uptimeMillis() },
                onPulse = { _wordPulse.value = SystemClock.uptimeMillis() },
                onDone = { if (my == utterance) _speaking.value = false })
            return
        }
        val t = tts
"""),
 ("    fun stop() { runCatching { tts?.stop() }; _speaking.value = false }",
  "    fun stop() { utterance++; neural.stop(); runCatching { tts?.stop() }; _speaking.value = false }\n\n    /** True when बिल्लू's own natural voice is in use (not the phone's). */\n    fun naturalVoiceActive() = useNeural && !neural.failed"),
 ("    fun shutdown() { runCatching { tts?.shutdown() }; tts = null; _status.value = TtsStatus() }",
  "    fun shutdown() { neural.release(); runCatching { tts?.shutdown() }; tts = null; _status.value = TtsStatus() }"),
])

edit(r"\data\SettingsStore.kt", [
 ("    val voicePitch: Float = 1.05f,", "    val voicePitch: Float = 1.25f,\n    /** बिल्लू's natural on-device voice (neural). Off = the phone's own text-to-speech voice. */\n    val naturalVoice: Boolean = true,"),
 ("        val GUIDE = booleanPreferencesKey(\"tap_guidance\")\n", "        val GUIDE = booleanPreferencesKey(\"tap_guidance\")\n        val NATURAL = booleanPreferencesKey(\"natural_voice\")\n"),
 ("        voicePitch = (p[K.PITCH] ?: 1.05f).coerceIn(0.6f, 1.6f),", "        voicePitch = (p[K.PITCH] ?: 1.25f).coerceIn(0.6f, 1.6f),\n        naturalVoice = p[K.NATURAL] ?: true,"),
 ("        p[K.GUIDE] = n.tapGuidance\n", "        p[K.GUIDE] = n.tapGuidance\n        p[K.NATURAL] = n.naturalVoice\n"),
])

edit(r"\ui\AssistantViewModel.kt", [
 ("settings.collect { c.speechOut.configure(it.speechRate, it.voicePitch, it.voiceName) }",
  "settings.collect { c.speechOut.configure(it.speechRate, it.voicePitch, it.voiceName, it.naturalVoice) }"),
 ("        c.speechOut.configure(s.speechRate, s.voicePitch, name)\n",
  "        c.speechOut.configure(s.speechRate, s.voicePitch, name, s.naturalVoice)\n"),
])

# Settings: natural-voice switch + cute preset, above the phone-voice list
edit(r"\ui\Screens.kt", [
 ("    Column(Modifier.padding(vertical = 6.dp)) {\n        Text(\"आवाज़ की ऊँचाई (पिच): ${\"%.2f\".format(s.voicePitch)}\", style = MaterialTheme.typography.bodyLarge)",
  """    Column(Modifier.padding(vertical = 6.dp)) {
        ToggleRow("बिल्लू की असली (प्राकृतिक) आवाज़",
            "फोन के अंदर चलने वाली नई आवाज़ — ज़्यादा इंसानी लगती है। बंद करने पर फोन की अपनी आवाज़ इस्तेमाल होगी। (यह आवाज़ सिर्फ़ निजी इस्तेमाल के लिए है।)",
            s.naturalVoice) { v -> vm.updateSettings { it.copy(naturalVoice = v) }; vm.previewVoice(s.voiceName) }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.updateSettings { it.copy(voicePitch = 1.3f, speechRate = 1.0f) }; vm.previewVoice(s.voiceName) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("प्यारी") }
            OutlinedButton(onClick = { vm.updateSettings { it.copy(voicePitch = 1.12f, speechRate = 0.95f) }; vm.previewVoice(s.voiceName) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("हल्की प्यारी") }
            OutlinedButton(onClick = { vm.updateSettings { it.copy(voicePitch = 1.0f, speechRate = 0.95f) }; vm.previewVoice(s.voiceName) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("सामान्य") }
        }
        Text("आवाज़ की ऊँचाई (पिच): ${"%.2f".format(s.voicePitch)}", style = MaterialTheme.typography.bodyLarge)"""),
])
print("ok")
