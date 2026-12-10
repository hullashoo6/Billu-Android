import io
ui = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak\ui"
h = ui + r"\Home.kt"
s = io.open(h, encoding="utf-8").read()
a = s.index("            // ---------------- stage: speech bubble + cat")
b = s.index("            if (st.mimic) Pill(")
stage = '''            // ---------------- stage: speech bubble + cat
            // Roomy screens: bubble above a big cat. Tight screens (buttons, keyboard, big fonts):
            // cat beside the bubble, so it is always visible and can point.
            val reply = st.transcript.lastOrNull { !it.fromUser }
            val bubbleText = when {
                st.phase == Phase.LISTENING -> st.partial.ifBlank { "सुन रहा हूँ…" }
                reply != null -> reply.text
                else -> "नमस्ते! मैं बिल्लू हूँ। माइक दबाकर बोलिए, मैं आपके फोन का काम कर दूँगा।"
            }
            val bubbleStatus = statusLabelFor(if (st.phase == Phase.LISTENING) null else reply?.status)
            val catView: @Composable (Modifier) -> Unit = { m ->
                Cat(mood = mood, talking = talking, wordPulse = wordPulse, micLevel = st.micLevel, pointAngle = pointAngle,
                    modifier = m.onGloballyPositioned { catRect = it.boundsInRoot() }, onTap = vm::onCatTapped)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
                if (maxHeight >= 330.dp) {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedContent(bubbleText, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "bubble") { text ->
                            SpeechBubble(text, bubbleStatus, dark, maxLines = 4)
                        }
                        catView(Modifier.weight(1f).fillMaxWidth().widthIn(max = 360.dp).padding(top = 6.dp))
                        st.transcript.lastOrNull { it.fromUser }?.takeIf { st.phase != Phase.LISTENING }?.let {
                            Text("आप: ${it.text}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                } else {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        catView(Modifier.fillMaxHeight().widthIn(min = 96.dp, max = 150.dp).weight(0.38f))
                        Box(Modifier.weight(0.62f).padding(start = 8.dp)) {
                            SpeechBubble(bubbleText, bubbleStatus, dark, maxLines = ((maxHeight.value - 40f) / 30f).toInt().coerceIn(2, 6))
                        }
                    }
                }
            }

'''
s = s[:a] + stage + s[b:]
# SpeechBubble takes maxLines
s = s.replace("private fun SpeechBubble(text: String, status: String?, dark: Boolean) {", "private fun SpeechBubble(text: String, status: String?, dark: Boolean, maxLines: Int = 4) {")
s = s.replace("Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)",
              "Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = maxLines, overflow = TextOverflow.Ellipsis)")
# Banner only when nothing else needs the space
s = s.replace("            RecognitionBanner(vm, st, Modifier.target(TapTarget.HINDI_PACK))",
              "            if (st.awaiting == null && !typing) RecognitionBanner(vm, st, Modifier.target(TapTarget.HINDI_PACK))")
# Text box closes after sending
s = s.replace("keyboardActions = KeyboardActions(onSend = { vm.submit(typed); typed = \"\" }),",
              "keyboardActions = KeyboardActions(onSend = { vm.submit(typed); typed = \"\"; typing = false }),")
s = s.replace('RoundIcon(Icons.AutoMirrored.Filled.Send, "भेजिए") { vm.submit(typed); typed = "" }',
              'RoundIcon(Icons.AutoMirrored.Filled.Send, "भेजिए") { vm.submit(typed); typed = ""; typing = false }')
s = s.replace("import androidx.compose.foundation.layout.Box\n",
              "import androidx.compose.foundation.layout.Box\nimport androidx.compose.foundation.layout.BoxWithConstraints\nimport androidx.compose.foundation.layout.fillMaxHeight\n")
s = s.replace("import androidx.compose.ui.text.style.TextAlign\n", "import androidx.compose.ui.text.style.TextAlign\nimport androidx.compose.ui.text.style.TextOverflow\n")
io.open(h, "w", encoding="utf-8", newline="\n").write(s)

p = ui + r"\Screens.kt"
t = io.open(p, encoding="utf-8").read()
t = t.replace('pack && r.hindiDownloadable == true -> "बिना इंटरनेट हिंदी समझने का पैक चाहिए"', 'pack && r.hindiDownloadable == true -> "हिंदी आवाज़-पैक चाहिए"')
io.open(p, "w", encoding="utf-8", newline="\n").write(t)
print("ok")
