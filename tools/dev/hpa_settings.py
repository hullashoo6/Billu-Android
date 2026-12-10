import io
p = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak\ui\Screens.kt"
s = io.open(p, encoding="utf-8").read()
anchor = "            item {\n                val r = st.recognition\n"
assert anchor in s
block = '''            item { VoiceSection(vm) }
            item { SectionTitle("हर ऐप में बिल्लू") }
            item {
                val canOverlay = android.provider.Settings.canDrawOverlays(ctx)
                ToggleRow("तैरता हुआ बिल्लू बटन",
                    "किसी भी ऐप के ऊपर एक छोटा बिल्लू दिखेगा। उसे दबाकर कहीं से भी बोलिए। लंबा दबाने पर बटन हट जाता है।" +
                        if (!canOverlay) " (पहले 'दूसरे ऐप्स के ऊपर दिखाएँ' की अनुमति देनी होगी — मैं वह सेटिंग खोल दूँगा।)" else "",
                    s.bubbleEnabled && canOverlay) { v ->
                    if (v && !android.provider.Settings.canDrawOverlays(ctx)) {
                        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        vm.speakGuide("खुली हुई सूची में 'फोन सहायक' के आगे वाला बटन चालू कीजिए, फिर पीछे आकर यह बटन दोबारा दबाइए।")
                    } else {
                        vm.updateSettings { it.copy(bubbleEnabled = v) }
                        if (v) app.sahayak.quickaccess.BubbleService.start(ctx) else app.sahayak.quickaccess.BubbleService.stop(ctx)
                    }
                }
            }
            item {
                NavRow("बिल्लू को फोन का सहायक बनाएँ", "होम बटन लंबा दबाने पर बिल्लू खुलेगा। खुली सूची में 'डिजिटल असिस्टेंट ऐप' चुनकर 'फोन सहायक' चुनिए।") {
                    val i = android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { ctx.startActivity(i) }.onFailure { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    vm.speakGuide("खुली सेटिंग में 'डिजिटल असिस्टेंट ऐप' दबाइए, फिर 'फोन सहायक' चुनिए।")
                }
            }
            item { ToggleRow("कहाँ दबाना है, बोलकर बताना", "जब आपको कोई बटन दबाना हो और आप कुछ देर न दबाएँ, तो बिल्लू बोलकर बताएगा और पंजे से दिखाएगा।", s.tapGuidance) { v -> vm.updateSettings { it.copy(tapGuidance = v) } } }
'''
s = s.replace(anchor, block + anchor, 1)
s += '''

/** Voice picker: every offline Hindi voice on this phone, with a "सुनें" preview, plus pitch. */
@Composable
private fun VoiceSection(vm: AssistantViewModel) {
    val c = vm.container()
    val s by vm.settings.collectAsState()
    val voices by c.speechOut.voices.collectAsState()
    val tts by c.speechOut.status.collectAsState()
    val ctx = LocalContext.current
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("आवाज़ की ऊँचाई (पिच): ${"%.2f".format(s.voicePitch)}", style = MaterialTheme.typography.bodyLarge)
        Slider(value = s.voicePitch, onValueChange = { v -> vm.updateSettings { it.copy(voicePitch = v) } }, valueRange = 0.7f..1.4f, steps = 13)
        Text("आवाज़ चुनिए", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        if (voices.isEmpty()) Text("बिना इंटरनेट वाली हिंदी आवाज़ नहीं मिली। नीचे से डाउनलोड कीजिए।", style = MaterialTheme.typography.bodyMedium)
        val current = s.voiceName.ifEmpty { tts.voiceName ?: "" }
        voices.forEach { v ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { vm.updateSettings { it.copy(voiceName = v.name) } },
                verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.RadioButton(selected = v.name == current, onClick = { vm.updateSettings { it.copy(voiceName = v.name) } })
                Text(v.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {
                    vm.updateSettings { it.copy(voiceName = v.name) }
                    vm.previewVoice(v.name)
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("सुनें") }
            }
        }
        TextButtonLike("और अच्छी आवाज़ें डाउनलोड करें") { runCatching { ctx.startActivity(c.speechOut.installDataIntent()) } }
    }
}
'''
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("ok")
