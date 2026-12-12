package app.sahayak.engine.intent

import app.sahayak.engine.text.Concept
import app.sahayak.engine.time.HindiTimeParser

data class Recognition(
    val clause: Clause,
    val best: Candidate,
    val alternatives: List<Candidate>,
    /** The user asked us NOT to do this ("मत", "नहीं"). */
    val negated: Boolean,
    /** Two different intents scored almost equally. */
    val ambiguous: Boolean,
) {
    val intent: IntentType get() = best.intent
    val score: Double get() = best.score
    val recognized: Boolean get() = best.intent != IntentType.UNKNOWN && best.score >= IntentRecognizer.LOW
}

/**
 * Deterministic intent recognition: every matcher family scores the clause; the best
 * candidate wins. Scores are heuristic evidence strengths, not calibrated probabilities.
 */
class IntentRecognizer(timeParser: HindiTimeParser) {
    private val ctx = MatchContext(timeParser)

    fun recognize(cl: Clause): Recognition {
        if (cl.isEmpty()) return Recognition(cl, Candidate(IntentType.UNKNOWN, 0.0), emptyList(), false, false)
        val all = AllMatchers.list.flatMap { m -> runCatching { m.match(cl, ctx) }.getOrElse { emptyList() } }
            .map { adjust(cl, it) }
        if (all.none { it.intent.risk == Risk.PROHIBITED || it.intent == IntentType.STOP_CANCEL }) {
            Everyday.match(cl)?.let { return Recognition(cl, it, emptyList(), isNegated(cl, it), false) }
        }
        val byIntent = all.groupBy { it.intent }.map { (_, v) -> v.maxBy { it.score } }.sortedByDescending { it.score }
        val best = byIntent.firstOrNull() ?: Candidate(IntentType.UNKNOWN, 0.0)
        if ((best.score < LOW || best.intent == IntentType.MEDIA_RESUME) && all.none { it.intent.risk == Risk.PROHIBITED || it.intent == IntentType.STOP_CANCEL }) {
            Everyday.requestedVideo(cl, allowBare = true)?.let { return Recognition(cl, it, emptyList(), isNegated(cl, it), false) }
        }
        val second = byIntent.getOrNull(1)
        val ambiguous = second != null && best.score < 0.9 && best.score - second.score < 0.04 &&
            best.intent.category != second.intent.category
        return Recognition(cl, best, byIntent.drop(1), isNegated(cl, best), ambiguous)
    }

    private fun adjust(cl: Clause, c: Candidate): Candidate {
        var s = c.score
        // Dictated content belongs to message/note style intents.
        if (cl.payload != null && c.intent !in PAYLOAD_INTENTS) s -= 0.15
        return if (s == c.score) c else c.copy(score = s.coerceIn(0.0, 1.0))
    }

    /**
     * Negation applies to the command itself, never to dictated payload (already removed).
     * A sentence-final "ना" is a softener ("खोलो ना"), not a negation. Read-only queries are
     * answered regardless ("चार्ज नहीं हो रहा क्या?").
     */
    private fun isNegated(cl: Clause, best: Candidate): Boolean {
        if (best.intent == IntentType.STOP_CANCEL) return false
        for (i in cl.tokens.indices) {
            if (Concept.NEGATION !in cl.concepts[i]) continue
            val t = cl.tokens[i]
            if ((t == "ना" || t == "na") && (i == cl.size - 1 || cl.concepts.drop(i + 1).all { s -> s.any { it in SOFT_TAIL } })) continue
            if ((t == "न" || t == "na") && i > 0 && cl.tokens[i - 1] in setOf("परेशान", "pareshan")) continue // "परेशान न करें"
            if (i > 0 && cl.tokens[i - 1] in setOf("या", "ya", "or")) continue // "चल रहा है या नहीं"
            return !best.intent.readOnly || best.intent == IntentType.UNKNOWN
        }
        if (cl.has(Concept.WANT) && cl.hasAnyWord("नहीं चाहिए", "nahi chahiye")) return true
        return false
    }

    companion object {
        const val HIGH = 0.72
        const val LOW = 0.5
        private val SOFT_TAIL = setOf(Concept.PLEASE, Concept.FILLER, Concept.IS_ARE)
        val REQUEST = setOf(Concept.DO, Concept.GIVE_AUX, Concept.WANT, Concept.NEED, Concept.PLAY, Concept.TELL)
        val PAYLOAD_INTENTS = setOf(
            IntentType.SEND_SMS, IntentType.SEND_WHATSAPP, IntentType.SEND_EMAIL, IntentType.SHARE_TEXT, IntentType.CREATE_NOTE,
            IntentType.CREATE_REMINDER, IntentType.CREATE_EVENT, IntentType.ADD_CONTACT, IntentType.ADD_TO_LIST,
            IntentType.SET_ALARM, IntentType.SEARCH_NOTES, IntentType.DELETE_NOTE,
        )
    }
}

/**
 * Splits a compound instruction into ordered clauses. Clause punctuation always splits;
 * "और"/"फिर"/"उसके बाद" split only when BOTH sides are independently recognisable
 * commands, so "दूध और ब्रेड लेते आना" or "किशोर और लता के गाने" stay whole.
 * Dictated payload after "कि" is never split.
 */
class CommandSplitter(private val recognizer: IntentRecognizer) {
    fun split(full: Clause): List<Clause> = splitOnConjunction(full, depth = 0)

    private fun isCommandLike(r: Recognition): Boolean {
        val cl = r.clause
        val verbish = cl.concepts.any { s -> s.any { it in Extract.VERBS || it in IntentRecognizer.REQUEST } } || cl.isQuestion
        return r.recognized && r.score >= 0.75 && r.intent != IntentType.STOP_CANCEL && (verbish || r.intent.readOnly && cl.size > 2)
    }

    private fun splitOnConjunction(cl: Clause, depth: Int): List<Clause> {
        if (depth > 4 || cl.size < 3) return listOf(cl)
        for (k in 1 until cl.size) {
            // punctuation after token k-1 ("आवाज़ कम मत करना, बस व्हाट्सऐप खोलो")
            val wi = cl.tokenWord[k - 1]
            if (cl.words[wi].endsClause && cl.tokenWord[k] != wi) {
                val left = cl.sub(0, k, payload = null)
                val right = cl.sub(k, cl.size)
                val l = recognizer.recognize(left)
                val r = recognizer.recognize(right)
                if ((isCommandLike(l) || l.negated) && isCommandLike(r)) return listOf(left) + splitOnConjunction(right, depth + 1)
            }
            if (k >= cl.size - 1) continue
            val cs = cl.concepts[k]
            if (Concept.AND !in cs && Concept.THEN !in cs) continue
            // "थोड़ी और", "और ज़्यादा" (more) are not conjunctions
            if (cl.tokenHas(k - 1, Concept.LITTLE) || cl.tokenHas(k + 1, Concept.INCREASE, Concept.DECREASE, Concept.LITTLE)) continue
            var rs = k + 1
            while (rs < cl.size && (Concept.THEN in cl.concepts[rs] || Concept.AND in cl.concepts[rs])) rs++
            if (rs >= cl.size) continue
            val left = cl.sub(0, k, payload = null)
            val right = cl.sub(rs, cl.size)
            val l = recognizer.recognize(left)
            val r = recognizer.recognize(right)
            if (isCommandLike(l) && isCommandLike(r)) {
                return listOf(left) + splitOnConjunction(right, depth + 1)
            }
        }
        return listOf(cl)
    }
}
