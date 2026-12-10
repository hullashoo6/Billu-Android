package app.sahayak.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sahayak.SahayakApplication
import app.sahayak.capabilities.Outcome
import app.sahayak.capabilities.PickKind
import app.sahayak.capabilities.UiDestination
import app.sahayak.capabilities.UiHost
import app.sahayak.capabilities.tryStart
import app.sahayak.data.AssistantSettings
import app.sahayak.engine.Action
import app.sahayak.engine.Awaiting
import app.sahayak.engine.ChoiceOption
import app.sahayak.engine.Command
import app.sahayak.engine.EngineResult
import app.sahayak.engine.SayKind
import app.sahayak.engine.intent.IntentType
import app.sahayak.engine.result.ExecutionResult
import app.sahayak.engine.result.ExecutionStatus
import app.sahayak.speech.RecognitionStatus
import app.sahayak.speech.SpeechEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lifecycle of one interaction (spec §26). */
enum class Phase { IDLE, LISTENING, PROCESSING, EXECUTING, AWAITING_USER, SPEAKING }

enum class Screen { ASSISTANT, COMMANDS, SETTINGS, ALIASES, NOTES, PRIVACY, DIAGNOSTICS, ONBOARDING }

data class Turn(val fromUser: Boolean, val text: String, val status: ExecutionStatus? = null)

data class UiState(
    val phase: Phase = Phase.IDLE,
    val partial: String = "",
    val transcript: List<Turn> = emptyList(),
    val awaiting: Awaiting? = null,
    val options: List<ChoiceOption> = emptyList(),
    val screen: Screen = Screen.ASSISTANT,
    val micLevel: Float = 0f,
    val recognition: RecognitionStatus? = null,
)

/** One-shot requests from the ViewModel to the Activity (permissions, pickers). */
sealed interface UiRequest {
    data class Permission(val permission: String) : UiRequest
    data class Picker(val kind: PickKind) : UiRequest
    data object MicPermission : UiRequest
}

class AssistantViewModel(app: Application) : AndroidViewModel(app), UiHost {
    private val c = (app as SahayakApplication).container
    private val engine = c.engine
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    val settings: StateFlow<AssistantSettings> = c.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, AssistantSettings())
    val requests = MutableStateFlow<UiRequest?>(null)

    /** Engine and executor are driven by one coroutine at a time: one active pipeline (spec §26). */
    private val pipeline = Mutex()
    private var pendingPermissionCommand: Command? = null
    private var pendingPermissionFallback: Outcome? = null
    private var pendingPicker: Pair<Command, PickKind>? = null
    private val executedIds = LinkedHashSet<Long>()

    init {
        c.executor.host = this
        c.speechOut.init()
        viewModelScope.launch { settings.collect { c.speechOut.setRate(it.speechRate) } }
        viewModelScope.launch { c.events.collect { say(it, ExecutionStatus.COMPLETED_AND_VERIFIED) } }
        viewModelScope.launch { c.speechOut.speaking.collect { sp -> if (!sp && _state.value.phase == Phase.SPEAKING) _state.update { it.copy(phase = if (it.awaiting != null) Phase.AWAITING_USER else Phase.IDLE) } } }
        refreshRecognition()
        viewModelScope.launch { if (!c.settings.current().onboardingDone) _state.update { it.copy(screen = Screen.ONBOARDING) } }
    }

    fun refreshRecognition() = c.speechIn.checkHindiSupport { st -> _state.update { it.copy(recognition = st) } }

    fun navigate(s: Screen) = _state.update { it.copy(screen = s) }

    // ------------------------------------------------------------------ voice
    fun onMicTapped(hasMicPermission: Boolean) {
        val ph = _state.value.phase
        if (ph == Phase.LISTENING) { stopListening(); return }
        c.speechOut.stop() // never listen while we are speaking (no self-triggering)
        if (!hasMicPermission) { requests.value = UiRequest.MicPermission; return }
        val ok = c.speechIn.start(settings.value.allowOnlineRecognizer) { ev -> onSpeechEvent(ev) }
        if (ok) _state.update { it.copy(phase = Phase.LISTENING, partial = "") }
    }

    fun stopListening() { c.speechIn.stop(); _state.update { it.copy(phase = Phase.IDLE, partial = "", micLevel = 0f) } }

    private fun onSpeechEvent(ev: SpeechEvent) {
        when (ev) {
            is SpeechEvent.Partial -> _state.update { it.copy(partial = ev.text) } // shown only; never executed
            is SpeechEvent.Level -> _state.update { it.copy(micLevel = ((ev.rms + 2f) / 12f).coerceIn(0f, 1f)) }
            is SpeechEvent.Final -> { _state.update { it.copy(partial = "", micLevel = 0f) }; submit(ev.alternatives.first()) }
            is SpeechEvent.Error -> { _state.update { it.copy(phase = Phase.IDLE, partial = "", micLevel = 0f) }; say(ev.hindi, ExecutionStatus.FAILED) }
            SpeechEvent.Ended -> _state.update { if (it.phase == Phase.LISTENING) it.copy(phase = Phase.IDLE, micLevel = 0f) else it }
            else -> Unit
        }
    }

    // ------------------------------------------------------------------ text pipeline
    fun submit(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        viewModelScope.launch {
            pipeline.withLock {
                _state.update { it.copy(phase = Phase.PROCESSING, transcript = (it.transcript + Turn(true, t)).takeLast(40), awaiting = null, options = emptyList()) }
                handle(engine.process(t))
            }
        }
    }

    fun chooseOption(o: ChoiceOption) = submit(o.label.substringBefore(" —").let { label ->
        // Choice by its position is unambiguous even when labels look alike.
        val idx = _state.value.options.indexOf(o) + 1
        if (idx > 0) "$idx" else label
    })

    fun confirm(yes: Boolean) = submit(if (yes) "हाँ" else "नहीं")

    private suspend fun handle(r: EngineResult) {
        if (r.duplicate) { _state.update { it.copy(phase = Phase.IDLE) }; return }
        for (a in r.actions) {
            when (a) {
                is Action.Say -> say(a.text, when (a.kind) {
                    SayKind.REFUSE, SayKind.NOT_UNDERSTOOD -> ExecutionStatus.FAILED
                    SayKind.CANCELLED, SayKind.NEGATED -> ExecutionStatus.CANCELLED
                    SayKind.CONFIRM -> ExecutionStatus.AWAITING_USER_CONFIRMATION
                    SayKind.CLARIFY -> ExecutionStatus.AMBIGUOUS_COMMAND
                    SayKind.INFO -> ExecutionStatus.UNSUPPORTED_ON_DEVICE
                })
                is Action.Execute -> if (!execute(a.command)) return // flow paused for user input
            }
        }
        _state.update { it.copy(awaiting = r.awaiting, options = r.options, phase = if (r.awaiting != null) Phase.AWAITING_USER else it.phase.let { p -> if (p == Phase.SPEAKING) p else Phase.IDLE }) }
    }

    /** @return false when the flow must wait for the user (choice, permission, picker, confirmation). */
    private suspend fun execute(cmd: Command): Boolean {
        if (!executedIds.add(cmd.id)) return true // never execute the same command twice
        if (executedIds.size > 200) executedIds.remove(executedIds.first())
        _state.update { it.copy(phase = Phase.EXECUTING) }
        val outcome = c.executor.execute(cmd, settings.value)
        return applyOutcome(cmd, outcome)
    }

    private suspend fun applyOutcome(cmd: Command, outcome: Outcome): Boolean {
        when (outcome) {
            is Outcome.Done -> {
                report(cmd, outcome.result)
                return true
            }
            is Outcome.NeedChoice -> {
                executedIds.remove(cmd.id)
                handleAwait(engine.awaitChoice(outcome.command, outcome.slot, outcome.options, outcome.question)); return false
            }
            is Outcome.NeedConfirmation -> {
                executedIds.remove(cmd.id)
                handleAwait(engine.awaitConfirmation(outcome.command, outcome.question)); return false
            }
            is Outcome.NeedPermission -> {
                executedIds.remove(cmd.id)
                pendingPermissionCommand = outcome.command; pendingPermissionFallback = outcome.fallback
                say(outcome.rationale, ExecutionStatus.AWAITING_PERMISSION)
                requests.value = UiRequest.Permission(outcome.permission); return false
            }
            is Outcome.NeedSpecialAccess -> {
                getApplication<Application>().tryStart(outcome.intent)
                report(cmd, ExecutionResult(ExecutionStatus.AWAITING_PERMISSION, outcome.explanation)); return true
            }
            is Outcome.NeedPicker -> {
                pendingPicker = outcome.command to outcome.kind
                say(outcome.announce, ExecutionStatus.USER_ACTION_REQUIRED)
                requests.value = UiRequest.Picker(outcome.kind); return false
            }
            is Outcome.Navigate -> {
                report(cmd, ExecutionResult.verified(outcome.message))
                _state.update { it.copy(screen = when (outcome.to) {
                    UiDestination.SETTINGS -> Screen.SETTINGS; UiDestination.COMMANDS -> Screen.COMMANDS
                    UiDestination.ALIASES -> Screen.ALIASES; UiDestination.NOTES -> Screen.NOTES
                }) }
                return true
            }
        }
    }

    private suspend fun handleAwait(r: EngineResult) {
        r.actions.filterIsInstance<Action.Say>().forEach { say(it.text, ExecutionStatus.AWAITING_USER_CONFIRMATION) }
        _state.update { it.copy(awaiting = r.awaiting, options = r.options, phase = Phase.AWAITING_USER) }
    }

    private suspend fun report(cmd: Command, r: ExecutionResult) {
        engine.onExecuted(cmd, r.status.isSuccess)
        if (settings.value.keepHistory && cmd.intent != IntentType.STOP_CANCEL) c.history.add(cmd.intent.id, r.status.name, System.currentTimeMillis())
        if (cmd.intent == IntentType.STOP_CANCEL) { _state.update { it.copy(transcript = it.transcript + Turn(false, r.message, r.status)) }; return }
        say(r.message, r.status)
    }

    fun onPermissionResult(granted: Boolean) {
        val cmd = pendingPermissionCommand ?: return
        val fallback = pendingPermissionFallback
        pendingPermissionCommand = null; pendingPermissionFallback = null
        viewModelScope.launch {
            pipeline.withLock {
                when {
                    granted -> { if (execute(cmd)) continueQueue() }
                    fallback != null -> { if (applyOutcome(cmd, fallback)) continueQueue() }
                    else -> say("अनुमति नहीं मिली, इसलिए यह काम नहीं हो पाया। आप कभी भी सेटिंग से अनुमति दे सकते हैं।", ExecutionStatus.AWAITING_PERMISSION)
                }
            }
        }
    }

    fun onMicPermissionResult(granted: Boolean) {
        if (granted) onMicTapped(true) else say("बोलकर बताने के लिए माइक की अनुमति चाहिए। तब तक आप नीचे लिखकर बता सकते हैं।", ExecutionStatus.AWAITING_PERMISSION)
    }

    fun onPicked(uri: android.net.Uri?) {
        val (cmd, kind) = pendingPicker ?: return
        pendingPicker = null
        viewModelScope.launch {
            pipeline.withLock { if (applyOutcome(cmd, c.executor.onPicked(cmd, kind, uri))) continueQueue() }
        }
    }

    private suspend fun continueQueue() = handle(engine.continueQueue())

    private fun say(text: String, status: ExecutionStatus) {
        _state.update { it.copy(transcript = (it.transcript + Turn(false, text, status)).takeLast(40)) }
        engine.onSpoken(text)
        if (settings.value.speakResponses) {
            _state.update { it.copy(phase = Phase.SPEAKING) }
            c.speechOut.speak(text)
        }
    }

    /** Launcher shortcut / tile / widget: fixed, low-risk actions only. Never arbitrary text from intents. */
    fun onExternalAction(action: String?, hasMicPermission: Boolean) {
        when (action) {
            ACTION_LISTEN, Intent.ACTION_ASSIST -> if (_state.value.phase != Phase.LISTENING) onMicTapped(hasMicPermission)
            ACTION_TORCH -> submit(if (c.device.torchOn) "टॉर्च बंद करो" else "टॉर्च चालू करो")
        }
    }

    // ------------------------------------------------------------------ UiHost
    override fun stopSpeaking() { c.speechOut.stop() }
    override fun speechRate(delta: Float): Float {
        val r = (settings.value.speechRate + delta).coerceIn(0.5f, 1.6f)
        viewModelScope.launch { c.settings.update { it.copy(speechRate = r) } }
        c.speechOut.setRate(r); return r
    }
    override fun lastSpoken(): String? = engine.lastSpokenText()

    fun updateSettings(t: (AssistantSettings) -> AssistantSettings) = viewModelScope.launch { c.settings.update(t) }
    fun clearTranscript() = _state.update { it.copy(transcript = emptyList()) }
    fun deleteAllData() = viewModelScope.launch { c.deleteAllData(); clearTranscript(); say("आपका सारा सहेजा हुआ डेटा मिटा दिया है।", ExecutionStatus.COMPLETED_AND_VERIFIED) }
    fun container() = c

    override fun onCleared() { c.speechIn.stop(); c.executor.host = null; super.onCleared() }

    companion object {
        const val ACTION_LISTEN = "app.sahayak.action.LISTEN"
        const val ACTION_TORCH = "app.sahayak.action.TORCH"
    }
}
