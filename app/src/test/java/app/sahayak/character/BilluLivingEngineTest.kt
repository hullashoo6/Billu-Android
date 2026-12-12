package app.sahayak.character

import app.sahayak.ui.CatMood
import app.sahayak.ui.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BilluLivingEngineTest {
    private val durations = mapOf(
        "idle_standing_01" to 3.0f,
        "idle_blink_01" to 1.2f,
        "idle_sitting_01" to 3.0f,
        "walk_loop_01" to 0.8f,
        "run_loop_01" to 0.6f,
        "dance_paw_step_01" to 2.0f,
        "dance_circle_01" to 2.0f,
        "dance_celebrate_01" to 2.0f,
        "jump_01" to 1.0f,
        "sleep_enter_01" to 1.4f,
        "sleep_loop_01" to 4.0f,
        "sleep_exit_01" to 1.8f,
        "stretch_full_01" to 2.0f,
        "assistant_listening_01" to 2.4f,
        "assistant_speaking_01" to 1.6f,
        "play_happy_01" to 2.0f,
    )

    @Test
    fun compactDanceRunAndListen() {
        val eng = BilluLivingEngine("ginger", seed = 81)
        eng.setStageHalfWidth(.46f)
        eng.executeCommand(BilluCommandParser.parse("बिल्लू नाचो")!!)
        val steps = List(105) { eng.step(.05f,durations) }
        assertTrue(steps.map { it.primaryClip }.toSet().containsAll(listOf("dance_paw_step_01","dance_circle_01","dance_celebrate_01")))
        assertTrue(steps[0].crossfadeAlpha < steps[3].crossfadeAlpha)
        eng.executeCommand(BilluCommandParser.parse("पूरे स्क्रीन पर दौड़ो")!!)
        val run = List(105) { eng.step(.05f,durations).xMeters }
        assertTrue(run.all { kotlin.math.abs(it) <= .46f })
        assertTrue(run.min() < -.31f && run.max() > .31f)
        assertTrue(run.zipWithNext().all { (a,b) -> kotlin.math.abs(b-a) < .032f })
        eng.onOrbitDrag(3f,.2f)
        eng.onAssistantChanged(Phase.LISTENING, CatMood.HAPPY, false, false)
        val front=eng.step(.05f,durations)
        assertTrue(kotlin.math.abs(front.yawRad)<.2f)
        assertFalse(front.performingCommand)
    }

    @Test
    fun assistantStatesDriveCorrespondingAnimations() {
        val eng = BilluLivingEngine("ginger", seed = 7)
        eng.onAssistantChanged(Phase.LISTENING, CatMood.IDLE, talking = false, mimic = false)
        assertEquals("assistant_listening_01", eng.step(0.05f, durations).primaryClip)

        eng.onAssistantChanged(Phase.SPEAKING, CatMood.HAPPY, talking = true, mimic = false)
        assertEquals("assistant_speaking_01", eng.step(0.05f, durations).primaryClip)
    }

    @Test
    fun sleepTransitionUsesWakeBridgeBeforeListening() {
        val eng = BilluLivingEngine("brown-tabby", seed = 42)
        // Advance past sleep threshold (35s for brown-tabby)
        repeat(400) { eng.step(0.1f, durations) }
        val sleepingClip = eng.step(0.05f, durations).primaryClip
        assertTrue("Expected sleep clip, got $sleepingClip", sleepingClip.startsWith("sleep_"))

        // Interrupting with listening must use sleep_exit_01 rather than teleporting
        eng.onAssistantChanged(Phase.LISTENING, CatMood.IDLE, talking = false, mimic = false)
        assertEquals("sleep_exit_01", eng.step(0.05f, durations).primaryClip)
    }

    @Test
    fun touchPettingStaysWithinStageBounds() {
        val eng = BilluLivingEngine("silver", seed = 11)
        eng.setStageHalfWidth(0.10f)
        eng.onTouch(head = false)
        val out = eng.step(0.05f, durations)
        assertNotEquals("idle_standing_01", out.primaryClip)
        assertTrue(out.xMeters in -0.10f..0.10f)
    }

    @Test
    fun hindiCommandsParseCatActionsWithoutCollidingWithPhoneCommands() {
        assertEquals(BilluAction.DANCE, BilluCommandParser.parse("बिल्लू, नाचो")?.action)
        val timedDance = BilluCommandParser.parse("बिल्लू, दस सेकंड तक नाचो")
        assertNotNull(timedDance)
        assertEquals(BilluAction.DANCE, timedDance?.action)
        assertEquals(10f, timedDance?.durationSec)

        val repeatJump = BilluCommandParser.parse("बिल्लू, तीन बार कूदो")
        assertNotNull(repeatJump)
        assertEquals(BilluAction.JUMP, repeatJump?.action)
        assertEquals(3, repeatJump?.repeatCount)

        val slowWalk = BilluCommandParser.parse("बिल्लू, धीरे-धीरे चलो")
        assertNotNull(slowWalk)
        assertEquals(BilluAction.WALK, slowWalk?.action)
        assertEquals(0.55f, slowWalk?.speedScale)

        assertEquals(BilluAction.RUN, BilluCommandParser.parse("पूरे स्क्रीन पर दौड़ो")?.action)
        assertEquals(BilluAction.SIT, BilluCommandParser.parse("बैठ जाओ")?.action)
        assertEquals(BilluAction.LIE_DOWN, BilluCommandParser.parse("लेट जाओ")?.action)
        assertEquals(BilluAction.SLEEP, BilluCommandParser.parse("सो जाओ")?.action)
        assertEquals(BilluAction.WAKE, BilluCommandParser.parse("उठो")?.action)
        assertEquals(BilluAction.WAVE_PAW, BilluCommandParser.parse("पंजा दो")?.action)
        assertEquals(BilluAction.CIRCLE, BilluCommandParser.parse("गोल घूमो")?.action)
        assertEquals(BilluAction.PLAY, BilluCommandParser.parse("खेलो")?.action)
        assertEquals(BilluAction.MEOW, BilluCommandParser.parse("म्याऊँ करो")?.action)
        assertEquals(BilluAction.STOP, BilluCommandParser.parse("बिल्लू, बस करो")?.action)

        // Phone control sentences must NOT be intercepted as cat activities
        assertNull(BilluCommandParser.parse("टॉर्च जला दो"))
        assertNull(BilluCommandParser.parse("फोन धीमा चल रहा है"))
        assertNull(BilluCommandParser.parse("सेटिंग खोल दो"))
        assertNull(BilluCommandParser.parse("अलार्म बंद करो"))
    }

    @Test
    fun executeCommandDrivesDanceRunJumpSleepWakeAndStop() {
        val eng = BilluLivingEngine("ginger", seed = 5)
        eng.setStageHalfWidth(0.24f)

        val dance = BilluCommandParser.parse("बिल्लू, नाचो", seqId = 1L)!!
        eng.executeCommand(dance)
        val danceOut = eng.step(0.05f, durations)
        assertEquals("dance_paw_step_01", danceOut.primaryClip)
        assertTrue(danceOut.performingCommand)

        // Assistant IDLE/SPEAKING must not clobber explicit dance command
        eng.onAssistantChanged(Phase.SPEAKING, CatMood.HAPPY, talking = true, mimic = false)
        assertEquals("dance_paw_step_01", eng.step(0.05f, durations).primaryClip)

        val run = BilluCommandParser.parse("बिल्लू, दौड़ो", seqId = 2L)!!
        eng.executeCommand(run)
        val startX = eng.step(0.05f, durations).xMeters
        var moved = false
        repeat(10) {
            val stepOut = eng.step(0.1f, durations)
            assertEquals("run_loop_01", stepOut.primaryClip)
            if (kotlin.math.abs(stepOut.xMeters - startX) > 0.02f) moved = true
        }
        assertTrue("Expected RUN command to move across stage", moved)

        val jump3 = BilluCommandParser.parse("बिल्लू तीन बार कूदो", seqId = 3L)!!
        eng.executeCommand(jump3)
        assertEquals("jump_01", eng.step(0.05f, durations).primaryClip)
        // Advance through ~2.2 jumps: should still be performing 3-jump sequence at 2.2s
        repeat(22) { eng.step(0.1f, durations) }
        assertTrue(eng.step(0.05f, durations).performingCommand)

        val sleep = BilluCommandParser.parse("सो जाओ", seqId = 4L)!!
        eng.executeCommand(sleep)
        assertEquals("sleep_enter_01", eng.step(0.05f, durations).primaryClip)
        val wake = BilluCommandParser.parse("उठो", seqId = 5L)!!
        eng.executeCommand(wake)
        assertEquals("sleep_exit_01", eng.step(0.05f, durations).primaryClip)

        val stop = BilluCommandParser.parse("बस करो", seqId = 6L)!!
        eng.executeCommand(stop)
        val stopped = eng.step(0.05f, durations)
        assertEquals("idle_standing_01", stopped.primaryClip)
        assertFalse(stopped.performingCommand)
    }

    @Test
    fun strokePettingAmbientBatteryAndSoundOverlapFlagsWork() {
        val meow = BilluCommandParser.parse("म्याऊँ करो")!!
        assertFalse("MEOW must play OGG cleanly without TTS overlapping", meow.speakReply)
        val wake = BilluCommandParser.parse("उठो")!!
        assertTrue(wake.speakReply && wake.replyDelayMs > 0L)

        val eng = BilluLivingEngine("ginger", seed = 3)
        eng.onStroke(head = true)
        val stroked1 = eng.step(0.05f, durations)
        assertEquals("idle_slow_blink_01", stroked1.primaryClip)
        eng.onStroke(head = true)
        val stroked2 = eng.step(0.05f, durations)
        assertEquals("idle_slow_blink_01", stroked2.primaryClip)

        // Charger plugged in triggers happy reaction when idle
        eng.onAmbientPhoneState(batteryPct = 50, isCharging = false)
        // Advance past touchLock (2.6s)
        repeat(30) { eng.step(0.1f, durations) }
        eng.onAmbientPhoneState(batteryPct = 50, isCharging = true)
        assertEquals("play_happy_01", eng.step(0.05f, durations).primaryClip)

        // Low battery enters sleep earlier (~20.25s instead of 45s) and drops FPS to 5
        eng.onAmbientPhoneState(batteryPct = 10, isCharging = false)
        repeat(230) { eng.step(0.1f, durations) }
        val lowBattOut = eng.step(0.05f, durations)
        assertTrue("Expected early sleep in low battery, got ${lowBattOut.primaryClip}", lowBattOut.primaryClip.startsWith("sleep_"))
        assertEquals(5, lowBattOut.targetFps)

        // Interactive 360-degree 3D orbit wakes from sleep, applies pitch/yaw + inertia smoothly
        eng.onOrbitDrag(dxRad = 1.6f, dyRad = 0.15f)
        eng.onOrbitRelease(velYawRadPerSec = 2.0f)
        val orbOut = eng.step(0.05f, durations)
        assertTrue("Expected yaw > 1.5 rad after 3D drag, got ${orbOut.yawRad}", orbOut.yawRad > 1.5f)
        assertEquals(0.15f, orbOut.pitchRad, 0.01f)
        assertEquals(30, orbOut.targetFps)
    }

    @Test fun attentionLeadsHeadAndSettlesForRun() {
        val b = BilluLivingEngine()
        var led = false
        repeat(110) {
            b.step(.01f, durations)
            if (kotlin.math.abs(b.glance) > kotlin.math.abs(b.headFollow) + .001f) led = true
        }
        assertTrue(led)
        b.executeCommand(CharacterCommand(999, BilluAction.RUN, "दौड़ो"))
        repeat(100) { b.step(.01f, durations) }
        assertEquals(0f, b.headFollow, .012f)
        assertEquals(0f, b.earFlick, .001f)
    }

    @Test fun groomingUnderstandsHindiAndHinglishAndRespectsStops() {
        for (phrase in listOf("अपने बाल साफ करो", "बिल्लू पंजे चाटो", "groom", "billu panje chaato", "apne baal saaf karo")) {
            assertEquals(phrase, BilluAction.GROOM, BilluCommandParser.parse(phrase)?.action)
        }
        for (phrase in listOf("पंजा मत चाटो", "पंजा साफ नहीं करो", "मत नाचो", "do not groom", "groom mat karo", "लिस्ट साफ करो")) {
            assertNull(phrase, BilluCommandParser.parse(phrase))
        }
        val cat = BilluLivingEngine()
        cat.executeCommand(requireNotNull(BilluCommandParser.parse("groom")))
        cat.step(.05f, durations)
        cat.executeCommand(requireNotNull(BilluCommandParser.parse("पंजे चाटना बंद करो")))
        assertFalse(cat.step(.05f, durations).performingCommand)
    }

    @Test fun washVisitsPawFaceAndChestAndCanBeInterrupted() {
        val b = BilluLivingEngine()
        val cmd = requireNotNull(BilluCommandParser.parse("पंजे चाटो"))
        assertEquals(BilluAction.GROOM, cmd.action)
        assertNull(BilluCommandParser.parse("लिस्ट साफ करो"))
        b.executeCommand(cmd)
        val frames = List(100) { b.step(.05f, emptyMap()) }
        assertEquals(listOf("groom_paw_01","groom_face_01","groom_chest_01","idle_standing_01"),
            frames.map { it.primaryClip }.distinct())
        assertFalse(frames.last().performingCommand)
        b.executeCommand(cmd)
        b.onAssistantChanged(Phase.LISTENING, CatMood.IDLE, false, false)
        assertEquals("assistant_listening_01", b.step(.05f, durations).primaryClip)
    }
}
