package app.sahayak.character

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Low-latency local sound effects, wake earcons, and tactile purr haptics for Billu.
 * Zero network usage; automatically silences itself during calls or ringtone states.
 */
object BilluAudioEffects {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val earconExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "billu-earcon").apply { isDaemon = true }
    }

    @Volatile
    private var lastPurrSoundMs = 0L

    @Volatile
    private var lastHapticMs = 0L

    // Pre-computed 110 ms warm ascending chime (587 Hz -> 880 Hz) at 16 kHz, cached once in memory.
    private val wakeChimePcm: ShortArray by lazy {
        val sr = 16_000
        val count = (sr * 0.11f).toInt()
        val half = count / 2
        ShortArray(count) { i ->
            val env = when {
                i < 160 -> i / 160f
                i > count - 480 -> (count - i) / 480f
                else -> 1f
            }.coerceIn(0f, 1f)
            val freq = if (i < half) 587.33 else 880.0
            val sample = sin(2.0 * PI * freq * i / sr) * 0.24 * env
            (sample * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun isAudioBlocked(context: Context, respectRinger: Boolean): Boolean {
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        val inCall = am.mode == AudioManager.MODE_IN_CALL ||
            am.mode == AudioManager.MODE_IN_COMMUNICATION ||
            am.mode == AudioManager.MODE_RINGTONE
        if (inCall) return true
        return respectRinger && am.ringerMode != AudioManager.RINGER_MODE_NORMAL
    }

    /** Plays a crisp sub-15 ms wake/mic acknowledgement chime using an in-memory static buffer. */
    fun playWakeEarcon(context: Context) {
        if (isAudioBlocked(context, respectRinger = true)) return
        val appCtx = context.applicationContext
        earconExecutor.execute {
            runCatching {
                val pcm = wakeChimePcm
                val bytes = pcm.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(16_000)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(bytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.setVolume(0.55f)
                track.play()
                mainHandler.postDelayed({ runCatching { track.stop(); track.release() } }, 180L)
            }.onFailure {
                playAssetSound(appCtx, "billu/audio/celebrate_chime.ogg", volume = 0.45f, respectRinger = true)
            }
        }
    }

    /** Plays an uncompressed OGG effect from assets, optionally driving mouth/ear pulses while active. */
    fun playAssetSound(
        context: Context,
        assetPath: String,
        volume: Float = 0.65f,
        respectRinger: Boolean = false,
        onPulse: (() -> Unit)? = null,
    ) {
        if (isAudioBlocked(context, respectRinger = respectRinger)) return
        runCatching {
            val afd = context.assets.openFd(assetPath)
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setVolume(volume, volume)
                setOnPreparedListener { mp ->
                    mp.start()
                    if (onPulse != null) schedulePulses(mp.duration.coerceIn(250, 2200), onPulse)
                }
                setOnCompletionListener { it.release() }
                setOnErrorListener { mp, _, _ -> mp.release(); true }
                prepareAsync()
            }
        }
    }

    private fun schedulePulses(durationMs: Int, onPulse: () -> Unit) {
        var t = 40L
        while (t < durationMs - 60L) {
            mainHandler.postDelayed(onPulse, t)
            t += 130L
        }
    }

    fun playTouchSound(context: Context, characterId: String, head: Boolean, respectRinger: Boolean = true) {
        val file = when {
            characterId == "silver" && !head -> "billu/audio/silver_collar_bell.ogg"
            head -> "billu/audio/purr_quiet.ogg"
            else -> "billu/audio/meow_playful.ogg"
        }
        playAssetSound(context, file, volume = 0.55f, respectRinger = respectRinger)
    }

    /** Throttled purr audio for continuous finger stroking (prevents sound overlapping on drag). */
    fun playStrokePurr(context: Context, quietMode: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (!quietMode && now - lastPurrSoundMs >= 2400L) {
            lastPurrSoundMs = now
            playAssetSound(context, "billu/audio/purr_quiet.ogg", volume = 0.45f, respectRinger = true)
        }
        pulsePurrHaptic(context)
    }

    /** Gentle purr/petting haptic pulse safely throttled to >=160 ms intervals. */
    fun pulsePurrHaptic(context: Context, strong: Boolean = false) {
        val now = android.os.SystemClock.elapsedRealtime()
        val minGap = if (strong) 40L else 160L
        if (now - lastHapticMs < minGap) return
        lastHapticMs = now

        val duration = if (strong) 32L else 18L
        val amplitude = if (strong) 110 else 48
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= 31) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            if (vib?.hasVibrator() == true) {
                val eff = if (vib.hasAmplitudeControl()) {
                    VibrationEffect.createOneShot(duration, amplitude)
                } else {
                    VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vib.vibrate(eff)
            }
        }
    }
}
