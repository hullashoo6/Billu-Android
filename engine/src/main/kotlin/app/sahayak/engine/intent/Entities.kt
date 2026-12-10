package app.sahayak.engine.intent

import app.sahayak.engine.calc.CalcResult
import app.sahayak.engine.calc.Conversion
import app.sahayak.engine.time.TimeExpression
import java.time.Duration

enum class AudioStream(val hindi: String) { MEDIA("गानों और वीडियो की आवाज़"), RING("घंटी की आवाज़"), ALARM("अलार्म की आवाज़"), NOTIFICATION("नोटिफिकेशन की आवाज़"), CALL("कॉल की आवाज़") }

/** How much to change a level when the user did not say an exact amount. */
enum class Step { LITTLE, NORMAL, LARGE, FULL }

enum class ConnectivityTarget(val hindi: String) {
    WIFI("वाई-फाई"), BLUETOOTH("ब्लूटूथ"), MOBILE_DATA("मोबाइल डेटा"), AIRPLANE("एयरप्लेन मोड"), HOTSPOT("हॉटस्पॉट"),
    LOCATION("लोकेशन"), NFC("एनएफसी"), INTERNET("इंटरनेट"), POWER_SAVER("बैटरी सेवर"), DARK_MODE("डार्क मोड"),
}

/** Official settings destinations. The Android layer maps each to a chain of documented intents. */
enum class SettingsPage(val hindi: String) {
    MAIN("सेटिंग्स"), WIFI("वाई-फाई सेटिंग"), BLUETOOTH("ब्लूटूथ सेटिंग"), MOBILE_NETWORK("मोबाइल नेटवर्क सेटिंग"),
    AIRPLANE("एयरप्लेन मोड सेटिंग"), HOTSPOT("हॉटस्पॉट सेटिंग"), NFC("एनएफसी सेटिंग"), LOCATION("लोकेशन सेटिंग"),
    DATA_USAGE("डेटा उपयोग सेटिंग"), VPN("वीपीएन सेटिंग"), SIM("सिम सेटिंग"), INTERNET_PANEL("इंटरनेट पैनल"),
    SOUND("आवाज़ की सेटिंग"), DND("डू नॉट डिस्टर्ब सेटिंग"), DISPLAY("डिस्प्ले सेटिंग"), BRIGHTNESS("ब्राइटनेस सेटिंग"),
    DARK_MODE("डार्क मोड सेटिंग"), FONT_SIZE("अक्षरों के आकार की सेटिंग"), SCREEN_TIMEOUT("स्क्रीन बंद होने के समय की सेटिंग"),
    NIGHT_LIGHT("आंखों के आराम की सेटिंग"), ROTATION("स्क्रीन घुमाने की सेटिंग"), BATTERY("बैटरी सेटिंग"),
    BATTERY_SAVER("बैटरी सेवर सेटिंग"), STORAGE("स्टोरेज सेटिंग"), APPS("ऐप्स की सेटिंग"), APP_PERMISSIONS("ऐप अनुमति सेटिंग"),
    NOTIFICATIONS("नोटिफिकेशन सेटिंग"), LANGUAGE("भाषा की सेटिंग"), KEYBOARD("कीबोर्ड सेटिंग"), DATE_TIME("तारीख और समय सेटिंग"),
    ACCESSIBILITY("सुलभता सेटिंग"), SECURITY("सुरक्षा सेटिंग"), SCREEN_LOCK("स्क्रीन लॉक सेटिंग"), PRIVACY("प्राइवेसी सेटिंग"),
    DEFAULT_APPS("डिफॉल्ट ऐप सेटिंग"), DEFAULT_ASSISTANT("डिफॉल्ट असिस्टेंट सेटिंग"), DEVICE_INFO("फोन की जानकारी"),
    WALLPAPER("वॉलपेपर"), PRINT("प्रिंट सेटिंग"), CAST("कास्ट सेटिंग"), TTS("बोलने की आवाज़ (टेक्स्ट-टू-स्पीच) सेटिंग"),
    VOICE_INPUT("आवाज़ पहचान सेटिंग"), SYSTEM_UPDATE("सिस्टम अपडेट"), ZOOM("ज़ूम / आवर्धन सेटिंग"),
}

enum class SavedPlace { HOME, OFFICE }

/** All slots an intent may carry. Unused slots stay null. */
data class Entities(
    val contactQuery: String? = null,
    val relation: String? = null,
    val phoneNumber: String? = null,
    val appQuery: String? = null,
    /** Dictated text exactly as spoken (message body, note, reminder title). Never normalised. */
    val text: String? = null,
    val subject: String? = null,
    val number: Double? = null,
    val percent: Double? = null,
    val step: Step? = null,
    val stream: AudioStream? = null,
    val time: TimeExpression? = null,
    val duration: Duration? = null,
    val label: String? = null,
    val query: String? = null,
    val place: String? = null,
    val savedPlace: SavedPlace? = null,
    val settingsPage: SettingsPage? = null,
    val connectivity: ConnectivityTarget? = null,
    val desiredState: Boolean? = null,
    val calc: CalcResult? = null,
    val conversion: Conversion? = null,
    val ordinal: Int? = null,
    val website: String? = null,
    val shopSite: String? = null,
    val items: List<String>? = null,
    val all: Boolean = false,
    /** Opaque value chosen by the user from a list the Android layer offered (e.g. a contact number). */
    val selectedValue: String? = null,
)

/** One interpretation of one clause. [score] is match strength, not a probability. */
data class Candidate(
    val intent: IntentType,
    val score: Double,
    val entities: Entities = Entities(),
    /** Name of a slot the intent needs but the user did not give. */
    val missing: String? = null,
    val reason: String = "",
)
