package app.sahayak.engine

import app.sahayak.engine.intent.Candidate
import app.sahayak.engine.intent.Clause
import app.sahayak.engine.intent.CommandSplitter
import app.sahayak.engine.intent.Entities
import app.sahayak.engine.intent.ExecutionClass
import app.sahayak.engine.intent.Extract
import app.sahayak.engine.intent.IntentRecognizer
import app.sahayak.engine.intent.IntentType
import app.sahayak.engine.intent.IntentType.*
import app.sahayak.engine.intent.Recognition
import app.sahayak.engine.intent.Risk
import app.sahayak.engine.intent.Step
import app.sahayak.engine.intent.AudioStream
import app.sahayak.engine.matching.NameMatcher
import app.sahayak.engine.number.HindiNumbers
import app.sahayak.engine.result.Replies
import app.sahayak.engine.text.Concept
import app.sahayak.engine.text.Lexicon
import app.sahayak.engine.text.TextNormalizer
import app.sahayak.engine.time.HindiTimeParser
import java.time.LocalDateTime

/** A fully interpreted, policy-checked instruction ready for the Android layer. */
data class Command(
    val id: Long,
    val intent: IntentType,
    val entities: Entities,
    val utterance: String,
    /** The user explicitly confirmed this command in our UI. */
    val confirmed: Boolean = false,
)

enum class SayKind { INFO, CLARIFY, CONFIRM, REFUSE, NEGATED, CANCELLED, NOT_UNDERSTOOD }

sealed interface Action {
    data class Execute(val command: Command) : Action
    data class Say(val text: String, val kind: SayKind) : Action
}

enum class Awaiting { CONFIRMATION, CLARIFICATION, CHOICE }

data class ChoiceOption(val label: String, val value: String)

data class EngineResult(
    val actions: List<Action>,
    val awaiting: Awaiting? = null,
    val options: List<ChoiceOption> = emptyList(),
    val duplicate: Boolean = false,
    /** Debug view of what was recognised, for the developer diagnostics screen and tests. */
    val recognitions: List<Recognition> = emptyList(),
)

/**
 * The pure, platform-independent assistant brain: language understanding, short-lived
 * conversation context and the safety policy. It never touches Android; the app executes
 * [Action.Execute] commands and reports back through [onExecuted].
 *
 * Thread-confined: call from one thread (the app uses a single coroutine dispatcher).
 */
class AssistantEngine(
    private val now: () -> LocalDateTime,
    private val monotonicMillis: () -> Long,
) {
    val timeParser = HindiTimeParser(now)
    private val recognizer = IntentRecognizer(timeParser)
    private val splitter = CommandSplitter(recognizer)
    private var nextId = 1L

    // ---- short-lived conversation state
    private sealed interface Pending {
        val at: Long
        data class Playback(override val at: Long) : Pending
        data class Confirm(val command: Command, override val at: Long) : Pending
        data class Slot(val candidate: Candidate, val slot: String, val utterance: String, override val at: Long) : Pending
        data class AmPm(val candidate: Candidate, val utterance: String, override val at: Long) : Pending
        data class Choice(val command: Command, val slot: String, val options: List<ChoiceOption>, override val at: Long) : Pending
    }
    private var pending: Pending? = null
    private val queue = ArrayDeque<Recognition>()
    private var stepwise = false
    private var queueStarted = 0L

    // Android may pause on a picker, permission or disambiguation after any action.
    // Never consume its successor until the caller explicitly resumes.
    fun processStep(input: String) = oneStep { process(input) }
    fun nextStep() = oneStep {
        if (monotonicMillis() - queueStarted > PENDING_TTL_MS) queue.clear()
        continueQueue()
    }
    private inline fun oneStep(block: () -> EngineResult): EngineResult {
        stepwise = true
        return try { block() } finally { stepwise = false }
    }

    private var lastAction: Command? = null
    private var lastActionAt = 0L
    private var lastInput: String? = null
    private var lastInputAt = 0L
    private var lastSpoken: String? = null

    val hasPending: Boolean get() = pending != null

    /** Preserve a veto and the full title when the restricted vocabulary drops words. */
    fun bestHearing(alternatives: List<String>): String {
        val heard = alternatives.filter { it.isNotBlank() }.distinct().take(6)
        if (heard.size <= 1) return heard.firstOrNull().orEmpty()
        val readings = heard.map { it to recognize(stripWakeWord(it)) }
        readings.firstOrNull { (_, r) -> r.intent == STOP_CANCEL && r.score >= 0.9 }?.let { return it.first }
        readings.firstOrNull { (_, r) -> r.negated || r.intent.risk == Risk.PROHIBITED }?.let { return it.first }
        if (pending is Pending.Confirm) {
            return heard.firstOrNull { stripWakeWord(it).lowercase() in setOf("नहीं", "नही", "न", "ना", "no", "nahi", "nahin") }
                ?: heard.first()
        }
        val best = readings.maxByOrNull { (_, r) -> if (r.recognized) r.score else 0.0 }!!
        if (best.second.intent in setOf(PLAY_MUSIC, MEDIA_RESUME, UNKNOWN)) {
            val videos = readings.filter { (_, r) -> r.intent == PLAY_MUSIC && !r.best.entities.query.isNullOrBlank() }
            val title = videos.firstOrNull()?.second?.best?.entities?.query
            if (title != null) return videos.filter { (_, r) ->
                " ${r.best.entities.query} ".contains(" $title ", ignoreCase = true)
            }.maxByOrNull { it.second.best.entities.query!!.length }!!.first
        }
        return best.first
    }

    fun recognize(text: String): Recognition = recognizer.recognize(Clause.parse(text))

    /** Main entry point for a typed or recognised utterance. */
    /** "बिल्लू, टॉर्च जला दो" → "टॉर्च जला दो". The assistant's own name is not part of a command. */
    fun stripWakeWord(input: String): String = WAKE_PREFIX.replace(input, "").trim()

    fun process(rawInput: String): EngineResult {
        val input = stripWakeWord(rawInput).ifEmpty { rawInput }
        val t = monotonicMillis()
        val trimmed = LEVEL_KAAM.replace(input.trim(), "\$1\$2 कम")
        if (trimmed.isEmpty()) return EngineResult(emptyList())
        if (trimmed.length > MAX_INPUT) return say(Replies.NOT_UNDERSTOOD, SayKind.NOT_UNDERSTOOD)
        val key = TextNormalizer.key(trimmed)
        if (key == lastInput && t - lastInputAt < DUPLICATE_WINDOW_MS) return EngineResult(emptyList(), duplicate = true)
        lastInput = key; lastInputAt = t

        if (pending == null || t - queueStarted > PENDING_TTL_MS) queue.clear()
        val whole = Clause.parse(trimmed)
        val first = recognizer.recognize(whole)

        // 1. Safety: stop/cancel is recognised before anything else and clears all state.
        if (first.intent == STOP_CANCEL && first.score >= 0.9) {
            val hadSomething = pending != null || queue.isNotEmpty()
            clearPending()
            return EngineResult(listOf(Action.Execute(newCommand(STOP_CANCEL, Entities(), trimmed)),
                Action.Say(if (hadSomething) Replies.CANCELLED else "ठीक है।", SayKind.CANCELLED)), recognitions = listOf(first))
        }

        // 2. Expire stale context.
        pending?.let { if (t - it.at > PENDING_TTL_MS) { clearPending() } }

        // 3. Answer to a pending question.
        pending?.let { p -> resolvePending(p, whole, first, trimmed)?.let { return it } }
        // A new goal supersedes any pending remainder, even if handled before splitting.
        queue.clear()

        if (first.intent.risk != Risk.PROHIBITED && !first.negated && whole.size in 2..5 &&
            whole.tokens.last() in setOf("मिनट","सेकंड","घंटे","घंटा","minute","minutes")) {
            timeParser.parseDuration(whole.tokens)?.let { (d, used) ->
                if (used.size == whole.size && d.seconds in 1L..86400L) {
                    queue.clear()
                    return awaitConfirmation(newCommand(START_TIMER, Entities(duration=d), trimmed),
                        "${HindiTimeParser.describeDuration(d)} का टाइमर लगाऊँ?")
                }
            }
        }
        if (trimmed.lowercase().trimEnd('।','?','!') in PLAY_PROMPTS) {
            clearPending()
            pending = Pending.Playback(t)
            return EngineResult(listOf(Action.Say("क्या चलाऊँ? गाने या वीडियो का नाम बताइए।", SayKind.CLARIFY)), Awaiting.CLARIFICATION)
        }

        // 4. Relative follow-ups to the previous action.
        if (lastAction != null && t - lastActionAt < FOLLOW_UP_TTL_MS) {
            followUp(whole, first, trimmed)?.let { return it }
        }

        // 5. Fresh command(s).
        // "Open YouTube and play …" is one goal. Avoid launching its home screen first.
        val mediaTail = OPEN_YOUTUBE_THEN.matchEntire(trimmed)?.groupValues?.get(1)
        val media = mediaTail?.let { Clause.parse(it) }?.takeIf {
            val match = recognizer.recognize(it)
            match.intent == PLAY_MUSIC && !match.negated && splitter.split(it).size == 1
        }
        val clauses = if (media != null) listOf(media) else splitter.split(whole)
        val recs = clauses.map { recognizer.recognize(it) }
        if (recs.size == 1 && (!recs[0].recognized)) {
            salvage(whole, trimmed)?.let { return it }
            return EngineResult(listOf(Action.Say(Replies.NOT_UNDERSTOOD, SayKind.NOT_UNDERSTOOD)), recognitions = recs)
        }
        queue.clear()
        queueStarted = t
        queue.addAll(recs)
        return drainQueue(recs)
    }

    /** The Android layer found several matches (contacts, numbers) and needs the user to pick. */
    fun awaitChoice(command: Command, slot: String, options: List<ChoiceOption>, question: String): EngineResult {
        pending = Pending.Choice(command, slot, options, monotonicMillis())
        return EngineResult(listOf(Action.Say(question, SayKind.CLARIFY)), Awaiting.CHOICE, options)
    }

    /** The Android layer needs a yes/no before it proceeds (e.g. direct call, saving an alias). */
    fun awaitConfirmation(command: Command, question: String): EngineResult {
        pending = Pending.Confirm(command, monotonicMillis())
        return EngineResult(listOf(Action.Say(question, SayKind.CONFIRM)), Awaiting.CONFIRMATION)
    }

    /** Continue with remaining clauses of a compound command after an interaction. */
    fun continueQueue(): EngineResult = if (pending == null && queue.isNotEmpty()) drainQueue(emptyList()) else EngineResult(emptyList())

    fun onExecuted(command: Command, success: Boolean) {
        if (success && command.intent != STOP_CANCEL && command.intent != REPEAT_LAST) {
            lastAction = command; lastActionAt = monotonicMillis()
        }
    }

    fun onSpoken(text: String) { lastSpoken = text }
    fun lastSpokenText(): String? = lastSpoken

    fun clearPending() { pending = null; queue.clear() }

    fun newCommand(intent: IntentType, e: Entities, utterance: String, confirmed: Boolean = false) =
        Command(nextId++, intent, e, utterance, confirmed)

    // ------------------------------------------------------------------------------------------
    private fun drainQueue(recs: List<Recognition>): EngineResult {
        val actions = ArrayList<Action>()
        while (queue.isNotEmpty()) {
            val r = queue.removeFirst()
            val res = decide(r.best, r, r.clause.originalText + (r.clause.payload?.let { " कि $it" } ?: ""))
            actions += res.actions
            if (res.awaiting != null || stepwise) return res.copy(actions = actions, recognitions = recs)
        }
        return EngineResult(actions, recognitions = recs)
    }

    /** Applies the risk/ambiguity policy to one recognised candidate. */
    private fun decide(c: Candidate, r: Recognition?, utterance: String): EngineResult {
        val t = monotonicMillis()
        val intent = c.intent
        if (intent.risk == Risk.PROHIBITED) return say(Replies.prohibited(intent), SayKind.REFUSE)
        if (intent == UNSUPPORTED_ACTION) return say(Replies.unsupported(c.entities.label), SayKind.INFO)
        if (intent == UNKNOWN || c.score < IntentRecognizer.LOW) return say(Replies.NOT_UNDERSTOOD, SayKind.NOT_UNDERSTOOD)
        if (r != null && r.negated && !intent.readOnly) return say(Replies.negated(intent), SayKind.NEGATED)
        if (c.missing != null) {
            pending = Pending.Slot(c, c.missing, utterance, t)
            return EngineResult(listOf(Action.Say(Replies.askSlot(intent, c.missing), SayKind.CLARIFY)), Awaiting.CLARIFICATION)
        }
        val time = c.entities.time
        if (intent in SCHEDULING && time != null) {
            time.amPmOptions?.let { (a, p) ->
                pending = Pending.AmPm(c, utterance, t)
                return EngineResult(listOf(Action.Say(Replies.amPmQuestion(intent, a, p), SayKind.CLARIFY)), Awaiting.CLARIFICATION,
                    listOf(ChoiceOption(HindiTimeParser.describeClock(a.toLocalTime()), "am"), ChoiceOption(HindiTimeParser.describeClock(p.toLocalTime()), "pm")))
            }
            if (time.isInPast) return say(Replies.PAST_TIME, SayKind.CLARIFY)
        }
        val command = newCommand(intent, c.entities, utterance)
        val weak = c.score < IntentRecognizer.HIGH || (r?.ambiguous == true)
        // A harmless best guess (answering a question, opening a settings page) is simply done: a vague
        // "shall I do this?" is worse than the page the user half-asked for.
        val harmlessGuess = r?.ambiguous != true && intent.risk == Risk.LOW && (intent.readOnly || intent == OPEN_SETTINGS)
        if ((weak && !harmlessGuess) || needsConfirmation(intent, c.entities)) {
            pending = Pending.Confirm(command, t)
            val q = if (needsConfirmation(intent, c.entities)) Replies.confirm(intent, c.entities)
                else "क्या आप चाहते हैं कि मैं ${Replies.describeShort(intent)} करूँ?"
            return EngineResult(listOf(Action.Say(q, SayKind.CONFIRM)), Awaiting.CONFIRMATION)
        }
        return EngineResult(listOf(Action.Execute(command)))
    }

    private fun needsConfirmation(intent: IntentType, e: Entities): Boolean = when {
        intent.risk == Risk.HIGH && intent.execution == ExecutionClass.DIRECT -> true
        intent == RINGER_SILENT || intent == DND_ON -> true
        intent == VOLUME_MUTE && (e.stream == AudioStream.ALARM || e.stream == AudioStream.RING) -> true
        else -> false
    }

    private fun resolvePending(p: Pending, cl: Clause, rec: Recognition, raw: String): EngineResult? {
        val t = monotonicMillis()
        val yes = cl.hasAny(Concept.YES, Concept.OK) && !cl.has(Concept.NEGATION) && cl.size <= 5
        val no = (cl.hasAny(Concept.NO, Concept.NEGATION, Concept.WRONG) && cl.size <= 4) || raw.lowercase() in setOf("no", "nahi", "nahin", "cancel", "रहने दो")
        val freshCommand = rec.recognized && rec.score >= 0.88 && rec.intent !in setOf(STOP_CANCEL, GREETING, THANKS, UNKNOWN) &&
            rec.best.missing == null
        when (p) {
            is Pending.Playback -> {
                clearPending()
                if (t - p.at > 20_000L) return null
                if (no || rec.negated || raw.lowercase() in setOf("cancel", "never mind", "बस", "रहने दो"))
                    return say(Replies.CANCELLED, SayKind.CANCELLED)
                // An explicit device name can complete a clipped "चला दो".
                if (raw.lowercase() in setOf("टॉर्च", "टार्च", "torch", "flashlight"))
                    return decide(Candidate(FLASHLIGHT_ON, 1.0), null, raw)
                if (rec.recognized || rec.intent.risk == Risk.PROHIBITED || splitter.split(cl).size != 1) return null
                if (yes || raw.any { it.isDigit() } || cl.payload != null) return say(Replies.NOT_UNDERSTOOD, SayKind.NOT_UNDERSTOOD)
                val video = app.sahayak.engine.intent.Everyday.requestedVideo(
                    Clause.parse("play $raw"), allowBare = false
                ) ?: return say(Replies.NOT_UNDERSTOOD, SayKind.NOT_UNDERSTOOD)
                // A fragment could be personal. Never send it to another app without confirmation.
                return awaitConfirmation(newCommand(PLAY_MUSIC, video.entities, raw),
                    "यूट्यूब पर ‘${video.entities.query}’ चलाऊँ?")
            }
            is Pending.Confirm -> {
                if (yes && !no && !freshCommand) {
                    pending = null
                    val res = EngineResult(listOf(Action.Execute(p.command.copy(confirmed = true))))
                    return res.withContinuation()
                }
                if (no) { clearPending(); return say(Replies.NOT_DONE, SayKind.CANCELLED) }
                pending = null
                return null // treat as a new command
            }
            is Pending.AmPm -> {
                val opts = p.candidate.entities.time?.amPmOptions ?: run { pending = null; return null }
                val am = cl.hasAnyWord("सुबह", "subah", "morning", "सवेरे", "am") || ordinal(cl) == 1
                val pm = cl.hasAnyWord("शाम", "रात", "दोपहर", "shaam", "raat", "evening", "night", "pm") || ordinal(cl) == 2
                if (am == pm) {
                    if (no) { clearPending(); return say(Replies.NOT_DONE, SayKind.CANCELLED) }
                    if (freshCommand) { pending = null; return null }
                    return EngineResult(listOf(Action.Say("कृपया ‘सुबह’ या ‘शाम’ बोलिए।", SayKind.CLARIFY)), Awaiting.CLARIFICATION,
                        listOf(ChoiceOption(HindiTimeParser.describeClock(opts.first.toLocalTime()), "am"), ChoiceOption(HindiTimeParser.describeClock(opts.second.toLocalTime()), "pm")))
                }
                val chosen = if (am) opts.toList().first { it.hour < 12 } else opts.toList().first { it.hour >= 12 }
                pending = null
                val e = p.candidate.entities.copy(time = p.candidate.entities.time!!.copy(dateTime = chosen, amPmOptions = null))
                return decide(p.candidate.copy(entities = e), null, p.utterance).withContinuation()
            }
            is Pending.Slot -> {
                if (no) { clearPending(); return say(Replies.NOT_DONE, SayKind.CANCELLED) }
                if (freshCommand && p.slot !in setOf("text")) { pending = null; return null }
                val filled = fillSlot(p.candidate, p.slot, cl, raw) ?: return EngineResult(
                    listOf(Action.Say(Replies.askSlot(p.candidate.intent, p.slot), SayKind.CLARIFY)), Awaiting.CLARIFICATION)
                pending = null
                return decide(filled, null, p.utterance + " · " + raw).withContinuation()
            }
            is Pending.Choice -> {
                if (no || rec.negated || cl.hasAny(Concept.NEGATION, Concept.NO, Concept.WRONG)) { clearPending(); return say(Replies.NOT_DONE, SayKind.CANCELLED) }
                if (freshCommand) { pending = null; return null }
                val idx = ordinal(cl)?.let { if (it == -1) p.options.size else it }
                val chosen = if (idx != null) p.options.getOrNull(idx - 1) else {
                    val ranked = NameMatcher(p.options.map { it.label to it }).rank(raw, 2, 0.0)
                    ranked.firstOrNull()?.item?.takeIf {
                        NameMatcher.isDecisive(ranked, threshold = 0.92, gap = 0.09)
                    }
                }
                if (chosen == null) {
                    return EngineResult(listOf(Action.Say("इनमें से कौन सा? ‘पहला’, ‘दूसरा’ बोलिए या नाम बताइए।", SayKind.CLARIFY)), Awaiting.CHOICE, p.options)
                }
                pending = null
                val e = p.command.entities.copy(selectedValue = chosen.value, contactQuery = p.command.entities.contactQuery ?: chosen.label)
                return EngineResult(listOf(Action.Execute(p.command.copy(entities = e)))).withContinuation()
            }
        }
    }
    private fun EngineResult.withContinuation(): EngineResult {
        if (stepwise || awaiting != null || pending != null || queue.isEmpty()) return this
        val next = drainQueue(emptyList())
        return next.copy(actions = actions + next.actions, recognitions = recognitions + next.recognitions)
    }


    private fun fillSlot(c: Candidate, slot: String, cl: Clause, raw: String): Candidate? {
        val e = c.entities
        val clean = Extract.cleanPhrase(raw.trim().trimEnd('।', '.', '?'))
        val filled: Entities = when (slot) {
            "time" -> {
                val t = timeParser.parse(cl.tokens)
                if (t.dateTime == null && t.amPmOptions == null && t.recurrence == null && t.clock == null) return null
                val merged = e.time?.let { old -> if (t.recurrence == null && old.recurrence != null) t.copy(recurrence = old.recurrence) else t } ?: t
                e.copy(time = merged)
            }
            "duration" -> {
                val d = timeParser.parseDuration(cl.tokens)?.first ?: return null
                e.copy(duration = d)
            }
            "text" -> if (clean.isBlank()) return null else e.copy(text = raw.trim())
            "contact", "recipient" -> {
                val phone = HindiNumbers.phoneNumber(cl.tokens)
                if (phone != null) e.copy(phoneNumber = phone.first)
                else {
                    val rel = cl.tokens.firstNotNullOfOrNull { Lexicon.relationOf(it) }
                    val name = Extract.cleanPhrase(clean.removeSuffix(" को").removeSuffix(" ko"))
                    if (name.isBlank()) return null
                    e.copy(contactQuery = name, relation = if (cl.size <= 2) rel else null)
                }
            }
            "phone_number" -> e.copy(phoneNumber = HindiNumbers.phoneNumber(cl.tokens)?.first ?: return null)
            "query", "place", "app" -> if (clean.isBlank()) return null else when (slot) {
                "place" -> e.copy(place = clean)
                "app" -> e.copy(appQuery = clean)
                else -> e.copy(query = clean)
            }
            "items" -> {
                val items = raw.split(Regex("\\s*(,|\\bऔर\\b|\\baur\\b)\\s*")).map { Extract.cleanPhrase(it) }.filter { it.isNotBlank() }
                if (items.isEmpty()) return null else e.copy(items = items)
            }
            else -> return null
        }
        // After filling one slot, re-check the others this intent needs.
        val stillMissing = when (c.intent) {
            CREATE_REMINDER -> if (filled.text == null) "text" else if (filled.time?.let { it.dateTime != null || it.amPmOptions != null || it.recurrence != null } != true) "time" else null
            SEND_SMS, SEND_EMAIL -> if (filled.contactQuery == null && filled.phoneNumber == null) "recipient" else if (filled.text == null) "text" else null
            SEND_WHATSAPP -> if (filled.contactQuery == null && filled.phoneNumber == null) "recipient" else null
            else -> null
        }
        return c.copy(entities = filled, missing = stillMissing, score = maxOf(c.score, 0.9))
    }

    /** "थोड़ी और", "और कम", "बंद कर दो", "इसे दस मिनट का कर दो" after a previous action. */
    private fun followUp(cl: Clause, rec: Recognition, raw: String): EngineResult? {
        val last = lastAction ?: return null
        val onlyAdjust = cl.concepts.all { s -> s.any { it in ADJUST_WORDS } }
        if (onlyAdjust && cl.hasAny(Concept.MORE, Concept.LITTLE, Concept.INCREASE, Concept.DECREASE, Concept.LESS) && last.intent in ADJUSTABLE) {
            val up = when {
                cl.has(Concept.DECREASE) || cl.has(Concept.LESS) -> false
                cl.has(Concept.INCREASE) -> true
                else -> null
            }
            val intent = when (last.intent) {
                VOLUME_UP, VOLUME_DOWN, VOLUME_SET, VOLUME_MAX -> when (up) { true -> VOLUME_UP; false -> VOLUME_DOWN; null -> if (last.intent == VOLUME_DOWN) VOLUME_DOWN else VOLUME_UP }
                BRIGHTNESS_UP, BRIGHTNESS_DOWN, BRIGHTNESS_SET -> when (up) { true -> BRIGHTNESS_UP; false -> BRIGHTNESS_DOWN; null -> if (last.intent == BRIGHTNESS_DOWN) BRIGHTNESS_DOWN else BRIGHTNESS_UP }
                FLASHLIGHT_BRIGHTER, FLASHLIGHT_DIMMER -> when (up) { true -> FLASHLIGHT_BRIGHTER; false -> FLASHLIGHT_DIMMER; null -> last.intent }
                else -> return null
            }
            val e = last.entities.copy(step = if (cl.has(Concept.LITTLE)) Step.LITTLE else Step.NORMAL, percent = null)
            return EngineResult(listOf(Action.Execute(newCommand(intent, e, raw))))
        }
        if (rec.intent == STOP_CANCEL && rec.best.entities.label == "bare_off") {
            val opposite = when (last.intent) {
                FLASHLIGHT_ON, FLASHLIGHT_BRIGHTER, FLASHLIGHT_DIMMER -> FLASHLIGHT_OFF
                START_TIMER, RESUME_TIMER, MODIFY_TIMER -> CANCEL_TIMER
                PLAY_MUSIC, MEDIA_RESUME, MEDIA_NEXT, MEDIA_PREVIOUS -> MEDIA_PAUSE
                START_STOPWATCH -> STOP_STOPWATCH
                ROTATION_ON -> ROTATION_OFF
                AUTO_BRIGHTNESS_ON -> AUTO_BRIGHTNESS_OFF
                VOLUME_UP, VOLUME_DOWN, VOLUME_SET, VOLUME_MAX, VOLUME_UNMUTE -> VOLUME_MUTE
                else -> null
            } ?: return null
            return EngineResult(listOf(Action.Execute(newCommand(opposite, last.entities.copy(duration = null), raw))))
        }
        // "इसे दस मिनट का कर दो" / "पचास प्रतिशत कर दो" — only when no other object is named
        val referential = cl.hasAnyWord("इसे", "उसे", "इसको", "उसको", "ise", "use") || cl.concepts.all { s -> s.isEmpty() || s.any { it in ADJUST_WORDS || it == Concept.PERCENT || it == Concept.TIME } }
        if (referential && !rec.recognized || (referential && rec.score < 0.85)) {
            val dur = timeParser.parseDuration(cl.tokens)?.first
            if (dur != null && last.intent in setOf(START_TIMER, MODIFY_TIMER, RESUME_TIMER))
                return EngineResult(listOf(Action.Execute(newCommand(MODIFY_TIMER, Entities(duration = dur, label = "set"), raw))))
            val lvl = Extract.level(cl)
            if (lvl != null && last.intent in setOf(VOLUME_UP, VOLUME_DOWN, VOLUME_SET, VOLUME_MAX))
                return EngineResult(listOf(Action.Execute(newCommand(VOLUME_SET, last.entities.copy(percent = lvl), raw))))
            if (lvl != null && last.intent in setOf(BRIGHTNESS_UP, BRIGHTNESS_DOWN, BRIGHTNESS_SET))
                return EngineResult(listOf(Action.Execute(newCommand(BRIGHTNESS_SET, last.entities.copy(percent = lvl), raw))))
        }
        if (cl.hasAny(Concept.REPEAT) && cl.size <= 3 && last.intent.risk == Risk.LOW && !last.intent.readOnly && last.intent in ADJUSTABLE) {
            return EngineResult(listOf(Action.Execute(newCommand(last.intent, last.entities, raw))))
        }
        return null
    }

    private fun ordinal(cl: Clause): Int? {
        val w = cl.tokens
        val map = mapOf(
            "पहला" to 1, "पहली" to 1, "पहले" to 1, "first" to 1, "pehla" to 1, "एक" to 1, "1" to 1, "ek" to 1,
            "दूसरा" to 2, "दूसरी" to 2, "दूसरे" to 2, "second" to 2, "dusra" to 2, "doosra" to 2, "2" to 2, "दो" to 2,
            "तीसरा" to 3, "तीसरी" to 3, "तीसरे" to 3, "third" to 3, "3" to 3, "तीन" to 3,
            "चौथा" to 4, "चौथी" to 4, "चौथे" to 4, "4" to 4, "चार" to 4,
            "पांचवां" to 5, "पांचवीं" to 5, "5" to 5, "पांच" to 5,
            "आखिरी" to -1, "last" to -1, "अंतिम" to -1,
        ).mapKeys { TextNormalizer.key(it.key) }
        if (cl.size > 5) return null
        val choices = w.mapNotNull { map[it] }.distinct()
        // दो is also an imperative verb. Require a number or an explicit ordinal in longer replies.
        if (w.size > 1 && TextNormalizer.key("दो") in w) return null
        return choices.singleOrNull()
    }

    /**
     * Half-heard requests: the recogniser often catches only the key word ("यूट्यूब को", "फोटो", "जला दो").
     * When nothing else matched, drop the glue words and try again; then fall back to the one harmless
     * thing a bare word can mean. Never guesses calls, messages, deletions or anything needing confirmation.
     */
    private fun salvage(cl: Clause, raw: String): EngineResult? {
        val keep = cl.tokens.indices.filter { i -> cl.concepts[i].isEmpty() || cl.concepts[i].any { it !in GLUE } }
        if (keep.isEmpty() || keep.size > 2) return null
        if (keep.size < cl.size) {
            val r = recognizer.recognize(Clause.parse(keep.joinToString(" ") { cl.tokens[it] }))
            if (r.recognized && !r.negated && r.intent.risk == Risk.LOW) { queue.clear(); queue.add(r); return drainQueue(listOf(r)) }
        }
        if (keep.any { cl.concepts[it].isEmpty() }) return null
        val cs = keep.flatMap { cl.concepts[it] }.toSet()
        fun only(vararg main: Concept) = cs.any { it in main } && cs.all { it in main || it in SOFT_VERBS }
        val guess = when {
            only(Concept.TIME) -> Candidate(CURRENT_TIME, 0.75)
            only(Concept.PHOTO) -> Candidate(OPEN_GALLERY, 0.75)
            only(Concept.SONG, Concept.MUSIC) -> Candidate(MEDIA_RESUME, 0.75, Entities(label = "play_any"))
            only(Concept.MESSAGE, Concept.SMS) -> Candidate(OPEN_APP, 0.75, Entities(appQuery = "messages"))
            only(Concept.PHONE, Concept.DIALER, Concept.CALL) -> Candidate(OPEN_DIALER, 0.75)
            only(Concept.BURN_LIGHT) -> Candidate(FLASHLIGHT_ON, 0.75)
            only(Concept.OPEN) -> return say("क्या खोलूँ? ऐप का नाम बताइए।", SayKind.CLARIFY)
            only(Concept.PLAY) -> return say("क्या चलाऊँ? नाम बताइए।", SayKind.CLARIFY)
            else -> return null
        }
        return decide(guess, null, raw)
    }

    private fun say(text: String, kind: SayKind) = EngineResult(listOf(Action.Say(text, kind)))

    companion object {
        private val OPEN_YOUTUBE_THEN = Regex(
            """(?:यूट्यूब|यूटुब|youtube) (?:खोलो|खोल दो|खोलकर|खोल के|kholo|khol do|kholke|open karo) (?:और |फिर |aur |phir |and )?(.+)""",
            RegexOption.IGNORE_CASE)
        private val PLAY_PROMPTS = setOf("चला दो", "चला दे", "बजा दो", "लगा दो", "chla do", "chala do", "lga do", "laga do",
            "यूट्यूब पर गाना चलाओ", "यूट्यूब पर वीडियो चलाओ", "youtube pe gana chala do", "youtube pe gana chla do")
        const val MAX_INPUT = 500
        const val DUPLICATE_WINDOW_MS = 2500L
        const val PENDING_TTL_MS = 90_000L
        const val FOLLOW_UP_TTL_MS = 120_000L
        private val GLUE = setOf(Concept.KO, Concept.PAR, Concept.MEIN, Concept.SE, Concept.GEN, Concept.ALSO, Concept.PLEASE,
            Concept.FILLER, Concept.IS_ARE, Concept.MY)
        private val SOFT_VERBS = setOf(Concept.DO, Concept.GIVE_AUX, Concept.WANT, Concept.NEED, Concept.TELL, Concept.SHOW)
        val SCHEDULING = setOf(SET_ALARM, CREATE_REMINDER, CREATE_EVENT)
        val ADJUSTABLE = setOf(VOLUME_UP, VOLUME_DOWN, VOLUME_SET, VOLUME_MAX, BRIGHTNESS_UP, BRIGHTNESS_DOWN, BRIGHTNESS_SET,
            FLASHLIGHT_BRIGHTER, FLASHLIGHT_DIMMER)
        private val ADJUST_WORDS = setOf(Concept.MORE, Concept.LITTLE, Concept.INCREASE, Concept.DECREASE, Concept.LESS, Concept.DO,
            Concept.GIVE_AUX, Concept.PLEASE, Concept.FILLER, Concept.AND, Concept.FULL, Concept.SET)
    }

}

/** The assistant's own name at the start of a sentence ("अरे बिल्लू, …"). */
private val WAKE_PREFIX = Regex("^\\s*(अरे|अरी|ओ|हे|hey|arre|are|o)?\\s*(बिल्लू|बिल्लु|बिलू|बिल्लो|billu|bilu|billo)\\s*(जी|ji)?[\\s,।!.?]*", RegexOption.IGNORE_CASE)

/** "कम" (less) is routinely heard as "काम" (work) after a level word: "आवाज़ काम करो" means "आवाज़ कम करो". */
private val LEVEL_KAAM = Regex("(आवा(?:ज\u093C?|\u095B)|वॉल्यूम|वाल्यूम|साउंड|ब्राइटनेस|रोशनी|चमक)((?:\\s+(?:और|बहुत|थोड\\S*))?)\\s+काम" +
    "(?=\\s+(?:करो|करें|करिए|करिये|कीजिए|करना|करदो|कर\\s+(?:दो|दे|दीजिए|देना))(?:\\s|$)|\\s*$)")
