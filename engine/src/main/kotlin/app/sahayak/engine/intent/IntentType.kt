package app.sahayak.engine.intent

import app.sahayak.engine.intent.Category.*
import app.sahayak.engine.intent.ExecutionClass.*
import app.sahayak.engine.intent.Risk.*

/** Category A–E from the product specification. Conditional (D) is decided at runtime per device. */
enum class ExecutionClass { DIRECT, DELEGATED, GUIDED, CONDITIONAL, UNSUPPORTED }

enum class Risk { LOW, MEDIUM, HIGH, PROHIBITED }

enum class Category(val hindi: String) {
    ASSISTANT("सहायक"), PHONE_CONTACTS("फोन और संपर्क"), MESSAGES("मैसेज"), ALARM_TIMER("अलार्म और टाइमर"),
    REMINDERS("याद दिलाना"), CALENDAR("कैलेंडर"), AUDIO("आवाज़"), DISPLAY("स्क्रीन"), FLASHLIGHT("टॉर्च"),
    CONNECTIVITY("इंटरनेट और ब्लूटूथ"), APPS("ऐप खोलना"), MEDIA("गाने और वीडियो"), CAMERA("कैमरा और फोटो"),
    MAPS("रास्ता और जगह"), NOTES("नोट्स"), CALCULATION("हिसाब-किताब"), DEVICE_INFO("फोन की जानकारी"),
    SETTINGS("सेटिंग्स"), FILES("फाइलें"), SEARCH("खोज"),
}

/**
 * Every intent the native engine can recognise. [readOnly] intents never change anything,
 * so negation and confirmation rules are relaxed for them. [id] is the stable, versioned
 * identifier used in logs, tests and the capability registry; never reuse an id.
 */
enum class IntentType(
    val id: String,
    val category: Category,
    val risk: Risk,
    val execution: ExecutionClass,
    val readOnly: Boolean = false,
) {
    // ---- assistant
    GREETING("assistant.greeting", ASSISTANT, LOW, DIRECT, true),
    THANKS("assistant.thanks", ASSISTANT, LOW, DIRECT, true),
    HELP("assistant.help", ASSISTANT, LOW, DIRECT, true),
    WHO_ARE_YOU("assistant.identity", ASSISTANT, LOW, DIRECT, true),
    STOP_CANCEL("assistant.stop", ASSISTANT, LOW, DIRECT),
    REPEAT_LAST("assistant.repeat", ASSISTANT, LOW, DIRECT, true),
    SPEAK_SLOWER("assistant.speech_slower", ASSISTANT, LOW, DIRECT),
    SPEAK_FASTER("assistant.speech_faster", ASSISTANT, LOW, DIRECT),
    OPEN_ASSISTANT_SETTINGS("assistant.settings", ASSISTANT, LOW, DIRECT),

    // ---- apps
    OPEN_APP("apps.open", APPS, LOW, DELEGATED),
    APP_INFO("apps.info", APPS, LOW, GUIDED),
    APP_NOTIFICATION_SETTINGS("apps.notification_settings", APPS, LOW, GUIDED),
    FIND_APP_IN_STORE("apps.store_search", APPS, LOW, DELEGATED),
    UNINSTALL_APP("apps.uninstall", APPS, HIGH, DELEGATED),

    // ---- calls & contacts
    CALL_CONTACT("calls.contact", PHONE_CONTACTS, MEDIUM, DELEGATED),
    CALL_NUMBER("calls.number", PHONE_CONTACTS, MEDIUM, DELEGATED),
    OPEN_DIALER("calls.dialer", PHONE_CONTACTS, LOW, DELEGATED),
    TELL_CONTACT_NUMBER("contacts.tell_number", PHONE_CONTACTS, LOW, DIRECT, true),
    SHOW_CONTACT("contacts.show", PHONE_CONTACTS, LOW, DELEGATED, true),
    ADD_CONTACT("contacts.add", PHONE_CONTACTS, MEDIUM, DELEGATED),
    SET_RELATION_ALIAS("contacts.set_alias", PHONE_CONTACTS, MEDIUM, DIRECT),

    // ---- messages
    SEND_SMS("messages.sms", MESSAGES, HIGH, DELEGATED),
    SEND_WHATSAPP("messages.whatsapp", MESSAGES, HIGH, DELEGATED),
    SEND_EMAIL("messages.email", MESSAGES, HIGH, DELEGATED),
    SHARE_TEXT("messages.share_text", MESSAGES, HIGH, DELEGATED),

    // ---- alarms, timers, stopwatch
    SET_ALARM("alarm.set", ALARM_TIMER, MEDIUM, DELEGATED),
    SHOW_ALARMS("alarm.show", ALARM_TIMER, LOW, DELEGATED, true),
    DISMISS_ALARM("alarm.dismiss", ALARM_TIMER, MEDIUM, DELEGATED),
    SNOOZE_ALARM("alarm.snooze", ALARM_TIMER, LOW, DELEGATED),
    START_TIMER("timer.start", ALARM_TIMER, LOW, DIRECT),
    CANCEL_TIMER("timer.cancel", ALARM_TIMER, LOW, DIRECT),
    PAUSE_TIMER("timer.pause", ALARM_TIMER, LOW, DIRECT),
    RESUME_TIMER("timer.resume", ALARM_TIMER, LOW, DIRECT),
    TIMER_STATUS("timer.status", ALARM_TIMER, LOW, DIRECT, true),
    MODIFY_TIMER("timer.modify", ALARM_TIMER, LOW, DIRECT),
    SHOW_SYSTEM_TIMERS("timer.system", ALARM_TIMER, LOW, DELEGATED, true),
    START_STOPWATCH("stopwatch.start", ALARM_TIMER, LOW, DIRECT),
    STOP_STOPWATCH("stopwatch.stop", ALARM_TIMER, LOW, DIRECT),
    STOPWATCH_STATUS("stopwatch.status", ALARM_TIMER, LOW, DIRECT, true),
    RESET_STOPWATCH("stopwatch.reset", ALARM_TIMER, LOW, DIRECT),

    // ---- reminders & calendar
    CREATE_REMINDER("reminder.create", REMINDERS, MEDIUM, DIRECT),
    LIST_REMINDERS("reminder.list", REMINDERS, LOW, DIRECT, true),
    DELETE_REMINDER("reminder.delete", REMINDERS, HIGH, DIRECT),
    CREATE_EVENT("calendar.create", CALENDAR, MEDIUM, DELEGATED),
    OPEN_CALENDAR("calendar.open", CALENDAR, LOW, DELEGATED, true),

    // ---- audio
    VOLUME_UP("audio.volume_up", AUDIO, LOW, DIRECT),
    VOLUME_DOWN("audio.volume_down", AUDIO, LOW, DIRECT),
    VOLUME_SET("audio.volume_set", AUDIO, LOW, DIRECT),
    VOLUME_MAX("audio.volume_max", AUDIO, LOW, DIRECT),
    VOLUME_MUTE("audio.mute", AUDIO, LOW, DIRECT),
    VOLUME_UNMUTE("audio.unmute", AUDIO, LOW, DIRECT),
    VOLUME_QUERY("audio.volume_query", AUDIO, LOW, DIRECT, true),
    RINGER_SILENT("audio.ringer_silent", AUDIO, MEDIUM, CONDITIONAL),
    RINGER_VIBRATE("audio.ringer_vibrate", AUDIO, MEDIUM, CONDITIONAL),
    RINGER_NORMAL("audio.ringer_normal", AUDIO, LOW, CONDITIONAL),
    DND_ON("audio.dnd_on", AUDIO, MEDIUM, CONDITIONAL),
    DND_OFF("audio.dnd_off", AUDIO, LOW, CONDITIONAL),

    // ---- display
    BRIGHTNESS_UP("display.brightness_up", DISPLAY, LOW, CONDITIONAL),
    BRIGHTNESS_DOWN("display.brightness_down", DISPLAY, LOW, CONDITIONAL),
    BRIGHTNESS_SET("display.brightness_set", DISPLAY, LOW, CONDITIONAL),
    BRIGHTNESS_QUERY("display.brightness_query", DISPLAY, LOW, DIRECT, true),
    AUTO_BRIGHTNESS_ON("display.auto_brightness_on", DISPLAY, LOW, CONDITIONAL),
    AUTO_BRIGHTNESS_OFF("display.auto_brightness_off", DISPLAY, LOW, CONDITIONAL),
    ROTATION_ON("display.rotation_on", DISPLAY, LOW, CONDITIONAL),
    ROTATION_OFF("display.rotation_off", DISPLAY, LOW, CONDITIONAL),

    // ---- flashlight
    FLASHLIGHT_ON("flashlight.on", FLASHLIGHT, LOW, CONDITIONAL),
    FLASHLIGHT_OFF("flashlight.off", FLASHLIGHT, LOW, CONDITIONAL),
    FLASHLIGHT_STATUS("flashlight.status", FLASHLIGHT, LOW, DIRECT, true),
    FLASHLIGHT_BRIGHTER("flashlight.brighter", FLASHLIGHT, LOW, CONDITIONAL),
    FLASHLIGHT_DIMMER("flashlight.dimmer", FLASHLIGHT, LOW, CONDITIONAL),

    // ---- device information
    BATTERY_LEVEL("device.battery_level", DEVICE_INFO, LOW, DIRECT, true),
    CHARGING_STATUS("device.charging", DEVICE_INFO, LOW, DIRECT, true),
    BATTERY_TEMPERATURE("device.battery_temperature", DEVICE_INFO, LOW, DIRECT, true),
    POWER_SAVER_STATUS("device.power_saver", DEVICE_INFO, LOW, DIRECT, true),
    STORAGE_INFO("device.storage", DEVICE_INFO, LOW, DIRECT, true),
    RAM_INFO("device.memory", DEVICE_INFO, LOW, DIRECT, true),
    /** "फोन धीमा है / कैश साफ करो": diagnose, clear our own cache, guide to the system cleaner. */
    PHONE_SLOW("device.phone_slow", DEVICE_INFO, LOW, GUIDED),
    /** "सेटिंग्स बंद करो / यह ऐप बंद करो": go to the home screen (Android does not let one app close another). */
    CLOSE_APP("apps.close", DEVICE_INFO, LOW, GUIDED),
    DEVICE_MODEL("device.model", DEVICE_INFO, LOW, DIRECT, true),
    ANDROID_VERSION("device.android_version", DEVICE_INFO, LOW, DIRECT, true),
    CURRENT_TIME("device.time", DEVICE_INFO, LOW, DIRECT, true),
    CURRENT_DATE("device.date", DEVICE_INFO, LOW, DIRECT, true),
    CURRENT_DAY("device.day", DEVICE_INFO, LOW, DIRECT, true),
    TIMEZONE_INFO("device.timezone", DEVICE_INFO, LOW, DIRECT, true),
    INTERNET_STATUS("device.internet_status", DEVICE_INFO, LOW, DIRECT, true),
    WIFI_STATUS("device.wifi_status", DEVICE_INFO, LOW, DIRECT, true),
    BLUETOOTH_STATUS("device.bluetooth_status", DEVICE_INFO, LOW, DIRECT, true),

    // ---- connectivity (Android does not let ordinary apps toggle these: guided)
    CONNECTIVITY_CHANGE("connectivity.change", CONNECTIVITY, LOW, GUIDED),

    // ---- settings navigation
    OPEN_SETTINGS("settings.open", SETTINGS, LOW, GUIDED),

    // ---- camera & gallery
    OPEN_CAMERA("camera.open", CAMERA, LOW, DELEGATED),
    TAKE_PHOTO("camera.photo", CAMERA, LOW, DELEGATED),
    TAKE_SELFIE("camera.selfie", CAMERA, LOW, DELEGATED),
    RECORD_VIDEO("camera.video", CAMERA, LOW, DELEGATED),
    OPEN_GALLERY("camera.gallery", CAMERA, LOW, DELEGATED, true),
    SHARE_PHOTO("camera.share_photo", CAMERA, HIGH, DELEGATED),

    // ---- media
    PLAY_MUSIC("media.play_search", MEDIA, LOW, DELEGATED),
    YOUTUBE_SEARCH("media.youtube_search", MEDIA, LOW, DELEGATED),
    MEDIA_PAUSE("media.pause", MEDIA, LOW, DIRECT),
    MEDIA_RESUME("media.resume", MEDIA, LOW, DIRECT),
    MEDIA_NEXT("media.next", MEDIA, LOW, DIRECT),
    MEDIA_PREVIOUS("media.previous", MEDIA, LOW, DIRECT),

    // ---- search & web
    WEB_SEARCH("search.web", SEARCH, LOW, DELEGATED),
    OPEN_WEBSITE("search.website", SEARCH, LOW, DELEGATED),
    SHOPPING_SEARCH("search.shopping", SEARCH, LOW, DELEGATED),

    // ---- maps
    NAVIGATE("maps.navigate", MAPS, LOW, DELEGATED),
    FIND_PLACE("maps.find_place", MAPS, LOW, DELEGATED),
    FIND_NEARBY("maps.nearby", MAPS, LOW, DELEGATED),
    NAVIGATE_SAVED_PLACE("maps.saved_place", MAPS, LOW, DELEGATED),

    // ---- notes & lists
    CREATE_NOTE("notes.create", NOTES, LOW, DIRECT),
    SHOW_NOTES("notes.list", NOTES, LOW, DIRECT, true),
    READ_LAST_NOTE("notes.read_last", NOTES, LOW, DIRECT, true),
    SEARCH_NOTES("notes.search", NOTES, LOW, DIRECT, true),
    DELETE_NOTE("notes.delete", NOTES, HIGH, DIRECT),
    ADD_TO_LIST("lists.add", NOTES, LOW, DIRECT),
    SHOW_LIST("lists.show", NOTES, LOW, DIRECT, true),
    CHECK_LIST_ITEM("lists.check", NOTES, LOW, DIRECT),
    CLEAR_LIST("lists.clear", NOTES, HIGH, DIRECT),

    // ---- calculation
    NEXT_REMINDER("reminder.next", REMINDERS, LOW, DIRECT, true),
    LIST_PENDING_COUNT("lists.count", NOTES, LOW, DIRECT, true),
    LIST_PURCHASED("lists.purchased", NOTES, LOW, DIRECT, true),
    LIST_SNAPSHOT("lists.snapshot", NOTES, LOW, DIRECT),
    DEVICE_UPTIME("device.uptime", DEVICE_INFO, LOW, DIRECT, true),
    FLIP_COIN("fun.coin", ASSISTANT, LOW, DIRECT, true),
    ROLL_DIE("fun.die", ASSISTANT, LOW, DIRECT, true),
    TABLE_OF("calc.table", CALCULATION, LOW, DIRECT, true),
    WORLD_CLOCK("time.world", CALENDAR, LOW, DIRECT, true),
    TIME_AFTER("time.after", CALENDAR, LOW, DIRECT, true),
    DATE_SHIFT("calc.shift", CALCULATION, LOW, DIRECT, true),
    CALENDAR_DAY("calc.day", CALCULATION, LOW, DIRECT, true),
    AGE_ON_DATE("calc.age", CALCULATION, LOW, DIRECT, true),
    FESTIVAL_DISTANCE("calc.diwali", CALCULATION, LOW, DIRECT, true),
    BILL_SHARE("calc.split", CALCULATION, LOW, DIRECT, true),
    TIP_AMOUNT("calc.tip", CALCULATION, LOW, DIRECT, true),
    DISCOUNT_PRICE("calc.discount", CALCULATION, LOW, DIRECT, true),
    AREA_UNITS("calc.area", CALCULATION, LOW, DIRECT, true),
    WEATHER_SEARCH("search.weather", SEARCH, LOW, DELEGATED),
    NEWS_SEARCH("search.news", SEARCH, LOW, DELEGATED),
    OPEN_RECORDER("media.recorder", MEDIA, LOW, DELEGATED),
    TIMED_PHOTO("camera.timed", CAMERA, LOW, DELEGATED),
    SLOW_VIDEO("camera.slow", CAMERA, LOW, DELEGATED),
    LAPSE_VIDEO("camera.lapse", CAMERA, LOW, DELEGATED),
    MEDIA_FORWARD("media.forward", MEDIA, LOW, DIRECT),
    MEDIA_BACK("media.rewind", MEDIA, LOW, DIRECT),
    MEDIA_END("media.stop", MEDIA, LOW, DIRECT),
    APPEND_NOTE("notes.append", NOTES, LOW, DIRECT),
    REPLACE_NOTE("notes.replace", NOTES, HIGH, DIRECT),
    CALCULATE("calc.arithmetic", CALCULATION, LOW, DIRECT, true),
    CONVERT_UNIT("calc.convert", CALCULATION, LOW, DIRECT, true),

    // ---- files
    OPEN_DOWNLOADS("files.downloads", FILES, LOW, DELEGATED, true),
    OPEN_FILES("files.picker", FILES, LOW, DELEGATED, true),
    OPEN_PDF("files.pdf", FILES, LOW, DELEGATED, true),
    SHARE_FILE("files.share", FILES, HIGH, DELEGATED),

    // ---- explicitly refused or impossible for an ordinary app
    PROHIBITED_PAYMENT("policy.payment", ASSISTANT, PROHIBITED, UNSUPPORTED),
    PROHIBITED_OTP("policy.otp", ASSISTANT, PROHIBITED, UNSUPPORTED),
    PROHIBITED_PASSWORD("policy.password", ASSISTANT, PROHIBITED, UNSUPPORTED),
    PROHIBITED_RESET("policy.factory_reset", ASSISTANT, PROHIBITED, UNSUPPORTED),
    PROHIBITED_UNLOCK("policy.unlock", ASSISTANT, PROHIBITED, UNSUPPORTED),
    UNSUPPORTED_ACTION("policy.unsupported", ASSISTANT, LOW, UNSUPPORTED, true),

    UNKNOWN("unknown", ASSISTANT, LOW, UNSUPPORTED, true);

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromId(id: String): IntentType? = byId[id]
    }
}
