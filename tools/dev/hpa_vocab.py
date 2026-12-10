import io
E = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\engine\src\main\kotlin\app\sahayak\engine"
def edit(rel, pairs):
    p = E + rel
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (rel, a[:70])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

edit(r"\text\Lexicon.kt", [
 ("    private fun w(concept: Concept, forms: String) {\n        for (f in split(forms)) add(TextNormalizer.key(f).ifEmpty { f.trim() }, concept)\n    }",
  "    private fun w(concept: Concept, forms: String) {\n        for (f in split(forms)) { add(TextNormalizer.key(f).ifEmpty { f.trim() }, concept); remember(f) }\n    }\n\n    /** Every Devanagari word as written in this dictionary (with nukta etc.), for speech-recogniser biasing. */\n    private val spoken = HashSet<String>()\n    private fun remember(form: String) { form.split(' ').map { it.trim() }.filter { TextNormalizer.isDevanagari(it) }.forEach { spoken += it } }\n\n    /** Words the assistant understands, in normal spelling and in normalised spelling. */\n    fun vocabulary(): Set<String> = spoken + single.keys.filter { TextNormalizer.isDevanagari(it) } +\n        phrases.keys.flatMap { it.split(' ') }.filter { TextNormalizer.isDevanagari(it) }"),
 ("        for (suf in suffixes) add(TextNormalizer.key(s + suf), concept)\n",
  "        for (suf in suffixes) { add(TextNormalizer.key(s + suf), concept); remember(stem.trim() + suf) }\n"),
])
edit(r"\number\HindiNumbers.kt", [
 ("    private val units = HashMap<String, Int>()\n",
  "    private val units = HashMap<String, Int>()\n\n    /** All number words (normalised), for speech-recogniser biasing. */\n    fun vocabulary(): Set<String> = (units.keys + scales.keys + standalone.keys + prefixes.keys + doublers.keys).filter { TextNormalizer.isDevanagari(it) }.toSet()\n"),
])
print("ok")
