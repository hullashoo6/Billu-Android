package app.sahayak.capabilities

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import app.sahayak.engine.intent.SettingsPage
import app.sahayak.engine.matching.KnownApp
import app.sahayak.engine.matching.KnownApps
import app.sahayak.engine.matching.NameCandidate
import app.sahayak.engine.matching.NameMatcher
import app.sahayak.engine.matching.SystemApp

data class InstalledApp(val label: String, val packageName: String)

/** Finds and launches installed apps using only the MAIN/LAUNCHER visibility we declare. */
class AppResolver(private val context: Context) {
    private val pm = context.packageManager
    @Volatile private var cache: List<InstalledApp>? = null
    @Volatile private var cacheAt = 0L

    fun installed(): List<InstalledApp> {
        val now = System.currentTimeMillis()
        cache?.let { if (now - cacheAt < 60_000) return it }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = runCatching {
            @Suppress("DEPRECATION") pm.queryIntentActivities(intent, 0)
        }.getOrDefault(emptyList()).map { InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != context.packageName }.distinctBy { it.packageName }
        cache = list; cacheAt = now
        return list
    }

    fun isInstalled(pkg: String): Boolean = runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false) ||
        installed().any { it.packageName == pkg }

    fun installedPackageOf(app: KnownApp): String? = app.packages.firstOrNull { isInstalled(it) }

    fun launchIntentFor(app: KnownApp): Intent? {
        app.system?.let { systemIntent(it)?.let { i -> return i } }
        val pkg = installedPackageOf(app) ?: return null
        return pm.getLaunchIntentForPackage(pkg)
    }

    fun launchIntentFor(pkg: String): Intent? = pm.getLaunchIntentForPackage(pkg)

    fun systemIntent(s: SystemApp): Intent? {
        val i = when (s) {
            SystemApp.CAMERA -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            SystemApp.GALLERY -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
            SystemApp.BROWSER -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
            SystemApp.CALCULATOR -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
            SystemApp.CALENDAR -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
            SystemApp.CONTACTS -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS)
            SystemApp.DIALER -> Intent(Intent.ACTION_DIAL)
            SystemApp.MESSAGES -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
            SystemApp.EMAIL -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)
            SystemApp.MUSIC -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
            SystemApp.MAPS -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS)
            SystemApp.CLOCK -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            SystemApp.FILES -> if (Build.VERSION.SDK_INT >= 29) Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_FILES) else null
            SystemApp.SETTINGS -> Intent(Settings.ACTION_SETTINGS)
            SystemApp.PLAY_STORE -> pm.getLaunchIntentForPackage("com.android.vending")
        }
        return i
    }

    /** Matches a spoken app name against installed app labels (Hindi or English). */
    fun match(query: String): List<NameCandidate<InstalledApp>> =
        NameMatcher(installed().map { it.label to it }).rank(query, limit = 3, minScore = 0.62)
}

data class ContactPhone(val name: String, val number: String, val typeHindi: String, val lookupKey: String?)

/**
 * Contact lookup. Requires READ_CONTACTS (asked only when the user calls/messages by name);
 * without it the system contact picker is used instead. Contact data never leaves the phone
 * and is not stored except for aliases the user explicitly sets.
 */
class ContactsResolver(private val context: Context) {
    fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    @Volatile private var cache: List<ContactPhone>? = null
    @Volatile private var cacheAt = 0L

    fun all(): List<ContactPhone> {
        if (!hasPermission()) return emptyList()
        val now = System.currentTimeMillis()
        cache?.let { if (now - cacheAt < 30_000) return it }
        val proj = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
        val out = ArrayList<ContactPhone>()
        runCatching {
            context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0) ?: continue
                    val num = c.getString(1) ?: continue
                    out += ContactPhone(name, num, typeHindi(c.getInt(2)), c.getString(3))
                }
            }
        }
        val dedup = out.distinctBy { it.name to normalizeNumber(it.number) }
        cache = dedup; cacheAt = now
        return dedup
    }

    /** Ranked contacts (grouped by name) for a spoken name. Honorifics like "जी" are tolerated. */
    fun find(query: String): List<Pair<String, List<ContactPhone>>> {
        val byName = all().groupBy { it.name }
        val matcher = NameMatcher(byName.keys.map { it to it })
        var ranked = matcher.rank(query, limit = 5, minScore = 0.6)
        if (ranked.isEmpty()) {
            val stripped = query.split(' ').filterNot { it in setOf("जी", "ji", "साहब", "sahab", "भाई", "bhai") }.joinToString(" ")
            if (stripped != query && stripped.isNotBlank()) ranked = matcher.rank(stripped, limit = 5, minScore = 0.6)
        }
        if (ranked.isEmpty()) return emptyList()
        val best = ranked[0].score
        return ranked.filter { it.score >= best - 0.08 }.map { it.item to byName.getValue(it.item) }
    }

    fun emailFor(name: String): String? {
        if (!hasPermission()) return null
        return runCatching {
            context.contentResolver.query(ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
                "${ContactsContract.CommonDataKinds.Email.DISPLAY_NAME_PRIMARY} = ?", arrayOf(name), null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    fun phoneFromPickedUri(uri: Uri): ContactPhone? = runCatching {
        context.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY), null, null, null)?.use { c ->
            if (c.moveToFirst()) ContactPhone(c.getString(0) ?: "", c.getString(1) ?: "", typeHindi(c.getInt(2)), c.getString(3)) else null
        }
    }.getOrNull()

    private fun typeHindi(t: Int) = when (t) {
        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "मोबाइल"
        ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "घर"
        ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "ऑफिस"
        else -> "दूसरा"
    }

    companion object {
        fun normalizeNumber(n: String) = n.filter { it.isDigit() || it == '+' }.let { if (it.startsWith("+91") && it.length == 13) it.drop(3) else it }

        private val EMERGENCY = setOf("100", "101", "102", "108", "112", "1091", "1098", "181", "1930", "14567")
        /** Short codes, emergency and premium-rate numbers are only ever placed in the dialer, never called directly. */
        fun dialOnly(number: String): Boolean {
            val d = normalizeNumber(number).removePrefix("+")
            return d.length < 8 || d in EMERGENCY || d.startsWith("1900") || d.startsWith("1909") || d.startsWith("140")
        }
    }
}

/** Official settings destinations, each a chain of documented intents (first resolvable wins). */
object SettingsIntents {
    fun candidates(page: SettingsPage, pkg: String): List<Intent> {
        fun a(action: String) = Intent(action)
        return when (page) {
            SettingsPage.MAIN -> listOf(a(Settings.ACTION_SETTINGS))
            SettingsPage.WIFI -> listOfNotNull(if (Build.VERSION.SDK_INT >= 29) a(Settings.Panel.ACTION_WIFI) else null, a(Settings.ACTION_WIFI_SETTINGS))
            SettingsPage.INTERNET_PANEL -> listOfNotNull(if (Build.VERSION.SDK_INT >= 29) a(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else null, a(Settings.ACTION_WIRELESS_SETTINGS))
            SettingsPage.BLUETOOTH -> listOf(a(Settings.ACTION_BLUETOOTH_SETTINGS))
            SettingsPage.MOBILE_NETWORK -> listOf(a(Settings.ACTION_NETWORK_OPERATOR_SETTINGS), a(Settings.ACTION_DATA_ROAMING_SETTINGS), a(Settings.ACTION_WIRELESS_SETTINGS))
            SettingsPage.AIRPLANE -> listOf(a(Settings.ACTION_AIRPLANE_MODE_SETTINGS), a(Settings.ACTION_WIRELESS_SETTINGS))
            SettingsPage.HOTSPOT -> listOf(Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.TetherSettings")), a(Settings.ACTION_WIRELESS_SETTINGS))
            SettingsPage.NFC -> listOfNotNull(if (Build.VERSION.SDK_INT >= 29) a(Settings.Panel.ACTION_NFC) else null, a(Settings.ACTION_NFC_SETTINGS))
            SettingsPage.LOCATION -> listOf(a(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            SettingsPage.DATA_USAGE -> listOfNotNull(if (Build.VERSION.SDK_INT >= 28) a(Settings.ACTION_DATA_USAGE_SETTINGS) else null, a(Settings.ACTION_DATA_ROAMING_SETTINGS))
            SettingsPage.VPN -> listOf(a(Settings.ACTION_VPN_SETTINGS))
            SettingsPage.SIM -> listOf(a(Settings.ACTION_NETWORK_OPERATOR_SETTINGS), a(Settings.ACTION_WIRELESS_SETTINGS))
            SettingsPage.SOUND -> listOf(a(Settings.ACTION_SOUND_SETTINGS))
            SettingsPage.DND -> listOf(a(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS), a(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), a(Settings.ACTION_SOUND_SETTINGS))
            SettingsPage.DISPLAY, SettingsPage.BRIGHTNESS, SettingsPage.DARK_MODE, SettingsPage.SCREEN_TIMEOUT, SettingsPage.ROTATION ->
                listOf(a(Settings.ACTION_DISPLAY_SETTINGS))
            SettingsPage.NIGHT_LIGHT -> listOf(a("android.settings.NIGHT_DISPLAY_SETTINGS"), a(Settings.ACTION_DISPLAY_SETTINGS))
            SettingsPage.FONT_SIZE -> listOf(a("android.settings.TEXT_READING_SETTINGS"), a(Settings.ACTION_DISPLAY_SETTINGS), a(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            SettingsPage.BATTERY -> listOf(a(Intent.ACTION_POWER_USAGE_SUMMARY), a(Settings.ACTION_BATTERY_SAVER_SETTINGS))
            SettingsPage.BATTERY_SAVER -> listOf(a(Settings.ACTION_BATTERY_SAVER_SETTINGS))
            SettingsPage.STORAGE -> listOf(a(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
            SettingsPage.APPS -> listOf(a(Settings.ACTION_APPLICATION_SETTINGS), a(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS))
            SettingsPage.APP_PERMISSIONS -> listOf(a(Settings.ACTION_PRIVACY_SETTINGS), a(Settings.ACTION_APPLICATION_SETTINGS))
            SettingsPage.NOTIFICATIONS -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 32) a(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS) else null,
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg))
            SettingsPage.LANGUAGE -> listOf(a(Settings.ACTION_LOCALE_SETTINGS))
            SettingsPage.KEYBOARD -> listOf(a(Settings.ACTION_INPUT_METHOD_SETTINGS))
            SettingsPage.DATE_TIME -> listOf(a(Settings.ACTION_DATE_SETTINGS))
            SettingsPage.ACCESSIBILITY, SettingsPage.ZOOM -> listOf(a(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            SettingsPage.SECURITY, SettingsPage.SCREEN_LOCK -> listOf(a(Settings.ACTION_SECURITY_SETTINGS))
            SettingsPage.PRIVACY -> listOf(a(Settings.ACTION_PRIVACY_SETTINGS))
            SettingsPage.DEFAULT_APPS -> listOf(a(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            SettingsPage.DEFAULT_ASSISTANT -> listOf(a(Settings.ACTION_VOICE_INPUT_SETTINGS), a(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            SettingsPage.DEVICE_INFO -> listOf(a(Settings.ACTION_DEVICE_INFO_SETTINGS))
            SettingsPage.WALLPAPER -> listOf(a(Intent.ACTION_SET_WALLPAPER))
            SettingsPage.PRINT -> listOf(a(Settings.ACTION_PRINT_SETTINGS))
            SettingsPage.CAST -> listOf(a(Settings.ACTION_CAST_SETTINGS))
            SettingsPage.TTS -> listOf(a("com.android.settings.TTS_SETTINGS"), a(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            SettingsPage.VOICE_INPUT -> listOf(a(Settings.ACTION_VOICE_INPUT_SETTINGS))
            SettingsPage.SYSTEM_UPDATE -> listOf(a("android.settings.SYSTEM_UPDATE_SETTINGS"), a(Settings.ACTION_DEVICE_INFO_SETTINGS))
        }
    }

    fun resolvable(context: Context, i: Intent): Boolean =
        i.resolveActivity(context.packageManager) != null
}

/** Starts intents safely; never throws to callers. */
fun Context.tryStart(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }
