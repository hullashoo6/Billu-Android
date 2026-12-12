package app.sahayak

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import app.sahayak.capabilities.AppResolver
import app.sahayak.capabilities.CommandExecutor
import app.sahayak.capabilities.ContactsResolver
import app.sahayak.capabilities.DeviceControls
import app.sahayak.capabilities.SpecialAccess
import app.sahayak.character.BilluAssetCache
import app.sahayak.data.AliasRepository
import app.sahayak.data.AssistantDatabase
import app.sahayak.data.HistoryRepository
import app.sahayak.data.ListsRepository
import app.sahayak.data.NotesRepository
import app.sahayak.data.RemindersRepository
import app.sahayak.data.SettingsStore
import app.sahayak.engine.AssistantEngine
import app.sahayak.platform.AlarmScheduler
import app.sahayak.platform.Notifications
import app.sahayak.platform.ReminderService
import app.sahayak.platform.TimerService
import app.sahayak.speech.SpeechInput
import app.sahayak.speech.SpeechOutput
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.time.LocalDateTime

class SahayakApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.ensureChannel(this)
        // Alarms are cleared on force-stop/update; restore ours on every cold start.
        runCatching { container.reminders.rescheduleAll() }
        // Warm default character GLB off-thread so 3D home & wake popups render without UI stalls.
        BilluAssetCache.prewarm(this, "ginger")
        // Never let our own cache grow over days: trim it if it is above a few MB.
        Thread { runCatching { if (dirSize(cacheDir) > 8L * 1024 * 1024) cacheDir.listFiles()?.forEach { it.deleteRecursively() } } }.start()
    }

    /**
     * Stays light when in the background: the voice engine and recogniser are released as soon
     * as the app leaves the screen (they are recreated in a fraction of a second when needed).
     */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN && !container.speechOut.speaking.value) {
            container.speechIn.stop()
            container.speechOut.shutdown()
            BilluAssetCache.trimToActive()
        }
    }

    private fun dirSize(f: java.io.File): Long = if (f.isDirectory) f.listFiles()?.sumOf { dirSize(it) } ?: 0L else f.length()
}

/**
 * Manual dependency container. Chosen over Hilt/Dagger for V1: no annotation processing,
 * a smaller APK and an obvious object graph. Everything here is process-wide and local.
 */
class AppContainer(val context: Context) {
    val settings = SettingsStore(context)
    val database = AssistantDatabase(context)
    val notes = NotesRepository(database)
    val lists = ListsRepository(database)
    val aliases = AliasRepository(database)
    val history = HistoryRepository(database)
    val scheduler = AlarmScheduler(context)
    val reminders = ReminderService(context, RemindersRepository(database), scheduler) { LocalDateTime.now() }
    val timers = TimerService(context, scheduler)
    val device = DeviceControls(context)
    val apps = AppResolver(context)
    val contacts = ContactsResolver(context)
    val speechIn = SpeechInput(context)
    val speechOut = SpeechOutput(context)
    val engine = AssistantEngine({ LocalDateTime.now() }, { android.os.SystemClock.elapsedRealtime() })
    val executor = CommandExecutor(context, device, apps, contacts, notes, lists, aliases, reminders, timers, scheduler,
        engine.timeParser) { i, e, u -> engine.newCommand(i, e, u) }

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Announcements from background components (e.g. a timer finished) for the foreground UI. */
    val events: SharedFlow<String> = _events

    fun onTimerFinished(label: String) { _events.tryEmit("${label}टाइमर पूरा हो गया।") }

    fun specialGranted(s: SpecialAccess): Boolean = when (s) {
        SpecialAccess.WRITE_SETTINGS -> device.canWriteSettings()
        SpecialAccess.DND_ACCESS -> context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
        SpecialAccess.EXACT_ALARMS -> scheduler.canExact()
    }

    /** Deletes everything the assistant stored on this phone. */
    suspend fun deleteAllData() {
        notes.deleteAll(); lists.clearAll(); aliases.deleteAll(); history.clear()
        reminders.deleteAll(); timers.cancelAll(); timers.stopwatchReset()
        app.sahayak.capabilities.YoutubeLookup.clear(context)
        app.sahayak.capabilities.YoutubeLookup.clearVideos(context)
        settings.reset()
    }
}
