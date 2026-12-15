package app.sahayak.capabilities

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import app.sahayak.data.AliasRepository
import app.sahayak.data.AssistantSettings
import app.sahayak.data.ListsRepository
import app.sahayak.data.NotesRepository
import app.sahayak.data.RelationAlias
import app.sahayak.engine.ChoiceOption
import app.sahayak.engine.Command
import app.sahayak.engine.intent.AudioStream
import app.sahayak.engine.intent.ConnectivityTarget
import app.sahayak.engine.intent.IntentType
import app.sahayak.engine.intent.IntentType.*
import app.sahayak.engine.intent.SavedPlace
import app.sahayak.engine.intent.SettingsPage
import app.sahayak.engine.intent.Step
import app.sahayak.engine.matching.KnownApps
import app.sahayak.engine.matching.NameMatcher
import app.sahayak.engine.number.HindiNumbers
import app.sahayak.engine.result.ErrorCode
import app.sahayak.engine.result.ExecutionResult
import app.sahayak.engine.result.ExecutionStatus
import app.sahayak.engine.result.Replies
import app.sahayak.engine.time.HindiTimeParser
import app.sahayak.engine.time.Recurrence
import app.sahayak.platform.AlarmScheduler
import app.sahayak.platform.Notifications
import app.sahayak.platform.Precision
import app.sahayak.platform.ReminderService
import app.sahayak.platform.TimerService
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Locale

/**
 * Executes policy-approved commands with public Android APIs and documented intents.
 * The returned [ExecutionResult] status is truthful: VERIFIED only when the effect was read
 * back, DELEGATED when another app must finish it, USER_ACTION_REQUIRED when Android requires
 * the user to act in a settings screen.
 */
class CommandExecutor(
    private val context: Context,
    private val device: DeviceControls,
    private val apps: AppResolver,
    private val contacts: ContactsResolver,
    private val notes: NotesRepository,
    private val lists: ListsRepository,
    private val aliases: AliasRepository,
    private val reminders: ReminderService,
    private val timers: TimerService,
    private val scheduler: AlarmScheduler,
    private val timeParser: HindiTimeParser,
    private val newCommand: (IntentType, app.sahayak.engine.intent.Entities, String) -> Command,
) {
    var host: UiHost? = null
    // A reply to an old lookup must not launch YouTube over a newer request.
    private val playbackGeneration = java.util.concurrent.atomic.AtomicLong()
    fun invalidatePlaybackLookup() { playbackGeneration.incrementAndGet() }

    private fun ok(msg: String) = Outcome.Done(ExecutionResult.verified(msg))
    private fun okUnverified(msg: String) = Outcome.Done(ExecutionResult.unverified(msg))
    private fun delegated(msg: String) = Outcome.Done(ExecutionResult.delegated(msg))
    private fun userAction(msg: String) = Outcome.Done(ExecutionResult.userAction(msg))
    private fun fail(msg: String, code: ErrorCode = ErrorCode.EXECUTION_FAILED, diag: String? = null) = Outcome.Done(ExecutionResult.failed(msg, code, diag))
    private fun unsupported(msg: String, code: ErrorCode = ErrorCode.CAPABILITY_UNAVAILABLE) = Outcome.Done(ExecutionResult.unsupported(msg, code))
    private fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    private fun start(i: Intent): Boolean = context.tryStart(i)
    private fun startAny(vararg intents: Intent?): Boolean = intents.filterNotNull().any { start(it) }

    suspend fun execute(cmd: Command, s: AssistantSettings): Outcome = try {
        run(cmd, s)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: SecurityException) {
        fail("Android ने इस काम की अनुमति नहीं दी।", ErrorCode.PERMISSION_DENIED, "security:${cmd.intent.id}")
    } catch (e: Exception) {
        fail("माफ़ कीजिए, यह काम नहीं हो पाया।", ErrorCode.EXECUTION_FAILED, "${e.javaClass.simpleName}:${cmd.intent.id}")
    }

    private suspend fun run(cmd: Command, s: AssistantSettings): Outcome {
        val e = cmd.entities
        return when (cmd.intent) {
            // ---------------------------------------------------------------- assistant
            GREETING -> ok(Replies.GREETING)
            THANKS -> ok(Replies.THANKS)
            HELP -> ok(Replies.HELP)
            WHO_ARE_YOU -> ok(Replies.IDENTITY)
            STOP_CANCEL -> { host?.stopSpeaking(); Outcome.Done(ExecutionResult(ExecutionStatus.CANCELLED, "ठीक है।")) }
            REPEAT_LAST -> host?.lastSpoken()?.let { ok(it) } ?: ok("अभी तक मैंने कुछ नहीं कहा।")
            SPEAK_SLOWER -> { host?.speechRate(-0.15f); ok("ठीक है, अब थोड़ा धीरे बोलूँगा।") }
            SPEAK_FASTER -> { host?.speechRate(+0.15f); ok("ठीक है, अब थोड़ा जल्दी बोलूँगा।") }
            OPEN_ASSISTANT_SETTINGS -> Outcome.Navigate(UiDestination.SETTINGS, "सहायक की सेटिंग खोल दी है।")

            // ---------------------------------------------------------------- flashlight
            FLASHLIGHT_ON -> torch(true, e.duration)
            FLASHLIGHT_OFF -> torch(false, null)
            FLASHLIGHT_STATUS -> if (!device.hasFlash()) unsupported("इस फोन में टॉर्च नहीं है।", ErrorCode.HARDWARE_UNAVAILABLE)
                else ok(if (device.torchOn) "टॉर्च अभी चालू है।" else "टॉर्च अभी बंद है।")
            FLASHLIGHT_BRIGHTER, FLASHLIGHT_DIMMER -> {
                val up = cmd.intent == FLASHLIGHT_BRIGHTER
                val lvl = device.adjustTorchLevel(up, e.step ?: Step.NORMAL)
                if (lvl == null) unsupported("इस फोन में टॉर्च की रोशनी कम-ज़्यादा नहीं की जा सकती।")
                else okUnverified(if (up) "टॉर्च की रोशनी बढ़ा दी है।" else "टॉर्च की रोशनी कम कर दी है।")
            }

            // ---------------------------------------------------------------- audio
            VOLUME_UP, VOLUME_MAX -> if (e.stream == AudioStream.NOTIFICATION)
                okUnverified("नोटिफिकेशन की आवाज़ नहीं बदली।")
            else device.maximumExceptNotifications().let { if (it.complete) ok(it.message) else fail(it.message) }
            VOLUME_DOWN -> volumeChange(e.stream, false, e.step ?: Step.NORMAL)
            VOLUME_SET -> volumeSet(e.stream, e.percent ?: 50.0)
            VOLUME_MUTE -> {
                val st = device.streamOf(e.stream)
                if (device.mute(st, true)) ok("${streamName(e.stream)} बंद कर दी है।")
                else if (e.stream == AudioStream.RING && !device.hasDndAccess()) dndAccess("घंटी की आवाज़ बंद करने")
                else fail("आवाज़ बंद नहीं हो पाई।")
            }
            VOLUME_UNMUTE -> {
                val st = device.streamOf(e.stream)
                if (device.mute(st, false)) ok("${streamName(e.stream)} वापस चालू कर दी है। अभी ${device.volumePercent(st)} प्रतिशत है।")
                else fail("आवाज़ चालू नहीं हो पाई।")
            }
            VOLUME_QUERY -> { val st = device.streamOf(e.stream); ok("${streamName(e.stream)} अभी ${device.volumePercent(st)} प्रतिशत है।") }
            RINGER_VIBRATE -> if (device.setRinger(AudioManager.RINGER_MODE_VIBRATE)) ok("फोन वाइब्रेट मोड पर कर दिया है।") else dndAccess("वाइब्रेट मोड करने")
            RINGER_NORMAL -> if (device.setRinger(AudioManager.RINGER_MODE_NORMAL)) ok("फोन की घंटी वापस चालू कर दी है।") else dndAccess("घंटी चालू करने")
            RINGER_SILENT -> if (device.setRinger(AudioManager.RINGER_MODE_SILENT)) ok("फोन साइलेंट कर दिया है। कॉल आने पर घंटी नहीं बजेगी।") else dndAccess("फोन साइलेंट करने")
            DND_ON, DND_OFF -> if (!device.hasDndAccess()) dndAccess("डू नॉट डिस्टर्ब बदलने")
                else if (device.setDnd(cmd.intent == DND_ON)) ok(if (cmd.intent == DND_ON) "डू नॉट डिस्टर्ब चालू कर दिया है।" else "डू नॉट डिस्टर्ब बंद कर दिया है।")
                else fail("डू नॉट डिस्टर्ब नहीं बदल पाया।")

            // ---------------------------------------------------------------- display
            BRIGHTNESS_UP, BRIGHTNESS_DOWN -> brightness { device.changeBrightness(cmd.intent == BRIGHTNESS_UP, e.step ?: Step.NORMAL) }
            BRIGHTNESS_SET -> brightness { device.setBrightnessPercent(e.percent ?: 50.0) }
            BRIGHTNESS_QUERY -> device.brightnessPercent()?.let { ok("स्क्रीन की रोशनी अभी लगभग $it प्रतिशत है" + if (device.isAutoBrightness()) ", और अपने-आप बदलने वाली सेटिंग चालू है।" else "।") }
                ?: fail("रोशनी का स्तर पढ़ा नहीं जा सका।")
            AUTO_BRIGHTNESS_ON, AUTO_BRIGHTNESS_OFF -> if (!device.canWriteSettings()) writeSettingsAccess()
                else if (device.setAutoBrightness(cmd.intent == AUTO_BRIGHTNESS_ON)) ok(if (cmd.intent == AUTO_BRIGHTNESS_ON) "अपने-आप रोशनी बदलना चालू कर दिया है।" else "अपने-आप रोशनी बदलना बंद कर दिया है।")
                else fail("यह सेटिंग नहीं बदल पाई।")
            ROTATION_ON, ROTATION_OFF -> if (!device.canWriteSettings()) writeSettingsAccess()
                else if (device.setAutoRotate(cmd.intent == ROTATION_ON)) ok(if (cmd.intent == ROTATION_ON) "स्क्रीन अपने-आप घूमना चालू कर दिया है।" else "स्क्रीन अपने-आप घूमना बंद कर दिया है।")
                else fail("स्क्रीन घूमने की सेटिंग नहीं बदल पाई।")

            // ---------------------------------------------------------------- device information
            BATTERY_LEVEL -> {
                val b = device.battery()
                val pct = b.percent ?: return fail("बैटरी का स्तर पढ़ा नहीं जा सका।")
                ok("बैटरी $pct प्रतिशत है" + (if (b.charging) " और फोन चार्ज हो रहा है।" else "।") +
                    if (e.label == "health_unavailable") " बैटरी की सेहत Android ऐप्स को नहीं बताता।" else "")
            }
            CHARGING_STATUS -> device.battery().let { b ->
                ok(if (b.charging) "हाँ, फोन ${b.plugged?.let { "$it से " } ?: ""}चार्ज हो रहा है। बैटरी ${b.percent ?: "?"} प्रतिशत है।"
                else "नहीं, फोन अभी चार्ज नहीं हो रहा। बैटरी ${b.percent ?: "?"} प्रतिशत है।")
            }
            BATTERY_TEMPERATURE -> device.battery().temperatureC?.let { t ->
                ok("बैटरी का तापमान लगभग ${HindiNumbers.format(t, 1)} डिग्री सेल्सियस है" + if (t >= 45) "। यह ज़्यादा गर्म है, फोन को थोड़ा आराम दीजिए।" else "।")
            } ?: unsupported("यह फोन बैटरी का तापमान नहीं बताता।")
            POWER_SAVER_STATUS -> ok(if (device.battery().powerSave) "बैटरी सेवर अभी चालू है।" else "बैटरी सेवर अभी बंद है।")
            STORAGE_INFO -> device.storage().let { st ->
                ok("आपके फोन में ${gb(st.freeBytes)} जीबी जगह खाली है, कुल ${gb(st.totalBytes)} जीबी में से।" +
                    if (st.freeBytes < 2L * 1024 * 1024 * 1024) " जगह कम है; कहें तो स्टोरेज की सेटिंग खोल दूँ।" else "")
            }
            CLOSE_APP -> {
                // Android lets no ordinary app close another; going to the home screen takes it off the screen.
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (context.tryStart(home)) ok("होम स्क्रीन पर ले आया, ऐप सामने से हट गया। पूरी तरह बंद करना हो तो नीचे 'हाल के ऐप' वाला बटन दबाकर उस ऐप को ऊपर की ओर खिसका दीजिए।")
                else fail("होम स्क्रीन नहीं खुल पाई। होम बटन दबा दीजिए।")
            }
            PHONE_SLOW -> {
                val care = PhoneCare(context, device)
                val report = care.diagnoseAndClearOwnCache()
                val cleaner = care.cleanerIntent()
                val opened = cleaner != null && context.tryStart(cleaner.first)
                userAction(care.message(report, if (opened) cleaner?.second else null))
            }
            RAM_INFO -> device.memory().let { m -> ok("फोन में कुल लगभग ${gb(m.totalBytes)} जीबी रैम है, अभी ${gb(m.availBytes)} जीबी खाली है।") }
            DEVICE_MODEL -> ok("आपका फोन ${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL} है।")
            ANDROID_VERSION -> ok("आपके फोन में एंड्रॉयड ${Build.VERSION.RELEASE} है।")
            CURRENT_TIME -> LocalDateTime.now().let { n -> ok("अभी ${HindiTimeParser.describeClock(n.toLocalTime())} हैं।".replace("बजे हैं", "बजे हैं")) }
            CURRENT_DATE -> {
                val d = e.time?.date ?: e.time?.dateTime?.toLocalDate() ?: LocalDate.now()
                val label = when (d) { LocalDate.now() -> "आज"; LocalDate.now().minusDays(1) -> "कल"; LocalDate.now().plusDays(1) -> "कल"; else -> "उस दिन" }
                ok("$label ${d.dayOfMonth} ${HindiTimeParser.MONTHS_HI[d.monthValue - 1]} ${d.year}, ${HindiTimeParser.DAYS_HI.getValue(d.dayOfWeek)} है।")
            }
            CURRENT_DAY -> {
                val d = e.time?.date ?: e.time?.dateTime?.toLocalDate() ?: LocalDate.now()
                ok((if (d == LocalDate.now()) "आज " else "") + "${HindiTimeParser.DAYS_HI.getValue(d.dayOfWeek)} है।")
            }
            TIMEZONE_INFO -> ZoneId.systemDefault().let { z -> ok("फोन का समय क्षेत्र ${z.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("hi-IN"))} (${z.id}) है।") }
            INTERNET_STATUS -> device.network().let { n ->
                when {
                    n.validated -> ok("हाँ, इंटरनेट चल रहा है" + (if (n.wifi) " (वाई-फाई से)।" else if (n.cellular) " (मोबाइल डेटा से)।" else "।"))
                    n.connected -> ok("नेटवर्क जुड़ा है, लेकिन इंटरनेट ठीक से नहीं चल रहा लगता।")
                    else -> ok("नहीं, अभी इंटरनेट नहीं चल रहा।")
                }
            }
            WIFI_STATUS -> device.wifiEnabled()?.let { on -> ok(if (on) { if (device.network().wifi) "वाई-फाई चालू है और जुड़ा हुआ है।" else "वाई-फाई चालू है, पर किसी नेटवर्क से नहीं जुड़ा।" } else "वाई-फाई बंद है।") }
                ?: fail("वाई-फाई की स्थिति पढ़ी नहीं जा सकी।")
            BLUETOOTH_STATUS -> device.bluetoothEnabled()?.let { ok(if (it) "ब्लूटूथ चालू है।" else "ब्लूटूथ बंद है।") }
                ?: unsupported("इस फोन में ब्लूटूथ की स्थिति नहीं मिल पाई।")

            // ---------------------------------------------------------------- connectivity (guided)
            CONNECTIVITY_CHANGE -> connectivity(e.connectivity ?: ConnectivityTarget.INTERNET, e.desiredState, e.settingsPage)
            OPEN_SETTINGS -> openSettings(e.settingsPage ?: SettingsPage.MAIN)

            // ---------------------------------------------------------------- apps
            OPEN_APP -> openApp(cmd)
            APP_INFO, APP_NOTIFICATION_SETTINGS, UNINSTALL_APP -> appSettings(cmd)
            FIND_APP_IN_STORE -> {
                val q = e.appQuery?.let { KnownApps.byKey(it)?.hindiName ?: it } ?: return fail(Replies.askSlot(cmd.intent, "app"))
                if (startAny(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${enc(q)}&c=apps")),
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=${enc(q)}&c=apps"))))
                    delegated("प्ले स्टोर में ‘$q’ खोज दिया है। इंस्टॉल करना है या नहीं, यह आप वहीं तय कीजिए। इसके लिए इंटरनेट चाहिए।")
                else fail("प्ले स्टोर नहीं खुल पाया।", ErrorCode.NO_INTENT_HANDLER)
            }

            // ---------------------------------------------------------------- calls & contacts
            CALL_CONTACT, CALL_NUMBER -> call(cmd, s)
            OPEN_DIALER -> if (start(Intent(Intent.ACTION_DIAL))) delegated("डायल पैड खोल दिया है।") else unsupported("इस फोन में फोन करने का ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
            TELL_CONTACT_NUMBER -> tellNumber(cmd)
            SHOW_CONTACT -> withContact(cmd, "phone_number") { name, phone ->
                val i = phone.lookupKey?.let { Intent(Intent.ACTION_VIEW, Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, it)) }
                if (i != null && start(i)) delegated("$name का संपर्क खोल दिया है।") else fail("संपर्क नहीं खुल पाया।")
            }
            ADD_CONTACT -> {
                val i = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                    .putExtra(ContactsContract.Intents.Insert.NAME, e.contactQuery ?: "")
                    .putExtra(ContactsContract.Intents.Insert.PHONE, e.phoneNumber ?: "")
                if (start(i)) delegated("नया संपर्क भरने का पन्ना खोल दिया है। जाँचकर ‘सेव’ दबाइए।") else fail("संपर्क ऐप नहीं खुल पाया।", ErrorCode.NO_INTENT_HANDLER)
            }
            SET_RELATION_ALIAS -> Outcome.NeedPicker(PickKind.CONTACT_PHONE, cmd,
                "${relationHindi(e.relation)} के लिए अपने संपर्कों में से नंबर चुनिए।")

            // ---------------------------------------------------------------- messaging
            SEND_SMS, SEND_WHATSAPP, SEND_EMAIL -> message(cmd)
            SHARE_TEXT -> {
                val t = e.text ?: return fail(Replies.askSlot(cmd.intent, "text"))
                val i = Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "किसके साथ शेयर करें?")
                if (start(i)) delegated("शेयर करने के लिए ऐप चुनिए।") else fail("शेयर नहीं हो पाया।")
            }

            // ---------------------------------------------------------------- alarms
            SET_ALARM -> setAlarm(cmd)
            SHOW_ALARMS -> if (start(Intent(AlarmClock.ACTION_SHOW_ALARMS))) delegated("घड़ी ऐप में आपके अलार्म खोल दिए हैं।") else unsupported("इस फोन का घड़ी ऐप यह सुविधा नहीं देता।", ErrorCode.NO_INTENT_HANDLER)
            DISMISS_ALARM -> {
                val i = Intent(AlarmClock.ACTION_DISMISS_ALARM).putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT)
                if (start(i)) delegated("घड़ी ऐप को अगला अलार्म बंद करने को कह दिया है। घड़ी ऐप में पुष्टि कर लीजिए।")
                else if (start(Intent(AlarmClock.ACTION_SHOW_ALARMS))) userAction("घड़ी ऐप खोल दिया है, वहाँ अलार्म बंद कीजिए।") else unsupported("इस फोन का घड़ी ऐप यह सुविधा नहीं देता।", ErrorCode.NO_INTENT_HANDLER)
            }
            SNOOZE_ALARM -> if (start(Intent(AlarmClock.ACTION_SNOOZE_ALARM))) delegated("अलार्म थोड़ी देर के लिए टालने को कह दिया है।") else unsupported("इस फोन का घड़ी ऐप स्नूज़ की सुविधा नहीं देता।", ErrorCode.NO_INTENT_HANDLER)

            // ---------------------------------------------------------------- timers & stopwatch
            START_TIMER -> startTimer(cmd)
            CANCEL_TIMER -> {
                val all = timers.all()
                when {
                    all.isEmpty() -> ok("अभी कोई टाइमर नहीं चल रहा।")
                    e.label != null && all.any { it.label == e.label } -> { all.filter { it.label == e.label }.forEach { timers.cancel(it.id) }; ok("${e.label} वाला टाइमर बंद कर दिया है।") }
                    else -> { val n = timers.cancelAll(); ok(if (n == 1) "टाइमर बंद कर दिया है।" else "$n टाइमर बंद कर दिए हैं।") }
                }
            }
            PAUSE_TIMER -> timers.all().lastOrNull()?.let { if (timers.pause(it.id)) ok("टाइमर रोक दिया है। ${remainingText(timers.remaining(timers.all().first { t -> t.id == it.id }))} बचे हैं।") else ok("टाइमर पहले से रुका है।") }
                ?: ok("अभी कोई टाइमर नहीं चल रहा।")
            RESUME_TIMER -> timers.all().lastOrNull { it.pausedRemaining != null }?.let { t -> timers.resume(t.id); ok("टाइमर फिर से चालू कर दिया है।") }
                ?: ok("कोई रुका हुआ टाइमर नहीं है।")
            TIMER_STATUS -> {
                val all = timers.all()
                if (all.isEmpty()) ok("अभी कोई टाइमर नहीं चल रहा।")
                else ok(all.joinToString(" ") { t -> (t.label?.let { "$it: " } ?: "") + remainingText(timers.remaining(t)) + " बचे हैं" + if (t.pausedRemaining != null) " (रुका हुआ)।" else "।" })
            }
            MODIFY_TIMER -> {
                val t = timers.all().lastOrNull() ?: return ok("अभी कोई टाइमर नहीं चल रहा।")
                val d = e.duration ?: return fail(Replies.askSlot(START_TIMER, "duration"))
                val newMs = if (e.label == "add") timers.remaining(t) + d.toMillis() else d.toMillis()
                timers.setRemaining(t.id, newMs)
                ok("टाइमर अब ${remainingText(newMs)} का है।")
            }
            SHOW_SYSTEM_TIMERS -> if (start(Intent(AlarmClock.ACTION_SHOW_TIMERS))) delegated("घड़ी ऐप के टाइमर खोल दिए हैं।") else unsupported("इस फोन का घड़ी ऐप यह सुविधा नहीं देता।", ErrorCode.NO_INTENT_HANDLER)
            START_STOPWATCH -> if (timers.stopwatchStart()) ok("स्टॉपवॉच शुरू हो गई है।") else ok("स्टॉपवॉच पहले से चल रही है।")
            STOP_STOPWATCH -> timers.stopwatchStop()?.let { ok("स्टॉपवॉच रोक दी। ${remainingText(it, seconds = true)} हुए।") } ?: ok("स्टॉपवॉच चल नहीं रही थी।")
            STOPWATCH_STATUS -> timers.stopwatchElapsed()?.let { ok("स्टॉपवॉच में ${remainingText(it, seconds = true)} हुए हैं।") } ?: ok("स्टॉपवॉच चल नहीं रही।")
            RESET_STOPWATCH -> { timers.stopwatchReset(); ok("स्टॉपवॉच शून्य कर दी है।") }

            // ---------------------------------------------------------------- reminders & calendar
            NEXT_REMINDER -> {
                val now = System.currentTimeMillis()
                val r = reminders.list().filter { it.triggerAt >= now }.minByOrNull { it.triggerAt }
                if (r == null) ok("अभी कोई अगला रिमाइंडर नहीं है।")
                else {
                    val dt = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(r.triggerAt), ZoneId.systemDefault())
                    ok("अगला रिमाइंडर ${timeParser.describe(dt)} है। ${r.text}।")
                }
            }
            LIST_PENDING_COUNT -> ok("खरीदारी की लिस्ट में ${lists.items("खरीदारी").size} चीज़ें बाकी हैं।")
            LIST_PURCHASED -> {
                val bought = lists.items("खरीदारी", true).filter { it.done }
                if (bought.isEmpty()) ok("अभी कुछ भी खरीदा हुआ दर्ज नहीं है।")
                else ok("खरीदा हुआ सामान, " + bought.take(12).joinToString(", ") { it.text } +
                    if (bought.size > 12) " और ${bought.size - 12} चीज़ें।" else "।")
            }
            LIST_SNAPSHOT -> {
                val pending = lists.items(e.label ?: "खरीदारी")
                val body = (e.label ?: "खरीदारी") + "\n" + pending.joinToString("\n") { "• " + it.text }
                when {
                    pending.isEmpty() -> fail("लिस्ट खाली है। नोट नहीं बनाया।")
                    body.length > app.sahayak.data.MAX_TEXT -> fail("लिस्ट एक नोट में नहीं आएगी।")
                    notes.last()?.text == body -> ok("यही लिस्ट आख़िरी नोट में पहले से है।")
                    else -> {
                        val id = notes.add(body, System.currentTimeMillis())
                        if (id > 0 && notes.last()?.let { it.id == id && it.text == body } == true)
                            ok("बाकी ${pending.size} चीज़ों का नोट बना दिया है।")
                        else fail("नोट सहेजने की पुष्टि नहीं हो सकी।")
                    }
                }
            }
            FLIP_COIN -> ok(if (kotlin.random.Random.nextBoolean()) "चित आया।" else "पट आया।")
            ROLL_DIE -> ok("पासे पर ${kotlin.random.Random.nextInt(1,7)} आया।")
            DEVICE_UPTIME -> {
                val min = android.os.SystemClock.elapsedRealtime() / 60000L
                ok("फोन ${min / 60} घंटे ${min % 60} मिनट से चालू है।")
            }
            WORLD_CLOCK -> {
                val zone = app.sahayak.engine.intent.Everyday.zoneIds[e.query] ?: return fail("शहर नहीं मिला।")
                val time = java.time.ZonedDateTime.now(ZoneId.of(zone))
                ok("${e.query} में अभी ${time.hour} बजकर ${time.minute} मिनट हैं।")
            }
            TIME_AFTER -> {
                val n = e.query?.toDoubleOrNull() ?: 0.0
                if (n !in 1.0..10080.0 || n % 1.0 != 0.0) fail("एक मिनट से सात दिन तक का समय बताइए।")
                else {
                    val future = java.time.ZonedDateTime.now().plusMinutes(n.toLong())
                    ok("तब ${future.hour} बजकर ${future.minute} मिनट होंगे।")
                }
            }
            TABLE_OF -> app.sahayak.engine.intent.Everyday.answer(TABLE_OF, e.query.orEmpty(), LocalDate.now())
                ?.let { ok(it) } ?: fail("एक से सौ तक की पूरी संख्या बोलिए।")
            DATE_SHIFT, CALENDAR_DAY, AGE_ON_DATE, FESTIVAL_DISTANCE, BILL_SHARE, TIP_AMOUNT, DISCOUNT_PRICE, AREA_UNITS ->
                app.sahayak.engine.intent.Everyday.answer(cmd.intent, e.query.orEmpty(), LocalDate.now())
                    ?.let { ok(it) } ?: fail("तारीख या संख्या जाँचिए। उस दिन की जानकारी मेरे पास नहीं है।")
            WEATHER_SEARCH, NEWS_SEARCH -> {
                val query = if (cmd.intent == NEWS_SEARCH) "आज की खबरें" else (e.query.orEmpty() + " मौसम").trim()
                val web = Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, query)
                if (start(web) || start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${enc(query)}"))))
                    delegated("‘$query’ की खोज दूसरे ऐप में खोल दी है।") else fail("खोज के लिए कोई ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
            }
            OPEN_RECORDER -> if (start(Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)))
                delegated("रिकॉर्डर खुल गया है। शुरू करने के लिए रिकॉर्ड बटन दबाइए।")
                else fail("आवाज़ रिकॉर्ड करने वाला ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
            TIMED_PHOTO -> camera(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, "कैमरा खुल गया है। घड़ी के निशान से टाइमर चुनकर फोटो बटन दबाइए।")
            SLOW_VIDEO, LAPSE_VIDEO -> {
                val mode = if (cmd.intent == SLOW_VIDEO) "स्लो मोशन" else "टाइम लैप्स"
                camera(MediaStore.INTENT_ACTION_VIDEO_CAMERA, "कैमरा खुल गया है। अगर $mode का विकल्प है तो उसे चुनकर रिकॉर्ड दबाइए।")
            }
            MEDIA_FORWARD -> media(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, "", "आगे बढ़ाने का अनुरोध भेजा है।", null)
            MEDIA_BACK -> media(KeyEvent.KEYCODE_MEDIA_REWIND, "", "पीछे जाने का अनुरोध भेजा है।", null)
            MEDIA_END -> media(KeyEvent.KEYCODE_MEDIA_STOP, "", "बंद करने का अनुरोध भेजा है।", null)
            APPEND_NOTE, REPLACE_NOTE -> {
                if (cmd.intent == REPLACE_NOTE && !cmd.confirmed) return Outcome.NeedConfirmation(cmd, Replies.confirm(REPLACE_NOTE, e))
                val note = notes.last() ?: return fail("अभी कोई नोट नहीं है।")
                val text = e.text?.takeIf { it.isNotBlank() } ?: return fail("क्या लिखना है?")
                val value = if (cmd.intent == APPEND_NOTE) note.text + "\n" + text else text
                if (notes.change(note, value)) ok("आखिरी नोट बदल दिया है।") else fail("नोट का बदलाव जाँच नहीं पाया।")
            }
            CREATE_REMINDER -> createReminder(cmd)
            LIST_REMINDERS -> {
                val all = reminders.list()
                if (all.isEmpty()) ok("अभी कोई रिमाइंडर नहीं लगा है।")
                else ok("आपके ${all.size} रिमाइंडर हैं। " + all.take(3).joinToString(" ") { r ->
                    val dt = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(r.triggerAt), ZoneId.systemDefault())
                    "${timeParser.describe(dt)}: ${r.text}।"
                } + if (all.size > 3) " बाकी स्क्रीन पर देखिए।" else "")
            }
            DELETE_REMINDER -> if (!cmd.confirmed) Outcome.NeedConfirmation(cmd, Replies.confirm(DELETE_REMINDER, e))
                else if (e.all) { val n = reminders.deleteAll(); ok(if (n == 0) "कोई रिमाइंडर नहीं था।" else "$n रिमाइंडर मिटा दिए हैं।") }
                else reminders.deleteLast()?.let { ok("‘${it.text}’ वाला रिमाइंडर मिटा दिया है।") } ?: ok("कोई रिमाइंडर नहीं था।")
            CREATE_EVENT -> createEvent(cmd)
            OPEN_CALENDAR -> {
                val day = e.time?.dateTime ?: e.time?.date?.atTime(9, 0) ?: LocalDateTime.now()
                val ms = day.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").let { ContentUris.appendId(it, ms) }.build()
                if (startAny(Intent(Intent.ACTION_VIEW).setData(uri), apps.systemIntent(app.sahayak.engine.matching.SystemApp.CALENDAR)))
                    delegated("कैलेंडर में ${if (day.toLocalDate() == LocalDate.now()) "आज" else "${day.dayOfMonth} ${HindiTimeParser.MONTHS_HI[day.monthValue - 1]}"} का दिन खोल दिया है।")
                else unsupported("इस फोन में कैलेंडर ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
            }

            // ---------------------------------------------------------------- camera & gallery
            OPEN_CAMERA -> camera(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, if (e.label == "scan") "कैमरा खोल दिया है। कई फोन में कैमरे से ही QR कोड स्कैन हो जाता है।" else "कैमरा खोल दिया है।")
            TAKE_PHOTO -> camera(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, "कैमरा खोल दिया है। फोटो खींचने के लिए बटन दबाइए।")
            TAKE_SELFIE -> camera(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, "कैमरा खोल दिया है। आगे वाले कैमरे पर बदलने के लिए घूमते तीर वाला बटन दबाइए।", front = true)
            RECORD_VIDEO -> camera(MediaStore.INTENT_ACTION_VIDEO_CAMERA, "वीडियो कैमरा खोल दिया है। रिकॉर्डिंग शुरू करने के लिए लाल बटन दबाइए।")
            OPEN_GALLERY -> if (startAny(apps.systemIntent(app.sahayak.engine.matching.SystemApp.GALLERY),
                    apps.installedPackageOf(KnownApps.byKey("photos")!!)?.let { apps.launchIntentFor(it) })) delegated("गैलरी खोल दी है।")
                else unsupported("इस फोन में गैलरी ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
            SHARE_PHOTO -> Outcome.NeedPicker(PickKind.PHOTO, cmd, "शेयर करने के लिए फोटो चुनिए।")

            // ---------------------------------------------------------------- media
            PLAY_MUSIC -> {
                val q = e.query?.trim().orEmpty()
                if (q.isBlank()) return fail("गाने का नाम समझ नहीं आया।")
                val youtubeApp = "com.google.android.youtube"
                val generation = playbackGeneration.incrementAndGet()
                val watch = YoutubeLookup.resolve(context, q)
                if (generation != playbackGeneration.get())
                    return Outcome.Done(ExecutionResult(ExecutionStatus.CANCELLED, "वीडियो का पिछला अनुरोध रद्द हुआ।"))
                if (watch != null) {
                    if (start(Intent(Intent.ACTION_VIEW, watch).setPackage(youtubeApp)))
                        return delegated("यूट्यूब को वीडियो चलाने के लिए कहा है।")
                    if (start(Intent(Intent.ACTION_VIEW, watch))) return delegated("वीडियो का लिंक खोल दिया है।")
                }
                val request = Intent(MediaStore.INTENT_ACTION_VIDEO_PLAY_FROM_SEARCH)
                    .setPackage(youtubeApp).putExtra(android.app.SearchManager.QUERY, q)
                when {
                    start(request) -> delegated("यूट्यूब को ‘$q’ चलाने के लिए कहा है।")
                    start(youtube(q).setPackage(youtubeApp)) || start(youtube(q)) ->
                        delegated("यूट्यूब पर ‘$q’ की खोज खुली है। वीडियो अपने आप शुरू होने की पुष्टि नहीं हुई।")
                    else -> fail("यूट्यूब नहीं खुल पाया।", ErrorCode.NO_INTENT_HANDLER)
                }
            }
            YOUTUBE_SEARCH -> e.query?.let { q -> if (start(youtube(q))) delegated("यूट्यूब पर ‘$q’ की खोज खोल दी है। इसके लिए इंटरनेट चाहिए।") else fail("यूट्यूब नहीं खुल पाया।", ErrorCode.NO_INTENT_HANDLER) }
                ?: openAppKey("youtube", cmd)
            MEDIA_PAUSE -> media(KeyEvent.KEYCODE_MEDIA_PAUSE, "गाना रोक दिया है।", "गाना रोकने को कह दिया है।", expectPlaying = false)
            MEDIA_RESUME -> media(KeyEvent.KEYCODE_MEDIA_PLAY, "गाना फिर से चला दिया है।", "गाना चलाने को कह दिया है।", expectPlaying = true)
            MEDIA_NEXT -> media(KeyEvent.KEYCODE_MEDIA_NEXT, "अगला गाना लगा दिया है।", "अगला गाना लगाने को कह दिया है।", expectPlaying = null)
            MEDIA_PREVIOUS -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "पिछला गाना लगा दिया है।", "पिछला गाना लगाने को कह दिया है।", expectPlaying = null)

            // ---------------------------------------------------------------- search & web
            WEB_SEARCH -> {
                val q = e.query ?: return fail(Replies.askSlot(cmd.intent, "query"))
                if (startAny(Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, q),
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${enc(q)}"))))
                    delegated("इंटरनेट पर ‘$q’ खोज दिया है। नतीजे ब्राउज़र में दिखेंगे।")
                else fail("खोजने के लिए कोई ब्राउज़र नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
            }
            OPEN_WEBSITE -> {
                val url = e.website?.takeIf { it.startsWith("https://") && Uri.parse(it).host?.isNotBlank() == true }
                    ?: return fail("यह वेबसाइट का सही पता नहीं लगता।")
                if (start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))) delegated("${Uri.parse(url).host} वेबसाइट खोल दी है। इसके लिए इंटरनेट चाहिए।")
                else fail("ब्राउज़र नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
            }
            SHOPPING_SEARCH -> {
                val q = e.query ?: return fail(Replies.askSlot(cmd.intent, "query"))
                val (url, name) = when (e.shopSite) {
                    "flipkart" -> "https://www.flipkart.com/search?q=${enc(q)}" to "फ्लिपकार्ट"
                    "meesho" -> "https://www.meesho.com/search?q=${enc(q)}" to "मीशो"
                    else -> "https://www.amazon.in/s?k=${enc(q)}" to "अमेज़न"
                }
                if (start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))) delegated("$name पर ‘$q’ खोज दिया है। खरीदना है या नहीं, आप वहीं तय कीजिए।")
                else fail("$name नहीं खुल पाया।", ErrorCode.NO_INTENT_HANDLER)
            }

            // ---------------------------------------------------------------- maps
            NAVIGATE -> e.place?.let { navigate(it) } ?: fail(Replies.askSlot(cmd.intent, "place"))
            FIND_PLACE, FIND_NEARBY -> {
                val q = e.query ?: return fail(Replies.askSlot(cmd.intent, "query"))
                val full = if (cmd.intent == FIND_NEARBY) "$q near me" else q
                if (start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${enc(full)}")))) delegated("नक्शे में ‘$q’ खोज दिया है। आपकी जगह नक्शा ऐप खुद देखेगा, मैं नहीं।")
                else if (start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/${enc(full)}")))) delegated("ब्राउज़र में नक्शा खोल दिया है।")
                else fail("नक्शा ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
            }
            NAVIGATE_SAVED_PLACE -> {
                val addr = if (e.savedPlace == SavedPlace.OFFICE) s.officeAddress else s.homeAddress
                if (addr.isBlank()) Outcome.Navigate(UiDestination.SETTINGS,
                    "${if (e.savedPlace == SavedPlace.OFFICE) "ऑफिस" else "घर"} का पता अभी सेट नहीं है। सेटिंग में पता भर दीजिए, फिर दोबारा बोलिए।")
                else navigate(addr)
            }

            // ---------------------------------------------------------------- notes & lists
            CREATE_NOTE -> e.text?.takeIf { it.isNotBlank() }?.let { notes.add(it, System.currentTimeMillis()); ok("नोट सेव कर दिया है: $it") }
                ?: fail(Replies.askSlot(cmd.intent, "text"))
            SHOW_NOTES -> notes.all().let { n -> if (n.isEmpty()) ok("अभी कोई नोट नहीं है।") else Outcome.Navigate(UiDestination.NOTES, "आपके ${n.size} नोट हैं। आख़िरी नोट: ${n.first().text}") }
            READ_LAST_NOTE -> notes.last()?.let { ok("आपका आख़िरी नोट है: ${it.text}") } ?: ok("अभी कोई नोट नहीं है।")
            SEARCH_NOTES -> e.query?.let { q -> notes.search(q).let { r -> if (r.isEmpty()) ok("‘$q’ वाला कोई नोट नहीं मिला।") else ok("${r.size} नोट मिले। पहला: ${r.first().text}") } }
                ?: fail(Replies.askSlot(cmd.intent, "query"))
            DELETE_NOTE -> if (!cmd.confirmed) Outcome.NeedConfirmation(cmd, Replies.confirm(DELETE_NOTE, e))
                else if (e.all) { val n = notes.deleteAll(); ok("$n नोट मिटा दिए हैं।") }
                else notes.last()?.let { notes.delete(it.id); ok("आख़िरी नोट मिटा दिया है।") } ?: ok("कोई नोट नहीं था।")
            ADD_TO_LIST -> {
                val items = e.items ?: return fail(Replies.askSlot(cmd.intent, "items"))
                val list = e.label ?: "खरीदारी"
                lists.add(list, items, System.currentTimeMillis())
                ok("$list की लिस्ट में ${items.joinToString(", ")} जोड़ दिया है।")
            }
            SHOW_LIST -> {
                val list = e.label ?: "खरीदारी"
                val items = lists.items(list)
                if (items.isEmpty()) ok("$list की लिस्ट खाली है।") else Outcome.Navigate(UiDestination.NOTES, "$list की लिस्ट में ${items.size} चीज़ें हैं: ${items.joinToString(", ") { it.text }}।")
            }
            CHECK_LIST_ITEM -> {
                val list = e.label ?: "खरीदारी"
                val want = e.items ?: return fail(Replies.askSlot(cmd.intent, "items"))
                val current = lists.items(list)
                val m = NameMatcher(current.map { it.text to it })
                val done = want.mapNotNull { w -> m.rank(w, 1, 0.75).firstOrNull()?.item }.distinct()
                done.forEach { lists.markDone(it.id) }
                if (done.isEmpty()) ok("लिस्ट में ${want.joinToString(", ")} नहीं मिला।") else ok("${done.joinToString(", ") { it.text }} लिस्ट से हटा दिया है।")
            }
            CLEAR_LIST -> if (!cmd.confirmed) Outcome.NeedConfirmation(cmd, Replies.confirm(CLEAR_LIST, e))
                else { lists.clear(e.label ?: "खरीदारी"); ok("${e.label ?: "खरीदारी"} की लिस्ट साफ कर दी है।") }

            // ---------------------------------------------------------------- calculation
            CALCULATE -> e.calc?.let { if (it.error != null) Outcome.Done(ExecutionResult(ExecutionStatus.FAILED, it.spoken, ErrorCode.EXECUTION_FAILED)) else ok(it.spoken) }
                ?: fail(Replies.NOT_UNDERSTOOD)
            CONVERT_UNIT -> e.conversion?.let { ok(it.spoken) } ?: fail(Replies.NOT_UNDERSTOOD)

            // ---------------------------------------------------------------- files
            OPEN_DOWNLOADS -> if (start(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS))) delegated("डाउनलोड की हुई फाइलें खोल दी हैं।")
                else Outcome.NeedPicker(PickKind.DOCUMENT_ANY, cmd, "फाइल चुनने का पन्ना खोल रहा हूँ।")
            OPEN_FILES -> Outcome.NeedPicker(PickKind.DOCUMENT_ANY, cmd, "जो फाइल खोलनी है, उसे चुनिए।")
            OPEN_PDF -> Outcome.NeedPicker(PickKind.DOCUMENT_PDF, cmd, "जो पीडीएफ खोलनी है, उसे चुनिए।")
            SHARE_FILE -> Outcome.NeedPicker(PickKind.DOCUMENT_ANY, cmd, "शेयर करने के लिए फाइल चुनिए।")

            PROHIBITED_PAYMENT, PROHIBITED_OTP, PROHIBITED_PASSWORD, PROHIBITED_RESET, PROHIBITED_UNLOCK ->
                Outcome.Done(ExecutionResult(ExecutionStatus.UNSUPPORTED_ON_DEVICE, Replies.prohibited(cmd.intent)))
            UNSUPPORTED_ACTION -> unsupported(Replies.unsupported(e.label))
            UNKNOWN -> fail(Replies.NOT_UNDERSTOOD, ErrorCode.UNKNOWN_INTENT)
        }
    }

    // ======================================================================= helpers
    private suspend fun torch(on: Boolean, duration: Duration?): Outcome {
        if (!device.hasFlash()) return unsupported("इस फोन में टॉर्च (फ्लैश) नहीं है।", ErrorCode.HARDWARE_UNAVAILABLE)
        val r = device.setTorch(on)
        if (!r.ok) return fail(if (r.reason == "in_use") "अभी कैमरा किसी और ऐप में चल रहा है, इसलिए टॉर्च नहीं जल पाई।" else "टॉर्च नहीं बदल पाई।", ErrorCode.EXECUTION_FAILED, "torch:${r.reason}")
        if (on && duration != null) device.torchOffAfter(duration.toMillis(), scheduler)
        val msg = if (on) "टॉर्च चालू कर दी है" + (duration?.let { "। ${HindiTimeParser.describeDuration(it)} बाद अपने-आप बंद हो जाएगी।" } ?: "।") else "टॉर्च बंद कर दी है।"
        return if (r.verified) ok(msg) else okUnverified(msg)
    }

    private fun streamName(s: AudioStream?) = when (s) {
        AudioStream.RING -> "घंटी की आवाज़"; AudioStream.ALARM -> "अलार्म की आवाज़"; AudioStream.NOTIFICATION -> "नोटिफिकेशन की आवाज़"
        AudioStream.CALL -> "कॉल की आवाज़"; else -> "आवाज़"
    }

    private fun volumeChange(s: AudioStream?, up: Boolean, step: Step): Outcome {
        val st = device.streamOf(s)
        val before = device.volumePercent(st)
        val after = device.changeVolume(st, up, step) ?: return if (s == AudioStream.RING) dndAccess("घंटी की आवाज़ बदलने") else fail("आवाज़ नहीं बदल पाई।")
        return when {
            after == before && up -> ok("${streamName(s)} पहले से ही सबसे ज़्यादा है" + if (before < 100) " — फोन सुरक्षा के लिए इससे ऊपर नहीं जाने देता।" else "।")
            after == before -> ok("${streamName(s)} पहले से ही सबसे कम है।")
            else -> ok("${streamName(s)} ${if (up) "बढ़ा" else "कम कर"} दी है। अब $after प्रतिशत है।")
        }
    }

    private fun volumeSet(s: AudioStream?, pct: Double): Outcome {
        val st = device.streamOf(s)
        val after = device.setVolumePercent(st, pct) ?: return if (s == AudioStream.RING) dndAccess("घंटी की आवाज़ बदलने") else fail("आवाज़ नहीं बदल पाई।")
        val asked = pct.toInt()
        return ok("${streamName(s)} $after प्रतिशत कर दी है।" + if (after + 10 < asked) " फोन सुनने की सुरक्षा के लिए इससे ज़्यादा नहीं करने देता।" else "")
    }

    private fun dndAccess(what: String): Outcome = Outcome.NeedSpecialAccess(
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
        "$what के लिए ‘डू नॉट डिस्टर्ब’ की अनुमति चाहिए। मैंने वह सेटिंग खोल दी है — सूची में ‘फोन सहायक’ चालू कीजिए, फिर दोबारा बोलिए।")

    private fun writeSettingsAccess(): Outcome = Outcome.NeedSpecialAccess(
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")),
        "स्क्रीन की सेटिंग बदलने के लिए ‘सिस्टम सेटिंग बदलने’ की अनुमति चाहिए। मैंने वह पन्ना खोल दिया है — उसे चालू करके दोबारा बोलिए।")

    private inline fun brightness(change: () -> Int?): Outcome {
        if (!device.canWriteSettings()) return writeSettingsAccess()
        val v = change() ?: return fail("रोशनी नहीं बदल पाई।")
        return ok("स्क्रीन की रोशनी अब लगभग $v प्रतिशत है।")
    }

    private fun connectivity(t: ConnectivityTarget, want: Boolean?, page: SettingsPage?): Outcome {
        val current: Boolean? = when (t) {
            ConnectivityTarget.WIFI -> device.wifiEnabled()
            ConnectivityTarget.BLUETOOTH -> device.bluetoothEnabled()
            ConnectivityTarget.AIRPLANE -> device.airplaneOn()
            ConnectivityTarget.LOCATION -> device.locationOn()
            ConnectivityTarget.POWER_SAVER -> device.battery().powerSave
            ConnectivityTarget.INTERNET, ConnectivityTarget.MOBILE_DATA -> device.network().validated.takeIf { want == true }
            else -> null
        }
        if (want != null && current == want) return ok("${t.hindi} पहले से ही ${if (want) "चालू" else "बंद"} है।")
        val p = page ?: when (t) {
            ConnectivityTarget.POWER_SAVER -> SettingsPage.BATTERY_SAVER
            ConnectivityTarget.DARK_MODE -> SettingsPage.DARK_MODE
            else -> SettingsPage.INTERNET_PANEL
        }
        val opened = SettingsIntents.candidates(p, context.packageName).any { start(it) }
        if (!opened) return fail("सेटिंग नहीं खुल पाई।", ErrorCode.NO_INTENT_HANDLER)
        val verb = when (want) { true -> "चालू"; false -> "बंद"; null -> "चालू या बंद" }
        return userAction("Android ऐप्स को ${t.hindi} सीधे बदलने नहीं देता। मैंने उसकी सेटिंग खोल दी है — वहाँ बटन दबाकर $verb कीजिए।")
    }

    private fun openSettings(p: SettingsPage): Outcome =
        if (SettingsIntents.candidates(p, context.packageName).any { start(it) }) delegated("${p.hindi} खोल दी है।")
        else fail("यह सेटिंग इस फोन में नहीं खुल पाई।", ErrorCode.NO_INTENT_HANDLER)

    private fun camera(action: String, msg: String, front: Boolean = false): Outcome {
        val i = Intent(action).apply { if (front) { putExtra("android.intent.extras.CAMERA_FACING", 1); putExtra("android.intent.extras.LENS_FACING_FRONT", 1) } }
        return if (start(i)) delegated(msg) else unsupported("इस फोन में कैमरा ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
    }

    private suspend fun media(key: Int, verified: String, sent: String, expectPlaying: Boolean?): Outcome {
        val before = device.isMusicActive()
        if (!device.mediaKey(key)) return fail("कोई गाना या वीडियो चल नहीं रहा, या ऐप ने बात नहीं मानी।")
        if (expectPlaying == null) return okUnverified(sent)
        delay(400)
        return if (before != expectPlaying && device.isMusicActive() == expectPlaying) ok(verified) else okUnverified(sent)
    }

    private fun youtube(q: String) = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${enc(q)}"))

    private fun navigate(place: String): Outcome {
        val gm = apps.installedPackageOf(KnownApps.byKey("maps")!!)
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${enc(place)}")).apply { gm?.let { setPackage(it) } }
        return when {
            gm != null && start(nav) -> delegated("‘$place’ का रास्ता नक्शे में खोल दिया है। चलना शुरू करने से पहले रास्ता देख लीजिए।")
            start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${enc(place)}"))) -> delegated("नक्शे में ‘$place’ खोल दिया है। वहाँ ‘रास्ता’ बटन दबाइए।")
            start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${enc(place)}"))) -> delegated("ब्राउज़र में ‘$place’ का रास्ता खोल दिया है।")
            else -> fail("नक्शा ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
        }
    }

    // ---------------------------------------------------------------- apps
    private fun openAppKey(key: String, cmd: Command): Outcome = openApp(cmd.copy(entities = cmd.entities.copy(appQuery = key)))

    private fun openApp(cmd: Command): Outcome {
        val q = cmd.entities.appQuery ?: return fail(Replies.askSlot(cmd.intent, "app"))
        cmd.entities.selectedValue?.let { pkg -> return apps.launchIntentFor(pkg)?.let { if (start(it)) delegated("ऐप खोल दिया है।") else null } ?: fail("ऐप नहीं खुल पाया।") }
        val known = KnownApps.byKey(q) ?: KnownApps.lookup(q)
        if (known != null) {
            val i = apps.launchIntentFor(known)
            if (i != null && start(i)) return delegated("${known.hindiName} खोल दिया है।" +
                if (known.financial) " पैसों का कोई भी काम आप खुद ध्यान से कीजिए, मैं उसमें कुछ नहीं करता।" else "")
            // Not installed: a web version for non-financial apps, else offer the store.
            if (!known.financial && known.webUrl != null && start(Intent(Intent.ACTION_VIEW, Uri.parse(known.webUrl))))
                return delegated("${known.hindiName} ऐप फोन में नहीं मिला, इसलिए उसकी वेबसाइट खोल दी है। इसके लिए इंटरनेट चाहिए।")
            return Outcome.NeedConfirmation(newCommand(FIND_APP_IN_STORE, app.sahayak.engine.intent.Entities(appQuery = known.key), "store:" + known.key),
                "आपके फोन में ${known.hindiName} नहीं मिला। प्ले स्टोर में ढूँढूँ?")
        }
        val matches = apps.match(q)
        return when {
            matches.isEmpty() -> Outcome.NeedConfirmation(newCommand(FIND_APP_IN_STORE, app.sahayak.engine.intent.Entities(appQuery = q), "store:$q"),
                "आपके फोन में ‘$q’ नाम का ऐप नहीं मिला। प्ले स्टोर में ढूँढूँ?")
            NameMatcher.isDecisive(matches, threshold = 0.78) -> apps.launchIntentFor(matches[0].item.packageName)?.let {
                if (start(it)) delegated("${matches[0].label} खोल दिया है।") else null
            } ?: fail("ऐप नहीं खुल पाया।")
            else -> Outcome.NeedChoice(cmd, "app", matches.map { ChoiceOption(it.label, it.item.packageName) }, "कौन सा ऐप खोलूँ?")
        }
    }

    private fun appSettings(cmd: Command): Outcome {
        val q = cmd.entities.appQuery ?: return fail(Replies.askSlot(cmd.intent, "app"))
        val pkg = cmd.entities.selectedValue ?: KnownApps.byKey(q)?.let { apps.installedPackageOf(it) } ?: apps.match(q).firstOrNull()?.item?.packageName
            ?: return Outcome.Done(ExecutionResult.notInstalled("आपके फोन में यह ऐप नहीं मिला।"))
        val name = KnownApps.byKey(q)?.hindiName ?: q
        return when (cmd.intent) {
            APP_NOTIFICATION_SETTINGS -> if (start(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)))
                userAction("$name की नोटिफिकेशन सेटिंग खोल दी है। वहाँ बदलाव कीजिए।") else fail("सेटिंग नहीं खुल पाई।")
            UNINSTALL_APP -> if (start(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))))
                userAction("$name हटाने का सिस्टम वाला पन्ना खोल दिया है। आप ‘ठीक है’ दबाएँगे तभी ऐप हटेगा।") else fail("ऐप हटाने का पन्ना नहीं खुला।")
            else -> if (start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))) delegated("$name की जानकारी वाला पन्ना खोल दिया है।")
                else fail("जानकारी नहीं खुल पाई।")
        }
    }

    // ---------------------------------------------------------------- contacts / calls / messages
    private fun relationHindi(r: String?) = when (r) {
        "mother" -> "मम्मी"; "father" -> "पापा"; "brother" -> "भाई"; "sister" -> "बहन"; "wife" -> "पत्नी"; "husband" -> "पति"
        "son" -> "बेटे"; "daughter" -> "बेटी"; "grandfather" -> "दादा/नाना"; "grandmother" -> "दादी/नानी"; "home" -> "घर"
        "uncle" -> "चाचा/मामा"; "aunt" -> "चाची/मामी"; "doctor" -> "डॉक्टर"; "friend" -> "दोस्त"; else -> r ?: "इस व्यक्ति"
    }

    /**
     * Resolves the target person to one number. Relationship words only ever use an alias the
     * user set or confirmed; a contact merely *named* "Mummy" is offered as a choice first.
     */
    private fun withContact(cmd: Command, slot: String, onResolved: (String, ContactPhone) -> Outcome): Outcome {
        val e = cmd.entities
        e.selectedValue?.let { v ->
            val (num, lookup) = v.split('|').let { it[0] to it.getOrNull(1) }
            val name = e.contactQuery ?: num
            val rel = e.relation
            if (rel != null && aliases.get(rel) == null) aliases.set(RelationAlias(rel, name, num, lookup))
            return onResolved(name, ContactPhone(name, num, "", lookup))
        }
        e.phoneNumber?.let { return onResolved(it, ContactPhone(it, it, "", null)) }
        e.relation?.let { rel -> aliases.get(rel)?.let { a -> return onResolved(a.displayName, ContactPhone(a.displayName, a.phone, "", a.lookupKey)) } }
        val query = e.contactQuery ?: return fail(Replies.askSlot(cmd.intent, "contact"), ErrorCode.MISSING_REQUIRED_ENTITY)
        if (!contacts.hasPermission()) return Outcome.NeedPermission(Manifest.permission.READ_CONTACTS,
            "नाम से फोन या मैसेज करने के लिए मुझे आपके संपर्क देखने की अनुमति चाहिए। संपर्क फोन से बाहर नहीं जाते।", cmd,
            fallback = Outcome.NeedPicker(PickKind.CONTACT_PHONE, cmd, "संपर्क चुनिए।"))
        val found = contacts.find(query)
        if (found.isEmpty()) {
            return if (e.relation != null) Outcome.NeedPicker(PickKind.CONTACT_PHONE, cmd,
                "‘${relationHindi(e.relation)}’ का नंबर अभी तय नहीं है। संपर्कों में से चुन लीजिए, अगली बार मैं याद रखूँगा।")
            else Outcome.Done(ExecutionResult(ExecutionStatus.FAILED, "आपके संपर्कों में ‘$query’ नाम नहीं मिला।", ErrorCode.CONTACT_NOT_FOUND))
        }
        val options = found.flatMap { (name, phones) -> phones.map { p ->
            ChoiceOption("$name — ${p.typeHindi} …${ContactsResolver.normalizeNumber(p.number).takeLast(4)}", ContactsResolver.normalizeNumber(p.number) + "|" + (p.lookupKey ?: ""))
        } }.distinctBy { it.value.substringBefore('|') }
        // A relation word must be confirmed even if exactly one contact matches its name.
        if (options.size == 1 && e.relation == null) {
            val (name, phones) = found[0]
            return onResolved(name, phones[0])
        }
        val q = if (e.relation != null) "आपकी ${relationHindi(e.relation)} का कौन सा नंबर है? चुनिए, मैं आगे के लिए याद रखूँगा।"
            else if (found.size == 1) "${found[0].first} के ${options.size} नंबर हैं। कौन सा लगाऊँ?" else "‘$query’ नाम के ${found.size} संपर्क मिले। कौन सा?"
        return Outcome.NeedChoice(cmd.copy(entities = e.copy(contactQuery = found.singleOrNull()?.first ?: e.contactQuery)), slot, options.take(6), q)
    }

    private fun call(cmd: Command, s: AssistantSettings): Outcome = withContact(cmd, "phone_number") { name, phone ->
        val number = ContactsResolver.normalizeNumber(phone.number)
        if (number.isBlank()) return@withContact fail("नंबर नहीं मिला।")
        val who = if (name == phone.number) "इस नंबर" else name
        val direct = s.directCalling && !ContactsResolver.dialOnly(number)
        if (direct && !has(Manifest.permission.CALL_PHONE)) return@withContact Outcome.NeedPermission(Manifest.permission.CALL_PHONE,
            "सीधे कॉल लगाने के लिए फोन करने की अनुमति चाहिए।", cmd)
        if (direct && !cmd.confirmed) return@withContact Outcome.NeedConfirmation(
            cmd.copy(entities = cmd.entities.copy(selectedValue = number + "|" + (phone.lookupKey ?: ""), contactQuery = name)),
            "$who को ($number) कॉल लगाऊँ?")
        if (direct && start(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")))) return@withContact delegated("$who को कॉल लगा रहा हूँ।")
        if (start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))) delegated("$who का नंबर डायल पैड में लगा दिया है। कॉल करने के लिए हरा बटन दबाइए।")
        else unsupported("इस फोन में कॉल करने वाला ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
    }

    private fun tellNumber(cmd: Command): Outcome = withContact(cmd, "phone_number") { name, phone ->
        val n = ContactsResolver.normalizeNumber(phone.number)
        val spaced = if (n.length == 10) n.substring(0, 5) + " " + n.substring(5) else n
        ok("$name का नंबर है $spaced।")
    }

    private fun message(cmd: Command): Outcome {
        val e = cmd.entities
        val text = e.text ?: ""
        if (cmd.intent == SEND_EMAIL) {
            val to = e.contactQuery?.let { q -> contacts.find(q).firstOrNull()?.first?.let { contacts.emailFor(it) } }
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + (to ?: ""))).putExtra(Intent.EXTRA_TEXT, text)
                .putExtra(Intent.EXTRA_SUBJECT, text.split(' ').take(5).joinToString(" "))
            return if (start(i)) delegated("ईमेल तैयार है${if (to == null) "; पाने वाले का ईमेल पता खुद भर दीजिए" else ""}। जाँचकर भेजें वाला बटन दबाइए।")
            else fail("ईमेल ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
        }
        if (cmd.intent == SEND_WHATSAPP) {
            val wa = KnownApps.byKey("whatsapp")!!
            val pkg = apps.installedPackageOf(wa) ?: return Outcome.Done(ExecutionResult.notInstalled("आपके फोन में व्हाट्सऐप नहीं मिला।"))
            if (e.contactQuery == null && e.phoneNumber == null && e.relation == null) {
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage(pkg)
                return if (start(i)) delegated("व्हाट्सऐप में मैसेज तैयार है। जिसे भेजना है उसे चुनकर भेजें दबाइए।") else fail("व्हाट्सऐप नहीं खुल पाया।")
            }
        }
        return withContact(cmd, "phone_number") { name, phone ->
            val num = ContactsResolver.normalizeNumber(phone.number)
            val who = if (name == phone.number) "इस नंबर" else name
            if (cmd.intent == SEND_WHATSAPP) {
                val pkg = apps.installedPackageOf(KnownApps.byKey("whatsapp")!!)!!
                val intl = when { num.startsWith("+") -> num.drop(1); num.length == 10 -> "91$num"; else -> num }
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$intl" + if (text.isNotEmpty()) "?text=${enc(text)}" else "")).setPackage(pkg)
                if (start(i)) delegated(if (text.isEmpty()) "व्हाट्सऐप में $who की चैट खोल दी है।" else "व्हाट्सऐप में $who के लिए मैसेज तैयार है। भेजने के लिए भेजें वाला बटन दबाइए।")
                else fail("व्हाट्सऐप में यह चैट नहीं खुल पाई। हो सकता है यह नंबर व्हाट्सऐप पर न हो।")
            } else {
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$num")).putExtra("sms_body", text)
                if (start(i)) delegated("$who के लिए मैसेज तैयार है। भेजने के लिए भेजें वाला बटन दबाइए।")
                else unsupported("इस फोन में मैसेज भेजने वाला ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
            }
        }
    }

    // ---------------------------------------------------------------- alarms / timers / reminders / calendar
    private fun setAlarm(cmd: Command): Outcome {
        val t = cmd.entities.time ?: return fail(Replies.askSlot(SET_ALARM, "time"))
        val dt = t.dateTime ?: return fail(Replies.askSlot(SET_ALARM, "time"))
        val rec = t.recurrence
        if (rec == null && Duration.between(LocalDateTime.now(), dt).toHours() >= 24)
            return userAction("घड़ी ऐप सिर्फ़ अगले 24 घंटे के अंदर का एक-बार वाला अलार्म ले सकता है। ${timeParser.describe(dt)} के लिए कहिए: ‘${timeParser.describe(dt)} याद दिलाना’, तो मैं रिमाइंडर लगा दूँगा।")
        if (rec is Recurrence.MonthlyOnDay) return userAction("घड़ी ऐप महीने वाला अलार्म नहीं लेता। इसके लिए ‘हर महीने … याद दिलाना’ कहिए, मैं रिमाइंडर लगा दूँगा।")
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, dt.hour).putExtra(AlarmClock.EXTRA_MINUTES, dt.minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        cmd.entities.label?.let { i.putExtra(AlarmClock.EXTRA_MESSAGE, it.take(60)) }
        val days = when (rec) {
            Recurrence.Daily -> DayOfWeek.entries.toList()
            is Recurrence.Weekly -> rec.days.toList()
            else -> null
        }
        days?.let { i.putExtra(AlarmClock.EXTRA_DAYS, ArrayList(it.map(::calendarDay))) }
        val when_ = (if (rec != null) app.sahayak.engine.result.Replies.recurrence(rec) + HindiTimeParser.describeClock(dt.toLocalTime()) else timeParser.describe(dt))
        return if (start(i)) delegated("घड़ी ऐप को $when_ का अलार्म लगाने को कह दिया है। घड़ी ऐप में एक बार देख लीजिए।")
        else unsupported("इस फोन का घड़ी ऐप अलार्म लगाने की सुविधा नहीं देता। मैं रिमाइंडर लगा सकता हूँ।", ErrorCode.NO_INTENT_HANDLER)
    }

    private fun calendarDay(d: DayOfWeek) = when (d) {
        DayOfWeek.SUNDAY -> Calendar.SUNDAY; DayOfWeek.MONDAY -> Calendar.MONDAY; DayOfWeek.TUESDAY -> Calendar.TUESDAY
        DayOfWeek.WEDNESDAY -> Calendar.WEDNESDAY; DayOfWeek.THURSDAY -> Calendar.THURSDAY; DayOfWeek.FRIDAY -> Calendar.FRIDAY
        DayOfWeek.SATURDAY -> Calendar.SATURDAY
    }

    private fun notificationsNeeded(cmd: Command): Outcome? =
        if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS))
            Outcome.NeedPermission(Manifest.permission.POST_NOTIFICATIONS, "समय होने पर बताने के लिए मुझे सूचना (नोटिफिकेशन) दिखाने की अनुमति चाहिए।", cmd)
        else null

    private fun precisionNote(p: Precision) = if (p == Precision.INEXACT)
        " ध्यान दें: फोन की सेटिंग की वजह से यह कुछ मिनट देर से बज सकता है; ‘अलार्म और रिमाइंडर’ की अनुमति देने से समय पर बजेगा।" else ""

    private fun startTimer(cmd: Command): Outcome {
        val d = cmd.entities.duration ?: return fail(Replies.askSlot(START_TIMER, "duration"))
        if (d.isZero || d.isNegative || d.toHours() > 24) return fail("टाइमर 1 सेकंड से 24 घंटे तक का ही लग सकता है।")
        notificationsNeeded(cmd)?.let { return it }
        val (_, p) = timers.start(d.toMillis(), cmd.entities.label)
        return ok("${cmd.entities.label?.let { "$it के लिए " } ?: ""}${HindiTimeParser.describeDuration(d)} का टाइमर शुरू हो गया है।" + precisionNote(p))
    }

    private fun createReminder(cmd: Command): Outcome {
        val e = cmd.entities
        val text = e.text ?: return fail(Replies.askSlot(CREATE_REMINDER, "text"))
        val time = e.time ?: return fail(Replies.askSlot(CREATE_REMINDER, "time"))
        val dt = time.dateTime ?: return fail(Replies.askSlot(CREATE_REMINDER, "time"))
        if (!dt.isAfter(LocalDateTime.now())) return fail(Replies.PAST_TIME)
        notificationsNeeded(cmd)?.let { return it }
        val rec = time.recurrence
        val (_, p) = reminders.create(text, dt, rec)
        val whenText = if (rec != null) Replies.recurrence(rec) + HindiTimeParser.describeClock(dt.toLocalTime()) else timeParser.describe(dt)
        val defaulted = if (time.dayPartDefaulted) " (आपने ठीक समय नहीं बताया था, इसलिए यह समय रखा है। बदलना हो तो दोबारा बोलिए।)" else ""
        return ok("ठीक है, $whenText ‘$text’ याद दिलाऊँगा।$defaulted" + precisionNote(p))
    }

    private fun createEvent(cmd: Command): Outcome {
        val e = cmd.entities
        val start = e.time?.dateTime ?: e.time?.date?.atTime(9, 0) ?: return fail(Replies.askSlot(CREATE_EVENT, "time"))
        val ms = start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val i = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, e.text ?: "कार्यक्रम")
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, ms)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, ms + 60 * 60_000)
        when (val r = e.time?.recurrence) {
            Recurrence.Daily -> i.putExtra(CalendarContract.Events.RRULE, "FREQ=DAILY")
            is Recurrence.Weekly -> i.putExtra(CalendarContract.Events.RRULE, "FREQ=WEEKLY;BYDAY=" + r.days.joinToString(",") { it.name.take(2) })
            is Recurrence.MonthlyOnDay -> i.putExtra(CalendarContract.Events.RRULE, "FREQ=MONTHLY;BYMONTHDAY=${r.dayOfMonth}")
            null -> Unit
        }
        return if (start(i)) delegated("कैलेंडर में ${timeParser.describe(start)} का ‘${e.text ?: "कार्यक्रम"}’ भरकर खोल दिया है। जाँचकर ‘सेव’ दबाइए।")
        else unsupported("इस फोन में कैलेंडर ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
    }

    // ---------------------------------------------------------------- picker results
    fun onPicked(cmd: Command, kind: PickKind, uri: Uri?): Outcome {
        if (uri == null) return Outcome.Done(ExecutionResult(ExecutionStatus.CANCELLED, "कुछ नहीं चुना गया, इसलिए रहने दिया।"))
        return when (kind) {
            PickKind.CONTACT_PHONE -> {
                val p = contacts.phoneFromPickedUri(uri) ?: return fail("चुना गया संपर्क पढ़ा नहीं जा सका।")
                val rel = cmd.entities.relation
                if (rel != null) aliases.set(RelationAlias(rel, p.name, ContactsResolver.normalizeNumber(p.number), p.lookupKey))
                if (cmd.intent == SET_RELATION_ALIAS) ok("ठीक है, अब ‘${relationHindi(rel)}’ कहने पर ${p.name} (${p.number}) माना जाएगा।")
                else Outcome.NeedConfirmation(cmd.copy(entities = cmd.entities.copy(selectedValue = ContactsResolver.normalizeNumber(p.number) + "|" + (p.lookupKey ?: ""),
                    contactQuery = p.name)), "${p.name} चुना है। आगे बढ़ूँ?")
            }
            PickKind.PHOTO -> {
                val i = Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/*").putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "फोटो किसके साथ शेयर करें?")
                if (start(i)) delegated("फोटो शेयर करने के लिए ऐप चुनिए।") else fail("शेयर नहीं हो पाया।")
            }
            PickKind.DOCUMENT_ANY, PickKind.DOCUMENT_PDF -> if (cmd.intent == SHARE_FILE) {
                val type = context.contentResolver.getType(uri) ?: "*/*"
                val i = Intent.createChooser(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "फाइल किसके साथ शेयर करें?")
                if (start(i)) delegated("फाइल शेयर करने के लिए ऐप चुनिए।") else fail("शेयर नहीं हो पाया।")
            } else {
                val type = context.contentResolver.getType(uri) ?: if (kind == PickKind.DOCUMENT_PDF) "application/pdf" else "*/*"
                val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (start(i)) delegated("फाइल खोल दी है।") else fail("इस फाइल को खोलने वाला ऐप नहीं मिला।", ErrorCode.NO_INTENT_HANDLER)
            }
        }
    }

    /** Called by the reminder notification flow and the post-permission retry. */
    fun canNotify() = Notifications.canPost(context)

    private fun remainingText(ms: Long, seconds: Boolean = false): String {
        val total = ms / 1000
        val h = total / 3600; val m = (total % 3600) / 60; val sec = total % 60
        return buildList {
            if (h > 0) add("$h घंटे")
            if (m > 0) add("$m मिनट")
            if ((sec > 0 && h == 0L) || (seconds && sec > 0) || (h == 0L && m == 0L)) add("$sec सेकंड")
        }.joinToString(" ")
    }

    private fun gb(bytes: Long) = HindiNumbers.format(bytes / (1024.0 * 1024 * 1024), 1)
    private fun enc(s: String) = Uri.encode(s)
}
