package app.sahayak.quickaccess

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.view.TextureView
import android.view.View
import app.sahayak.character.BilluStageRenderer
import app.sahayak.character.BilluLivingEngine
import app.sahayak.character.BilluAction
import app.sahayak.character.CharacterCommand
import android.widget.Toast
import app.sahayak.R
import app.sahayak.SahayakApplication
import app.sahayak.character.BilluAudioEffects
import app.sahayak.character.BilluAssetCache
import app.sahayak.ui.QuickAssistActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The floating cat button over other apps ("display over other apps" permission).
 *
 * A 48 dp static button at rest. A quick sideways or upward flick plays one short
 * gesture inside a moving overlay. No microphone or background rendering while idle.
 */
class BubbleService : Service() {
    private var view: ImageView? = null
    private var trick: TextureView? = null
    private var stage: BilluStageRenderer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { turnOff(); return START_NOT_STICKY }
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        startInForeground()
        if (view == null) addBubble()
        return START_STICKY
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "तैरता हुआ बिल्लू बटन", NotificationManager.IMPORTANCE_MIN).apply {
            description = "दूसरे ऐप्स के ऊपर बिल्लू बटन दिखाने के लिए"; setShowBadge(false)
        })
        val stop = PendingIntent.getService(this, 1, Intent(this, BubbleService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("बिल्लू बटन चालू है").setContentText("किसी भी ऐप में बिल्लू को दबाकर बोलिए")
            .addAction(Notification.Action.Builder(null, "बटन हटाएँ", stop).build()).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIF_ID, n)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addBubble() {
        val wm = getSystemService(WindowManager::class.java)
        val size = (48 * resources.displayMetrics.density).toInt()
        val lp = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - size - 8
            y = (resources.displayMetrics.heightPixels * 0.72).toInt()
        }
        val pad = (6 * resources.displayMetrics.density).toInt()
        val coatId = runCatching { kotlinx.coroutines.runBlocking { (application as SahayakApplication).container.settings.current().characterId } }.getOrDefault("ginger")
        val ringColor = when (coatId) {
            "silver" -> Color.parseColor("#E3ECFF")
            "tuxedo" -> Color.parseColor("#E8E8ED")
            "brown-tabby" -> Color.parseColor("#EFE2D0")
            else -> Color.parseColor("#FFE4CE")
        }
        val iv = ImageView(this).apply {
            setImageResource(R.drawable.ic_cat_face)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ringColor)
                setStroke((2 * resources.displayMetrics.density).toInt(), Color.parseColor("#D96B27"))
            }
            setPadding(pad, pad, pad, pad)
            elevation = 14f
            contentDescription = "बिल्लू सहायक खोलें"
        }
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        val longPress = Runnable { if (!moved) turnOff() }
        iv.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false
                    v.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong() + 300)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) { moved = true; v.removeCallbacks(longPress) }
                    if (moved) { lp.x = startX + dx.toInt(); lp.y = startY + dy.toInt(); runCatching { wm.updateViewLayout(v, lp) } }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.removeCallbacks(longPress)
                    if (moved) {
                        val dx = abs(e.rawX - downX)
                        val dy = downY - e.rawY
                        if (coatId == "ginger" && e.actionMasked == MotionEvent.ACTION_UP &&
                            e.eventTime - e.downTime < 360 && (dx > size && dx > abs(dy)*1.6f || dy > size && dy > dx*1.6f)) {
                            lp.x = startX
                            lp.y = startY
                            runCatching { wm.updateViewLayout(v, lp) }
                            perform(if (dx > abs(dy)) BilluAction.RUN else BilluAction.DANCE, lp.y)
                            return@setOnTouchListener true
                        }
                        lp.y = lp.y.coerceIn(0, (resources.displayMetrics.heightPixels - size * 3).coerceAtLeast(0))
                        val w = resources.displayMetrics.widthPixels
                        lp.x = if (lp.x + size / 2 < w / 2) 8 else w - size - 8
                        runCatching { wm.updateViewLayout(v, lp) }
                    } else if (e.actionMasked == MotionEvent.ACTION_UP) {
                        v.performClick()
                        BilluAudioEffects.pulsePurrHaptic(this, strong = false)
                        BilluAssetCache.prewarm(this, "ginger")
                        startActivity(Intent(this, QuickAssistActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                    }
                }
            }
            true
        }
        if (appOnScreen) iv.visibility = android.view.View.GONE
        runCatching { wm.addView(iv, lp); view = iv }.onFailure { stopSelf() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun perform(action: BilluAction, row: Int) {
        if (appOnScreen || trick != null || !Settings.canDrawOverlays(this)) return
        val wm = getSystemService(WindowManager::class.java)
        val metrics = resources.displayMetrics
        val height = (60 * metrics.density).toInt()
        val width = (height * 1.88f).toInt()
        val span = metrics.widthPixels - width
        if (span <= 0) return
        val lp = WindowManager.LayoutParams(width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = span / 2
            y = (row - height/5).coerceIn(0, (metrics.heightPixels - 2*height).coerceAtLeast(0))
        }
        val tv = TextureView(this).apply {
            isOpaque = false
            contentDescription = "बिल्लू को रोकें"
            setOnTouchListener { v, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) v.post { if (trick === v) endTrick() }
                true
            }
        }
        fun finish() { android.os.Handler(mainLooper).post { if (trick === tv) endTrick() } }
        val half = (span * .238f / height).coerceIn(.08f,.55f)
        val living = BilluLivingEngine().apply { setStageHalfWidth(half) }
        val renderer = BilluStageRenderer(this, tv, living) { finish() }
        renderer.externalTravel = true
        renderer.onFirstReady = {
            if (trick === tv) {
                living.executeCommand(CharacterCommand(1L, action, "", durationSec = 6f, style = "paw_step"))
                tv.postDelayed({ finish() }, 6500L)
            }
        }
        renderer.onTravel = { x ->
            if (trick === tv) {
                val next = ((.5f + .5f * x / half) * span).toInt().coerceIn(0,span)
                if (lp.x != next) {
                    lp.x = next
                    runCatching { wm.updateViewLayout(tv,lp) }.onFailure { finish() }
                }
            }
        }
        trick = tv
        stage = renderer
        view?.visibility = View.GONE
        runCatching {
            wm.addView(tv, lp)
            renderer.start("ginger")
            tv.postDelayed({ finish() }, 10500L)
        }.onFailure { endTrick() }
    }

    private fun endTrick() {
        val tv = trick ?: return
        trick = null
        stage?.destroy()
        stage = null
        runCatching { getSystemService(WindowManager::class.java).removeView(tv) }
        if (!appOnScreen) view?.visibility = View.VISIBLE
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        endTrick()
    }

    private fun turnOff() {
        Toast.makeText(this, "बिल्लू बटन हटा दिया। सेटिंग से फिर चालू कर सकते हैं।", Toast.LENGTH_SHORT).show()
        scope.launch { (application as SahayakApplication).container.settings.update { it.copy(bubbleEnabled = false) } }
        stopSelf()
    }

    override fun onCreate() { super.onCreate(); instance = java.lang.ref.WeakReference(this) }

    override fun onDestroy() {
        endTrick()
        if (instance?.get() === this) instance = null
        view?.let { v -> runCatching { getSystemService(WindowManager::class.java).removeView(v) } }
        view = null
        scope.cancel()
        super.onDestroy()
    }

    /** Hidden while बिल्लू itself is on screen (it would cover our own UI). */
    fun setHidden(hidden: Boolean) { view?.post { if (hidden) endTrick()
        view?.visibility = if (hidden || trick != null) android.view.View.GONE else android.view.View.VISIBLE } }

    companion object {
        @Volatile private var instance: java.lang.ref.WeakReference<BubbleService>? = null
        /** Remembered, so a button created later starts hidden while बिल्लू is on screen. */
        @Volatile var appOnScreen = false
        fun hide(hidden: Boolean) { appOnScreen = hidden; instance?.get()?.setHidden(hidden) }
        private const val CHANNEL = "bubble"
        private const val NOTIF_ID = 77
        const val ACTION_STOP = "app.sahayak.bubble.STOP"

        fun start(ctx: Context) {
            if (Settings.canDrawOverlays(ctx)) ctx.startForegroundService(Intent(ctx, BubbleService::class.java))
        }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, BubbleService::class.java)) }
    }
}
