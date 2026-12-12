package app.sahayak.character

import app.sahayak.engine.text.TextNormalizer

enum class BilluAction {
    DANCE, RUN, WALK, JUMP, SIT, LIE_DOWN, SLEEP, WAKE,
    STRETCH, GROOM, WAVE_PAW, CIRCLE, TURN_AROUND, PLAY, HAPPY, MEOW, STOP
}

data class CharacterCommand(
    val id: Long,
    val action: BilluAction,
    val replyHindi: String,
    val durationSec: Float? = null,
    val speedScale: Float = 1.0f,
    val repeatCount: Int = 1,
    val style: String? = null,
    val direction: String? = null,
    val soundAsset: String? = null,
    val speakReply: Boolean = true,
    val replyDelayMs: Long = 0L,
)

/**
 * Offline Hindi/Hinglish parser for physical cat character commands ("नाचो", "दौड़ो", "कूदो", "बैठो", "सो जाओ"...).
 * Intentionally avoids colliding with phone system commands like "टॉर्च बंद करो" or "फोन धीमा चल रहा है".
 */
object BilluCommandParser {
    private val NUMBER_WORDS = mapOf(
        "एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पांच" to 5, "पाँच" to 5,
        "छह" to 6, "सात" to 7, "आठ" to 8, "नौ" to 9, "दस" to 10, "बीस" to 20, "तीस" to 30,
        "ek" to 1, "do" to 2, "teen" to 3, "char" to 4, "paanch" to 5, "das" to 10,
    )

    private fun extractNumber(tokens: List<String>): Int? {
        for (tok in tokens) {
            tok.toIntOrNull()?.let { return it }
            NUMBER_WORDS[tok]?.let { return it }
        }
        return null
    }

    fun parse(utterance: String, seqId: Long = 1L): CharacterCommand? {
        val norm = TextNormalizer.key(utterance)
            .replace(Regex("^(अरे |हे |ओ )?बिल्ल[ूु]\\s*"), "")
            .replace(Regex("^(are |he |o )?billu\\s*"), "")
            .trim()
        if (norm.isEmpty()) return null
        val tokens = norm.split(' ').filter { it.isNotBlank() }

        // Leave song titles (including "dance" and "play") to the media engine.
        if (tokens.any { it in setOf("youtube", "यूट्यूब", "गाने", "song", "songs", "chla", "chalao", "lga", "lagao", "चलाओ", "बजाओ", "लगाओ") }) return null
        if (norm.startsWith("play ") || norm.endsWith(" चला दो") || norm.endsWith(" लगा दो")) return null
        // Guard: never intercept phone/app control sentences
        if (tokens.any { it in PHONE_GUARD_WORDS }) return null

        // Handle cancellation before any trick, including the broad paw-wave match.
        if (norm in setOf("stop grooming", "grooming बंद करो", "चाटना बंद करो", "पंजे चाटना बंद करो", "पंजा चाटना बंद करो")) {
            return CharacterCommand(seqId, BilluAction.STOP, "ठीक है, रुक गया।")
        }
        if (tokens.any { it in setOf("मत", "नहीं", "नही", "mat", "nahi", "nahin", "don't", "dont", "not") }) return null
        if (norm in setOf("panje chato", "panje chaato", "apne baal saaf karo", "baal saaf karo", "groom karo")) {
            return CharacterCommand(seqId, BilluAction.GROOM, "अपने पंजे और बाल साफ़ कर रहा हूँ।")
        }

        val num = extractNumber(tokens)
        val duration = when {
            "सेकंड" in tokens || "second" in tokens || "sec" in tokens -> num?.toFloat()?.coerceIn(2f, 30f)
            "मिनट" in tokens || "minute" in tokens -> num?.let { (it * 60f).coerceIn(5f, 60f) }
            else -> null
        }
        val repeats = if ("बार" in tokens || "baar" in tokens || "times" in tokens) (num ?: 1).coerceIn(1, 6) else 1
        val slow = tokens.any { it in setOf("धीरे", "आहिस्ता", "dheere", "slow") }
        val fast = tokens.any { it in setOf("तेज", "जल्दी", "tej", "fast") }
        val speedScale = when {
            slow -> 0.55f
            fast -> 1.35f
            else -> 1.0f
        }
        val dir = when {
            tokens.any { it in setOf("बाएं", "बाएँ", "left") } -> "left"
            tokens.any { it in setOf("दाएं", "दाएँ", "right") } -> "right"
            tokens.any { it in setOf("इधर", "पास", "यहां", "यहाँ", "यहा") } -> "center"
            tokens.any { it in setOf("उधर", "वहां", "वहाँ", "वहा") } -> "away"
            else -> null
        }

        // Stop active trick
        if (norm in setOf("रुको", "रुक जाओ", "बस करो", "नाचना बंद करो", "दौड़ना बंद करो", "दौडना बंद करो", "ruko", "bas karo", "stop dancing", "stop running")) {
            return CharacterCommand(seqId, BilluAction.STOP, "ठीक है, रुक गया।")
        }

        // Dance
        if (tokens.any { it in setOf("नाचो", "नाच", "डांस", "नाचना", "nacho", "naach", "dance", "नाचकर", "नाचोना", "थिरको", "nach", "naacho") }) {
            val style = when {
                "गोल" in tokens || "चक्कर" in tokens -> "circle"
                "खुश" in tokens || "victory" in tokens -> "celebrate"
                else -> "paw_step"
            }
            return CharacterCommand(seqId, BilluAction.DANCE, "ये देखिए मेरा डांस!", durationSec = duration ?: 5.5f, speedScale = speedScale, style = style)
        }

        // Jump
        if (tokens.any { it in setOf("कूदो", "कूद", "छलांग", "उछलो", "kudo", "koodo", "jump") }) {
            return CharacterCommand(seqId, BilluAction.JUMP, "हूप! देख लिया?", repeatCount = repeats)
        }

        // Run
        if (tokens.any { it in setOf("दौड़ो", "दौडो", "भागो", "दौड़", "दौड", "daudo", "bhago", "run", "दौडना", "दौडकर", "दौडोना", "daud", "daurho") }) {
            return CharacterCommand(seqId, BilluAction.RUN, "देखो मैं दौड़ रहा हूँ!", durationSec = duration ?: 5.5f, speedScale = speedScale, direction = if ("स्क्रीन" in tokens) "perimeter" else dir)
        }

        // Circle spin / Turn around
        if ("गोल घूम" in norm || "चक्कर लगा" in norm || norm == "घूमो" || "gol ghum" in norm) {
            return CharacterCommand(seqId, BilluAction.CIRCLE, "गोल-गोल घूम गया!", durationSec = duration ?: 3.5f, repeatCount = repeats)
        }
        if ("पीछे पलट" in norm || norm == "पलटो" || "piche palat" in norm || "turn around" in norm) {
            return CharacterCommand(seqId, BilluAction.TURN_AROUND, "पलट गया!")
        }

        // Sit / Lie / Sleep / Wake / Stretch / Groom
        if (tokens.any { it in setOf("बैठ", "बैठो", "baith", "baitho", "sit") }) {
            return CharacterCommand(seqId, BilluAction.SIT, "लीजिए, बैठ गया।")
        }
        if ("लेट जा" in norm || norm == "लेटो" || "आराम कर" in norm || "let jaa" in norm || "rest" in norm) {
            return CharacterCommand(seqId, BilluAction.LIE_DOWN, "आराम कर रहा हूँ।")
        }
        if ("सो जा" in norm || norm == "सोओ" || "so jaa" in norm || norm == "sleep") {
            return CharacterCommand(seqId, BilluAction.SLEEP, "ठीक है, सो रहा हूँ। शुभ रात्रि।", durationSec = duration ?: 12f)
        }
        if (norm in setOf("उठो", "उठ जाओ", "जागो", "जाग जाओ", "utho", "jago", "wake up")) {
            return CharacterCommand(seqId, BilluAction.WAKE, "अंगड़ाई लेकर उठ गया! बोलिए क्या करूँ?", soundAsset = "billu/audio/yawn_soft.ogg", replyDelayMs = 600L)
        }
        if (tokens.any { it in setOf("अंगड़ाई", "अंगडाई", "स्ट्रेच", "stretch") }) {
            return CharacterCommand(seqId, BilluAction.STRETCH, "आहा, मज़ेदार अंगड़ाई!")
        }
        if (tokens.none { it in setOf("मत","नहीं","नही","ना","स्क्रीन","फोन","मैमरी","लिस्ट") } &&
            (tokens.any { it in setOf("नहाओ","चाटो","संवरो","सवरो","groom") } ||
             (tokens.any { it in setOf("पंजा","पंजे","फर","बाल","खुद","मुंह","चेहरा") } &&
              tokens.any { it in setOf("साफ","साफ़","धोओ") }))) {
            return CharacterCommand(seqId, BilluAction.GROOM, "अपने पंजे और बाल साफ़ कर रहा हूँ।", durationSec = duration)
        }

        // Paw / Play / Happy / Meow
        if ("पंजा" in norm || "हाथ मिला" in norm || "give paw" in norm) {
            return CharacterCommand(seqId, BilluAction.WAVE_PAW, "ये लीजिए मेरा पंजा!", soundAsset = "billu/audio/meow_playful.ogg", replyDelayMs = 600L)
        }
        if (tokens.any { it in setOf("खेलो", "खेल", "गेंद", "khelo", "play") }) {
            return CharacterCommand(seqId, BilluAction.PLAY, "मज़ा आ गया, चलो खेलते हैं!", durationSec = duration ?: 4.5f, soundAsset = "billu/audio/meow_playful.ogg", replyDelayMs = 600L)
        }
        if ("खुश हो" in norm || norm == "खुश" || "khush ho" in norm) {
            return CharacterCommand(seqId, BilluAction.HAPPY, "मैं बहुत खुश हूँ!", durationSec = duration ?: 3.5f, soundAsset = "billu/audio/celebrate_chime.ogg", replyDelayMs = 550L)
        }
        if (tokens.any { it in setOf("ंयाऊं", "ंयाऊ", "ंयाउ", "म्याऊं", "म्याऊँ", "म्याउ", "meow") }) {
            return CharacterCommand(seqId, BilluAction.MEOW, "म्याऊँ! मैं सुन रहा हूँ।", soundAsset = "billu/audio/meow_greeting.ogg", speakReply = false)
        }

        // Gentle walk ("धीरे चलो", "इधर आओ", "उधर जाओ", "चलो")
        if (norm in setOf("चलो", "धीरे चलो", "धीरे धीरे चलो", "इधर आओ", "पास आओ", "उधर जाओ", "टहलो", "chalo", "idhar aao", "udhar jao", "walk") ||
            (tokens.any { it in setOf("चलो", "टहलो", "आओ", "जाओ") } && (slow || dir != null))
        ) {
            return CharacterCommand(seqId, BilluAction.WALK, "चल रहा हूँ!", durationSec = duration ?: 4.0f, speedScale = speedScale, direction = dir)
        }

        return null
    }

    private val PHONE_GUARD_WORDS = setOf(
        "टॉर्च", "टोर्च", "फ्लैश", "बैटरी", "बैट्री", "अलार्म", "टाइमर", "कैमरा",
        "कॉल", "फोन", "व्हाट्सएप", "मैसेज", "गाना", "वीडियो", "प्लेबैक", "यूट्यूब", "मैप", "नोट",
        "सेटिंग", "वाईफाई", "ब्लूटूथ", "ब्राइटनेस", "आवाज", "आवाज़", "वॉल्यूम",
        "धीमा", "हटाओ", "डिलीट", "अनलॉक",
    )
}
