package app.sahayak.engine.text

import java.text.Normalizer

/**
 * Deterministic normalisation applied identically to user input and to every lexicon entry,
 * so that spelling variation produced by speech recognisers and keyboards collapses to one form.
 *
 * - Unicode NFC, then nukta removal (ज़→ज, फ़→फ, ड़→ड) because recognisers are inconsistent with it.
 * - Chandrabindu → anusvara (माँ → मां), half-nasal + consonant → anusvara (पन्द्रह → पंद्रह).
 * - Devanagari digits → ASCII digits; Indian digit grouping commas removed (2,50,000 → 250000).
 * - Latin lower-cased; punctuation removed, but clause boundaries are kept as the token "|".
 * - "%" → "प्रतिशत"; arithmetic operators kept as their own tokens.
 */
object TextNormalizer {
    const val BOUNDARY = "|"

    private const val NUKTA = '़'
    private const val CHANDRABINDU = 'ँ'
    private const val ANUSVARA = 'ं'
    private const val VIRAMA = '्'
    private val NASALS = setOf('ङ', 'ञ', 'ण', 'न', 'म') // ङ ञ ण न म
    private val PRECOMPOSED_NUKTA = mapOf(
        'क़' to 'क', 'ख़' to 'ख', 'ग़' to 'ग', 'ज़' to 'ज',
        'ड़' to 'ड', 'ढ़' to 'ढ', 'फ़' to 'फ', 'य़' to 'य',
    )

    private val digitComma = Regex("(?<=\\d),(?=\\d)")
    private val decimalPoint = Regex("(?<=\\d)\\.(?=\\d)")
    private val clockColon = Regex("(?<=\\d):(?=\\d)")
    private val timesBetweenDigits = Regex("(?<=\\d)\\s*[x×]\\s*(?=\\d)")
    private val minusBetweenDigits = Regex("(?<=\\d)\\s*-\\s*(?=\\d)")
    private val boundaryPunct = Regex("[,;।॥!?\\n]")
    private val otherPunct = Regex("[.:\"'()\\[\\]{}…“”‘’`~_@#&<>\\\\-]")
    private val operators = Regex("([+*/÷=])")
    private val spaces = Regex("\\s+")

    private val INVISIBLE = Regex("[\\u200B\\u200C\\u200D\\u2060\\uFEFF\\u00AD]")

    /** Full normalisation for parsing. Keeps clause boundaries as "|" tokens. */
    fun normalize(input: String): String {
        if (input.isBlank()) return ""
        // Zero-width joiners/non-joiners, BOM and soft hyphen come from keyboards and copy-paste;
        // they are invisible and must never change meaning.
        var s = Normalizer.normalize(input.replace(INVISIBLE, ""), Normalizer.Form.NFC)
        s = mapCharacters(s)
        s = s.lowercase()
        s = s.replace(digitComma, "")
        s = s.replace("%", " प्रतिशत ")
        s = s.replace(timesBetweenDigits, " * ")
        s = s.replace(minusBetweenDigits, " \u0003 ")
        s = s.replace(decimalPoint, "\u0001")
        s = s.replace(clockColon, "\u0002")
        s = s.replace(boundaryPunct, " $BOUNDARY ")
        s = s.replace(otherPunct, " ")
        s = s.replace(operators, " $1 ")
        s = s.replace('\u0001', '.').replace('\u0002', ':').replace('\u0003', '-')
        s = s.replace(spaces, " ").trim()
        val tokens = s.split(' ').filter { it.isNotEmpty() }
        val out = ArrayList<String>(tokens.size)
        for (t in tokens) {
            if (t == BOUNDARY && (out.isEmpty() || out.last() == BOUNDARY)) continue
            out.add(t)
        }
        while (out.isNotEmpty() && out.last() == BOUNDARY) out.removeAt(out.size - 1)
        return out.joinToString(" ")
    }

    /** Normalisation for a lexicon key or a name: same as [normalize] but without boundaries. */
    fun key(input: String): String = normalize(input).replace(BOUNDARY, " ").replace(spaces, " ").trim()

    fun tokens(normalized: String): List<String> =
        if (normalized.isEmpty()) emptyList() else normalized.split(' ')

    private fun mapCharacters(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == NUKTA || c == '‌' || c == '‍' || c == '﻿' -> Unit
                c in '०'..'९' -> sb.append('0' + (c - '०'))
                c == CHANDRABINDU -> sb.append(ANUSVARA)
                PRECOMPOSED_NUKTA.containsKey(c) -> sb.append(PRECOMPOSED_NUKTA.getValue(c))
                // Half nasal before a consonant → anusvara (न्द → ंद, म्ब → ंब)
                c in NASALS && i + 2 < s.length && s[i + 1] == VIRAMA && s[i + 2] in 'क'..'ह' -> {
                    sb.append(ANUSVARA); i++ // skip virama
                }
                else -> sb.append(c)
            }
            i++
        }
        return sb.toString()
    }

    fun isDevanagari(token: String): Boolean = token.any { it in 'ऀ'..'ॿ' }
}
