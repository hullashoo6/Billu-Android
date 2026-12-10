package app.sahayak.engine

import app.sahayak.engine.intent.Clause
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

/**
 * Developer probe (not an assertion test): prints how the engine interprets each line of
 * probe.txt. Run with: gradlew :engine:test --tests app.sahayak.engine.ProbeTest
 */
class ProbeTest {
    @Test
    fun probe() {
        val f = javaClass.getResource("/probe.txt") ?: return
        val now = LocalDateTime.of(2026, 12, 10, 10, 0)
        val out = StringBuilder()
        for (line in File(f.toURI()).readLines(Charsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) continue
            val engine = AssistantEngine({ now }, { 0L })
            val r = engine.recognize(line)
            val res = engine.process(line)
            val acts = res.actions.joinToString(" | ") { a ->
                when (a) {
                    is Action.Execute -> "EXEC ${a.command.intent.id} ${summ(a.command)}"
                    is Action.Say -> "${a.kind}: ${a.text.take(70)}"
                }
            }
            out.append(line).append("\n   → ").append(r.intent.id).append(" ").append("%.2f".format(r.score))
                .append(if (r.negated) " NEG" else "").append(" clause=[").append(Clause.parse(line)).append("]\n   ⇒ ").append(acts).append("\n")
        }
        val dir = File(System.getProperty("corpus.report.dir") ?: "build/reports/corpus").apply { mkdirs() }
        File(dir, "probe.txt").writeText(out.toString(), Charsets.UTF_8)
    }

    private fun summ(c: Command): String {
        val e = c.entities
        val parts = listOfNotNull(
            e.contactQuery?.let { "who=$it" }, e.relation?.let { "rel=$it" }, e.phoneNumber?.let { "num=$it" },
            e.appQuery?.let { "app=$it" }, e.text?.let { "text=$it" }, e.percent?.let { "pct=$it" },
            e.step?.let { "step=$it" }, e.stream?.let { "stream=$it" }, e.time?.dateTime?.let { "at=$it" },
            e.time?.recurrence?.let { "rec=$it" }, e.duration?.let { "dur=$it" }, e.label?.let { "label=$it" },
            e.query?.let { "q=$it" }, e.place?.let { "place=$it" }, e.settingsPage?.let { "page=$it" },
            e.connectivity?.let { "conn=$it/${e.desiredState}" }, e.calc?.let { "calc=${it.display}" },
            e.conversion?.let { "conv=${it.display}" }, e.items?.let { "items=$it" }, e.website?.let { "url=$it" },
            e.shopSite?.let { "shop=$it" }, e.savedPlace?.let { "saved=$it" },
        )
        return parts.joinToString(" ")
    }
}
