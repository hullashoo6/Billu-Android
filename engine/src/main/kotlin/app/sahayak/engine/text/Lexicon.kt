package app.sahayak.engine.text

import app.sahayak.engine.text.Concept.*

/**
 * Surface-form → concept dictionary. Every key passes through [TextNormalizer.key], so
 * variants such as "आवाज़"/"आवाज", "माँ"/"मां" and "पन्द्रह"/"पंद्रह" are stored once.
 *
 * Multi-word entries ("नंबर लगाओ", "do not disturb") are matched as phrases and the
 * concept is attached to every token of the phrase.
 */
object Lexicon {
    private val single = HashMap<String, MutableSet<Concept>>()
    private val phrases = HashMap<String, MutableSet<Concept>>() // key: tokens joined by ' '
    private var maxPhraseLen = 1
    /** Every Devanagari word as written in this dictionary (with nukta etc.), for speech-recogniser biasing.
     *  Declared before `init`: object properties initialise in order. */
    private val spoken = HashSet<String>()

    /** Canonical relation keys for relationship words. Aliases are configured by the user. */
    val relationKeys: Map<String, String>

    init {
        // ---------------- grammar
        w(KO, "को, ko, ku")
        w(PAR, "पर, पे, par, pe, pr, on")
        w(MEIN, "में, मे, mein, me, mai, main, in")
        w(SE, "से, se, from")
        w(GEN, "का, की, के, ka, ki, ke, kaa, kee, of")
        w(KI_THAT, "कि, that")
        w(AND, "और, एवं, तथा, aur, or, and, plus aur")
        w(THEN, "फिर, उसके बाद, इसके बाद, उसके बाद में, phir, fir, then, after that")
        w(ALSO, "भी, bhi, also")
        w(MY, "मेरा, मेरी, मेरे, मुझे, मुझको, हमारा, हमारी, हमारे, mera, meri, mere, mujhe, my, me ko")
        w(PLEASE, "प्लीज, प्लीज़, कृपया, जरा, ज़रा, जरा सा, zara, jara, please, pls, plz")
        w(FILLER, "अरे, ओ, ओए, अजी, are, arre, oye, वो, वह, यह, ये, इसे, उसे, इसको, उसको, अब, तो, ना, एक, जो, वाला, वाली, वाले, wo, ye, yeh, ise, abhi to, toh, to, the, a, an, ek, wala, wali, wale, जी, ji")
        w(QUESTION, "क्या, kya, क्यों, kyun, kyu, ?")
        w(IS_ARE, "है, हैं, हो, था, थी, थे, hai, hain, ho, tha, thi, the, is, are, hoga, होगा, होगी, होंगे, रहा, रही, रहे, raha, rahi, rahe")
        w(PAST, "था, थी, थे, गया, गई, गए, बीता, बीते, बीती, पिछला, पिछले, पिछली, tha, thi, gaya, gayi, beeta, yesterday")
        w(NEGATION, "मत, नहीं, नही, न, mat, nahi, nahin, nhi, na, not, dont, don't, do not, never, mut")
        w(WANT, "चाहिए, चाहता, चाहती, चाहते, चाहिये, chahiye, chahta, chahti, want, wanna")
        w(NEED, "है, करना है, करनी है, देखना है, देखनी है, जाना है, बात करनी है")

        // ---------------- generic verbs
        w(DO, "कर, करो, करना, करें, करे, कीजिए, कीजिये, करिए, करिये, करदो, करदे, करके, करवा, करवाओ, करवा दो, करवाना, kar, karo, karna, karen, kijiye, kariye, kardo, karde, karwa, karwao, karwado, do it, करवाइए, करवाइये, कराइए, कराइये, करा, करा दो, करा दीजिए, करवा दीजिए, karao, kara do")
        w(GIVE_AUX, "दो, दे, दीजिए, दीजिये, देना, देंगे, दें, do, de, dijiye, dena, den, दिजिए")
        v(OPEN, "खोल", "khol, kholo, kholna, open, opens, launch, खोलकर")
        w(ON, "चालू, ऑन, आन, on, chalu, chaalu, start, स्टार्ट, शुरू, shuru, शुरु, enable, इनेबल, जारी")
        w(OFF, "बंद, ऑफ, आफ, off, band, bandh, disable, डिसेबल")
        v(BURN_LIGHT, "जला", "jala, jalao, jalana, jala do")
        v(OFF, "बुझा", "bujha, bujhao")
        v(INCREASE, "बढ़ा", "badha, badhao, badhana, badhaa, barha, barhao, increase, raise, up, louder, बढ़", "बढाओ, बढ़ाइए")
        w(INCREASE, "तेज, तेज़, ज्यादा, ज़्यादा, ऊपर, ऊंचा, ऊंची, tez, tej, jyada, zyada, jada, upar, high, higher, more loud, बड़ा कर, अप, जोर से, ज़ोर से, zor se, jor se, loud")
        v(DECREASE, "घटा", "ghata, ghatao, decrease, reduce, lower, down, quieter")
        w(DECREASE, "कम, धीमा, धीमी, धीमे, हल्का, हल्की, नीचे, kam, dheema, dheemi, dhima, dhimi, halka, halki, neeche, niche, low, less, डाउन")
        w(SET, "सेट, set, रख, रखो, रखना, रखें, रखिए, rakh, rakho, rakhna, fix, कर दो, करदो, कर दीजिए, बना दो")
        v(PUT, "लगा", "laga, lagao, lagana, lagado, laga do, lagaiye")
        v(CONNECT, "मिला", "mila, milao, milana, mila do, dial, डायल, connect")
        w(TALK, "बात, baat, bat, talk, speak to")
        v(WRITE, "लिख", "likh, likho, likhna, likh do, write, type, टाइप")
        v(SEND, "भेज", "bhej, bhejo, bhejna, bhej do, send")
        v(SHOW, "दिखा", "dikha, dikhao, dikhana, dikha do, show, display list")
        w(SHOW, "देखना, देखनी, देखने, देखो, देखूं, देख, dekhna, dekhni, dekho, see, view")
        v(TELL, "बता", "bata, batao, batana, bata do, batayiye, tell, bolo kitna")
        w(TELL, "बोलो, बोलिए, सुनाओ, पढ़ो, पढ़कर, bolo, boliye, sunao, padho, say")
        v(SEARCH, "ढूंढ", "dhoond, dhoondo, dhundo, dhund, dhundho, search, find, look up, google kar, गूगल कर")
        v(SEARCH, "खोज", "khoj, khojo")
        w(SEARCH, "गूगल करो, गूगल कर दो, google karo, सर्च, पता करो, पता कीजिए, पता लगाओ, ढूँढो, ढूंढो, ढूढो, ढूंढिए, ढूँढिए, सर्च करो, patakaro, pata karo, pata lagao")
        v(PLAY, "चला", "chala, chalao, chalana, chala do, play, bajao, baja do, सुनाओ, sunao")
        v(PLAY, "बजा", "baja, bajana")
        w(PLAY, "प्ले, play karo")
        v(PAUSE, "रोक", "rok, roko, rok do, pause, पॉज, पॉज़, ठहराओ")
        w(RESUME, "दोबारा चलाओ, फिर से चलाओ, वापस चलाओ, resume, रिज्यूम, जारी रखो, जारी करो")
        w(NEXT, "अगला, अगले, अगली, आगे, next, agla, agle, agli, skip, स्किप")
        w(PREVIOUS, "पिछला, पिछले, पिछली, पीछे, previous, pichla, pichhla, back song")
        v(ADD, "जोड़", "jod, jodo, jod do, add, plus kar")
        v(ADD, "डाल", "daal, dalo, daalo, daal do, dal do")
        w(ADD, "ऐड, एड, शामिल करो, add karo")
        v(DELETE, "मिटा", "mita, mitao, delete, remove, erase, clear, साफ करो, साफ कर दो")
        w(DELETE, "डिलीट, हटा, हटाओ, हटा दो, हटाना, रिमूव, hata, hatao, hata do, क्लियर")
        v(CREATE, "बना", "bana, banao, bana do, create, make, नया बनाओ")
        w(SAVE, "सेव, save, सहेज, सहेजो, सुरक्षित करो")
        v(CHANGE, "बदल", "badal, badlo, badal do, change, modify, बदली")
        w(REMIND, "याद, याद दिलाना, याद दिला, याद दिलाओ, याद दिला देना, याद कराना, याद करा देना, याद करवाना, रिमाइंड, yaad, yad, yaad dilana, yaad dila dena, remind, reminder")
        v(WAKE, "जगा", "jaga, jagao, jaga dena, wake, wake up, उठा देना, उठा दो, उठाना, utha dena, utha dena")
        v(CAPTURE, "खींच", "kheench, khinch, kheencho, khincho, click, क्लिक, capture, ले लो, लो")
        v(SHARE, "शेयर", "share, share karo, बांटो")
        w(START, "शुरू, शुरु, स्टार्ट, start, chalu karo, begin, aarambh, आरंभ")
        v(STOP_VERB, "रुक", "ruk, ruko, ruk jao, stop")
        w(CANCEL, "रद्द, कैंसल, कैंसिल, cancel, radd, खत्म, हटाओ")
        v(READ, "पढ़", "padh, padho, read, padhkar")
        w(GO, "जाना, जाने, जाऊं, जाएं, चलना, पहुंचना, पहुंचना है, jana, jaana, pahunchna, go, reach, ले चलो")
        w(COME, "आना, आ, आओ, आ रहा, आ रही, aana, aa")
        w(LISTEN, "सुन, सुनो, सुनना, सुनने, सुननी, सुनाओ, sun, suno, sunna, sunne, listen")
        w(SPEAK, "बोल, बोलना, बोलो, बोलिए, bol, bolna, speak")
        w(CHECK, "चेक, जांच, जांचो, check, verify")
        w(COMPLETE, "पूरा, पूरी, हो गया, हो गई, पूरा हुआ, done, complete, ho gaya, खत्म हुआ, टिक")
        w(INSTALL, "इंस्टॉल, इंस्टाल, डाउनलोड करना, डाउनलोड करो, install, download karo, डालना है")
        w(UNINSTALL, "अनइंस्टॉल, अनइंस्टाल, uninstall, ऐप हटाओ, ऐप डिलीट")
        w(EDIT, "एडिट, edit, सुधार, सुधारो, बदलो")
        w(SELECT, "चुनो, चुनें, select, choose, chuno")
        w(SNOOZE, "स्नूज, snooze, थोड़ी देर बाद")
        w(RECORD, "रिकॉर्ड, रिकार्ड, record, रिकॉर्डिंग")
        w(CALC_WORD, "हिसाब, कैलकुलेट, गणना, calculate, hisab, hisaab, जोड़कर, कितना होता, कितने होते, कितनी होगी, कितना होगा, कितना हुआ")
        w(CONVERT, "बदलो, कन्वर्ट, convert, में कितने, में कितना, में कितनी, kitne hote")

        // ---------------- modifiers
        w(FULL, "पूरी, पूरा, पूरे, फुल, फुल्ल, सबसे ज्यादा, सबसे ज़्यादा, सबसे तेज, अधिकतम, मैक्सिमम, पूरी तरह, full, poori, puri, pura, max, maximum")
        w(LITTLE, "थोड़ा, थोड़ी, थोड़े, थोड़ा सा, थोड़ी सी, जरा सा, हल्का सा, थोडा, थोडी, thoda, thodi, thora, thori, little, bit, slightly, a bit")
        w(MORE, "और, ज्यादा, aur, more, थोड़ी और, थोड़ा और")
        w(LESS, "कम, less")
        w(PERCENT, "प्रतिशत, परसेंट, पर्सेंट, फीसदी, फ़ीसदी, percent, pratishat, %")
        w(HALF_WORD, "आधा, आधी, आधे, aadha, adha, aadhi, half")
        w(NEW, "नया, नई, नए, new, naya")
        w(ALL, "सब, सारे, सारी, सभी, sab, saare, all, every, पूरी लिस्ट")
        w(LAST, "आखिरी, अंतिम, लास्ट, पिछला, last, aakhri, aakhiri")
        w(FIRST, "पहला, पहली, पहले, first, pehla, pahla")
        w(SLOW, "धीरे, धीमे, आराम से, dheere, slow, slowly")
        w(FAST, "जल्दी, तेजी से, तेज़ी से, jaldi, fast, quickly")
        w(BIG, "बड़ा, बड़े, बड़ी, bada, bade, badi, big, large")
        w(SMALL, "छोटा, छोटे, छोटी, chhota, chota, small")
        w(REPEAT, "दोबारा, फिर से, एक बार और, दुबारा, dobara, phir se, again, repeat, रिपीट")
        w(NOW, "अभी, अब, abhi, ab, now, तुरंत, turant")
        w(AUTO, "ऑटो, अपने आप, auto, automatic, ऑटोमैटिक, स्वतः")
        w(WHICH, "कौन, कौनसा, कौन सा, कौन सी, कौनसी, kaun, konsa, kaunsa, which")
        w(HOW_MUCH, "कितना, कितनी, कितने, kitna, kitni, kitne, how much, how many")
        w(WHAT, "क्या, kya, what")
        w(WHEN, "कब, kab, when")
        w(WHERE, "कहां, कहाँ, किधर, kahan, kaha, where")
        w(WHO, "कौन, kaun, who")
        w(HOW, "कैसे, कैसा, कैसी, kaise, kaisa, kaisi, how")
        w(LEFT_REMAINING, "बचा, बची, बचे, बाकी, शेष, बचा है, बची है, bacha, bachi, baki, baaki, remaining, left")

        // ---------------- communication objects
        w(PHONE, "फोन, फ़ोन, मोबाइल, मोबाईल, phone, fone, fon, mobile")
        w(CALL, "कॉल, काल, call, kol, kall, घंटी बजाओ")
        w(NUMBER, "नंबर, नम्बर, number, नं")
        w(CONTACT, "संपर्क, कॉन्टैक्ट, कांटेक्ट, कॉन्टेक्ट, contact, contacts, sampark")
        w(MESSAGE, "मैसेज, मेसेज, मेसज, मैसेज़, संदेश, msg, message, massage, messege, sandesh, संदेसा")
        w(SMS, "एसएमएस, एस एम एस, sms, text message, टेक्स्ट")
        w(EMAIL, "ईमेल, इमेल, ई मेल, ईमेल्स, मेल, email, e mail, mail, gmail se")
        w(SUBJECT, "विषय, सब्जेक्ट, subject")
        w(DIALER, "डायलर, डायल पैड, dialer, dial pad, कीपैड")
        w(CHAT, "चैट, बातचीत, chat")
        w(VIDEO_CALL, "वीडियो कॉल, विडियो कॉल, video call")

        // ---------------- time & productivity
        w(ALARM, "अलार्म, अलारम, अलाम, alarm, alaram, अलार्म्स")
        w(TIMER, "टाइमर, टाईमर, timer, समय गिनो")
        w(STOPWATCH, "स्टॉपवॉच, स्टॉप वॉच, स्टापवाच, stopwatch, stop watch")
        w(REMINDER, "रिमाइंडर, रिमाईंडर, reminder, reminders, याद दिलाने वाले, अनुस्मारक")
        w(CALENDAR, "कैलेंडर, कैलेंडर, कलेंडर, calendar, पंचांग")
        w(EVENT, "मीटिंग, मीटींग, अपॉइंटमेंट, अपॉइंटमेंट, अपोइंटमेंट, कार्यक्रम, इवेंट, शेड्यूल, शेड्यूल, कार्यक्रम, meeting, appointment, event, schedule, प्रोग्राम")
        w(NOTE, "नोट, नोट्स, टिप्पणी, note, notes, नोटबुक")
        w(LIST, "लिस्ट, सूची, list, खरीदारी की सूची, शॉपिंग लिस्ट, सामान की लिस्ट, चेकलिस्ट, checklist")
        w(ITEM, "चीज, चीजें, सामान, आइटम, item, saman")
        w(TIME, "समय, टाइम, वक्त, वक़्त, बजे, बज, बजा, बजकर, time, samay, waqt, baje, baj, o clock")
        w(DATE, "तारीख, तारीख़, दिनांक, तिथि, डेट, date, tarikh, tareekh")
        w(DAY, "दिन, वार, day, din")
        w(WEEK, "हफ्ता, हफ़्ता, हफ्ते, सप्ताह, week, hafta")
        w(MONTH, "महीना, महीने, माह, month, mahina, mahine")
        w(YEAR, "साल, वर्ष, year, saal")
        w(CLOCK, "घड़ी, क्लॉक, clock, ghadi")

        // ---------------- device controls
        w(VOLUME, "आवाज, आवाज़, अवाज, साउंड, वॉल्यूम, वोल्यूम, वाल्यूम, वॉल्युम, volume, sound, awaz, awaaz, aawaz, awaj, avaz")
        w(RINGTONE, "रिंगटोन, रिंग, घंटी, रिंगर, ringtone, ring, ringer, ghanti")
        w(NOTIFICATION, "नोटिफिकेशन, नोटिफ़िकेशन, सूचना, सूचनाएं, notification, notifications")
        w(MEDIA_STREAM, "मीडिया, media")
        w(MUTE, "म्यूट, म्युट, mute, चुप, चुप करो, बेआवाज")
        w(UNLOCK, "अनलॉक, unlock, लॉक खोलो")
        w(SILENT, "साइलेंट, साइलेंस, सायलेंट, silent, silence, शांत")
        w(VIBRATE, "वाइब्रेट, वाइब्रेशन, वायब्रेट, वाईब्रेशन, कंपन, vibrate, vibration, vibrator")
        w(NORMAL_MODE, "नॉर्मल, नार्मल, सामान्य, जनरल, normal, general, ring mode")
        w(DND, "डू नॉट डिस्टर्ब, डू नॉट डिस्टर्ब मोड, डीएनडी, परेशान न करें, do not disturb, dnd, disturb")
        w(SOUND, "ध्वनि, sound settings")
        w(BRIGHTNESS, "ब्राइटनेस, ब्राईटनेस, ब्राइट्नेस, रोशनी, चमक, brightness, bright, roshni, chamak")
        w(SCREEN, "स्क्रीन, स्क्रिन, डिस्प्ले, screen, display, स्क्रीन की")
        w(LIGHT, "लाइट, light, बत्ती, batti, bati")
        w(FLASHLIGHT, "टॉर्च, टार्च, टोर्च, फ्लैश, फ्लेश, फ्लैशलाइट, फ्लैश लाइट, torch, flash, flashlight, tourch, टॉर्च लाइट")
        w(BATTERY, "बैटरी, बैट्री, बेटरी, बेट्री, बैटरि, battery, battry, betri, battri")
        w(CHARGE, "चार्ज, चार्जिंग, चार्जर, charge, charging, charger")
        w(STORAGE, "स्टोरेज, जगह, मेमोरी, स्पेस, storage, space, memory, jagah, जगह बची")
        w(RAM, "रैम, ram")
        // Phone performance complaints ("फोन धीमा है", "हैंग हो रहा है") and clean-up requests.
        w(SLUGGISH, "धीमा, धीमी, धीरे चल, धीरे चलता, धीरे चल रहा, स्लो, slow, dheema, dheemi, dhima, dhimi, हैंग, hang, हैंग हो, अटक, अटकता, अटकती, अटक रहा, अटक रही, अटक जाता, लैग, lag, lagging, लैग कर, rukta, रुक रुक, गरम हो, गर्म हो, गरम होता, गर्म होता, heat, हीट, hot")
        w(CLEAN_UP, "कैश, cache, कैशे, जंक, junk, क्लीन, clean, ऑप्टिमाइज, optimize, optimise, सफाई, बूस्ट, boost, कचरा, फालतू फाइल, फालतू फाइलें, बेकार फाइल, बेकार फाइलें, साफ, saaf, saf, खाली करो, खाली कर दो, khali karo")
        w(MODEL, "मॉडल, मोडल, कंपनी, model, ब्रांड, brand")
        w(ANDROID, "एंड्रॉइड, एंड्रॉयड, एंड्राइड, android")
        w(VERSION, "वर्जन, वर्ज़न, संस्करण, version")
        w(TIMEZONE, "टाइम जोन, टाइमजोन, समय क्षेत्र, time zone, timezone")
        w(WIFI, "वाईफाई, वाई फाई, वायफाय, वाइफाइ, वाइफाई, wifi, wi fi, वाय फाय")
        w(BLUETOOTH, "ब्लूटूथ, ब्लूटूथ, ब्लुटूथ, bluetooth, blutooth")
        w(INTERNET, "इंटरनेट, नेट, इन्टरनेट, internet, net, online")
        w(MOBILE_DATA, "डेटा, डाटा, मोबाइल डेटा, मोबाइल डाटा, data, mobile data")
        w(AIRPLANE, "एयरप्लेन, एरोप्लेन, फ्लाइट मोड, फ्लाइट, हवाई जहाज, airplane, aeroplane, flight mode, flight")
        w(HOTSPOT, "हॉटस्पॉट, हॉट स्पॉट, हॉटस्पाट, hotspot, hot spot, टेथरिंग")
        w(LOCATION, "लोकेशन, जीपीएस, स्थान, लोकेशन सर्विस, location, gps")
        w(NFC, "एनएफसी, nfc")
        w(VPN, "वीपीएन, vpn")
        w(SIM, "सिम, सिम कार्ड, sim")
        w(NETWORK, "नेटवर्क, सिग्नल, network, signal")
        w(SETTINGS, "सेटिंग, सेटिंग्स, सेटिंग्ज, सेटिंग्स, सेटिंग्स, सैटिंग, setting, settings, सेटिंग्स ऐप")
        w(LANGUAGE, "भाषा, लैंग्वेज, language, bhasha, हिंदी, हिन्दी, अंग्रेजी, अंग्रेज़ी, hindi, english")
        w(KEYBOARD, "कीबोर्ड, की बोर्ड, keyboard, टाइपिंग")
        w(DISPLAY, "डिस्प्ले, display")
        w(FONT, "फॉन्ट, फोंट, अक्षर, लिखावट, font, akshar")
        w(TEXT_SIZE, "अक्षर बड़े, अक्षर छोटे, फॉन्ट साइज, text size, font size, डिस्प्ले साइज")
        w(DARK_MODE, "डार्क मोड, डार्क थीम, काला मोड, dark mode, dark theme, नाइट मोड")
        w(LOCK, "लॉक, लाक, lock, पैटर्न, पिन, pattern, pin, स्क्रीन लॉक")
        w(SECURITY, "सुरक्षा, सिक्योरिटी, security")
        w(ACCESSIBILITY, "एक्सेसिबिलिटी, सुलभता, पहुंच, accessibility, टॉकबैक, talkback")
        w(APP_WORD, "ऐप, एप, ऐप्प, एप्प, ऐप्स, एप्स, एप्लीकेशन, एप्लिकेशन, अप्लीकेशन, app, apps, application")
        w(PERMISSION, "परमिशन, अनुमति, permission, permissions, इजाजत")
        w(DEFAULT, "डिफॉल्ट, डिफ़ॉल्ट, default")
        w(ASSISTANT, "असिस्टेंट, सहायक, assistant")
        w(ROTATION, "रोटेशन, घुमाना, स्क्रीन घूमना, ऑटो रोटेट, rotate, rotation, auto rotate")
        w(TIMEOUT, "टाइमआउट, टाइम आउट, स्क्रीन बंद होने, timeout, sleep")
        w(NIGHT_LIGHT, "नाइट लाइट, आई कम्फर्ट, eye comfort, night light, रीडिंग मोड, blue light")
        w(POWER_SAVER, "बैटरी सेवर, पावर सेवर, बैटरी बचत, battery saver, power saver, पावर सेविंग")
        w(DATA_USAGE, "डेटा यूसेज, डाटा यूसेज, डेटा उपयोग, data usage, कितना डेटा")
        w(WALLPAPER, "वॉलपेपर, वालपेपर, wallpaper, background")
        w(PRINT, "प्रिंट, प्रिंटर, print, printer")
        w(CAST, "कास्ट, स्क्रीन मिररिंग, cast, mirror, mirroring, टीवी पर")
        w(PRIVACY, "प्राइवेसी, गोपनीयता, privacy")
        w(UPDATE, "अपडेट, update, सॉफ्टवेयर अपडेट")
        w(USAGE, "उपयोग, यूसेज, usage")
        w(INFO, "जानकारी, इन्फो, इनफार्मेशन, विवरण, info, information, details, about")
        w(TEMPERATURE, "तापमान, टेम्परेचर, गर्म, गरम, temperature, temp, garam")
        w(HEALTH, "हेल्थ, सेहत, health")
        w(PASSWORD, "पासवर्ड, password, पिन नंबर, कूटशब्द")
        w(OTP, "ओटीपी, otp, ओ टी पी, वेरिफिकेशन कोड")
        w(MONEY, "पैसे, पैसा, रुपये भेजो, रकम, money, paise, paisa, बैलेंस, balance")
        w(PAYMENT, "पेमेंट, भुगतान, यूपीआई, upi, payment, pay, ट्रांसफर, transfer, रिचार्ज करो, बिल भरो")
        w(FACTORY_RESET, "फैक्ट्री रीसेट, फ़ैक्टरी रीसेट, फैक्टरी रिसेट, factory reset, फोन रीसेट, फोन फॉर्मेट, फोन को रीसेट, फोन को फॉर्मेट, phone reset, phone format")
        w(DEVICE, "डिवाइस, यंत्र, device, हैंडसेट")
        w(HEADPHONE, "हेडफोन, ईयरफोन, इयरफोन, हेडसेट, headphone, earphone, headset, earbuds")
        w(SPEAKER, "स्पीकर, speaker, लाउडस्पीकर")
        w(MIC, "माइक, माइक्रोफोन, mic, microphone")
        w(TTS_VOICE, "बोलने की गति, बोलने की स्पीड, तुम्हारी आवाज, आपकी आवाज, assistant voice")
        w(ZOOM, "जूम, ज़ूम, zoom")
        w(MAGNIFY, "मैग्निफाई, मैग्नीफायर, आवर्धन, magnify, magnifier")

        // ---------------- media / camera / files
        w(CAMERA, "कैमरा, केमरा, camera, cam")
        w(PHOTO, "फोटो, फ़ोटो, तस्वीर, तस्वीरें, फोटू, फोटोज, फोटोस, पिक्चर, photo, photos, pic, picture, image, foto")
        w(VIDEO, "वीडियो, विडियो, वीडियोज, video, videos")
        w(SELFIE, "सेल्फी, selfie")
        w(GALLERY, "गैलरी, गेलरी, गैलेरी, gallery, एल्बम, album")
        w(MUSIC, "म्यूजिक, म्यूज़िक, संगीत, music, sangeet")
        w(SONG, "गाना, गाने, गीत, भजन, गानें, गज़ल, गजल, कव्वाली, song, songs, gana, gaana, gaane, bhajan, आरती, चालीसा")
        w(RADIO, "रेडियो, एफएम, radio, fm")
        w(YOUTUBE, "यूट्यूब, यू ट्यूब, युट्यूब, youtube, you tube")
        w(FILE, "फाइल, फ़ाइल, फाईल, फाइलें, file, files")
        w(PDF, "पीडीएफ, पी डी एफ, pdf")
        w(DOCUMENT, "डॉक्यूमेंट, डाक्यूमेंट, दस्तावेज, कागज, document, documents, doc, docs")
        w(DOWNLOADS, "डाउनलोड, डाउनलोड्स, डाउनलोड किए हुए, download, downloads, downloaded")
        w(SCAN, "स्कैन, scan, स्कैनर")
        w(QR, "क्यूआर, क्यू आर, qr, बारकोड, barcode")

        // ---------------- places & web
        w(MAP, "मैप, मैप्स, नक्शा, map, maps, naksha")
        w(ROUTE, "रास्ता, रस्ता, डायरेक्शन, नेविगेशन, दिशा, रूट, rasta, raasta, route, direction, directions, navigate, navigation")
        w(NEARBY, "पास, आसपास, आस पास, नजदीक, नज़दीक, करीब, nearby, near, paas, aaspas, najdeek, nazdeek, नजदीकी, नज़दीकी, करीबी, पास वाला, पास वाली, पास वाले, najdeeki")
        w(HOME, "घर, home, ghar")
        w(OFFICE, "ऑफिस, दफ्तर, office, daftar, दुकान, dukan")
        w(PLACE, "जगह, स्थान, place")
        w(WEBSITE, "वेबसाइट, वेब साइट, साइट, website, site, portal, पोर्टल")
        w(GOOGLE, "गूगल, google, गुगल")
        w(WEB, "इंटरनेट पर, नेट पर, web, ऑनलाइन")
        w(SHOP, "खरीद, खरीदना, खरीदारी, शॉपिंग, shopping, buy, kharid, kharidna, ऑर्डर, order")
        w(WEATHER, "मौसम, weather, mausam, बारिश, तापमान कल")
        w(NEWS, "खबर, खबरें, समाचार, न्यूज, news, khabar")

        // ---------------- calculation
        w(PLUS, "प्लस, जमा, धन, plus, +, add")
        w(MINUS, "माइनस, ऋण, minus, -, घटाओ, घटा, घटाना, ghatao, subtract")
        w(TIMES, "गुणा, गुना, इंटू, टाइम्स, *, ×, x, into, times, multiply, guna")
        w(DIVIDE, "भाग, बटा, डिवाइड, divide, divided by, /, ÷, bhag")
        w(SQUARE, "वर्ग, स्क्वायर, square")
        w(ROOT, "वर्गमूल, स्क्वायर रूट, square root, root")
        w(DISCOUNT, "छूट, डिस्काउंट, discount, chhoot, सेल")
        w(GST, "जीएसटी, जी एस टी, gst")
        w(TAX, "टैक्स, tax")
        w(RUPEE, "रुपये, रुपया, रुपए, रूपये, रु, rs, rupees, rupee, ₹")
        w(EQUALS, "=, बराबर, बराबर है, equals, equal to")

        // ---------------- conversation
        w(HELP_WORD, "मदद, सहायता, हेल्प, help, madad, क्या कर सकते, क्या क्या कर सकते, क्या कर सकती, क्या क्या कर सकती, तुम क्या कर सकते, आप क्या कर सकते")
        w(GREET_WORD, "नमस्ते, नमस्कार, हेलो, हैलो, हाय, राम राम, प्रणाम, सत श्री अकाल, आदाब, namaste, hello, hi, hey, good morning, सुप्रभात, ram ram, jai shri krishna, जय श्री कृष्ण, राधे राधे")
        w(THANKS_WORD, "धन्यवाद, शुक्रिया, थैंक्स, थैंक यू, thanks, thank you, dhanyavad, shukriya, बहुत अच्छे")
        w(YES, "हां, हाँ, हा, हम्म, जी हां, जी हाँ, हां जी, बिल्कुल, ठीक है, सही है, हां करो, हां कर दो, haan, han, ha, yes, yeah, yep, sure, ok kar do, theek hai, thik hai")
        w(OK, "ओके, ठीक, अच्छा, ok, okay, theek, thik, accha, acha")
        w(NO, "नहीं, नही, ना, नो, मत, no, nahi, nahin, nope, mat karo")
        w(STOP_ALL, "रुको, रुक जाओ, रुकिए, बस, बस करो, रहने दो, रहने दीजिए, छोड़ो, छोड़ दो, जाने दो, कैंसल, कैंसिल, रद्द करो, रद्द, अभी नहीं, मत करो, stop, cancel, ruko, bas, rehne do, chhodo, leave it, never mind, कुछ नहीं, kuch nahi, बंद करो बोलना, चुप हो जाओ, चुप रहो")
        w(WRONG, "गलत, ग़लत, गलती, गलत समझे, गलत है, wrong, galat, यह नहीं, वो नहीं")
        w(BACK, "वापस, पीछे जाओ, back, wapas")
        w(ORDINAL, "पहला, पहली, पहले, दूसरा, दूसरी, दूसरे, तीसरा, तीसरी, तीसरे, चौथा, चौथी, चौथे, पांचवां, पांचवीं, आखिरी, first, second, third, fourth, fifth, last, pehla, doosra, dusra, teesra")
        w(IDENTITY_Q, "तुम कौन हो, आप कौन हो, आप कौन हैं, तुम्हारा नाम, आपका नाम, who are you, your name")

        // ---------------- relations
        val relations = mapOf(
            "mother" to "माँ, मां, मम्मी, मम्मा, माता, माताजी, अम्मी, अम्मा, आई, मॉम, maa, ma, mummy, mumma, mom, mother, ammi, amma, mataji",
            "father" to "पापा, पिताजी, पिता, बाबूजी, अब्बा, अब्बू, डैडी, डैड, बाबा, papa, pitaji, father, dad, daddy, abba, abbu, babuji",
            "brother" to "भाई, भैया, भइया, भाईसाहब, दादा, bhai, bhaiya, brother, bro",
            "sister" to "बहन, दीदी, बहना, बहिन, didi, behen, bahan, sister, sis",
            "wife" to "पत्नी, बीवी, wife, patni, biwi, घरवाली, मैडम",
            "husband" to "पति, husband, pati, घरवाले, पतिदेव",
            "son" to "बेटा, बेटे, पुत्र, son, beta",
            "daughter" to "बेटी, पुत्री, daughter, beti",
            "grandfather" to "दादाजी, नानाजी, नाना, grandfather, dadaji, nanaji",
            "grandmother" to "दादी, नानी, दादीजी, नानीजी, grandmother, dadi, nani",
            "home" to "घर, घर वाले, घरवालों, home",
            "uncle" to "चाचा, मामा, ताऊ, फूफा, मौसा, chacha, mama, tau, uncle",
            "aunt" to "चाची, मामी, ताई, बुआ, मौसी, chachi, mami, bua, mausi, aunty, aunt",
            "doctor" to "डॉक्टर, डाक्टर, डॉक्टर साहब, doctor",
            "friend" to "दोस्त, मित्र, यार, friend, dost",
        )
        val rk = HashMap<String, String>()
        for ((rel, forms) in relations) {
            for (f in split(forms)) {
                val k = TextNormalizer.key(f)
                if (k.isEmpty()) continue
                rk[k] = rel
                add(k, RELATION)
            }
        }
        relationKeys = rk
    }

    private fun split(forms: String): List<String> = forms.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private fun w(concept: Concept, forms: String) {
        for (f in split(forms)) { add(TextNormalizer.key(f).ifEmpty { f.trim() }, concept); remember(f) }
    }

    private fun remember(form: String) { form.split(' ').map { it.trim() }.filter { TextNormalizer.isDevanagari(it) }.forEach { spoken += it } }

    /** Words the assistant understands, in normal spelling and in normalised spelling. */
    fun vocabulary(): Set<String> = spoken + single.keys.filter { TextNormalizer.isDevanagari(it) } +
        phrases.keys.flatMap { it.split(' ') }.filter { TextNormalizer.isDevanagari(it) }

    /**
     * Verb with stem [stem]; inflections are generated (बढ़ा → बढ़ाओ, बढ़ाना, बढ़ाइए, बढ़ाएं …,
     * खोल → खोलो, खोलना, खोलिए, खोलें …). [roman] and [extra] are taken literally.
     */
    private fun v(concept: Concept, stem: String, roman: String = "", extra: String = "") {
        val s = TextNormalizer.key(stem)
        val endsWithAa = s.endsWith("ा")
        val suffixes = if (endsWithAa)
            listOf("", "ओ", "ना", "नी", "ने", "इए", "इये", "एं", "ए", "या", "ई", "ते", "ती", "ऊं", "एगा", "एंगे")
        else
            listOf("", "ो", "ना", "नी", "ने", "िए", "िये", "ें", "े", "ा", "ी", "ते", "ती", "ूं", "ेगा", "ेंगे")
        for (suf in suffixes) { add(TextNormalizer.key(s + suf), concept); remember(stem.trim() + suf) }
        if (roman.isNotBlank()) w(concept, roman)
        if (extra.isNotBlank()) w(concept, extra)
    }

    private fun add(key: String, concept: Concept) {
        if (key.isEmpty()) return
        if (key.contains(' ')) {
            phrases.getOrPut(key) { HashSet() }.add(concept)
            maxPhraseLen = maxOf(maxPhraseLen, key.count { it == ' ' } + 1)
        } else {
            single.getOrPut(key) { HashSet() }.add(concept)
        }
    }

    /** Concepts per token; phrase concepts are attached to every token of the phrase. */
    fun annotate(tokens: List<String>): List<Set<Concept>> {
        val out = List(tokens.size) { HashSet<Concept>() }
        for (i in tokens.indices) {
            single[tokens[i]]?.let { out[i].addAll(it) }
            var len = 2
            while (len <= maxPhraseLen && i + len <= tokens.size) {
                val key = tokens.subList(i, i + len).joinToString(" ")
                phrases[key]?.let { cs -> for (j in i until i + len) out[j].addAll(cs) }
                len++
            }
        }
        return out
    }

    /** Index of the first token (and length) of a phrase or word with [concept], or null. */
    fun phraseSpans(tokens: List<String>, concept: Concept): List<IntRange> {
        val spans = ArrayList<IntRange>()
        for (i in tokens.indices) {
            if (single[tokens[i]]?.contains(concept) == true) spans.add(i..i)
            var len = 2
            while (len <= maxPhraseLen && i + len <= tokens.size) {
                val key = tokens.subList(i, i + len).joinToString(" ")
                if (phrases[key]?.contains(concept) == true) spans.add(i until i + len)
                len++
            }
        }
        return spans
    }

    fun conceptsOfWord(token: String): Set<Concept> = single[token] ?: emptySet()

    fun relationOf(token: String): String? = relationKeys[token]

    fun isPhrase(text: String, concept: Concept): Boolean {
        val k = TextNormalizer.key(text)
        return (single[k] ?: phrases[k])?.contains(concept) == true
    }
}
