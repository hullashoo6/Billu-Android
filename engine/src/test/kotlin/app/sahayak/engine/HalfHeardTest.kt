package app.sahayak.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/** Half-heard requests: only the key word reached us. The harmless meaning is done; nothing risky is guessed. */
class HalfHeardTest {
    private fun run(text: String): String {
        val e = AssistantEngine({ LocalDateTime.of(2026, 12, 10, 10, 0) }, { 0L })
        return e.process(text).actions.joinToString("|") { a ->
            when (a) { is Action.Execute -> a.command.intent.id; is Action.Say -> a.kind.name }
        }
    }

    @Test fun bareWordsDoTheHarmlessThing() {
        val want = mapOf("यूट्यूब" to "apps.open", "यूट्यूब को" to "apps.open", "वाईफाई" to "settings.open", "ब्लूटूथ" to "settings.open",
            "हॉटस्पॉट" to "settings.open", "ब्राइटनेस" to "settings.open", "आवाज़" to "audio.volume_query", "स्टोरेज" to "device.storage",
            "टाइम" to "device.time", "समय" to "device.time", "फोटो" to "camera.gallery", "गाना" to "media.resume", "मैसेज" to "apps.open",
            "फोन" to "calls.dialer", "जला दो" to "flashlight.on", "आवाज़ काम करो" to "audio.volume_down", "आवाज़ थोड़ा काम कर दो" to "audio.volume_down",
            "ब्राइटनेस काम कर दो" to "display.brightness_down")
        assertEquals(emptyList<String>(), want.filter { (said, id) -> run(said) != id }.map { (said, id) -> "$said: wanted $id, got ${run(said)}" })
    }

    @Test fun nothingRiskyIsGuessed() {
        val executed = listOf("मम्मी को", "पांच मिनट", "खोल दो", "चला दो", "नहीं", "डिलीट").map { it to run(it) }.filter { "." in it.second }
        assertEquals(emptyList<Pair<String, String>>(), executed)
        assert(run("आवाज़ काम नहीं कर रही") != "audio.volume_down")
    }
}
