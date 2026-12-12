package app.sahayak.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sahayak.R
import app.sahayak.engine.Awaiting
import kotlin.math.atan2
import kotlin.math.min

private val SUGGESTIONS = listOf("टॉर्च जला दो", "बैटरी कितनी है", "आवाज़ कम करो", "फोन धीमा चल रहा है",
    "पाँच मिनट का टाइमर लगाओ", "कल सुबह सात बजे का अलार्म लगाओ", "मेरी नकल करो")

/**
 * The main screen: one cat, one speech bubble, one big mic. Everything else is one tap away.
 * When [UiState.pointAt] is set, the cat raises its paw towards that control and a pulsing ring marks it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AssistantViewModel, st: UiState, hasMic: () -> Boolean) {
    val c = vm.container()
    val settings by vm.settings.collectAsState()
    val charCmd by vm.characterCommand.collectAsState()
    val talking by c.speechOut.speaking.collectAsState()
    val wordPulse by c.speechOut.wordPulse.collectAsState()
    val dark = isSystemInDarkTheme()
    val targets = remember { mutableStateMapOf<TapTarget, Rect>() }
    var catRect by remember { mutableStateOf<Rect?>(null) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    var showHistory by rememberSaveable { mutableStateOf(false) }

    fun Modifier.target(t: TapTarget) = this.onGloballyPositioned { targets[t] = it.boundsInRoot() }

    val bg = if (dark) Brush.verticalGradient(listOf(Color(0xFF191511), Color(0xFF251D18), Color(0xFF30231A)))
             else Brush.verticalGradient(listOf(Color(0xFFFFF8F0), Color(0xFFFFEBDC), Color(0xFFFCDCC8)))

    val pointTarget = st.pointAt?.let { targets[it] }
    val pointAngle = run {
        val cr = catRect ?: return@run null
        val tr = pointTarget ?: return@run null
        val s = min(cr.width / CAT_BOX.width, cr.height / CAT_BOX.height)
        val ox = cr.left + (cr.width - CAT_BOX.width * s) / 2; val oy = cr.top + (cr.height - CAT_BOX.height * s) / 2
        val sh = Offset(ox + CAT_SHOULDER.x * s, oy + CAT_SHOULDER.y * s)
        atan2(tr.center.y - sh.y, tr.center.x - sh.x)
    }
    val mood = when {
        st.phase == Phase.LISTENING -> CatMood.LISTENING
        st.phase == Phase.PROCESSING || st.phase == Phase.EXECUTING -> CatMood.THINKING
        else -> st.mood
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            // ---------------- top bar
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("बिल्लू", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f), maxLines = 1)
                RoundIcon(Icons.AutoMirrored.Filled.List, "पिछली बातचीत") { showHistory = true }
                RoundIcon(Icons.Default.Info, "मैं क्या-क्या कर सकता हूँ") { vm.navigate(Screen.COMMANDS) }
                RoundIcon(Icons.Default.Settings, "सेटिंग") { vm.navigate(Screen.SETTINGS) }
            }
            if (st.awaiting == null && !typing) RecognitionBanner(vm, st, Modifier.target(TapTarget.HINDI_PACK))

            // ---------------- stage: speech bubble + cat
            // Roomy screens: bubble above a big cat. Tight screens (buttons, keyboard, big fonts):
            // cat beside the bubble, so it is always visible and can point.
            val reply = st.transcript.lastOrNull { !it.fromUser }
            val bubbleText = when {
                st.phase == Phase.LISTENING -> st.partial.ifBlank { "सुन रहा हूँ…" }
                reply != null -> reply.text
                else -> "नमस्ते! मैं बिल्लू हूँ। माइक दबाकर बोलिए, मैं आपके फोन का काम कर दूँगा।"
            }
            val bubbleStatus = statusLabelFor(if (st.phase == Phase.LISTENING) null else reply?.status)
            val catView: @Composable (Modifier) -> Unit = { m ->
                app.sahayak.character.BilluCat(
                    characterId = settings.characterId,
                    mood = mood,
                    talking = talking,
                    wordPulse = wordPulse,
                    micLevel = st.micLevel,
                    pointAngle = pointAngle,
                    phase = st.phase,
                    mimic = st.mimic,
                    quietMode = !settings.speakResponses,
                    command = charCmd,
                    modifier = m.onGloballyPositioned { catRect = it.boundsInRoot() },
                    onTap = { head -> vm.onCatTapped(head) },
                )
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
                if (maxHeight >= 330.dp) {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedContent(bubbleText, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "bubble") { text ->
                            SpeechBubble(text, bubbleStatus, dark, maxLines = 4)
                        }
                        Spacer(Modifier.weight(0.5f))
                        catView(Modifier.height(94.dp).fillMaxWidth())
                        Spacer(Modifier.weight(0.5f))
                        st.transcript.lastOrNull { it.fromUser }?.takeIf { st.phase != Phase.LISTENING }?.let {
                            Text("आप: ${it.text}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                } else {
                    val lines = ((maxHeight.value - 40f) / 30f).toInt().coerceIn(2, 6)
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        catView(Modifier.heightIn(max = 86.dp).widthIn(min = 72.dp, max = 86.dp).weight(0.32f))
                        Box(Modifier.weight(0.68f).padding(start = 8.dp)) {
                            SpeechBubble(bubbleText, bubbleStatus, dark, maxLines = lines)
                        }
                    }
                }
            }

            if (st.mimic) Pill("नकल मोड चालू — बंद करने के लिए दबाइए", MaterialTheme.colorScheme.tertiaryContainer) { vm.setMimic(false) }

            val pillsToShow = when {
                st.phase == Phase.IDLE && st.awaiting == null && st.quickSuggestions.isNotEmpty() -> st.quickSuggestions
                st.phase == Phase.IDLE && st.transcript.isEmpty() -> SUGGESTIONS
                else -> emptyList()
            }
            if (pillsToShow.isNotEmpty()) {
                val row = androidx.compose.foundation.lazy.rememberLazyListState()
                Box(Modifier.fillMaxWidth()) {
                    LazyRow(state = row, contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        items(pillsToShow) { s -> Pill(s, MaterialTheme.colorScheme.surface) { vm.submit(s) } }
                    }
                    if (row.canScrollForward) Box(Modifier.align(Alignment.CenterEnd).size(34.dp, 46.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.surface))),
                        contentAlignment = Alignment.CenterEnd) { Text("› ", color = MaterialTheme.colorScheme.primary) }
                }
            }

            // ---------------- answers the assistant is waiting for
            if (st.awaiting == Awaiting.CONFIRMATION) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { vm.confirm(true) }, modifier = Modifier.weight(1f).heightIn(min = 58.dp).target(TapTarget.YES),
                        shape = RoundedCornerShape(20.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D4F), contentColor = Color.White)) {
                        Text("हाँ, कर दो")
                    }
                    OutlinedButton(onClick = { vm.confirm(false) }, modifier = Modifier.weight(1f).heightIn(min = 58.dp), shape = RoundedCornerShape(20.dp)) { Text("नहीं") }
                }
            }
            if (st.options.isNotEmpty() && (st.awaiting == Awaiting.CHOICE || st.awaiting == Awaiting.CLARIFICATION)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).target(TapTarget.OPTIONS), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    st.options.forEachIndexed { i, o ->
                        Surface(onClick = { vm.chooseOption(o) }, shape = RoundedCornerShape(18.dp), color = if (dark) Color(0xFF2C2638) else Color.White,
                            shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                            Text("${i + 1}.  ${o.label}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp))
                        }
                    }
                }
            }

            AnimatedVisibility(typing) {
                OutlinedTextField(value = typed, onValueChange = { typed = it.take(300) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    placeholder = { Text("यहाँ लिखिए…") }, singleLine = true, shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { vm.submit(typed); typed = ""; typing = false }),
                    trailingIcon = { if (typed.isNotBlank()) RoundIcon(Icons.AutoMirrored.Filled.Send, "भेजिए") { vm.submit(typed); typed = ""; typing = false } })
            }

            // ---------------- bottom bar
            Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                RoundIcon(if (typing) Icons.Default.Close else Icons.Default.Edit, if (typing) "लिखना बंद करें" else "लिखकर बताइए", big = true) { typing = !typing }
                BigMic(st, Modifier.target(TapTarget.MIC)) { vm.clearPointing(); vm.onMicTapped(hasMic()) }
                RoundIcon(Icons.Default.Face, if (st.mimic) "नकल बंद करें" else "नकल मोड", big = true, active = st.mimic) { vm.setMimic(!st.mimic) }
            }
        }

        // ---------------- pointing overlay
        if (pointTarget != null) PointerOverlay(pointTarget, catRect)
    }

    if (showHistory) {
        ModalBottomSheet(onDismissRequest = { showHistory = false }) {
            Text("पिछली बातचीत", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
            if (st.transcript.isEmpty()) Text("अभी कोई बातचीत नहीं हुई।", modifier = Modifier.padding(20.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)) {
                items(st.transcript) { t -> Bubble(t) }
            }
        }
    }
}

@Composable
private fun SpeechBubble(text: String, status: String?, dark: Boolean, maxLines: Int = 4) {
    Surface(shape = RoundedCornerShape(26.dp), color = if (dark) Color(0xFF2C2638) else Color.White,
        shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
            status?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}

private fun statusLabelFor(s: app.sahayak.engine.result.ExecutionStatus?) = statusLabelPublic(s)

@Composable
private fun Pill(text: String, color: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = color, shadowElevation = 1.dp,
        modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 4.dp)) {
        Box(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, big: Boolean = false, active: Boolean = false, onClick: () -> Unit) {
    val size = if (big) 58.dp else 48.dp
    Box(Modifier.size(size).clip(CircleShape)
        .background(if (active) MaterialTheme.colorScheme.tertiaryContainer else if (big) MaterialTheme.colorScheme.surface.copy(alpha = 0.85f) else Color.Transparent)
        .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(if (big) 26.dp else 24.dp))
    }
}

@Composable
private fun BigMic(st: UiState, modifier: Modifier, onClick: () -> Unit) {
    val listening = st.phase == Phase.LISTENING
    val loop = rememberInfiniteTransition(label = "mic")
    val ring by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "ring")
    val s by animateFloatAsState(if (listening) 1f + st.micLevel * 0.15f else 1f, label = "micScale")
    val colors = if (listening) listOf(Color(0xFFE5484D), Color(0xFFB4235A)) else listOf(Color(0xFFF08A3C), Color(0xFFC2410C))
    Box(modifier.size(112.dp), contentAlignment = Alignment.Center) {
        if (listening) Canvas(Modifier.size(112.dp)) {
            drawCircle(colors[0].copy(alpha = 0.35f * (1f - ring)), radius = size.minDimension / 2 * (0.7f + 0.3f * ring))
        }
        Box(Modifier.size(88.dp).scale(s).shadow(14.dp, CircleShape).clip(CircleShape).background(Brush.linearGradient(colors))
            .clickable(onClickLabel = if (listening) "सुनना बंद करें" else "बोलना शुरू करें", role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (listening) "सुनना बंद करने के लिए दबाइए" else "बोलने के लिए दबाइए" },
            contentAlignment = Alignment.Center) {
            if (listening) Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(40.dp))
            else Icon(painterResource(R.drawable.ic_mic), null, tint = Color.White, modifier = Modifier.size(44.dp))
        }
    }
}

/** Pulsing ring around the control the cat points at, with a dashed trail from the cat's paw. */
@Composable
private fun PointerOverlay(target: Rect, cat: Rect?) {
    val loop = rememberInfiniteTransition(label = "point")
    val p by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Restart), label = "pulse")
    val accent = Color(0xFFF08A3C)
    Canvas(Modifier.fillMaxSize()) {
        val pad = 10f + 14f * p
        drawRoundRect(accent.copy(alpha = 1f - p), topLeft = Offset(target.left - pad, target.top - pad),
            size = androidx.compose.ui.geometry.Size(target.width + 2 * pad, target.height + 2 * pad),
            cornerRadius = CornerRadius(40f), style = Stroke(6f))
        drawRoundRect(accent, topLeft = Offset(target.left - 8f, target.top - 8f),
            size = androidx.compose.ui.geometry.Size(target.width + 16f, target.height + 16f),
            cornerRadius = CornerRadius(36f), style = Stroke(5f))
        if (cat != null) {
            val from = Offset(cat.center.x + cat.width * 0.25f, cat.center.y + cat.height * 0.12f)
            val to = Offset(target.center.x, if (target.center.y > from.y) target.top - 14f else target.bottom + 14f)
            val path = Path().apply {
                moveTo(from.x, from.y)
                quadraticTo((from.x + to.x) / 2 + 80f, (from.y + to.y) / 2, to.x, to.y)
            }
            drawPath(path, accent.copy(alpha = 0.8f), style = Stroke(6f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), -p * 32f)))
            drawCircle(accent, 9f, to)
        }
    }
}
