package app.sahayak.engine.number

import app.sahayak.engine.text.TextNormalizer

/** A number found in a token list: tokens [start, endExclusive) evaluate to [value]. */
data class NumberSpan(
    val start: Int,
    val endExclusive: Int,
    val value: Double,
    /** Spoken digit-by-digit or written as a digit string; preserves leading zeros. */
    val digits: String? = null,
    /** True when the span is a fraction prefix applied to a clock hour (साढ़े सात → 7.5). */
    val hasFractionPrefix: Boolean = false,
) {
    val isInteger: Boolean get() = value == Math.floor(value) && !value.isInfinite()
    val asLong: Long get() = value.toLong()
}

/**
 * Hindi / Hinglish / English number understanding: Arabic and Devanagari numerals, Hindi
 * number words (0–99 are irregular in Hindi and listed explicitly), सौ/हजार/लाख/करोड़ scales,
 * fractional words (आधा, पाव, पौना, सवा, डेढ़, साढ़े, ढाई, पौने) and digit-by-digit sequences
 * such as phone numbers ("नौ आठ सात ...", "डबल सात").
 */
object HindiNumbers {
    private val units = HashMap<String, Int>()

    /** All number words (normalised), for speech-recogniser biasing. */
    fun vocabulary(): Set<String> = (units.keys + scales.keys + standalone.keys + prefixes.keys + doublers.keys).filter { TextNormalizer.isDevanagari(it) }.toSet()
    private val scales = HashMap<String, Long>()
    private val standalone = HashMap<String, Double>() // डेढ़=1.5, ढाई=2.5, आधा=0.5, पाव=0.25
    private val prefixes = HashMap<String, Double>()   // साढ़े=+0.5, सवा=+0.25, पौने=-0.25
    private val doublers = HashMap<String, Int>()       // डबल=2, ट्रिपल=3
    private val pointWords = setOf("दशमलव", "point", "पॉइंट", "प्वाइंट")
    private val verbStemsBeforeDo = setOf(
        "कर", "लगा", "बढ़ा", "बढा", "घटा", "बता", "खोल", "जला", "भेज", "चला", "हटा", "रख", "डाल", "दिखा",
        "बजा", "सुना", "मिला", "जगा", "बुझा", "बना", "लिख", "छोड़", "छोड", "रोक", "बदल", "जोड़", "जोड",
        "उठा", "सेट", "ऑन", "ऑफ", "बंद", "चालू", "शुरू", "पढ़", "पढ", "ढूंढ", "खोज", "मिटा", "हटा", "दे",
        "kar", "laga", "badha", "ghata", "bata", "khol", "jala", "bhej", "chala", "hata", "rakh", "daal",
        "dikha", "baja", "mila", "jaga", "bana", "likh", "rok", "badal", "jod", "on", "off", "band", "chalu",
    ).map { TextNormalizer.key(it) }.toSet()

    /** Units that make a following/preceding "दो" a number, not the verb "give". */
    private val quantityNouns = setOf(
        "मिनट", "मिनिट", "सेकंड", "सेकेंड", "घंटा", "घंटे", "घण्टे", "दिन", "हफ्ते", "हफ्ता", "महीने", "साल", "बजे", "बज",
        "प्रतिशत", "परसेंट", "किलो", "ग्राम", "लीटर", "मीटर", "रुपये", "रुपए", "रुपया", "पैसे", "नंबर", "बार", "लोग",
        "चीज", "किलोमीटर", "फुट", "इंच", "डिग्री", "टन", "गज", "मील", "पाउंड", "बजकर", "तारीख", "अलार्म", "टाइमर",
        "minute", "minutes", "min", "second", "seconds", "sec", "hour", "hours", "ghante", "ghanta", "din", "baje",
        "percent", "kilo", "kg", "gram", "litre", "liter", "meter", "rupees", "rs", "km", "feet", "inch",
    ).map { TextNormalizer.key(it) }.toSet()

    init {
        val hi = listOf(
            "शून्य, जीरो, ज़ीरो, zero, shunya",
            "एक, ek, one",
            "दो, do, two",
            "तीन, teen, tin, three",
            "चार, char, chaar, four",
            "पांच, पाँच, पाच, paanch, panch, five",
            "छह, छः, छै, छे, chhe, che, chah, chhah, six",
            "सात, saat, sat, seven",
            "आठ, aath, ath, eight",
            "नौ, nau, nine",
            "दस, das, ten",
            "ग्यारह, gyarah, gyara, eleven",
            "बारह, barah, bara, twelve",
            "तेरह, terah, tera, thirteen",
            "चौदह, chaudah, chauda, fourteen",
            "पंद्रह, पन्द्रह, pandrah, pandra, fifteen",
            "सोलह, solah, sola, sixteen",
            "सत्रह, satrah, satra, seventeen",
            "अठारह, atharah, athara, eighteen",
            "उन्नीस, unnis, unees, nineteen",
            "बीस, bees, bis, twenty",
            "इक्कीस, ikkis, twenty one", "बाईस, बाइस, bais, twenty two", "तेईस, तेइस, teis, twenty three",
            "चौबीस, chaubis, twenty four", "पच्चीस, pachchis, pachis, twenty five", "छब्बीस, chhabbis, twenty six",
            "सत्ताईस, sattais, twenty seven", "अट्ठाईस, अठाईस, atthais, twenty eight", "उनतीस, untis, twenty nine",
            "तीस, tees, thirty", "इकतीस, iktis", "बत्तीस, battis", "तैंतीस, taintis", "चौंतीस, chauntis",
            "पैंतीस, paintis", "छत्तीस, chhattis", "सैंतीस, saintis", "अड़तीस, adtis", "उनतालीस, untalis",
            "चालीस, chalis, forty", "इकतालीस, iktalis", "बयालीस, bayalis", "तैंतालीस, taintalis", "चवालीस, chauvalis",
            "पैंतालीस, paintalis", "छियालीस, chhiyalis", "सैंतालीस, saintalis", "अड़तालीस, adtalis", "उनचास, unchas",
            "पचास, pachas, fifty", "इक्यावन, ikyavan", "बावन, bavan", "तिरपन, tirpan", "चौवन, चव्वन, chauvan",
            "पचपन, pachpan", "छप्पन, chhappan", "सत्तावन, sattavan", "अट्ठावन, atthavan", "उनसठ, unsath",
            "साठ, sixty", "इकसठ, iksath", "बासठ, basath", "तिरसठ, tirsath", "चौंसठ, chaunsath",
            "पैंसठ, painsath", "छियासठ, chhiyasath", "सड़सठ, sadsath", "अड़सठ, adsath", "उनहत्तर, unhattar",
            "सत्तर, sattar, seventy", "इकहत्तर, ikhattar", "बहत्तर, bahattar", "तिहत्तर, tihattar", "चौहत्तर, chauhattar",
            "पचहत्तर, pachhattar", "छिहत्तर, chhihattar", "सतहत्तर, sathattar", "अठहत्तर, athhattar", "उन्यासी, उनासी, unyasi",
            "अस्सी, assi, eighty", "इक्यासी, ikyasi", "बयासी, bayasi", "तिरासी, tirasi", "चौरासी, chaurasi",
            "पचासी, pachasi", "छियासी, chhiyasi", "सत्तासी, sattasi", "अट्ठासी, atthasi", "नवासी, navasi",
            "नब्बे, nabbe, ninety", "इक्यानवे, ikyanve", "बानवे, banve", "तिरानवे, tiranve", "चौरानवे, chauranve",
            "पचानवे, pachanve", "छियानवे, chhiyanve", "सत्तानवे, sattanve", "अट्ठानवे, atthanve", "निन्यानवे, ninyanve",
        )
        hi.forEachIndexed { value, forms -> forms.split(',').forEach { f -> unit(f, value) } }
        listOf("eleven" to 11, "twelve" to 12).forEach { unit(it.first, it.second) }
        listOf("सौ, सो, sau, so, hundred" to 100L, "हजार, हज़ार, हजारों, hazar, hazaar, thousand, k" to 1000L,
            "लाख, lakh, lac, lakhs" to 100_000L, "करोड़, करोड, crore, karod, karor" to 10_000_000L)
            .forEach { (forms, v) -> forms.split(',').forEach { scales[TextNormalizer.key(it)] = v } }
        listOf("आधा, आधी, आधे, adha, aadha, aadhi, aadhe, half" to 0.5, "पाव, चौथाई, quarter, paav, pav" to 0.25,
            "पौना, पौन, pauna" to 0.75, "डेढ़, डेढ, डेड़, dedh, ded, deढ" to 1.5, "ढाई, अढ़ाई, dhai, dhaai, adhai" to 2.5)
            .forEach { (forms, v) -> forms.split(',').forEach { standalone[TextNormalizer.key(it)] = v } }
        listOf("साढ़े, साढे, sadhe, saade, sade, saadhe" to 0.5, "सवा, sawa, sava" to 0.25,
            "पौने, paune, pone" to -0.25)
            .forEach { (forms, v) -> forms.split(',').forEach { prefixes[TextNormalizer.key(it)] = v } }
        listOf("डबल, double, दो बार" to 2, "ट्रिपल, triple, तीन बार" to 3)
            .forEach { (forms, v) -> forms.split(',').forEach { doublers[TextNormalizer.key(it)] = v } }
    }

    private fun unit(form: String, value: Int) {
        val k = TextNormalizer.key(form.trim())
        if (k.isNotEmpty() && !units.containsKey(k)) units[k] = value
    }

    fun unitValue(token: String): Int? = units[token]
    fun isScale(token: String) = scales.containsKey(token)
    fun isNumberWord(token: String) = units.containsKey(token) || scales.containsKey(token) ||
        standalone.containsKey(token) || prefixes.containsKey(token) || token.toDoubleOrNull() != null

    private fun numeric(token: String): Double? =
        if (token.isNotEmpty() && (token[0].isDigit() || (token[0] == '.' && token.length > 1))) token.toDoubleOrNull() else null

    /** "दो" is the verb "give" after a verb stem ("कर दो", "लगा दो") unless a quantity follows. */
    private fun isVerbDo(tokens: List<String>, i: Int): Boolean {
        val t = tokens[i]
        if (t != "दो" && t != "do") return false
        val next = tokens.getOrNull(i + 1)
        if (next != null && (quantityNouns.contains(next) || isNumberWord(next) || scales.containsKey(next))) {
            // "कर दो मिनट" is still ambiguous; prefer number when a unit follows.
            return false
        }
        val prev = tokens.getOrNull(i - 1) ?: return next == null
        if (verbStemsBeforeDo.contains(prev)) return true
        if (prev.endsWith("ा") || prev.endsWith("ो")) {
            // Most imperative auxiliaries follow a verb ending in -ा / -र: बढ़ा दो, कर दो
            return next == null || !quantityNouns.contains(next)
        }
        return next == null && !isNumberWord(prev)
    }

    /** Finds every number span in [tokens], left to right, non-overlapping. */
    fun findAll(tokens: List<String>): List<NumberSpan> {
        val out = ArrayList<NumberSpan>()
        var i = 0
        while (i < tokens.size) {
            val span = parseAt(tokens, i)
            if (span != null) { out.add(span); i = span.endExclusive } else i++
        }
        return out
    }

    /** Parses the longest number starting at [i], or null. */
    fun parseAt(tokens: List<String>, i: Int): NumberSpan? {
        if (i >= tokens.size) return null
        val t0 = tokens[i]
        if (!startsNumber(tokens, i)) return null

        // Digit-by-digit sequences (phone numbers, PINs): 3+ single-digit words or digits strings.
        digitSequence(tokens, i)?.let { return it }

        var total = 0.0
        var current = 0.0
        var j = i
        var consumedAny = false
        var pendingPrefix: Double? = null
        var fractionPrefix = false
        var decimal = false
        var decimalScale = 0.1
        while (j < tokens.size) {
            val t = tokens[j]
            val num = numeric(t)
            when {
                decimal -> {
                    val u = units[t] ?: num?.toInt()
                    if (u == null || u > 9) break
                    current += u * decimalScale; decimalScale /= 10; j++; continue
                }
                pointWords.contains(t) && consumedAny -> { decimal = true; j++; continue }
                prefixes.containsKey(t) && !consumedAny -> {
                    pendingPrefix = prefixes.getValue(t); fractionPrefix = true; j++; continue
                }
                num != null -> {
                    if (consumedAny && current != 0.0 && !scales.containsKey(tokens.getOrNull(j + 1) ?: "")) {
                        // "250 300" are two separate numbers
                        if (current >= 1 && num >= 1) break
                    }
                    current = if (pendingPrefix != null) num + pendingPrefix!! else current + num
                    pendingPrefix = null
                }
                standalone.containsKey(t) -> {
                    val v = standalone.getValue(t)
                    if (consumedAny && current >= 1) break
                    current += v
                }
                units.containsKey(t) -> {
                    if (isVerbDo(tokens, j)) break
                    val u = units.getValue(t).toDouble()
                    if (consumedAny && current > 0 && current < 100 && current % 100 != 0.0 && u < 100) break
                    current = if (pendingPrefix != null) u + pendingPrefix!! else current + u
                    pendingPrefix = null
                }
                scales.containsKey(t) -> {
                    if (!consumedAny && pendingPrefix == null && (t == "so" || t == "सो" || t == "k")) return null
                    val sc = scales.getValue(t).toDouble()
                    var base = if (current == 0.0) 1.0 else current
                    if (pendingPrefix != null) { base = 1.0 + pendingPrefix!!; pendingPrefix = null }
                    if (sc == 100.0) current = base * 100 else { total += base * sc; current = 0.0 }
                }
                else -> break
            }
            consumedAny = true
            j++
        }
        if (!consumedAny || j == i) return null
        if (pendingPrefix != null) return null
        val value = total + current
        return NumberSpan(i, j, value, hasFractionPrefix = fractionPrefix)
    }

    private fun startsNumber(tokens: List<String>, i: Int): Boolean {
        val t = tokens[i]
        if (numeric(t) != null) return true
        if (units.containsKey(t)) return !isVerbDo(tokens, i) && !(t == "so" || t == "सो")
        if (standalone.containsKey(t)) return true
        if (prefixes.containsKey(t)) return i + 1 < tokens.size &&
            (units.containsKey(tokens[i + 1]) || scales.containsKey(tokens[i + 1]) || numeric(tokens[i + 1]) != null)
        if (scales.containsKey(t)) return t !in setOf("k", "so", "सो")
        if (doublers.containsKey(t)) return i + 1 < tokens.size && units[tokens[i + 1]]?.let { it <= 9 } == true
        return false
    }

    /**
     * Returns a digit sequence when at least 3 consecutive single digits are spoken
     * ("नौ आठ सात", "डबल सात") or a digit string of length ≥ 3 is followed by more digits.
     */
    private fun digitSequence(tokens: List<String>, i: Int): NumberSpan? {
        val sb = StringBuilder()
        var j = i
        var singleCount = 0
        while (j < tokens.size) {
            val t = tokens[j]
            val d = doublers[t]
            if (d != null) {
                val nx = tokens.getOrNull(j + 1)?.let { units[it] } ?: break
                if (nx > 9) break
                repeat(d) { sb.append(nx) }; singleCount += d; j += 2; continue
            }
            val u = units[t]
            if (u != null && u <= 9 && !isVerbDo(tokens, j)) { sb.append(u); singleCount++; j++; continue }
            if (t.all { it.isDigit() } && t.isNotEmpty() && (singleCount > 0 || (j + 1 < tokens.size && tokens[j + 1].all { c -> c.isDigit() }))) {
                sb.append(t); singleCount += t.length; j++; continue
            }
            if (t == "-" && sb.isNotEmpty() && tokens.getOrNull(j + 1)?.all { it.isDigit() } == true) { j++; continue }
            break
        }
        val wordsUsed = j - i
        return if (singleCount >= 3 && wordsUsed >= 2) NumberSpan(i, j, sb.toString().toDoubleOrNull() ?: 0.0, digits = sb.toString())
        else null
    }

    /** Extracts a phone number (digits only) from tokens, preferring the longest candidate. */
    fun phoneNumber(tokens: List<String>): Pair<String, IntRange>? {
        var best: Pair<String, IntRange>? = null
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            val candidate: Pair<String, IntRange>? = when {
                t.startsWith("+") && t.drop(1).all { it.isDigit() } -> t to (i..i)
                t.all { it.isDigit() } && t.length >= 3 -> {
                    // join adjacent digit groups like "98765 43210"
                    val sb = StringBuilder(t); var j = i + 1
                    while (j < tokens.size && (tokens[j].all { it.isDigit() } || tokens[j] == "-") && tokens[j].isNotEmpty()) {
                        if (tokens[j] != "-") sb.append(tokens[j]); j++
                    }
                    sb.toString() to (i until j)
                }
                else -> digitSequence(tokens, i)?.let { it.digits!! to (it.start until it.endExclusive) }
            }
            if (candidate != null && candidate.first.count { it.isDigit() } >= 3) {
                if (best == null || candidate.first.length > best.first.length) best = candidate
                i = candidate.second.last + 1
            } else i++
        }
        return best
    }

    /** Hindi spoken form for small numbers is left to the TTS engine; we only format digits. */
    fun format(value: Double, maxFraction: Int = 2): String {
        if (value.isNaN() || value.isInfinite()) return value.toString()
        val rounded = Math.round(value * Math.pow(10.0, maxFraction.toDouble())) / Math.pow(10.0, maxFraction.toDouble())
        return if (rounded == Math.floor(rounded) && Math.abs(rounded) < 1e15) rounded.toLong().toString()
        else java.math.BigDecimal(rounded).setScale(maxFraction, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }
}
