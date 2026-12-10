import pathlib, re
B = pathlib.Path(r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant")
E = B / "engine/src/main/kotlin/app/sahayak/engine"

def sub(path, old, new, count=1):
    p = E / path
    s = p.read_text(encoding="utf-8")
    if old not in s:
        raise SystemExit(f"NOT FOUND in {path}: {old[:80]}")
    s = s.replace(old, new, count)
    p.write_text(s, encoding="utf-8")

# --- lexicon
sub("text/Lexicon.kt", 'w(FACTORY_RESET, "फैक्ट्री रीसेट, फ़ैक्टरी रीसेट, रीसेट, factory reset, reset, फॉर्मेट")',
    'w(FACTORY_RESET, "फैक्ट्री रीसेट, फ़ैक्टरी रीसेट, फैक्टरी रिसेट, factory reset, फोन रीसेट, फोन फॉर्मेट, फोन को रीसेट, फोन को फॉर्मेट, phone reset, phone format")')
sub("text/Lexicon.kt", 'w(FILLER, "वो, वह, यह, ये, इसे, उसे, इसको, उसको, बस, अब,', 'w(FILLER, "वो, वह, यह, ये, इसे, उसे, इसको, उसको, अब,')
sub("text/Lexicon.kt", 'tez, tej, jyada, zyada, jada, upar, high, higher, more loud, बड़ा कर")',
    'tez, tej, jyada, zyada, jada, upar, high, higher, more loud, बड़ा कर, अप, जोर से, ज़ोर से, zor se, jor se, loud")')
sub("text/Lexicon.kt", 'neeche, niche, low, less")', 'neeche, niche, low, less, डाउन")')
sub("text/Lexicon.kt", 'w(TIMES, "गुणा, गुना, इंटू, टाइम्स, *, ×, into, times, multiply, guna")',
    'w(TIMES, "गुणा, गुना, इंटू, टाइम्स, *, ×, x, into, times, multiply, guna")')
sub("text/Lexicon.kt", 'w(SEARCH, "सर्च, पता करो,', 'w(SEARCH, "गूगल करो, गूगल कर दो, google karo, सर्च, पता करो,')

# --- clause payload marker: allow "बनाओ की"/"note banao ki" (guarded against "बनाने की")
sub("intent/Clause.kt", "private val kiVerbs = setOf(Concept.WRITE, Concept.SEND, Concept.TELL, Concept.SPEAK, Concept.REMIND)",
    "private val kiVerbs = setOf(Concept.WRITE, Concept.SEND, Concept.TELL, Concept.SPEAK, Concept.REMIND, Concept.CREATE, Concept.SAVE)")

# --- numbers: drop the "-र" heuristic that turned "दोपहर दो बजे" into a verb
sub("number/HindiNumbers.kt", 'if (prev.endsWith("ा") || prev.endsWith("ो") || prev.endsWith("र")) {',
    'if (prev.endsWith("ा") || prev.endsWith("ो")) {')

# --- time: find numbers on the full token list so context after the number is visible
sub("time/HindiTime.kt", """                val spans = HindiNumbers.findAll(tokens.subList(0, i))
                val span = spans.lastOrNull()?.takeIf { it.endExclusive == i } ?: continue""",
    """                val span = HindiNumbers.findAll(tokens).lastOrNull { it.endExclusive == i } ?: continue""")
sub("time/HindiTime.kt", "val span = HindiNumbers.findAll(tokens.subList(0, i)).lastOrNull()?.takeIf { it.endExclusive == i }",
    "val span = HindiNumbers.findAll(tokens).lastOrNull { it.endExclusive == i }")

# --- extract: keep honorifics with names; HALF before bare numbers
sub("intent/Extract.kt", """        val r = trim(cl, start, post)
        if (r.isEmpty()) return null""",
    """        var r = trim(cl, start, post)
        if (r.isEmpty()) return null
        // keep honorifics that belong to the name: "सुरेश जी", "शर्मा साहब", "rahul ji"
        if (r.last + 1 < post && cl.tokens[r.last + 1] in HONORIFICS) r = r.first..(r.last + 1)""")
sub("intent/Extract.kt", "    data class Person(val name: String, val relation: String?, val range: IntRange)",
    "    data class Person(val name: String, val relation: String?, val range: IntRange)\n    val HONORIFICS = setOf(\"जी\", \"ji\", \"साहब\", \"sahab\", \"जी\")")
sub("intent/Extract.kt", """        val spans = HindiNumbers.findAll(cl.tokens)
        for (s in spans) {""", """        if (cl.has(HALF_WORD) && !cl.has(PERCENT)) return 50.0
        val spans = HindiNumbers.findAll(cl.tokens)
        for (s in spans) {""")
print("ok")
