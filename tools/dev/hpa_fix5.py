import pathlib
E = pathlib.Path(r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\engine\src\main\kotlin\app\sahayak\engine")
def sub(path, old, new):
    p = E / path; s = p.read_text(encoding="utf-8")
    if old not in s: raise SystemExit(f"NOT FOUND in {path}: {old[:90]}")
    p.write_text(s.replace(old, new, 1), encoding="utf-8")
M = "intent/Matchers.kt"

sub(M, "private fun Clause.isQuery() = isQuestion || hasAny(HOW_MUCH, WHAT, WHICH, WHEN, WHERE, TELL, QUESTION, LEFT_REMAINING)",
       "private fun Clause.isQuery() = isQuestion || hasAny(HOW_MUCH, WHAT, WHICH, WHEN, WHERE, TELL, QUESTION, LEFT_REMAINING, HOW)")
sub(M, "private fun Clause.isRequestVerb() = hasAny(DO, GIVE_AUX, SET, PUT, WANT)",
       "private fun Clause.isRequestVerb() = hasAny(DO, GIVE_AUX, SET, PUT, WANT) || hasImperative()")
# person extraction stops at interjections/greetings
sub("intent/Extract.kt", "        THEN, AND, NEGATION, CHAT, VIDEO_CALL, KI_THAT)",
    "        THEN, AND, NEGATION, CHAT, VIDEO_CALL, KI_THAT, LISTEN, GREET_WORD, OK)")
# "नेहा को फोन" — a bare call request
sub(M, """        val callByNumber = phone != null && cl.hasAny(PHONE, CALL, NUMBER) && cl.hasAny(DO, CONNECT, PUT, GIVE_AUX)""",
       """        val callByNumber = phone != null && cl.hasAny(PHONE, CALL, NUMBER) && cl.hasAny(DO, CONNECT, PUT, GIVE_AUX)
        val bareCall = cl.hasAny(PHONE, CALL) && cl.has(KO) && cl.size <= 4 && cl.lastIdx(KO) == cl.size - 2 &&
            cl.tokenHas(cl.size - 1, PHONE, CALL)""")
sub(M, "        if (!callWord && !dialer && !callByNumber) return out", "        if (!callWord && !dialer && !callByNumber && !bareCall) return out")
# settings: screen-timeout complaint, wrong phone time, generic page when nothing more specific was said
sub(M, """            cl.has(TIMEOUT) -> SettingsPage.SCREEN_TIMEOUT""",
       """            cl.has(TIMEOUT) || (cl.has(SCREEN) && cl.has(OFF) && cl.hasAny(FAST, IS_ARE) && !cl.hasImperative()) -> SettingsPage.SCREEN_TIMEOUT""")
sub(M, """        val wantsSettings = cl.hasAny(SETTINGS, OPEN, CHANGE, DO, WANT, NEED, SET, BIG, SMALL, INCREASE, DECREASE, SHOW)""",
       """        val wantsSettings = cl.hasAny(SETTINGS, OPEN, CHANGE, DO, WANT, NEED, SET, BIG, SMALL, INCREASE, DECREASE, SHOW, WRONG, GO) ||
            (cl.has(SCREEN) && cl.has(OFF) && cl.has(FAST))""")
sub(M, """            (cl.has(DATE) || cl.has(TIME)) && cl.hasAny(CHANGE, SETTINGS) && !cl.hasAny(ALARM, TIMER, REMINDER) -> SettingsPage.DATE_TIME""",
       """            (cl.has(DATE) || cl.has(TIME)) && (cl.hasAny(CHANGE, SETTINGS, WRONG) || cl.has("ठीक")) && !cl.hasAny(ALARM, TIMER, REMINDER, LEFT_REMAINING) -> SettingsPage.DATE_TIME""")
sub(M, """            page == SettingsPage.MAIN -> if (cl.size <= 3) 0.9 else 0.7""",
       """            page == SettingsPage.MAIN -> if (cl.size <= 3 || !cl.hasAny(*AppsMatcher.objectConcepts.filter { it != SETTINGS }.toTypedArray())) 0.9 else 0.7""")
sub(M, "    private val objectConcepts = setOf(CAMERA,", "    val objectConcepts = setOf(CAMERA,")
# uninstall with "हटा दो" + known app
sub(M, "        if (cl.has(UNINSTALL) || (cl.has(DELETE) && cl.has(APP_WORD) && app != null)) {",
       "        if (cl.has(UNINSTALL) || (cl.has(DELETE) && app != null && app.system == null && (cl.hasAny(APP_WORD, PHONE, SE) || cl.size <= 3))) {")
# reminders: a day without a clock time defaults to 9 AM (stated in the reply)
sub(M, """        val text = cl.payload ?: reminderText(cl, t.consumed)
        val hasTime = t.dateTime != null || t.amPmOptions != null || t.recurrence != null""",
       """        val text = cl.payload ?: reminderText(cl, t.consumed)
        val t2 = if (t.dateTime == null && t.amPmOptions == null && t.date != null)
            t.copy(dateTime = t.date.atTime(9, 0), date = null, dayPartDefaulted = true) else t
        val hasTime = t2.dateTime != null || t2.amPmOptions != null || t2.recurrence != null""")
sub(M, """        return listOf(c(CREATE_REMINDER, if (missing == null) 0.94 else 0.86, Entities(text = text, time = t), missing))""",
       """        return listOf(c(CREATE_REMINDER, if (missing == null) 0.94 else 0.86, Entities(text = text, time = t2), missing))""")
# lists: items start after the LAST list word ("सामान की लिस्ट में ...")
sub(M, """            val li = cl.idx(LIST)
            val vi = (li + 1 until cl.size)""", """            val li = cl.lastIdx(LIST)
            val vi = (li + 1 until cl.size)""")
# RAM is not "राम राम"
sub(M, "        if (cl.has(RAM)) out += c(RAM_INFO, 0.9)", "        if (cl.has(RAM) && !cl.has(GREET_WORD)) out += c(RAM_INFO, 0.9)")
# "X या नहीं" is a yes/no question, not a negation
sub("intent/IntentRecognizer.kt", """            if ((t == "न" || t == "na") && i > 0 && cl.tokens[i - 1] in setOf("परेशान", "pareshan")) continue // "परेशान न करें\"""",
    """            if ((t == "न" || t == "na") && i > 0 && cl.tokens[i - 1] in setOf("परेशान", "pareshan")) continue // "परेशान न करें"
            if (i > 0 && cl.tokens[i - 1] in setOf("या", "ya", "or")) continue // "चल रहा है या नहीं\"""")
# "अगले शुक्रवार" = the one in next week when this week's is still ahead
sub("time/HindiTime.kt", """                        date = if (strictlyAfter) ref.toLocalDate().with(TemporalAdjusters.next(dow))
                        else ref.toLocalDate().with(TemporalAdjusters.nextOrSame(dow))""",
    """                        val coming = ref.toLocalDate().with(TemporalAdjusters.next(dow))
                        val nextMonday = ref.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                        date = if (strictlyAfter) (if (coming.isBefore(nextMonday)) coming.plusWeeks(1) else coming)
                        else ref.toLocalDate().with(TemporalAdjusters.nextOrSame(dow))""")
print("ok")
