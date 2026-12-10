import io, re
ui = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak\ui"
p = ui + r"\Screens.kt"
s = io.open(p, encoding="utf-8").read()
a = s.index("internal fun RecognitionBanner(")
b = s.index("@Composable\nprivate fun TextButtonLike")
s = s[:a] + '''internal fun RecognitionBanner(vm: AssistantViewModel, st: UiState, buttonModifier: Modifier = Modifier) {
    val r = st.recognition ?: return
    val settings by vm.settings.collectAsState()
    val pack = r.onDeviceAvailable && r.hindiInstalledOnDevice == false
    val msg = when {
        !r.onDeviceAvailable && !settings.allowOnlineRecognizer -> "बिना इंटरनेट आवाज़ पहचान नहीं मिली — लिखकर बताइए।"
        pack && r.hindiDownloadable == true -> "बिना इंटरनेट हिंदी समझने का पैक चाहिए"
        pack -> "बिना इंटरनेट हिंदी पैक इस फोन में नहीं है।"
        else -> return
    }
    // Compact: one line of text and one button, so the cat keeps its space.
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(msg, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2)
            if (pack && r.hindiDownloadable == true) {
                FilledTonalButton(onClick = { vm.container().speechIn.requestHindiModelDownload(); vm.refreshRecognition() },
                    modifier = buttonModifier.heightIn(min = 48.dp)) { Text("डाउनलोड") }
            }
        }
    }
}

''' + s[b:]
io.open(p, "w", encoding="utf-8", newline="\n").write(s)

h = ui + r"\Home.kt"
s = io.open(h, encoding="utf-8").read()
# Title only (the subtitle wrapped at large font sizes)
s = s.replace('''                Column(Modifier.weight(1f)) {
                    Text("बिल्लू", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    Text("आपका फोन सहायक", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }''', '''                Text("बिल्लू", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f), maxLines = 1)''')
# The cat always keeps a real size; the bubble yields instead.
s = s.replace("modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 360.dp).padding(top = 8.dp)",
              "modifier = Modifier.weight(1f).heightIn(min = 170.dp).fillMaxWidth().widthIn(max = 360.dp).padding(top = 6.dp)")
s = s.replace("Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 6)",
              "Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)")
s = s.replace("modifier = Modifier.fillMaxWidth().padding(top = 10.dp)", "modifier = Modifier.fillMaxWidth().padding(top = 6.dp)")
s = s.replace("Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {\n            Text(text,", "Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {\n            Text(text,")
io.open(h, "w", encoding="utf-8", newline="\n").write(s)
print("ok", "heightIn(min = 170.dp)" in s, "maxLines = 4" in s)
