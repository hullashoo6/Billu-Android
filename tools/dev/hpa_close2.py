import io, re
p = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\engine\src\main\kotlin\app\sahayak\engine\AssistantEngine.kt"
s = io.open(p, encoding="utf-8").read()
m = re.search(r"\n    private companion object WakeWord \{\n(        val WAKE_PREFIX = .*?)\n    \}\n\}\n$", s, re.S)
assert m, "companion not found"
decl = m.group(1).strip().replace("val WAKE_PREFIX", "private val WAKE_PREFIX")
s = s[:m.start()] + "\n}\n\n/** The assistant's own name at the start of a sentence (\"अरे बिल्लू, …\"). */\n" + decl + "\n"
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("ok")
