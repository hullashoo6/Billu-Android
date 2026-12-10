package app.sahayak.engine.matching

import app.sahayak.engine.text.TextNormalizer

/**
 * Generic system roles resolved through Android intents/categories rather than package names,
 * so they work with whichever app the phone maker ships.
 */
enum class SystemApp { CAMERA, GALLERY, BROWSER, CALCULATOR, CALENDAR, CONTACTS, DIALER, MESSAGES, EMAIL, MUSIC, MAPS, CLOCK, SETTINGS, FILES, PLAY_STORE }

data class KnownApp(
    val key: String,
    val hindiName: String,
    val aliases: List<String>,
    val packages: List<String>,
    val system: SystemApp? = null,
    /** Opened in the browser when the app is not installed (never for payment/banking apps). */
    val webUrl: String? = null,
    /** Banking/payment apps are opened only; the assistant never performs transactions in them. */
    val financial: Boolean = false,
)

object KnownApps {
    val all: List<KnownApp> = listOf(
        KnownApp("whatsapp", "व्हाट्सऐप", listOf("व्हाट्सएप", "व्हाट्सऐप", "वॉट्सऐप", "वाट्सएप", "वॉट्सएप", "व्हाट्सअप", "वाट्सअप", "व्हाट्सप", "whatsapp", "whats app", "watsapp", "whatsap", "वॉट्सऐप बिजनेस"), listOf("com.whatsapp", "com.whatsapp.w4b")),
        KnownApp("youtube", "यूट्यूब", listOf("यूट्यूब", "यू ट्यूब", "युट्यूब", "youtube", "you tube"), listOf("com.google.android.youtube", "com.google.android.apps.youtube.mango"), webUrl = "https://m.youtube.com"),
        KnownApp("gmail", "जीमेल", listOf("जीमेल", "जी मेल", "gmail", "g mail"), listOf("com.google.android.gm"), system = SystemApp.EMAIL),
        KnownApp("maps", "गूगल मैप्स", listOf("गूगल मैप", "गूगल मैप्स", "मैप", "मैप्स", "नक्शा", "google map", "google maps", "maps", "map"), listOf("com.google.android.apps.maps", "com.google.android.apps.mapslite"), system = SystemApp.MAPS, webUrl = "https://maps.google.com"),
        KnownApp("chrome", "क्रोम", listOf("क्रोम", "chrome", "गूगल क्रोम", "google chrome"), listOf("com.android.chrome"), system = SystemApp.BROWSER),
        KnownApp("browser", "ब्राउज़र", listOf("ब्राउजर", "ब्राउज़र", "browser", "इंटरनेट ब्राउजर"), emptyList(), system = SystemApp.BROWSER),
        KnownApp("instagram", "इंस्टाग्राम", listOf("इंस्टाग्राम", "इंस्टा", "instagram", "insta"), listOf("com.instagram.android", "com.instagram.lite"), webUrl = "https://www.instagram.com"),
        KnownApp("facebook", "फेसबुक", listOf("फेसबुक", "फ़ेसबुक", "facebook", "fb"), listOf("com.facebook.katana", "com.facebook.lite"), webUrl = "https://m.facebook.com"),
        KnownApp("messenger", "मैसेंजर", listOf("मैसेंजर", "messenger"), listOf("com.facebook.orca", "com.facebook.mlite")),
        KnownApp("telegram", "टेलीग्राम", listOf("टेलीग्राम", "टेलिग्राम", "telegram"), listOf("org.telegram.messenger", "org.telegram.messenger.web")),
        KnownApp("amazon", "अमेज़न", listOf("अमेज़न", "अमेजन", "अमेज़ॉन", "अमेजॉन", "amazon"), listOf("in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping"), webUrl = "https://www.amazon.in"),
        KnownApp("flipkart", "फ्लिपकार्ट", listOf("फ्लिपकार्ट", "फ्लिपकाट", "flipkart"), listOf("com.flipkart.android"), webUrl = "https://www.flipkart.com"),
        KnownApp("meesho", "मीशो", listOf("मीशो", "meesho"), listOf("com.meesho.supply"), webUrl = "https://www.meesho.com"),
        KnownApp("phonepe", "फोनपे", listOf("फोनपे", "फोन पे", "फ़ोनपे", "phonepe", "phone pe"), listOf("com.phonepe.app"), financial = true),
        KnownApp("paytm", "पेटीएम", listOf("पेटीएम", "पेटियम", "paytm"), listOf("net.one97.paytm"), financial = true),
        KnownApp("gpay", "गूगल पे", listOf("गूगल पे", "जीपे", "जी पे", "google pay", "gpay", "g pay", "तेज ऐप"), listOf("com.google.android.apps.nbu.paisa.user"), financial = true),
        KnownApp("bhim", "भीम", listOf("भीम", "भीम यूपीआई", "bhim"), listOf("in.org.npci.upiapp"), financial = true),
        KnownApp("yono", "योनो एसबीआई", listOf("योनो", "एसबीआई", "स्टेट बैंक", "yono", "sbi"), listOf("com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus"), financial = true),
        KnownApp("playstore", "प्ले स्टोर", listOf("प्ले स्टोर", "प्लेस्टोर", "गूगल प्ले", "play store", "playstore", "google play"), listOf("com.android.vending"), system = SystemApp.PLAY_STORE),
        KnownApp("umang", "उमंग", listOf("उमंग", "umang"), listOf("in.gov.umang.negd.g2c"), webUrl = "https://web.umang.gov.in"),
        KnownApp("digilocker", "डिजिलॉकर", listOf("डिजिलॉकर", "डिजी लॉकर", "डिजिलाकर", "digilocker"), listOf("com.digilocker.android"), webUrl = "https://www.digilocker.gov.in"),
        KnownApp("aadhaar", "एम-आधार", listOf("आधार", "एम आधार", "mAadhaar", "aadhaar", "aadhar"), listOf("in.gov.uidai.mAadhaarPlus"), webUrl = "https://uidai.gov.in"),
        KnownApp("irctc", "आईआरसीटीसी", listOf("आईआरसीटीसी", "आई आर सी टी सी", "रेलवे", "रेल", "irctc", "railway"), listOf("cris.org.in.prs.ima"), webUrl = "https://www.irctc.co.in"),
        KnownApp("aarogya", "आरोग्य सेतु", listOf("आरोग्य सेतु", "aarogya setu"), listOf("nic.goi.aarogyasetu")),
        KnownApp("jio", "माय जियो", listOf("जियो", "माय जियो", "jio", "myjio"), listOf("com.jio.myjio")),
        KnownApp("airtel", "एयरटेल", listOf("एयरटेल", "airtel"), listOf("com.myairtelapp")),
        KnownApp("swiggy", "स्विगी", listOf("स्विगी", "swiggy"), listOf("in.swiggy.android"), webUrl = "https://www.swiggy.com"),
        KnownApp("zomato", "ज़ोमैटो", listOf("जोमैटो", "ज़ोमैटो", "zomato"), listOf("com.application.zomato"), webUrl = "https://www.zomato.com"),
        KnownApp("uber", "उबर", listOf("उबर", "uber"), listOf("com.ubercab"), webUrl = "https://m.uber.com"),
        KnownApp("ola", "ओला", listOf("ओला", "ola"), listOf("com.olacabs.customer")),
        KnownApp("rapido", "रैपिडो", listOf("रैपिडो", "rapido"), listOf("com.rapido.passenger")),
        KnownApp("spotify", "स्पॉटिफाई", listOf("स्पॉटिफाई", "स्पोटिफाई", "spotify"), listOf("com.spotify.music")),
        KnownApp("jiosaavn", "जियोसावन", listOf("जियोसावन", "जियो सावन", "सावन", "jiosaavn", "saavn"), listOf("com.jio.media.jiobeats")),
        KnownApp("gaana", "गाना ऐप", listOf("गाना ऐप", "गाना डॉट कॉम", "gaana app"), listOf("com.gaana")),
        KnownApp("ytmusic", "यूट्यूब म्यूजिक", listOf("यूट्यूब म्यूजिक", "youtube music"), listOf("com.google.android.apps.youtube.music")),
        KnownApp("hotstar", "जियोहॉटस्टार", listOf("हॉटस्टार", "जियो हॉटस्टार", "hotstar", "jiohotstar"), listOf("in.startv.hotstar")),
        KnownApp("netflix", "नेटफ्लिक्स", listOf("नेटफ्लिक्स", "netflix"), listOf("com.netflix.mediaclient")),
        KnownApp("primevideo", "प्राइम वीडियो", listOf("प्राइम वीडियो", "prime video"), listOf("com.amazon.avod.thirdpartyclient")),
        KnownApp("snapchat", "स्नैपचैट", listOf("स्नैपचैट", "snapchat"), listOf("com.snapchat.android")),
        KnownApp("sharechat", "शेयरचैट", listOf("शेयरचैट", "शेयर चैट", "sharechat"), listOf("in.mohalla.sharechat")),
        KnownApp("moj", "मोज", listOf("मोज", "moj"), listOf("in.mohalla.video")),
        KnownApp("josh", "जोश", listOf("जोश ऐप", "josh"), listOf("com.eterno.shortvideos")),
        KnownApp("truecaller", "ट्रूकॉलर", listOf("ट्रूकॉलर", "ट्रू कॉलर", "truecaller"), listOf("com.truecaller")),
        KnownApp("google", "गूगल", listOf("गूगल", "गूगल ऐप", "google", "google app"), listOf("com.google.android.googlequicksearchbox")),
        KnownApp("photos", "गूगल फोटोज़", listOf("गूगल फोटो", "गूगल फोटोज", "google photos"), listOf("com.google.android.apps.photos")),
        KnownApp("drive", "गूगल ड्राइव", listOf("ड्राइव", "गूगल ड्राइव", "google drive", "drive"), listOf("com.google.android.apps.docs")),
        KnownApp("meet", "गूगल मीट", listOf("गूगल मीट", "मीट", "google meet"), listOf("com.google.android.apps.tachyon", "com.google.android.apps.meetings")),
        KnownApp("zoom", "ज़ूम ऐप", listOf("ज़ूम ऐप", "zoom app"), listOf("us.zoom.videomeetings")),
        KnownApp("lens", "गूगल लेंस", listOf("गूगल लेंस", "लेंस", "google lens"), listOf("com.google.ar.lens")),
        KnownApp("translate", "गूगल ट्रांसलेट", listOf("ट्रांसलेट", "गूगल ट्रांसलेट", "अनुवाद", "google translate", "translate"), listOf("com.google.android.apps.translate"), webUrl = "https://translate.google.com"),
        KnownApp("camera", "कैमरा", listOf("कैमरा", "camera"), emptyList(), system = SystemApp.CAMERA),
        KnownApp("gallery", "गैलरी", listOf("गैलरी", "gallery", "फोटो गैलरी", "एल्बम"), emptyList(), system = SystemApp.GALLERY),
        KnownApp("calculator", "कैलकुलेटर", listOf("कैलकुलेटर", "कैलकुलेटर", "कैल्कुलेटर", "calculator", "गणक"), emptyList(), system = SystemApp.CALCULATOR),
        KnownApp("calendar", "कैलेंडर", listOf("कैलेंडर", "calendar"), emptyList(), system = SystemApp.CALENDAR),
        KnownApp("contacts", "संपर्क", listOf("कॉन्टैक्ट्स", "कॉन्टैक्ट", "संपर्क", "contacts", "phonebook", "फोनबुक"), emptyList(), system = SystemApp.CONTACTS),
        KnownApp("dialer", "फोन ऐप", listOf("डायलर", "फोन ऐप", "dialer", "phone app", "कॉल ऐप"), emptyList(), system = SystemApp.DIALER),
        KnownApp("messages", "मैसेज ऐप", listOf("मैसेज ऐप", "मैसेजेस", "एसएमएस ऐप", "messages", "sms app"), emptyList(), system = SystemApp.MESSAGES),
        KnownApp("clock", "घड़ी", listOf("घड़ी", "क्लॉक", "clock", "घड़ी ऐप"), emptyList(), system = SystemApp.CLOCK),
        KnownApp("music", "म्यूज़िक प्लेयर", listOf("म्यूजिक प्लेयर", "म्यूजिक ऐप", "music player", "music app"), emptyList(), system = SystemApp.MUSIC),
        KnownApp("files", "फाइल मैनेजर", listOf("फाइल मैनेजर", "फ़ाइल मैनेजर", "फाइल्स", "file manager", "files"), listOf("com.google.android.apps.nbu.files"), system = SystemApp.FILES),
    )

    private val aliasIndex: Map<String, KnownApp> = buildMap {
        for (app in all) for (a in app.aliases + app.hindiName) put(TextNormalizer.key(a), app)
    }
    private val maxAliasTokens = aliasIndex.keys.maxOf { it.count { c -> c == ' ' } + 1 }

    fun byKey(key: String): KnownApp? = all.firstOrNull { it.key == key }

    /** Longest alias match inside [tokens]: returns app and token range. */
    fun find(tokens: List<String>): Pair<KnownApp, IntRange>? {
        var best: Pair<KnownApp, IntRange>? = null
        for (i in tokens.indices) {
            for (len in minOf(maxAliasTokens, tokens.size - i) downTo 1) {
                val k = tokens.subList(i, i + len).joinToString(" ")
                val app = aliasIndex[k] ?: continue
                if (best == null || len > best.second.count()) best = app to (i until i + len)
                break
            }
        }
        return best
    }

    /** Exact alias lookup for a whole phrase. */
    fun lookup(phrase: String): KnownApp? = aliasIndex[TextNormalizer.key(phrase)]
}
