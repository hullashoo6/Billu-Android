import io
base = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\engine\src\main\kotlin\app\sahayak\engine"
def edit(rel, pairs):
    p = base + rel
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (rel, a)
        s = s.replace(a, b)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)
edit(r"\text\Concept.kt", [("RAM, MODEL, ANDROID, SLOW, CLEAN_UP,", "RAM, MODEL, ANDROID, SLUGGISH, CLEAN_UP,")])
edit(r"\text\Lexicon.kt", [("        w(SLOW, \"धीमा, धीमी, धीरे चल", "        w(SLUGGISH, \"धीमा, धीमी, धीरे चल")])
edit(r"\intent\Matchers.kt", [("((cl.has(SLOW) && (cl.hasAny(PHONE, DEVICE, APP_WORD)", "((cl.has(SLUGGISH) && (cl.hasAny(PHONE, DEVICE, APP_WORD)")])
print("ok")
