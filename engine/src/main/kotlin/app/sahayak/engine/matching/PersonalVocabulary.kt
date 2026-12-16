package app.sahayak.engine.matching

import java.text.Normalizer
import java.util.Locale

/** One instance per authenticated local session. No persistence or action capability.
 * Pass an extracted name slot only. Discard on lock, profile change or directory change.
 */
class PersonalVocabulary(private val profile: String, entries: List<Entry>) {
    enum class Kind { CONTACT, APP }
    class Entry(val id: String, val kind: Kind, val label: String, val variants: List<String> = emptyList())
    enum class Step { BLOCKED, UNKNOWN, CLARIFY, CONFIRM }
    class Result(val step: Step, val ids: List<String> = emptyList())
    private val book = entries.map { Entry(it.id, it.kind, it.label, it.variants.toList()) }
    private val learned = mutableMapOf<Pair<Kind,String>,String>()
    private var active = true
    private fun key(s: String) = Normalizer.normalize(s.trim(), Normalizer.Form.NFKC).lowercase(Locale.ROOT)
    init {
        require(profile.isNotBlank() && book.map { it.id }.distinct().size == book.size)
        require(book.all { it.id.isNotBlank() && it.label.isNotBlank() })
    }
    fun close() { active = false; learned.clear() }
    fun resolve(owner: String, kind: Kind, slot: String): Result {
        if (!active || owner != profile) return Result(Step.BLOCKED)
        val q = key(slot)
        if (q.isEmpty()) return Result(Step.UNKNOWN)
        val labels = book.filter { it.kind == kind }.flatMap { e ->
            (e.variants + e.label).filter { it.isNotBlank() }.map { it to e.id }
        }
        val exact = labels.filter { key(it.first) == q }.map { it.second }
        val prior = listOfNotNull(learned[kind to q])
        val ranked = NameMatcher(labels).rank(q, labels.size, 0.75).distinctBy { it.item }
        val near = ranked.filter { it.score >= (ranked.firstOrNull()?.score ?: 1.0) - 0.09 }.map { it.item }
        val ids = (prior + exact + near).distinct()
        return when {
            ids.isEmpty() -> Result(Step.UNKNOWN)
            ids.size == 1 && (prior.isNotEmpty() || exact.isNotEmpty()) -> Result(Step.CONFIRM, ids)
            else -> Result(Step.CLARIFY, ids)
        }
    }
    fun remember(owner: String, kind: Kind, alias: String, id: String, confirmed: Boolean): Boolean {
        if (!active || profile != owner || !confirmed || alias.isBlank()) return false
        if (book.none { it.id == id && it.kind == kind }) return false
        learned[kind to key(alias)] = id
        return true
    }
}
