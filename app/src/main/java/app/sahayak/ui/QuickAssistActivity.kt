package app.sahayak.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sahayak.R
import app.sahayak.engine.Awaiting

/**
 * The assistant on top of any app: opened by the floating cat, the quick-settings tile or the
 * phone's assistant gesture. Starts listening at once; tap outside to close.
 */
class QuickAssistActivity : AssistantHostActivity() {

    @Composable
    override fun Content() {
        SahayakTheme {
            val st by vm.state.collectAsState()
            val talking by vm.container().speechOut.speaking.collectAsState()
            val pulse by vm.container().speechOut.wordPulse.collectAsState()
            val dark = isSystemInDarkTheme()
            Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { finish() }, contentAlignment = Alignment.BottomCenter) {
                Surface(
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    color = if (dark) Color(0xFF1E1A29) else Color(0xFFFFF8F0), shadowElevation = 16.dp,
                    modifier = Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) { },
                ) {
                    Column(Modifier.navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.Top) {
                            Cat(
                                mood = when (st.phase) {
                                    Phase.LISTENING -> CatMood.LISTENING
                                    Phase.PROCESSING, Phase.EXECUTING -> CatMood.THINKING
                                    else -> st.mood
                                },
                                talking = talking, wordPulse = pulse, micLevel = st.micLevel, pointAngle = null,
                                modifier = Modifier.size(120.dp, 140.dp), onTap = vm::onCatTapped,
                            )
                            val reply = st.transcript.lastOrNull { !it.fromUser }
                            Text(
                                when {
                                    st.phase == Phase.LISTENING -> st.partial.ifBlank { "सुन रहा हूँ… बोलिए" }
                                    reply != null -> reply.text
                                    else -> "बोलिए, क्या करूँ?"
                                },
                                style = MaterialTheme.typography.bodyLarge, maxLines = 7,
                                modifier = Modifier.weight(1f).padding(start = 12.dp, top = 12.dp),
                            )
                        }
                        st.transcript.lastOrNull { it.fromUser }?.takeIf { st.phase != Phase.LISTENING }?.let {
                            Text("आपने कहा: ${it.text}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                        }
                        if (st.awaiting == Awaiting.CONFIRMATION) {
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = { vm.confirm(true) }, modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D4F), contentColor = Color.White)) { Text("हाँ, कर दो") }
                                OutlinedButton(onClick = { vm.confirm(false) }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("नहीं") }
                            }
                        }
                        if (st.options.isNotEmpty()) st.options.forEachIndexed { i, o ->
                            OutlinedButton(onClick = { vm.chooseOption(o) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 52.dp)) {
                                Text("${i + 1}. ${o.label}")
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                startActivity(Intent(this@QuickAssistActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                finish()
                            }) { Text("पूरा ऐप खोलें") }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                val listening = st.phase == Phase.LISTENING
                                Box(Modifier.size(76.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(if (listening) listOf(Color(0xFFE5484D), Color(0xFFB4235A)) else listOf(Color(0xFFF08A3C), Color(0xFFC2410C))))
                                    .clickable { vm.onMicTapped(hasMic()) }
                                    .semantics { contentDescription = if (listening) "सुनना बंद करें" else "बोलने के लिए दबाइए" },
                                    contentAlignment = Alignment.Center) {
                                    androidx.compose.material3.Icon(painterResource(R.drawable.ic_mic), null, tint = Color.White, modifier = Modifier.size(38.dp))
                                }
                            }
                            TextButton(onClick = { finish() }) { Text("बंद करें") }
                        }
                        Box(Modifier.height(4.dp))
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (vm.state.value.phase == Phase.LISTENING) vm.stopListening()
        app.sahayak.speech.WakeWordService.resume()
        if (!isChangingConfigurations) finish() // the sheet is one-shot; the next wake opens a fresh one
    }

    /** Opening the sheet means "I want to talk": start listening straight away. */
    override fun handleExternal(i: Intent?) {
        // Opened by "बिल्लू …": the request is already captured, so nothing has to be said again.
        val u = if (i?.action == app.sahayak.speech.WakeWordService.ACTION_WAKE) app.sahayak.speech.WakeHandoff.take() else null
        if (u != null) vm.onWakeUtterance(u)
        else if (vm.state.value.phase != Phase.LISTENING) vm.onMicTapped(hasMic())
    }
}
