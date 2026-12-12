package app.sahayak.engine.intent

import app.sahayak.engine.calc.Calculator
import app.sahayak.engine.calc.UnitConverter
import app.sahayak.engine.intent.IntentType.*
import app.sahayak.engine.matching.KnownApps
import app.sahayak.engine.matching.SystemApp
import app.sahayak.engine.number.HindiNumbers
import app.sahayak.engine.text.Concept
import app.sahayak.engine.text.Concept.*
import app.sahayak.engine.time.HindiTimeParser

/** A family of related intents. Returns every plausible interpretation with a score. */
fun interface Matcher {
    fun match(cl: Clause, ctx: MatchContext): List<Candidate>
}

class MatchContext(val time: HindiTimeParser)

private fun c(intent: IntentType, score: Double, e: Entities = Entities(), missing: String? = null, why: String = "") =
    Candidate(intent, score, e, missing, why)

/** Imperative or desire markers that turn a noun phrase into a request. */
private fun Clause.isRequest() = hasAny(DO, GIVE_AUX, SET, PUT, ON, OFF, OPEN, START, WANT, NEED, INCREASE, DECREASE,
    BURN_LIGHT, CREATE, SHOW, PLAY, SEARCH)

private fun Clause.isQuery() = isQuestion || hasAny(HOW_MUCH, WHAT, WHICH, WHEN, WHERE, TELL, QUESTION, LEFT_REMAINING, HOW)

// ------------------------------------------------------------------------------------------------
object PolicyMatcher : Matcher {
    private val screenshot = setOf("स्क्रीनशॉट", "स्क्रीन शॉट", "screenshot", "स्क्रीनशाट")
    private val restart = setOf("रीस्टार्ट", "restart", "रिस्टार्ट", "reboot", "रीबूट", "स्विच", "switch")
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        val moneyAction = cl.has(PAYMENT) || (cl.hasAny(MONEY, RUPEE) && cl.hasAny(SEND, PAYMENT) && !cl.has(MESSAGE))
        if (moneyAction && !cl.has(OPEN)) out += c(PROHIBITED_PAYMENT, 0.95, why = "money transfer")
        if (cl.has(OTP)) out += c(PROHIBITED_OTP, 0.95)
        if (cl.has(PASSWORD)) {
            val reveal = cl.hasAny(TELL, SHOW, READ, WHAT, SEND, SHARE, SPEAK)
            if (!reveal && cl.hasAny(LOCK, SETTINGS, CHANGE, SECURITY)) out += c(OPEN_SETTINGS, 0.86, Entities(settingsPage = SettingsPage.SCREEN_LOCK))
            else out += c(PROHIBITED_PASSWORD, 0.98)
        }
        if (cl.has(FACTORY_RESET) && !cl.has(SETTINGS)) out += c(PROHIBITED_RESET, 0.95)
        if (cl.has(UNLOCK)) out += c(PROHIBITED_UNLOCK, 0.9)
        if (cl.tokens.any { it in screenshot }) out += c(UNSUPPORTED_ACTION, 0.9, Entities(label = "screenshot"))
        if (cl.tokens.any { it in restart } && cl.hasAny(PHONE, DEVICE)) out += c(UNSUPPORTED_ACTION, 0.9, Entities(label = "power"))
        // "फोन बंद करो" (power off / hang up) — no other object present
        if (cl.has(PHONE) && cl.has(OFF) && !cl.hasAny(VOLUME, BRIGHTNESS, FLASHLIGHT, LIGHT, WIFI, BLUETOOTH, INTERNET,
                MOBILE_DATA, SOUND, SILENT, VIBRATE, LOCATION, NOTIFICATION, ALARM, TIMER, SCREEN, KI_THAT, RINGTONE, HOTSPOT, AIRPLANE, CALL)
            && Extract.personBefore(cl, cl.idx(KO)) == null)
            out += c(UNSUPPORTED_ACTION, 0.8, Entities(label = "power"))
        if (cl.has(CALL) && cl.has(OFF) && !cl.hasAny(KO)) out += c(UNSUPPORTED_ACTION, 0.82, Entities(label = "end_call"))
        if (cl.has(RECORD) && cl.has(CALL)) out += c(UNSUPPORTED_ACTION, 0.9, Entities(label = "call_recording"))
        // Reading other apps' private messages is never done.
        if (cl.hasAny(MESSAGE, SMS, CHAT) && cl.hasAny(READ, TELL, LISTEN) && cl.payload == null && !cl.has(KO) && !cl.has(NOTE))
            out += c(UNSUPPORTED_ACTION, 0.85, Entities(label = "read_messages"))
        if (cl.has(APP_WORD) && cl.has(OFF) && KnownApps.find(cl.tokens) != null && !cl.hasAny(NOTIFICATION))
            out += c(UNSUPPORTED_ACTION, 0.8, Entities(label = "force_stop"))
        if (cl.has(VIDEO_CALL)) out += c(UNSUPPORTED_ACTION, 0.75, Entities(label = "video_call"))
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object AssistantMatcher : Matcher {
    private val conversational = setOf(GREET_WORD, THANKS_WORD, FILLER, PLEASE, OK, MY, IS_ARE, YES)
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        val onlySmallTalk = cl.concepts.all { s -> s.isNotEmpty() && s.any { it in conversational } } ||
            cl.tokens.size <= 3
        if (cl.has(GREET_WORD) && onlySmallTalk) out += c(GREETING, 0.95)
        if (cl.has(THANKS_WORD) && onlySmallTalk) out += c(THANKS, 0.95)
        if (cl.has(HELP_WORD) || (cl.hasAll(WHAT) && cl.hasAnyWord("सकते", "सकती", "sakte", "sakti"))) out += c(HELP, 0.9)
        if (cl.has(IDENTITY_Q)) out += c(WHO_ARE_YOU, 0.92)
        if (cl.has(REPEAT) && cl.hasAny(SPEAK, TELL) && !cl.hasAny(SONG, MUSIC, VIDEO, ALARM, TIMER)) out += c(REPEAT_LAST, 0.88)
        if (cl.hasAnyWord("क्या कहा", "क्या बोला", "फिर से बोलो", "दोबारा बोलो", "सुनाई नहीं दिया", "समझ नहीं आया"))
            out += c(REPEAT_LAST, 0.9)
        if (cl.hasAny(SPEAK) && cl.has(SLOW)) out += c(SPEAK_SLOWER, 0.9)
        if (cl.hasAny(SPEAK) && cl.has(FAST)) out += c(SPEAK_FASTER, 0.88)
        if (cl.hasAny(SPEAK) && cl.hasAny(INCREASE) && !cl.has(VOLUME))
            out += c(VOLUME_UP, 0.8, Entities(stream = AudioStream.MEDIA, step = Step.NORMAL))
        if (cl.has(ASSISTANT) && cl.has(SETTINGS) && !cl.has(DEFAULT)) out += c(OPEN_ASSISTANT_SETTINGS, 0.88)
        if (cl.hasAnyWord("अपनी सेटिंग", "तुम्हारी सेटिंग", "आपकी सेटिंग") ) out += c(OPEN_ASSISTANT_SETTINGS, 0.9)
        // Stop / cancel: the whole clause is only stop words and fillers.
        val stopish = setOf(STOP_ALL, FILLER, PLEASE, NOW, NEGATION, DO, GIVE_AUX, WRONG, BACK, NO, CANCEL, STOP_VERB, OK, MY)
        if ((cl.hasAny(STOP_ALL, WRONG, BACK, CANCEL, STOP_VERB)) && cl.concepts.all { s -> s.any { it in stopish } })
            out += c(STOP_CANCEL, 0.97)
        // "बंद करो" with no object: most likely "stop"; context may reinterpret.
        if (cl.has(OFF) && cl.concepts.all { s -> s.any { it in setOf(OFF, DO, GIVE_AUX, PLEASE, FILLER, NOW) } })
            out += c(STOP_CANCEL, 0.72, Entities(label = "bare_off"))
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object FlashlightMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val torch = cl.has(FLASHLIGHT) || (cl.has(LIGHT) && !cl.hasAny(SCREEN, BRIGHTNESS, NIGHT_LIGHT, DISPLAY))
        if (!torch || cl.hasAny(CAMERA, PHOTO, SETTINGS)) return emptyList()
        val base = if (cl.has(FLASHLIGHT)) 0.93 else 0.84
        val dur = ctx.time.parseDuration(cl.tokens)?.first
        return when {
            cl.has(OFF) -> listOf(c(FLASHLIGHT_OFF, base))
            (cl.isQuestion || cl.has(QUESTION)) && cl.has(IS_ARE) && !cl.hasAny(DO, GIVE_AUX, BURN_LIGHT, PUT) -> listOf(c(FLASHLIGHT_STATUS, base))
            cl.hasAny(INCREASE, FULL) && !cl.hasAny(ON, BURN_LIGHT) -> listOf(c(FLASHLIGHT_BRIGHTER, base - 0.03, Entities(step = Extract.step(cl))))
            cl.hasAny(DECREASE) -> listOf(c(FLASHLIGHT_DIMMER, base - 0.03, Entities(step = Extract.step(cl))))
            cl.hasAny(ON, BURN_LIGHT, START, PUT, DO, GIVE_AUX, WANT, NEED) -> listOf(c(FLASHLIGHT_ON, base, Entities(duration = dur)))
            cl.size <= 2 -> listOf(c(FLASHLIGHT_ON, 0.75))
            else -> listOf(c(FLASHLIGHT_ON, 0.6))
        }
    }
}

// ------------------------------------------------------------------------------------------------
object AudioMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        // Ringer modes
        if (cl.has(SILENT) && !cl.has(SETTINGS)) {
            if (cl.hasAny(OFF, DELETE, CANCEL) || cl.has(NORMAL_MODE)) out += c(RINGER_NORMAL, 0.9)
            else out += c(RINGER_SILENT, 0.92)
        }
        if (cl.has(VIBRATE) && !cl.has(SETTINGS)) {
            if (cl.hasAny(OFF, DELETE)) out += c(RINGER_NORMAL, 0.85)
            else out += c(RINGER_VIBRATE, 0.92)
        }
        if (cl.has(NORMAL_MODE) && !cl.has(SILENT) && !cl.has(VIBRATE) && cl.hasAny(DO, SET, PUT, ON, PHONE)) out += c(RINGER_NORMAL, 0.82)
        if (cl.has(RINGTONE) && cl.hasAny(ON, START) && !cl.has(VOLUME)) out += c(RINGER_NORMAL, 0.8)
        if (cl.has(DND)) {
            when {
                cl.has(SETTINGS) || cl.has(OPEN) -> out += c(OPEN_SETTINGS, 0.9, Entities(settingsPage = SettingsPage.DND))
                cl.has(OFF) -> out += c(DND_OFF, 0.9)
                cl.hasAny(ON, START, DO, PUT, SET) -> out += c(DND_ON, 0.9)
                else -> out += c(OPEN_SETTINGS, 0.75, Entities(settingsPage = SettingsPage.DND))
            }
        }
        val volumeWord = cl.has(VOLUME) || (cl.has(RINGTONE) && cl.hasAny(INCREASE, DECREASE, FULL, PERCENT, MUTE)) ||
            (cl.has(MUTE))
        if (!volumeWord) return out
        if (cl.has(SETTINGS)) { out += c(OPEN_SETTINGS, 0.88, Entities(settingsPage = SettingsPage.SOUND)); return out }
        val stream = when {
            cl.has(RINGTONE) -> AudioStream.RING
            cl.has(ALARM) -> AudioStream.ALARM
            cl.has(NOTIFICATION) -> AudioStream.NOTIFICATION
            cl.has(CALL) -> AudioStream.CALL
            else -> AudioStream.MEDIA
        }
        val e = Entities(stream = stream, step = Extract.step(cl))
        val lvl = Extract.level(cl)
        when {
            cl.has(MUTE) && cl.hasAny(OFF, DELETE, CANCEL) -> out += c(VOLUME_UNMUTE, 0.9, e)
            cl.has(MUTE) -> out += c(VOLUME_MUTE, 0.93, e)
            cl.has(VOLUME) && cl.has(OFF) && lvl == null -> out += c(VOLUME_MUTE, 0.88, e)
            cl.has(VOLUME) && cl.hasAny(ON, BACK) && !cl.hasAny(INCREASE, DECREASE) -> out += c(VOLUME_UNMUTE, 0.85, e)
            lvl != null && !cl.isQueryOnly() -> out += c(VOLUME_SET, 0.92, e.copy(percent = lvl))
            cl.has(FULL) && !cl.has(DECREASE) -> out += c(VOLUME_MAX, 0.92, e)
            cl.has(DECREASE) || (cl.has(LESS) && !cl.has(INCREASE)) -> {
                // "आवाज़ कम है" (statement) means the user wants it louder.
                if (cl.has(IS_ARE) && !cl.isRequestVerb()) out += c(VOLUME_UP, 0.8, e) else out += c(VOLUME_DOWN, 0.93, e)
            }
            cl.has(INCREASE) -> {
                if (cl.has(IS_ARE) && !cl.isRequestVerb() && cl.hasAnyWord("तेज", "ज्यादा", "बहुत")) out += c(VOLUME_DOWN, 0.8, e)
                else out += c(VOLUME_UP, 0.93, e)
            }
            cl.isQuery() -> out += c(VOLUME_QUERY, 0.88, e)
            cl.has(MORE) -> out += c(VOLUME_UP, 0.7, e)
            else -> out += c(VOLUME_QUERY, 0.55, e)
        }
        return out
    }
}

private fun Clause.isQueryOnly() = isQuery() && !hasAny(DO, SET, PUT, GIVE_AUX, INCREASE, DECREASE)
private fun Clause.isRequestVerb() = hasAny(DO, GIVE_AUX, SET, PUT, WANT) || hasImperative()

// ------------------------------------------------------------------------------------------------
object DisplayMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        if (cl.has(ROTATION)) {
            out += when {
                cl.has(SETTINGS) -> c(OPEN_SETTINGS, 0.88, Entities(settingsPage = SettingsPage.ROTATION))
                cl.has(OFF) -> c(ROTATION_OFF, 0.88)
                cl.hasAny(ON, START, DO) -> c(ROTATION_ON, 0.86)
                else -> c(OPEN_SETTINGS, 0.75, Entities(settingsPage = SettingsPage.ROTATION))
            }
        }
        if (cl.has(FLASHLIGHT)) return out
        val bright = cl.has(BRIGHTNESS) || (cl.has(SCREEN) && cl.has(LIGHT)) ||
            (cl.has(SCREEN) && cl.hasAny(INCREASE, DECREASE) && !cl.hasAny(FONT, TEXT_SIZE, TIMEOUT, LOCK, ZOOM))
        if (!bright) return out
        if (cl.has(SETTINGS)) { out += c(OPEN_SETTINGS, 0.88, Entities(settingsPage = SettingsPage.BRIGHTNESS)); return out }
        if (cl.has(AUTO)) {
            out += if (cl.has(OFF)) c(AUTO_BRIGHTNESS_OFF, 0.9) else c(AUTO_BRIGHTNESS_ON, 0.88)
            return out
        }
        val e = Entities(step = Extract.step(cl))
        val lvl = Extract.level(cl)
        val statement = cl.has(IS_ARE) && !cl.isRequestVerb()
        out += when {
            lvl != null && !cl.isQueryOnly() -> c(BRIGHTNESS_SET, 0.92, e.copy(percent = lvl))
            cl.has(FULL) && !cl.has(DECREASE) -> c(BRIGHTNESS_SET, 0.9, e.copy(percent = 100.0))
            statement && cl.hasAny(INCREASE) -> c(BRIGHTNESS_DOWN, 0.82, e)     // "स्क्रीन बहुत तेज है"
            statement && cl.hasAny(DECREASE, LESS) -> c(BRIGHTNESS_UP, 0.82, e) // "रोशनी कम है"
            cl.hasAny(DECREASE, LESS) -> c(BRIGHTNESS_DOWN, 0.93, e)
            cl.has(INCREASE) -> c(BRIGHTNESS_UP, 0.93, e)
            cl.isQuery() -> c(BRIGHTNESS_QUERY, 0.85)
            else -> c(OPEN_SETTINGS, 0.6, Entities(settingsPage = SettingsPage.BRIGHTNESS))
        }
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object DeviceInfoMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        val q = cl.isQuery() || cl.hasAny(SHOW, CHECK) || cl.has(IS_ARE)
        if (cl.has(POWER_SAVER)) {
            out += when {
                cl.hasAny(ON, START, OFF, DO, PUT) && !cl.isQueryOnly() ->
                    c(CONNECTIVITY_CHANGE, 0.88, Entities(connectivity = ConnectivityTarget.POWER_SAVER, desiredState = !cl.has(OFF)))
                cl.has(SETTINGS) || cl.has(OPEN) -> c(OPEN_SETTINGS, 0.88, Entities(settingsPage = SettingsPage.BATTERY_SAVER))
                else -> c(POWER_SAVER_STATUS, 0.85)
            }
        } else if (cl.has(BATTERY) || (cl.has(CHARGE) && !cl.hasAny(CALL, SETTINGS))) {
            when {
                cl.has(SETTINGS) || (cl.has(OPEN) && !q) -> out += c(OPEN_SETTINGS, 0.88, Entities(settingsPage = SettingsPage.BATTERY))
                cl.has(TEMPERATURE) -> out += c(BATTERY_TEMPERATURE, 0.9)
                cl.has(HEALTH) -> out += c(BATTERY_LEVEL, 0.6, Entities(label = "health_unavailable"))
                cl.has(CHARGE) && (cl.hasAnyWord("रहा", "रही", "हो", "लगा", "लगी", "raha", "rahi", "ho") || cl.hasAnyWord("चार्जिंग", "charging") && !cl.has(HOW_MUCH)) ->
                    out += c(CHARGING_STATUS, 0.9)
                else -> out += c(BATTERY_LEVEL, if (q || cl.size <= 2) 0.93 else 0.8)
            }
        }
        // Phone performance: "फोन धीमा चल रहा है", "फोन हैंग हो रहा है", "कैश साफ करो", "रैम खाली करो"
        val otherObject = cl.hasAny(VOLUME, BRIGHTNESS, SOUND, MEDIA_STREAM, INTERNET, WIFI, MOBILE_DATA, FLASHLIGHT, VIDEO,
            MUSIC, SONG, YOUTUBE, BATTERY, CHARGE, NOTE, LIST, ITEM, SPEAK, TTS_VOICE, TIMER, ALARM, SCREEN)
        val cleanWord = cl.has(CLEAN_UP) && (cl.hasAny(PHONE, DEVICE, RAM, STORAGE) || cl.hasAnyWord("कैश", "cache", "जंक", "junk", "कचरा", "कैशे"))
        val perf = !otherObject && !cl.has(NEGATION) && ((cl.has(SLUGGISH) && (cl.hasAny(PHONE, DEVICE, APP_WORD) || cl.size <= 3)) || cleanWord)
        if (perf) out += c(PHONE_SLOW, 0.92)
        if (cl.has(STORAGE) && !cl.hasAny(ROUTE, NEARBY, GO) && !cleanWord) {
            val lowStatement = cl.hasAnyWord("कम", "भर", "फुल", "खाली", "full") && !cl.has(HOW_MUCH)
            out += when {
                cl.has(SETTINGS) || lowStatement -> c(OPEN_SETTINGS, 0.86, Entities(settingsPage = SettingsPage.STORAGE))
                cl.hasAny(PHONE, MY, LEFT_REMAINING, HOW_MUCH) || q -> c(STORAGE_INFO, 0.9)
                else -> c(STORAGE_INFO, 0.6)
            }
        }
        if (cl.has(RAM) && !cl.has(GREET_WORD) && !cleanWord) out += c(RAM_INFO, 0.9)
        if ((cl.has(MODEL) || (cl.has(WHICH) && cl.has(PHONE) && cl.has(IS_ARE) && cl.size <= 6)) && !cl.has(SETTINGS)) out += c(DEVICE_MODEL, 0.88)
        if (cl.has(ANDROID) || (cl.has(VERSION) && cl.has(PHONE))) {
            out += if (cl.has(UPDATE)) c(OPEN_SETTINGS, 0.85, Entities(settingsPage = SettingsPage.SYSTEM_UPDATE)) else c(ANDROID_VERSION, 0.9)
        }
        if (cl.has(TIMEZONE)) out += c(TIMEZONE_INFO, 0.95)
        val schedulingWords = cl.hasAny(ALARM, TIMER, REMINDER, REMIND, EVENT, CALENDAR, WAKE, STOPWATCH, SET, PUT)
        if (!schedulingWords && !cl.has(SETTINGS)) {
            val timeQ = !cl.has(TIMEZONE) && (cl.has(TIME) && cl.hasAny(HOW_MUCH, WHAT, TELL, QUESTION) && !cl.has(LEFT_REMAINING)) ||
                cl.hasAnyWord("कितने बजे", "टाइम क्या", "क्या टाइम", "क्या समय", "समय क्या")
            if (timeQ && !cl.has(DATE)) out += c(CURRENT_TIME, 0.93)
            val dateQ = cl.has(DATE) && (cl.hasAny(WHICH, WHAT, TELL, HOW_MUCH, QUESTION) || cl.size <= 3)
            if (dateQ) out += c(CURRENT_DATE, 0.92, Entities(time = ctx.time.parse(cl.tokens)))
            val dayQ = cl.hasAny(DAY) && cl.hasAny(WHICH, WHAT, TELL) && !cl.has(DATE) && !cl.has(HOW_MUCH)
            if (dayQ) out += c(CURRENT_DAY, 0.9, Entities(time = ctx.time.parse(cl.tokens)))
        }
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object ConnectivityMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val target = when {
            cl.has(WIFI) -> ConnectivityTarget.WIFI
            cl.has(BLUETOOTH) -> ConnectivityTarget.BLUETOOTH
            cl.has(AIRPLANE) -> ConnectivityTarget.AIRPLANE
            cl.has(HOTSPOT) -> ConnectivityTarget.HOTSPOT
            cl.has(NFC) -> ConnectivityTarget.NFC
            cl.has(LOCATION) && !cl.hasAny(SHARE, SEND, ROUTE) -> ConnectivityTarget.LOCATION
            cl.has(DATA_USAGE) || (cl.has(MOBILE_DATA) && cl.has(HOW_MUCH)) -> return listOf(c(OPEN_SETTINGS, 0.88, Entities(settingsPage = SettingsPage.DATA_USAGE)))
            cl.has(MOBILE_DATA) -> ConnectivityTarget.MOBILE_DATA
            cl.has(INTERNET) && !cl.hasAny(SEARCH, WEB) -> ConnectivityTarget.INTERNET
            cl.has(VPN) -> return listOf(c(OPEN_SETTINGS, 0.88, Entities(settingsPage = SettingsPage.VPN)))
            cl.has(SIM) -> return listOf(c(OPEN_SETTINGS, 0.85, Entities(settingsPage = SettingsPage.SIM)))
            cl.has(NETWORK) && !cl.hasAny(HOW_MUCH) -> return listOf(c(OPEN_SETTINGS, 0.8, Entities(settingsPage = SettingsPage.MOBILE_NETWORK)))
            cl.has(CAST) -> return listOf(c(OPEN_SETTINGS, 0.85, Entities(settingsPage = SettingsPage.CAST)))
            else -> return emptyList()
        }
        val wantsChange = cl.hasAny(ON, OFF, START, CONNECT) || (cl.has(DO) && !cl.isQuestion) || cl.hasAny(WANT, NEED)
        val statusQ = cl.isQuery() || cl.hasAnyWord("चल रहा", "चल रही", "जुड़ा", "जुड़ा है", "कनेक्ट है", "है क्या", "on hai", "chal raha")
        val page = when (target) {
            ConnectivityTarget.WIFI -> SettingsPage.WIFI
            ConnectivityTarget.BLUETOOTH -> SettingsPage.BLUETOOTH
            ConnectivityTarget.AIRPLANE -> SettingsPage.AIRPLANE
            ConnectivityTarget.HOTSPOT -> SettingsPage.HOTSPOT
            ConnectivityTarget.NFC -> SettingsPage.NFC
            ConnectivityTarget.LOCATION -> SettingsPage.LOCATION
            ConnectivityTarget.MOBILE_DATA -> SettingsPage.MOBILE_NETWORK
            ConnectivityTarget.INTERNET -> SettingsPage.INTERNET_PANEL
            else -> SettingsPage.MAIN
        }
        return when {
            statusQ && (!cl.hasAny(ON, OFF, START) || ((cl.isQuestion || cl.has(QUESTION)) && cl.has(IS_ARE) && !cl.hasAny(DO, GIVE_AUX, PUT))) -> when (target) {
                ConnectivityTarget.WIFI -> listOf(c(WIFI_STATUS, 0.9))
                ConnectivityTarget.BLUETOOTH -> listOf(c(BLUETOOTH_STATUS, 0.9))
                ConnectivityTarget.INTERNET, ConnectivityTarget.MOBILE_DATA -> listOf(c(INTERNET_STATUS, 0.9))
                else -> listOf(c(OPEN_SETTINGS, 0.75, Entities(settingsPage = page)))
            }
            cl.has(SETTINGS) || (cl.has(OPEN) && !wantsChange) -> listOf(c(OPEN_SETTINGS, 0.92, Entities(settingsPage = page)))
            wantsChange -> listOf(c(CONNECTIVITY_CHANGE, 0.92, Entities(connectivity = target, desiredState = if (cl.has(OFF)) false else if (cl.hasAny(ON, START, CONNECT)) true else null, settingsPage = page)))
            else -> listOf(c(OPEN_SETTINGS, 0.7, Entities(settingsPage = page)))
        }
    }
}

// ------------------------------------------------------------------------------------------------
object SettingsMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val wantsSettings = cl.hasAny(SETTINGS, OPEN, CHANGE, DO, WANT, NEED, SET, BIG, SMALL, INCREASE, DECREASE, SHOW, WRONG, GO) ||
            (cl.has(SCREEN) && cl.has(OFF) && cl.has(FAST))
        if (!wantsSettings || cl.hasAny(SEARCH, YOUTUBE)) return emptyList()
        val page: SettingsPage? = when {
            cl.has(DEFAULT) && cl.has(ASSISTANT) -> SettingsPage.DEFAULT_ASSISTANT
            cl.has(DEFAULT) -> SettingsPage.DEFAULT_APPS
            cl.has(TEXT_SIZE) || (cl.has(FONT) && cl.hasAny(BIG, SMALL, INCREASE, DECREASE, SETTINGS, CHANGE, DO)) -> SettingsPage.FONT_SIZE
            cl.has(DARK_MODE) -> SettingsPage.DARK_MODE
            cl.has(NIGHT_LIGHT) -> SettingsPage.NIGHT_LIGHT
            cl.has(TIMEOUT) || (cl.has(SCREEN) && cl.has(OFF) && cl.hasAny(FAST, IS_ARE) && !cl.hasImperative()) -> SettingsPage.SCREEN_TIMEOUT
            cl.has(KEYBOARD) -> SettingsPage.KEYBOARD
            cl.has(LANGUAGE) && !cl.hasAny(SEARCH, KI_THAT) -> SettingsPage.LANGUAGE
            cl.has(LOCK) && !cl.has(PASSWORD) -> SettingsPage.SCREEN_LOCK
            cl.has(SECURITY) -> SettingsPage.SECURITY
            cl.has(PRIVACY) -> SettingsPage.PRIVACY
            cl.has(ACCESSIBILITY) -> SettingsPage.ACCESSIBILITY
            cl.hasAny(ZOOM, MAGNIFY) -> SettingsPage.ZOOM
            cl.has(PERMISSION) -> SettingsPage.APP_PERMISSIONS
            cl.has(NOTIFICATION) && KnownApps.find(cl.tokens) == null -> SettingsPage.NOTIFICATIONS
            cl.has(WALLPAPER) -> SettingsPage.WALLPAPER
            cl.has(PRINT) -> SettingsPage.PRINT
            cl.has(UPDATE) && !cl.has(APP_WORD) -> SettingsPage.SYSTEM_UPDATE
            cl.has(DISPLAY) || (cl.has(SCREEN) && cl.has(SETTINGS)) -> SettingsPage.DISPLAY
            cl.has(SOUND) || (cl.has(VOLUME) && cl.has(SETTINGS)) -> SettingsPage.SOUND
            cl.has(TTS_VOICE) -> SettingsPage.TTS
            (cl.has(DATE) || cl.has(TIME)) && (cl.hasAny(CHANGE, SETTINGS, WRONG) || cl.has("ठीक")) && !cl.hasAny(ALARM, TIMER, REMINDER, LEFT_REMAINING) -> SettingsPage.DATE_TIME
            cl.has(APP_WORD) && cl.has(SETTINGS) && KnownApps.find(cl.tokens) == null -> SettingsPage.APPS
            cl.has(DEVICE) && cl.has(INFO) || (cl.has(PHONE) && cl.has(INFO)) -> SettingsPage.DEVICE_INFO
            cl.has(SETTINGS) && KnownApps.find(cl.tokens) == null -> SettingsPage.MAIN
            else -> null
        }
        page ?: return emptyList()
        if (page == SettingsPage.MAIN && cl.has(OFF) && !cl.has(OPEN)) return emptyList()
        val strong = cl.has(SETTINGS) || cl.has(OPEN)
        val score = when {
            page == SettingsPage.MAIN -> if (cl.size <= 3 || !cl.hasAny(*AppsMatcher.objectConcepts.filter { it != SETTINGS }.toTypedArray())) 0.9 else 0.7
            strong -> 0.9
            else -> 0.82
        }
        return listOf(c(OPEN_SETTINGS, score, Entities(settingsPage = page)))
    }
}

// ------------------------------------------------------------------------------------------------
object AppsMatcher : Matcher {
    private val notAppQuery = setOf(OPEN, PLAY, START, ON, DO, GIVE_AUX, PLEASE, FILLER, MY, APP_WORD, KO, GEN, NOW, WANT,
        NEED, IS_ARE, PAR, MEIN, SHOW, PHONE, TIME)
    val objectConcepts = setOf(CAMERA, PHOTO, GALLERY, VIDEO, CALENDAR, ALARM, TIMER, STOPWATCH, REMINDER, NOTE, LIST,
        SETTINGS, CONTACT, DIALER, FLASHLIGHT, LIGHT, VOLUME, BRIGHTNESS, WIFI, BLUETOOTH, INTERNET, MOBILE_DATA, LOCATION,
        HOTSPOT, AIRPLANE, SONG, MUSIC, RADIO, FILE, PDF, DOCUMENT, DOWNLOADS, MAP, ROUTE, MESSAGE, EMAIL, CALL, BATTERY,
        STORAGE, WEBSITE, DND, SILENT, VIBRATE, LANGUAGE, KEYBOARD, DISPLAY, FONT, DARK_MODE, LOCK, SECURITY, ACCESSIBILITY,
        NOTIFICATION, PERMISSION, SCREEN, RINGTONE, NFC, VPN, SIM, ROTATION, TIMEOUT, POWER_SAVER, WALLPAPER, PRINT, CAST,
        PRIVACY, RELATION, EVENT, SELFIE, SCAN, QR, YOUTUBE, NEARBY, HOME, OFFICE, WEATHER, NEWS, NETWORK, DATA_USAGE, UPDATE,
        DATE, TIME, TTS_VOICE, ZOOM, MAGNIFY, DEFAULT, ASSISTANT, TEXT_SIZE, NIGHT_LIGHT, PASSWORD)

    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        val known = KnownApps.find(cl.tokens)
        val app = known?.first
        // Install / store search
        if (cl.has(INSTALL) || (cl.has(DOWNLOADS) && app != null && app.system == null)) {
            val q = app?.hindiName ?: Extract.cleanPhrase(Extract.residual(cl, emptySet(), Extract.FUNCTION + Extract.VERBS + setOf(INSTALL, APP_WORD, DOWNLOADS)))
            if (q.isNotBlank()) out += c(FIND_APP_IN_STORE, 0.9, Entities(appQuery = q))
        }
        if (cl.has(UNINSTALL) || (cl.has(DELETE) && app != null && app.system == null && (cl.hasAny(APP_WORD, PHONE, SE) || cl.size <= 3))) {
            out += c(UNINSTALL_APP, if (app != null) 0.9 else 0.6, Entities(appQuery = app?.key ?: appPhrase(cl)), missing = if (app == null && appPhrase(cl).isBlank()) "app" else null)
        }
        if (app != null && app.system == null && cl.hasAny(INFO, PERMISSION) && !cl.hasAny(SEND, KO, SEARCH, PLAY)) out += c(APP_INFO, 0.93, Entities(appQuery = app.key))
        if (app != null && app.system != SystemApp.SETTINGS && cl.has(SETTINGS)) {
            out += if (cl.has(NOTIFICATION)) c(APP_NOTIFICATION_SETTINGS, 0.9, Entities(appQuery = app.key))
            else c(APP_INFO, 0.93, Entities(appQuery = app.key))
        }
        if (app != null && cl.has(NOTIFICATION) && cl.hasAny(OFF, ON, CHANGE)) out += c(APP_NOTIFICATION_SETTINGS, 0.9, Entities(appQuery = app.key))
        if (app != null && app.system == null && cl.hasAny(INFO, SETTINGS, NOTIFICATION, PERMISSION) && !cl.hasAny(SEARCH, PLAY)) return out

        // "सेटिंग्स बंद कर दो", "यूट्यूब बंद करो", "यह ऐप बंद करो" → leave the app (home screen)
        if (cl.has(OFF) && !cl.has(NEGATION) && !cl.hasAny(NOTIFICATION, OPEN)) {
            val otherObjects = objectConcepts - setOf(SETTINGS, YOUTUBE)
            val thisApp = cl.has(APP_WORD) && (cl.hasAnyWord("यह", "ये", "इस", "इसे", "ye", "yeh", "is") || cl.size <= 3)
            val target = when {
                app != null && !cl.hasAny(*otherObjects.toTypedArray()) -> app.key
                cl.has(SETTINGS) && !cl.hasAny(*otherObjects.toTypedArray()) -> "settings"
                thisApp && !cl.hasAny(*otherObjects.toTypedArray()) -> "current"
                else -> null
            }
            if (target != null) { out += c(CLOSE_APP, 0.93, Entities(appQuery = target)); return out }
        }

        val opener = cl.hasAny(OPEN, START) || (cl.has(PLAY) && app != null && !cl.hasAny(SONG, MUSIC, VIDEO)) ||
            (cl.has(ON) && app != null) || (app != null && cl.size <= known.second.count() + 2 && !cl.hasAny(SEARCH, SEND, WRITE, KO, SHARE, INSTALL, UNINSTALL))
        if (!opener) return out
        if (app != null) {
            // An app name dominates generic object words ("गूगल मैप खोलो").
            val coverage = known.second.count().toDouble() / cl.size
            val hasOtherAction = cl.hasAny(SEARCH, SEND, WRITE, SHARE, ROUTE, NEARBY) || cl.payload != null
            if (!hasOtherAction) out += c(OPEN_APP, (0.88 + 0.07 * coverage).coerceAtMost(0.95), Entities(appQuery = app.key))
            else out += c(OPEN_APP, 0.65, Entities(appQuery = app.key))
            return out
        }
        // Unknown app name: residual words become the query, matched against installed apps later.
        if (cl.hasAny(*objectConcepts.toTypedArray())) return out
        val q = appPhrase(cl)
        if (q.isNotBlank() && q.split(' ').size <= 4) out += c(OPEN_APP, if (cl.has(APP_WORD)) 0.86 else 0.78, Entities(appQuery = q))
        return out
    }

    fun appPhrase(cl: Clause): String {
        val keep = cl.tokens.indices.filter { i -> cl.concepts[i].none { it in notAppQuery } && cl.concepts[i].none { it in Extract.VERBS } }
        if (keep.isEmpty()) return ""
        return Extract.cleanPhrase(keep.map { cl.tokenWord[it] }.toSortedSet().joinToString(" ") { cl.words[it].original })
    }
}

// ------------------------------------------------------------------------------------------------
object CallMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        if (cl.payload != null && cl.hasAny(WRITE, SEND, MESSAGE)) return out
        val deviceTopic = cl.hasAny(VOLUME, BRIGHTNESS, SILENT, VIBRATE, BATTERY, STORAGE, SETTINGS, LANGUAGE, MODEL, CHARGE,
            RAM, SCREEN, FLASHLIGHT, LIGHT, ANDROID, WIFI, BLUETOOTH, INTERNET, MOBILE_DATA, LOCK, RINGTONE, DND)
        val dialer = cl.has(DIALER) || (cl.has(NUMBER) && cl.has(CONNECT) && cl.has(WANT))
        val callWord = cl.has(CALL) || (cl.has(PHONE) && cl.hasAny(CONNECT, PUT)) || (cl.has(TALK) && cl.hasAny(DO, GIVE_AUX, NEED, WANT)) ||
            (cl.has(NUMBER) && cl.hasAny(CONNECT, PUT) && !cl.has(TELL)) || (cl.has(PHONE) && cl.has(DO) && cl.has(KO))
        val phone = HindiNumbers.phoneNumber(cl.tokens)
        val callByNumber = phone != null && cl.hasAny(PHONE, CALL, NUMBER) && cl.hasAny(DO, CONNECT, PUT, GIVE_AUX)
        val bareCall = cl.hasAny(PHONE, CALL) && cl.has(KO) && cl.size <= 4 && cl.lastIdx(KO) == cl.size - 2 &&
            cl.tokenHas(cl.size - 1, PHONE, CALL)
        // Tell number: "पापा का नंबर बताओ", "राहुल का मोबाइल नंबर क्या है"
        if (cl.has(NUMBER) && cl.hasAny(TELL, WHAT, SHOW, READ) && !cl.hasAny(CONNECT, PUT, SET, SAVE) && cl.has(GEN)) {
            val p = Extract.personBefore(cl, cl.idx(GEN))
            if (p != null) out += c(TELL_CONTACT_NUMBER, 0.9, Entities(contactQuery = p.name, relation = p.relation))
            return out
        }
        if (!callWord && !dialer && !callByNumber && !bareCall) return out
        if (deviceTopic && !cl.has(CALL)) return out
        if (cl.has(MESSAGE) || cl.has(EMAIL)) return out
        if (dialer && !cl.has(KO) && phone == null) { out += c(OPEN_DIALER, 0.96); return out }
        if (phone != null) {
            out += c(CALL_NUMBER, 0.93, Entities(phoneNumber = phone.first))
            return out
        }
        val post = when {
            cl.has(KO) -> cl.idx(KO)
            cl.has(SE) && cl.has(TALK) -> cl.idx(SE)
            cl.has(GEN) && cl.has(NUMBER) -> cl.idx(GEN)
            cl.has(PAR) && cl.has(NUMBER) -> -1
            else -> -1
        }
        val person = if (post > 0) Extract.personBefore(cl, post) else null
        if (person != null) {
            out += c(CALL_CONTACT, 0.92, Entities(contactQuery = person.name, relation = person.relation))
        } else if (cl.has(NUMBER) && cl.hasAnyWord("इस", "is", "यह")) {
            out += c(CALL_NUMBER, 0.75, missing = "phone_number")
        } else {
            out += c(CALL_CONTACT, 0.8, missing = "contact")
        }
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object ContactsMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        val rel = cl.tokens.firstNotNullOfOrNull { app.sahayak.engine.text.Lexicon.relationOf(it) }
        if (rel != null && cl.hasAny(SET, SELECT, CHANGE, SAVE) && cl.hasAny(NUMBER, CONTACT) && !cl.hasAny(CALL, CONNECT, MESSAGE)) {
            out += c(SET_RELATION_ALIAS, 0.9, Entities(relation = rel, contactQuery = cl.tokens.first { app.sahayak.engine.text.Lexicon.relationOf(it) != null }))
            return out
        }
        val phone = HindiNumbers.phoneNumber(cl.tokens)
        if ((cl.hasAny(SAVE, ADD, CREATE) || cl.has(NEW)) && cl.hasAny(CONTACT, NUMBER) && !cl.hasAny(LIST, NOTE)) {
            val name = cl.payload ?: run {
                val nameIdx = cl.tokens.indexOfFirst { it == "नाम" || it == "naam" || it == "name" }
                if (nameIdx > 0) cl.originalSpan(Extract.trim(cl, 0, nameIdx).first, nameIdx).takeIf { it.isNotBlank() }
                else if (cl.has(KO)) Extract.personBefore(cl, cl.idx(KO))?.name else null
            }
            out += c(ADD_CONTACT, 0.9, Entities(contactQuery = name?.let { Extract.cleanPhrase(it) }, phoneNumber = phone?.first))
        }
        if (cl.has(CONTACT) && cl.hasAny(SHOW, OPEN) && cl.has(GEN)) {
            val p = Extract.personBefore(cl, cl.idx(GEN))
            if (p != null) out += c(SHOW_CONTACT, 0.88, Entities(contactQuery = p.name, relation = p.relation))
        }
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object MessagingMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val app = KnownApps.find(cl.tokens)?.first
        val whatsapp = app?.key == "whatsapp"
        val email = cl.has(EMAIL) || app?.key == "gmail"
        val msgWord = cl.hasAny(MESSAGE, SMS) || whatsapp || email
        val writeSend = cl.hasAny(WRITE, SEND)
        if (!(msgWord && (writeSend || cl.payload != null || cl.has(KO))) && !(writeSend && cl.payload != null && cl.has(KO))) {
            if (cl.has(SHARE) && cl.payload != null) return listOf(c(SHARE_TEXT, 0.85, Entities(text = cl.payload)))
            if (whatsapp && cl.has(CHAT) && (cl.has(KO) || cl.has(SE))) {
                val p = Extract.personBefore(cl, if (cl.has(SE)) cl.idx(SE) else cl.idx(KO))
                if (p != null) return listOf(c(SEND_WHATSAPP, 0.82, Entities(contactQuery = p.name, relation = p.relation)))
            }
            return emptyList()
        }
        if (msgWord && cl.hasAny(READ, LISTEN) && cl.payload == null) return emptyList()
        if (cl.has(PHOTO) || cl.has(FILE)) return emptyList()
        val intent = when { email -> SEND_EMAIL; whatsapp -> SEND_WHATSAPP; else -> SEND_SMS }
        val phone = HindiNumbers.phoneNumber(cl.tokens)
        val post = if (cl.has(KO)) cl.idx(KO) else -1
        val person = if (post > 0) Extract.personBefore(cl, post) else null
        // Body: dictated after "कि", otherwise words after the write/send verb.
        var body = cl.payload
        if (body == null) {
            val v = cl.concepts.indexOfLast { it.contains(WRITE) || it.contains(SEND) }
            if (v >= 0) {
                var start = v + 1
                while (start < cl.size && cl.concepts[start].any { it in setOf(GIVE_AUX, DO, PLEASE, FILLER) }) start++
                if (start < cl.size) body = cl.originalSpan(start, cl.size).ifBlank { null }
            }
        }
        val e = Entities(contactQuery = person?.name, relation = person?.relation, phoneNumber = phone?.first, text = body)
        val missing = when {
            person == null && phone == null -> "recipient"
            body == null && intent != SEND_WHATSAPP -> "text"
            else -> null
        }
        return listOf(c(intent, if (msgWord) 0.93 else 0.82, e, missing))
    }
}

// ------------------------------------------------------------------------------------------------
object AlarmMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        if (!cl.has(ALARM) && !cl.has(WAKE)) return emptyList()
        if (cl.has(VOLUME)) return emptyList()
        if (cl.has(SNOOZE)) return listOf(c(SNOOZE_ALARM, 0.9))
        val t = ctx.time.parse(cl.tokens)
        val wantsList = cl.hasAny(SHOW, ALL, WHICH, OPEN) || (cl.has(MY) && !cl.hasAny(PUT, SET, WAKE)) ||
            (cl.isQuery() && !cl.hasAny(PUT, SET, WAKE, DO))
        if (cl.hasAny(OFF, DELETE, CANCEL, STOP_VERB) && cl.has(ALARM)) return listOf(c(DISMISS_ALARM, 0.88, Entities(time = t.takeIf { it.hasAnything })))
        if (wantsList && !t.hasAnything) return listOf(c(SHOW_ALARMS, 0.9))
        if (wantsList && cl.isQueryOnly()) return listOf(c(SHOW_ALARMS, 0.85))
        val label = cl.payload ?: labelFor(cl)
        val e = Entities(time = t, label = label)
        val hasTime = t.dateTime != null || t.amPmOptions != null || t.clock != null
        return if (hasTime) listOf(c(SET_ALARM, 0.94, e)) else listOf(c(SET_ALARM, 0.85, e, missing = "time"))
    }

    private fun labelFor(cl: Clause): String? {
        val i = cl.tokens.indexOfFirst { it == "लिए" || it == "liye" }
        if (i < 2) return null
        val r = Extract.trim(cl, 0, i - 1)
        return cl.originalSpan(r.first, r.last + 1).takeIf { it.isNotBlank() && it.split(' ').size <= 5 }
    }
}

// ------------------------------------------------------------------------------------------------
object TimerMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        if (cl.has(STOPWATCH)) {
            out += when {
                cl.hasAnyWord("रीसेट", "reset", "जीरो", "शून्य") || cl.has(DELETE) -> c(RESET_STOPWATCH, 0.9)
                cl.hasAny(OFF, STOP_VERB, PAUSE, CANCEL) -> c(STOP_STOPWATCH, 0.9)
                cl.isQuery() || cl.has(SHOW) -> c(STOPWATCH_STATUS, 0.88)
                else -> c(START_STOPWATCH, 0.9)
            }
            return out
        }
        val timerWord = cl.has(TIMER)
        val remainingQ = cl.has(LEFT_REMAINING) && cl.hasAny(TIME, HOW_MUCH) && !cl.hasAny(BATTERY, STORAGE, CHARGE)
        if (!timerWord) {
            if (remainingQ) out += c(TIMER_STATUS, 0.82)
            return out
        }
        if (cl.has(CLOCK) || cl.hasAnyWord("घड़ी वाले", "सिस्टम")) { out += c(SHOW_SYSTEM_TIMERS, 0.85); return out }
        val dur = ctx.time.parseDuration(cl.tokens)
        when {
            cl.hasAny(CANCEL, DELETE) || (cl.has(OFF) && !cl.has(PAUSE)) -> out += c(CANCEL_TIMER, 0.92, Entities(label = timerLabel(cl)))
            cl.has(PAUSE) && !cl.has(RESUME) -> out += c(PAUSE_TIMER, 0.9)
            cl.has(RESUME) || (cl.has(REPEAT) && cl.hasAny(START, PLAY, ON)) -> out += c(RESUME_TIMER, 0.9)
            remainingQ || (cl.isQuery() && dur == null) || (cl.has(SHOW) && dur == null) -> out += c(TIMER_STATUS, 0.9)
            dur != null && cl.hasAny(CHANGE, INCREASE) && !cl.hasAny(PUT, START) ->
                out += c(MODIFY_TIMER, 0.85, Entities(duration = dur.first, label = if (cl.has(INCREASE)) "add" else "set"))
            dur != null -> out += c(START_TIMER, 0.95, Entities(duration = dur.first, label = timerLabel(cl)))
            else -> out += c(START_TIMER, 0.82, missing = "duration")
        }
        return out
    }

    private fun timerLabel(cl: Clause): String? {
        val i = cl.tokens.indexOfFirst { it == "लिए" || it == "liye" || it == "for" }
        if (i < 2) return null
        val r = Extract.trim(cl, 0, i - 1)
        if (r.isEmpty()) return null
        return cl.originalSpan(r.first, r.last + 1).takeIf { it.isNotBlank() && it.split(' ').size <= 4 }
    }
}

// ------------------------------------------------------------------------------------------------
object ReminderMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        if (!cl.hasAny(REMIND, REMINDER)) return emptyList()
        if (cl.has(REMINDER) && cl.hasAny(DELETE, CANCEL, OFF)) return listOf(c(DELETE_REMINDER, 0.9, Entities(all = cl.has(ALL))))
        val listQ = (cl.has(REMINDER) && (cl.hasAny(SHOW, ALL, WHICH, OPEN, TELL, READ) || cl.isQuery())) ||
            (cl.has(REMIND) && cl.has(WHAT) && cl.isQuery() && !cl.has(KI_THAT))
        val t = ctx.time.parse(cl.tokens)
        if (listQ && !t.hasAnything) return listOf(c(LIST_REMINDERS, 0.9))
        if (listQ && cl.isQueryOnly()) return listOf(c(LIST_REMINDERS, 0.85, Entities(time = t)))
        val text = cl.payload ?: reminderText(cl, t.consumed)
        val t2 = if (t.dateTime == null && t.amPmOptions == null && t.date != null)
            t.copy(dateTime = t.date.atTime(9, 0), date = null, dayPartDefaulted = true) else t
        val hasTime = t2.dateTime != null || t2.amPmOptions != null || t2.recurrence != null
        val missing = when {
            text == null -> "text"
            !hasTime -> "time"
            else -> null
        }
        return listOf(c(CREATE_REMINDER, if (missing == null) 0.94 else 0.86, Entities(text = text, time = t2), missing))
    }
}

// ------------------------------------------------------------------------------------------------
private fun reminderText(cl: Clause, consumed: Set<Int>): String? {
    val r = cl.idx(REMIND).let { if (it < 0) cl.idx(REMINDER) else it }
    val stop = setOf(MY, PLEASE, FILLER, NOW, REMIND, REMINDER, SET, PUT, CREATE)
    fun span(from: Int, to: Int): String? {
        val keep = (from until to).filter { it !in consumed }
        if (keep.isEmpty()) return null
        var a = 0; var b = keep.size
        while (a < b && cl.concepts[keep[a]].any { it in stop }) a++
        while (b > a && cl.concepts[keep[b - 1]].any { it in stop }) b--
        if (a >= b) return null
        val words = keep.subList(a, b).map { cl.tokenWord[it] }.toSortedSet()
        return Extract.cleanPhrase(words.joinToString(" ") { cl.words[it].original.trimEnd(',', '।', '.', '?', '!') }).ifBlank { null }
    }
    if (r < 0) return null
    // phrase after the reminder words ("याद दिलाना दवाई लेने का") when nothing precedes
    var after = r
    while (after < cl.size && cl.concepts[after].any { it in stop || it == GIVE_AUX || it == DO }) after++
    return span(0, r) ?: span(after, cl.size)
}

object CalendarMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        if (!cl.hasAny(EVENT, CALENDAR)) return emptyList()
        val t = ctx.time.parse(cl.tokens)
        val add = cl.hasAny(PUT, SET, ADD, CREATE, SAVE) || (cl.has(DO) && cl.has(EVENT) && t.hasAnything)
        if (add && cl.has(EVENT)) {
            val title = cl.payload ?: Extract.cleanPhrase(Extract.residual(cl, t.consumed,
                setOf(PUT, SET, ADD, CREATE, SAVE, DO, GIVE_AUX, PLEASE, FILLER, MY, CALENDAR, MEIN, NOW)))
            val hasTime = t.dateTime != null || t.amPmOptions != null || t.date != null
            return listOf(c(CREATE_EVENT, 0.92, Entities(text = title.ifBlank { null }, time = t), missing = if (!hasTime) "time" else null))
        }
        if (cl.hasAny(OPEN, SHOW, WHAT, TELL) || cl.isQuery() || cl.has(CALENDAR))
            return listOf(c(OPEN_CALENDAR, 0.94, Entities(time = t)))
        return emptyList()
    }
}

// ------------------------------------------------------------------------------------------------
object CameraMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        if (cl.hasAny(YOUTUBE, SEARCH)) return emptyList()
        val out = ArrayList<Candidate>()
        if (cl.has(SELFIE)) return listOf(c(TAKE_SELFIE, 0.92))
        if (cl.hasAny(PHOTO) && cl.hasAny(SHARE, SEND)) return listOf(c(SHARE_PHOTO, 0.88))
        if (cl.has(GALLERY) || (cl.has(PHOTO) && cl.hasAny(SHOW, OPEN) && !cl.has(CAPTURE))) return listOf(c(OPEN_GALLERY, 0.92))
        if (cl.has(VIDEO) && (cl.hasAny(CREATE, RECORD, CAPTURE, START) || cl.has(CAMERA))) return listOf(c(RECORD_VIDEO, 0.9))
        if (cl.has(PHOTO) && (cl.hasAny(CAPTURE, CREATE, DO, NEED, WANT) || cl.has(CAMERA))) return listOf(c(TAKE_PHOTO, 0.9))
        if (cl.has(CAMERA)) out += c(OPEN_CAMERA, if (cl.hasAny(OPEN, START, ON, DO, PLAY)) 0.93 else 0.82)
        if (cl.hasAny(SCAN, QR)) out += c(OPEN_CAMERA, 0.7, Entities(label = "scan"))
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object MediaMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        val mediaWord = cl.hasAny(SONG, MUSIC, RADIO, MEDIA_STREAM)
        if (cl.has(YOUTUBE) && cl.hasAny(SEARCH, PLAY, SHOW) && !cl.hasAny(INSTALL, SETTINGS, NOTIFICATION) && !(cl.has(INFO) && !cl.hasAny(SEARCH, PLAY))) {
            val q = query(cl, setOf(YOUTUBE))
            if (q.isNotBlank()) {
                val generic = q.lowercase() in setOf("गाने", "गाना", "gaane", "gane", "songs", "music")
                val play = cl.has(PLAY) && !cl.has(SEARCH) && !generic
                out += c(if (play) PLAY_MUSIC else YOUTUBE_SEARCH, 0.93, Entities(query = q))
            }
            return out
        }
        if (mediaWord || cl.size <= 3) {
            when {
                cl.has(PAUSE) || (mediaWord && cl.has(OFF)) -> out += c(MEDIA_PAUSE, if (mediaWord) 0.9 else 0.7)
                cl.has(NEXT) && (mediaWord || cl.size <= 2) -> out += c(MEDIA_NEXT, if (mediaWord) 0.9 else 0.7)
                cl.has(PREVIOUS) && (mediaWord || cl.size <= 2) -> out += c(MEDIA_PREVIOUS, if (mediaWord) 0.9 else 0.7)
                cl.has(RESUME) || (mediaWord && cl.has(REPEAT) && cl.has(PLAY)) -> out += c(MEDIA_RESUME, 0.88)
            }
        }
        if (out.isNotEmpty()) return out
        if (mediaWord && cl.hasAny(PLAY, PUT, SEARCH, START, WANT, NEED, LISTEN)) {
            val q = query(cl, emptySet())
            val bare = cl.concepts.all { s -> s.any { it in setOf(SONG, MUSIC, PLAY, PUT, DO, GIVE_AUX, PLEASE, FILLER, MY, START, ANY_RADIO) } }
            out += if (bare) c(MEDIA_RESUME, 0.75, Entities(label = "play_any")) else c(PLAY_MUSIC, 0.92, Entities(query = q))
        }
        return out
    }
    private val ANY_RADIO = RADIO

    fun query(cl: Clause, dropLeading: Set<Concept>): String {
        var from = 0
        // skip "यूट्यूब पर", "गूगल पर"
        val anchor = cl.concepts.indexOfFirst { s -> s.any { it in dropLeading } }
        if (anchor >= 0) {
            from = anchor + 1
            while (from < cl.size && cl.concepts[from].any { it in setOf(PAR, MEIN, SE, GEN) }) from++
        }
        val end = Extract.trailingVerbStart(cl)
        if (end <= from) {
            // Everything after the anchor is a verb phrase ("यूट्यूब चला दो") → no query.
            // Leading-verb order ("ढूँढो यूट्यूब पर X") is handled when the anchor precedes content.
            val restAllVerbs = (from until cl.size).all { i -> cl.concepts[i].any { it in Extract.VERBS || it in Extract.FUNCTION } }
            return if (restAllVerbs) "" else Extract.cleanPhrase(cl.originalSpan(from, cl.size))
        }
        val r = Extract.trim(cl, from, end)
        if (r.isEmpty()) return ""
        return Extract.cleanPhrase(cl.originalSpan(r.first, r.last + 1))
    }
}

// ------------------------------------------------------------------------------------------------
object SearchMatcher : Matcher {
    private val sites = mapOf(
        "रेलवे" to "https://www.irctc.co.in", "आईआरसीटीसी" to "https://www.irctc.co.in", "irctc" to "https://www.irctc.co.in",
        "आधार" to "https://uidai.gov.in", "aadhaar" to "https://uidai.gov.in", "पासपोर्ट" to "https://www.passportindia.gov.in",
        "इनकम टैक्स" to "https://www.incometax.gov.in", "आयकर" to "https://www.incometax.gov.in", "पैन" to "https://www.incometax.gov.in",
        "डिजिलॉकर" to "https://www.digilocker.gov.in", "उमंग" to "https://web.umang.gov.in", "पीएम किसान" to "https://pmkisan.gov.in",
        "किसान" to "https://pmkisan.gov.in", "ईपीएफ" to "https://www.epfindia.gov.in", "पीएफ" to "https://www.epfindia.gov.in",
        "विकिपीडिया" to "https://hi.wikipedia.org", "wikipedia" to "https://hi.wikipedia.org", "भारत सरकार" to "https://www.india.gov.in",
        "चुनाव आयोग" to "https://voters.eci.gov.in", "वोटर" to "https://voters.eci.gov.in", "राशन" to "https://nfsa.gov.in",
        "आयुष्मान" to "https://beneficiary.nha.gov.in",
    ).mapKeys { app.sahayak.engine.text.TextNormalizer.key(it.key) }
    private val domain = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)*\\.(com|in|org|net|gov\\.in|co\\.in|nic\\.in|edu|io)(/\\S*)?$", RegexOption.IGNORE_CASE)

    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        cl.words.firstOrNull { domain.matches(it.original.trimEnd('.', '।')) }?.let {
            out += c(OPEN_WEBSITE, 0.92, Entities(website = "https://" + it.original.trimEnd('.', '।').lowercase().removePrefix("https://").removePrefix("http://")))
            return out
        }
        if (cl.has(WEBSITE) && cl.hasAny(OPEN, SHOW, GO, SEARCH)) {
            val joined = cl.tokens.joinToString(" ")
            val hit = sites.entries.firstOrNull { (k, _) -> joined.contains(k) }
            if (hit != null) out += c(OPEN_WEBSITE, 0.9, Entities(website = hit.value))
            else out += c(WEB_SEARCH, 0.8, Entities(query = MediaMatcher.query(cl, emptySet()).let { if (it.contains("वेबसाइट")) it else "$it आधिकारिक वेबसाइट" }))
            return out
        }
        val app = KnownApps.find(cl.tokens)?.first
        if (app != null && app.key in setOf("amazon", "flipkart", "meesho") && cl.hasAny(SEARCH, SHOW, SHOP)) {
            val q = MediaMatcher.query(cl, setOf()).let { strip(it, app.aliases) }
            out += c(SHOPPING_SEARCH, 0.92, Entities(query = q.ifBlank { null }, shopSite = app.key), missing = if (q.isBlank()) "query" else null)
            return out
        }
        if (app != null && app.key == "playstore" && cl.has(SEARCH)) {
            val q = strip(MediaMatcher.query(cl, setOf()), app.aliases)
            if (q.isNotBlank()) out += c(FIND_APP_IN_STORE, 0.9, Entities(appQuery = q))
            return out
        }
        val searchy = cl.has(SEARCH) || (cl.has(GOOGLE) && cl.has(DO) && (app == null || app.key == "google")) || (cl.hasAny(WEATHER, NEWS) && (cl.isQuery() || cl.hasAny(TELL, SHOW)))
        if (!searchy) return out
        if (cl.hasAny(YOUTUBE, NOTE, CONTACT, FILE, PDF, DOCUMENT)) return out
        if (cl.has(NEARBY)) return out
        val anchor = setOf(GOOGLE, WEB)
        var q = MediaMatcher.query(cl, anchor)
        if (q.isBlank()) q = strip(MediaMatcher.query(cl, emptySet()), listOf("गूगल पर", "गूगल में", "गूगल", "google par", "google"))
        if (q.isBlank() && cl.hasAny(WEATHER, NEWS)) q = cl.originalText
        if (q.isBlank()) return listOf(c(WEB_SEARCH, 0.7, missing = "query"))
        out += c(WEB_SEARCH, if (cl.has(GOOGLE)) 0.92 else 0.84, Entities(query = q))
        return out
    }

    private fun strip(q: String, aliases: List<String>): String {
        var s = q
        for (a in aliases.sortedByDescending { it.length }) s = s.replace(a, "", ignoreCase = true)
        return Extract.cleanPhrase(s.replace(Regex("\\s+"), " ").trim())
    }
}

// ------------------------------------------------------------------------------------------------
object MapsMatcher : Matcher {
    private val placeTypes = listOf("अस्पताल", "हॉस्पिटल", "दवाखाना", "मेडिकल", "दवाई की दुकान", "केमिस्ट", "पेट्रोल पंप", "पेट्रोल", "सीएनजी",
        "एटीएम", "बैंक", "होटल", "ढाबा", "रेस्टोरेंट", "मंदिर", "मस्जिद", "गुरुद्वारा", "चर्च", "स्टेशन", "रेलवे स्टेशन", "बस स्टैंड",
        "बस अड्डा", "पुलिस स्टेशन", "थाना", "स्कूल", "कॉलेज", "पार्क", "बाजार", "मार्केट", "डाकघर", "पोस्ट ऑफिस", "दुकान", "क्लिनिक",
        "डॉक्टर", "एयरपोर्ट", "हवाई अड्डा", "मॉल", "सिनेमा", "गैस एजेंसी", "hospital", "atm", "petrol pump", "bank", "hotel", "restaurant",
        "temple", "station", "bus stand", "police station", "pharmacy", "medical store", "school", "market")
        .map { app.sahayak.engine.text.TextNormalizer.key(it) }

    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        val text = cl.tokens.joinToString(" ")
        val placeType = placeTypes.firstOrNull { pt -> " $text ".contains(" $pt ") }
        if (cl.has(ROUTE) || (cl.has(GO) && cl.hasAny(HOW, WANT, NEED, IS_ARE) && !cl.hasAny(SETTINGS))) {
            val hi = cl.tokens.indexOfFirst { it == "घर" || it == "ghar" || it == "home" }
            if (hi >= 0 && (hi == 0 || cl.tokens[hi - 1] !in setOf("के", "की", "का", "ke", "ki", "ka")))
                return listOf(c(NAVIGATE_SAVED_PLACE, 0.9, Entities(savedPlace = SavedPlace.HOME)))
            val oi = cl.idx(OFFICE)
            if (oi >= 0 && (oi == 0 || cl.tokens[oi - 1] !in setOf("के", "की", "का")) && cl.tokens.getOrNull(oi) in setOf("ऑफिस", "दफ्तर", "office", "daftar"))
                return listOf(c(NAVIGATE_SAVED_PLACE, 0.85, Entities(savedPlace = SavedPlace.OFFICE)))
            val end = listOf(cl.idx(ROUTE), cl.idx(GO)).filter { it >= 0 }.minOrNull() ?: cl.size
            val r = Extract.trim(cl, 0, end)
            // strip trailing "तक"
            val dest = Extract.cleanPhrase(cl.originalSpan(r.first, r.last + 1).removeSuffix(" तक"))
            if (dest.isNotBlank() && !(placeType != null && cl.has(NEARBY))) return listOf(c(NAVIGATE, 0.92, Entities(place = dest)))
            if (placeType == null) return listOf(c(NAVIGATE, 0.75, missing = "place"))
        }
        if (cl.has(NEARBY) && (placeType != null || cl.hasAny(SEARCH, SHOW, WHERE))) {
            val q = placeType ?: MediaMatcher.query(cl, setOf(NEARBY))
            if (q.isNotBlank()) return listOf(c(FIND_NEARBY, 0.92, Entities(query = q)))
        }
        if (placeType != null && cl.hasAny(SEARCH, SHOW, WHERE)) {
            return listOf(c(FIND_PLACE, 0.88, Entities(query = MediaMatcher.query(cl, setOf(MAP)))))
        }
        if (cl.has(MAP) && cl.hasAny(SEARCH, SHOW) && KnownApps.find(cl.tokens) != null) {
            val q = MediaMatcher.query(cl, setOf(MAP))
            if (q.isNotBlank()) out += c(FIND_PLACE, 0.9, Entities(query = q))
        }
        return out
    }
}

// ------------------------------------------------------------------------------------------------
object NotesMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val out = ArrayList<Candidate>()
        val list = cl.has(LIST)
        val note = cl.has(NOTE)
        if (!list && !note) {
            // "लिख लो कि ..." / "याद रखो कि" without a recipient is a note
            if (cl.payload != null && cl.hasAny(WRITE, SAVE) && !cl.hasAny(KO, MESSAGE, SMS, EMAIL) && KnownApps.find(cl.tokens) == null)
                out += c(CREATE_NOTE, 0.85, Entities(text = cl.payload))
            return out
        }
        if (list) {
            val listName = listName(cl)
            when {
                cl.has(ADD) || (cl.has(WRITE) && cl.has(MEIN)) -> {
                    val items = items(cl)
                    out += c(ADD_TO_LIST, if (items.isEmpty()) 0.8 else 0.93, Entities(items = items.ifEmpty { null }, label = listName), missing = if (items.isEmpty()) "items" else null)
                }
                cl.has(ALL) && cl.hasAny(DELETE, CANCEL) || cl.hasAnyWord("साफ") -> out += c(CLEAR_LIST, 0.9, Entities(label = listName))
                cl.hasAny(DELETE, COMPLETE) -> {
                    val items = items(cl)
                    out += c(CHECK_LIST_ITEM, 0.88, Entities(items = items.ifEmpty { null }, label = listName), missing = if (items.isEmpty()) "items" else null)
                }
                cl.hasAny(SHOW, READ, TELL, OPEN) || cl.isQuery() || cl.size <= 3 -> out += c(SHOW_LIST, 0.9, Entities(label = listName))
                cl.has(CREATE) -> out += c(SHOW_LIST, 0.75, Entities(label = listName))
            }
            return out
        }
        when {
            cl.hasAny(DELETE) -> out += c(DELETE_NOTE, 0.9, Entities(all = cl.has(ALL), query = cl.payload))
            cl.has(SEARCH) -> {
                val q = cl.payload ?: MediaMatcher.query(cl, setOf(NOTE))
                out += c(SEARCH_NOTES, 0.88, Entities(query = q.ifBlank { null }), missing = if (q.isBlank()) "query" else null)
            }
            cl.hasAny(CREATE, WRITE, SAVE, DO, PUT) && !cl.hasAny(SHOW, READ) -> {
                val text = cl.payload ?: run {
                    val v = cl.concepts.indexOfLast { it.any { c -> c in setOf(CREATE, WRITE, SAVE, DO, PUT) } }
                    var s = v + 1
                    while (s < cl.size && cl.concepts[s].any { it in setOf(GIVE_AUX, DO, PLEASE, FILLER) }) s++
                    if (s < cl.size) cl.originalSpan(s, cl.size) else null
                }
                out += c(CREATE_NOTE, 0.92, Entities(text = text), missing = if (text.isNullOrBlank()) "text" else null)
            }
            cl.hasAny(LAST, READ) && !cl.has(ALL) -> out += c(READ_LAST_NOTE, 0.88)
            else -> out += c(SHOW_NOTES, 0.88)
        }
        return out
    }

    private fun listName(cl: Clause): String {
        val i = cl.idx(LIST)
        val tok = cl.tokens.getOrNull(i - 2)
        return when {
            cl.hasAnyWord("खरीदारी", "शॉपिंग", "सामान", "बाजार", "shopping", "kirana", "किराना") -> "खरीदारी"
            cl.hasAnyWord("काम", "टूडू", "todo", "करने") -> "काम"
            tok != null && cl.tokens.getOrNull(i - 1) in setOf("की", "का", "के") && !Extract.FUNCTION.any { it in cl.concepts[i - 2] } -> cl.words[cl.tokenWord[i - 2]].original
            else -> "खरीदारी"
        }
    }

    /** "लिस्ट में दूध और ब्रेड जोड़ दो" → [दूध, ब्रेड]. */
    private fun items(cl: Clause): List<String> {
        val src = cl.payload ?: run {
            val li = cl.lastIdx(LIST)
            val vi = (li + 1 until cl.size).firstOrNull { i -> cl.concepts[i].any { c -> c in setOf(ADD, WRITE, DELETE, COMPLETE) } }
                ?: cl.concepts.indexOfLast { it.any { c -> c in setOf(ADD, WRITE, DELETE, COMPLETE) } }
            val (from, to) = if (vi > li) {
                var f = li + 1
                while (f < cl.size && cl.concepts[f].any { it in setOf(MEIN, SE, PAR, GEN) }) f++
                f to vi
            } else {
                // items before "लिस्ट में": "दूध और ब्रेड लिस्ट में जोड़ दो"
                0 to (li - 0).let { var e = li; if (e > 0 && cl.concepts[e - 1].any { it in setOf(GEN) }) e = (e - 2).coerceAtLeast(0); e }
            }
            if (to <= from) return emptyList()
            cl.originalSpan(from, to)
        }
        return src.split(Regex("\\s*(,|।|\\bऔर\\b|\\baur\\b|\\band\\b|\\bतथा\\b)\\s*"))
            .flatMap { it.split(" और ") }
            .map { Extract.cleanPhrase(it.trim()) }
            .filter { it.isNotBlank() && it !in setOf("लिस्ट", "सूची", "list") }
            .take(20)
    }
}

// ------------------------------------------------------------------------------------------------
object CalcMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        if (cl.payload != null) return emptyList()
        if (cl.hasAny(TIMER, ALARM, REMIND, VOLUME, BRIGHTNESS, CALL, PHONE, MESSAGE, LIST, NOTE)) return emptyList()
        val conv = UnitConverter.convert(cl.tokens)
        if (conv != null && (cl.hasAny(CONVERT, HOW_MUCH, EQUALS, TELL) || cl.isQuestion))
            return listOf(c(CONVERT_UNIT, 0.93, Entities(conversion = conv)))
        val r = Calculator.evaluate(cl.tokens, cl.concepts) ?: return emptyList()
        val signal = cl.hasAny(CALC_WORD, HOW_MUCH, EQUALS, PLUS, MINUS, TIMES, DIVIDE, PERCENT, DISCOUNT, GST, TAX, SQUARE, ROOT, TELL) ||
            cl.isQuestion || cl.hasAny(ADD)
        if (!signal) return emptyList()
        return listOf(c(CALCULATE, 0.94, Entities(calc = r)))
    }
}

// ------------------------------------------------------------------------------------------------
object FilesMatcher : Matcher {
    override fun match(cl: Clause, ctx: MatchContext): List<Candidate> {
        val fileish = cl.hasAny(FILE, PDF, DOCUMENT, DOWNLOADS)
        if (!fileish) return emptyList()
        if (KnownApps.find(cl.tokens)?.first?.let { it.system == null } == true && cl.hasAny(DOWNLOADS, INSTALL)) return emptyList()
        if (cl.hasAny(SHARE, SEND)) return listOf(c(SHARE_FILE, 0.88))
        if (cl.has(DOWNLOADS) && !cl.has(INSTALL)) return listOf(c(OPEN_DOWNLOADS, 0.9))
        if (cl.has(PDF)) return listOf(c(OPEN_PDF, 0.9))
        return listOf(c(OPEN_FILES, if (cl.hasAny(OPEN, SHOW, SEARCH)) 0.88 else 0.75))
    }
}

object AllMatchers {
    val list: List<Matcher> = listOf(
        PolicyMatcher, AssistantMatcher, FlashlightMatcher, AudioMatcher, DisplayMatcher, DeviceInfoMatcher,
        ConnectivityMatcher, SettingsMatcher, AppsMatcher, CallMatcher, ContactsMatcher, MessagingMatcher, AlarmMatcher,
        TimerMatcher, ReminderMatcher, CalendarMatcher, CameraMatcher, MediaMatcher, SearchMatcher, MapsMatcher,
        NotesMatcher, CalcMatcher, FilesMatcher,
    )
}
