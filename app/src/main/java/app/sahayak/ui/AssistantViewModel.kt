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
import app.sahayak.character.BilluAssetCache
import app.sahayak.character.BilluAudioEffects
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
import app.sahayak.engine.text.TextNormalizer
import app.sahayak.quickaccess.BubbleService
import app.sahayak.speech.WakeWordService
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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

/** On-screen controls the cat can point at. */
enum class TapTarget { MIC, YES, OPTIONS, HINDI_PACK }

data class UiState(
    val mood: CatMood = CatMood.IDLE,
    /** When set, the cat points at this control and it pulses. Cleared by any user input. */
    val pointAt: TapTarget? = null,
    /** "नकल" mode: the cat repeats what the user says in a funny voice and executes nothing. */
    val mimic: Boolean = false,
    val phase: Phase = Phase.IDLE,
    val partial: String = "",
    val transcript: List<Turn> = emptyList(),
    val awaiting: Awaiting? = null,
    val options: List<ChoiceOption> = emptyList(),
    val screen: Screen = Screen.ASSISTANT,
    val micLevel: Float = 0f,
    val recognition: RecognitionStatus? = null,
    val consecutiveMisses: Int = 0,
    val quickSuggestions: List<String> = emptyList(),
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
    private val nano = viewModelScope.async(Dispatchers.IO) {
        try { NanoV5(app) } catch (e: Exception) {
            android.util.Log.e("BilluNano", "V5 unavailable", e)
            null
        }
    }

    private var dialogueTurn = 0
    private val conversation = Conversation()
    private var lastCompanionTopic: String? = null
    private var lastCompanionAt = 0L

    // V5 selects the goal. Preserve original slots and let Android validate all actions.
    private suspend fun routeV5(input: String): String? {
        val text = engine.stripWakeWord(input).trim()
        // A third-party quotation must not become an executable command even if the
        // recognizer or neural classifier later guesses a phone action.
        if (Guard.isReportedAction(text)) {
            conversation.reset()
            lastCompanionTopic = null
            step("safety", "reported_command_held")
            addUserTurn(input)
            say("यह किसी की कही बात लग रही है जी। मैं कोई फ़ोन का काम नहीं करूँगा।", ExecutionStatus.CANCELLED, showStatus = false)
            return null
        }
        if (engine.hasPending || _state.value.mimic || _state.value.awaiting != null) {
            conversation.reset()
            lastCompanionTopic = null
        }
        if (engine.hasPending || _state.value.mimic || text.isBlank()) return input
        if (_state.value.awaiting == null) {
            val now = android.os.SystemClock.elapsedRealtime()
            conversation.reply(text, now)?.let { response ->
                lastCompanionTopic = null
                _state.update { it.copy(consecutiveMisses = 0, quickSuggestions = emptyList()) }
                step("companion", "conversation")
                addUserTurn(input)
                say(response, ExecutionStatus.COMPLETED_AND_VERIFIED, showStatus = false)
                return null
            }
            val recent = lastCompanionTopic?.takeIf { now - lastCompanionAt < 45_000 }
            val topic = BilluDialogue.followUp(recent,text) ?: BilluDialogue.key(text)
            lastCompanionTopic = null
            if (topic != null) {
                step("companion", topic)
                _state.update { it.copy(consecutiveMisses = 0, quickSuggestions = emptyList()) }
                if (topic == "dance" || topic == "run") {
                    val prompt = if (topic == "dance") "नाचो" else "दौड़ो"
                    if (handleCatTalk(prompt, input)) return null
                } else if (topic == "max") {
                    addUserTurn(input)
                    val result = c.device.maximumExceptNotifications()
                    lastExecutedAtMs = System.currentTimeMillis()
                    lastExecutedIntent = IntentType.VOLUME_UP
                    say(result.message, if (result.complete) ExecutionStatus.COMPLETED_AND_VERIFIED else ExecutionStatus.USER_ACTION_REQUIRED)
                    return null
                } else {
                    BilluDialogue.reply(topic, dialogueTurn++)?.let { line ->
                        lastCompanionTopic = topic
                        lastCompanionAt = now
                        addUserTurn(input)
                        say(line, ExecutionStatus.COMPLETED_AND_VERIFIED, showStatus = false)
                        return null
                    }
                }
            }
        }
        FamilyRepair.reply(text)?.let { response ->
            addUserTurn(input)
            say(response, ExecutionStatus.USER_ACTION_REQUIRED)
            return null
        }
        step("inference")
        val answer = withContext(Dispatchers.Default) { nano.await()?.predict(text) } ?: run { step("model_error","unavailable");return null }
        val key = answer.substringBefore("/")
        val mode = answer.substringAfter("/")
        val native = engine.recognize(text)
        if(trace!=0L) {
            val gap=nano.await()?.intentMargin()
            step("model","$key,$mode,gap=$gap")
            step("native","${native.intent.name},known=${native.recognized},negated=${native.negated}")
        }
        if (!native.negated && native.intent != IntentType.STOP_CANCEL) {
            val addition=Guard.spokenSum(text)
            if(addition!=null && engine.recognize(addition).intent.name=="CALCULATE") return addition
            val fixed=Guard.calendar(text)
            if(fixed!=null) {
                if(engine.recognize(fixed).intent.name=="CALENDAR_DAY") return fixed
                return null
            }
            if(native.recognized && Guard.conflict(text,key,native.intent.name)) {
                step("route","safety_hold")
                return null
            }
        }
        if (native.negated || native.intent == IntentType.STOP_CANCEL) {
            handle(engine.processStep(input))
            return null
        }
        val words = text.lowercase().split(Regex("[ ,।!?]+")).filter(String::isNotBlank)
        if (words.any { it in setOf("मत","mat","mt","नहीं","nahi","nahin","नही") } ||
            words.dropLast(1).any { it in setOf("ना","न","na") }) {
            if (key in setOf("NEED_HELP","AUDIO_PROBLEM","QUIET_COMPLAINT","LOUD_COMPLAINT"))
                say("आवाज़ में दिक्कत है या कुछ और करना है?", ExecutionStatus.USER_ACTION_REQUIRED)
            else say("मैंने कुछ नहीं किया। दोबारा बताइए।", ExecutionStatus.CANCELLED)
            return null
        }
        if (native.recognized && native.intent.name=="CALCULATE" && Regex("""[0-9]{1,4} प्लस [0-9]{1,4} कितना है""").matches(text)) return input
        if (key in setOf("STOP_CANCEL","NO_ACTION","AMBIGUOUS") || mode == "withhold" ||
            (key == "UNKNOWN" && !native.recognized)) return null
        if (mode == "refuse" && native.intent != IntentType.STOP_CANCEL) return null
        if (key == "COMPOUND" || words.any { it in setOf("और","फिर","and","phir") }) return input
        if (native.recognized) {
            val pairs = listOf(setOf("VOLUME_UP","VOLUME_DOWN"),setOf("FLASHLIGHT_ON","FLASHLIGHT_OFF"),
                setOf("BRIGHTNESS_UP","BRIGHTNESS_DOWN"))
            if (pairs.any { key in it && native.intent.name in it && key != native.intent.name }) return null
            if (native.intent.name in setOf("CALL_CONTACT","CALL_NUMBER","SEND_SMS","SEND_WHATSAPP","SEND_EMAIL") &&
                key != native.intent.name && !(key.startsWith("CALL_") && native.intent.name.startsWith("CALL_"))) return null
            return input
        }
        if (mode != "candidate" || words.size > 9) return input
        val goal = when (key) {
            "FLASHLIGHT_ON" -> "टॉर्च चालू करो"
            "FLASHLIGHT_OFF" -> "टॉर्च बंद करो"
            "VOLUME_DOWN" -> "आवाज़ कम करो"
            "VOLUME_UP" -> "आवाज़ बढ़ाओ"
            "BATTERY_LEVEL" -> "बैटरी कितनी है"
            "CURRENT_TIME" -> "समय बताओ"
            "DANCE" -> "नाचो"
            "MEOW" -> "म्याऊँ करो"
            else -> return input
        }
        if (key in setOf("BATTERY_LEVEL","CURRENT_TIME","DANCE","MEOW")) return goal
        val candidate = engine.processStep(goal)
        val action = candidate.actions.singleOrNull() as? Action.Execute
        if (action != null && action.command.intent.name == key)
            handleAwait(engine.awaitConfirmation(action.command, "क्या मैं यह करूँ? $goal। हाँ या नहीं?"))
        else { engine.clearPending() }
        return null
    }
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    private val _characterCommand = MutableStateFlow<app.sahayak.character.CharacterCommand?>(null)
    val characterCommand: StateFlow<app.sahayak.character.CharacterCommand?> = _characterCommand.asStateFlow()
    private var characterCmdSeq = 0L
    val settings: StateFlow<AssistantSettings> = c.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, AssistantSettings())
    val requests = MutableStateFlow<UiRequest?>(null)

    /** Engine and executor are driven by one coroutine at a time: one active pipeline (spec §26). */
    private val pipeline = Mutex()
    private var trace = 0L
    private var permissionTrace = 0L
    private var pickerTrace = 0L
    private fun snapshot(point:String) {
        if(trace==0L) return
        runCatching {
            val audio=getApplication<Application>().getSystemService(android.media.AudioManager::class.java)
            val levels=listOf(3,2,5,1,4).joinToString(","){ audio.getStreamVolume(it).toString() }
            step("state",point+",torch="+c.device.torchOn+",ringer="+audio.ringerMode+",levels="+levels)
        }.onFailure { step("state",point+",unavailable") }
    }
    private var capture = 0L
    private fun step(stage:String, value:String="") = Diagnostics.record(trace,stage,value)
    private var pendingPermissionCommand: Command? = null
    private var pendingPermissionFallback: Outcome? = null
    private var pendingPicker: Pair<Command, PickKind>? = null
    private val executedIds = LinkedHashSet<Long>()
    /** True when Billu is summoned in voice-only cat popup mode (always speaks, auto-listens on questions). */
    private var voiceOnlyPopup = false

    private var lastExecutedIntent: IntentType? = null
    private var lastExecutedAtMs: Long = 0L
    private var catTapJob: Job? = null
    private var delayedCatSpeechJob: Job? = null

    fun setVoiceOnlyPopup(on: Boolean) { voiceOnlyPopup = on }

    // A completed gesture must not replay when the keyboard, theme or screen changes.
    fun consumeCharacterCommand(cmd: app.sahayak.character.CharacterCommand) {
        _characterCommand.compareAndSet(cmd, null)
    }

    init {
        c.executor.host = this
        c.speechOut.init()
        viewModelScope.launch {
            settings.collect {
                c.speechOut.configure(it.speechRate, it.voicePitch, it.voiceName, it.naturalVoice)
                BilluAssetCache.prewarm(getApplication(), it.characterId)
            }
        }
        viewModelScope.launch { c.events.collect { say(it, ExecutionStatus.COMPLETED_AND_VERIFIED) } }
        viewModelScope.launch { c.speechOut.speaking.collect { sp -> if (!sp && _state.value.phase == Phase.SPEAKING) _state.update { it.copy(phase = if (it.awaiting != null) Phase.AWAITING_USER else Phase.IDLE) } } }
        refreshRecognition()
        viewModelScope.launch {
            val s = c.settings.current()
            if (!s.onboardingDone) _state.update { it.copy(screen = Screen.ONBOARDING) }
            // Restore the floating button if the user had it on (e.g. after the app was updated).
            if (s.bubbleEnabled) BubbleService.start(getApplication<Application>())
            if (s.wakeWordEnabled && hasMicPermission()) WakeWordService.start(getApplication<Application>())
        }
    }

    /**
     * Checks offline Hindi speech support. If the phone can download the Hindi pack and does not
     * have it yet, the download is started automatically (from the first launch on): the phone's
     * own speech service downloads it. Billu's optional YouTube lookup is separate.
     */
    fun refreshRecognition() = c.speechIn.checkHindiSupport { st ->
        _state.update { it.copy(recognition = st) }
        if (app.sahayak.BuildConfig.DEBUG) android.util.Log.i("BilluHeard", "status: $st")
        // No automatic pack download: on a real phone (Lava LXX503) the system answered a Hindi
        // request by queueing its English (India) pack. बिल्लू's own offline Hindi model is used instead.
    }
    private var autoPackRequested = false
    /** True once this launch asked the phone to fetch the Hindi pack; the banner then says "downloading". */
    var packDownloadStarted = false
        private set

    fun navigate(s: Screen) {
        cancelVoiceRetry()
        _state.update { it.copy(screen = s) }
    }

    // ------------------------------------------------------------------ voice
    fun onMicTapped(hasMicPermission: Boolean) {
        cancelVoiceRetry()
        if (!canUseVoice()) { interruptVoice(); return }
        val ph = _state.value.phase
        if (ph == Phase.LISTENING) { stopListening(); return }
        c.speechOut.stop() // never listen while we are speaking (no self-triggering)
        if (!hasMicPermission) { requests.value = UiRequest.MicPermission; return }
        audioStartedMs = android.os.SystemClock.elapsedRealtime()
        WakeWordService.hold() // the wake-word listener gives up the microphone first
        capture=Diagnostics.begin(if(voiceOnlyPopup) "popup" else "mic")
        val ok = c.speechIn.start(false) { ev -> onSpeechEvent(ev) }
        if (!ok) { Diagnostics.record(capture,"asr_error","start"); WakeWordService.resume() }
        if (ok) {
            BilluAudioEffects.playWakeEarcon(getApplication())
            BilluAudioEffects.pulsePurrHaptic(getApplication(), strong = false)
            _state.update { it.copy(phase = Phase.LISTENING, partial = "") }
        }
    }

    fun stopListening() { c.speechIn.stop(); WakeWordService.resume(); _state.update { it.copy(phase = Phase.IDLE, partial = "", micLevel = 0f) } }

    /**
     * "बिल्लू, सेटिंग खोल दो" in one breath: the wake word already captured the whole request,
     * so nothing has to be repeated. Also the barge-in path: if बिल्लू was talking, it stops at once.
     */
    fun onWakeUtterance(u: app.sahayak.speech.WakeUtterance) {
        cancelVoiceRetry()
        if (!canUseVoice()) { u.cancel(); WakeWordService.resume(); interruptVoice(); return }
        c.speechOut.stop()
        hintJob?.cancel()
        _state.update { it.copy(phase = Phase.LISTENING, partial = "", pointAt = null) }
        capture=Diagnostics.consume(u)
        Diagnostics.record(capture,"wake","accepted")
        audioStartedMs = u.createdAt
        retriedOnce = false
        c.speechIn.startFrom(u, false) { ev -> onSpeechEvent(ev) }
    }

    private fun canUseVoice(): Boolean {
        val app = getApplication<Application>()
        val audio = app.getSystemService(android.media.AudioManager::class.java)
        return audio.mode == android.media.AudioManager.MODE_NORMAL &&
            app.getSystemService(android.os.PowerManager::class.java).isInteractive &&
            !app.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked
    }

    fun interruptVoice() {
        cancelVoiceRetry()
        if (_state.value.phase == Phase.LISTENING) stopListening()
        if (_state.value.awaiting != null) {
            engine.clearPending()
            hintJob?.cancel()
            _state.update { it.copy(phase = Phase.IDLE, awaiting = null, options = emptyList()) }
        }
    }

    private fun hasMicPermission() = androidx.core.content.ContextCompat.checkSelfPermission(getApplication(), android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Turns the "बिल्लू" wake word on/off. Needs the mic and, to pop up over other apps, the overlay permission. */
    fun setWakeWord(on: Boolean): Boolean {
        val app = getApplication<Application>()
        if (on && !hasMicPermission()) { requests.value = UiRequest.MicPermission; return false }
        updateSettings { it.copy(wakeWordEnabled = on) }
        if (on) WakeWordService.start(app) else WakeWordService.stop(app)
        return true
    }

    private fun onSpeechEvent(ev: SpeechEvent) {
        when (ev) {
            is SpeechEvent.Partial -> _state.update { it.copy(partial = ev.text) } // shown only; never executed
            is SpeechEvent.Level -> _state.update { it.copy(micLevel = ((ev.rms + 2f) / 12f).coerceIn(0f, 1f)) }
            is SpeechEvent.Final -> { _state.update { it.copy(partial = "", micLevel = 0f) }; WakeWordService.resume()
                if (!canUseVoice()) { interruptVoice(); return }
                if (Guard.conflictingConsequentialAsr(ev.alternatives)) {
                    android.util.Log.d("BilluASR", "consequential alternatives disagree: withheld")
                    say("दो अलग बातें सुनाई दीं जी। कृपया पूरा अनुरोध फिर से बोलिए।", ExecutionStatus.USER_ACTION_REQUIRED)
                    if (voiceOnlyPopup || _state.value.awaiting != null) listenAgainAfterSpeaking()
                    return
                }
                val fallback=if(ev.enhanced) ev.alternatives.drop(1) else ev.alternatives
                val enhanced=if(ev.enhanced && !engine.hasPending && !_state.value.mimic) {
                    val q=engine.stripWakeWord(ev.alternatives.first()).trim()
                    val fixed=Guard.calendar(q)?:Guard.spokenSum(q)?:q
                    val intent=engine.recognize(fixed).intent.name
                    if((intent=="CALENDAR_DAY" && Guard.calendar(q)!=null ||
                        intent=="CALCULATE" && Guard.spokenSum(q)!=null ||
                        intent=="BATTERY_LEVEL" && Regex("""(?:फोन की |फ़ोन की |मेरे फोन की )?बैटरी कितनी (?:बची |बाकी )?हैं?""").matches(q)) &&
                        !Regex("""(?:और फिर|उसके बाद|कॉल|फोन लग|भेज|खोल|मत |नहीं |कर दो|चलाओ)""").containsMatchIn(q)) fixed else null
                } else null
                if(ev.enhanced) android.util.Log.i("BilluVaani","selected="+(enhanced!=null))
                val quick=if(enhanced==null && !engine.hasPending && !_state.value.mimic)
                    fallback.lastOrNull()?.let { Guard.quickQuestion(engine.stripWakeWord(it).trim()) }
                        ?.takeIf { engine.recognize(it).intent.name in setOf("BATTERY_LEVEL","CALENDAR_DAY","CALCULATE") }
                    else null
                val ordinary = !engine.hasPending && !_state.value.mimic && _state.value.awaiting == null
                val preferred = if (ordinary) BilluDialogue.choose(fallback) else null
                val chosen=preferred?:enhanced?:quick?:engine.bestHearing(fallback)
                Diagnostics.record(capture,"asr","count=${ev.alternatives.size},choice=${ev.alternatives.indexOf(chosen)}",ev.alternatives)
                android.util.Log.d("BilluTurnCount", "final")
                submit(chosen, fromVoice = true) }
            is SpeechEvent.Error -> {
                Diagnostics.record(capture,"asr_error",ev.code.name)
                val miss = ev.code == app.sahayak.engine.result.ErrorCode.SPEECH_NOT_UNDERSTOOD ||
                    ev.code == app.sahayak.engine.result.ErrorCode.SPEECH_RECOGNITION_TIMEOUT
                if (miss) android.util.Log.d("BilluTurnCount", "asr_miss")
                val misses = if (miss) _state.value.consecutiveMisses + 1 else _state.value.consecutiveMisses
                _state.update {
                    it.copy(
                        phase = Phase.IDLE,
                        partial = "",
                        micLevel = 0f,
                        consecutiveMisses = misses,
                        quickSuggestions = if (misses >= 2) RECOVERY_PILLS else it.quickSuggestions,
                    )
                }
                WakeWordService.resume()
                if (!canUseVoice()) { interruptVoice(); return }
                if (miss && !retriedOnce && (voiceOnlyPopup || _state.value.awaiting != null)) {
                    retriedOnce = true
                    say("सुन नहीं पाया। एक बार फिर बोलिए।", ExecutionStatus.FAILED)
                    listenAgainAfterSpeaking()
                } else {
                    interruptVoice()
                    say(if (voiceOnlyPopup && miss) "अभी सुन नहीं पाया। फिर बुला लीजिए।" else ev.hindi, ExecutionStatus.FAILED)
                }
            }
            SpeechEvent.Ended -> { WakeWordService.resume(); _state.update { if (it.phase == Phase.LISTENING) it.copy(phase = Phase.IDLE, micLevel = 0f) else it } }
            else -> Unit
        }
    }

    // ------------------------------------------------------------------ text pipeline
    fun submit(text: String, fromVoice: Boolean = false) {
        cancelVoiceRetry()
        val attempt=if(fromVoice && capture!=0L) capture else Diagnostics.begin(if(fromVoice) "voice" else "typed")
        if(fromVoice) capture=0L
        Diagnostics.record(attempt,"input","pending=${engine.hasPending},popup=$voiceOnlyPopup",listOf(text))
        val raw = text.trim()
        if (raw.isEmpty()) return
        val t = resolveRelativeFollowUp(raw)
        hintJob?.cancel()
        delayedCatSpeechJob?.cancel()
        _state.update { it.copy(pointAt = null) }
        if (!fromVoice) retriedOnce = false
        heardByVoice = fromVoice

        if (engine.stripWakeWord(t).isEmpty()) {
            addUserTurn(t)
            say("जी, बोलिए! मैं सुन रहा हूँ।", ExecutionStatus.COMPLETED_AND_VERIFIED)
            listenAgainAfterSpeaking(); return
        }
        viewModelScope.launch {
            pipeline.withLock {
                trace=attempt
                val before = _state.value.transcript
                val routed = routeV5(t)
                step("route",if(routed==null) "handled_or_held" else if(routed==t) "original" else "rewrite")
                if (routed == null) {
                    if (_state.value.transcript === before) {
                        if (fromVoice) android.util.Log.d("BilluTurnCount", "route_fallback")
                        addUserTurn(raw)
                        say("ठीक से समझ नहीं आया। फिर से बताइए।", ExecutionStatus.USER_ACTION_REQUIRED)
                    }
                    return@withLock
                }
                if (handleCatTalk(routed)) { step("character","handled");return@withLock }
                _state.update { it.copy(phase = Phase.PROCESSING, transcript = (it.transcript + Turn(true, raw)).takeLast(40)) }
                handle(engine.processStep(routed))
            }
        }
    }

    /** Resolves short relative follow-ups ("थोड़ा और", "और कम करो") within 15s of volume/brightness changes. */
    private fun resolveRelativeFollowUp(raw: String): String {
        val prev = lastExecutedIntent ?: return raw
        if (System.currentTimeMillis() - lastExecutedAtMs > FOLLOW_UP_WINDOW_MS) return raw
        val k = TextNormalizer.key(raw).replace(Regex("^(बिल्ल[ूु]\\s*)"), "").trim()
        val down = k in setOf("थोडा और कम", "थोडा कम", "और कम", "और कम करो", "और धीमा", "थोडा और धीमा")
        val up = k in setOf("थोडा और बढा", "और बढा", "और बढाओ", "थोडा और बढाओ", "और तेज")
        val same = k in setOf("थोडा और", "और करो")
        return when (prev) {
            IntentType.VOLUME_DOWN -> when {
                up -> "आवाज़ बढ़ाओ"
                down || same -> "आवाज़ कम करो"
                else -> raw
            }
            IntentType.VOLUME_UP -> when {
                down -> "आवाज़ कम करो"
                up || same -> "आवाज़ बढ़ाओ"
                else -> raw
            }
            IntentType.BRIGHTNESS_DOWN -> when {
                up -> "ब्राइटनेस बढ़ाओ"
                down || same -> "ब्राइटनेस कम करो"
                else -> raw
            }
            IntentType.BRIGHTNESS_UP -> when {
                down -> "ब्राइटनेस कम करो"
                up || same -> "ब्राइटनेस बढ़ाओ"
                else -> raw
            }
            else -> raw
        }
    }

    fun chooseOption(o: ChoiceOption) = submit(o.label.substringBefore(" —").let { label ->
        // Choice by its position is unambiguous even when labels look alike.
        val idx = _state.value.options.indexOf(o) + 1
        if (idx > 0) "$idx" else label
    })

    fun confirm(yes: Boolean) = submit(if (yes) "हाँ" else "नहीं")

    private suspend fun handle(r: EngineResult) {
        if (r.duplicate) { step("duplicate"); _state.update { it.copy(phase = if (it.awaiting == null) Phase.IDLE else Phase.AWAITING_USER) }; return }
        _state.update { it.copy(awaiting = null, options = emptyList()) }
        for (a in r.actions) {
            if(a is Action.Say) step("dialogue",a.kind.name)
            when (a) {
                is Action.Say -> if (a.kind == SayKind.NOT_UNDERSTOOD) {
                    val heard = _state.value.transcript.lastOrNull { it.fromUser }?.text.orEmpty()
                    val retry = heardByVoice && !retriedOnce
                    val misses = _state.value.consecutiveMisses + 1
                    _state.update {
                        it.copy(
                            consecutiveMisses = misses,
                            quickSuggestions = if (misses >= 2) RECOVERY_PILLS else it.quickSuggestions,
                        )
                    }
                    // Full detail on screen; spoken: a few words only, so the user can talk again at once.
                    say("मैंने सुना: “$heard” — पर इसका मतलब समझ नहीं पाया। " +
                        if (retry) "एक बार फिर बोलिए, जैसे “टॉर्च जला दो” या “बैटरी कितनी है”।" else "आप “मैं क्या कर सकता हूँ” वाली सूची से भी चुन सकते हैं।",
                        ExecutionStatus.FAILED,
                        spoken = if (retry) "समझ नहीं आया। फिर से बोलिए।" else "समझ नहीं आया। आप नीचे दिए विकल्प दबा सकते हैं।")
                    if (retry) { retriedOnce = true; listenAgainAfterSpeaking() }
                } else say(a.text, when (a.kind) {
                    SayKind.REFUSE, SayKind.NOT_UNDERSTOOD -> ExecutionStatus.FAILED
                    SayKind.CANCELLED, SayKind.NEGATED -> ExecutionStatus.CANCELLED
                    SayKind.CONFIRM -> ExecutionStatus.AWAITING_USER_CONFIRMATION
                    SayKind.CLARIFY -> ExecutionStatus.AMBIGUOUS_COMMAND
                    SayKind.INFO -> ExecutionStatus.UNSUPPORTED_ON_DEVICE
                })
                is Action.Execute -> if (!execute(a.command)) return // flow paused for user input
            }
        }
        if (r.awaiting == null) {
            val next = engine.nextStep()
            if (next.actions.isNotEmpty()) { handle(next); return }
        }
        _state.update { it.copy(awaiting = r.awaiting, options = r.options, phase = if (r.awaiting != null) Phase.AWAITING_USER else it.phase.let { p -> if (p == Phase.SPEAKING) p else Phase.IDLE }) }
        if (r.awaiting != null) {
            if (voiceOnlyPopup || (heardByVoice && settings.value.speakResponses)) listenAgainAfterSpeaking() else scheduleTapHint()
        }
    }

    /** @return false when the flow must wait for the user (choice, permission, picker, confirmation). */
    private suspend fun execute(cmd: Command): Boolean {
        if(trace!=0L) with(cmd.entities) {
            this@AssistantViewModel.step("plan",cmd.intent.name+",confirmed="+cmd.confirmed+",person="+(contactQuery!=null)+",app="+(appQuery!=null)+",time="+(time!=null)+",body="+(text!=null)+",stream="+stream?.name+",step="+step?.name)
        }
        if(!Guard.allows(cmd.utterance,cmd.intent.name)){
            step("route","dispatch_hold")
            say("कृपया एक बार साफ़ बताइए, क्या करना है?",ExecutionStatus.USER_ACTION_REQUIRED)
            return false
        }
        if (!cmd.confirmed && cmd.intent in setOf(IntentType.CALL_CONTACT, IntentType.CALL_NUMBER,
                IntentType.SEND_SMS, IntentType.SEND_WHATSAPP, IntentType.SEND_EMAIL)) {
            handleAwait(engine.awaitConfirmation(cmd, "आपने कहा " + cmd.utterance + "। आगे बढ़ूँ? हाँ या नहीं?"))
            return false
        }
        if (!executedIds.add(cmd.id)) return true // never execute the same command twice
        if (executedIds.size > 200) executedIds.remove(executedIds.first())
        _state.update { it.copy(phase = Phase.EXECUTING) }
        snapshot("before")
        step("dispatch",cmd.intent.name)
        val outcome = c.executor.execute(cmd, settings.value.copy(directCalling = false))
        step("executor",outcome.javaClass.simpleName)
        return applyOutcome(cmd, outcome)
    }

    private suspend fun applyOutcome(cmd: Command, outcome: Outcome): Boolean {
        when (outcome) {
            is Outcome.Done -> {
                if (cmd.intent == IntentType.PLAY_MUSIC && outcome.result.status == ExecutionStatus.CANCELLED) {
                    engine.clearPending()
                    _state.update { if (it.phase == Phase.EXECUTING) it.copy(phase = Phase.IDLE) else it }
                    return false
                }
                report(cmd, outcome.result)
                if (!outcome.result.status.isSuccess) engine.clearPending()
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
                permissionTrace=trace
                pendingPermissionCommand = outcome.command; pendingPermissionFallback = outcome.fallback
                say(outcome.rationale + " " + GUIDE_PERMISSION_DIALOG, ExecutionStatus.AWAITING_PERMISSION)
                requests.value = UiRequest.Permission(outcome.permission); return false
            }
            is Outcome.NeedSpecialAccess -> {
                getApplication<Application>().tryStart(outcome.intent)
                val guide = if (outcome.explanation.contains("चालू")) outcome.explanation else outcome.explanation + " " + GUIDE_SPECIAL_ACCESS
                engine.clearPending()
                report(cmd, ExecutionResult(ExecutionStatus.AWAITING_PERMISSION, guide)); return true
            }
            is Outcome.NeedPicker -> {
                pickerTrace=trace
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
        step("dialogue","CONFIRM")
        r.actions.filterIsInstance<Action.Say>().forEach { say(it.text, ExecutionStatus.AWAITING_USER_CONFIRMATION) }
        _state.update { it.copy(awaiting = r.awaiting, options = r.options, phase = Phase.AWAITING_USER) }
        if (voiceOnlyPopup || (heardByVoice && settings.value.speakResponses)) listenAgainAfterSpeaking() else scheduleTapHint()
    }

    private suspend fun report(cmd: Command, r: ExecutionResult) {
        retriedOnce = false
        if (r.status.isSuccess) {
            lastExecutedIntent = cmd.intent
            lastExecutedAtMs = System.currentTimeMillis()
            _state.update { it.copy(consecutiveMisses = 0, quickSuggestions = emptyList()) }
        }
        if (heardByVoice && app.sahayak.BuildConfig.DEBUG && audioStartedMs != 0L) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - audioStartedMs
            android.util.Log.i("BilluVoiceQA", "outcome=${r.status.name} elapsedMs=$elapsed")
        }
        engine.onExecuted(cmd, r.status.isSuccess)
        snapshot("after")
        step("outcome",r.status.name)
        if(cmd.intent!=IntentType.STOP_CANCEL) {
            try {
                val stored=withContext(Dispatchers.IO) {
                    if(c.settings.current().keepHistory) {
                        c.history.add(cmd.intent.id,r.status.name,System.currentTimeMillis())
                        true
                    } else false
                }
                step("history",if(stored) "saved" else "off")
            } catch(e:android.database.SQLException) { step("history","error") }
              catch(e:java.io.IOException) { step("history","error") }
        }
        if (cmd.intent == IntentType.STOP_CANCEL) { _state.update { it.copy(transcript = it.transcript + Turn(false, r.message, r.status)) }; return }
        say(r.message, r.status)
    }

    fun onPermissionResult(granted: Boolean) {
        val cmd = pendingPermissionCommand ?: return
        val savedTrace=permissionTrace
        val fallback = pendingPermissionFallback
        pendingPermissionCommand = null; pendingPermissionFallback = null
        viewModelScope.launch {
            pipeline.withLock {
                trace=savedTrace
                step("permission",if(granted) "allowed" else "denied")
                when {
                    granted -> { if (execute(cmd)) continueQueue() }
                    fallback != null -> { if (applyOutcome(cmd, fallback)) continueQueue() }
                    else -> {
                        engine.clearPending()
                        say("अनुमति नहीं मिली, इसलिए काम रोक दिया।", ExecutionStatus.AWAITING_PERMISSION)
                    }
                }
            }
        }
    }

    fun onMicPermissionResult(granted: Boolean) {
        if (granted) onMicTapped(true) else say("बोलकर बताने के लिए माइक की अनुमति चाहिए। तब तक आप नीचे लिखकर बता सकते हैं।", ExecutionStatus.AWAITING_PERMISSION)
    }

    fun onPicked(uri: android.net.Uri?) {
        val savedTrace=pickerTrace
        val (cmd, kind) = pendingPicker ?: return
        pendingPicker = null
        viewModelScope.launch {
            pipeline.withLock { trace=savedTrace;step("picker",if(uri==null) "cancelled" else "selected"); if (applyOutcome(cmd, c.executor.onPicked(cmd, kind, uri))) continueQueue() }
        }
    }

    private suspend fun continueQueue() = handle(engine.nextStep())

    /**
     * Shows [text] in full; speaks [spoken] if given, else a brief version of it. A "can't do" or
     * failure reply is cut to the sentence that says so (plus a closing offer question), because
     * waiting through a long sentence before asking again feels slow; the details stay on screen.
     */
    private fun say(text: String, status: ExecutionStatus, spoken: String? = null, showStatus: Boolean = true) {
        val mood = when (status) {
            ExecutionStatus.COMPLETED_AND_VERIFIED, ExecutionStatus.DELEGATED_TO_APPLICATION -> CatMood.HAPPY
            ExecutionStatus.FAILED, ExecutionStatus.UNSUPPORTED_ON_DEVICE, ExecutionStatus.APPLICATION_NOT_INSTALLED -> CatMood.SAD
            else -> CatMood.IDLE
        }
        _state.update { it.copy(transcript = (it.transcript + Turn(false, text, status.takeIf { showStatus })).takeLast(40), mood = mood) }
        // Remember guidance for a step the user must finish in another app ("भेजें बटन दबाइए").
        if (status == ExecutionStatus.DELEGATED_TO_APPLICATION || status == ExecutionStatus.USER_ACTION_REQUIRED || status == ExecutionStatus.AWAITING_PERMISSION) {
            lastExternalHint = text; lastExternalHintAt = System.currentTimeMillis()
        }
        moodJob?.cancel()
        if (mood != CatMood.IDLE) moodJob = viewModelScope.launch { delay(3500); _state.update { it.copy(mood = CatMood.IDLE) } }
        engine.onSpoken(text)
        if (voiceOnlyPopup || settings.value.speakResponses) {
            val spokenText = spoken ?: if (voiceOnlyPopup && status.isSuccess) {
                app.sahayak.speech.SpeechOutput.sentences(text).firstOrNull() ?: text
            } else {
                brief(text, status)
            }
            _state.update { it.copy(phase = Phase.SPEAKING) }
            c.speechOut.speak(spokenText)
        }
    }

    // ------------------------------------------------------------------ cat: mimic, taps, "where do I tap?"
    private var hintJob: Job? = null
    private var moodJob: Job? = null
    private var lastExternalHint: String? = null
    private var lastExternalHintAt = 0L

    /** Handles talk that is about the cat or the screen itself. @return true when handled (engine not used). */
    private fun handleCatTalk(t: String, original: String = t): Boolean {
        val k = TextNormalizer.key(t)
        val st = _state.value
        if (st.mimic) {
            if (MIMIC_OFF.any { k.contains(it) } || STOP_WORDS.any { k == it || k.startsWith("$it ") }) { setMimic(false); return true }
            addUserTurn(t)
            _state.update { it.copy(transcript = (it.transcript + Turn(false, t)).takeLast(40), mood = CatMood.HAPPY, phase = Phase.SPEAKING) }
            c.speechOut.speak(t, pitchOverride = 1.75f)
            return true
        }
        if (MIMIC_OFF.none { k.contains(it) } && MIMIC_ON.any { k.contains(it) }) { addUserTurn(t); setMimic(true); return true }
        if (WHERE_TAP.any { k.contains(it) }) { addUserTurn(t); explainWhereToTap(); return true }
        if (st.awaiting == null) {
            app.sahayak.character.BilluCommandParser.parse(t, ++characterCmdSeq)?.let { cmd ->
                if (settings.value.characterId == "ginger" && cmd.action == app.sahayak.character.BilluAction.SIT) {
                    addUserTurn(t)
                    say("मैं खड़ा ही रहूँगा।", ExecutionStatus.UNSUPPORTED_ON_DEVICE, showStatus = false)
                    return true
                }
                addUserTurn(original)
                _state.update { it.copy(phase = Phase.IDLE, consecutiveMisses = 0, quickSuggestions = emptyList()) }
                _characterCommand.value = cmd
                when {
                    !cmd.speakReply -> {
                        moodJob?.cancel()
                        _state.update {
                            it.copy(
                                transcript = (it.transcript + Turn(false, cmd.replyHindi)).takeLast(40),
                                mood = CatMood.HAPPY,
                            )
                        }
                        moodJob = viewModelScope.launch { delay(2400); _state.update { it.copy(mood = CatMood.IDLE) } }
                    }
                    cmd.replyDelayMs > 0L -> {
                        delayedCatSpeechJob = viewModelScope.launch {
                            delay(cmd.replyDelayMs)
                            say(cmd.replyHindi, ExecutionStatus.COMPLETED_AND_VERIFIED, showStatus = false)
                        }
                    }
                    else -> say(cmd.replyHindi, ExecutionStatus.COMPLETED_AND_VERIFIED, showStatus = false)
                }
                return true
            }
        }
        return false
    }

    /** The last input came from the microphone (not typed). */
    private var heardByVoice = false
    private var audioStartedMs = 0L
    private var retriedOnce = false

    private var voiceRetry: Job? = null
    fun cancelVoiceRetry() {
        voiceRetry?.cancel()
        voiceRetry = null
        c.executor.invalidatePlaybackLookup()
    }

    private fun listenAgainAfterSpeaking() {
        cancelVoiceRetry()
        voiceRetry = viewModelScope.launch {
            delay(400)
            c.speechOut.speaking.first { !it }
            delay(250)
            voiceRetry = null
            val state = _state.value
            if (state.screen == Screen.ASSISTANT && state.phase in setOf(Phase.IDLE, Phase.AWAITING_USER) && hasMicPermission())
                onMicTapped(true)
        }
    }

    private fun addUserTurn(t: String) = _state.update { it.copy(transcript = (it.transcript + Turn(true, t)).takeLast(40)) }

    fun setMimic(on: Boolean) {
        _state.update { it.copy(mimic = on) }
        say(if (on) "ठीक है! अब आप जो बोलेंगे, मैं वही मज़ेदार आवाज़ में दोहराऊँगा। रोकने के लिए 'नकल बंद करो' बोलिए।"
            else "नकल बंद। अब मैं फिर से आपके काम करूँगा।", ExecutionStatus.COMPLETED_AND_VERIFIED)
    }

    /** The control the user most likely needs to tap right now. */
    private fun currentTarget(): TapTarget {
        val st = _state.value
        val r = st.recognition
        return when {
            st.awaiting == Awaiting.CONFIRMATION -> TapTarget.YES
            st.options.isNotEmpty() -> TapTarget.OPTIONS
            r != null && r.googleSpeechApp && r.googleHindiOffline == false -> TapTarget.HINDI_PACK
            else -> TapTarget.MIC
        }
    }

    private fun guideText(t: TapTarget) = when (t) {
        TapTarget.YES -> "नीचे हरे रंग का 'हाँ, कर दो' बटन दबाइए, या बस 'हाँ' बोलिए। मना करना हो तो 'नहीं' दबाइए। मैं पंजे से दिखा रहा हूँ।"
        TapTarget.OPTIONS -> "नीचे दिए नामों में से जो सही है, उस पर दबाइए, या उसका नंबर बोलिए। मैं पंजे से दिखा रहा हूँ।"
        TapTarget.HINDI_PACK -> "ऊपर 'पैक लगाएँ' बटन दबाइए। फिर खुली सूची में 'हिन्दी' ढूँढकर उसके आगे का डाउनलोड वाला निशान दबाइए। इससे मैं बिना इंटरनेट आपकी बात ठीक से समझ पाऊँगा।"
        TapTarget.MIC -> "नीचे बीच में बड़ा गोल माइक बटन दबाइए और बोलिए। मैं पंजे से दिखा रहा हूँ।"
    }

    /** Answers "कहाँ दबाऊँ?": points at the control here, or repeats the step for another app. */
    fun explainWhereToTap() {
        val target = currentTarget()
        val external = lastExternalHint?.takeIf { System.currentTimeMillis() - lastExternalHintAt < 3 * 60_000 }
        if (target == TapTarget.MIC && external != null) {
            say("$external वह बटन दूसरे ऐप में है, इसलिए मैं वहाँ पंजे से नहीं दिखा सकता — बोलकर बता रहा हूँ।", ExecutionStatus.USER_ACTION_REQUIRED)
            _state.update { it.copy(pointAt = null) }
            return
        }
        say(guideText(target), ExecutionStatus.USER_ACTION_REQUIRED)
        _state.update { it.copy(pointAt = target) }
    }

    /** If the user is stuck on a question for a while, the cat says where to tap and points. */
    private fun scheduleTapHint() {
        hintJob?.cancel()
        if (!settings.value.tapGuidance) return
        hintJob = viewModelScope.launch {
            delay(1500)
            c.speechOut.speaking.first { !it } // wait until the question has been spoken
            delay(HINT_DELAY_MS)
            val st = _state.value
            if (st.phase == Phase.AWAITING_USER && st.awaiting != null && st.screen == Screen.ASSISTANT) explainWhereToTap()
        }
    }

    fun clearPointing() = _state.update { it.copy(pointAt = null) }

    /** Opens Google's offline-languages screen and says what to tap there. */
    fun openHindiPack() {
        if (c.speechIn.openGoogleLanguagePacks())
            speakGuide("स्क्रीन पर Google की एक छोटी खिड़की खुली है — उसमें नीचे दाईं ओर नीले 'Download' शब्द को दबाइए। लगभग साठ एमबी का पैक आएगा। उसके बाद मैं बिना इंटरनेट आपकी बात बहुत अच्छे से समझूँगा।")
        else speakGuide("Google की भाषा सेटिंग नहीं खुल पाई। फोन की सेटिंग में 'Speech Services by Google' खोलकर ऑफ़लाइन भाषाओं में हिन्दी जोड़िए।")
    }

    /** Spoken help for a step the user does on a system screen we just opened. */
    fun speakGuide(text: String) = say(text, ExecutionStatus.USER_ACTION_REQUIRED)

    /** Plays a short sample in the chosen voice. */
    fun previewVoice(name: String) {
        val s = settings.value
        c.speechOut.configure(s.speechRate, s.voicePitch, name, s.naturalVoice)
        c.speechOut.speak("नमस्ते! मैं बिल्लू हूँ। क्या यह आवाज़ आपको पसंद है?")
    }

    /** Plays one of the phone's own voices, even while बिल्लू's natural voice is on. */
    fun previewPhoneVoice(name: String) {
        val s = settings.value
        c.speechOut.configure(s.speechRate, s.voicePitch, name, s.naturalVoice)
        c.speechOut.stop()
        c.speechOut.speakWithPhoneVoice("नमस्ते! मैं बिल्लू हूँ। क्या यह आवाज़ आपको पसंद है?")
    }

    /** Tapping the cat: a little reaction spaced slightly after purr/bell audio so sounds never clash. */
    fun onCatTapped(head: Boolean, speakReaction: Boolean = true) {
        if (_state.value.phase == Phase.LISTENING) return
        moodJob?.cancel()
        catTapJob?.cancel()
        _state.update { it.copy(mood = CatMood.HAPPY) }
        moodJob = viewModelScope.launch { delay(2500); _state.update { it.copy(mood = CatMood.IDLE) } }
        if (!speakReaction || !settings.value.speakResponses) return
        val lines = if (head) listOf("हीही! गुदगुदी होती है!", "म्याऊँ! सिर सहलाना अच्छा लगता है।", "अरे वाह, प्यार से!")
                    else listOf("म्याऊँ! पेट पर नहीं, हीही!", "हीही, मज़ा आ गया!", "मुझे कुछ काम बताइए ना!")
        catTapJob = viewModelScope.launch {
            delay(450)
            if (_state.value.phase != Phase.LISTENING) {
                _state.update { it.copy(phase = Phase.SPEAKING) }
                c.speechOut.speak(lines.random(), pitchOverride = 1.3f)
            }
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
    fun deleteAllData() = viewModelScope.launch { Diagnostics.log.clear(); c.deleteAllData(); clearTranscript(); say("आपका सारा सहेजा हुआ डेटा मिटा दिया है।", ExecutionStatus.COMPLETED_AND_VERIFIED) }
    fun container() = c

    override fun onCleared() {
        if (c.executor.host === this) {
            c.speechIn.stop()
            c.executor.host = null
        }
        super.onCleared()
    }

    companion object {
        private val SHORT_SPOKEN = setOf(ExecutionStatus.FAILED, ExecutionStatus.UNSUPPORTED_ON_DEVICE,
            ExecutionStatus.APPLICATION_NOT_INSTALLED, ExecutionStatus.CANCELLED)
        private val NEGATION = Regex("नहीं|मना|बस में नहीं|\\sन\\s")

        /**
         * Spoken form of a reply. Failure-type replies keep the sentences up to the one that says
         * what cannot be done (always kept, so it stays honest) plus a final offer question; at most two.
         */
        fun brief(text: String, status: ExecutionStatus): String {
            if (status !in SHORT_SPOKEN) return text
            val s = app.sahayak.speech.SpeechOutput.sentences(text)
            if (s.size <= 1) return text
            val neg = s.indexOfFirst { NEGATION.containsMatchIn(it) }.let { if (it < 0) 0 else it }
            val kept = s.take(neg + 1).takeLast(2).toMutableList()
            val offer = s.last()
            if (kept.size < 2 && offer.trimEnd().endsWith("?") && offer !in kept) kept += offer
            return kept.joinToString(" ")
        }

        const val ACTION_LISTEN = "app.sahayak.action.LISTEN"
        const val ACTION_TORCH = "app.sahayak.action.TORCH"
        const val HINT_DELAY_MS = 8000L

        const val GUIDE_PERMISSION_DIALOG = "अब स्क्रीन पर एक छोटी खिड़की खुलेगी — उसमें 'अनुमति दें' या 'ऐप इस्तेमाल करते समय' वाला बटन दबाइए।"
        const val GUIDE_SPECIAL_ACCESS = "जो सेटिंग खुली है, उसमें 'बिल्लू' के आगे वाला बटन दबाकर चालू कीजिए, फिर पीछे वाला बटन दबाकर वापस आइए।"

        /** Matched against normalised text (nukta dropped, chandrabindu → anusvara). */
        private val WHERE_TAP = listOf("कहां दबा", "कहा दबा", "किधर दबा", "कहां टैप", "किधर टैप", "कहां क्लिक", "किधर क्लिक",
            "कहां छू", "कौन सा बटन", "कौनसा बटन", "बटन कहां", "kahan daba", "kaha daba", "kidhar daba", "kahan tap", "kaha tap", "kahan click", "kaun sa button")
        private val MIMIC_ON = listOf("नकल कर", "नकल उतार", "मेरी नकल", "नकल मोड", "नकल वाला", "nakal kar", "naqal kar", "meri nakal")
        private val MIMIC_OFF = listOf("नकल बंद", "नकल मत", "नकल रोक", "नकल छोड", "nakal band", "nakal mat")
        private val STOP_WORDS = listOf("बस", "रुको", "रुक जाओ", "बंद करो", "स्टॉप", "stop", "bas")
        private const val FOLLOW_UP_WINDOW_MS = 15_000L
        val RECOVERY_PILLS = listOf("टॉर्च जला दो", "बिल्लू, नाचो", "बैटरी कितनी है")
    }
}
