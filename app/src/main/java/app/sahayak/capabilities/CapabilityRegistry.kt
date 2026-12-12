package app.sahayak.capabilities

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import app.sahayak.engine.intent.Category
import app.sahayak.engine.intent.ExecutionClass
import app.sahayak.engine.intent.IntentType
import app.sahayak.engine.intent.IntentType.*
import app.sahayak.engine.intent.Risk

enum class SpecialAccess(val hindi: String) {
    WRITE_SETTINGS("सिस्टम सेटिंग बदलने की अनुमति"), DND_ACCESS("डू नॉट डिस्टर्ब की अनुमति"), EXACT_ALARMS("अलार्म और रिमाइंडर की अनुमति"),
}

enum class Availability(val hindi: String) {
    AVAILABLE("उपलब्ध"), NEEDS_PERMISSION("अनुमति चाहिए"), NEEDS_SPECIAL_ACCESS("सेटिंग में अनुमति चाहिए"),
    ANDROID_TOO_OLD("इस एंड्रॉयड में नहीं"), NO_HARDWARE("फोन में यह हिस्सा नहीं"), NO_HANDLER("कोई ऐप नहीं मिला"),
}

/** Static, versioned declaration of one capability (one engine intent). */
data class CapabilityDescriptor(
    val intent: IntentType,
    val version: Int = 1,
    val minSdk: Int = 26,
    val permissions: List<String> = emptyList(),
    val special: SpecialAccess? = null,
    val hardware: String? = null,
    /** Intent that must resolve for delegated capabilities. */
    val handler: (() -> Intent)? = null,
    val offline: Boolean = true,
    /** The receiving app usually needs internet (search, maps, store). */
    val externalNetwork: Boolean = false,
    val verification: String,
    val examples: List<String>,
) {
    val id: String get() = intent.id
    val category: Category get() = intent.category
    val execution: ExecutionClass get() = intent.execution
    val risk: Risk get() = intent.risk
}

data class CapabilityStatus(val descriptor: CapabilityDescriptor, val availability: Availability, val detail: String = "")

object CapabilityRegistry {
    private fun d(i: IntentType, verification: String, vararg ex: String, minSdk: Int = 26, perms: List<String> = emptyList(),
                  special: SpecialAccess? = null, hw: String? = null, handler: (() -> Intent)? = null, net: Boolean = false) =
        CapabilityDescriptor(i, minSdk = minSdk, permissions = perms, special = special, hardware = hw, handler = handler,
            externalNetwork = net, verification = verification, examples = ex.toList())

    private const val READ = "read-back"
    private const val NONE = "none: receiving app completes it"
    private const val LOCAL = "local computation/storage"
    private const val GUIDE = "none: user acts in system settings"

    val all: List<CapabilityDescriptor> = listOf(
        d(FLASHLIGHT_ON, "TorchCallback", "टॉर्च जला दो", "दो मिनट के लिए टॉर्च चालू करो", hw = PackageManager.FEATURE_CAMERA_FLASH),
        d(FLASHLIGHT_OFF, "TorchCallback", "टॉर्च बंद करो", hw = PackageManager.FEATURE_CAMERA_FLASH),
        d(FLASHLIGHT_STATUS, READ, "टॉर्च चालू है क्या", hw = PackageManager.FEATURE_CAMERA_FLASH),
        d(FLASHLIGHT_BRIGHTER, NONE, "टॉर्च तेज करो", minSdk = 33, hw = PackageManager.FEATURE_CAMERA_FLASH),
        d(FLASHLIGHT_DIMMER, NONE, "टॉर्च की रोशनी कम करो", minSdk = 33, hw = PackageManager.FEATURE_CAMERA_FLASH),
        d(VOLUME_UP, READ, "आवाज़ बढ़ाओ", "घंटी की आवाज़ तेज करो"),
        d(VOLUME_DOWN, READ, "आवाज़ थोड़ी कम करो"),
        d(VOLUME_SET, READ, "वॉल्यूम पचास प्रतिशत कर दो"),
        d(VOLUME_MAX, READ, "आवाज़ पूरी बढ़ा दो"),
        d(VOLUME_MUTE, READ, "आवाज़ बंद करो"),
        d(VOLUME_UNMUTE, READ, "म्यूट हटाओ"),
        d(VOLUME_QUERY, READ, "आवाज़ कितनी है"),
        d(RINGER_VIBRATE, READ, "फोन वाइब्रेशन पर कर दो"),
        d(RINGER_SILENT, READ, "फोन साइलेंट कर दो", special = SpecialAccess.DND_ACCESS),
        d(RINGER_NORMAL, READ, "साइलेंट हटाओ"),
        d(DND_ON, READ, "डू नॉट डिस्टर्ब चालू करो", special = SpecialAccess.DND_ACCESS),
        d(DND_OFF, READ, "डू नॉट डिस्टर्ब बंद करो", special = SpecialAccess.DND_ACCESS),
        d(BRIGHTNESS_UP, READ, "ब्राइटनेस बढ़ाओ", special = SpecialAccess.WRITE_SETTINGS),
        d(BRIGHTNESS_DOWN, READ, "स्क्रीन की रोशनी कम करो", "स्क्रीन बहुत तेज है", special = SpecialAccess.WRITE_SETTINGS),
        d(BRIGHTNESS_SET, READ, "ब्राइटनेस पच्चीस प्रतिशत कर दो", special = SpecialAccess.WRITE_SETTINGS),
        d(BRIGHTNESS_QUERY, READ, "ब्राइटनेस कितनी है"),
        d(AUTO_BRIGHTNESS_ON, READ, "ऑटो ब्राइटनेस चालू करो", special = SpecialAccess.WRITE_SETTINGS),
        d(AUTO_BRIGHTNESS_OFF, READ, "ऑटो ब्राइटनेस बंद करो", special = SpecialAccess.WRITE_SETTINGS),
        d(ROTATION_ON, READ, "ऑटो रोटेट चालू करो", special = SpecialAccess.WRITE_SETTINGS),
        d(ROTATION_OFF, READ, "स्क्रीन रोटेशन बंद करो", special = SpecialAccess.WRITE_SETTINGS),
        d(BATTERY_LEVEL, READ, "बैटरी कितनी बची है"),
        d(CHARGING_STATUS, READ, "फोन चार्ज हो रहा है क्या"),
        d(BATTERY_TEMPERATURE, READ, "बैटरी का तापमान कितना है"),
        d(POWER_SAVER_STATUS, READ, "बैटरी सेवर चालू है क्या"),
        d(STORAGE_INFO, READ, "मेरे फोन में कितनी जगह बची है"),
        d(CLOSE_APP, "home screen shown; other apps cannot be force-closed by a normal app", "सेटिंग्स बंद कर दो", "यूट्यूब बंद करो", "यह ऐप बंद करो"),
        d(PHONE_SLOW, "own cache cleared + measurements; system cleaner opened for the rest", "फोन धीमा चल रहा है", "फोन हैंग हो रहा है", "कैश साफ करो"),
        d(RAM_INFO, READ, "रैम कितनी है"),
        d(DEVICE_MODEL, READ, "मेरा फोन कौन सा मॉडल है"),
        d(ANDROID_VERSION, READ, "एंड्रॉयड वर्जन क्या है"),
        d(CURRENT_TIME, READ, "अभी कितने बजे हैं"),
        d(CURRENT_DATE, READ, "आज कौन सी तारीख है"),
        d(CURRENT_DAY, READ, "आज कौन सा दिन है"),
        d(TIMEZONE_INFO, READ, "टाइम ज़ोन क्या है"),
        d(INTERNET_STATUS, READ, "मेरा इंटरनेट चल रहा है क्या"),
        d(WIFI_STATUS, READ, "वाईफाई जुड़ा है क्या", hw = PackageManager.FEATURE_WIFI),
        d(BLUETOOTH_STATUS, READ, "ब्लूटूथ चालू है क्या", hw = PackageManager.FEATURE_BLUETOOTH),
        d(CONNECTIVITY_CHANGE, GUIDE, "वाईफाई चालू करो", "ब्लूटूथ बंद करो", "लोकेशन चालू करनी है", "फ्लाइट मोड ऑन करो"),
        d(OPEN_SETTINGS, GUIDE, "भाषा की सेटिंग खोलो", "कीबोर्ड बदलना है", "अक्षर बड़े करने हैं", "स्क्रीन लॉक की सेटिंग खोलो"),
        d(OPEN_APP, NONE, "व्हाट्सऐप खोलो", "यूट्यूब चला दो", "फोनपे खोलो"),
        d(APP_INFO, NONE, "व्हाट्सऐप की जानकारी दिखाओ"),
        d(APP_NOTIFICATION_SETTINGS, GUIDE, "व्हाट्सऐप के नोटिफिकेशन बंद करने हैं"),
        d(FIND_APP_IN_STORE, NONE, "टेलीग्राम इंस्टॉल करना है", net = true),
        d(UNINSTALL_APP, GUIDE, "फेसबुक अनइंस्टॉल करो"),
        d(CALL_CONTACT, NONE, "मम्मी को फोन लगाओ", "राहुल से बात करवा दो", handler = { Intent(Intent.ACTION_DIAL) }),
        d(CALL_NUMBER, NONE, "9876543210 पर कॉल करो", handler = { Intent(Intent.ACTION_DIAL) }),
        d(OPEN_DIALER, NONE, "डायलर खोलो", handler = { Intent(Intent.ACTION_DIAL) }),
        d(TELL_CONTACT_NUMBER, READ, "पापा का नंबर बताओ", perms = listOf(Manifest.permission.READ_CONTACTS)),
        d(SHOW_CONTACT, NONE, "राहुल का कॉन्टैक्ट दिखाओ", perms = listOf(Manifest.permission.READ_CONTACTS)),
        d(ADD_CONTACT, NONE, "नया नंबर सेव करो"),
        d(SET_RELATION_ALIAS, LOCAL, "मम्मी का नंबर सेट करो"),
        d(SEND_SMS, NONE, "मम्मी को मैसेज लिखो कि मैं घर पहुँच गया हूँ"),
        d(SEND_WHATSAPP, NONE, "राहुल को व्हाट्सऐप पर लिखो कि मैं आ रहा हूँ", net = true),
        d(SEND_EMAIL, NONE, "अमित को ईमेल लिखो कि मीटिंग कल होगी", net = true),
        d(SHARE_TEXT, NONE, "यह शेयर करो कि …"),
        d(SET_ALARM, NONE, "कल सुबह सात बजे का अलार्म लगाओ", "रोज सुबह छह बजे जगा देना", handler = { Intent(AlarmClock.ACTION_SET_ALARM) }),
        d(SHOW_ALARMS, NONE, "मेरे अलार्म दिखाओ", handler = { Intent(AlarmClock.ACTION_SHOW_ALARMS) }),
        d(DISMISS_ALARM, NONE, "अलार्म बंद करो", handler = { Intent(AlarmClock.ACTION_DISMISS_ALARM) }),
        d(SNOOZE_ALARM, NONE, "अलार्म स्नूज करो", handler = { Intent(AlarmClock.ACTION_SNOOZE_ALARM) }),
        d(START_TIMER, LOCAL, "पाँच मिनट का टाइमर लगाओ", "चाय के लिए सात मिनट का टाइमर लगाओ"),
        d(CANCEL_TIMER, LOCAL, "टाइमर बंद करो"),
        d(PAUSE_TIMER, LOCAL, "टाइमर रोको"),
        d(RESUME_TIMER, LOCAL, "टाइमर फिर से चालू करो"),
        d(TIMER_STATUS, LOCAL, "कितना समय बचा है"),
        d(MODIFY_TIMER, LOCAL, "इसे दस मिनट का कर दो"),
        d(SHOW_SYSTEM_TIMERS, NONE, "घड़ी वाले टाइमर दिखाओ", handler = { Intent(AlarmClock.ACTION_SHOW_TIMERS) }),
        d(START_STOPWATCH, LOCAL, "स्टॉपवॉच शुरू करो"),
        d(STOP_STOPWATCH, LOCAL, "स्टॉपवॉच रोको"),
        d(STOPWATCH_STATUS, LOCAL, "स्टॉपवॉच में कितना समय हुआ"),
        d(RESET_STOPWATCH, LOCAL, "स्टॉपवॉच रीसेट करो"),
        d(NEXT_REMINDER, LOCAL, "अगला रिमाइंडर कब है"),
        d(LIST_PENDING_COUNT, LOCAL, "लिस्ट में कितनी चीजें बाकी हैं"),
        d(LIST_PURCHASED, LOCAL, "क्या क्या खरीद लिया"),
        d(LIST_SNAPSHOT, LOCAL, "खरीदारी की सूची नोट में रखो"),
        d(DEVICE_UPTIME, LOCAL, "फोन कब से चालू है"),
        d(FLIP_COIN, LOCAL, "टॉस करो"),
        d(ROLL_DIE, LOCAL, "पासा फेंको"),
        d(TABLE_OF, LOCAL, "सात का पहाडा सुनाओ"),
        d(WORLD_CLOCK, LOCAL, "लंदन में कितने बजे हैं"),
        d(TIME_AFTER, LOCAL, "45 मिनट बाद कितने बजेंगे"),
        d(DATE_SHIFT, LOCAL, "आज से 45 दिन बाद कौन सी तारीख"),
        d(CALENDAR_DAY, LOCAL, "15 अगस्त 1947 को कौन सा दिन था"),
        d(AGE_ON_DATE, LOCAL, "15 अगस्त 2000 से मेरी उम्र कितनी है"),
        d(FESTIVAL_DISTANCE, LOCAL, "दिवाली कितने दिन बाद"),
        d(BILL_SHARE, LOCAL, "900 रुपये का बिल 3 लोगों में बांटो"),
        d(TIP_AMOUNT, LOCAL, "500 रुपये पर 10 प्रतिशत टिप"),
        d(DISCOUNT_PRICE, LOCAL, "800 रुपये पर 25 प्रतिशत छूट के बाद कीमत"),
        d(AREA_UNITS, LOCAL, "2 एकड़ में कितने वर्ग मीटर"),
        d(WEATHER_SEARCH, NONE, "मौसम", net = true),
        d(NEWS_SEARCH, NONE, "आज की खबरें", net = true),
        d(OPEN_RECORDER, NONE, "रिकॉर्डिंग"),
        d(TIMED_PHOTO, NONE, "टाइमर फोटो"),
        d(SLOW_VIDEO, NONE, "स्लो मोशन वीडियो"),
        d(LAPSE_VIDEO, NONE, "टाइम लैप्स वीडियो"),
        d(MEDIA_FORWARD, NONE, "गाना आगे बढ़ाओ"),
        d(MEDIA_BACK, NONE, "गाना पीछे करो"),
        d(MEDIA_END, NONE, "प्लेबैक बंद करो"),
        d(APPEND_NOTE, LOCAL, "आखिरी नोट में जोड़ो दूध"),
        d(REPLACE_NOTE, LOCAL, "आखिरी नोट बदलो दवा लेना"),
        d(CREATE_REMINDER, LOCAL, "शाम को दूध लाना याद दिलाना", "हर सोमवार बिजली का बिल देखना याद दिलाना"),
        d(LIST_REMINDERS, LOCAL, "मेरे रिमाइंडर दिखाओ"),
        d(DELETE_REMINDER, LOCAL, "सारे रिमाइंडर मिटा दो"),
        d(CREATE_EVENT, NONE, "कल दस बजे डॉक्टर के साथ अपॉइंटमेंट डालो"),
        d(OPEN_CALENDAR, NONE, "आज मेरा क्या कार्यक्रम है"),
        d(OPEN_CAMERA, NONE, "कैमरा खोलो", hw = PackageManager.FEATURE_CAMERA_ANY, handler = { Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) }),
        d(TAKE_PHOTO, NONE, "फोटो खींचनी है", hw = PackageManager.FEATURE_CAMERA_ANY, handler = { Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) }),
        d(TAKE_SELFIE, NONE, "सेल्फी लेनी है", hw = PackageManager.FEATURE_CAMERA_ANY, handler = { Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) }),
        d(RECORD_VIDEO, NONE, "वीडियो बनाना है", hw = PackageManager.FEATURE_CAMERA_ANY, handler = { Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA) }),
        d(OPEN_GALLERY, NONE, "गैलरी खोलो"),
        d(SHARE_PHOTO, NONE, "यह फोटो शेयर करो"),
        d(PLAY_MUSIC, NONE, "हनुमान चालीसा चला दो", "आरती लगा दो", "किशोर कुमार के गाने चलाओ", net = true),
        d(YOUTUBE_SEARCH, NONE, "यूट्यूब पर हनुमान चालीसा ढूँढो", net = true),
        d(MEDIA_PAUSE, "AudioManager.isMusicActive", "गाना रोक दो"),
        d(MEDIA_RESUME, "AudioManager.isMusicActive", "गाना फिर से चलाओ"),
        d(MEDIA_NEXT, NONE, "अगला गाना चलाओ"),
        d(MEDIA_PREVIOUS, NONE, "पिछला गाना चलाओ"),
        d(WEB_SEARCH, NONE, "गूगल पर राजस्थान का मौसम ढूँढो", net = true),
        d(OPEN_WEBSITE, NONE, "रेलवे की वेबसाइट खोलो", net = true),
        d(SHOPPING_SEARCH, NONE, "अमेज़न पर मोबाइल कवर ढूँढो", net = true),
        d(NAVIGATE, NONE, "जयपुर रेलवे स्टेशन का रास्ता दिखाओ", net = true),
        d(FIND_PLACE, NONE, "उदयपुर में पेट्रोल पंप ढूँढो", net = true),
        d(FIND_NEARBY, NONE, "पास का अस्पताल ढूँढो", net = true),
        d(NAVIGATE_SAVED_PLACE, NONE, "घर जाने का रास्ता दिखाओ", net = true),
        d(CREATE_NOTE, LOCAL, "एक नोट बनाओ कि कल बाजार से सामान लाना है"),
        d(SHOW_NOTES, LOCAL, "मेरे नोट्स दिखाओ"),
        d(READ_LAST_NOTE, LOCAL, "आखिरी नोट पढ़कर सुनाओ"),
        d(SEARCH_NOTES, LOCAL, "नोट्स में बिजली ढूँढो"),
        d(DELETE_NOTE, LOCAL, "आखिरी नोट मिटा दो"),
        d(ADD_TO_LIST, LOCAL, "लिस्ट में दूध और ब्रेड जोड़ दो"),
        d(SHOW_LIST, LOCAL, "मेरी खरीदारी की सूची दिखाओ"),
        d(CHECK_LIST_ITEM, LOCAL, "लिस्ट से दूध हटा दो"),
        d(CLEAR_LIST, LOCAL, "पूरी लिस्ट साफ कर दो"),
        d(CALCULATE, LOCAL, "दो सौ पचास का अठारह प्रतिशत कितना होता है?", "पंद्रह सौ रुपये पर बीस प्रतिशत छूट कितनी होगी?"),
        d(CONVERT_UNIT, LOCAL, "दो किलो में कितने ग्राम होते हैं?"),
        d(OPEN_DOWNLOADS, NONE, "डाउनलोड किए हुए डॉक्यूमेंट दिखाओ"),
        d(OPEN_FILES, NONE, "फाइल खोलनी है"),
        d(OPEN_PDF, NONE, "पीडीएफ खोलनी है"),
        d(SHARE_FILE, NONE, "एक फाइल शेयर करनी है"),
        d(HELP, LOCAL, "तुम क्या क्या कर सकते हो"),
        d(STOP_CANCEL, LOCAL, "रुको", "रद्द करो"),
        d(REPEAT_LAST, LOCAL, "फिर से बोलो"),
        d(SPEAK_SLOWER, LOCAL, "धीरे बोलो"),
        d(SPEAK_FASTER, LOCAL, "जल्दी बोलो"),
        d(GREETING, LOCAL, "नमस्ते"),
        d(THANKS, LOCAL, "धन्यवाद"),
        d(WHO_ARE_YOU, LOCAL, "तुम कौन हो"),
        d(OPEN_ASSISTANT_SETTINGS, LOCAL, "अपनी सेटिंग खोलो"),
    )

    private val byIntent = all.associateBy { it.intent }
    fun of(i: IntentType): CapabilityDescriptor? = byIntent[i]

    fun status(context: Context, d: CapabilityDescriptor, specialGranted: (SpecialAccess) -> Boolean): CapabilityStatus {
        if (Build.VERSION.SDK_INT < d.minSdk) return CapabilityStatus(d, Availability.ANDROID_TOO_OLD, "Android API ${d.minSdk}+")
        d.hardware?.let { if (!context.packageManager.hasSystemFeature(it)) return CapabilityStatus(d, Availability.NO_HARDWARE, it) }
        d.handler?.let { h -> if (h().resolveActivity(context.packageManager) == null) return CapabilityStatus(d, Availability.NO_HANDLER, h().action ?: "") }
        val missing = d.permissions.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) return CapabilityStatus(d, Availability.NEEDS_PERMISSION, missing.joinToString { it.substringAfterLast('.') })
        d.special?.let { if (!specialGranted(it)) return CapabilityStatus(d, Availability.NEEDS_SPECIAL_ACCESS, it.hindi) }
        return CapabilityStatus(d, Availability.AVAILABLE)
    }
}
