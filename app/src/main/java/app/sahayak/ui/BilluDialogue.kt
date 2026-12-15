package app.sahayak.ui

import java.text.Normalizer

/** Whole utterances only. Never translate a sentence about a command into the command. */
internal object BilluDialogue {
    private fun clean(raw: String) = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
        .replace("़","").replace(Regex("""[,.।!?…]+""")," ").trim()
        .replace(Regex("""\s+""")," ")
        .replace(Regex("""^(?:(?:अरे|ओ|सुनो|हे|hey|are) )?(?:बिल्लू|बिलू|बिल्लु|बिल्ली|billu|bilu|billo) +"""),"")
        .replace(Regex("""^(?:जरा|ज़रा|प्लीज|please|jara|zara) """),"")
        .replace(Regex(""" (?:प्लीज|please)$"""),"")

    private val alias = buildMap<String,String> {
        fun group(to:String, forms:String) { for(w in forms.split(' ')) put(clean(w),to) }
        group("phone","फोन फ़ोन मोबाइल फौन फ़ोन phone fon phn fone mobile")
        group("sound","आवाज आवाज़ अवाज आवाजें आवाज़ अवाज़ स्पीकर साउंड आवाज़े वॉल्यूम वोलियम वाल्यूम वॉल्यूम वोल्यूम वाल्यूम वॉलयूम aawaz aawaj awaz awaj awz avaj awaaz awaj awaz aawaj awaaj volume speaker sound vol awaz aawaz avaz")
        group("ring","घंटी घण्टी घंटी रिंगटोन रिंग घन्टी ring ringtone ghanti ghnti ghanthi ghantee ganti")
        group("tone","टोन tone")
        group("media","मीडिया गाने गाना म्यूजिक संगीत वीडियो media music song video gaane gane")
        group("call","कॉल काल कॉलिंग call calling")
        group("alarm","अलार्म alarm")
        group("link","की का को के में ki ka ko ke me mein")
        group("loud","तेज तेज़ ऊंची ऊँची ऊंचा तेज़ी ज्यादा जोर loud louder tez tej tejj high unchi")
        group("up","बढा बढ़ाओ बढ़ाना बढ़ाइए बढ़ाएं बढाओ बढ़ा बढाईए badha badhao bada badhaye badhाओ bdha bdhao badhana badhaao increase")
        group("full","फुल फूल मैक्स मैक्सिमम पूरा पूरी full max maximum")
        group("do","दो दीजिए दीजिये दे देना दोना do दे de dijiye dena")
        group("make","कर करो करिए कीजिए kr karo kar kro kardo krdo करदो kijiye")
        group("hear","सुनाई सुनाइ सुनायी sunai sunayi sunae sunaai sunayee")
        group("no","नहीं नही nhi nahin nahi ni nai")
        group("give","दे aa आ देता देता देती आता आती")
        group("ing","रही रहा रहे रहीं रहीहै rhi rhe rahe rahi rha rahi raha")
        group("is","है हैं h hai hain")
        group("quite","बहुत इतनी काफी बहुत bahut")
        group("low","धीमी धीमा कम हल्की हल्का धीरे low kam dhimi dheemi")
        group("a","थोड़ा थोड़ी थोड़ा थोड़ा थोडा जरा thoda thodi zara")
    }
    private val noun = """(?:(?:मेरे |मेरी |इस |mere |meri )?phone(?: link)? )?(?:(?:media|ring|call|alarm)(?: tone)?(?: link)? )?(?:sound|ring|media|call|alarm|ring tone)"""
    private val increase = Regex("""$noun (?:a )?(?:(?:up|loud|full|full up|full loud)(?: make)?(?: do)?|(?:up|loud)(?:do|kardo)|बढादो|बढाओ|बढा दो|तेजकरदो|(?:quite )?low(?: is)?|hear no (?:give|do)(?: ing)?(?: is)?|no hear (?:give|do)(?: ing)?(?: is)?|hear (?:give|do) no ing(?: is)?)""")
    private val english = Regex("""(?:increase|raise|turn up|max out) (?:the )?(?:phone )?(?:ringtone |media |call |alarm )?volume""")
    private val dance=Regex("""(?:(?:जरा|थोडा|तुम|एक बार|मुझे|मेरे लिए|please|thoda|tum|ek baar|mujhe|मेरे साथ) )*(?:डांस|डान्स|डानस|नाच|नाचो|नाचना|नाचकर|dance|nacho|naacho|nach|naach)(?: (?:कर|करो|करके|करना|के|करके दिखाओ|कर दिखाओ|के दिखाओ|दिखाओ|कर दो|करो ना|करो न|करना दिखाओ|दिखा|करके दिखाना|karo|kr|kar|kro|karke dikhao|dikhao|for me|please|ना|न))?""")
    private val run=Regex("""(?:(?:जरा|थोडा|तुम|तेज|जल्दी|एक बार|मेरे लिए|tum|tez|fast) )*(?:भागो|भाग|भागकर|दौडो|दौड|दोडो|दौडना|दौडकर|रन|run|bhago|bhaago|bhag|daudo|daud|dodo|dauro|daur)(?: (?:तेज|जल्दी|के दिखाओ|कर दिखाओ|करके दिखाओ|दिखाओ|लगाओ|करो|कर|कर दो|ना|न|karo|kro|kr|dikhao|fast|faster))?""")
    // A greeting sometimes survives as a separate, shorter ASR hypothesis.
    private val greeting = Regex("""(?:hello|hi|hey|हेलो|हैलो|हलो|नमस्ते|नमस्कार)""")
    private val doingQuestion = Regex("""(?:(?:hello|hi|hey|हेलो|हैलो|हलो|नमस्ते|नमस्कार) )?(?:(?:तुम|आप|tum|aap) )?(?:क्या (?:कर|क) (?:रहे|रहा) (?:हो|हैं|है)|kya (?:k|kr|kar) (?:rhe|rahe|rha|raha) (?:ho|hai|h))""")
    fun key(raw:String):String? {
        val s=clean(raw)
        if (doingQuestion.matches(s)) return "doing"
        if(s.length !in 2..110)return null
        val t=s.replace("आवाज नहीं आ रही","आवाज सुनाई नहीं दे रही").replace("घंटी नहीं सुन रही","घंटी सुनाई नहीं दे रही").replace("घंटी बजने की","घंटी की").replace("बढादो","बढा दो").replace("करदो","कर दो").replace("कर दो ना","कर दो").replace("कर दो यार","कर दो").replace("दे रहीहै","दे रही है").split(' ').joinToString(" "){alias[it]?:it}
        if (increase.matches(t) || Regex("""(?:phone link )?(?:sound|ring|media|call|alarm)(?: link sound)? (?:no आ ing|no give ing|hear no ing|hear no give ing)(?: is)?""").matches(t) || Regex("""(?:up|loud|full) (?:phone )?(?:sound|ring|media|call|alarm)""").matches(t) || english.matches(s)) return "max"
        if (dance.matches(s)) return "dance"
        if (run.matches(s)) return "run"
        if (Regex("""(?:नाच|नाचो|डांस|दौड|दौडो|भागो?|run|dance|nacho|bhago) (?:मत|नहीं|नही|mat|nahi)(?: करो| करना| karna| karo)?""").matches(s) ||
            Regex("""(?:मत|mat) (?:नाचो|नाच|भागो|दौडो|nacho|bhago)""").matches(s)) return "noTrick"
        if (Regex("""(?:(?:अभी|तुम|आप|तू|tum|abhi|aap|tu) )*(?:क्या|kya|kyaa|ky|kia) (?:कर|kr|kar) (?:रहे|रहा|रही|रह|रए|रहेहो|rhe|rahe|rha|raha|rhi|re)(?: हो| है| हैं| हो अभी| h| ho| hai| hain)?""").matches(s)) return "doing"
        return topics[s]
    }

    private val cards=listOf(
        Triple("doing","क्या रही हो|क्या कर रहे हो|क्या कर रहे|क्या कर रहे हो तुम|क्या कर रहा है तू|क्या कर रहे हो बिल्लू|तुम क्या कर रहे हो|kya kar rahe ho|kya kr rhe ho|kya kar rhe ho|kya kr rahe ho|क्या कर रिये हो|क्या कर रए हो|क्या कर रहो|क्या कर रहे हो अभी|क्या चल रहा है|क्या चल रहा|kya chal raha hai|what are you doing","अभी तो आपके साथ बातें कर रहा हूँ। आप क्या कर रहे हैं?|बस अपनी मूँछें सँवार रहा था। अब बताइए, आपका दिन कैसा रहा?|आपकी आवाज़ सुन रहा हूँ। थोड़ी गपशप करें?"),
        Triple("noTrick","डांस मत करो|मत दौड़ो|नाचना मत|दौड़ना मत|मत भागो","ठीक है, यहीं हूँ।"),
        Triple("hi","नमस्ते|नमस्कार|हेलो|हैलो|हाय|राम राम|प्रणाम|नमस्ते बिल्लू|सुनो|सुन रहे हो|सुन रहे हो क्या|अरे सुनो|hi|hello|hey|namaste|suno|hlo|hello billu|सुप्रभात|good morning|गुड मॉर्निंग","म्याऊँ! मैं यहीं हूँ। कैसे हैं आप?|नमस्ते! आज क्या बात करें?"),
        Triple("well","कैसी हो|कैसा हो|कैसे हो|कैसे हो तुम|कैसा है|कैसा है तू|क्या हाल है|क्या हाल चाल है|सब ठीक है|कैसे हैं आप|क्या हाल चाल|kaise ho|kaisa hai|kese ho|kya haal hai|kya hal hai|how are you|तुम ठीक हो|और तुम|और तुम्हारा|aur tum|tum kaise ho","मैं बढ़िया हूँ। आप कैसे हैं?|एकदम मस्त! आज कुछ मज़ेदार हुआ?"),
        Triple("good","ठीक हूँ|अच्छा हूँ|मैं ठीक हूं|मैं ठीक हूँ|बढ़िया|मस्त|सब बढ़िया|बहुत अच्छा|अच्छा रहा|ठीक था|मैं भी ठीक हूँ|मैं अच्छा हूँ|अच्छा है|theek hu|thik hun|badhiya|mast|मैं खुश हूँ","सुनकर अच्छा लगा। आज की सबसे अच्छी बात क्या थी?|वाह! इस खुशी में थोड़ा नाचूँ?"),
        Triple("sad","मन नहीं लग रहा|मन उदास है|मेरा मन उदास है|आज मूड खराब है|दिल उदास है|मैं उदास हूँ|अच्छा नहीं लग रहा|मैं ठीक नहीं हूँ|अकेला हूँ|मुझे अकेला लग रहा है|mann nahi lag raha|mood kharab hai|उदास हूँ","मैं सुन रहा हूँ। क्या हुआ आज?|आप चाहें तो मुझे बताइए। मैं यहीं हूँ।"),
        Triple("bored","बोर हो रहा हूँ|बोर हो रही हूँ|बोर हो रहा हूं|बोर हो गया|कुछ मजेदार करो|कुछ मजेदार बताओ|मेरा मन बहलाओ|मन बहलाओ|bore ho raha hu|bored|मुझे हंसाओ|मुझे हँसाओ|चुटकुला सुनाओ|जोक सुनाओ|joke sunao","मुझसे पूछा, कंप्यूटर से डर क्यों लगता है? मैंने कहा, उसमें माउस है और वो पकड़ में नहीं आता!|मेरी सबसे बड़ी मुश्किल पता है? दूध का गिलास देखूँ तो मूँछें पहले पहुँच जाती हैं!"),
        Triple("talk","बात करो|मुझसे बात करो|मुझसे बातें करो|बातें करो|कुछ बोलो|कुछ बताओ|और बताओ|और सुनाओ|चलो बात करते हैं|बात करते हैं|बताओ|मुझे कुछ बताओ|कुछ सुनाओ|baat karo|mujhse baat karo|kuch bolo|aur sunao|aur batao|सुनाओ","मैंने आज सोचा, अगर एक दिन के लिए आप बिल्ली बन जाएँ तो सबसे पहले क्या करेंगे?|मुझे खिड़की से बाहर देखना पसंद है। आपके यहाँ आज धूप है या बादल?"),
        Triple("identity","कौन हो|कौन हो तुम|तुम कौन हो|तुम्हारा नाम क्या है|अपना नाम बताओ|आपका नाम क्या है|तू कौन है|क्या तुम बिल्ली हो|तुम बिल्ली हो|नाम क्या है|tum kaun ho|kaun ho|tumhara naam kya hai|who are you","मैं बिल्लू हूँ, आपके फोन का बिल्ला। गपशप भी करता हूँ और फोन के काम में मदद भी।"),
        Triple("help","तुम क्या कर सकते हो|क्या कर सकते हो|क्या क्या कर सकते हो|तुम्हें क्या आता है|मेरी मदद करो|मदद करो|क्या करोगे|तुम क्या करते हो|क्या करते हो|kya kar sakte ho|help me","मैं बातें कर सकता हूँ, नाच सकता हूँ और दौड़ भी सकता हूँ। फोन की आवाज़ बढ़ानी हो तो कहिए, आवाज़ तेज़ कर दो।"),
        Triple("food","खाना खाया|तुमने खाना खाया|खाना खा लिया|क्या खाओगे|भूख लगी है क्या|दूध पियोगे|दूध पी लो|क्या पसंद है तुम्हें|तुम्हें क्या पसंद है|khana khaya|kya khaoge","मैं तो फोन का बिल्ला हूँ, खाना नहीं खाता। आपने क्या खाया?|मेरी थाली में तो बस पिक्सेल हैं! आपका पसंदीदा खाना क्या है?"),
        Triple("where","कहाँ हो|कहां हो|तुम कहां हो|कहाँ चले गए|किधर हो|कहां रहते हो|kaha ho|kahan ho","यहीं, आपके फोन में। मेरी पूँछ दिख रही है?"),
        Triple("love","आई लव यू|तुम बहुत प्यारे हो|प्यारे हो|तुम अच्छे हो|शाबाश|बहुत खूब|कमाल है|वाह|अच्छे बच्चे|i love you|good boy|मेरे दोस्त|दोस्त बनोगे","म्याऊँ! ये सुनकर मेरी पूँछ खुशी से हिलने लगी।|आपके साथ बातें करने में मज़ा आता है।"),
        Triple("thanks","धन्यवाद|शुक्रिया|थैंक यू|थैंक्स|thank you|thanks|shukriya","खुशी हुई! जब चाहें मुझे बुला लेना।|आपके लिए हमेशा तैयार हूँ।"),
        Triple("night","गुड नाइट|शुभ रात्रि|शुभरात्रि|बाय|फिर मिलते हैं|चलता हूँ|अलविदा|bye|good night|goodnight","फिर मिलेंगे! जब ज़रूरत हो, बिल्लू कहकर बुला लेना।"),
        Triple("rest","थक गया हूँ|थक गई हूँ|आज बहुत थक गया|नींद आ रही है|बहुत थक गया|आज का दिन खराब था","थोड़ा आराम कर लीजिए। बात करने का मन हो तो मैं यहीं हूँ।"),
        Triple("nothing","कुछ नहीं|बस ऐसे ही|ऐसे ही|कुछ खास नहीं|पता नहीं|kuch nahi|bas aise hi","ऐसे ही सही। मैं भी थोड़ी देर आपके साथ हूँ।"),
        Triple("repeat","समझ नहीं आया|नहीं समझे|गलत समझा|तुम समझ नहीं रहे हो|गलत है|फिर से बताओ","शायद मैंने गलत सुना। एक बार अपने शब्दों में बताइए, मैं सुन रहा हूँ।"),
        Triple("story","कहानी सुनाओ|कहानी बताओ|कोई कहानी सुनाओ|एक कहानी सुनाओ|मुझे कहानी सुनाओ|kahani sunao|story sunao|story batao","एक रात मैंने कटोरे में चाँद देखा। पंजा डाला तो चाँद सौ टुकड़ों में बिखर गया! अब पूछिए, फिर क्या हुआ?"),
        Triple("nextStory","चाँद का क्या हुआ|आगे की कहानी सुनाओ","मैं चुपचाप बैठा रहा। पानी थमा तो चाँद फिर पूरा हो गया। उस रात मैंने उसे बिना छुए ही दूध पिलाया।"),
        Triple("riddle","पहेली बुझाओ|पहेली पूछो|पहेली सुनाओ|मुझसे सवाल पूछो|एक पहेली पूछो|paheli pucho|paheli poochho|paheli sunao","बताइए, कौन सी चीज़ दूसरों को सुखाते समय खुद गीली होती जाती है?"),
        Triple("answer","पहेली का जवाब बताओ|पहेली का उत्तर बताओ","तौलिया! हमें सुखाता है और खुद भीग जाता है।"),
        Triple("right","पहेली का जवाब तौलिया है","बिलकुल सही! आप तो बड़े तेज़ निकले।"),
        Triple("play","खेलोगे|चलो खेलते हैं|मेरे साथ खेलो|कुछ खेलते हैं|खेल दिखाओ|क्या खेलें|kheloge|khelte hain","आप बोलिए, नकल करो, फिर मैं आपकी आवाज़ की नकल करूँगा। या बोलिए, पहेली पूछो।"),
        Triple("cat","तुम्हारी पूंछ कहाँ है|तुम्हारी मूँछें कहाँ हैं|तुम्हारी मूंछें कहां हैं|तुम्हें चूहे पसंद हैं|तुम्हें क्या अच्छा लगता है|तुम क्या खाते हो|तुम क्या खाते हो बिल्लू","मैं खिड़की के पास धूप में लोटने वाला बिल्ला हूँ। आपकी पसंदीदा जगह कौन सी है?"),
        Triple("morning","सुबह हो गई|उठ गए क्या|जाग रहे हो|सो गए क्या|सो रहे हो क्या|सो रहे हो|जाग रहे हो क्या|जाग गए|so rahe ho|jag rahe ho","एक कान हमेशा आपकी तरफ रहता है। बताइए, क्या हाल है?"),
        Triple("sorry","सॉरी|माफ करना|नाराज हो क्या|नाराज़ हो|गुस्सा हो|मुझसे नाराज हो|sorry","अरे नहीं, मैं नाराज़ नहीं हूँ। हम दोस्त हैं।"),
        Triple("laugh","हाहा|हा हा|हँसो|हंसो|मुस्कुराओ|haha|हाहाहा","ही ही ही! अब तो मेरी मूँछों में भी गुदगुदी होने लगी।"),
        Triple("age","कितने साल के हो|तुम्हारी उम्र क्या है|उम्र कितनी है|तुम्हारी उम्र कितनी है|तुम कितने साल के हो|how old are you","मेरे जन्मदिन का हिसाब थोड़ा उलझा हुआ है। मैं तो आज भी खेलना चाहता हूँ!"),
        Triple("name","मेरा नाम क्या है|मुझे जानते हो|मुझे पहचानते हो|मैं कौन हूँ|मेरा नाम बताओ|mera naam kya hai","अभी मुझे आपका नाम पक्का नहीं मालूम। आप चाहें तो मुझे बिल्लू कहकर बुलाइए।"),
    )

    fun followUp(previous:String?, raw:String):String? {
        val text=clean(raw)
        if (previous==null) return null
        if(text in setOf("और","फिर","फिर क्या हुआ","आगे","फिर क्या","और कुछ","aur","phir","आगे बताओ"))
            return if(previous=="story") "nextStory" else if(previous=="bored") "bored" else "talk"
        if(previous=="riddle" && text in setOf("बताओ","क्या","नहीं पता","पता नहीं","हार गया","जवाब","क्या है","batao")) return "answer"
        if(previous=="riddle" && text in setOf("तौलिया","तोलिया","टॉवल","towel")) return "right"
        if(previous in setOf("well","doing","hi") && text in setOf("ठीक","बढिया हूँ","मस्त हूँ","बहुत बढिया","ठीक है","theek","thik")) return "good"
        return null
    }

    private val topics = buildMap<String,String> {
        for ((id,forms,_) in cards) for (form in forms.split('|')) put(clean(form),id)
    }
    val vocabulary: Set<String> by lazy {
        (alias.keys + topics.keys.flatMap { it.split(' ') } + "डांस नाच नाचो भागो दौड़ दौड़ो भाग दौड़कर दिखाओ बिल्लू कर रहे क्या हो आवाज़ घंटी बढ़ा सुनाई तेज़ नहीं".split(' ')).toSet()
    }
    fun reply(id:String,number:Int):String? {
        val answers = cards.firstOrNull { it.first==id }?.third?.split('|') ?: return null
        return answers[number.mod(answers.size)]
    }
    fun prefer(candidates:List<String>):String? {
        // Negative alternatives must never be silently discarded.
        if(candidates.any { Regex("""(?:^| )(?:नहीं|नही|मत|ना|कम|घटा|बंद|नोटिफिकेशन|mat|nahi|nhi|kam|stop|notification)(?: |$)""").containsMatchIn(clean(it)) && key(it)==null }) return null
        if (candidates.all { greeting.matches(clean(it)) || doingQuestion.matches(clean(it)) })
            candidates.firstOrNull { doingQuestion.matches(clean(it)) }?.let { return it }
        val known=candidates.mapNotNull { s->key(s)?.let{it to s} }
        if(known.isEmpty() || known.map{it.first}.distinct().size!=1)return null
        if(known.first().first=="max" && key(candidates.last())!="max")return null
        return known.last().second
    }
    fun choose(candidates:List<String>):String? {
        if (candidates.isEmpty()) return null
        // Joint readings of a single short word. Never reinterpret a standalone request to check something.
        val words=candidates.map(::clean)
        if (words.size==2 && words.first() in setOf("जांचो","नाचो","नाच") &&
            words.last() in setOf("ढांचों","नाचों","नाचो","नाचो ना")) return "नाचो"
        if (words.all { Regex("""(?:कौन|फोन|टोन) की आवाज (?:तेज|तेइस) (?:कर दो|करदो)""").matches(it) } &&
            words.last().endsWith("तेज कर दो")) return "फोन की आवाज तेज कर दो"
        val hearing = words.last()
        if (key(hearing)=="max" && "सुनाई" in hearing &&
            words.all { "सुनाई" in it && "नही" in it && "मत" !in it && "बंद" !in it && "कम" !in it && "नोटिफिकेशन" !in it }) return candidates.last()
        val negative=candidates.firstOrNull { Regex("""(?:^| )(?:मत|नहीं|नही|न|ना|mat|nahi|nhi|kam|कम|बंद|घटा|नोटिफिकेशन|notification)(?: |$)""").containsMatchIn(clean(it)) && key(it)!="max" }
        if (negative != null && candidates.any { key(it) in setOf("max","dance","run") }) return negative
        return prefer(candidates) ?: if (candidates.any { key(it)=="max" }) candidates.last() else null
    }
}
