package app.sahayak.capabilities

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import java.io.File

/**
 * "फोन धीमा है" helper.
 *
 * What Android allows a normal app to do, and nothing more:
 *  - read RAM, storage, battery temperature and power-saver state;
 *  - delete ITS OWN cache (other apps' caches and processes are off-limits to non-system apps
 *    since Android 6 / 14 — CLEAR_APP_CACHE is a system-only permission);
 *  - open the phone's own cleaner (Samsung Device Care, Files by Google) or Storage settings,
 *    where the user cleans up with one tap.
 */
class PhoneCare(private val context: Context, private val device: DeviceControls) {

    data class Report(
        val ramFreePct: Int, val ramLow: Boolean,
        val storageFreePct: Int, val storageFreeGb: Double,
        val tempC: Double?, val powerSave: Boolean,
        val freedOwnBytes: Long,
    )

    fun diagnoseAndClearOwnCache(): Report {
        val m = device.memory()
        val mi = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val st = device.storage()
        val b = device.battery()
        val freed = clearOwnCache()
        return Report(
            ramFreePct = if (m.totalBytes > 0) (m.availBytes * 100 / m.totalBytes).toInt() else 0,
            ramLow = mi.lowMemory,
            storageFreePct = if (st.totalBytes > 0) (st.freeBytes * 100 / st.totalBytes).toInt() else 0,
            storageFreeGb = st.freeBytes / 1_073_741_824.0,
            tempC = b.temperatureC, powerSave = b.powerSave, freedOwnBytes = freed,
        )
    }

    /** Deletes only this app's cache directories. @return bytes freed. */
    fun clearOwnCache(): Long {
        var freed = 0L
        for (dir in listOfNotNull(context.cacheDir, context.codeCacheDir, context.externalCacheDir)) {
            dir.listFiles()?.forEach { f -> freed += sizeOf(f); f.deleteRecursively() }
        }
        return freed
    }

    private fun sizeOf(f: File): Long = if (f.isDirectory) f.listFiles()?.sumOf { sizeOf(it) } ?: 0L else f.length()

    /** The phone's own cleaner, best first. The user presses its "clean" button themselves. */
    fun cleanerIntent(): Pair<Intent, String>? {
        val pm = context.packageManager
        val candidates = listOf(
            Intent("com.samsung.android.sm.ACTION_DASHBOARD") to "डिवाइस केयर",
            Intent().setClassName("com.samsung.android.lool", "com.samsung.android.sm.ui.dashboard.SmartManagerDashBoardActivity") to "डिवाइस केयर",
            pm.getLaunchIntentForPackage("com.google.android.apps.nbu.files") to "फाइल्स ऐप",
            pm.getLaunchIntentForPackage("com.miui.cleanmaster") to "क्लीनर",
            pm.getLaunchIntentForPackage("com.coloros.phonemanager") to "फोन मैनेजर",
            Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) to "स्टोरेज सेटिंग",
        )
        return candidates.firstOrNull { (i, _) -> i != null && i.resolveActivity(pm) != null }
            ?.let { (i, n) -> i!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) to n }
    }

    /** Spoken advice built from the measurements. Honest about what was and wasn't done. */
    fun message(r: Report, cleaner: String?): String {
        val sb = StringBuilder()
        sb.append("मैंने फोन जाँचा। ")
        sb.append("रैम ${r.ramFreePct} प्रतिशत खाली है")
        sb.append(if (r.ramLow || r.ramFreePct < 15) " — यह कम है, बहुत सारे ऐप खुले हैं। " else ", यह ठीक है। ")
        sb.append("जगह ${r.storageFreePct} प्रतिशत खाली है")
        sb.append(if (r.storageFreePct < 10) " — यह बहुत कम है, इसी से फोन धीमा होता है। " else "। ")
        r.tempC?.let { if (it >= 42) sb.append("फोन गरम है, लगभग ${it.toInt()} डिग्री — कुछ देर आराम दीजिए और चार्जिंग पर भारी गेम मत चलाइए। ") }
        if (r.powerSave) sb.append("बैटरी सेवर चालू है, इससे भी फोन थोड़ा धीमा चलता है। ")
        val mb = r.freedOwnBytes / (1024 * 1024)
        sb.append(if (mb >= 1) "मैंने अपना $mb एमबी कैश साफ कर दिया है। " else "मेरा अपना कैश पहले से साफ था। ")
        sb.append("दूसरे ऐप्स का कैश साफ करने या उन्हें बंद करने की अनुमति Android किसी आम ऐप को नहीं देता। ")
        sb.append(when {
            cleaner == "डिवाइस केयर" -> "इसलिए मैंने डिवाइस केयर खोल दिया है — वहाँ नीले 'अभी ऑप्टिमाइज़ करें' बटन को दबाइए।"
            cleaner == "फाइल्स ऐप" -> "इसलिए मैंने फाइल्स ऐप खोल दिया है — वहाँ नीचे 'साफ करें' वाले हिस्से में जाकर बेकार फाइलें हटाइए।"
            cleaner != null -> "इसलिए मैंने $cleaner खोल दिया है — वहाँ साफ करने वाला बटन दबाइए।"
            else -> "आप सेटिंग में जाकर पुराने ऐप और बड़े वीडियो हटा सकते हैं।"
        })
        sb.append(" फोन बहुत अटक रहा हो तो एक बार बंद करके चालू करना भी मदद करता है।")
        return sb.toString()
    }

    companion object {
        fun has(pm: PackageManager, pkg: String) = runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false)
    }
}
