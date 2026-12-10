import io
R = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak"
def edit(rel, pairs):
    p = R + rel
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (rel, a[:80])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

edit(r"\speech\SpeechInput.kt", [
 # status gets Google's offline Hindi
 ("    val anyRecognizer: Boolean,\n)",
  "    val anyRecognizer: Boolean,\n    /** The phone's default (Google) recogniser has Hindi installed for offline use. null = unknown. */\n    val googleHindiOffline: Boolean? = null,\n    /** Google's speech app is present, so its offline Hindi pack can be added. */\n    val googleSpeechApp: Boolean = false,\n)"),
 ("        val cb: (RecognitionStatus) -> Unit = { st -> lastStatus = st; callback(st) }\n        if (Build.VERSION.SDK_INT < 33 || !base.onDeviceAvailable) { cb(base); return }\n        checkApi33(base, cb)",
  "        val cb: (RecognitionStatus) -> Unit = { st -> checkGoogle(st) { full -> lastStatus = full; callback(full) } }\n        if (Build.VERSION.SDK_INT < 33 || !base.onDeviceAvailable) { cb(base); return }\n        checkApi33(base, cb)"),
 ("    /** Android 13+: asks the system to download the on-device Hindi model (system shows its own UI). */",
  """    /** Is Google's Hindi offline pack installed in the phone's default recogniser? (Android 13+) */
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
            Intent("com.google.android.libraries.speech.modelmanager.languagepack.settings.AddLanguagesActivity").setPackage(GOOGLE_SPEECH),
            Intent("com.google.android.libraries.speech.modelmanager.languagepack.settings.SettingsActivity").setPackage(GOOGLE_SPEECH),
            Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS),
        )
        return tries.any { i -> runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false) }
    }

    /** Android 13+: asks the system to download the on-device Hindi model (system shows its own UI). */"""),
 # use Google offline when its Hindi pack is installed
 ("        if (useOwnModel(allowOnline)) { vosk.start(onEvent); return true }\n        val m = mode(allowOnline)\n        val rec = when (m) {",
  "        val googleOffline = lastStatus?.googleHindiOffline == true && !phoneLacksHindi\n        if (!googleOffline && useOwnModel(allowOnline)) { vosk.start(onEvent); return true }\n        val m = if (googleOffline) RecognizerMode.SYSTEM_ONLINE_ALLOWED else mode(allowOnline)\n        val rec = when (m) {"),
 ("        return runCatching { rec.startListening(intent(preferOffline = m == RecognizerMode.ON_DEVICE)); true }",
  "        return runCatching { rec.startListening(intent(preferOffline = m == RecognizerMode.ON_DEVICE || googleOffline)); true }"),
])
p = R + r"\speech\SpeechInput.kt"
s = io.open(p, encoding="utf-8").read()
s = s.rstrip()
assert s.endswith("}")
s = s[:-1] + "\n    companion object { const val GOOGLE_SPEECH = \"com.google.android.tts\" }\n}\n"
io.open(p, "w", encoding="utf-8", newline="\n").write(s)

# Banner: offer Google's offline Hindi pack, with spoken guidance
p = R + r"\ui\Screens.kt"
s = io.open(p, encoding="utf-8").read()
a = s.index("internal fun RecognitionBanner(")
b = s.index("@Composable\nprivate fun TextButtonLike")
s = s[:a] + '''internal fun RecognitionBanner(vm: AssistantViewModel, st: UiState, buttonModifier: Modifier = Modifier) {
    val r = st.recognition ?: return
    if (!(r.googleSpeechApp && r.googleHindiOffline == false)) return
    // Google's offline Hindi pack makes listening far more accurate, still without internet.
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("अच्छी तरह सुनने के लिए हिंदी पैक लगाएँ", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2)
            FilledTonalButton(onClick = { vm.openHindiPack() }, modifier = buttonModifier.heightIn(min = 48.dp)) { Text("पैक लगाएँ") }
        }
    }
}

''' + s[b:]
io.open(p, "w", encoding="utf-8", newline="\n").write(s)

edit(r"\ui\AssistantViewModel.kt", [
 ("            r != null && r.onDeviceAvailable && r.hindiInstalledOnDevice == false && r.hindiDownloadable == true && !settings.value.allowOnlineRecognizer -> TapTarget.HINDI_PACK",
  "            r != null && r.googleSpeechApp && r.googleHindiOffline == false -> TapTarget.HINDI_PACK"),
 ("        TapTarget.HINDI_PACK -> \"ऊपर 'हिंदी पैक डाउनलोड करें' बटन दबाइए, ताकि मैं बिना इंटरनेट आपकी आवाज़ समझ सकूँ।\"",
  "        TapTarget.HINDI_PACK -> \"ऊपर 'पैक लगाएँ' बटन दबाइए। फिर खुली सूची में 'हिन्दी' ढूँढकर उसके आगे का डाउनलोड वाला निशान दबाइए। इससे मैं बिना इंटरनेट आपकी बात ठीक से समझ पाऊँगा।\""),
 ("    /** Spoken help for a step the user does on a system screen we just opened. */",
  """    /** Opens Google's offline-languages screen and says what to tap there. */
    fun openHindiPack() {
        if (c.speechIn.openGoogleLanguagePacks())
            speakGuide("Google की भाषा वाली सूची खुल गई है। उसमें 'हिन्दी' या 'Hindi (India)' ढूँढिए और उसके आगे वाले डाउनलोड के निशान को दबाइए। डाउनलोड पूरा होने पर पीछे आइए — फिर मैं आपकी बात बहुत अच्छे से समझूँगा।")
        else speakGuide("Google की भाषा सेटिंग नहीं खुल पाई। फोन की सेटिंग में 'Speech Services by Google' खोलकर ऑफ़लाइन भाषाओं में हिन्दी जोड़िए।")
    }

    /** Spoken help for a step the user does on a system screen we just opened. */"""),
 # log the status in debug builds so it can be checked on the PC
 ("        _state.update { it.copy(recognition = st) }\n",
  "        _state.update { it.copy(recognition = st) }\n        if (app.sahayak.BuildConfig.DEBUG) android.util.Log.i(\"BilluHeard\", \"status: $st\")\n"),
])
print("ok")
