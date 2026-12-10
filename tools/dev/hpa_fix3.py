import pathlib
E = pathlib.Path(r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\engine\src\main\kotlin\app\sahayak\engine")
def sub(path, old, new):
    p = E / path; s = p.read_text(encoding="utf-8")
    if old not in s: raise SystemExit(f"NOT FOUND in {path}: {old[:90]}")
    p.write_text(s.replace(old, new, 1), encoding="utf-8")
M = "intent/Matchers.kt"
sub(M, "        while (b > a && cl.concepts[keep[b - 1]].any { it in stop || it == GIVE_AUX }) b--",
       "        while (b > a && cl.concepts[keep[b - 1]].any { it in stop }) b--")
sub(M, """            val timeQ = (cl.has(TIME) && cl.hasAny(HOW_MUCH, WHAT, TELL, QUESTION) && !cl.has(LEFT_REMAINING)) ||""",
       """            val timeQ = !cl.has(TIMEZONE) && (cl.has(TIME) && cl.hasAny(HOW_MUCH, WHAT, TELL, QUESTION) && !cl.has(LEFT_REMAINING)) ||""")
sub(M, "        if (cl.has(TIMEZONE)) out += c(TIMEZONE_INFO, 0.9)", "        if (cl.has(TIMEZONE)) out += c(TIMEZONE_INFO, 0.95)")
sub(M, """            statusQ && !cl.hasAny(ON, OFF, START) -> when (target) {""",
       """            statusQ && (!cl.hasAny(ON, OFF, START) || ((cl.isQuestion || cl.has(QUESTION)) && cl.has(IS_ARE) && !cl.hasAny(DO, GIVE_AUX, PUT))) -> when (target) {""")
sub(M, "        if (app != null && app.system == null && cl.hasAny(INFO, PERMISSION) && !cl.hasAny(SEND, KO)) out += c(APP_INFO, 0.93, Entities(appQuery = app.key))",
       "        if (app != null && app.system == null && cl.hasAny(INFO, PERMISSION) && !cl.hasAny(SEND, KO, SEARCH, PLAY)) out += c(APP_INFO, 0.93, Entities(appQuery = app.key))")
sub(M, "        if (app != null && app.system == null && cl.hasAny(INFO, SETTINGS, NOTIFICATION, PERMISSION)) return out",
       "        if (app != null && app.system == null && cl.hasAny(INFO, SETTINGS, NOTIFICATION, PERMISSION) && !cl.hasAny(SEARCH, PLAY)) return out")
sub(M, "!cl.hasAny(INSTALL, SETTINGS, INFO, NOTIFICATION)) {",
       "!cl.hasAny(INSTALL, SETTINGS, NOTIFICATION) && !(cl.has(INFO) && !cl.hasAny(SEARCH, PLAY))) {")
sub(M, "        val searchy = cl.has(SEARCH) || (cl.has(GOOGLE) && cl.has(DO)) ||",
       "        val searchy = cl.has(SEARCH) || (cl.has(GOOGLE) && cl.has(DO) && (app == null || app.key == \"google\")) ||")
sub(M, """        var q = MediaMatcher.query(cl, anchor)
        if (q.isBlank() && cl.hasAny(WEATHER, NEWS)) q = cl.originalText""",
       """        var q = MediaMatcher.query(cl, anchor)
        if (q.isBlank()) q = strip(MediaMatcher.query(cl, emptySet()), listOf("गूगल पर", "गूगल में", "गूगल", "google par", "google"))
        if (q.isBlank() && cl.hasAny(WEATHER, NEWS)) q = cl.originalText""")
sub("matching/KnownApps.kt", 'KnownApp("zoom", "ज़ूम", listOf("ज़ूम ऐप", "zoom app")', 'KnownApp("zoom", "ज़ूम ऐप", listOf("ज़ूम ऐप", "zoom app")')
print("ok")
