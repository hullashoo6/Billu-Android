package app.sahayak.ui
object Guard {
 private val question=Regex("""(\d{1,2}/\d{1,2}/\d{4})\s+(ko|को)\s+(kaun sa|konsa|कौन सा|कौनसा)\s+(din|वार|दिन|vaar|war)(\s+(padega|पड़ेगा|है|hai))?[?।!]*""")
 private val units="शून्य एक दो तीन चार पाँच छह सात आठ नौ दस ग्यारह बारह तेरह चौदह पंद्रह सोलह सत्रह अठारह उन्नीस बीस इक्कीस बाईस तेईस चौबीस पच्चीस छब्बीस सत्ताईस अट्ठाईस उनतीस तीस इकतीस बत्तीस तैंतीस चौंतीस पैंतीस छत्तीस सैंतीस अड़तीस उनतालीस चालीस".split(" ")
 private val monthNames="जनवरी फरवरी मार्च अप्रैल मई जून जुलाई अगस्त सितंबर अक्टूबर नवंबर दिसंबर".split(" ")
 private val suffix=Regex("""(?: को)? (?:कौन सा|कौनसा|कोन सा|कोनसा|क्या) (?:दिन|वार)(?: है| हैं| था| होगा| पड़ेगा| पडेगा)?[।?!]*$""")
 private fun number(s:String):Int?=s.toIntOrNull() ?: units.indexOf(s).takeIf{it>=0}
 private fun spoken(s:String):String? {
    val q=s.replace("चौदा","चौदह").replace("हज़ार","हजार").replace("फ़रवरी","फरवरी").replace("दिसम्बर","दिसंबर").replace("नवम्बर","नवंबर").replace("सितम्बर","सितंबर").replace("हज़ार","हजार").replace("पांच","पाँच").replace("छः","छह").replace("पन्द्रह","पंद्रह")
    val end=suffix.find(q) ?: return null
    val parts=q.take(end.range.first).split(" ",limit=3)
    if(parts.size!=3)return null
    val d=number(parts[0]) ?: return null
    val m=monthNames.indexOf(parts[1])+1
    val y=parts[2].toIntOrNull() ?: if(parts[2].startsWith("दो हजार ")) {
        val last=number(parts[2].removePrefix("दो हजार "))?:return null
        if(last !in 0..99)return null
        2000+last
    } else return null
    if(y !in 1000..9999)return null
    return runCatching{java.time.LocalDate.of(y,m,d);"%02d/%02d/%04d को कौन सा वार पड़ेगा".format(java.util.Locale.ROOT,d,m,y)}.getOrNull()
 }
 private val plusQuestion=Regex("""(\S+)\s+और\s+(\S+)\s+कितन[ेा]\s+(?:होते|होता|होंगे|हुई|हुए)(?:\s+हैं?)?[।?!]*""")
 private val battery=Regex("""(?:फोन की |फ़ोन की |मेरे फोन की )?बैटरी कितनी (?:बची |बाकी )?हैं?""")
 private val questionHint=Regex("""(?:तारीख|दिसं?बर|दिसम्बर|जनवरी|फरवरी|मार्च|अप्रैल|मई|जून|जुलाई|अगस्त|सितंबर|अक्टूबर|नवंबर|हज़ार|हजार|हज़ार|कौन\s*सा|कोन\s*सा|बैटरी|बैठी कितनी|कितनी बची|कितने होते|कितना होता|पाँच|पांच|प्लस|जोड़)""")
 fun quickQuestion(t:String):String? {
    val q=t.trim().trimEnd('।','?','!','.')
    return calendar(q)?:spokenSum(q)?:q.takeIf{battery.matches(it)}
 }
 fun needsSecondPass(free:String):Boolean =
    free.isNotBlank() && quickQuestion(free)==null && questionHint.containsMatchIn(free)
 fun spokenSum(text:String):String? {
    val m=plusQuestion.matchEntire(text.trim().replace("पांच","पाँच"))?:return null
    val x=number(m.groupValues[1])?.takeIf{it in 0..9999}?:return null
    val y=number(m.groupValues[2])?.takeIf{it in 0..9999}?:return null
    return "$x प्लस $y कितना है"
 }
 fun calendar(t:String):String? {
    val clean=t.lowercase().trim().replace(Regex("""\s+""")," ").map { if(it in '०'..'९') '0'+(it-'०') else it }.joinToString("")
    val m=question.matchEntire(clean) ?: return spoken(clean)
    return m.groupValues[1]+" को कौन सा वार पड़ेगा"
 }
 private val removal=Regex("""(?:^|\s)(?:uninstall|delete|dlete|डिलीट|अनइंस्टॉल|अनइंस्टाल|मिटा\S*|हटा\S*|hata\S*|hta\S*)(?:[\s।?!,]|$)""")
 private val call=Regex("""(?:^|\s)(?:call|कॉल|फोन|फ़ोन|phn|phone|fon|fone|ghanti maro|घंटी मारो|घण्टी मारो|घंटी दे|घुमा|ghuma|बात|baat|नंबर|number|ring|डायल|dial)(?:[\s।?!,]|$)""")
 private val date=Regex("""\d{1,2}[/.-]\d{1,2}[/.-]\d{2,4}|(?:कौन सा वार|कौन सा दिन|kaun sa din|तारीख|तारीख़|tareekh)""")
 private val mapRoutes=setOf("NAVIGATE","NAVIGATE_SAVED_PLACE","FIND_PLACE","FIND_NEARBY")
 private val weekday=Regex("""(?:कौन\s*सा|कोन\s*सा|क्या|kaun\s*sa|kon\s*sa)\s*(?:दिन|वार|din|vaar|day)|(?:दिन|वार)\s*(?:कौन|कोन)|तारीख|\bdate\b|tareekh""")
 private val monthToken=Regex("""(?:^|\s)(?:जनवरी|फरवरी|फ़रवरी|मार्च|अप्रैल|मई|जून|जुलाई|अगस्त|सितंबर|सितम्बर|अक्टूबर|नवंबर|नवम्बर|दिसंबर|दिसम्बर)(?:\s|$)""")
 private val travel=Regex("""(?:^|\s)(?:रास्ता|रास्‍ता|मार्ग|दिशा|नेविगेशन|नेविगेट|जाना|जाऊं|जाऊँ|जाएं|जाएँ|जाना है|पहुँचूँ|पहुंचूं|ले चलो|route|raasta|rasta|navigate|directions|jana|jaana|jau|jaun|go to)(?:\s|$)""")
 /** Alternative transcripts disagreeing on a consequential detail require another utterance.
  * This only detects text disagreement; it cannot authenticate the speaker. */
 fun conflictingConsequentialAsr(alternatives: List<String>): Boolean {
     val options = alternatives.map { it.lowercase().trim().replace(Regex("""[।!?.,]+|\s+"""), " ").trim() }
         .filter { it.isNotBlank() }.distinct()
     if (options.size < 2) return false
     val action = Regex("""(?:कॉल|call|फोन|फ़ोन|phone|भेज|send|sms|message|मैसेज|अलार्म|alarm|हटा|delete|डिलीट)""")
     if (options.none(action::containsMatchIn)) return false
     if (options.map(action::containsMatchIn).distinct().size > 1) return true
     val negative = Regex("""(?:^|\s)(?:नहीं|नही|मत|nahi|nahin|mat|not)(?:\s|$)""")
     if (options.map(negative::containsMatchIn).distinct().size > 1) return true
     val digits = Regex("""[0-9०-९]+""")
     val timeWords = mapOf("शून्य" to "0", "एक" to "1", "दो" to "2", "तीन" to "3", "चार" to "4", "पाँच" to "5", "पांच" to "5", "छह" to "6", "सात" to "7", "आठ" to "8", "नौ" to "9", "दस" to "10", "ग्यारह" to "11", "बारह" to "12")
     fun timeNumbers(text: String): List<String> = text.split(" ").mapNotNull { timeWords[it] }
     val numbers = options.map { text -> digits.findAll(text).map { it.value }.toList() + timeNumbers(text) }
     if (numbers.any { it.isNotEmpty() } && numbers.distinct().size > 1) return true
     // Exact high-risk text disagreement may change a recipient or target.
     val highRisk = Regex("""(?:कॉल|call|फोन|फ़ोन|phone|भेज|send|sms|message|मैसेज|हटा|delete|डिलीट)""")
     return options.any(highRisk::containsMatchIn) && options.distinct().size > 1
 }
 /** Quoted or broadcast commands have no direct user authority. Transcript-only guard,
  * not diarization: real background speech still needs on-device speaker validation. */
 fun isReportedAction(text: String): Boolean {
    val t = text.lowercase().trim()
    val report = Regex("""(?:उसने कहा|उन्होंने कहा|ने कहा|ने बोला|बोली कि|कहानी में|टीवी पर .*?(?:बोला|कहा)|मैसेज आया|usne kaha|usne bola|ne kaha|ne bola|tv par .*?(?:bola|kaha|said)|message aaya|in the movie|he said|she said)""")
    val action = Regex("""(?:फोन|फ़ोन|कॉल|call|phone|dial|मैसेज|message|sms|भेज|send|खोल|open|हटा|delete|नाचो|nacho|dance|alarm|अलार्म|आवाज़|आवाज|volume)""")
    return report.containsMatchIn(t) && action.containsMatchIn(t)
 } fun allows(input:String,intent:String):Boolean {
   val s=input.lowercase().trim()
   if(intent in mapRoutes) {
       val phrase=s.replace(Regex("""[?!।,]+|\s+""")," ").trim()
       if(date.containsMatchIn(s) || weekday.containsMatchIn(phrase) ||
           monthToken.containsMatchIn(phrase) || Regex("""(?:हज़ार|हजार|[0-9०-९]{4})""").containsMatchIn(phrase)) return false
       if(intent.startsWith("NAVIGATE") && !travel.containsMatchIn(phrase)) return false
   }
   val del=removal.containsMatchIn(s) || (Regex("""(?:^|\s)(?:app|ऐप|एप)(?:\s|$)""").containsMatchIn(s) && Regex("""(?:निकाल|nikal|उड़ा|उडा|uda do)""").containsMatchIn(s))
   val alarm=Regex("""(?:^|\s)(?:alarm|alaram|अलार्म|अलारम|जगा|उठा|uthna|jga|jaga|timer|टाइमर)(?:\s|$)""").containsMatchIn(s)
   if(alarm && (intent.endsWith("_SEARCH") || intent.startsWith("CALL_") || intent.startsWith("SEND_"))) return false
   if(del && intent=="OPEN_SETTINGS") return false
   if(calendar(s)!=null) return intent=="CALENDAR_DAY"
   if(intent.startsWith("CALL_")) return !Regex("""(?:^|\s)(?:मत|mat|नहीं|nahi|nahin|mt|नही|बिना|whatsapp|मैसेज|message|sms|एसएमएस)(?:[ ,।?!]|$)""").containsMatchIn(s) && !del && !date.containsMatchIn(s) && call.containsMatchIn(s)
   if(intent.startsWith("SEND_")) return !del && !date.containsMatchIn(s)
   if(intent=="UNINSTALL_APP") return del
   if(del && intent in setOf("OPEN_APP","CLOSE_APP","DESCRIBE_APP","CALENDAR_OPEN","OPEN_CALENDAR","YOUTUBE_SEARCH","WEB_SEARCH","OPEN_CAMERA","OPEN_GALLERY")) return false
   return true
 }
 fun conflict(s:String,key:String,native:String):Boolean {
    if(!allows(s,native)) return true
    if(key==native || (key.startsWith("CALL_") && native.startsWith("CALL_"))) return false
    return listOf(key,native).any{ it.startsWith("CALL_") || it.startsWith("SEND_") || it.startsWith("DELETE_") || it=="UNINSTALL_APP" } ||
      (native.endsWith("_SEARCH") && key in setOf("SET_ALARM","START_TIMER","OPEN_APP")) ||
      (key=="OPEN_APP" && native.contains("SETTING"))
 }
}
