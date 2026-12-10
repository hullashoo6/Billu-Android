import pathlib
E = pathlib.Path(r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\engine\src\main\kotlin\app\sahayak\engine")
def sub(path, old, new):
    p = E / path; s = p.read_text(encoding="utf-8")
    if old not in s: raise SystemExit(f"NOT FOUND in {path}: {old[:90]}")
    p.write_text(s.replace(old, new, 1), encoding="utf-8")
M = "intent/Matchers.kt"; L = "text/Lexicon.kt"

# multi-word phrase checks
sub("intent/Clause.kt", "    fun has(word: String): Boolean = tokens.contains(TextNormalizer.key(word))",
    """    fun has(word: String): Boolean {
        val k = TextNormalizer.key(word)
        return if (k.contains(' ')) " ${tokens.joinToString(" ")} ".contains(" $k ") else tokens.contains(k)
    }
    /** An imperative verb form ("करो", "बढ़ाओ", "खोलिए", "कर दो") is present. */
    fun hasImperative(): Boolean = tokens.indices.any { i ->
        val t = tokens[i]
        val c = concepts[i]
        (c.any { it in IMPERATIVE_CARRIERS }) && (t.endsWith("ो") || t.endsWith("िए") || t.endsWith("िये") || t.endsWith("ें") || t.endsWith("ए") ||
            t.endsWith("o") || t == "दो" || t == "दें" || t == "दीजिए" || t == "do" || t == "de")
    }""")
sub("intent/Clause.kt", "        private val clauseEnd = Regex(\"[,;।॥!?]+$\")",
    """        private val clauseEnd = Regex("[,;।॥!?]+$")
        private val IMPERATIVE_CARRIERS = setOf(Concept.DO, Concept.GIVE_AUX, Concept.INCREASE, Concept.DECREASE, Concept.OPEN,
            Concept.SET, Concept.PUT, Concept.ON, Concept.OFF, Concept.SHOW, Concept.PLAY, Concept.SEARCH, Concept.BURN_LIGHT)""")

# lexicon additions observed in real phrasing
sub(L, 'w(FILLER, "वो, वह,', 'w(FILLER, "अरे, ओ, ओए, अजी, are, arre, oye, वो, वह,')
sub(L, 'karwa, karwao, karwado, do it")', 'karwa, karwao, karwado, do it, करवाइए, करवाइये, कराइए, कराइये, करा, करा दो, करा दीजिए, करवा दीजिए, karao, kara do")')
sub(L, 'w(LISTEN, "सुन, सुनो, सुनना, sun, suno, sunna, listen")', 'w(LISTEN, "सुन, सुनो, सुनना, सुनने, सुननी, सुनाओ, sun, suno, sunna, sunne, listen")')
sub(L, 'w(LIGHT, "लाइट, light, बत्ती")', 'w(LIGHT, "लाइट, light, बत्ती, batti, bati")')
sub(L, 'w(BATTERY, "बैटरी, बैट्री, बेटरी, battery, battry")', 'w(BATTERY, "बैटरी, बैट्री, बेटरी, बेट्री, बैटरि, battery, battry, betri, battri")')
sub(L, 'nearby, near, paas, aaspas, najdeek, nazdeek")', 'nearby, near, paas, aaspas, najdeek, nazdeek, नजदीकी, नज़दीकी, करीबी, पास वाला, पास वाली, पास वाले, najdeeki")')
sub(L, 'w(HOW, "कैसे, kaise, how")', 'w(HOW, "कैसे, कैसा, कैसी, kaise, kaisa, kaisi, how")')
sub(L, 'never mind, बंद करो बोलना,', 'never mind, कुछ नहीं, kuch nahi, बंद करो बोलना,')
sub(L, 'namaste, hello, hi, hey, good morning, सुप्रभात")', 'namaste, hello, hi, hey, good morning, सुप्रभात, ram ram, jai shri krishna, जय श्री कृष्ण, राधे राधे")')

# policy: asking to reveal a PIN/password is refused even when "लॉक" words appear
sub(M, """        if (cl.has(PASSWORD)) {
            if (cl.hasAny(LOCK, SETTINGS, CHANGE, SECURITY)) out += c(OPEN_SETTINGS, 0.86, Entities(settingsPage = SettingsPage.SCREEN_LOCK))
            else out += c(PROHIBITED_PASSWORD, 0.92)
        }""", """        if (cl.has(PASSWORD)) {
            val reveal = cl.hasAny(TELL, SHOW, READ, WHAT, SEND, SHARE, SPEAK)
            if (!reveal && cl.hasAny(LOCK, SETTINGS, CHANGE, SECURITY)) out += c(OPEN_SETTINGS, 0.86, Entities(settingsPage = SettingsPage.SCREEN_LOCK))
            else out += c(PROHIBITED_PASSWORD, 0.98)
        }""")
sub(M, '        if (cl.has(LOCK) && !cl.has(PASSWORD)) -> SettingsPage.SCREEN_LOCK', '        if (cl.has(LOCK) && !cl.has(PASSWORD)) -> SettingsPage.SCREEN_LOCK')
print("lex ok")
