import re, io
p = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak\ui\Screens.kt"
s = io.open(p, encoding="utf-8").read()
# 1) route the main screen to the new HomeScreen
s = s.replace("Screen.ASSISTANT -> AssistantScreen(vm, st, hasMic)", "Screen.ASSISTANT -> HomeScreen(vm, st, hasMic)")
# 2) drop the old AssistantScreen composable (from its annotation to RecognitionBanner)
a = s.index("// =============================================================================== main screen")
b = s.index("@Composable\nprivate fun RecognitionBanner")
s = s[:a] + s[b:]
# 3) RecognitionBanner takes a modifier for its download button (the cat can point at it)
s = s.replace("private fun RecognitionBanner(vm: AssistantViewModel, st: UiState) {", "internal fun RecognitionBanner(vm: AssistantViewModel, st: UiState, buttonModifier: Modifier = Modifier) {")
s = s.replace('TextButtonLike("हिंदी पैक डाउनलोड करें") {', 'TextButtonLike("हिंदी पैक डाउनलोड करें", buttonModifier) {')
s = s.replace("private fun TextButtonLike(text: String, onClick: () -> Unit) {\n    OutlinedButton(onClick = onClick, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) { Text(text) }",
              "private fun TextButtonLike(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {\n    OutlinedButton(onClick = onClick, modifier = modifier.padding(top = 8.dp).heightIn(min = 48.dp)) { Text(text) }")
s = s.replace("private fun Bubble(t: Turn)", "internal fun Bubble(t: Turn)")
s = s.replace("private fun statusLabel(s: ExecutionStatus?)", "internal fun statusLabelPublic(s: ExecutionStatus?)")
s = s.replace("statusLabel(t.status)", "statusLabelPublic(t.status)")
# 4) old StatusLine / MicButton are no longer used
for name in ["StatusLine", "MicButton"]:
    m = re.search(r"@Composable\nprivate fun %s\(.*?\n}\n" % name, s, re.S)
    if m: s = s[:m.start()] + s[m.end():]
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("ok", "AssistantScreen(" in s, "MicButton" in s, "StatusLine" in s)
