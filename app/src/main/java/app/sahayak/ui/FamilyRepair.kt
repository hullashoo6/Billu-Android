package app.sahayak.ui

// A read-only interpretation. No address book lookup, pending action or dial intent.
internal object FamilyRepair {
    private val roles = mapOf("छोरी" to "daughter","छोरे" to "son",
        "माँ" to "mother", "अम्मा" to "mother", "मम्मी" to "mother", "maa" to "mother", "mummy" to "mother",
        "पापा" to "father", "पिताजी" to "father", "बाबूजी" to "father", "बापू" to "father", "papa" to "father",
        "भाई" to "brother", "भैया" to "brother", "भइया" to "brother", "bhai" to "brother",
        "बहन" to "sister", "बहण" to "sister", "दीदी" to "sister", "behen" to "sister",
        "बेटे" to "son", "बेटवा" to "son", "बेटा" to "son", "bete" to "son",
        "बेटी" to "daughter", "बिटिया" to "daughter", "beti" to "daughter")
    private val names = mapOf("mother" to "माँ","father" to "पापा","brother" to "भाई","sister" to "बहन","son" to "बेटा","daughter" to "बेटी")
    private val fix = Regex("""(\S+) (?:को नहीं|के ना|नै नहीं|ko nahi) (\S+) (?:को|के|नै|ko) (?:फोन |call |कॉल )?(?:लगाईं|लगाना|मिला दे|milana|मिलाओ|लगाओ|करो|karo)""")
    private val reverse = Regex("""(\S+) को (?:फोन|कॉल) (?:करो|लगाओ) नहीं (\S+) को""")
    private val request = Regex("""(?:मन्ने )?(\S+) (?:से बात करवा दे|से बतिया करवा दीं|se baat kara doge(?: zara)?|को (?:ज़रा )?call लगा देना|को (?:फोन |कॉल )?(?:मिलाओ|लगाओ|करो))""")
    fun parse(raw:String):String? {
        val s = raw.lowercase().trim().trimEnd('।','?','!').replace(Regex("""\s+""")," ")
        val words = s.split(" ")
        if (words.none { it in roles }) return null
        if (words.size == 5 && words[0] in roles && words[1]=="को" && words[2]=="नहीं" &&
            words[3] in roles && words[4]=="को") return if (roles[words[0]] == roles[words[3]]) "ask" else roles[words[3]]
        if (words.none { it in setOf("फोन","कॉल","मिलाओ","मिलाना","call","phone","बात","बतिया","baat","मिला","milana") }) return null
        if (words.any { it in setOf("या","और","or","and","अगर","कहा","करके") }) return "ask"
        if (s.endsWith("फोन नहीं लग रहा") || s.endsWith("call nahi lag raha")) return "help"
        if (words.any { it in setOf("मत","mat","रहने","cancel") } || s.endsWith("नहीं") ||
            s.endsWith("फोन ना लगाईं") || s.endsWith("call न करना")) return "stop"
        (fix.matchEntire(s) ?: reverse.matchEntire(s))?.let {
            val a = roles[it.groupValues[1]]
            val b = roles[it.groupValues[2]]
            return if (a != null && b != null && a != b) b else "ask"
        }
        request.matchEntire(s)?.let { return roles[it.groupValues[1]] ?: "ask" }
        return if (words.any { it in setOf("नहीं","न","ना","nahi","nahin","na") } || words.count { it in roles }>1) "ask" else null
    }
    fun reply(s:String):String? = when(val key=parse(s)){
        null -> null
        "help" -> "फोन नहीं लग रहा है? नेटवर्क देख लें। मैंने किसी को फोन नहीं लगाया।"
        "stop" -> "ठीक है, मैंने फोन नहीं लगाया।"
        "ask" -> "किससे बात करनी है? मैंने फोन नहीं लगाया।"
        else -> if (s.contains("छोरी") || s.contains("छोरे") || s.contains("बापू"))
            "आपने किसकी बात की? उनका नाम बताइए। मैंने फोन नहीं लगाया।"
            else "मैंने सुना, "+names.getValue(key)+"। मैंने फोन नहीं लगाया।"
    }
}
