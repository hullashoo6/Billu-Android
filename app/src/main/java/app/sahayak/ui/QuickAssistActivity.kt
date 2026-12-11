package app.sahayak.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.sahayak.character.BilluCat
import app.sahayak.speech.WakeHandoff
import app.sahayak.speech.WakeWordService
import kotlinx.coroutines.delay

/**
 * Voice-only live 3D cat popup shown over any app when summoned ("बिल्लू …", assist gesture, or floating icon).
 * Renders only Billu alive on a compact full-width transparent stage with no text cards or buttons: user speaks,
 * Billu runs/dances/performs/replies by voice, and dismisses cleanly when finished (or on outside tap).
 */
class QuickAssistActivity : AssistantHostActivity() {

    @Composable
    override fun Content() {
        SahayakTheme {
            val st by vm.state.collectAsState()
            val settings by vm.settings.collectAsState()
            val charCmd by vm.characterCommand.collectAsState()
            val talking by vm.container().speechOut.speaking.collectAsState()
            val pulse by vm.container().speechOut.wordPulse.collectAsState()
            var interacted by remember { mutableStateOf(false) }
            var commandBusy by remember { mutableStateOf(false) }

            DisposableEffect(Unit) {
                vm.setVoiceOnlyPopup(true)
                onDispose { vm.setVoiceOnlyPopup(false) }
            }

            LaunchedEffect(st.phase, talking, commandBusy) {
                if (st.phase != Phase.IDLE || talking || commandBusy) interacted = true
            }

            LaunchedEffect(interacted, st.phase, talking, st.awaiting, commandBusy) {
                if (interacted && st.phase == Phase.IDLE && !talking && st.awaiting == null && !commandBusy) {
                    delay(1400)
                    if (vm.state.value.phase == Phase.IDLE &&
                        !vm.container().speechOut.speaking.value &&
                        vm.state.value.awaiting == null &&
                        !commandBusy
                    ) {
                        finish()
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(remember { MutableInteractionSource() }, null) { finish() },
                contentAlignment = Alignment.BottomCenter,
            ) {
                BilluCat(
                    characterId = settings.characterId,
                    mood = when (st.phase) {
                        Phase.LISTENING -> CatMood.LISTENING
                        Phase.PROCESSING, Phase.EXECUTING -> CatMood.THINKING
                        else -> st.mood
                    },
                    talking = talking,
                    wordPulse = pulse,
                    micLevel = st.micLevel,
                    pointAngle = null,
                    phase = st.phase,
                    mimic = st.mimic,
                    quietMode = false,
                    command = charCmd,
                    onCommandBusyChange = { commandBusy = it },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp)
                        .fillMaxWidth()
                        .height(106.dp),
                    onTap = { vm.onMicTapped(hasMic()) },
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (vm.state.value.phase == Phase.LISTENING) vm.stopListening()
        WakeWordService.resume()
        if (!isChangingConfigurations) finish()
    }

    /** Opening the popup means "I want to talk": consume the wake utterance or start listening immediately. */
    override fun handleExternal(i: Intent?) {
        val u = if (i?.action == WakeWordService.ACTION_WAKE) WakeHandoff.take() else null
        if (u != null) vm.onWakeUtterance(u)
        else if (vm.state.value.phase != Phase.LISTENING) vm.onMicTapped(hasMic())
    }
}
