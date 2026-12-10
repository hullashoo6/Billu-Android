import pathlib
B = pathlib.Path(r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant")
E = B / "engine/src/main/kotlin/app/sahayak/engine"
def sub(path, old, new):
    p = E / path; s = p.read_text(encoding="utf-8")
    if old not in s: raise SystemExit(f"NOT FOUND in {path}: {old[:90]}")
    p.write_text(s.replace(old, new, 1), encoding="utf-8")
M = "intent/Matchers.kt"

# calls: a spoken/typed phone number + phone/call/number word + any request verb is a call
sub(M, """        val phone = HindiNumbers.phoneNumber(cl.tokens)
        // Tell number""", """        val phone = HindiNumbers.phoneNumber(cl.tokens)
        val callByNumber = phone != null && cl.hasAny(PHONE, CALL, NUMBER) && cl.hasAny(DO, CONNECT, PUT, GIVE_AUX)
        // Tell number""")
sub(M, "        if (!callWord && !dialer) return out", "        if (!callWord && !dialer && !callByNumber) return out")
sub(M, "        if (dialer && !cl.has(KO) && phone == null) { out += c(OPEN_DIALER, 0.88); return out }",
       "        if (dialer && !cl.has(KO) && phone == null) { out += c(OPEN_DIALER, 0.96); return out }")

# flashlight status: "टॉर्च चालू है क्या"
sub(M, "            cl.isQuery() && !cl.hasAny(ON, BURN_LIGHT, START, DO) -> listOf(c(FLASHLIGHT_STATUS, base - 0.05))",
       "            (cl.isQuestion || cl.has(QUESTION)) && cl.has(IS_ARE) && !cl.hasAny(DO, GIVE_AUX, BURN_LIGHT, PUT) -> listOf(c(FLASHLIGHT_STATUS, base))")
# display: torch brightness belongs to the flashlight
sub(M, """        val bright = cl.has(BRIGHTNESS) || (cl.has(SCREEN) && cl.has(LIGHT)) ||""",
       """        if (cl.has(FLASHLIGHT)) return out
        val bright = cl.has(BRIGHTNESS) || (cl.has(SCREEN) && cl.has(LIGHT)) ||""")

# settings: never compete with search; generic settings page only when nothing more specific was said
sub(M, """        val wantsSettings = cl.hasAny(SETTINGS, OPEN, CHANGE, DO, WANT, NEED, SET, BIG, SMALL, INCREASE, DECREASE, SHOW)
        if (!wantsSettings) return emptyList()""",
       """        val wantsSettings = cl.hasAny(SETTINGS, OPEN, CHANGE, DO, WANT, NEED, SET, BIG, SMALL, INCREASE, DECREASE, SHOW)
        if (!wantsSettings || cl.hasAny(SEARCH, YOUTUBE)) return emptyList()""")
sub(M, """        val strong = cl.has(SETTINGS) || cl.has(OPEN)
        return listOf(c(OPEN_SETTINGS, if (strong) 0.9 else 0.82, Entities(settingsPage = page)))""",
       """        val strong = cl.has(SETTINGS) || cl.has(OPEN)
        val score = when {
            page == SettingsPage.MAIN -> if (cl.size <= 3) 0.9 else 0.7
            strong -> 0.9
            else -> 0.82
        }
        return listOf(c(OPEN_SETTINGS, score, Entities(settingsPage = page)))""")

# apps: settings/info about an app is not "open the app"
sub(M, """        if (app != null && cl.has(NOTIFICATION) && cl.hasAny(OFF, ON, CHANGE)) out += c(APP_NOTIFICATION_SETTINGS, 0.9, Entities(appQuery = app.key))
""", """        if (app != null && cl.has(NOTIFICATION) && cl.hasAny(OFF, ON, CHANGE)) out += c(APP_NOTIFICATION_SETTINGS, 0.9, Entities(appQuery = app.key))
        if (app != null && app.system == null && cl.hasAny(INFO, SETTINGS, NOTIFICATION, PERMISSION)) return out
""")
sub(M, "        if (app != null && cl.hasAny(INFO) && !cl.hasAny(SEND, KO)) out += c(APP_INFO, 0.86, Entities(appQuery = app.key))",
       "        if (app != null && app.system == null && cl.hasAny(INFO, PERMISSION) && !cl.hasAny(SEND, KO)) out += c(APP_INFO, 0.93, Entities(appQuery = app.key))")
sub(M, """            else c(APP_INFO, 0.88, Entities(appQuery = app.key))""", """            else c(APP_INFO, 0.93, Entities(appQuery = app.key))""")
sub(M, """        if (cl.has(YOUTUBE) && cl.hasAny(SEARCH, PLAY, SHOW) && !cl.hasAny(INSTALL, SETTINGS)) {
            val q = query(cl, setOf(YOUTUBE))
            if (q.isNotBlank()) out += c(YOUTUBE_SEARCH, 0.93, Entities(query = q))
            return out
        }""", """        if (cl.has(YOUTUBE) && cl.hasAny(SEARCH, PLAY, SHOW) && !cl.hasAny(INSTALL, SETTINGS, INFO, NOTIFICATION)) {
            val q = query(cl, setOf(YOUTUBE))
            if (q.isNotBlank()) out += c(YOUTUBE_SEARCH, 0.93, Entities(query = q))
            return out
        }""")

# calendar: opening the calendar is a calendar intent, ranked above generic app opening
sub(M, """        if (cl.hasAny(OPEN, SHOW, WHAT, TELL) || cl.isQuery() || cl.has(CALENDAR))
            return listOf(c(OPEN_CALENDAR, 0.88, Entities(time = t)))""",
       """        if (cl.hasAny(OPEN, SHOW, WHAT, TELL) || cl.isQuery() || cl.has(CALENDAR))
            return listOf(c(OPEN_CALENDAR, 0.94, Entities(time = t)))""")

# reminders: content is what precedes the "याद दिलाना" phrase (minus time words)
sub(M, """        val text = cl.payload ?: Extract.cleanPhrase(
            Extract.residual(cl, t.consumed, setOf(REMIND, REMINDER, MY, PLEASE, FILLER, GIVE_AUX, SET, PUT, CREATE, NOW)))
            .takeIf { it.isNotBlank() }""",
       """        val text = cl.payload ?: reminderText(cl, t.consumed)""")
sub(M, """object CalendarMatcher : Matcher {""", """private fun reminderText(cl: Clause, consumed: Set<Int>): String? {
    val r = cl.idx(REMIND).let { if (it < 0) cl.idx(REMINDER) else it }
    val stop = setOf(MY, PLEASE, FILLER, NOW, REMIND, REMINDER, SET, PUT, CREATE)
    fun span(from: Int, to: Int): String? {
        val keep = (from until to).filter { it !in consumed }
        if (keep.isEmpty()) return null
        var a = 0; var b = keep.size
        while (a < b && cl.concepts[keep[a]].any { it in stop }) a++
        while (b > a && cl.concepts[keep[b - 1]].any { it in stop || it == GIVE_AUX }) b--
        if (a >= b) return null
        val words = keep.subList(a, b).map { cl.tokenWord[it] }.toSortedSet()
        return Extract.cleanPhrase(words.joinToString(" ") { cl.words[it].original.trimEnd(',', '।', '.', '?', '!') }).ifBlank { null }
    }
    if (r < 0) return null
    // phrase after the reminder words ("याद दिलाना दवाई लेने का") when nothing precedes
    var after = r
    while (after < cl.size && cl.concepts[after].any { it in stop || it == GIVE_AUX || it == DO }) after++
    return span(0, r) ?: span(after, cl.size)
}

object CalendarMatcher : Matcher {""")

# search: "X गूगल करो"
sub(M, "        val searchy = cl.has(SEARCH) || (cl.hasAny(WEATHER, NEWS) && (cl.isQuery() || cl.hasAny(TELL, SHOW)))",
       "        val searchy = cl.has(SEARCH) || (cl.has(GOOGLE) && cl.has(DO)) || (cl.hasAny(WEATHER, NEWS) && (cl.isQuery() || cl.hasAny(TELL, SHOW)))")

# lists: the verb is the first one after "लिस्ट में"
sub(M, "            val vi = cl.concepts.indexOfLast { it.any { c -> c in setOf(ADD, WRITE, DELETE, COMPLETE) } }",
       "            val vi = (li + 1 until cl.size).firstOrNull { i -> cl.concepts[i].any { c -> c in setOf(ADD, WRITE, DELETE, COMPLETE) } }\n                ?: cl.concepts.indexOfLast { it.any { c -> c in setOf(ADD, WRITE, DELETE, COMPLETE) } }")

# known apps: settings handled by OPEN_SETTINGS, not as an app
sub("matching/KnownApps.kt", """        KnownApp("settings", "सेटिंग्स", listOf("सेटिंग्स ऐप"), emptyList(), system = SystemApp.SETTINGS),
""", "")

# splitter: punctuation splits obey the same acceptance rule; the left part must be a request
R = "intent/IntentRecognizer.kt"
sub(R, """    fun split(full: Clause): List<Clause> {
        val segments = ArrayList<Clause>()
        var start = 0
        for (wi in full.words.indices) {
            if (full.words[wi].endsClause && wi < full.words.size - 1) {
                segments += Clause(full.words.subList(start, wi + 1), null, full.isQuestion)
                start = wi + 1
            }
        }
        segments += Clause(full.words.subList(start, full.words.size), full.payload, full.isQuestion)
        return segments.filter { !it.isEmpty() }.flatMap { splitOnConjunction(it, depth = 0) }
    }""", """    fun split(full: Clause): List<Clause> = splitOnConjunction(full, depth = 0)

    private fun isCommandLike(r: Recognition): Boolean {
        val cl = r.clause
        val verbish = cl.concepts.any { s -> s.any { it in Extract.VERBS || it in REQUEST } } || cl.isQuestion
        return r.recognized && r.score >= 0.75 && r.intent != IntentType.STOP_CANCEL && (verbish || r.intent.readOnly && cl.size > 2)
    }""")
sub(R, """        for (k in 1 until cl.size - 1) {
            val cs = cl.concepts[k]
            if (Concept.AND !in cs && Concept.THEN !in cs) continue""", """        for (k in 1 until cl.size) {
            // punctuation after token k-1 ("आवाज़ कम मत करना, बस व्हाट्सऐप खोलो")
            val wi = cl.tokenWord[k - 1]
            if (cl.words[wi].endsClause && cl.tokenWord[k] != wi) {
                val left = cl.sub(0, k, payload = null)
                val right = cl.sub(k, cl.size)
                val l = recognizer.recognize(left)
                val r = recognizer.recognize(right)
                if ((isCommandLike(l) || l.negated) && isCommandLike(r)) return listOf(left) + splitOnConjunction(right, depth + 1)
            }
            if (k >= cl.size - 1) continue
            val cs = cl.concepts[k]
            if (Concept.AND !in cs && Concept.THEN !in cs) continue""")
sub(R, """            if (l.recognized && r.recognized && l.score >= 0.75 && r.score >= 0.75 &&
                l.intent != IntentType.STOP_CANCEL && r.intent != IntentType.STOP_CANCEL) {""",
       """            if (isCommandLike(l) && isCommandLike(r)) {""")
sub(R, "        private val SOFT_TAIL = setOf(Concept.PLEASE, Concept.FILLER, Concept.IS_ARE)",
       "        private val SOFT_TAIL = setOf(Concept.PLEASE, Concept.FILLER, Concept.IS_ARE)\n        val REQUEST = setOf(Concept.DO, Concept.GIVE_AUX, Concept.WANT, Concept.NEED, Concept.PLAY, Concept.TELL)")
print("ok")
