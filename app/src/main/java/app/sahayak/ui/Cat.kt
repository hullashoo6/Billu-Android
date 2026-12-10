package app.sahayak.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** What the cat is doing; drives its face and body. */
enum class CatMood { IDLE, LISTENING, THINKING, HAPPY, SAD }

/** The cat's drawing box, in its own units. Everything is scaled to fit the composable. */
private const val W = 300f
private const val H = 340f
/** Right shoulder in cat units: the pointing arm starts here. */
val CAT_SHOULDER = Offset(205f, 238f)
val CAT_BOX = Size(W, H)

private val Fur = Color(0xFFF0A04B)
private val FurDark = Color(0xFFD9782A)
private val Stripe = Color(0xFFC0621C)
private val Cream = Color(0xFFFFF1DC)
private val Pink = Color(0xFFF59AA5)
private val Ink = Color(0xFF2B1D14)
private val Iris = Color(0xFFE0A21B)
private val MouthIn = Color(0xFF7A2430)

/**
 * बिल्लू — the app's own original cat character, drawn in code.
 * @param talking true while the voice is speaking; [wordPulse] (uptime ms) opens the mouth on each word.
 * @param micLevel 0..1 loudness while listening: the ears twitch with the user's voice.
 * @param pointAngle when set (radians, screen space, 0 = right, +π/2 = down), the right paw points that way.
 */
@Composable
fun Cat(
    mood: CatMood,
    talking: Boolean,
    wordPulse: Long,
    micLevel: Float,
    pointAngle: Float?,
    modifier: Modifier = Modifier,
    onTap: (head: Boolean) -> Unit = {},
) {
    val loop = rememberInfiniteTransition(label = "cat")
    val breathe by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    val sway by loop.animateFloat(-1f, 1f, infiniteRepeatable(tween(if (mood == CatMood.HAPPY) 500 else 1700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "tail")
    val chatter by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(150, easing = LinearEasing), RepeatMode.Reverse), label = "chatter")
    val think by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "think")

    val blink = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2200, 5200))
            blink.animateTo(0.08f, tween(70)); blink.animateTo(1f, tween(110))
            if (Random.nextInt(5) == 0) { delay(120); blink.animateTo(0.08f, tween(70)); blink.animateTo(1f, tween(110)) }
        }
    }
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(wordPulse) { if (wordPulse > 0) { pulse.snapTo(1f); pulse.animateTo(0f, tween(260)) } }
    val earPerk by animateFloatAsState(if (mood == CatMood.LISTENING) 1f + micLevel * 0.6f else if (mood == CatMood.SAD) -1f else 0f, label = "ears")
    val armLift by animateFloatAsState(if (pointAngle != null) 1f else 0f, tween(350), label = "arm")
    val mouthOpen = if (talking) max(pulse.value, 0.25f + chatter * 0.55f) else if (mood == CatMood.HAPPY) 0.35f else 0f

    Canvas(modifier
        .semantics { contentDescription = "बिल्लू बिल्ली" }
        .pointerInput(Unit) {
            detectTapGestures { p ->
                val s = min(size.width / W, size.height / H)
                val ox = (size.width - W * s) / 2; val oy = (size.height - H * s) / 2
                onTap((p.y - oy) / s < 215f && (p.x - ox) / s in 40f..260f)
            }
        }) {
        val s = min(size.width / W, size.height / H)
        translate((size.width - W * s) / 2, (size.height - H * s) / 2) {
            withTransform({ scale(s, s, pivot = Offset.Zero) }) {
                drawCat(mood, breathe, sway, blink.value, mouthOpen, earPerk, think, pointAngle, armLift)
            }
        }
    }
}

private fun DrawScope.drawCat(
    mood: CatMood, breathe: Float, sway: Float, blink: Float, mouth: Float, earPerk: Float,
    think: Float, pointAngle: Float?, armLift: Float,
) {
    // Soft shadow
    drawOval(Color.Black.copy(alpha = 0.10f), Offset(70f, 322f), Size(160f, 18f))

    // Tail (behind the body)
    val tail = Path().apply {
        moveTo(215f, 290f)
        cubicTo(270f, 300f, 285f + sway * 10f, 240f, 262f + sway * 22f, 186f)
    }
    drawPath(tail, FurDark, style = Stroke(26f, cap = StrokeCap.Round))
    drawPath(tail, Fur, style = Stroke(18f, cap = StrokeCap.Round))
    drawCircle(Cream, 11f, Offset(262f + sway * 22f, 186f))

    val bob = breathe * 3f
    // Body
    drawOval(Brush.verticalGradient(listOf(Fur, FurDark), 200f, 330f), Offset(70f, 200f + bob), Size(160f, 128f - bob))
    drawOval(Cream, Offset(103f, 240f + bob), Size(94f, 80f - bob))
    // Feet
    drawOval(FurDark, Offset(84f, 312f), Size(54f, 24f)); drawOval(FurDark, Offset(162f, 312f), Size(54f, 24f))
    drawOval(Cream, Offset(92f, 318f), Size(38f, 14f)); drawOval(Cream, Offset(170f, 318f), Size(38f, 14f))
    // Left paw resting
    drawOval(Fur, Offset(82f, 262f + bob), Size(38f, 46f)); drawOval(Cream, Offset(86f, 290f + bob), Size(30f, 16f))

    // Right arm: resting, or raised to point
    if (pointAngle == null && armLift < 0.01f) {
        drawOval(Fur, Offset(180f, 262f + bob), Size(38f, 46f)); drawOval(Cream, Offset(184f, 290f + bob), Size(30f, 16f))
    } else {
        val a = pointAngle ?: (-PI / 4).toFloat()
        val len = 30f + 60f * armLift
        val start = Offset(CAT_SHOULDER.x, CAT_SHOULDER.y + bob)
        val end = Offset(start.x + cos(a) * len, start.y + sin(a) * len)
        drawLine(FurDark, start, end, 30f, StrokeCap.Round)
        drawLine(Fur, start, end, 24f, StrokeCap.Round)
        drawCircle(Cream, 15f, end)
        // Toe beans on the pointing paw
        val ux = cos(a); val uy = sin(a)
        drawCircle(Pink, 4f, Offset(end.x + ux * 9f, end.y + uy * 9f))
        drawCircle(Pink, 3f, Offset(end.x + ux * 6f - uy * 7f, end.y + uy * 6f + ux * 7f))
        drawCircle(Pink, 3f, Offset(end.x + ux * 6f + uy * 7f, end.y + uy * 6f - ux * 7f))
    }

    // ---------------- head
    val tilt = when (mood) { CatMood.THINKING -> -6f + think * 3f; CatMood.LISTENING -> 5f; else -> 0f }
    rotate(tilt, pivot = Offset(150f, 200f)) {
        translate(0f, -bob * 0.6f) { drawHead(mood, blink, mouth, earPerk, think) }
    }
}

private fun DrawScope.drawHead(mood: CatMood, blink: Float, mouth: Float, earPerk: Float, think: Float) {
    // Ears: perk up/out while listening, droop when sad
    fun ear(left: Boolean) {
        val pivot = Offset(if (left) 100f else 200f, 80f)
        rotate(degrees = (if (left) -1f else 1f) * (earPerk * 8f), pivot = pivot) {
            val outer = Path().apply {
                if (left) { moveTo(60f, 105f); lineTo(78f, 12f); lineTo(140f, 62f) } else { moveTo(240f, 105f); lineTo(222f, 12f); lineTo(160f, 62f) }
                close()
            }
            drawPath(outer, Fur)
            val inner = Path().apply {
                if (left) { moveTo(76f, 92f); lineTo(86f, 34f); lineTo(124f, 66f) } else { moveTo(224f, 92f); lineTo(214f, 34f); lineTo(176f, 66f) }
                close()
            }
            drawPath(inner, Pink)
        }
    }
    ear(true); ear(false)

    drawOval(Brush.verticalGradient(listOf(Fur, FurDark), 50f, 230f), Offset(48f, 52f), Size(204f, 178f))
    // Forehead stripes (tabby)
    drawLine(Stripe, Offset(150f, 58f), Offset(150f, 88f), 7f, StrokeCap.Round)
    drawLine(Stripe, Offset(128f, 62f), Offset(133f, 86f), 6f, StrokeCap.Round)
    drawLine(Stripe, Offset(172f, 62f), Offset(167f, 86f), 6f, StrokeCap.Round)
    // Side cheek stripes
    drawLine(Stripe, Offset(52f, 150f), Offset(72f, 154f), 5f, StrokeCap.Round)
    drawLine(Stripe, Offset(248f, 150f), Offset(228f, 154f), 5f, StrokeCap.Round)

    // Muzzle and cheeks
    drawOval(Cream, Offset(104f, 158f), Size(92f, 62f))
    drawCircle(Pink.copy(alpha = 0.35f), 15f, Offset(88f, 178f))
    drawCircle(Pink.copy(alpha = 0.35f), 15f, Offset(212f, 178f))

    // Eyes
    val look = when (mood) { CatMood.THINKING -> Offset(-5f, -7f); CatMood.LISTENING -> Offset(0f, -2f); else -> Offset(0f, 0f) }
    for (ex in listOf(112f, 188f)) {
        if (mood == CatMood.HAPPY) {
            drawArc(Ink, 200f, 140f, false, Offset(ex - 18f, 126f), Size(36f, 30f), style = Stroke(6f, cap = StrokeCap.Round))
            continue
        }
        val h = 54f * blink * (if (mood == CatMood.SAD) 0.8f else 1f)
        drawOval(Color.White, Offset(ex - 23f, 140f - h / 2), Size(46f, h))
        if (blink > 0.3f) {
            val c = Offset(ex + look.x, 142f + look.y)
            drawCircle(Iris, 15f * min(1f, blink * 1.2f), c)
            drawCircle(Ink, 8.5f, c)
            drawCircle(Color.White, 4f, Offset(c.x + 5f, c.y - 6f))
        }
        if (mood == CatMood.SAD) drawLine(Stripe, Offset(ex - 20f, 104f + if (ex < 150) 6f else 0f), Offset(ex + 18f, 104f + if (ex < 150) 0f else 6f), 5f, StrokeCap.Round)
    }

    // Nose
    val nose = Path().apply { moveTo(140f, 168f); lineTo(160f, 168f); lineTo(150f, 180f); close() }
    drawPath(nose, Pink)

    // Mouth: closed "w" smile, or open with tongue, sized by [mouth]
    if (mouth < 0.06f) {
        val smile = if (mood == CatMood.SAD) -1f else 1f
        drawArc(Ink, if (smile > 0) 0f else 180f, 180f, false, Offset(134f, 174f), Size(16f, 14f), style = Stroke(3.5f, cap = StrokeCap.Round))
        drawArc(Ink, if (smile > 0) 0f else 180f, 180f, false, Offset(150f, 174f), Size(16f, 14f), style = Stroke(3.5f, cap = StrokeCap.Round))
    } else {
        val mh = 8f + 26f * mouth
        drawLine(Ink, Offset(150f, 180f), Offset(150f, 186f), 3f)
        drawOval(MouthIn, Offset(134f, 186f), Size(32f, mh))
        drawOval(Pink, Offset(140f, 186f + mh * 0.45f), Size(20f, mh * 0.5f))
    }

    // Whiskers
    for (i in 0..2) {
        val y = 180f + i * 9f
        drawLine(Ink.copy(alpha = 0.55f), Offset(108f, y), Offset(46f, y - 10f + i * 10f), 2.2f, StrokeCap.Round)
        drawLine(Ink.copy(alpha = 0.55f), Offset(192f, y), Offset(254f, y - 10f + i * 10f), 2.2f, StrokeCap.Round)
    }

    // Thinking dots
    if (mood == CatMood.THINKING) for (i in 0..2) {
        drawCircle(Color.White.copy(alpha = 0.4f + 0.6f * ((think + i / 3f) % 1f)), 7f + i * 2f, Offset(232f + i * 18f, 52f - i * 16f))
    }
}
