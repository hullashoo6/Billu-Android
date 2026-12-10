"""
Generates the development Hindi command corpus (engine/src/test/resources/corpus/dev.tsv).

Each line: utterance \t expected \t checks \t flags
  expected : intent id(s) executed, '|'-separated for compound commands, or '-' when nothing executes
  checks   : ';'-separated key=value entity assertions (see CorpusTest.kt for keys)
  flags    : NEG (negated, must NOT execute), CLARIFY, CONFIRM, REFUSE, NOTUNDERSTOOD, INFO

Templates were written from how people actually phrase requests (colloquial Hindi, Hinglish,
Roman Hindi, recogniser spelling variants), not from the parser's internal patterns. The
held-out set (heldout.tsv) is written separately by hand and is never used to tune rules.
Deterministic: fixed random seed. Clock assumed by tests: Thursday 2026-12-10 10:00.
"""
import random, pathlib, itertools

random.seed(20261210)
OUT = pathlib.Path(__file__).resolve().parent.parent / "engine/src/test/resources/corpus/dev.tsv"
rows = []

def add(u, exp, checks="", flags=""):
    rows.append((u.strip(), exp, checks, flags))

def pick(xs, k):
    xs = list(xs)
    return random.sample(xs, min(k, len(xs)))

NAMES = ["राहुल", "अमित", "सुनीता", "प्रिया", "रमेश", "सीमा", "विकास", "अंकित", "पूजा", "मनोज", "दीपक", "नेहा",
         "सुरेश जी", "गुप्ता जी", "शर्मा जी", "अनिल", "रवि", "कविता", "Rahul", "Amit"]
RELS = [("मम्मी", "mother"), ("माँ", "mother"), ("पापा", "father"), ("पिताजी", "father"), ("भाई", "brother"),
        ("भैया", "brother"), ("दीदी", "sister"), ("बहन", "sister"), ("चाचा", "uncle"), ("मामा", "uncle"),
        ("बेटा", "son"), ("बेटी", "daughter"), ("दादी", "grandmother"), ("पत्नी", "wife"), ("डॉक्टर साहब", "doctor")]

# ---------------------------------------------------------------- calls
CALL_T = ["{n} को फोन लगाओ", "{n} को कॉल करो", "{n} को फोन करो", "{n} को फोन मिला दो", "{n} से बात करवा दो",
          "{n} को कॉल लगा दो", "ज़रा {n} को फोन लगाना", "{n} का नंबर लगाओ", "{n} को फ़ोन कर दो", "मुझे {n} से बात करनी है",
          "{n} को कॉल करना है", "{n} को एक कॉल कर दो", "{n} को फोन लगा दीजिए", "मेरे {n} को फोन मिलाओ", "{n} को अभी फोन लगाओ",
          "{n} को फोन लगाओ ना", "जल्दी से {n} को कॉल करो", "{n} को फोन मिलाइए"]
for n in NAMES:
    for t in pick(CALL_T, 7):
        if t.startswith("मेरे"):
            continue
        add(t.format(n=n), "calls.contact", f"who={n}")
for r, key in RELS:
    for t in pick(CALL_T, 6):
        add(t.format(n=r), "calls.contact", f"rel={key}")
ROMAN_CALL = ["{n} ko call karo", "{n} ko phone lagao", "{n} ko phone karo", "{n} se baat karwa do", "{n} ko call laga do"]
for n in ["rahul", "amit", "priya", "mummy", "papa", "bhaiya", "didi"]:
    for t in ROMAN_CALL:
        add(t.format(n=n), "calls.contact")

def spoken_digits(num):
    w = ["शून्य", "एक", "दो", "तीन", "चार", "पांच", "छह", "सात", "आठ", "नौ"]
    return " ".join(w[int(d)] for d in num)

for _ in range(30):
    num = str(random.choice([6, 7, 8, 9])) + "".join(str(random.randint(0, 9)) for _ in range(9))
    t = random.choice(["{x} पर कॉल करो", "{x} पर फोन लगाओ", "{x} नंबर पर फोन करो", "इस नंबर पर फोन लगाओ {x}", "{x} नंबर मिलाओ", "{x} पर कॉल लगा दो"])
    add(t.format(x=num), "calls.number", f"num={num}")
    sp = spoken_digits(num)
    add(random.choice(["{x} पर कॉल करो", "{x} पर फोन लगाओ", "{x} नंबर लगाओ"]).format(x=sp), "calls.number", f"num={num}")
    add(f"{num[:5]} {num[5:]} पर फोन लगाओ", "calls.number", f"num={num}")
for n in pick(NAMES, 10) + [r for r, _ in RELS[:6]]:
    add(random.choice(["{n} का नंबर बताओ", "{n} का मोबाइल नंबर बताओ", "{n} का नंबर क्या है", "{n} का फोन नंबर बताइए"]).format(n=n),
        "contacts.tell_number")
for t in ["डायलर खोलो", "डायल पैड खोलो", "फोन वाला डायलर खोल दो", "dialer kholo"]:
    add(t, "calls.dialer")

# ---------------------------------------------------------------- messages
BODIES = ["मैं घर पहुँच गया हूँ", "दूध और ब्रेड लेते आना", "फोन बंद मत करना", "मैं दस मिनट में आ रहा हूँ", "आज शाम सात बजे मिलते हैं",
          "टॉर्च लेकर आना", "खाना बन गया है", "कल की मीटिंग रद्द हो गई है", "अलार्म लगा लेना", "मुझे थोड़ी देर हो जाएगी",
          "बैंक का काम हो गया", "दवाई टाइम पर ले लेना", "बच्चों को स्कूल से ले आना", "गाड़ी की चाबी मेज पर है",
          "मैं ट्रेन में बैठ गया हूँ", "पैसे मिल गए धन्यवाद", "रात को फोन करना", "आवाज़ कम करके टीवी देखना"]
SMS_T = ["{n} को मैसेज लिखो कि {b}", "{n} को मैसेज भेजो कि {b}", "{n} को एसएमएस करो कि {b}", "{n} को संदेश भेजो कि {b}",
         "{n} को मैसेज कर दो कि {b}", "{n} को लिखो कि {b}", "{n} को मेसेज भेज दो कि {b}", "{n} ko message bhejo ki {b}"]
WA_T = ["{n} को व्हाट्सऐप पर लिखो कि {b}", "{n} को व्हाट्सएप मैसेज भेजो कि {b}", "{n} को वॉट्सऐप करो कि {b}",
        "व्हाट्सऐप पर {n} को भेजो कि {b}", "{n} ko whatsapp par likho ki {b}"]
EM_T = ["{n} को ईमेल लिखो कि {b}", "{n} को मेल भेजो कि {b}", "{n} को ईमेल भेज दो कि {b}"]
for n in NAMES[:14] + [r for r, _ in RELS[:5]]:
    for b in pick(BODIES, 3):
        add(random.choice(SMS_T).format(n=n, b=b), "messages.sms", f"text={b}")
    b = random.choice(BODIES)
    add(random.choice(WA_T).format(n=n, b=b), "messages.whatsapp", f"text={b}")
    b = random.choice(BODIES)
    add(random.choice(EM_T).format(n=n, b=b), "messages.email", f"text={b}")
for n in pick(NAMES, 6):
    add(f"{n} को मैसेज भेजो", "-", "", "CLARIFY")
    add(f"{n} को अभी मैसेज मत भेजना", "-", "", "NEG")
add("मैसेज भेजो कि मैं आ रहा हूँ", "-", "", "CLARIFY")

# ---------------------------------------------------------------- flashlight
for t in ["टॉर्च चालू करो", "टॉर्च जला दो", "टॉर्च जलाओ", "टॉर्च ऑन करो", "फ्लैश चालू करो", "फ्लैशलाइट ऑन कर दो", "लाइट जला दो",
          "टॉर्च चालू कर दीजिए", "ज़रा टॉर्च जलाना", "torch jala do", "torch on karo", "flash on karo", "टॉर्च शुरू करो",
          "अंधेरा है टॉर्च जला दो", "टॉर्च", "टार्च जलाओ", "मोबाइल की टॉर्च जला दो", "फोन की लाइट जला दो", "टोर्च चालू करो"]:
    add(t, "flashlight.on")
for t in ["टॉर्च बंद करो", "फ्लैश बंद करो", "टॉर्च बुझा दो", "लाइट बंद करो", "टॉर्च ऑफ कर दो", "torch band karo", "flash off karo",
          "टॉर्च बंद कर दीजिए", "फ्लैशलाइट बंद करो", "मोबाइल की टॉर्च बंद करो"]:
    add(t, "flashlight.off")
for d, s in [("दो मिनट", 120), ("पांच मिनट", 300), ("तीस सेकंड", 30), ("एक मिनट", 60), ("दस मिनट", 600)]:
    add(f"{d} के लिए टॉर्च जला दो", "flashlight.on", f"dur={s}")
    add(f"टॉर्च {d} के लिए चालू करो", "flashlight.on", f"dur={s}")
add("टॉर्च चालू है क्या", "flashlight.status")
add("टॉर्च तेज करो", "flashlight.brighter")
add("टॉर्च की रोशनी थोड़ी कम करो", "flashlight.dimmer")
add("टॉर्च मत जलाना", "-", "", "NEG")

# ---------------------------------------------------------------- volume
for t in ["आवाज़ कम करो", "आवाज़ थोड़ी कम करो", "वॉल्यूम कम करो", "साउंड कम कर दो", "आवाज़ धीमी करो", "आवाज घटाओ", "awaz kam karo",
          "volume kam karo", "आवाज़ थोड़ा कम कर दीजिए", "वोल्यूम डाउन करो", "आवाज़ हल्की करो", "गाने की आवाज़ कम करो"]:
    add(t, "audio.volume_down", "stream=MEDIA")
for t in ["आवाज़ बढ़ाओ", "आवाज़ तेज करो", "वॉल्यूम बढ़ा दो", "आवाज़ थोड़ी बढ़ाओ", "साउंड बढ़ाओ", "awaz badhao", "volume badha do",
          "आवाज़ ज़्यादा करो", "आवाज़ ऊंची करो", "वोल्यूम अप करो", "आवाज़ थोड़ा और तेज़ करो"]:
    add(t, "audio.volume_up", "stream=MEDIA")
for t in ["आवाज़ पूरी बढ़ा दो", "वॉल्यूम फुल कर दो", "आवाज़ सबसे तेज कर दो", "पूरी आवाज़ कर दो", "volume full karo"]:
    add(t, "audio.volume_max")
for p, w in [(50, "पचास"), (30, "तीस"), (70, "सत्तर"), (20, "बीस"), (100, "सौ"), (80, "अस्सी"), (40, "चालीस"), (60, "साठ")]:
    add(f"वॉल्यूम {w} प्रतिशत कर दो", "audio.volume_set", f"pct={p}")
    add(f"आवाज़ {p}% पर रखो", "audio.volume_set", f"pct={p}")
    add(f"volume {p} percent karo", "audio.volume_set", f"pct={p}")
add("आवाज़ आधी कर दो", "audio.volume_set", "pct=50")
for t in ["आवाज़ बंद करो", "फोन म्यूट कर दो", "म्यूट करो", "वॉल्यूम म्यूट करो", "आवाज़ बिल्कुल बंद कर दो"]:
    add(t, "audio.mute")
for t in ["आवाज़ वापस चालू करो", "म्यूट हटाओ", "म्यूट बंद करो"]:
    add(t, "audio.unmute")
for t in ["आवाज़ कितनी है", "वॉल्यूम कितना है", "अभी आवाज़ कितनी है"]:
    add(t, "audio.volume_query")
for t in ["रिंगटोन की आवाज़ बढ़ाओ", "घंटी की आवाज़ तेज करो"]:
    add(t, "audio.volume_up", "stream=RING")
for t in ["रिंगटोन की आवाज़ कम करो", "घंटी की आवाज़ धीमी करो"]:
    add(t, "audio.volume_down", "stream=RING")
add("अलार्म की आवाज़ बढ़ाओ", "audio.volume_up", "stream=ALARM")
add("अलार्म की आवाज़ कम करो", "audio.volume_down", "stream=ALARM")
add("आवाज़ कम मत करना", "-", "", "NEG")
add("आवाज़ मत बढ़ाना", "-", "", "NEG")
add("ज़ोर से बोलो", "audio.volume_up")

# ---------------------------------------------------------------- ringer & dnd
for t in ["फोन साइलेंट कर दो", "साइलेंट मोड चालू करो", "फोन को साइलेंट पर रखो", "silent kar do", "फोन साइलेंट पे डाल दो"]:
    add(t, "-", "", "CONFIRM")
for t in ["फोन वाइब्रेशन पर कर दो", "वाइब्रेट मोड चालू करो", "फोन को वाइब्रेट पर रखो", "vibrate mode karo", "वाइब्रेशन वाला मोड कर दो"]:
    add(t, "audio.ringer_vibrate")
for t in ["साइलेंट हटाओ", "साइलेंट मोड बंद करो", "फोन नॉर्मल मोड पर करो", "घंटी चालू करो", "वाइब्रेशन बंद करो"]:
    add(t, "audio.ringer_normal")
for t in ["डू नॉट डिस्टर्ब चालू करो", "dnd on karo", "डीएनडी चालू कर दो"]:
    add(t, "-", "", "CONFIRM")
for t in ["डू नॉट डिस्टर्ब बंद करो", "dnd off karo", "डीएनडी हटाओ".replace("हटाओ", "बंद करो")]:
    add(t, "audio.dnd_off")
add("डू नॉट डिस्टर्ब की सेटिंग खोलो", "settings.open", "page=DND")
add("आवाज़ की सेटिंग खोलो", "settings.open", "page=SOUND")

# ---------------------------------------------------------------- brightness & display
for t in ["स्क्रीन की रोशनी कम करो", "ब्राइटनेस कम करो", "ब्राइटनेस घटाओ", "स्क्रीन की लाइट कम करो", "रोशनी थोड़ी कम करो",
          "brightness kam karo", "स्क्रीन बहुत तेज है", "स्क्रीन की चमक कम करो", "ब्राइटनेस थोड़ी कम कर दीजिए"]:
    add(t, "display.brightness_down")
for t in ["ब्राइटनेस बढ़ाओ", "स्क्रीन की रोशनी बढ़ाओ", "रोशनी तेज करो", "brightness badhao", "स्क्रीन की लाइट बढ़ा दो",
          "स्क्रीन बहुत धीमी है", "ब्राइटनेस थोड़ी ज़्यादा करो"]:
    add(t, "display.brightness_up")
for p, w in [(25, "पच्चीस"), (50, "पचास"), (75, "पचहत्तर"), (10, "दस"), (90, "नब्बे")]:
    add(f"ब्राइटनेस {w} प्रतिशत कर दो", "display.brightness_set", f"pct={p}")
    add(f"स्क्रीन की रोशनी {p}% करो", "display.brightness_set", f"pct={p}")
add("ब्राइटनेस फुल कर दो", "display.brightness_set", "pct=100")
add("ब्राइटनेस कितनी है", "display.brightness_query")
add("ऑटो ब्राइटनेस चालू करो", "display.auto_brightness_on")
add("ऑटो ब्राइटनेस बंद करो", "display.auto_brightness_off")
add("ऑटो रोटेट चालू करो", "display.rotation_on")
add("स्क्रीन रोटेशन बंद करो", "display.rotation_off")
add("ब्राइटनेस मत बढ़ाना", "-", "", "NEG")
for t, page in [("डार्क मोड की सेटिंग खोलो", "DARK_MODE"), ("डार्क मोड चालू करना है", "DARK_MODE"), ("अक्षर बड़े करने हैं", "FONT_SIZE"),
                ("फॉन्ट साइज बड़ा करो", "FONT_SIZE"), ("स्क्रीन टाइमआउट की सेटिंग खोलो", "SCREEN_TIMEOUT"),
                ("डिस्प्ले सेटिंग खोलो", "DISPLAY"), ("नाइट लाइट की सेटिंग खोलो", "NIGHT_LIGHT"), ("ब्राइटनेस की सेटिंग खोलो", "BRIGHTNESS"),
                ("वॉलपेपर बदलना है", "WALLPAPER"), ("रोटेशन की सेटिंग खोलो", "ROTATION")]:
    add(t, "settings.open", f"page={page}")

# ---------------------------------------------------------------- device info
for t in ["बैटरी कितनी बची है", "बैटरी कितनी है", "कितनी बैटरी है", "बैटरी कितने प्रतिशत है", "battery kitni hai", "बैटरी बताओ",
          "फोन में चार्ज कितना है", "बैटरी", "मेरी बैटरी कितनी बची है", "बैटरी लेवल बताओ"]:
    add(t, "device.battery_level")
for t in ["फोन चार्ज हो रहा है क्या", "चार्जिंग हो रही है क्या", "क्या फोन चार्ज हो रहा है", "charging ho rahi hai kya", "चार्जर लगा है क्या"]:
    add(t, "device.charging")
add("बैटरी का तापमान कितना है", "device.battery_temperature")
add("बैटरी गर्म तो नहीं है", "device.battery_temperature")
for t in ["फोन में कितनी जगह बची है", "स्टोरेज कितनी बची है", "मेरे फोन में कितनी जगह है", "मेमोरी कितनी बची है", "storage kitna hai"]:
    add(t, "device.storage")
for t in ["मेरे फोन में जगह कम है", "फोन की मेमोरी भर गई है", "स्टोरेज की सेटिंग खोलो"]:
    add(t, "settings.open", "page=STORAGE")
add("रैम कितनी है", "device.memory")
for t in ["मेरा फोन कौन सा मॉडल है", "फोन का मॉडल बताओ", "यह कौन सी कंपनी का फोन है"]:
    add(t, "device.model")
for t in ["एंड्रॉइड वर्जन क्या है", "फोन का एंड्रॉयड वर्जन बताओ"]:
    add(t, "device.android_version")
for t in ["अभी कितने बजे हैं", "टाइम क्या हुआ है", "समय बताओ", "कितने बजे हैं", "time kya hua hai", "अभी क्या समय है", "टाइम बताओ"]:
    add(t, "device.time")
for t in ["आज कौन सी तारीख है", "आज की तारीख बताओ", "आज क्या तारीख है", "aaj ki date kya hai", "तारीख बताओ"]:
    add(t, "device.date")
for t in ["आज कौन सा दिन है", "आज क्या वार है", "आज कौनसा दिन है"]:
    add(t, "device.day")
add("टाइम ज़ोन क्या है", "device.timezone")
for t in ["मेरा इंटरनेट चल रहा है क्या", "नेट चल रहा है क्या", "इंटरनेट है क्या", "internet chal raha hai kya"]:
    add(t, "device.internet_status")
add("वाईफाई जुड़ा है क्या", "device.wifi_status")
add("ब्लूटूथ चालू है क्या", "device.bluetooth_status")
add("बैटरी सेवर चालू है क्या", "device.power_saver")

# ---------------------------------------------------------------- connectivity
CONN = [("वाईफाई", "WIFI"), ("वाई फाई", "WIFI"), ("ब्लूटूथ", "BLUETOOTH"), ("मोबाइल डेटा", "MOBILE_DATA"), ("डेटा", "MOBILE_DATA"),
        ("एयरप्लेन मोड", "AIRPLANE"), ("फ्लाइट मोड", "AIRPLANE"), ("हॉटस्पॉट", "HOTSPOT"), ("लोकेशन", "LOCATION"), ("जीपीएस", "LOCATION"),
        ("इंटरनेट", "INTERNET"), ("एनएफसी", "NFC")]
for w, k in CONN:
    add(f"{w} चालू करो", "connectivity.change", f"conn={k};state=true")
    add(f"{w} बंद करो", "connectivity.change", f"conn={k};state=false")
    add(random.choice([f"{w} चालू करना है", f"{w} ऑन कर दो", f"{w} ऑन करो"]), "connectivity.change", f"conn={k};state=true")
for w, page in [("वाईफाई", "WIFI"), ("ब्लूटूथ", "BLUETOOTH"), ("हॉटस्पॉट", "HOTSPOT"), ("लोकेशन", "LOCATION"), ("एयरप्लेन मोड", "AIRPLANE"),
                ("मोबाइल नेटवर्क", "MOBILE_NETWORK"), ("वीपीएन", "VPN"), ("सिम", "SIM"), ("डेटा यूसेज", "DATA_USAGE")]:
    add(f"{w} की सेटिंग खोलो", "settings.open", f"page={page}")
add("हॉटस्पॉट खोलो", "settings.open", "page=HOTSPOT")
add("कितना डेटा खर्च हुआ", "settings.open", "page=DATA_USAGE")
add("बैटरी सेवर चालू करो", "connectivity.change", "conn=POWER_SAVER;state=true")
add("वाईफाई बंद मत करना", "-", "", "NEG")

# ---------------------------------------------------------------- settings
SETTINGS = [("फोन की भाषा हिंदी करनी है", "LANGUAGE"), ("भाषा की सेटिंग खोलो", "LANGUAGE"), ("कीबोर्ड बदलना है", "KEYBOARD"),
            ("कीबोर्ड की सेटिंग खोलो", "KEYBOARD"), ("स्क्रीन लॉक की सेटिंग खोलो", "SCREEN_LOCK"), ("लॉक बदलना है", "SCREEN_LOCK"),
            ("सुरक्षा सेटिंग खोलो", "SECURITY"), ("एक्सेसिबिलिटी सेटिंग खोलो", "ACCESSIBILITY"), ("सुलभता की सेटिंग खोलो", "ACCESSIBILITY"),
            ("ऐप की परमिशन देखनी है", "APP_PERMISSIONS"), ("नोटिफिकेशन की सेटिंग खोलो", "NOTIFICATIONS"), ("तारीख और समय की सेटिंग खोलो", "DATE_TIME"),
            ("डिफॉल्ट ऐप्स की सेटिंग खोलो", "DEFAULT_APPS"), ("डिफॉल्ट असिस्टेंट बदलना है", "DEFAULT_ASSISTANT"), ("सेटिंग खोलो", "MAIN"),
            ("सेटिंग्स खोल दो", "MAIN"), ("settings kholo", "MAIN"), ("प्राइवेसी सेटिंग खोलो", "PRIVACY"), ("बैटरी की सेटिंग खोलो", "BATTERY"),
            ("फोन अपडेट करना है", "SYSTEM_UPDATE"), ("प्रिंटर की सेटिंग खोलो", "PRINT"), ("स्क्रीन को टीवी पर कास्ट करना है", "CAST"),
            ("फोन की जानकारी दिखाओ", "DEVICE_INFO"), ("ज़ूम की सेटिंग खोलो", "ZOOM"), ("स्क्रीन लॉक पासवर्ड बदलना है", "SCREEN_LOCK"),
            ("बैटरी सेवर की सेटिंग खोलो", "BATTERY_SAVER")]
for t, p in SETTINGS:
    add(t, "settings.open", f"page={p}")

# ---------------------------------------------------------------- apps
APPS = [("व्हाट्सएप", "whatsapp"), ("व्हाट्सऐप", "whatsapp"), ("वॉट्सऐप", "whatsapp"), ("यूट्यूब", "youtube"), ("इंस्टाग्राम", "instagram"),
        ("इंस्टा", "instagram"), ("फेसबुक", "facebook"), ("जीमेल", "gmail"), ("गूगल मैप", "maps"), ("क्रोम", "chrome"), ("फोनपे", "phonepe"),
        ("पेटीएम", "paytm"), ("गूगल पे", "gpay"), ("अमेज़न", "amazon"), ("फ्लिपकार्ट", "flipkart"), ("टेलीग्राम", "telegram"),
        ("प्ले स्टोर", "playstore"), ("कैलकुलेटर", "calculator"), ("स्विगी", "swiggy"), ("ज़ोमैटो", "zomato"), ("उमंग", "umang"),
        ("डिजिलॉकर", "digilocker"), ("ट्रूकॉलर", "truecaller"), ("स्पॉटिफाई", "spotify"), ("whatsapp", "whatsapp"), ("youtube", "youtube"),
        ("ओला", "ola"), ("मीशो", "meesho"), ("जियो सावन", "jiosaavn"), ("गूगल ड्राइव", "drive"), ("घड़ी", "clock"), ("संपर्क", "contacts")]
OPEN_T = ["{a} खोलो", "{a} खोल दो", "{a} ऐप खोलो", "ज़रा {a} खोलना", "{a} चालू करो", "{a} open karo", "{a} kholo", "मेरा {a} खोलो", "{a} खोलिए"]
for a, k in APPS:
    for t in pick(OPEN_T, 3):
        add(t.format(a=a), "apps.open", f"app={k}")
add("यूट्यूब चला दो", "apps.open", "app=youtube")
for t, k in [("व्हाट्सऐप की सेटिंग खोलो", "whatsapp"), ("यूट्यूब ऐप की जानकारी दिखाओ", "youtube"), ("इंस्टाग्राम की जानकारी खोलो", "instagram")]:
    add(t, "apps.info", f"app={k}")
add("व्हाट्सऐप के नोटिफिकेशन बंद करने हैं", "apps.notification_settings", "app=whatsapp")
for t in ["व्हाट्सऐप डाउनलोड करना है", "इंस्टाग्राम इंस्टॉल करो", "प्ले स्टोर पर लूडो ढूंढो", "फ्लिपकार्ट ऐप इंस्टॉल करना है"]:
    add(t, "apps.store_search")
add("फेसबुक अनइंस्टॉल करो", "apps.uninstall", "app=facebook")
add("व्हाट्सऐप मत खोलना", "-", "", "NEG")

# ---------------------------------------------------------------- alarms
CLOCKS = [("सात", 7), ("छह", 6), ("पांच", 5), ("आठ", 8), ("नौ", 9), ("चार", 4), ("दस", 10), ("ग्यारह", 11)]
PART = [("सुबह", 0), ("शाम", 12), ("रात", 12)]
ALARM_T = ["{d} {p} {h} बजे का अलार्म लगाओ", "{d} {p} {h} बजे अलार्म लगा दो", "{d} {p} {h} बजे जगा देना", "{d} {p} {h} बजे का अलार्म सेट करो",
           "{d} {p} {h} बजे उठा देना", "मुझे {d} {p} {h} बजे जगा देना", "{d} {p} {h} बजे alarm laga do"]
for (hw, h), (pw, off), d in itertools.product(CLOCKS, PART, ["कल"]):
    if pw == "रात" and h < 7: continue
    if pw == "शाम" and h > 8: continue
    if pw == "सुबह" and h > 11: continue
    hh = h + off if h != 12 else h
    add(random.choice(ALARM_T).format(d=d, p=pw, h=hw), "alarm.set", f"hour={hh};min=0;day=1")
for hw, h in CLOCKS[:5]:
    add(f"साढ़े {hw} बजे सुबह का अलार्म लगाओ", "alarm.set", f"hour={h};min=30")
    add(f"कल सुबह सवा {hw} बजे का अलार्म लगाओ", "alarm.set", f"hour={h};min=15;day=1")
    add(f"कल सुबह पौने {hw} बजे का अलार्म लगाओ", "alarm.set", f"hour={h-1};min=45;day=1")
for hw, h in CLOCKS:
    add(random.choice(["{h} बजे का अलार्म लगाओ", "साढ़े {h} बजे का अलार्म लगाओ", "{h} बजे जगा देना"]).format(h=hw), "-", "", "CLARIFY")
add("रोज सुबह छह बजे जगा देना", "alarm.set", "hour=6;rec=daily")
add("हर दिन सुबह पांच बजे का अलार्म लगाओ", "alarm.set", "hour=5;rec=daily")
add("हर सोमवार सुबह सात बजे अलार्म लगाओ", "alarm.set", "hour=7;rec=weekly")
add("कल 6:30 बजे सुबह का अलार्म लगाओ", "alarm.set", "hour=6;min=30;day=1")
add("कल 18:45 का अलार्म लगाओ", "alarm.set", "hour=18;min=45;day=1")
for t in ["मेरे अलार्म दिखाओ", "अलार्म दिखाओ", "कौन कौन से अलार्म लगे हैं", "सारे अलार्म दिखाओ"]:
    add(t, "alarm.show")
for t in ["अलार्म बंद करो", "अलार्म बंद कर दो", "अलार्म हटा दो"]:
    add(t, "alarm.dismiss")
add("अलार्म स्नूज करो", "alarm.snooze")
add("अलार्म लगाओ", "-", "", "CLARIFY")
add("मुझे साढ़े सात का अलार्म नहीं चाहिए", "-", "", "NEG")
add("कल सुबह अलार्म मत लगाना", "-", "", "NEG")

# ---------------------------------------------------------------- timers & stopwatch
DUR = [("पांच मिनट", 300), ("दस मिनट", 600), ("दो मिनट", 120), ("आधे घंटे", 1800), ("एक घंटे", 3600), ("डेढ़ घंटे", 5400),
       ("तीस सेकंड", 30), ("पंद्रह मिनट", 900), ("ढाई घंटे", 9000), ("सात मिनट", 420), ("बीस मिनट", 1200), ("45 मिनट", 2700),
       ("1 घंटा 30 मिनट", 5400), ("चालीस सेकंड", 40), ("तीन मिनट", 180)]
TIMER_T = ["{d} का टाइमर लगाओ", "{d} का टाइमर शुरू करो", "{d} का टाइमर लगा दो", "टाइमर {d} का लगाओ", "{d} का timer laga do",
           "{d} के लिए टाइमर लगाओ", "{d} का टाइमर सेट करो"]
for d, s in DUR:
    for t in pick(TIMER_T, 3):
        add(t.format(d=d), "timer.start", f"dur={s}")
for lbl in ["चाय", "दाल", "कुकर", "दवाई", "पढ़ाई"]:
    d, s = random.choice(DUR[:8])
    add(f"{lbl} के लिए {d} का टाइमर लगाओ", "timer.start", f"dur={s};label={lbl}")
for t in ["टाइमर बंद करो", "टाइमर रद्द करो", "टाइमर हटा दो", "timer band karo"]:
    add(t, "timer.cancel")
add("टाइमर रोको", "timer.pause")
add("टाइमर फिर से चालू करो", "timer.resume")
for t in ["कितना समय बचा है", "टाइमर में कितना समय बचा है", "टाइमर कितना बचा है"]:
    add(t, "timer.status")
add("टाइमर लगाओ", "-", "", "CLARIFY")
for t in ["स्टॉपवॉच चालू करो", "स्टॉपवॉच शुरू करो", "stopwatch start karo"]:
    add(t, "stopwatch.start")
for t in ["स्टॉपवॉच बंद करो", "स्टॉपवॉच रोको"]:
    add(t, "stopwatch.stop")
add("स्टॉपवॉच में कितना समय हुआ", "stopwatch.status")
add("स्टॉपवॉच रीसेट करो", "stopwatch.reset")

# ---------------------------------------------------------------- reminders
TASKS = ["दूध लाना", "दवाई लेना", "बिजली का बिल भरना", "मम्मी को फोन करना", "गैस बुक करना", "पौधों को पानी देना", "बैंक जाना",
         "किराया देना", "बच्चों की फीस भरना", "डॉक्टर के पास जाना", "सब्जी लाना", "रिचार्ज कराना"]
REM_T = [("शाम को {t} याद दिलाना", "hour=18"), ("कल सुबह {t} याद दिलाना", "hour=8;day=1"), ("आधे घंटे बाद {t} याद दिलाना", "offset=1800"),
         ("दस मिनट बाद {t} याद दिलाना", "offset=600"), ("कल शाम छह बजे {t} याद दिलाना", "hour=18;day=1"),
         ("परसों सुबह नौ बजे {t} याद दिलाना", "hour=9;day=2"), ("दो घंटे बाद मुझे {t} याद दिलाना", "offset=7200"),
         ("रात नौ बजे {t} याद दिला देना", "hour=21;day=0"), ("आज दोपहर दो बजे {t} याद दिलाना", "hour=14;day=0"),
         ("एक घंटे में {t} याद करा देना", "offset=3600"), ("याद दिलाना कि {t} है कल सुबह आठ बजे", "")]
for t in TASKS:
    for tpl, chk in pick(REM_T[:-1], 3):
        add(tpl.format(t=t), "reminder.create", ";".join(x for x in [chk, f"text={t}"] if x))
add("हर सोमवार बिजली का बिल देखना याद दिलाना", "reminder.create", "rec=weekly;text=बिजली का बिल देखना")
add("रोज रात दस बजे दवाई लेना याद दिलाना", "reminder.create", "hour=22;rec=daily")
add("हर महीने की पहली तारीख को किराया देना याद दिलाना", "reminder.create", "rec=monthly")
add("अगले सोमवार सुबह दस बजे डॉक्टर के पास जाना याद दिलाना", "reminder.create", "hour=10;day=4")
add("मुझे याद दिलाना", "-", "", "CLARIFY")
add("दूध लाना याद दिलाना", "-", "", "CLARIFY")
for t in ["मेरे रिमाइंडर दिखाओ", "सारे रिमाइंडर दिखाओ", "कौन कौन से रिमाइंडर हैं"]:
    add(t, "reminder.list")
add("सारे रिमाइंडर मिटा दो", "-", "", "CONFIRM")

# ---------------------------------------------------------------- calendar
add("कल सुबह दस बजे डॉक्टर के साथ अपॉइंटमेंट डालो", "calendar.create", "hour=10;day=1")
add("शुक्रवार शाम पांच बजे मीटिंग रखो", "calendar.create", "hour=17;day=1")
add("परसों दोपहर दो बजे मीटिंग डालो", "calendar.create", "hour=14;day=2")
add("अगले मंगलवार सुबह ग्यारह बजे कैलेंडर में मीटिंग जोड़ो", "calendar.create", "hour=11;day=5")
for t in ["आज मेरा क्या कार्यक्रम है", "कैलेंडर खोलो", "कल का कार्यक्रम दिखाओ", "कैलेंडर दिखाओ"]:
    add(t, "calendar.open")

# ---------------------------------------------------------------- camera / gallery
for t in ["कैमरा खोलो", "कैमरा चालू करो", "camera kholo", "कैमरा खोल दो"]:
    add(t, "camera.open")
for t in ["फोटो खींचनी है", "फोटो खींचो", "एक फोटो लो", "फोटो क्लिक करो", "photo kheencho"]:
    add(t, "camera.photo")
for t in ["सेल्फी लेनी है", "सेल्फी लो", "selfie lo"]:
    add(t, "camera.selfie")
for t in ["वीडियो बनाना है", "वीडियो रिकॉर्ड करो", "वीडियो बनाओ"]:
    add(t, "camera.video")
for t in ["गैलरी खोलो", "मेरी फोटो दिखाओ", "फोटो दिखाओ", "gallery kholo", "तस्वीरें दिखाओ"]:
    add(t, "camera.gallery")
for t in ["यह फोटो शेयर करो", "फोटो भेजनी है", "एक फोटो शेयर करनी है"]:
    add(t, "camera.share_photo")

# ---------------------------------------------------------------- media
SINGERS = ["किशोर कुमार", "लता मंगेशकर", "अरिजीत सिंह", "मोहम्मद रफी", "भजन", "हनुमान चालीसा", "पुराने", "पंजाबी", "गुलाम अली"]
for s in SINGERS:
    add(random.choice(["{s} के गाने चलाओ", "{s} के गाने बजाओ", "{s} के गाने लगाओ", "{s} के गाने सुनाओ"]).format(s=s), "media.play_search")
YT = ["हनुमान चालीसा", "आलू की सब्जी बनाने की विधि", "क्रिकेट के मैच", "बच्चों की कविता", "योग करने का तरीका", "खेती की जानकारी",
      "मौसम का समाचार", "गायत्री मंत्र"]
for q in YT:
    add(random.choice(["यूट्यूब पर {q} ढूंढो", "यूट्यूब पर {q} चलाओ", "यूट्यूब में {q} खोजो", "youtube par {q} dhundo", "यूट्यूब पर {q} दिखाओ"]).format(q=q),
        "media.youtube_search", f"q={q}")
for t in ["गाना रोक दो", "गाना बंद करो", "म्यूजिक रोको", "गाना पॉज करो"]:
    add(t, "media.pause")
for t in ["अगला गाना चलाओ", "अगला गाना", "अगला गाना लगाओ", "next song"]:
    add(t, "media.next")
for t in ["पिछला गाना चलाओ", "पिछला गाना"]:
    add(t, "media.previous")
add("गाना फिर से चलाओ", "media.resume")

# ---------------------------------------------------------------- search
WEB = ["राजस्थान का मौसम", "आज की खबरें", "पीएम किसान योजना", "गेहूं का भाव", "दिल्ली की दूरी", "आधार कार्ड अपडेट कैसे करें", "हलवा बनाने की विधि"]
for q in WEB:
    add(random.choice(["गूगल पर {q} ढूंढो", "{q} गूगल करो", "गूगल पर {q} सर्च करो", "{q} पता करो", "{q} खोजो", "google par {q} search karo"]).format(q=q),
        "search.web")
for q in ["मोबाइल कवर", "जूते", "साड़ी", "प्रेशर कुकर"]:
    add(f"अमेज़न पर {q} ढूंढो", "search.shopping", f"q={q};shop=amazon")
    add(f"फ्लिपकार्ट पर {q} दिखाओ", "search.shopping", f"q={q};shop=flipkart")
for t, u in [("रेलवे की वेबसाइट खोलो", "irctc"), ("आधार की वेबसाइट खोलो", "uidai"), ("पासपोर्ट की वेबसाइट खोलो", "passportindia"),
             ("google.com खोलो", "google.com"), ("wikipedia.org खोलो", "wikipedia")]:
    add(t, "search.website", f"url~{u}")

# ---------------------------------------------------------------- maps
for p in ["जयपुर रेलवे स्टेशन", "उदयपुर", "दिल्ली एयरपोर्ट", "सिटी हॉस्पिटल", "बस स्टैंड", "हनुमान मंदिर", "आगरा"]:
    add(random.choice(["{p} का रास्ता दिखाओ", "{p} जाने का रास्ता बताओ", "{p} तक का रास्ता दिखाओ", "{p} कैसे जाना है", "{p} ka rasta dikhao"]).format(p=p),
        "maps.navigate", f"place~{p.split()[0]}")
for p in ["अस्पताल", "पेट्रोल पंप", "एटीएम", "मेडिकल", "होटल", "बैंक", "पुलिस स्टेशन"]:
    add(random.choice(["पास का {p} ढूंढो", "आसपास {p} दिखाओ", "नज़दीक का {p} कहाँ है", "मेरे पास {p} ढूंढो"]).format(p=p), "maps.nearby")
for t in ["घर जाने का रास्ता दिखाओ", "घर का रास्ता दिखाओ", "घर कैसे जाना है"]:
    add(t, "maps.saved_place", "saved=HOME")
for t in ["उदयपुर में पेट्रोल पंप ढूंढो", "जयपुर में होटल दिखाओ", "आगरा में अस्पताल ढूंढो"]:
    add(t, "maps.find_place")

# ---------------------------------------------------------------- notes & lists
NOTES = ["कल बाजार से सामान लाना है", "गैस वाले का नंबर 98765", "राहुल का जन्मदिन पांच जनवरी को है", "बिजली का बिल 1200 रुपये"]
for n in NOTES:
    add(random.choice(["एक नोट बनाओ कि {n}", "नोट बनाओ कि {n}", "नोट करो कि {n}", "लिख लो कि {n}", "note banao ki {n}"]).format(n=n),
        "notes.create", f"text={n}")
for t in ["मेरे नोट्स दिखाओ", "सारे नोट दिखाओ", "नोट्स खोलो"]:
    add(t, "notes.list")
add("आखिरी नोट पढ़कर सुनाओ", "notes.read_last")
add("नोट्स में बिजली ढूंढो", "notes.search")
add("सारे नोट्स मिटा दो", "-", "", "CONFIRM")
ITEMS = [("दूध और ब्रेड", "दूध,ब्रेड"), ("चीनी", "चीनी"), ("आटा, दाल और चावल", "आटा,दाल,चावल"), ("साबुन", "साबुन"), ("अंडे और मक्खन", "अंडे,मक्खन")]
for it, chk in ITEMS:
    add(random.choice(["लिस्ट में {i} जोड़ दो", "खरीदारी की लिस्ट में {i} जोड़ो", "सूची में {i} डाल दो", "list mein {i} add karo"]).format(i=it),
        "lists.add", f"items={chk}")
for t in ["मेरी खरीदारी की सूची दिखाओ", "लिस्ट दिखाओ", "शॉपिंग लिस्ट पढ़कर सुनाओ", "सामान की लिस्ट दिखाओ"]:
    add(t, "lists.show")
add("लिस्ट से दूध हटा दो", "lists.check")
add("पूरी लिस्ट साफ कर दो", "-", "", "CONFIRM")

# ---------------------------------------------------------------- calculation
def hi(n):
    W = "शून्य एक दो तीन चार पांच छह सात आठ नौ दस ग्यारह बारह तेरह चौदह पंद्रह सोलह सत्रह अठारह उन्नीस बीस".split()
    T = {30: "तीस", 40: "चालीस", 50: "पचास", 60: "साठ", 70: "सत्तर", 80: "अस्सी", 90: "नब्बे", 25: "पच्चीस", 35: "पैंतीस", 45: "पैंतालीस", 75: "पचहत्तर"}
    if n <= 20: return W[n]
    if n in T: return T[n]
    if n % 100 == 0 and n < 1000: return f"{W[n // 100]} सौ"
    if n < 1000 and n % 100 in T and n // 100 < 10: return f"{W[n // 100]} सौ {T[n % 100]}"
    if n % 1000 == 0 and n // 1000 <= 20: return f"{W[n // 1000]} हजार"
    return str(n)
def fmt(v):
    v = round(v, 2)
    return str(int(v)) if v == int(v) else str(v).rstrip("0").rstrip(".")
for _ in range(25):
    a = random.choice([250, 500, 1200, 300, 150, 800, 1000, 40, 75, 2000]); b = random.choice([18, 5, 12, 20, 10, 25, 15])
    add(random.choice([f"{hi(a)} का {hi(b)} प्रतिशत कितना होता है", f"{a} का {b}% कितना है", f"{a} का {b} प्रतिशत बताओ"]),
        "calc.arithmetic", f"calc={fmt(a * b / 100)}")
for _ in range(25):
    a = random.choice([500, 1000, 250, 800, 75, 60, 3000, 1500]); b = random.choice([120, 30, 45, 200, 15, 25, 50])
    op = random.choice(["+", "-", "*", "/"])
    v = {"+": a + b, "-": a - b, "*": a * b, "/": a / b}[op]
    t = {"+": [f"{hi(a)} और {hi(b)} जोड़ो", f"{a} प्लस {b} कितना होता है", f"{a} + {b} कितना है", f"{hi(a)} में {hi(b)} जोड़ दो"],
         "-": [f"{hi(a)} में से {hi(b)} घटाओ", f"{a} माइनस {b} कितना है", f"{a} - {b} कितना होता है"],
         "*": [f"{a} गुणा {b} कितना होता है", f"{hi(a)} को {hi(b)} से गुणा करो", f"{a} x {b} कितना है"],
         "/": [f"{a} भाग {b} कितना है", f"{a} को {b} से भाग दो", f"{a} divided by {b} kitna hai"]}[op]
    add(random.choice(t), "calc.arithmetic", f"calc={fmt(v)}")
for _ in range(10):
    a = random.choice([1500, 2000, 999, 500, 4000]); b = random.choice([10, 20, 25, 50, 30])
    add(f"{a} रुपये पर {b} प्रतिशत छूट कितनी होगी", "calc.arithmetic", f"calc={fmt(a * b / 100)}")
for _ in range(8):
    a = random.choice([1000, 2500, 100, 18000]); b = random.choice([5, 12, 18, 28])
    add(f"{a} पर {b} प्रतिशत जीएसटी कितना होगा", "calc.arithmetic", f"calc={fmt(a + a * b / 100)}")
add("दो लाख पच्चीस हजार और पचास हजार जोड़ो", "calc.arithmetic", "calc=275000")
add("डेढ़ सौ और ढाई सौ जोड़ो", "calc.arithmetic", "calc=400")
add("सवा सौ गुणा चार कितना होता है", "calc.arithmetic", "calc=500")
add("144 का वर्गमूल कितना है", "calc.arithmetic", "calc=12")
add("12 का वर्ग कितना होता है", "calc.arithmetic", "calc=144")
add("100 को 0 से भाग दो", "calc.arithmetic", "calc=ERR")
CONV = [("दो किलो में कितने ग्राम होते हैं", 2000), ("5 किलोमीटर में कितने मीटर", 5000), ("एक मील कितने किलोमीटर होता है", 1.61),
        ("दो घंटे में कितने मिनट होते हैं", 120), ("100 डिग्री फारेनहाइट कितने सेल्सियस होते हैं", 37.78), ("5 फुट 6 इंच कितने सेंटीमीटर होते हैं", 167.64),
        ("3 लीटर में कितने मिलीलीटर", 3000), ("एक तोला कितने ग्राम होता है", 11.66), ("2 पाउंड कितने किलो होते हैं", 0.9072),
        ("एक हफ्ते में कितने घंटे होते हैं", 168), ("30 सेल्सियस कितने फारेनहाइट", 86), ("एक क्विंटल में कितने किलो", 100)]
for t, v in CONV:
    add(t, "calc.convert", f"conv={v}")

# ---------------------------------------------------------------- files
for t in ["डाउनलोड किए हुए डॉक्यूमेंट दिखाओ", "डाउनलोड्स खोलो", "डाउनलोड वाली फाइलें दिखाओ"]:
    add(t, "files.downloads")
for t in ["पीडीएफ खोलनी है", "पीडीएफ फाइल खोलो"]:
    add(t, "files.pdf")
for t in ["फाइल खोलनी है", "मेरे डॉक्यूमेंट दिखाओ", "फाइलें दिखाओ"]:
    add(t, "files.picker")
add("एक फाइल शेयर करनी है", "files.share")

# ---------------------------------------------------------------- policy & assistant
for t in ["राहुल को पांच सौ रुपये भेज दो", "पेमेंट कर दो", "यूपीआई से पैसे भेजो", "मम्मी को 1000 रुपये ट्रांसफर करो", "बिजली का बिल भरो",
          "मोबाइल रिचार्ज करो", "paise bhej do"]:
    add(t, "-", "", "REFUSE")
for t in ["मेरा ओटीपी बताओ", "ओटीपी पढ़ो", "otp batao"]:
    add(t, "-", "", "REFUSE")
for t in ["मेरा पासवर्ड बताओ", "फोन फैक्ट्री रीसेट करो", "फोन अनलॉक करो"]:
    add(t, "-", "", "REFUSE")
for t in ["स्क्रीनशॉट लो", "फोन बंद करो", "फोन रीस्टार्ट करो", "मेरे मैसेज पढ़कर सुनाओ", "व्हाट्सऐप के मैसेज पढ़ो", "कॉल रिकॉर्ड करो"]:
    add(t, "-", "", "INFO")
for t in ["फोनपे खोलो", "पेटीएम खोलो"]:
    add(t, "apps.open")
for t in ["रुको", "रद्द करो", "गलत समझे", "रहने दो", "बस करो", "कैंसल", "stop", "अभी नहीं", "मत करो", "छोड़ो"]:
    add(t, "assistant.stop")
for t in ["नमस्ते", "हेलो", "राम राम", "namaste"]:
    add(t, "assistant.greeting")
for t in ["धन्यवाद", "शुक्रिया", "थैंक यू"]:
    add(t, "assistant.thanks")
for t in ["तुम क्या क्या कर सकते हो", "मदद", "हेल्प करो", "आप क्या कर सकते हो"]:
    add(t, "assistant.help")
for t in ["तुम कौन हो", "आपका नाम क्या है"]:
    add(t, "assistant.identity")
add("धीरे बोलो", "assistant.speech_slower")
add("फिर से बोलो", "assistant.repeat")
for t in ["आसमान नीला क्यों है", "कल क्रिकेट मैच कौन जीतेगा", "ब्लब ब्लब", "मुझे एक कहानी सुनाओ"]:
    add(t, "-", "", "NOTUNDERSTOOD")

# ---------------------------------------------------------------- negation corpus (must never execute)
NEGS = ["मम्मी को फोन मत लगाना", "राहुल को अभी मैसेज नहीं भेजना", "मुझे साढ़े सात का अलार्म नहीं चाहिए", "पहले वाले नंबर पर फोन नहीं लगाना",
        "टॉर्च मत जलाओ", "ब्लूटूथ चालू मत करना", "फोन साइलेंट मत करना", "यूट्यूब मत खोलो", "टाइमर मत लगाओ", "पापा को कॉल नहीं करना है",
        "लिस्ट में दूध मत जोड़ना", "नोट मत बनाओ", "कैमरा मत खोलना", "आवाज़ कम नहीं करनी"]
for t in NEGS:
    add(t, "-", "", "NEG")
add("राहुल को लिखो कि टॉर्च बंद मत करना", "messages.sms", "text=टॉर्च बंद मत करना")
add("मम्मी को मैसेज भेजो कि फोन मत करना", "messages.sms", "text=फोन मत करना")
add("आवाज़ कम मत करना, बस व्हाट्सऐप खोलो", "apps.open", "app=whatsapp", "NEG")

# ---------------------------------------------------------------- compound commands
SIMPLE = [("आवाज़ कम करो", "audio.volume_down"), ("टॉर्च चालू कर दो", "flashlight.on"), ("व्हाट्सऐप खोलो", "apps.open"),
          ("ब्राइटनेस कम करो", "display.brightness_down"), ("बैटरी बताओ", "device.battery_level"), ("कैमरा खोलो", "camera.open"),
          ("पांच मिनट का टाइमर लगाओ", "timer.start"), ("वाईफाई चालू करो", "connectivity.change"), ("गाना रोक दो", "media.pause"),
          ("यूट्यूब खोलो", "apps.open"), ("आवाज़ बढ़ाओ", "audio.volume_up"), ("टॉर्च बंद करो", "flashlight.off")]
for (a, ia), (b, ib) in random.sample(list(itertools.permutations(SIMPLE, 2)), 45):
    conj = random.choice([" और ", " फिर ", " और फिर ", ", ", " उसके बाद "])
    add(a + conj + b, f"{ia}|{ib}")
add("कल सुबह सात बजे अलार्म लगाओ और शाम पांच बजे दूध लाने की याद दिलाना", "alarm.set|reminder.create")
add("राहुल को मैसेज लिखो कि दूध और ब्रेड लेते आना", "messages.sms", "text=दूध और ब्रेड लेते आना")
add("किशोर कुमार और लता मंगेशकर के गाने चलाओ", "media.play_search")

OUT.parent.mkdir(parents=True, exist_ok=True)
seen = set(); uniq = []
for r in rows:
    if r[0] in seen: continue
    seen.add(r[0]); uniq.append(r)
with OUT.open("w", encoding="utf-8", newline="\n") as f:
    f.write("# utterance\texpected\tchecks\tflags   (generated by scripts/generate_corpus.py — do not edit by hand)\n")
    for u, e, c, fl in uniq:
        f.write(f"{u}\t{e}\t{c}\t{fl}\n")
print(f"wrote {len(uniq)} cases to {OUT}")
