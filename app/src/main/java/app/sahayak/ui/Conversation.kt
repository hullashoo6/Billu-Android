package app.sahayak.ui

/** Short lived social context. No contacts, disk access or device actions. */
internal class Conversation {
    private val likes = mutableListOf<String>()
    private var until = 0L
    private var mood = ""
    private var cause = ""
    private var focus = ""
    private var joke = 0
    private val jokes = listOf(
        "मैंने कंप्यूटर से पूछा, माउस कहाँ है? बोला, पहले वादा करो कि खाओगे नहीं!",
        "दूधवाले से कहा, कल से एक कटोरी ज़्यादा। बोला, पैसे कौन देगा? मैंने कहा, हिसाब मेरे इंसान के नाम लिख दो!",
        "योग वाले बोले, बिल्ली वाली मुद्रा बनाओ। मैंने कहा, मेरी तो हाज़िरी ही काफ़ी है!"
    )
    private val reasons = mapOf("काम" to "काम|ऑफिस|दफ्तर|work|office|kaam",
        "पढ़ाई" to "पढ़ाई|परीक्षा|exam|padhai|study", "घर" to "घर|परिवार|family|ghar",
        "दोस्तों" to "दोस्तों|दोस्त|friends|dost")
    fun reset() {
        likes.clear()
        until = 0L
        mood = ""
        cause = ""
        focus = ""
    }

    fun reply(raw: String, now: Long): String? {
        if (now >= until) reset()
        val s = raw.lowercase().replace(Regex("""[।,.!?]+"""), " ").trim()
            .replace(Regex("""\s+"""), " ").removePrefix("बिल्लू ").removePrefix("billu ")
            .removeSuffix(" यार").removeSuffix(" yaar")
        fun matches(pattern: String) = Regex(pattern).matches(s)
        fun say(topic: String, line: String): String {
            focus = topic
            until = now + 120000
            return line
        }
        // Explicit social exits end the active companion context without restarting a listening loop.
        if (matches("बस अब|अभी बस|बात यहीं खत्म|अब बात नहीं करनी|चलो फिर मिलते हैं|बाय|अलविदा|bye|goodbye|bas ab|abhi bas|ab baat nahi karni")) {
            reset()
            return "ठीक है जी, फिर बात करेंगे।"
        }
        if (matches("भूल जाओ|सब भूल जाओ|forget that|bhul jao|bhool jao")) {
            reset()
            return "ठीक है, इस बातचीत की पसंद और मन की बात याद से हटा दी।"
        }
        if (matches("मुझे क्या पसंद है|मेरी पसंद क्या है|मुझे क्या क्या पसंद है|mujhe kya (?:pasand|psnd) (?:hai|h)|what do i like"))
            return say("likes", if (likes.isEmpty()) "अभी मुझे पता नहीं। आपको क्या पसंद है?" else "आपको "+likes.joinToString(" और ")+" पसंद है।")
        fun slot(pattern: String) = Regex(pattern).matchEntire(s)?.groupValues?.get(1)
        val active = focus == "likes" && likes.isNotEmpty()
        val edit = if (active) slot("(?:नहीं|नही|nahi|nhi|no) (?:मेरा मतलब |mera matlab )?(.+)") else null
        val extra = if (active) slot("(?:और|aur) (.+) (?:भी|bhi)") else null
        val item = slot("(?:मुझे|मुझको|मेरे को|मने|हमको|म्हाने|mujhe|mujko|mereko|mere ko|meko|manne) (.+) (?:पसंद|पसन्द|pasand|psnd)(?: है| हैं| से| बा| hai| h| hain)?") ?: edit ?: extra
        val blocked = Regex("""(?:^| )(?:नहीं|नही|ना|मत|न|कर|दो|करो|खोल|फोन|कॉल|बंद|रुको|रहने|बस|आवाज|बढ़ा|चलाओ|भेज|nahi|nhi|mat|no|call|phone|bhej|kar|karo|volume|play|stop|cancel)(?: |$)""")
        if (item != null && item.length <= 36 && item.matches(Regex("""[\p{L}\p{M}]+(?: [\p{L}\p{M}]+){0,3}""")) && !blocked.containsMatchIn(item)) {
            if (edit != null) likes.removeAt(likes.lastIndex)
            likes.remove(item)
            likes.add(item)
            if (likes.size > 3) likes.removeAt(0)
            return say("likes", if (edit != null) "अच्छा, आपका मतलब $item था।" else "आपको $item पसंद है। उसमें सबसे अच्छी बात क्या लगती है?")
        }
        if (active && matches("उसका स्वाद|स्वाद|खुशबू|उसकी खुशबू|उसका रंग|उसकी आवाज|taste|khushboo|rang"))
            return say("likes","तो आपको "+likes.last()+" में $s सबसे ज़्यादा पसंद है।")
        if (matches("मेरा मूड कैसा था|पहले कैसा लग रहा था|mera mood kaisa tha|मैं क्यों परेशान था|मैं क्यों परेशान थी|क्या बताया था मैंने")) {
            if (mood.isEmpty()) return "अभी मुझे याद नहीं। आपका दिन कैसा रहा?"
            return say("mood","आपने बताया था कि $mood।"+if (cause.isEmpty()) "" else " आपने $cause की बात की थी।")
        }
        val start = "(?:आज |aaj )?(?:मेरा |mera |मैं |main |i am |हम |म्हारो |मुझे |mujhe )?(?:बहुत |बहुत ही )?"
        val feeling = when {
            matches(start+"(?:मन उदास है|मन नहीं लग रहा|मन ना लागे|मन नइखे लागत|मूड खराब है|मूड ऑफ है|दिल उदास है|उदास हूँ|उदास हूं|दुखी हूँ|अकेला लग रहा है|अकेली लग रही हूँ|mood (?:off|kharab)(?: hai| h)?|sad|feeling low|man nahi lag raha|udaas hu|man ni lag rha)") -> "मन उदास था"
            matches(start+"(?:परेशान हूँ|टेंशन हो रही है|चिंता हो रही है|टेंशन है|tension (?:hai|h)|stressed|pareshan hu)") -> "चिंता हो रही थी"
            matches(start+"(?:खुश हूँ|खुश हूं|मज़ा आ गया|मजा आ गया|दिल खुश है|मूड अच्छा है|खुश हां|khush hu|happy|mood mast hai|maza aa gaya)") -> "मन खुश था"
            else -> null
        }
        if (feeling != null) {
            mood = feeling
            cause = ""
            return say("mood",when(feeling) {
                "मन खुश था" -> "वाह! आज ऐसा क्या हुआ कि आपका दिन बन गया?"
                "चिंता हो रही थी" -> "मैं सुन रहा हूँ। सबसे ज़्यादा चिंता किस बात की है?"
                else -> "मैं यहीं हूँ। मन हो तो बताइए, क्या हुआ?"
            })
        }
        if (focus == "mood") {
            val reason = reasons.entries.firstOrNull { matches("(?:मेरे |मेरी |mere |meri )?(?:"+it.value+")(?: की वजह से| का तनाव है| की टेंशन है| की बात है| के कारण| में दिक्कत है| ki wajah se| ki tension hai| ki vajah se)?") }
            if (reason != null) {
                cause = reason.key
                return say("mood",if (mood == "मन खुश था") "$cause की बात से आज खुशी मिली! सबसे अच्छा पल कौन सा था?" else "$cause की बात आपको परेशान कर रही है। मैं सुनूँ या थोड़ा हँसाऊँ?")
            }
            if (matches("बस सुनो|सुनो|सिर्फ सुनो|bas suno|just listen")) return say("mood","हाँ, मैं सुन रहा हूँ। आराम से बताइए।")
            if (matches("अब ठीक हूँ|अब ठीक है|अब बेहतर लग रहा है|ab thik hu|ab theek hu|better now"))
                return say("better","सुनकर अच्छा लगा।"+if(cause.isEmpty()) " किस बात से फ़र्क पड़ा?" else " $cause वाली बात में क्या बदला?")
        }
        if (matches("जोक सुनाओ|चुटकुला सुनाओ|कोई चुटकुला सुनाओ|हँसाओ|हंसाओ|हँसा दो|मुझे हंसाओ|कुछ मजेदार सुनाओ|joke sunao|joke suna|hasao|hansao|make me laugh|koi joke sunao|kuch funny sunao") ||
            focus == "joke" && matches("एक और|और एक|फिर से|और सुनाओ|ek aur|one more|aur sunao|दूसरा सुनाओ")) {
            val next = if (joke < jokes.size) jokes[joke++] else "मेरे छोटे से चुटकुलों के पिटारे में आज के लिए बस इतने ही हैं जी। चाहें तो कोई किस्सा सुनाइए।"
            return say("joke", next)
        }
        if (matches("का हाल बा|का हो बिल्लू|कइसन बाड़ा|का हाल चाल बा|ka haal ba|ka hal ba|kaisan ba")) return say("hello","हम ठीक बानी। रउआ बताईं, का हाल बा?")
        if (matches("के हाल सै|के हाल चाल सै|के हाल से|के हाल है|ke haal se|ke haal sai|ke haal chaal se")) return say("hello","बढ़िया सै! आप सुनाओ, दिन कैसा गया?")
        if (matches("खम्मा घणी|राम राम सा|के हाल है सा|khamma ghani|ram ram sa")) return say("hello","घणी खम्मा सा! आज का दिन कैसा रहा?")
        if (matches("क्या सीन है|क्या चल रहा है|kya scene hai|kya chal rha h|kya chal raha hai|whats up|kya haal chaal")) return say("hello","बस, एक कान आपकी तरफ़ है और दूसरा रसोई की तरफ़। आपके यहाँ क्या चल रहा है?")
        if (focus == "hello" && matches("बढ़िया|ठीक ठाक|मस्त|बढिया|mast|badhiya|theek thak")) return say("hello","अच्छा! आज की कोई एक बात बताइए जो आपको याद रहेगी।")
        focus = ""
        return null
    }
}
