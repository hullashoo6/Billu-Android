package app.sahayak.engine.matching

data class NameCandidate<T>(val item: T, val label: String, val score: Double)

/**
 * Ranks labels (contact names, app labels) against a spoken query across Devanagari and
 * Latin script. Scores are heuristic match strengths in [0, 1], not probabilities.
 */
class NameMatcher<T>(private val entries: List<Pair<String, T>>) {
    private data class Prepared<T>(val label: String, val item: T, val loose: String, val skel: String,
                                   val firstLoose: String, val firstSkel: String)

    private val prepared = entries.map { (label, item) ->
        val loose = Phonetic.loose(label)
        val skel = Phonetic.skeleton(label)
        Prepared(label, item, loose, skel, loose.substringBefore(' '), skel.substringBefore(' '))
    }

    fun rank(query: String, limit: Int = 5, minScore: Double = 0.55): List<NameCandidate<T>> {
        val q = Phonetic.loose(query)
        if (q.isBlank()) return emptyList()
        val qs = Phonetic.skeleton(query)
        val qCompact = q.replace(" ", "")
        return prepared.asSequence().map { p ->
            val compact = p.loose.replace(" ", "")
            val score = when {
                p.loose == q || compact == qCompact -> 1.0
                p.firstLoose == q -> 0.92
                p.skel == qs && qs.length >= 2 -> 0.88
                p.firstSkel == qs && qs.length >= 2 -> 0.84
                compact.startsWith(qCompact) && qCompact.length >= 3 -> 0.78
                p.loose.split(' ').any { it == q } -> 0.8
                else -> {
                    val sim = maxOf(Phonetic.similarity(q, p.loose), Phonetic.similarity(qCompact, compact),
                        Phonetic.similarity(q, p.firstLoose))
                    val skelSim = Phonetic.similarity(qs, p.skel)
                    (0.55 * sim + 0.35 * skelSim).coerceAtMost(0.79)
                }
            }
            NameCandidate(p.item, p.label, score)
        }.filter { it.score >= minScore }.sortedByDescending { it.score }.take(limit).toList()
    }

    companion object {
        /** True when the best candidate is clearly ahead of the second. */
        fun <T> isDecisive(c: List<NameCandidate<T>>, threshold: Double = 0.8, gap: Double = 0.08): Boolean =
            c.isNotEmpty() && c[0].score >= threshold && (c.size == 1 || c[0].score - c[1].score >= gap)
    }
}
