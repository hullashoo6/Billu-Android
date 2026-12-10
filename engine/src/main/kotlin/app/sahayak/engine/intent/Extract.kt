package app.sahayak.engine.intent

import app.sahayak.engine.number.HindiNumbers
import app.sahayak.engine.text.Concept
import app.sahayak.engine.text.Concept.*
import app.sahayak.engine.text.Lexicon

/** Shared slot-extraction helpers used by the intent matchers. */
object Extract {
    /** Function words that never form part of a name or a search query edge. */
    val FUNCTION = setOf(KO, PAR, MEIN, SE, GEN, PLEASE, FILLER, MY, DO, GIVE_AUX, IS_ARE, NOW, WANT, NEED,
        QUESTION, ALSO, AND, THEN, OK)

    /** Command verbs that end a Hindi imperative. */
    val VERBS = setOf(OPEN, ON, OFF, SET, PUT, CONNECT, WRITE, SEND, SHOW, TELL, SEARCH, PLAY, PAUSE, CREATE,
        SAVE, ADD, DELETE, START, BURN_LIGHT, CAPTURE, SHARE, GO, READ, CHANGE, REMIND, WAKE, INSTALL,
        UNINSTALL, LISTEN, SPEAK, CANCEL, STOP_VERB, CHECK, RECORD, SELECT, TALK, INCREASE, DECREASE, EDIT)

    private fun isFn(c: Set<Concept>) = c.any { it in FUNCTION }
    private fun isVerb(c: Set<Concept>) = c.any { it in VERBS }

    /** Index where the trailing verb phrase ("ढूंढ दो", "खोलो ना", "चला दीजिए") begins. */
    fun trailingVerbStart(cl: Clause, end: Int = cl.size): Int {
        var i = end
        var sawVerb = false
        while (i > 0) {
            val c = cl.concepts[i - 1]
            if (isVerb(c)) { sawVerb = true; i--; continue }
            if (isFn(c) && !c.contains(Concept.RELATION)) { i--; continue }
            break
        }
        return if (sawVerb || i < end) i else end
    }

    /** Strips leading/trailing function words; returns the trimmed range. */
    fun trim(cl: Clause, from: Int, to: Int): IntRange {
        var a = from; var b = to
        while (a < b && isFn(cl.concepts[a]) && RELATION !in cl.concepts[a]) a++
        while (b > a && isFn(cl.concepts[b - 1]) && RELATION !in cl.concepts[b - 1]) b--
        return a until b
    }

    /**
     * Person named before a postposition: "राहुल को", "माँ से", "पापा का". [post] is the token
     * index of the postposition. Words with an object meaning (फोन, मैसेज …) are excluded.
     */
    fun personBefore(cl: Clause, post: Int, stopConcepts: Set<Concept> = PERSON_STOP): Person? {
        if (post <= 0) return null
        var start = post
        while (start > 0) {
            val c = cl.concepts[start - 1]
            if (c.any { it in stopConcepts } && RELATION !in c) break
            if (c.contains(KO) || c.contains(SE) || c.contains(PAR) || cl.words[cl.tokenWord[start - 1]].endsClause) break
            start--
        }
        var r = trim(cl, start, post)
        if (r.isEmpty()) return null
        // keep honorifics that belong to the name: "सुरेश जी", "शर्मा साहब", "rahul ji"
        if (r.last + 1 < post && cl.tokens[r.last + 1] in HONORIFICS) r = r.first..(r.last + 1)
        val toks = cl.tokens.subList(r.first, r.last + 1)
        // A relation word, possibly with "मेरी"/"मेरे": resolved later through the user's aliases.
        val rel = toks.firstNotNullOfOrNull { Lexicon.relationOf(it) }
        val name = cl.originalSpan(r.first, r.last + 1)
        if (name.isBlank()) return null
        return Person(name = name, relation = if (toks.size <= 2 && rel != null) rel else null, range = r)
    }

    data class Person(val name: String, val relation: String?, val range: IntRange)
    val HONORIFICS = setOf("जी", "ji", "साहब", "sahab", "जी")

    private val PERSON_STOP = setOf(PHONE, CALL, MESSAGE, SMS, EMAIL, NUMBER, CONTACT, VOLUME, BRIGHTNESS,
        ALARM, TIMER, REMINDER, NOTE, LIST, WRITE, SEND, CONNECT, PUT, TALK, OPEN, SHOW, TELL, SEARCH, TIME, DAY,
        THEN, AND, NEGATION, CHAT, VIDEO_CALL, KI_THAT, LISTEN, GREET_WORD, OK)

    /** Numeric level 0–100 for volume/brightness ("50 प्रतिशत", "आधी", "पूरी"). */
    fun level(cl: Clause): Double? {
        if (cl.has(HALF_WORD) && !cl.has(PERCENT)) return 50.0
        val spans = HindiNumbers.findAll(cl.tokens)
        for (s in spans) {
            val next = cl.tokens.getOrNull(s.endExclusive)
            if (next != null && PERCENT in cl.concepts[s.endExclusive]) return s.value.coerceIn(0.0, 100.0)
        }
        // bare number with a set verb: "वॉल्यूम 50 कर दो", "आवाज़ 7 पर रखो" (≤ 15 treated as a step index by the app)
        val bare = spans.singleOrNull()
        if (bare != null && bare.digits == null && bare.value in 0.0..100.0) {
            val unitAfter = cl.tokens.getOrNull(bare.endExclusive)
            if (unitAfter == null || cl.concepts[bare.endExclusive].any { it in setOf(DO, SET, PAR, GIVE_AUX, PUT, IS_ARE, KO) }) return bare.value
        }
        if (cl.has(HALF_WORD)) return 50.0
        return null
    }

    fun step(cl: Clause): Step = when {
        cl.has(FULL) -> Step.FULL
        cl.has(LITTLE) -> Step.LITTLE
        cl.hasAnyWord("बहुत", "ज्यादा", "काफी", "bahut", "very") -> Step.LARGE
        else -> Step.NORMAL
    }

    /** Original text of tokens not consumed by time words or the listed concepts. */
    fun residual(cl: Clause, consumed: Set<Int>, drop: Set<Concept>): String {
        val keep = cl.tokens.indices.filter { i -> i !in consumed && cl.concepts[i].none { it in drop } }
        if (keep.isEmpty()) return ""
        // Rebuild from original words, keeping a word if any of its tokens is kept.
        val wordsKept = keep.map { cl.tokenWord[it] }.toSortedSet()
        return wordsKept.joinToString(" ") { cl.words[it].original.trimEnd(',', '।', '.', '?', '!') }.trim()
    }

    /** Removes dangling postpositions at the end/start of an extracted phrase ("दवाई लेने की" → "दवाई लेने"). */
    fun cleanPhrase(s: String): String {
        val drop = setOf("की", "का", "के", "को", "से", "में", "पर", "मुझे", "मेरे", "मेरी", "मेरा", "ki", "ka", "ke", "ko", "mujhe",
            "लिए", "वाला", "वाली", "वाले", "बारे", "ये", "यह", "वो", "एक", "ek", "ek", "जरा", "ज़रा", "please", "प्लीज")
        var words = s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        while (words.isNotEmpty() && words.last().trim(',', '।') in drop) words = words.dropLast(1)
        while (words.isNotEmpty() && words.first() in drop) words = words.drop(1)
        return words.joinToString(" ")
    }
}
