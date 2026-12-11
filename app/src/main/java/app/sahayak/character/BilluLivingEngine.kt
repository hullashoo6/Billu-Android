package app.sahayak.character

import app.sahayak.ui.CatMood
import app.sahayak.ui.Phase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.random.Random

/**
 * Local living behaviour + bounded stage movement state machine for Billu (zero LLM / zero network).
 * Handles autonomous feline behaviour, assistant state reactions, touch petting responses,
 * and explicit voice-triggered tricks (dance, run, walk, jump, sit, sleep, wake, paw wave, play).
 */
class BilluLivingEngine(
    initialCharacterId: String = "ginger",
    seed: Int = 2026,
) {
    enum class State {
        IDLE, CURIOUS, WALKING, RUNNING, SITTING, RESTING, SLEEPING, WAKING,
        GROOMING, PLAYING, DANCING, JUMPING, LISTENING, THINKING, EXECUTING, SPEAKING, SAD
    }

    data class Personality(
        val walkWeight: Float,
        val curiousWeight: Float,
        val groomWeight: Float,
        val sitWeight: Float,
        val playWeight: Float,
        val sleepAfterSec: Float,
    )

    data class FrameOutput(
        val primaryClip: String,
        val clipTimeSec: Float,
        val previousClip: String?,
        val previousTimeSec: Float,
        val crossfadeAlpha: Float,
        val xMeters: Float,
        val yawRad: Float,
        val pitchRad: Float,
        val targetFps: Int,
        val performingCommand: Boolean,
    )

    private val rng = Random(seed)
    var characterId: String = initialCharacterId
        set(value) { field = if (value in PROFILES) value else "ginger" }

    private var state: State = State.IDLE
    private var currentClip: String = "idle_standing_01"
    private var previousClip: String? = null
    private var clipTimeSec: Float = 0f
    private var prevTimeSec: Float = 0f
    private var crossfadeRemaining: Float = 0f

    private var stateElapsed: Float = 0f
    private var inactivitySec: Float = 0f
    private var nextAutonomousSec: Float = rng.nextFloat() * 2.2f + 1.6f
    private var lastAutoClip: String = ""

    private var posX: Float = 0f
    private var targetX: Float = 0f
    private var yawRad: Float = 0.24f
    private var targetYaw: Float = 0.24f
    private var stageBoundX: Float = 0.16f

    private var activeAssistantOverride = false
    private var touchLockSec = 0f
    private var lowBatteryMode = false
    private var lastChargingState: Boolean? = null

    // User-driven 360-degree 3D orbit rotation & inertia
    private var userYawOffset: Float = 0f
    private var userYawVelocity: Float = 0f
    private var userPitchOffset: Float = 0f
    private var orbitHoldSec: Float = 0f

    // Active voice-command activity tracking
    private var activeCommand: CharacterCommand? = null
    private var commandRemainingSec: Float = 0f
    private var commandRepeatsLeft: Int = 0
    private var moveSpeedScale: Float = 1.0f
    private var spinCircleSpeed: Float = 0f

    fun setStageHalfWidth(meters: Float) {
        stageBoundX = meters.coerceIn(0.08f, 0.55f)
        targetX = targetX.coerceIn(-stageBoundX, stageBoundX)
        posX = posX.coerceIn(-stageBoundX, stageBoundX)
    }

    fun executeCommand(cmd: CharacterCommand) {
        inactivitySec = 0f
        activeAssistantOverride = false
        spinCircleSpeed = 0f
        moveSpeedScale = cmd.speedScale

        if (cmd.action == BilluAction.STOP) {
            activeCommand = null
            commandRemainingSec = 0f
            commandRepeatsLeft = 0
            targetX = posX
            targetYaw = 0.24f
            transitionTo(State.IDLE, "idle_standing_01")
            return
        }

        activeCommand = cmd
        commandRemainingSec = cmd.durationSec ?: when (cmd.action) {
            BilluAction.DANCE -> 5.5f
            BilluAction.RUN -> 5.5f
            BilluAction.WALK -> 4.0f
            BilluAction.SLEEP -> 12.0f
            BilluAction.SIT, BilluAction.LIE_DOWN -> 8.0f
            BilluAction.GROOM, BilluAction.PLAY -> 4.5f
            BilluAction.HAPPY -> 3.5f
            BilluAction.CIRCLE -> 3.5f
            else -> 2.5f
        }
        commandRepeatsLeft = (cmd.repeatCount - 1).coerceAtLeast(0)

        when (cmd.action) {
            BilluAction.DANCE -> {
                targetX = posX
                targetYaw = 0.15f
                val clip = when (cmd.style) {
                    "circle" -> { spinCircleSpeed = 2.6f; "dance_circle_01" }
                    "celebrate" -> "dance_celebrate_01"
                    else -> "dance_paw_step_01"
                }
                transitionTo(State.DANCING, clip)
            }
            BilluAction.RUN -> {
                targetX = if (posX >= 0f) -stageBoundX * 0.85f else stageBoundX * 0.85f
                transitionTo(State.RUNNING, "run_loop_01")
            }
            BilluAction.WALK -> {
                targetX = when (cmd.direction) {
                    "left" -> -stageBoundX * 0.75f
                    "right" -> stageBoundX * 0.75f
                    "center" -> 0f
                    "away" -> stageBoundX * 0.65f
                    else -> if (posX >= 0f) -stageBoundX * 0.65f else stageBoundX * 0.65f
                }
                transitionTo(State.WALKING, "walk_loop_01")
            }
            BilluAction.JUMP -> {
                targetYaw = 0.20f
                transitionTo(State.JUMPING, "jump_01")
            }
            BilluAction.SIT -> {
                targetX = posX
                targetYaw = 0.22f
                transitionTo(State.SITTING, "idle_sitting_01")
            }
            BilluAction.LIE_DOWN -> {
                targetX = posX
                targetYaw = 0.24f
                transitionTo(State.RESTING, "rest_loaf_01")
            }
            BilluAction.SLEEP -> {
                targetX = posX
                targetYaw = 0.28f
                transitionTo(State.SLEEPING, "sleep_enter_01")
            }
            BilluAction.WAKE -> {
                targetYaw = 0.22f
                if (state == State.SLEEPING) transitionTo(State.WAKING, "sleep_exit_01")
                else transitionTo(State.WAKING, "stretch_full_01")
            }
            BilluAction.STRETCH -> {
                targetYaw = 0.24f
                transitionTo(State.WAKING, "stretch_full_01")
            }
            BilluAction.GROOM -> {
                targetYaw = 0.24f
                transitionTo(State.GROOMING, "groom_paw_01")
            }
            BilluAction.WAVE_PAW -> {
                targetYaw = 0.14f
                transitionTo(State.PLAYING, "play_wave_paw_01")
            }
            BilluAction.CIRCLE -> {
                spinCircleSpeed = 3.2f
                transitionTo(State.DANCING, "dance_circle_01")
            }
            BilluAction.TURN_AROUND -> {
                targetYaw = if (abs(yawRad) < 1.5f) PI.toFloat() else 0.22f
                transitionTo(State.WALKING, "turn_left_01")
            }
            BilluAction.PLAY -> {
                targetYaw = 0.18f
                transitionTo(State.PLAYING, "jump_pounce_prep_01")
            }
            BilluAction.HAPPY -> {
                targetYaw = 0.18f
                transitionTo(State.PLAYING, "dance_celebrate_01")
            }
            BilluAction.MEOW -> {
                targetYaw = 0.16f
                transitionTo(State.SPEAKING, "assistant_speaking_01")
            }
            BilluAction.STOP -> Unit
        }
    }

    fun onAssistantChanged(phase: Phase, mood: CatMood, talking: Boolean, mimic: Boolean) {
        // Do not overwrite an explicit user activity (dance, run, sleep, jump...) when assistant returns to IDLE/SPEAKING
        if (activeCommand != null && (phase == Phase.IDLE || phase == Phase.SPEAKING || mood == CatMood.HAPPY)) {
            return
        }
        if (touchLockSec > 0f && phase == Phase.IDLE && !talking) return

        when {
            talking || phase == Phase.SPEAKING -> {
                activeAssistantOverride = true
                targetX = posX
                targetYaw = 0.18f
                transitionTo(State.SPEAKING, if (mimic) "dance_paw_step_01" else "assistant_speaking_01")
            }
            phase == Phase.LISTENING -> {
                activeCommand = null
                spinCircleSpeed = 0f
                activeAssistantOverride = true
                targetX = posX
                targetYaw = 0.16f
                transitionTo(State.LISTENING, "assistant_listening_01")
            }
            phase == Phase.PROCESSING -> {
                activeAssistantOverride = true
                targetYaw = 0.20f
                transitionTo(State.THINKING, "assistant_thinking_01")
            }
            phase == Phase.EXECUTING -> {
                activeAssistantOverride = true
                targetYaw = 0.20f
                transitionTo(State.EXECUTING, "assistant_executing_01")
            }
            phase == Phase.AWAITING_USER -> {
                activeAssistantOverride = true
                targetYaw = 0.14f
                transitionTo(State.LISTENING, "idle_head_tilt_01")
            }
            mood == CatMood.HAPPY -> {
                activeAssistantOverride = true
                targetYaw = 0.22f
                transitionTo(State.PLAYING, if (mimic) "dance_celebrate_01" else "play_happy_01")
            }
            mood == CatMood.SAD -> {
                activeAssistantOverride = true
                targetYaw = 0.22f
                transitionTo(State.SAD, "assistant_failure_01")
            }
            else -> {
                if (activeAssistantOverride) {
                    activeAssistantOverride = false
                    inactivitySec = 0f
                    transitionTo(State.IDLE, "idle_standing_01")
                }
            }
        }
    }

    fun onTouch(head: Boolean) {
        activeCommand = null
        spinCircleSpeed = 0f
        inactivitySec = 0f
        touchLockSec = 2.4f
        targetX = posX
        targetYaw = 0.18f
        if (head) {
            transitionTo(State.CURIOUS, if (rng.nextBoolean()) "idle_slow_blink_01" else "idle_head_tilt_01")
        } else {
            transitionTo(State.PLAYING, if (rng.nextBoolean()) "play_wave_paw_01" else "play_happy_01")
        }
    }

    /** Interactive 3D drag-orbit: lets the user spin Billu 360 degrees to inspect his sides and back. */
    fun onOrbitDrag(dxRad: Float, dyRad: Float) {
        inactivitySec = 0f
        orbitHoldSec = 5.0f
        userYawVelocity = 0f
        userYawOffset = (userYawOffset + dxRad) % (2f * PI.toFloat())
        userPitchOffset = (userPitchOffset + dyRad).coerceIn(-0.25f, 0.28f)
        if (state == State.SLEEPING) transitionTo(State.IDLE, "idle_standing_01")
    }

    /** Applies smooth spin momentum when the user flicks/releases after dragging Billu in 3D. */
    fun onOrbitRelease(velYawRadPerSec: Float) {
        orbitHoldSec = 5.0f
        userYawVelocity = velYawRadPerSec.coerceIn(-7.5f, 7.5f)
    }

    /** Continuous finger-stroke petting: smoothly holds affectionate blink/loaf purr without restarting on every drag event. */
    fun onStroke(head: Boolean) {
        if (activeCommand != null || activeAssistantOverride) return
        inactivitySec = 0f
        touchLockSec = 2.6f
        targetX = posX
        targetYaw = 0.12f
        val targetClip = if (head) "idle_slow_blink_01" else "rest_loaf_01"
        val targetState = if (head) State.CURIOUS else State.RESTING
        if (state != targetState || currentClip != targetClip) {
            transitionTo(targetState, targetClip)
        }
    }

    /** Subtle environmental awareness from local battery broadcasts (zero permissions needed). */
    fun onAmbientPhoneState(batteryPct: Int, isCharging: Boolean) {
        lowBatteryMode = !isCharging && batteryPct in 1..15
        val prev = lastChargingState
        lastChargingState = isCharging
        if (prev == false && isCharging && activeCommand == null && !activeAssistantOverride && state != State.SLEEPING) {
            inactivitySec = 0f
            touchLockSec = 1.6f
            transitionTo(State.PLAYING, "play_happy_01")
        }
    }

    fun step(dtSec: Float, clipDurations: Map<String, Float>): FrameOutput {
        val dt = dtSec.coerceIn(0.001f, 0.1f)
        stateElapsed += dt
        if (touchLockSec > 0f) touchLockSec = (touchLockSec - dt).coerceAtLeast(0f)

        val cmd = activeCommand
        if (cmd != null) {
            commandRemainingSec -= dt
            if (commandRemainingSec <= 0f && currentClip !in ONE_SHOTS) {
                activeCommand = null
                spinCircleSpeed = 0f
                targetYaw = 0.22f
                transitionTo(State.IDLE, "idle_standing_01")
            }
        }

        val animRate = if (state in setOf(State.WALKING, State.RUNNING)) moveSpeedScale.coerceIn(0.6f, 1.5f) else 1.0f
        val dur = (clipDurations[currentClip] ?: 1.5f).coerceAtLeast(0.1f)
        val loopable = currentClip !in ONE_SHOTS
        if (loopable) {
            clipTimeSec = (clipTimeSec + dt * animRate) % dur
        } else {
            clipTimeSec += dt
            if (clipTimeSec >= dur) {
                clipTimeSec = dur
                onOneShotFinished()
            }
        }

        if (crossfadeRemaining > 0f) {
            val prevDur = (clipDurations[previousClip] ?: 1.5f).coerceAtLeast(0.1f)
            prevTimeSec = (prevTimeSec + dt) % prevDur
            crossfadeRemaining = (crossfadeRemaining - dt).coerceAtLeast(0f)
        } else {
            previousClip = null
        }

        if (activeCommand == null && !activeAssistantOverride && touchLockSec <= 0f) {
            inactivitySec += dt
            val prof = PROFILES[characterId] ?: PROFILES.getValue("ginger")
            val sleepThreshold = if (lowBatteryMode) (prof.sleepAfterSec * 0.45f) else prof.sleepAfterSec
            if (state in listOf(State.IDLE, State.SITTING, State.RESTING) && inactivitySec >= sleepThreshold) {
                transitionTo(State.SLEEPING, "sleep_enter_01")
            } else if (stateElapsed >= nextAutonomousSec && loopable) {
                nextAutonomousSec = rng.nextFloat() * 4.5f + 2.8f
                pickAutonomousAction(prof)
            }
        }

        // Translation across screen stage while walking or running
        if (state == State.RUNNING || (state == State.WALKING && currentClip != "turn_left_01")) {
            val dx = targetX - posX
            if (abs(dx) < 0.015f) {
                if (activeCommand?.action == BilluAction.RUN && commandRemainingSec > 0.4f) {
                    // Bounce back and forth across screen until run duration completes
                    targetX = if (posX >= 0f) -stageBoundX * 0.85f else stageBoundX * 0.85f
                } else {
                    posX = targetX
                    targetYaw = 0.24f
                    if (activeCommand?.action == BilluAction.WALK) {
                        activeCommand = null
                    }
                    transitionTo(State.IDLE, "idle_standing_01")
                }
            } else {
                val moveDir = if (dx > 0f) 1f else -1f
                targetYaw = atan2(moveDir, 0.14f)
                val baseSpeed = if (state == State.RUNNING) 0.42f else 0.14f
                posX += moveDir * minOf(abs(dx), baseSpeed * animRate * dt)
            }
        }

        if (spinCircleSpeed > 0f) {
            yawRad = (yawRad + spinCircleSpeed * dt) % (2f * PI.toFloat())
        } else {
            yawRad = lerpAngle(yawRad, targetYaw, minOf(1f, dt * 6.0f))
        }

        // Update 3D manual orbit inertia & hold window; return smoothly when walking or idle after 5s
        if (abs(userYawVelocity) > 0.01f) {
            userYawOffset = (userYawOffset + userYawVelocity * dt) % (2f * PI.toFloat())
            userYawVelocity *= exp(-4.2f * dt)
            if (abs(userYawVelocity) < 0.02f) userYawVelocity = 0f
        }
        val moving = state == State.WALKING || state == State.RUNNING || spinCircleSpeed > 0f
        if (orbitHoldSec > 0f && !moving) {
            orbitHoldSec = (orbitHoldSec - dt).coerceAtLeast(0f)
        } else if (abs(userYawOffset) > 0.005f || abs(userPitchOffset) > 0.005f) {
            val ease = minOf(1f, dt * 3.0f)
            userYawOffset = lerpAngle(userYawOffset, 0f, ease)
            userPitchOffset += (0f - userPitchOffset) * ease
            if (abs(userYawOffset) < 0.005f) userYawOffset = 0f
            if (abs(userPitchOffset) < 0.005f) userPitchOffset = 0f
        }

        val alpha = if (previousClip != null && crossfadeRemaining > 0f) (crossfadeRemaining / CROSSFADE_SEC).coerceIn(0f, 1f) else 0f
        val orbiting = orbitHoldSec > 4.2f || abs(userYawVelocity) > 0.05f
        val fps = when {
            orbiting -> 30
            state == State.SLEEPING -> 5
            state == State.RESTING -> 10
            state in setOf(State.WALKING, State.RUNNING, State.JUMPING, State.PLAYING, State.DANCING, State.SPEAKING) -> 30
            else -> if (lowBatteryMode) 12 else 16
        }
        return FrameOutput(
            primaryClip = currentClip,
            clipTimeSec = clipTimeSec,
            previousClip = previousClip,
            previousTimeSec = prevTimeSec,
            crossfadeAlpha = alpha,
            xMeters = posX,
            yawRad = yawRad + userYawOffset,
            pitchRad = userPitchOffset,
            targetFps = fps,
            performingCommand = activeCommand != null,
        )
    }

    private fun onOneShotFinished() {
        val cmd = activeCommand
        if (cmd?.action == BilluAction.JUMP && commandRepeatsLeft > 0) {
            commandRepeatsLeft--
            clipTimeSec = 0f
            return
        }
        if (cmd?.action == BilluAction.PLAY) {
            when (currentClip) {
                "jump_pounce_prep_01" -> { switchClip("jump_pounce_01"); return }
                "jump_pounce_01" -> { switchClip("play_bat_object_01"); return }
            }
        }
        when (currentClip) {
            "sleep_enter_01" -> switchClip("sleep_loop_01")
            "sit_enter_01" -> switchClip("idle_sitting_01")
            "sleep_exit_01" -> {
                state = State.WAKING
                switchClip("stretch_full_01")
            }
            "sit_exit_01", "stretch_full_01" -> {
                if (state == State.RUNNING) switchClip("run_loop_01")
                else if (state == State.WALKING) switchClip("walk_loop_01")
                else {
                    if (cmd?.action in setOf(BilluAction.WAKE, BilluAction.STRETCH)) activeCommand = null
                    transitionTo(State.IDLE, "idle_standing_01")
                }
            }
            "jump_01", "play_wave_paw_01", "turn_left_01" -> {
                activeCommand = null
                targetYaw = 0.22f
                transitionTo(State.IDLE, "idle_standing_01")
            }
            else -> {
                if (state == State.SLEEPING) switchClip("sleep_loop_01")
                else if (state == State.SITTING || state == State.GROOMING) switchClip("idle_sitting_01")
                else transitionTo(State.IDLE, "idle_standing_01")
            }
        }
    }

    private fun pickAutonomousAction(p: Personality) {
        if (state == State.SLEEPING) {
            if (rng.nextFloat() < 0.12f) transitionTo(State.IDLE, "idle_standing_01")
            return
        }
        val pool = buildList {
            add(State.IDLE to "idle_blink_01" to 1.2f)
            add(State.IDLE to "idle_slow_blink_01" to 1.0f)
            add(State.IDLE to "idle_ear_twitch_01" to 0.9f)
            add(State.IDLE to "idle_tail_swish_01" to 1.0f)
            add(State.CURIOUS to "idle_look_around_01" to p.curiousWeight)
            add(State.CURIOUS to "idle_head_tilt_01" to p.curiousWeight * 0.8f)
            add(State.CURIOUS to "idle_curious_01" to p.curiousWeight * 0.7f)
            add(State.SITTING to "idle_sitting_01" to p.sitWeight)
            add(State.RESTING to "rest_loaf_01" to p.sitWeight * 0.6f)
            add(State.GROOMING to "groom_paw_01" to p.groomWeight)
            add(State.GROOMING to "groom_face_01" to p.groomWeight * 0.7f)
            add(State.PLAYING to "stretch_full_01" to p.playWeight * 0.7f)
            add(State.WALKING to "walk_loop_01" to p.walkWeight)
        }
        val filtered = pool.filter { it.first.second != lastAutoClip }.ifEmpty { pool }
        val total = filtered.sumOf { it.second.toDouble() }.toFloat()
        var r = rng.nextFloat() * total
        var chosen = filtered.first().first
        for ((pair, w) in filtered) {
            r -= w
            if (r <= 0f) { chosen = pair; break }
        }
        lastAutoClip = chosen.second
        if (chosen.first == State.WALKING) {
            targetX = (rng.nextFloat() * 2f - 1f) * stageBoundX * 0.8f
            if (abs(targetX - posX) < 0.08f) targetX = -posX.coerceAtLeast(0.10f)
        }
        transitionTo(chosen.first, chosen.second)
    }

    private fun transitionTo(nextState: State, nextClip: String) {
        val bridge = when {
            state == State.SLEEPING && nextState != State.SLEEPING && currentClip != "sleep_exit_01" -> "sleep_exit_01"
            state in setOf(State.SITTING, State.GROOMING, State.RESTING) && nextState in setOf(State.WALKING, State.RUNNING) -> "sit_exit_01"
            state == State.IDLE && nextClip == "idle_sitting_01" -> "sit_enter_01"
            else -> null
        }
        state = nextState
        stateElapsed = 0f
        if (bridge != null && bridge != currentClip) switchClip(bridge) else switchClip(nextClip)
    }

    private fun switchClip(nextClip: String) {
        if (nextClip == currentClip) return
        previousClip = currentClip
        prevTimeSec = clipTimeSec
        currentClip = nextClip
        clipTimeSec = 0f
        crossfadeRemaining = CROSSFADE_SEC
    }

    private fun lerpAngle(a: Float, b: Float, t: Float): Float {
        var diff = (b - a) % (2f * PI.toFloat())
        if (diff > PI) diff -= 2f * PI.toFloat()
        if (diff < -PI) diff += 2f * PI.toFloat()
        return a + diff * t
    }

    companion object {
        private const val CROSSFADE_SEC = 0.25f

        private val ONE_SHOTS = setOf(
            "idle_blink_01", "idle_slow_blink_01", "idle_head_tilt_01", "idle_ear_twitch_01",
            "walk_start_01", "walk_stop_01", "turn_left_01", "turn_right_01",
            "sit_enter_01", "sit_exit_01", "sleep_enter_01", "sleep_exit_01",
            "wake_yawn_01", "stretch_full_01", "stretch_front_legs_01",
            "groom_head_shake_01", "jump_01", "jump_pounce_prep_01", "jump_pounce_01",
            "play_wave_paw_01", "assistant_confused_01", "assistant_failure_01",
        )

        val PROFILES = mapOf(
            "ginger" to Personality(walkWeight = 1.2f, curiousWeight = 1.3f, groomWeight = 1.0f, sitWeight = 1.1f, playWeight = 1.3f, sleepAfterSec = 45f),
            "silver" to Personality(walkWeight = 1.7f, curiousWeight = 1.4f, groomWeight = 0.9f, sitWeight = 0.8f, playWeight = 1.7f, sleepAfterSec = 60f),
            "tuxedo" to Personality(walkWeight = 1.3f, curiousWeight = 1.5f, groomWeight = 1.1f, sitWeight = 1.1f, playWeight = 1.2f, sleepAfterSec = 55f),
            "brown-tabby" to Personality(walkWeight = 0.9f, curiousWeight = 1.2f, groomWeight = 1.3f, sitWeight = 1.5f, playWeight = 0.9f, sleepAfterSec = 35f),
        )
    }
}
