package app.sahayak.character

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.sahayak.ui.Cat
import app.sahayak.ui.CatMood
import app.sahayak.ui.Phase
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.MaterialProvider
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import kotlin.math.cos
import kotlin.math.sin

private object FilamentBoot {
    @Volatile var ready = false
    @Synchronized fun ensure(): Boolean {
        if (ready) return true
        return runCatching {
            Filament.init()
            Gltfio.init()
            ready = true
            true
        }.getOrElse {
            Log.w("Billu3D", "Filament native init failed: ${it.message}")
            false
        }
    }
}

internal class BilluStageRenderer(
    private val context: Context,
    private val textureView: TextureView,
    private val behavior: BilluLivingEngine,
    private val onUnavailable: () -> Unit,
) : Choreographer.FrameCallback {

    private var engine: Engine? = null
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var camera: Camera? = null
    private var materialProvider: MaterialProvider? = null
    private var assetLoader: AssetLoader? = null
    private var resourceLoader: ResourceLoader? = null
    private var uiHelper: UiHelper? = null
    private var swapChain: SwapChain? = null
    private var keyLight = 0
    private var fillLight = 0
    private var indirectLight: IndirectLight? = null

    private var asset: FilamentAsset? = null
    private var pendingAsset: FilamentAsset? = null
    private var pendingCharId: String? = null
    private var requestedCharId: String? = null
    private var loadingAsync = false
    private var asyncStartNanos = 0L
    private var clipIndex: Map<String, Int> = emptyMap()
    private var clipDurations: Map<String, Float> = emptyMap()
    private var loadedCharId: String? = null

    private var paused = false
    private var destroyed = false
    private var lastNanos = 0L
    private var accumNs = 0L
    private var lastBusy = false
    var externalTravel = false
    private var joints = IntArray(0)
    private val pose = FloatArray(16)
    var onTravel: ((Float) -> Unit)? = null
    var onBusyChanged: ((Boolean) -> Unit)? = null
    var onFirstReady: (() -> Unit)? = null
    private var signaledReady = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val choreographer = Choreographer.getInstance()

    fun start(initialCharId: String) {
        if (!FilamentBoot.ensure()) { onUnavailable(); return }
        try {
            val eng = Engine.create()
            val rend = eng.createRenderer()
            val scn = eng.createScene()
            val vw = eng.createView()
            val cam = eng.createCamera(EntityManager.get().create())
            val mp = UbershaderProvider(eng)
            val al = AssetLoader(eng, mp, EntityManager.get())
            val rl = ResourceLoader(eng)

            // Transparent overlay mode so Billu blends directly over the screen
            rend.clearOptions = Renderer.ClearOptions().apply {
                clear = true
                clearColor = floatArrayOf(0f, 0f, 0f, 0f)
            }
            vw.blendMode = View.BlendMode.TRANSLUCENT
            vw.scene = scn
            vw.camera = cam

            // Soft 3-band spherical harmonic fill so fur markings stay natural in shadows
            val sh = floatArrayOf(
                0.75f, 0.73f, 0.70f,
                0.22f, 0.21f, 0.20f,
                -0.08f, -0.08f, -0.07f,
                0.10f, 0.10f, 0.10f,
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f,
                0.04f, 0.04f, 0.04f,
                0.0f, 0.0f, 0.0f,
                0.04f, 0.04f, 0.04f,
            )
            val ibl = IndirectLight.Builder().irradiance(3, sh).intensity(28_000f).build(eng)
            scn.indirectLight = ibl

            val kl = EntityManager.get().create()
            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(1.0f, 0.985f, 0.975f)
                .intensity(69_000f)
                .direction(-0.58f, -0.48f, -0.68f)
                .build(eng, kl)
            scn.addEntity(kl)

            val fl = EntityManager.get().create()
            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(0.88f, 0.92f, 1.0f)
                .intensity(49_000f)
                .direction(0.68f, -0.28f, 0.76f)
                .build(eng, fl)
            scn.addEntity(fl)

            // Frame the miniature living cat slightly above bottom with room to walk left/right
            cam.lookAt(0.0, 0.218, 0.72, 0.0, 0.138, 0.0, 0.0, 1.0, 0.0)

            val uh = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply {
                isOpaque = false
                renderCallback = object : UiHelper.RendererCallback {
                    override fun onNativeWindowChanged(surface: Surface) {
                        swapChain?.let { eng.destroySwapChain(it) }
                        swapChain = eng.createSwapChain(surface, swapChainFlags)
                    }
                    override fun onDetachedFromSurface() {
                        swapChain?.let { eng.destroySwapChain(it); swapChain = null }
                    }
                    override fun onResized(width: Int, height: Int) {
                        vw.viewport = Viewport(0, 0, width, height)
                        val aspect = width.toDouble() / height.coerceAtLeast(1).toDouble()
                        cam.setProjection(36.0, aspect, 0.05, 10.0, Camera.Fov.VERTICAL)
                    }
                }
                attachTo(textureView)
            }

            engine = eng; renderer = rend; scene = scn; view = vw; camera = cam
            materialProvider = mp; assetLoader = al; resourceLoader = rl; uiHelper = uh
            keyLight = kl; fillLight = fl; indirectLight = ibl

            loadCharacter(initialCharId)
            choreographer.postFrameCallback(this)
        } catch (t: Throwable) {
            Log.w("Billu3D", "3D init failed, falling back to 2D: ${t.message}")
            destroy()
            onUnavailable()
        }
    }

    fun loadCharacter(charId: String) {
        if (destroyed || engine == null) return
        val safeKey = BilluAssetCache.normalizeKey(charId)
        if (safeKey == loadedCharId && asset != null && pendingAsset == null && !loadingAsync) return
        if (safeKey == requestedCharId && (pendingAsset != null || loadingAsync)) return
        requestedCharId = safeKey
        loadingAsync = true
        behavior.characterId = if (safeKey == "brown_tabby") "brown-tabby" else safeKey

        BilluAssetCache.loadAsync(context, safeKey) { buf ->
            mainHandler.post {
                loadingAsync = false
                if (destroyed || safeKey != requestedCharId) return@post
                if (buf == null) {
                    onUnavailable()
                    return@post
                }
                beginAsyncUpload(buf, safeKey)
            }
        }
    }

    private fun beginAsyncUpload(buf: java.nio.ByteBuffer, safeKey: String) {
        val al = assetLoader ?: return
        val rl = resourceLoader ?: return
        runCatching {
            cancelPendingAsset()
            val newAsset = al.createAsset(buf) ?: error("createAsset null for $safeKey")
            pendingAsset = newAsset
            pendingCharId = safeKey
            asyncStartNanos = System.nanoTime()
            val asyncOk = rl.asyncBeginLoad(newAsset)
            Log.i("Billu3D", "beginAsyncUpload $safeKey asyncOk=$asyncOk prog=${rl.asyncGetLoadProgress()}")
            if (!asyncOk) {
                rl.loadResources(newAsset)
                commitPendingAsset()
            }
        }.onFailure {
            Log.w("Billu3D", "Failed loading GLB $safeKey: ${it.message}")
            onUnavailable()
        }
    }

    private fun commitPendingAsset() {
        val newAsset = pendingAsset ?: return
        val scn = scene ?: return
        val key = pendingCharId ?: return
        pendingAsset = null
        pendingCharId = null

        unloadAsset()
        newAsset.releaseSourceData()
        scn.addEntities(newAsset.entities)

        val anim = newAsset.instance.animator
        val idxMap = HashMap<String, Int>(anim.animationCount)
        val durMap = HashMap<String, Float>(anim.animationCount)
        for (i in 0 until anim.animationCount) {
            val n = anim.getAnimationName(i)
            idxMap[n] = i
            durMap[n] = anim.getAnimationDuration(i).coerceAtLeast(0.05f)
        }
        joints = if (key == "ginger") listOf("head","eye_L","eye_R","ear_L","ear_R","chest","jaw")
            .map { newAsset.getFirstEntityByName(it) }.toIntArray() else IntArray(0)
        asset = newAsset
        clipIndex = idxMap
        clipDurations = durMap
        loadedCharId = key
        Log.i("Billu3D", "commitPendingAsset $key anims=${anim.animationCount}")
        if (!signaledReady) {
            signaledReady = true
            mainHandler.post { onFirstReady?.invoke() }
        }
    }

    private fun cancelPendingAsset() {
        val pa = pendingAsset ?: return
        resourceLoader?.asyncCancelLoad()
        assetLoader?.destroyAsset(pa)
        pendingAsset = null
        pendingCharId = null
    }

    fun setPaused(p: Boolean) {
        if (paused == p) return
        paused = p
        if (p) choreographer.removeFrameCallback(this)
        else if (!destroyed) {
            lastNanos = 0L
            choreographer.postFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (destroyed || paused) return
        if (lastNanos == 0L) lastNanos = frameTimeNanos
        val dtNs = frameTimeNanos - lastNanos
        lastNanos = frameTimeNanos
        accumNs += dtNs

        val eng = engine ?: return
        val rend = renderer ?: return
        val vw = view ?: return
        val sc = swapChain

        // Step asynchronous texture/buffer upload smoothly without stalling UI thread
        pendingAsset?.let { pa ->
            resourceLoader?.let { rl ->
                rl.asyncUpdateLoad()
                val prog = rl.asyncGetLoadProgress()
                if (prog >= 1.0f) {
                    runCatching { commitPendingAsset() }.onFailure {
                        Log.w("Billu3D", "Async finish failed: ${it.message}")
                        onUnavailable()
                    }
                } else if (asyncStartNanos != 0L && (frameTimeNanos - asyncStartNanos) > 2_000_000_000L) {
                    // Safety fallback if any vendor driver stalls async texture callbacks
                    Log.w("Billu3D", "Async stalled at prog=$prog, completing sync")
                    runCatching {
                        rl.asyncCancelLoad()
                        rl.loadResources(pa)
                        commitPendingAsset()
                    }.onFailure { onUnavailable() }
                }
            }
        }

        val step = behavior.step(dtNs / 1_000_000_000f, clipDurations)
        if (step.performingCommand != lastBusy) {
            lastBusy = step.performingCommand
            textureView.post { onBusyChanged?.invoke(lastBusy) }
        }
        val minIntervalNs = 1_000_000_000L / step.targetFps.coerceAtLeast(1)

        val a = asset
        // Must also pump beginFrame/endFrame while pendingAsset != null so Filament flushes GPU texture callbacks!
        val shouldRenderFrame = sc != null && uiHelper?.isReadyToRender == true &&
            (pendingAsset != null || (a != null && accumNs >= minIntervalNs))
        if (shouldRenderFrame) {
            accumNs %= minIntervalNs
            onTravel?.invoke(step.xMeters)
            if (a != null) {
                val animator = a.instance.animator
                val primaryIdx = clipIndex[step.primaryClip] ?: 0
                animator.applyAnimation(primaryIdx, step.clipTimeSec)
                val prevName = step.previousClip
                if (prevName != null && step.crossfadeAlpha < 0.999f) {
                    clipIndex[prevName]?.let { pIdx ->
                        animator.applyCrossFade(pIdx, step.previousTimeSec, step.crossfadeAlpha)
                    }
                }
                // All 47 clips key these local rotations. Layer offsets on the fresh blended pose.
                val transforms = eng.transformManager
                // Both eyes fixate together. Brief vertical gaze shifts lead the head.
                val seconds = frameTimeNanos * 1e-9
                val calm = !step.performingCommand
                val attentive = step.primaryClip.contains("listen")
                val glance = if (calm) kotlin.math.tanh(5.0 * kotlin.math.sin(seconds * 1.87) +
                    2.0 * kotlin.math.sin(seconds * 3.11)).toFloat() else 0f
                val breath = kotlin.math.sin(seconds * 2.65).toFloat()
                for (i in joints.indices) {
                    val entity = joints[i]
                    if (entity == 0) continue
                    val joint = transforms.getInstance(entity)
                    if (joint == 0) continue
                    transforms.getTransform(joint, pose)
                    when (i) {
                        0 -> {
                            val alertPitch = if (step.performingCommand) 0f else
                                (1.1 * kotlin.math.sin(frameTimeNanos * 0.0000000024) +
                                 0.55 * kotlin.math.sin(frameTimeNanos * 0.0000000041)).toFloat()
                            android.opengl.Matrix.rotateM(pose, 0, alertPitch, 1f, 0f, 0f)
                            android.opengl.Matrix.rotateM(pose, 0, behavior.headFollow * 7f, 0f, 0f, 1f)
                            android.opengl.Matrix.rotateM(pose, 0, behavior.headFollow * 3f, 0f, 1f, 0f)
                        }
                        1,2 -> {
                            val aim = (behavior.glance - .65f * behavior.headFollow) * 6f
                            android.opengl.Matrix.rotateM(pose, 0, aim + glance * (if (attentive) .4f else 1.8f), 0f, 0f, 1f)
                            android.opengl.Matrix.rotateM(pose, 0, glance * .85f, 1f, 0f, 0f)
                        }
                        5 -> if (calm) android.opengl.Matrix.rotateM(pose, 0, breath * .32f, 1f, 0f, 0f)
                        6 -> if (calm && step.primaryClip.startsWith("idle"))
                            android.opengl.Matrix.rotateM(pose, 0, (1f + breath) * .22f, 1f, 0f, 0f)
                        3,4 -> {
                            if (attentive) android.opengl.Matrix.rotateM(pose, 0, if (i == 3) 4f else -4f, 0f, 1f, 0f)
                            val flick = behavior.earFlick
                            if ((i == 3 && flick > 0f) || (i == 4 && flick < 0f))
                                android.opengl.Matrix.rotateM(pose, 0, flick * 12f, 0f, 1f, 0f)
                        }
                    }
                    transforms.setTransform(joint, pose)
                }
                animator.updateBoneMatrices()

                // Apply horizontal walk, 360-degree user yaw orbit, and subtle pitch tilt (column-major Ry * Rx)
                val tm = eng.transformManager
                val inst = tm.getInstance(a.root)
                if (inst != 0) {
                    val cy = cos(step.yawRad)
                    val sy = sin(step.yawRad)
                    val cp = cos(step.pitchRad)
                    val sp = sin(step.pitchRad)
                    val mat = floatArrayOf(
                        cy, 0f, -sy, 0f,
                        sy * sp, cp, cy * sp, 0f,
                        sy * cp, -sp, cy * cp, 0f,
                        if (externalTravel) 0f else step.xMeters, 0f, 0f, 1f,
                    )
                    // Broader shoulders and chest in local space, keeping the stride and foot height.
                    for (i in 0..2) mat[i] *= 1.065f
                    tm.setTransform(inst, mat)
                }
            }

            if (rend.beginFrame(sc, frameTimeNanos)) {
                rend.render(vw)
                rend.endFrame()
            }
        }
        choreographer.postFrameCallback(this)
    }

    private fun unloadAsset() {
        val a = asset ?: return
        scene?.removeEntities(a.entities)
        assetLoader?.destroyAsset(a)
        asset = null
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        choreographer.removeFrameCallback(this)
        cancelPendingAsset()
        unloadAsset()
        uiHelper?.detach()
        val eng = engine ?: return
        scene?.let { scn ->
            val toRemove = intArrayOf(keyLight, fillLight).filter { it != 0 }.toIntArray()
            if (toRemove.isNotEmpty()) scn.removeEntities(toRemove)
            if (keyLight != 0) eng.destroyEntity(keyLight)
            if (fillLight != 0) eng.destroyEntity(fillLight)
            indirectLight?.let { eng.destroyIndirectLight(it) }
        }
        camera?.let { eng.destroyCameraComponent(it.entity) }
        resourceLoader?.destroy()
        assetLoader?.destroy()
        materialProvider?.destroyMaterials()
        materialProvider?.destroy()
        renderer?.let { eng.destroyRenderer(it) }
        view?.let { eng.destroyView(it) }
        scene?.let { eng.destroyScene(it) }
        eng.destroy()
        engine = null
    }
}

/**
 * Real-time transparent 3D Billu cat powered by Google Filament with async GLB loading,
 * contact ground shadow, drag-stroke purring haptics, ambient phone awareness, and 2D fallback.
 */
@Composable
fun BilluCat(
    characterId: String,
    mood: CatMood,
    talking: Boolean,
    wordPulse: Long,
    micLevel: Float,
    pointAngle: Float?,
    phase: Phase = Phase.IDLE,
    mimic: Boolean = false,
    quietMode: Boolean = false,
    playTouchFx: Boolean = true,
    sharedLiving: BilluLivingEngine? = null,
    command: CharacterCommand? = null,
    onCommandReceived: (CharacterCommand) -> Unit = {},
    onCommandBusyChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    onTap: (head: Boolean) -> Unit = {},
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var fallbackTo2D by remember { mutableStateOf(false) }
    var firstReady by remember { mutableStateOf(false) }

    if (fallbackTo2D) {
        Cat(
            mood = mood,
            talking = talking,
            wordPulse = wordPulse,
            micLevel = micLevel,
            pointAngle = pointAngle,
            modifier = modifier,
            onTap = onTap,
        )
        return
    }

    val shadowTick = remember { mutableStateOf(0f) }
    val living = sharedLiving ?: remember { BilluLivingEngine(initialCharacterId = characterId) }
    var stageRenderer by remember { mutableStateOf<BilluStageRenderer?>(null) }

    LaunchedEffect(characterId) {
        living.characterId = characterId
        stageRenderer?.loadCharacter(characterId)
    }

    LaunchedEffect(phase, mood, talking, mimic) {
        living.onAssistantChanged(phase, mood, talking, mimic)
    }

    LaunchedEffect(command?.id) {
        val cmd = command ?: return@LaunchedEffect
        onCommandReceived(cmd)
        if (phase == Phase.LISTENING) return@LaunchedEffect
        living.executeCommand(cmd)
        if (!quietMode && cmd.soundAsset != null) {
            BilluAudioEffects.playAssetSound(ctx, cmd.soundAsset, volume = 0.68f, respectRinger = false)
        }
    }

    DisposableEffect(ctx) {
        val rx = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                intent ?: return
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                if (level >= 0) living.onAmbientPhoneState((level * 100) / scale, charging)
            }
        }
        val sticky = runCatching { ctx.registerReceiver(rx, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        if (sticky != null) rx.onReceive(ctx, sticky)
        onDispose { runCatching { ctx.unregisterReceiver(rx) } }
    }

    DisposableEffect(stageRenderer, onCommandBusyChange) {
        stageRenderer?.onBusyChanged = onCommandBusyChange
        onDispose { stageRenderer?.onBusyChanged = null }
    }

    DisposableEffect(lifecycleOwner, stageRenderer) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> stageRenderer?.setPaused(true)
                Lifecycle.Event.ON_RESUME -> { living.faceUser(); stageRenderer?.setPaused(false) }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    DisposableEffect(Unit) {
        onDispose {
            stageRenderer?.destroy()
            stageRenderer = null
        }
    }

    val enterScale by animateFloatAsState(
        targetValue = if (firstReady) 1.0f else 0.90f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "billuScale",
    )
    val enterAlpha by animateFloatAsState(
        targetValue = if (firstReady) 1.0f else 0.05f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "billuAlpha",
    )

    BoxWithConstraints(
        modifier = modifier
            .semantics { contentDescription = "बिल्लू बिल्ली" }
            .pointerInput(characterId, quietMode, playTouchFx) {
                detectTapGestures { offset ->
                    val isHead = offset.y < size.height * 0.45f
                    if (playTouchFx) {
                        living.onTouch(isHead)
                        BilluAudioEffects.pulsePurrHaptic(ctx, strong = false)
                        if (!quietMode) BilluAudioEffects.playTouchSound(ctx, characterId, isHead)
                    }
                    onTap(isHead)
                }
            }
            .pointerInput(Unit) {
                var lastDragNs = 0L
                var yawVel = 0f
                detectDragGestures(
                    onDragStart = {
                        lastDragNs = System.nanoTime()
                        yawVel = 0f
                    },
                    onDragEnd = { living.onOrbitRelease(yawVel) },
                    onDragCancel = { living.onOrbitRelease(0f) },
                ) { _, dragAmount ->
                    val now = System.nanoTime()
                    val dt = ((now - lastDragNs) / 1_000_000_000f).coerceIn(0.008f, 0.1f)
                    lastDragNs = now
                    val dxRad = dragAmount.x * 0.012f
                    val dyRad = dragAmount.y * 0.004f
                    yawVel = (dxRad / dt)
                    living.onOrbitDrag(dxRad, dyRad)
                }
            },
    ) {
        val aspect = (maxWidth.value / maxHeight.value.coerceAtLeast(1f))
        val stageSpan = (aspect * .232f - .30f).coerceIn(.08f, .55f)
        LaunchedEffect(stageSpan) { living.setStageHalfWidth(stageSpan) }

        // Soft contact ground shadow beneath the 3D cat so he feels physically grounded on the screen
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = enterAlpha * 0.85f },
        ) {
            shadowTick.value
            val shadowW = minOf(size.width * .39f, size.height * .78f)
            val shadowH = (size.height * 0.095f).coerceAtLeast(10f)
            val cx = size.width / 2f + living.groundX * size.height / .49f
            // The projected paws sit higher in profile than in a front-facing pose.
            val cy = size.height * if (characterId == "ginger") .874f else .90f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.19f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = (shadowW * 0.55f).coerceAtLeast(1f),
                ),
                topLeft = Offset(cx - shadowW / 2f, cy - shadowH / 2f),
                size = Size(shadowW, shadowH),
            )
        }

        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = enterScale
                    scaleY = enterScale
                    alpha = enterAlpha
                },
            factory = { viewCtx ->
                TextureView(viewCtx).apply {
                    isOpaque = false
                    val r = BilluStageRenderer(viewCtx, this, living) {
                        post { fallbackTo2D = true }
                    }.also {
                        it.onTravel = { x -> shadowTick.value = x }
                        it.onBusyChanged = onCommandBusyChange
                        it.onFirstReady = { firstReady = true }
                    }
                    stageRenderer = r
                    r.start(characterId)
                }
            },
        )
    }
}
