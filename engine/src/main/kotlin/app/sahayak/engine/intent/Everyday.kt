package app.sahayak.engine.intent

import app.sahayak.engine.intent.IntentType.*
import app.sahayak.engine.number.HindiNumbers
import app.sahayak.engine.time.HindiTimeParser
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

/** Exact, bounded patterns. A query is handed off only on an explicit match. */
object Everyday {
    val zoneIds = mapOf("लंदन" to "Europe/London", "दुबई" to "Asia/Dubai", "न्यूयॉर्क" to "America/New_York",
        "न्यू यॉर्क" to "America/New_York", "दिल्ली" to "Asia/Kolkata", "भारत" to "Asia/Kolkata",
        "सिंगापुर" to "Asia/Singapore", "सिडनी" to "Australia/Sydney", "ऑकलैंड" to "Pacific/Auckland",
        "टोक्यो" to "Asia/Tokyo", "पेरिस" to "Europe/Paris", "टोरंटो" to "America/Toronto",
        "लॉस एंजेलिस" to "America/Los_Angeles", "काठमांडू" to "Asia/Kathmandu",
        "दोहा" to "Asia/Qatar", "मस्कट" to "Asia/Muscat", "अबू धाबी" to "Asia/Dubai",
        "रियाद" to "Asia/Riyadh", "जेद्दा" to "Asia/Riyadh", "कुवैत" to "Asia/Kuwait",
        "वैंकूवर" to "America/Vancouver", "मेलबर्न" to "Australia/Melbourne")
    private val months = HindiTimeParser.MONTHS_HI
    private val cities = Regex("([\\p{L}\\p{M} ]{1,48}) (?:का |में )?मौसम(?: कैसा है| बताओ| दिखाओ)?")
    private val monthsText = "जनवरी फरवरी मार्च अप्रैल मई जून जुलाई अगस्त सितंबर अक्टूबर नवंबर दिसंबर".split(" ")
    private val calendar = Regex("(?:मेरा जन्म )?(\\d{1,2})[ /-]([\\p{L}\\p{M}]+|\\d{1,2})[ /-](\\d{4}) (.+)")
    private val units = mapOf("एकड" to 4046.8564224, "हेक्टेयर" to 10000.0, "वर्ग फुट" to .09290304, "वर्ग मीटर" to 1.0, "वर्ग किलोमीटर" to 1000000.0)
    // Require a playback verb. A contact called Aarti must never start a video on its own.
    private val songRequest = Regex(
        """(?:(youtube par|youtube pe|यूट्यूब पर|यूट्यूब पे|यूटुब पर|youtube|यूट्यूब|गाना|song) )?(?:मुझे |mujhe |एक |कोई |koi )?(.{1,90}?) (?:चला|चला दो|चला दे|चलाओ|लगाओ|लगा दो|लगा दे|सुनाओ|बजाओ|बजा दो|प्ले करो|chala do|chla do|chalao|chlao|laga do|lga do|lagao|lgao|bajao|sunao|play karo)"""
    )
    private val playFirst = Regex("""(?:play|प्ले|चलाओ|सुनाओ|बजाओ) (.{1,90}?)(?: on youtube)?""")
    private val privateOrControl = Regex("""(?:^| )(?:फ़?ोन|माइक्रोफ़?ोन|माइक|माईक|microphone|mic|phone|मोबाइल|कॉल|घंटी|टाइमर|अलार्म|रिमाइंडर|टॉर्च|लाइट|मैसेज|नोट|लिस्ट|पासवर्ड|ओटीपी|नंबर|otp|password|pin|call|timer|alarm|torch|whatsapp|सेकंड|मिनट|बजे|सेटिंग|हॉटस्पॉट|ब्लूटूथ|वाईफाई|मम्मी|पापा|कैमरा|रिकॉर्डिंग|दोबारा|अगला|पिछला|चालू|रोक|रुको|बंद)(?: |$)""")
    fun requestedVideo(cl: Clause, allowBare: Boolean): Candidate? {
        if (cl.payload != null || cl.size > 22) return null
        val raw = cl.originalText.trim().trimEnd('।','?','!').lowercase().replace(Regex("""\s+""")," ")
        if (raw.startsWith("प्ले स्टोर") || raw.startsWith("play store")) return null
        val m = songRequest.matchEntire(raw)
        val prefix = playFirst.matchEntire(raw)
        val title = m?.groupValues?.get(2) ?: prefix?.groupValues?.get(1) ?: return null
        val explicit = m?.groupValues?.get(1).orEmpty().isNotEmpty() || prefix != null ||
            title.endsWith(" वाला वीडियो") || title.endsWith(" वाली वीडियो") || title.endsWith(" का वीडियो")
        if (!explicit && !allowBare) return null
        if (!explicit && raw.endsWith(" सुनाओ") && title.split(' ').any { it in setOf("एक","कहानी","चुटकुला","जोक","समाचार","खबरें") }) return null
        if (title in nonTitles || title in setOf("youtube","यूट्यूब","यूटुब","प्ले","play","कुछ","फिर","कोई","दो","वीडियो","गाने को","म्यूजिक")) return null
        if (title.split(' ').any { it in exclusions } || privateOrControl.containsMatchIn(title)) return null
        if (!title.any { it.isLetter() } || Regex("""\d{5,}|[@:/]""").containsMatchIn(title)) return null
        return Candidate(PLAY_MUSIC, 0.97, Entities(query=title))
    }
    private val nonTitles = setOf("आवाज़","आवाज","वॉल्यूम","गाने","गाना","gaane","gane","songs","music","फिर से","दोबारा","आगे","पीछे")
    private val exclusions = setOf("नहीं","ना","नही","मत","mat","nahi","nahin","not","और","फिर","बंद","सेटिंग","कॉल")

    fun match(cl: Clause): Candidate? {
        if (cl.payload != null || cl.size > 26) return null
        val s = cl.originalText.trim().trimEnd('।','?','!').lowercase().replace("ड़","ड").replace("ढ़","ढ").replace("ँ","ं").replace("ज़","ज").replace("ख़","ख").replace("आख़िरी","आखिरी").replace("आख़िरी","आखिरी")
            .map { if (it in '०'..'९') '0' + (it-'०') else it }.joinToString("").replace(Regex("\\s+")," ")
        fun hit(i: IntentType, e: Entities = Entities()) = Candidate(i, 1.0, e)
        fun q(i: IntentType, v: String) = hit(i, Entities(query=v))
        requestedVideo(cl, allowBare = false)?.let { return it }
        val exact = when (s) {
            "अगला रिमाइंडर कब है", "अगला रिमाइंडर सुनाओ", "अगला रिमाइंडर" -> NEXT_REMINDER
            "लिस्ट में कितनी चीजें बाकी हैं", "कितना सामान बाकी है", "खरीदारी में कितनी चीजें बाकी हैं" -> LIST_PENDING_COUNT
            "क्या क्या खरीद लिया", "खरीदा हुआ सामान बताओ" -> LIST_PURCHASED
            "खरीदारी की सूची नोट में रखो", "लिस्ट को नोट में रखो", "शॉपिंग लिस्ट को नोट में सेव करो" -> LIST_SNAPSHOT
            "फोन कब से चालू है", "फोन कितनी देर से चालू है" -> DEVICE_UPTIME
            "टॉस करो", "सिक्का उछालो", "हेड या टेल", "toss" -> FLIP_COIN
            "पासा फेंको", "पासा चलाओ" -> ROLL_DIE
            "वीडियो","विडियो","video" -> RECORD_VIDEO
            "रिकॉर्डिंग","रिकार्डिंग","रिकोडिंग","रिकॉर्डर खोलो","आवाज रिकॉर्ड करो","साउंड रिकॉर्डर खोलो","recording" -> OPEN_RECORDER
            "मौसम","मौसम बताओ","आज का मौसम","मौसम कैसा है","mausam","weather" -> WEATHER_SEARCH
            "समाचार","खबरें","न्यूज","आज की खबरें","आज के समाचार","न्यूज सुनाओ","news" -> NEWS_SEARCH
            "टाइमर फोटो","टाइमर से फोटो खींचो","फोटो टाइमर","टाइमर लगाकर फोटो लो" -> TIMED_PHOTO
            "स्लो मोशन वीडियो","स्लो मोशन वीडियो बनाओ" -> SLOW_VIDEO
            "टाइम लैप्स वीडियो","टाइमलैप्स वीडियो" -> LAPSE_VIDEO
            "गाना आगे बढाओ","वीडियो आगे करो","फास्ट फॉरवर्ड" -> MEDIA_FORWARD
            "गाना पीछे करो","वीडियो पीछे करो","रिवाइंड" -> MEDIA_BACK
            "प्लेबैक बंद करो","मीडिया बंद करो" -> MEDIA_END
            "दिवाली कितने दिन बाद","दीवाली कब है","दिवाली कब है","दिवाली में कितने दिन बाकी हैं","दीपावली कब है" -> FESTIVAL_DISTANCE
            "शॉपिंग लिस्ट पढो","खरीदारी की लिस्ट सुनाओ","शॉपिंग लिस्ट सुनाओ" -> SHOW_LIST
            "शॉपिंग लिस्ट खाली करो","खरीदारी की लिस्ट साफ करो" -> CLEAR_LIST
            "टॉर्च चला दो","टार्च जला दो","टौर्च जला दो" -> FLASHLIGHT_ON
            else -> null
        }
        if (exact != null) return hit(exact)
        if (s.split(" ").any { it in setOf("नहीं","मत","ना","नही","और") }) return null
        Regex("(.+) (?:में कितने बजे हैं|में अभी कितने बजे हैं|का समय बताओ|का टाइम बताओ)").matchEntire(s)?.let {
            val city = it.groupValues[1]
            if (city in zoneIds) return q(WORLD_CLOCK, city)
        }
        cities.matchEntire(s)?.let {
            val city=it.groupValues[1].removeSuffix(" का").removeSuffix(" में")
            if (city in setOf("दिल्ली","नई दिल्ली","मुंबई","मुम्बई","लखनऊ","पटना","कोलकाता","चेन्नई","बेंगलुरु","जयपुर","पुणे","हैदराबाद","अहमदाबाद","नोएडा","गुरुग्राम","चंडीगढ","भोपाल","इंदौर","रांची","कानपुर","आगरा","वाराणसी","शिमला","देहरादून","गोवा")) return q(WEATHER_SEARCH,city)
        }
        Regex("(?:नेविगेशन शुरू करो|रास्ता दिखाओ|navigate to) (.{1,64})").matchEntire(s)?.let {
            return hit(NAVIGATE, Entities(place=it.groupValues[1]))
        }
        Regex("(?:आखिरी|पिछले|पिछला) नोट (में जोडो|में जोड दो|बदलो|बदल दो) (.+)").matchEntire(s)?.let {
            val n=it.groupValues[2].split(" ").size
            return hit(if (it.groupValues[1].startsWith("में")) APPEND_NOTE else REPLACE_NOTE,
                Entities(text=cl.originalText.split(Regex("\\s+")).takeLast(n).joinToString(" ")))
        }
        Regex("(?:शॉपिंग|खरीदारी की) लिस्ट में (.+) (जोडो|डालो|टिक करो|ले लिया)").matchEntire(s)?.let {
            return hit(if (it.groupValues[2] in listOf("जोडो","डालो")) ADD_TO_LIST else CHECK_LIST_ITEM,
                Entities(items=listOf(it.groupValues[1]),label="खरीदारी"))
        }
        calendar.matchEntire(s)?.let {
            val (d,m,y,ask)=it.destructured
            val kind=when {
                "उम्र" in ask || "आयु" in ask -> AGE_ON_DATE
                "दिन" in ask || "वार" in ask -> CALENDAR_DAY
                else -> return null
            }
            return q(kind,"$y ${m.toIntOrNull() ?: (monthsText.indexOf(m)+1)} $d")
        }
        val tokens=s.split(" ")
        val spans=HindiNumbers.findAll(tokens)
        if (spans.isEmpty() || spans.any { !it.value.isFinite() || it.value !in 0.0..100000000.0 }) return null
        val numeric=tokens.toMutableList()
        for (n in spans.reversed()) {
            numeric.subList(n.start,n.endExclusive).clear()
            numeric.add(n.start,"#")
        }
        val pattern=numeric.joinToString(" ")
        val nums=spans.joinToString(" "){it.value.toString()}
        if (pattern.matches(Regex("# का पहाडा(?: सुनाओ| बताओ)?"))) return q(TABLE_OF, nums)
        if (pattern.matches(Regex("# (?:मिनट|घंटे|घंटा) बाद (?:कितने बजेंगे|क्या समय होगा)"))) {
            val minutes = spans.single().value * if ("मिनट" in pattern) 1.0 else 60.0
            return q(TIME_AFTER,minutes.toString())
        }
        if (pattern.matches(Regex("(?:आज से )?# दिन (?:बाद|पहले)(?: कौन सी तारीख| की तारीख| क्या तारीख होगी| कौन सा दिन| कौन सी तारीख होगी)?")))
            return q(DATE_SHIFT,if ("पहले" in s) "-$nums" else nums)
        if (pattern.matches(Regex("#(?: रुपये| रुपए)?(?: का)? बिल # (?:लोगों|लोग|दोस्तों|हिस्सों) में (?:बांटो|बाटो|बांट दो)"))) return q(BILL_SHARE,nums)
        if (pattern.matches(Regex("#(?: रुपये| रुपए)? (?:पर|का) # (?:प्रतिशत|परसेंट|फीसदी) (?:टिप(?: कितनी है)?|छूट के बाद कीमत)")))
            return q(if ("टिप" in s) TIP_AMOUNT else DISCOUNT_PRICE,nums)
        Regex("# (.+) में (?:कितने |कितना )?(.+)").matchEntire(pattern)?.let {
            val (_,src,dst)=it.groupValues
            if (src in units && dst in units) return q(AREA_UNITS,"$nums|$src|$dst")
        }
        return null
    }

    fun answer(type: IntentType, arg: String, today: LocalDate): String? = runCatching {
        fun fmt(x:Double)=HindiNumbers.format(x,2)
        fun date(d: LocalDate)="${d.dayOfMonth} ${months[d.monthValue-1]} ${d.year}, ${HindiTimeParser.DAYS_HI.getValue(d.dayOfWeek)}"
        when(type) {
            TABLE_OF -> {
                val x = arg.toDouble()
                require(x in 1.0..100.0 && x % 1.0 == 0.0)
                (1..10).joinToString(" ") { "${x.toInt()} गुना $it, ${x.toInt() * it}।" }
            }
            FESTIVAL_DISTANCE -> {
                // https://www.timeanddate.com/holidays/india/diwali?year=2026
                val d=listOf(LocalDate.of(2026,11,8),LocalDate.of(2027,10,29)).firstOrNull { !it.isBefore(today) && it.year<=today.year+1 } ?: return null
                "दिवाली ${date(d)} को है। ${ChronoUnit.DAYS.between(today,d)} दिन बाकी हैं।"
            }
            DATE_SHIFT -> {
                val n=arg.toDouble()
                require(n%1.0==0.0 && kotlin.math.abs(n)<=365000)
                date(today.plusDays(n.toLong()))
            }
            AGE_ON_DATE,CALENDAR_DAY -> {
                val (y,m,d)=arg.split(" ").map { it.toInt() }
                val day=LocalDate.of(y,m,d)
                if(type==CALENDAR_DAY) date(day) else {
                    require(!day.isAfter(today))
                    val age=Period.between(day,today)
                    "उम्र ${age.years} साल, ${age.months} महीने और ${age.days} दिन है।"
                }
            }
            AREA_UNITS -> {
                val (n,a,b)=arg.split("|")
                "${fmt(n.toDouble()*units.getValue(a)/units.getValue(b))} ${b.replace("एकड","एकड़")}"
            }
            else -> {
                val (v,n)=arg.split(" ").map { it.toDouble() }
                when(type) {
                    BILL_SHARE -> {
                        require(n in 1.0..100000.0 && n%1.0==0.0)
                        "हर व्यक्ति के हिस्से में लगभग ${fmt(v/n)} रुपये हैं।"
                    }
                    TIP_AMOUNT -> "टिप ${fmt(v*n/100)} रुपये है। कुल ${fmt(v+v*n/100)} रुपये।"
                    DISCOUNT_PRICE -> { require(n<=100); "छूट के बाद ${fmt(v-v*n/100)} रुपये।" }
                    else -> null
                }
            }
        }
    }.getOrNull()
}
