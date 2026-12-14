package app.sahayak.platform

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.sahayak.R
import app.sahayak.SahayakApplication
import app.sahayak.data.Reminder
import app.sahayak.engine.time.HindiTimeParser
import app.sahayak.engine.time.Recurrence
import app.sahayak.ui.MainActivity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Serialises a recurrence rule for storage: "D", "W:1,3" (ISO day numbers), "M:15". */
object RuleCodec {
    fun encode(r: Recurrence?): String? = when (r) {
        null -> null
        Recurrence.Daily -> "D"
        is Recurrence.Weekly -> "W:" + r.days.sorted().joinToString(",") { it.value.toString() }
        is Recurrence.MonthlyOnDay -> "M:${r.dayOfMonth}"
    }
    fun decode(s: String?): Recurrence? = when {
        s == null -> null
        s == "D" -> Recurrence.Daily
        s.startsWith("W:") -> Recurrence.Weekly(s.drop(2).split(',').mapNotNull { it.toIntOrNull()?.let(DayOfWeek::of) }.toSet())
        s.startsWith("M:") -> s.drop(2).toIntOrNull()?.let { Recurrence.MonthlyOnDay(it) }
        else -> null
    }
}

enum class Precision { EXACT, INEXACT }

/**
 * Schedules reminder and timer alarms. Uses exact alarms only when the user granted
 * "Alarms & reminders" access (Android 12+), otherwise inexact windows, and reports which
 * one was used so the assistant can be honest about possible delays.
 */
class AlarmScheduler(private val context: Context) {
    private val am = context.getSystemService(AlarmManager::class.java)

    fun canExact(): Boolean = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()

    fun scheduleReminder(id: Long, atEpochMillis: Long): Precision {
        val pi = pending(ACTION_REMINDER, id)
        return if (canExact()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atEpochMillis, pi); Precision.EXACT
        } else {
            am.setWindow(AlarmManager.RTC_WAKEUP, atEpochMillis, 10 * 60_000L, pi); Precision.INEXACT
        }
    }

    fun cancelReminder(id: Long) = am.cancel(pending(ACTION_REMINDER, id))

    fun scheduleTimer(id: Long, elapsedEnd: Long): Precision {
        val pi = pending(ACTION_TIMER, id)
        return if (canExact()) {
            am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, elapsedEnd, pi); Precision.EXACT
        } else {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, elapsedEnd, pi); Precision.INEXACT
        }
    }

    fun cancelTimer(id: Long) = am.cancel(pending(ACTION_TIMER, id))

    fun scheduleTorchOff(atElapsed: Long) {
        am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, atElapsed, pending(ACTION_TORCH_OFF, 0))
    }

    private fun pending(action: String, id: Long): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(context, (action.hashCode() * 31 + id).toInt(), i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    companion object {
        const val ACTION_REMINDER = "app.sahayak.REMINDER"
        const val ACTION_TIMER = "app.sahayak.TIMER"
        const val ACTION_TORCH_OFF = "app.sahayak.TORCH_OFF"
        const val ACTION_REMINDER_DONE = "app.sahayak.REMINDER_DONE"
        const val ACTION_REMINDER_SNOOZE = "app.sahayak.REMINDER_SNOOZE"
        const val EXTRA_ID = "id"
    }
}

object Notifications {
    const val CHANNEL = "reminders_timers_v1"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH).apply {
            description = context.getString(R.string.channel_reminders_desc)
            enableVibration(true)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
        nm.createNotificationChannel(ch)
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun show(context: Context, id: Int, title: String, text: String, actions: List<Pair<String, PendingIntent>> = emptyList()) {
        if (!canPost(context)) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
        actions.forEach { (label, pi) -> b.addAction(0, label, pi) }
        try { NotificationManagerCompat.from(context).notify(id, b.build()) } catch (_: SecurityException) { }
    }
}

/** Receives only our own explicit, immutable PendingIntents (exported=false). */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as SahayakApplication
        val c = app.container
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1)
        when (intent.action) {
            AlarmScheduler.ACTION_REMINDER -> c.reminders.fire(id)
            AlarmScheduler.ACTION_REMINDER_DONE -> c.reminders.complete(id)
            AlarmScheduler.ACTION_REMINDER_SNOOZE -> c.reminders.snooze(id, 10)
            AlarmScheduler.ACTION_TIMER -> c.timers.onTimerFired(id)
            AlarmScheduler.ACTION_TORCH_OFF -> c.device.torchOffFromAlarm()
        }
    }
}

/** Restores reminders after reboot/app update; alarms do not survive a reboot on Android. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED || intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            runCatching { app.sahayak.ui.VaaniJob.recover(requireNotNull(context)) }
        }

        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" ->
                (context.applicationContext as SahayakApplication).container.reminders.rescheduleAll()
        }
    }
}

/** App-owned reminders: storage + scheduling + notification. */
class ReminderService(
    private val context: Context,
    private val repo: app.sahayak.data.RemindersRepository,
    private val scheduler: AlarmScheduler,
    private val now: () -> LocalDateTime,
) {
    private val zone get() = ZoneId.systemDefault()

    fun create(text: String, at: LocalDateTime, rule: Recurrence?): Pair<Long, Precision> {
        val millis = at.atZone(zone).toInstant().toEpochMilli()
        val id = repo.add(text, millis, RuleCodec.encode(rule), System.currentTimeMillis())
        return id to scheduler.scheduleReminder(id, millis)
    }

    fun list(): List<Reminder> = repo.active()

    fun deleteLast(): Reminder? {
        val r = repo.active().maxByOrNull { it.id } ?: return null
        scheduler.cancelReminder(r.id); repo.delete(r.id); return r
    }

    fun deleteAll(): Int {
        val all = repo.active()
        all.forEach { scheduler.cancelReminder(it.id) }
        repo.deleteAll(); return all.size
    }

    fun fire(id: Long) {
        val r = repo.get(id) ?: return
        if (!r.active) return
        Notifications.show(context, (NOTIF_BASE + id).toInt(), "याद दिलाना", r.text, listOf(
            "हो गया" to action(AlarmScheduler.ACTION_REMINDER_DONE, id),
            "10 मिनट बाद" to action(AlarmScheduler.ACTION_REMINDER_SNOOZE, id),
        ))
        val rule = RuleCodec.decode(r.rule)
        if (rule != null) {
            val last = LocalDateTime.ofInstant(Instant.ofEpochMilli(r.triggerAt), zone)
            val next = HindiTimeParser.nextOccurrence(last.toLocalTime(), rule, maxOf(last, now()))
            val ms = next.atZone(zone).toInstant().toEpochMilli()
            repo.updateTrigger(id, ms); scheduler.scheduleReminder(id, ms)
        } else repo.deactivate(id)
    }

    fun complete(id: Long) {
        NotificationManagerCompat.from(context).cancel((NOTIF_BASE + id).toInt())
        val r = repo.get(id) ?: return
        if (r.rule == null) repo.deactivate(id)
    }

    fun snooze(id: Long, minutes: Long) {
        NotificationManagerCompat.from(context).cancel((NOTIF_BASE + id).toInt())
        val r = repo.get(id) ?: return
        // A snooze is a new one-time reminder; the original (one-time: already inactive,
        // recurring: already moved to its next occurrence) is left unchanged.
        val at = System.currentTimeMillis() + minutes * 60_000
        val newId = repo.add(r.text, at, null, System.currentTimeMillis())
        scheduler.scheduleReminder(newId, at)
    }

    fun rescheduleAll() {
        val nowMs = System.currentTimeMillis()
        for (r in repo.active()) {
            var at = r.triggerAt
            val rule = RuleCodec.decode(r.rule)
            if (at < nowMs) {
                if (rule != null) {
                    val last = LocalDateTime.ofInstant(Instant.ofEpochMilli(r.triggerAt), zone)
                    at = HindiTimeParser.nextOccurrence(last.toLocalTime(), rule, now()).atZone(zone).toInstant().toEpochMilli()
                    repo.updateTrigger(r.id, at)
                } else {
                    // Missed while the phone was off: notify now rather than silently dropping it.
                    fire(r.id); continue
                }
            }
            scheduler.scheduleReminder(r.id, at)
        }
    }

    private fun action(a: String, id: Long): PendingIntent = PendingIntent.getBroadcast(context, (a.hashCode() * 31 + id).toInt(),
        Intent(context, AlarmReceiver::class.java).setAction(a).putExtra(AlarmScheduler.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object { const val NOTIF_BASE = 10_000L }
}

data class TimerState(val id: Long, val label: String?, val totalMs: Long, val endElapsed: Long, val pausedRemaining: Long?)

/**
 * App-owned countdown timers, based on SystemClock.elapsedRealtime so they are immune to clock
 * changes and survive process death. They do not survive a reboot (documented limitation).
 */
class TimerService(private val context: Context, private val scheduler: AlarmScheduler) {
    private val prefs = context.getSharedPreferences("timers", Context.MODE_PRIVATE)

    fun all(): List<TimerState> = prefs.getStringSet("ids", emptySet())!!.mapNotNull { load(it.toLong()) }.sortedBy { it.id }

    private fun load(id: Long): TimerState? {
        if (!prefs.contains("t$id.end")) return null
        val end = prefs.getLong("t$id.end", 0)
        val bootSame = prefs.getLong("t$id.boot", 0) == bootId()
        if (!bootSame) { remove(id); return null }
        return TimerState(id, prefs.getString("t$id.label", null), prefs.getLong("t$id.total", 0), end,
            if (prefs.contains("t$id.paused")) prefs.getLong("t$id.paused", 0) else null)
    }

    fun start(durationMs: Long, label: String?): Pair<TimerState, Precision> {
        val id = (prefs.getLong("next", 1L)).also { prefs.edit().putLong("next", it + 1).apply() }
        val end = SystemClock.elapsedRealtime() + durationMs
        prefs.edit().putLong("t$id.end", end).putLong("t$id.total", durationMs).putString("t$id.label", label)
            .putLong("t$id.boot", bootId()).putStringSet("ids", (prefs.getStringSet("ids", emptySet())!! + id.toString())).apply()
        val p = scheduler.scheduleTimer(id, end)
        return TimerState(id, label, durationMs, end, null) to p
    }

    fun remaining(t: TimerState): Long = t.pausedRemaining ?: (t.endElapsed - SystemClock.elapsedRealtime()).coerceAtLeast(0)

    fun cancel(id: Long) { scheduler.cancelTimer(id); remove(id) }
    fun cancelAll(): Int { val a = all(); a.forEach { cancel(it.id) }; return a.size }

    fun pause(id: Long): Boolean {
        val t = load(id) ?: return false
        if (t.pausedRemaining != null) return false
        scheduler.cancelTimer(id)
        prefs.edit().putLong("t$id.paused", remaining(t)).apply(); return true
    }

    fun resume(id: Long): Precision? {
        val t = load(id) ?: return null
        val rem = t.pausedRemaining ?: return null
        val end = SystemClock.elapsedRealtime() + rem
        prefs.edit().putLong("t$id.end", end).remove("t$id.paused").apply()
        return scheduler.scheduleTimer(id, end)
    }

    fun setRemaining(id: Long, ms: Long): Precision? {
        load(id) ?: return null
        val end = SystemClock.elapsedRealtime() + ms
        prefs.edit().putLong("t$id.end", end).putLong("t$id.total", ms).remove("t$id.paused").apply()
        return scheduler.scheduleTimer(id, end)
    }

    fun onTimerFired(id: Long) {
        val t = load(id)
        val label = t?.label?.let { "$it का " } ?: ""
        Notifications.show(context, (20_000 + id).toInt(), "टाइमर पूरा", "${label}टाइमर पूरा हो गया।")
        remove(id)
        (context.applicationContext as SahayakApplication).container.onTimerFinished(label)
    }

    private fun remove(id: Long) {
        prefs.edit().remove("t$id.end").remove("t$id.total").remove("t$id.label").remove("t$id.paused").remove("t$id.boot")
            .putStringSet("ids", prefs.getStringSet("ids", emptySet())!! - id.toString()).apply()
    }

    // ---- stopwatch (single, app-owned)
    fun stopwatchStart(): Boolean {
        if (prefs.contains("sw.start") && !prefs.contains("sw.stopped")) return false
        val already = if (prefs.contains("sw.stopped")) prefs.getLong("sw.stopped", 0) else 0L
        prefs.edit().putLong("sw.start", SystemClock.elapsedRealtime() - already).remove("sw.stopped").putLong("sw.boot", bootId()).apply()
        return true
    }
    fun stopwatchStop(): Long? {
        val e = stopwatchElapsed() ?: return null
        prefs.edit().putLong("sw.stopped", e).apply(); return e
    }
    fun stopwatchReset() { prefs.edit().remove("sw.start").remove("sw.stopped").remove("sw.boot").apply() }
    fun stopwatchElapsed(): Long? {
        if (!prefs.contains("sw.start") || prefs.getLong("sw.boot", 0) != bootId()) return null
        if (prefs.contains("sw.stopped")) return prefs.getLong("sw.stopped", 0)
        return SystemClock.elapsedRealtime() - prefs.getLong("sw.start", 0)
    }

    /** Changes after every reboot (boot time in wall-clock minutes). */
    private fun bootId(): Long = (System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 60_000
}
