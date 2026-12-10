package app.sahayak.engine.intent

import app.sahayak.engine.text.Concept
import app.sahayak.engine.text.Lexicon
import app.sahayak.engine.text.TextNormalizer

/**
 * A word as typed/recognised, with its normalised tokens. Keeping the original lets us
 * return dictated message text exactly as the user said it.
 */
data class RawWord(val original: String, val tokens: List<String>, val endsClause: Boolean)

/**
 * One command clause: normalised [tokens] with [concepts], plus the original words so that
 * payload text can be reproduced verbatim.
 */
class Clause(
    val words: List<RawWord>,
    /** Dictated content after "कि"/"that" (message body, note text), verbatim. */
    val payload: String?,
    val isQuestion: Boolean,
) {
    val tokens: List<String>
    /** tokenWord[i] = index in [words] of token i. */
    val tokenWord: IntArray
    val concepts: List<Set<Concept>>

    init {
        val t = ArrayList<String>()
        val tw = ArrayList<Int>()
        words.forEachIndexed { wi, w -> w.tokens.forEach { t.add(it); tw.add(wi) } }
        tokens = t
        tokenWord = tw.toIntArray()
        concepts = Lexicon.annotate(tokens)
    }

    val text: String get() = tokens.joinToString(" ")
    val originalText: String get() = words.joinToString(" ") { it.original }
    val size: Int get() = tokens.size
    fun isEmpty() = tokens.isEmpty()

    fun has(c: Concept): Boolean = concepts.any { c in it }
    fun hasAny(vararg cs: Concept): Boolean = concepts.any { set -> cs.any { it in set } }
    fun hasAll(vararg cs: Concept): Boolean = cs.all { has(it) }
    fun count(c: Concept): Int = concepts.count { c in it }
    fun idx(c: Concept): Int = concepts.indexOfFirst { c in it }
    fun lastIdx(c: Concept): Int = concepts.indexOfLast { c in it }
    fun at(i: Int, c: Concept): Boolean = i in concepts.indices && c in concepts[i]
    fun tokenHas(i: Int, vararg cs: Concept) = i in concepts.indices && cs.any { it in concepts[i] }
    fun has(word: String): Boolean {
        val k = TextNormalizer.key(word)
        return if (k.contains(' ')) " ${tokens.joinToString(" ")} ".contains(" $k ") else tokens.contains(k)
    }
    /** An imperative verb form ("करो", "बढ़ाओ", "खोलिए", "कर दो") is present. */
    fun hasImperative(): Boolean = tokens.indices.any { i ->
        val t = tokens[i]
        val c = concepts[i]
        (c.any { it in IMPERATIVE_CARRIERS }) && (t.endsWith("ो") || t.endsWith("ओ") || t.endsWith("इए") || t.endsWith("िए") || t.endsWith("िये") || t.endsWith("ें") || t.endsWith("ए") ||
            t.endsWith("o") || t == "दो" || t == "दें" || t == "दीजिए" || t == "do" || t == "de")
    }
    fun hasAnyWord(vararg words: String): Boolean = words.any { has(it) }

    /** Verbatim original text of tokens [from, toExclusive), at word granularity. */
    fun originalSpan(from: Int, toExclusive: Int): String {
        if (from >= toExclusive || from >= tokens.size) return ""
        val w0 = tokenWord[from]
        val w1 = tokenWord[(toExclusive - 1).coerceAtMost(tokens.size - 1)]
        return words.subList(w0, w1 + 1).joinToString(" ") { it.original }.trim()
    }

    /** Sub-clause of tokens [from, toExclusive) at word boundaries. */
    fun sub(from: Int, toExclusive: Int, payload: String? = this.payload): Clause {
        if (from >= toExclusive) return Clause(emptyList(), payload, isQuestion)
        val w0 = tokenWord[from]
        val w1 = tokenWord[toExclusive - 1]
        return Clause(words.subList(w0, w1 + 1), payload, isQuestion)
    }

    override fun toString(): String = if (payload != null) "$text ⟨$payload⟩" else text

    companion object {
        private val clauseEnd = Regex("[,;।॥!?]+$")
        private val IMPERATIVE_CARRIERS = setOf(Concept.DO, Concept.GIVE_AUX, Concept.INCREASE, Concept.DECREASE, Concept.OPEN,
            Concept.SET, Concept.PUT, Concept.ON, Concept.OFF, Concept.SHOW, Concept.PLAY, Concept.SEARCH, Concept.BURN_LIGHT)
        private val payloadMarkers = setOf("कि", "की", "ki", "kee", "that")
        private val kiVerbs = setOf(Concept.WRITE, Concept.SEND, Concept.TELL, Concept.SPEAK, Concept.REMIND, Concept.CREATE, Concept.SAVE)

        /** Builds the whole utterance as one clause, separating any dictated payload. */
        fun parse(raw: String): Clause {
            val isQuestion = raw.contains('?') || raw.contains('？')
            val rawWords = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            val words = rawWords.map { w ->
                val ends = clauseEnd.containsMatchIn(w)
                val toks = TextNormalizer.tokens(TextNormalizer.key(w))
                RawWord(w, toks, ends)
            }.filter { it.tokens.isNotEmpty() }
            // Locate the payload marker: Devanagari "कि" always; "की"/"ki"/"that" only after a speech verb.
            var marker = -1
            for (i in words.indices) {
                val k = words[i].tokens.singleOrNull() ?: continue
                if (k !in payloadMarkers || i == 0 || i == words.size - 1) continue
                if (k == "कि") { marker = i; break }
                // "की"/"ki" is usually the genitive ("बनाने की विधि"); accept it as "that" only right
                // after an imperative speech verb ("लिखो की", "लिख दो की", "बोलो की").
                val prevWord = words[i - 1].tokens.lastOrNull() ?: continue
                if (prevWord.endsWith("ने") || prevWord.endsWith("ne")) continue
                val prevConcepts = words[i - 1].tokens.flatMap { Lexicon.conceptsOfWord(it) }.toSet() +
                    (if (i >= 2 && words[i - 1].tokens.any { Concept.GIVE_AUX in Lexicon.conceptsOfWord(it) })
                        words[i - 2].tokens.flatMap { Lexicon.conceptsOfWord(it) } else emptyList())
                if (prevConcepts.any { it in kiVerbs }) { marker = i; break }
            }
            return if (marker > 0) {
                val payload = rawWords.let { _ -> words.subList(marker + 1, words.size).joinToString(" ") { it.original } }
                    .trim().trimEnd('।', '.', '|').trim()
                Clause(words.subList(0, marker), payload.ifEmpty { null }, isQuestion)
            } else Clause(words, null, isQuestion)
        }
    }
}
