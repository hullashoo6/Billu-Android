package app.sahayak.capabilities

import android.app.ActivityManager
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import app.sahayak.engine.intent.AudioStream
import app.sahayak.engine.intent.Step
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Torch result with verification state from CameraManager.TorchCallback. */
data class TorchResult(val ok: Boolean, val verified: Boolean, val reason: String? = null)

/**
 * Direct device controls through public Android APIs only. Every method returns what it
 * actually achieved, read back from the system where Android allows it.
 */
class DeviceControls(private val context: Context) {
    private val cm = context.getSystemService(CameraManager::class.java)
    private val am = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    // ------------------------------------------------------------------ torch
    @Volatile var torchOn: Boolean = false; private set
    private var torchWaiter: CompletableDeferred<Boolean>? = null
    private val torchCameraId: String? by lazy {
        runCatching {
            cm.cameraIdList.firstOrNull { id ->
                val ch = cm.getCameraCharacteristics(id)
                ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        }.getOrNull()
    }
    private var torchUnavailable = false

    init {
        runCatching {
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == torchCameraId) { torchOn = enabled; torchUnavailable = false; torchWaiter?.complete(enabled) }
                }
                override fun onTorchModeUnavailable(cameraId: String) {
                    if (cameraId == torchCameraId) { torchUnavailable = true; torchWaiter?.complete(false) }
                }
            }, main)
        }
    }

    fun hasFlash(): Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) && torchCameraId != null

    suspend fun setTorch(on: Boolean): TorchResult {
        val id = torchCameraId ?: return TorchResult(false, false, "no_flash")
        if (torchUnavailable && on) return TorchResult(false, false, "in_use")
        val waiter = CompletableDeferred<Boolean>().also { torchWaiter = it }
        try { cm.setTorchMode(id, on) } catch (e: Exception) {
            return TorchResult(false, false, if (e is android.hardware.camera2.CameraAccessException) "in_use" else "error")
        }
        val state = withTimeoutOrNull(800) { waiter.await() }
        torchWaiter = null
        return when {
            state == on -> TorchResult(true, true)
            state == null -> TorchResult(true, false)
            else -> TorchResult(false, true, "in_use")
        }
    }

    /** Android 13+: torch brightness levels when the hardware supports more than one. */
    fun torchMaxLevel(): Int {
        if (Build.VERSION.SDK_INT < 33) return 1
        val id = torchCameraId ?: return 1
        return runCatching { cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1 }.getOrDefault(1)
    }

    fun adjustTorchLevel(up: Boolean, step: Step): Int? {
        if (Build.VERSION.SDK_INT < 33) return null
        val max = torchMaxLevel(); if (max <= 1) return null
        val id = torchCameraId ?: return null
        val cur = runCatching { cm.getTorchStrengthLevel(id) }.getOrDefault(max / 2)
        val delta = when (step) { Step.FULL -> max; Step.LARGE -> (max / 2).coerceAtLeast(1); Step.LITTLE -> 1; Step.NORMAL -> (max / 4).coerceAtLeast(1) }
        val target = (if (up) cur + delta else cur - delta).coerceIn(1, max)
        return runCatching { cm.turnOnTorchWithStrengthLevel(id, target); target }.getOrNull()
    }

    fun torchOffFromAlarm() { torchCameraId?.let { runCatching { cm.setTorchMode(it, false) } } }

    fun torchOffAfter(ms: Long, scheduler: app.sahayak.platform.AlarmScheduler) {
        scheduler.scheduleTorchOff(SystemClock.elapsedRealtime() + ms)
    }

    // ------------------------------------------------------------------ volume
    data class MaxReport(val complete: Boolean, val message: String)
    @Synchronized fun maximumExceptNotifications(): MaxReport {
        val notification = AudioManager.STREAM_NOTIFICATION
        val streams = linkedMapOf(AudioManager.STREAM_MUSIC to "मीडिया",
            AudioManager.STREAM_VOICE_CALL to "कॉल", AudioManager.STREAM_ALARM to "अलार्म",
            AudioManager.STREAM_SYSTEM to "सिस्टम", AudioManager.STREAM_RING to "घंटी")
        return try {
            val saved = am.getStreamVolume(notification)
            val muted = am.isStreamMute(notification)
            fun changed() = am.getStreamVolume(notification) != saved || am.isStreamMute(notification) != muted
            val original = streams.keys.associateWith { am.getStreamVolume(it) }
            for (st in streams.keys) {
                val high = am.getStreamMaxVolume(st)
                if (am.getStreamVolume(st) >= high) continue
                runCatching { am.setStreamVolume(st, high, 0) }
                if (changed()) {
                    // Some devices link ring and notification. Roll back the linked control.
                    runCatching { am.setStreamVolume(st, original.getValue(st), 0) }
                    if (changed()) break
                }
            }
            val missing = streams.filterKeys { am.getStreamVolume(it) != am.getStreamMaxVolume(it) || am.isStreamMute(it) }
            when {
                changed() -> MaxReport(false, "फोन ने घंटी और नोटिफिकेशन जोड़ रखे हैं। नोटिफिकेशन की आवाज़ जाँच लें।")
                missing.isNotEmpty() -> MaxReport(false, "पूरी आवाज़ नहीं हो पाई। " + missing.values.joinToString(", ") + " की सेटिंग देखिए।")
                else -> MaxReport(true, "आवाज़ पूरी कर दी। नोटिफिकेशन वैसे ही हैं।")
            }
        } catch (_: RuntimeException) { MaxReport(false, "फोन ने आवाज़ बदलने नहीं दी।") }
    }

    fun streamOf(s: AudioStream?): Int = when (s) {
        AudioStream.RING -> AudioManager.STREAM_RING
        AudioStream.ALARM -> AudioManager.STREAM_ALARM
        AudioStream.NOTIFICATION -> AudioManager.STREAM_NOTIFICATION
        AudioStream.CALL -> AudioManager.STREAM_VOICE_CALL
        else -> AudioManager.STREAM_MUSIC
    }

    fun volumePercent(stream: Int): Int {
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        return (am.getStreamVolume(stream) * 100.0 / max).roundToInt()
    }

    /** Returns the resulting percentage read back from the system, or null on a policy block. */
    fun changeVolume(stream: Int, up: Boolean, step: Step): Int? {
        val max = am.getStreamMaxVolume(stream)
        val cur = am.getStreamVolume(stream)
        val delta = when (step) {
            Step.LITTLE -> 1
            Step.NORMAL -> ceil(max * 0.15).toInt().coerceAtLeast(1)
            Step.LARGE -> ceil(max * 0.3).toInt().coerceAtLeast(2)
            Step.FULL -> max
        }
        val target = (if (up) cur + delta else cur - delta).coerceIn(0, max)
        return setIndex(stream, target)
    }

    fun setVolumePercent(stream: Int, pct: Double): Int? {
        val max = am.getStreamMaxVolume(stream)
        val idx = when {
            pct <= 0.0 -> 0
            else -> (max * pct / 100.0).roundToInt().coerceIn(1, max)
        }
        return setIndex(stream, idx)
    }

    private fun setIndex(stream: Int, idx: Int): Int? = try {
        am.setStreamVolume(stream, idx, AudioManager.FLAG_SHOW_UI)
        volumePercent(stream)
    } catch (_: SecurityException) { null } // e.g. changing ring volume while Do Not Disturb is on

    fun mute(stream: Int, mute: Boolean): Boolean = try {
        am.adjustStreamVolume(stream, if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
        am.isStreamMute(stream) == mute
    } catch (_: SecurityException) { false }

    // ------------------------------------------------------------------ ringer / DND
    fun hasDndAccess(): Boolean = context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    /** @return true when the mode was set and read back. Silent needs Do-Not-Disturb access on Android 7+. */
    fun setRinger(mode: Int): Boolean = try {
        am.ringerMode = mode
        am.ringerMode == mode
    } catch (_: SecurityException) { false }

    fun ringerMode(): Int = am.ringerMode

    fun setDnd(on: Boolean): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) return false
        return runCatching {
            nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
            true
        }.getOrDefault(false)
    }

    // ------------------------------------------------------------------ brightness / rotation (WRITE_SETTINGS)
    fun canWriteSettings(): Boolean = Settings.System.canWrite(context)

    fun brightnessPercent(): Int? = runCatching {
        (Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) * 100.0 / 255).roundToInt()
    }.getOrNull()

    fun isAutoBrightness(): Boolean = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    }.getOrDefault(false)

    fun setBrightnessPercent(pct: Double): Int? {
        if (!canWriteSettings()) return null
        return runCatching {
            val cr = context.contentResolver
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (pct.coerceIn(1.0, 100.0) * 255 / 100).roundToInt().coerceIn(1, 255))
            brightnessPercent()
        }.getOrNull()
    }

    fun changeBrightness(up: Boolean, step: Step): Int? {
        val cur = brightnessPercent() ?: 50
        val d = when (step) { Step.LITTLE -> 10; Step.NORMAL -> 20; Step.LARGE -> 35; Step.FULL -> 100 }
        return setBrightnessPercent((if (up) cur + d else cur - d).coerceIn(1, 100).toDouble())
    }

    fun setAutoBrightness(on: Boolean): Boolean = canWriteSettings() && runCatching {
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        isAutoBrightness() == on
    }.getOrDefault(false)

    fun setAutoRotate(on: Boolean): Boolean = canWriteSettings() && runCatching {
        Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
        Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION) == (if (on) 1 else 0)
    }.getOrDefault(false)

    // ------------------------------------------------------------------ media keys (to the active media session)
    fun mediaKey(keyCode: Int): Boolean = runCatching {
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        true
    }.getOrDefault(false)

    fun isMusicActive(): Boolean = am.isMusicActive

    // ------------------------------------------------------------------ information
    data class Battery(val percent: Int?, val charging: Boolean, val plugged: String?, val temperatureC: Double?, val powerSave: Boolean)

    fun battery(): Battery {
        val bm = context.getSystemService(BatteryManager::class.java)
        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
            ?: sticky?.let { val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1); if (l >= 0 && s > 0) l * 100 / s else null }
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = when (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) {
            BatteryManager.BATTERY_PLUGGED_AC -> "चार्जर"
            BatteryManager.BATTERY_PLUGGED_USB -> "यूएसबी"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "वायरलेस चार्जर"
            else -> null
        }
        val temp = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.takeIf { it != Int.MIN_VALUE }?.let { it / 10.0 }
        val ps = context.getSystemService(PowerManager::class.java).isPowerSaveMode
        return Battery(pct, charging, plugged, temp, ps)
    }

    data class Storage(val freeBytes: Long, val totalBytes: Long)
    fun storage(): Storage {
        val s = StatFs(Environment.getDataDirectory().path)
        return Storage(s.availableBytes, s.totalBytes)
    }

    data class Memory(val totalBytes: Long, val availBytes: Long)
    fun memory(): Memory {
        val mi = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(mi)
        return Memory(mi.totalMem, mi.availMem)
    }

    data class Net(val connected: Boolean, val validated: Boolean, val wifi: Boolean, val cellular: Boolean)
    fun network(): Net {
        val c = context.getSystemService(ConnectivityManager::class.java)
        val caps = c.getNetworkCapabilities(c.activeNetwork)
        return Net(
            connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
            validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,
            cellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true,
        )
    }

    @Suppress("DEPRECATION")
    fun wifiEnabled(): Boolean? = runCatching { context.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled }.getOrNull()

    fun bluetoothEnabled(): Boolean? = runCatching {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled
    }.getOrNull()

    fun airplaneOn(): Boolean = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1

    fun locationOn(): Boolean? = runCatching {
        val lm = context.getSystemService(android.location.LocationManager::class.java)
        if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled else null
    }.getOrNull()
}
