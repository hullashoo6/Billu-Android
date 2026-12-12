package app.sahayak.engine.result

import app.sahayak.engine.intent.AudioStream
import app.sahayak.engine.intent.Entities
import app.sahayak.engine.intent.IntentType
import app.sahayak.engine.intent.IntentType.*
import app.sahayak.engine.time.HindiTimeParser
import app.sahayak.engine.time.Recurrence
import java.time.LocalDateTime

/** Every user-facing Hindi sentence produced by the engine. Short, polite, spoken-style. */
object Replies {
    const val NOT_UNDERSTOOD = "माफ़ कीजिए, मैं ठीक से समझ नहीं पाया। एक बार फिर से बोलिए, या नीचे लिखकर बताइए।"
    const val CANCELLED = "ठीक है, रद्द कर दिया।"
    const val NOT_DONE = "ठीक है, नहीं किया।"
    const val PENDING_EXPIRED = "पिछली बात पुरानी हो गई, इसलिए उसे छोड़ दिया।"
    const val GREETING = "नमस्ते! बताइए, मैं आपके फोन में क्या करूँ?"
    const val THANKS = "आपका स्वागत है। और कुछ करना हो तो बताइए।"
    const val IDENTITY = "मैं आपका फोन सहायक हूँ। आप हिंदी में बोलिए, मैं आपके फोन के काम करने में मदद करूँगा। मैं आपकी बातें इंटरनेट पर नहीं भेजता।"
    const val HELP = "आप ऐसे बोल सकते हैं: ‘टॉर्च जला दो’, ‘आवाज़ कम करो’, ‘मम्मी को फोन लगाओ’, ‘कल सुबह सात बजे का अलार्म लगाओ’, ‘बैटरी कितनी है’, ‘पाँच मिनट का टाइमर लगाओ’। पूरी सूची ‘क्या-क्या कर सकते हैं’ वाले पन्ने पर है।"

    fun prohibited(intent: IntentType): String = when (intent) {
        PROHIBITED_PAYMENT -> "पैसे भेजने या पेमेंट करने का काम मैं सुरक्षा के कारण नहीं करता। आप पेमेंट ऐप खुद खोलकर, ध्यान से जाँचकर पेमेंट कीजिए। कहें तो मैं ऐप खोल दूँ।"
        PROHIBITED_OTP -> "ओटीपी या वेरिफिकेशन कोड मैं न पढ़ता हूँ, न किसी को बताता हूँ। ओटीपी कभी किसी के साथ साझा मत कीजिए।"
        PROHIBITED_PASSWORD -> "पासवर्ड मैं न देखता हूँ, न बताता हूँ। अपना पासवर्ड किसी को मत बताइए।"
        PROHIBITED_RESET -> "फोन को फ़ैक्टरी रीसेट करना बहुत बड़ा काम है, इससे सारा डेटा मिट जाता है। यह मैं नहीं करता। ज़रूरत हो तो सेटिंग में जाकर खुद सोच-समझकर कीजिए।"
        PROHIBITED_UNLOCK -> "फोन का लॉक खोलना मैं नहीं कर सकता। यह आपकी सुरक्षा के लिए है।"
        else -> "यह काम मैं सुरक्षा के कारण नहीं करता।"
    }

    fun unsupported(label: String?): String = when (label) {
        "screenshot" -> "स्क्रीनशॉट मैं नहीं ले सकता। पावर बटन और आवाज़ कम करने वाला बटन एक साथ दबाइए।"
        "power" -> "फोन बंद या रीस्टार्ट करना मेरे बस में नहीं है। पावर बटन को कुछ देर दबाकर रखिए।"
        "end_call" -> "कॉल काटना मैं नहीं कर सकता। स्क्रीन पर लाल बटन दबाइए।"
        "call_recording" -> "कॉल रिकॉर्ड करना मैं नहीं करता।"
        "read_messages" -> "आपके मैसेज या व्हाट्सऐप की बातें पढ़ना मैं नहीं करता, ताकि आपकी निजी बातें सुरक्षित रहें। मैसेज ऐप खोल दूँ?"
        "force_stop" -> "किसी ऐप को ज़बरदस्ती बंद करना मैं नहीं कर सकता। ऐप की जानकारी वाले पन्ने पर ‘फ़ोर्स स्टॉप’ दबा सकते हैं।"
        "video_call" -> "वीडियो कॉल मैं सीधे शुरू नहीं कर सकता। व्हाट्सऐप खोलकर उस व्यक्ति की चैट में वीडियो बटन दबाइए।"
        else -> "यह काम अभी मैं नहीं कर सकता।"
    }

    fun negated(intent: IntentType): String = "ठीक है, ${describeShort(intent)} नहीं करूँगा।"

    fun askSlot(intent: IntentType, slot: String): String = when (slot) {
        "contact" -> "किसे फोन लगाऊँ? नाम बताइए।"
        "recipient" -> "यह मैसेज किसे भेजना है? नाम या नंबर बताइए।"
        "text" -> when (intent) {
            CREATE_REMINDER -> "किस बात की याद दिलाऊँ?"
            CREATE_NOTE -> "नोट में क्या लिखूँ?"
            else -> "मैसेज में क्या लिखना है?"
        }
        "time" -> when (intent) {
            SET_ALARM -> "अलार्म किस समय का लगाऊँ?"
            CREATE_REMINDER -> "कब याद दिलाऊँ? जैसे ‘शाम छह बजे’ या ‘एक घंटे बाद’।"
            CREATE_EVENT -> "यह कार्यक्रम किस दिन और किस समय का है?"
            else -> "समय बताइए।"
        }
        "duration" -> "टाइमर कितनी देर का लगाऊँ? जैसे ‘पाँच मिनट’।"
        "phone_number" -> "कौन सा नंबर लगाऊँ? नंबर बोलिए।"
        "query" -> "क्या ढूँढूँ?"
        "place" -> "कहाँ जाना है?"
        "items" -> "लिस्ट में क्या जोड़ूँ?"
        "app" -> "कौन सा ऐप?"
        else -> "थोड़ा और बताइए।"
    }

    fun amPmQuestion(intent: IntentType, a: LocalDateTime, p: LocalDateTime): String {
        val clock = HindiTimeParser.describeClock(a.toLocalTime()).substringAfter(' ')
        val amPart = HindiTimeParser.dayPartOf(a.toLocalTime())
        val pmPart = HindiTimeParser.dayPartOf(p.toLocalTime())
        return when (intent) {
            SET_ALARM -> "आप $amPart $clock का अलार्म लगाना चाहते हैं या $pmPart $clock का?"
            CREATE_REMINDER -> "मैं $amPart $clock याद दिलाऊँ या $pmPart $clock?"
            else -> "$amPart $clock या $pmPart $clock?"
        }
    }

    const val PAST_TIME = "यह समय तो निकल चुका है। कोई आगे का समय बताइए।"

    fun confirm(intent: IntentType, e: Entities, describe: (Entities) -> String = { "" }): String = when (intent) {
        RINGER_SILENT -> "फोन साइलेंट करने पर कॉल और नोटिफिकेशन की घंटी नहीं बजेगी। साइलेंट कर दूँ?"
        DND_ON -> "डू नॉट डिस्टर्ब चालू करने पर ज़रूरी कॉल और सूचनाएँ भी नहीं सुनाई देंगी। चालू कर दूँ?"
        VOLUME_MUTE -> if (e.stream == AudioStream.ALARM) "अलार्म की आवाज़ बंद करने पर अलार्म सुनाई नहीं देगा। बंद कर दूँ?" else "घंटी की आवाज़ बंद कर दूँ?"
        DELETE_REMINDER -> if (e.all) "सारे रिमाइंडर मिटा दूँ? यह वापस नहीं होगा।" else "आख़िरी रिमाइंडर मिटा दूँ?"
        REPLACE_NOTE -> "आखिरी नोट की जगह ‘${e.text}’ लिख दूँ? पुराना नोट बदल जाएगा।"
        DELETE_NOTE -> if (e.all) "सारे नोट्स मिटा दूँ? यह वापस नहीं होगा।" else "आख़िरी नोट मिटा दूँ?"
        CLEAR_LIST -> "${e.label ?: "खरीदारी"} की पूरी लिस्ट साफ कर दूँ?"
        else -> "क्या आप चाहते हैं कि मैं ${describeShort(intent)} करूँ?"
    }

    /** Short noun-phrase description used in confirmations and negation replies. */
    fun describeShort(intent: IntentType): String = when (intent) {
        CALL_CONTACT, CALL_NUMBER -> "फोन"
        SEND_SMS -> "मैसेज"
        SEND_WHATSAPP -> "व्हाट्सऐप मैसेज"
        SEND_EMAIL -> "ईमेल"
        SET_ALARM -> "अलार्म"
        START_TIMER -> "टाइमर"
        CREATE_REMINDER -> "रिमाइंडर"
        CREATE_EVENT -> "कैलेंडर में कार्यक्रम"
        VOLUME_UP -> "आवाज़ तेज़"
        VOLUME_DOWN -> "आवाज़ कम"
        VOLUME_MUTE -> "आवाज़ बंद"
        FLASHLIGHT_ON -> "टॉर्च चालू"
        FLASHLIGHT_OFF -> "टॉर्च बंद"
        BRIGHTNESS_UP -> "रोशनी तेज़"
        BRIGHTNESS_DOWN -> "रोशनी कम"
        OPEN_APP -> "ऐप खोलना"
        RINGER_SILENT -> "फोन साइलेंट"
        RINGER_VIBRATE -> "वाइब्रेट मोड"
        DND_ON -> "डू नॉट डिस्टर्ब"
        CREATE_NOTE -> "नोट बनाना"
        ADD_TO_LIST -> "लिस्ट में जोड़ना"
        PLAY_MUSIC -> "गाना चलाना"
        WEB_SEARCH -> "खोज"
        NAVIGATE -> "रास्ता खोलना"
        TAKE_PHOTO -> "फोटो"
        else -> "यह काम"
    }

    fun schedule(dt: LocalDateTime, parser: HindiTimeParser): String = parser.describe(dt)

    fun recurrence(r: Recurrence?): String = when (r) {
        null -> ""
        Recurrence.Daily -> "रोज़ "
        is Recurrence.Weekly -> "हर " + r.days.sorted().joinToString(" और ") { HindiTimeParser.DAYS_HI.getValue(it) } + " "
        is Recurrence.MonthlyOnDay -> "हर महीने की ${r.dayOfMonth} तारीख को "
    }
}
