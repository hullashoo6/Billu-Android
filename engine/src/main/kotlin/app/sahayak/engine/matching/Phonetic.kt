package app.sahayak.engine.matching

import app.sahayak.engine.text.TextNormalizer

/**
 * Cross-script phonetic comparison so that "राहुल" matches a contact saved as "Rahul",
 * "व्हाट्सएप" matches "WhatsApp" and "फोनपे" matches "PhonePe".
 */
object Phonetic {
    private val vowelsIndep = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ii", 'उ' to "u", 'ऊ' to "uu", 'ए' to "e", 'ऐ' to "ai",
        'ओ' to "o", 'औ' to "au", 'ऋ' to "ri", 'ऑ' to "o", 'ऍ' to "e", 'ॲ' to "e",
    )
    private val matras = mapOf(
        'ा' to "aa", 'ि' to "i", 'ी' to "ii", 'ु' to "u", 'ू' to "uu", 'े' to "e", 'ै' to "ai", 'ो' to "o",
        'ौ' to "au", 'ृ' to "ri", 'ॉ' to "o", 'ॅ' to "e",
    )
    private val consonants = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n", 'च' to "ch", 'छ' to "chh", 'ज' to "j",
        'झ' to "jh", 'ञ' to "n", 'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n", 'त' to "t",
        'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n", 'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "bh",
        'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh", 'ष' to "sh", 'स' to "s",
        'ह' to "h", 'ळ' to "l",
    )

    private val LABIALS = setOf('प', 'फ', 'ब', 'भ', 'म')

    /** Rough Devanagari → Latin; Latin input is returned lower-cased. */
    fun toLatin(input: String): String {
        val s = TextNormalizer.key(input)
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val cons = consonants[c]
            when {
                cons != null -> {
                    sb.append(cons)
                    val nx = s.getOrNull(i + 1)
                    when {
                        nx == null || nx == ' ' -> Unit                  // schwa deletion at word end
                        nx == '्' -> i++                                  // virama: no vowel
                        matras.containsKey(nx) -> { sb.append(matras.getValue(nx)); i++ }
                        nx == 'ं' || nx == 'ः' -> sb.append('a')
                        else -> sb.append('a')
                    }
                }
                vowelsIndep.containsKey(c) -> sb.append(vowelsIndep.getValue(c))
                matras.containsKey(c) -> sb.append(matras.getValue(c))
                // Anusvara is pronounced as the nasal of the following consonant: मंमी → mammi, संबंध → sambandh.
                c == 'ं' -> sb.append(if (s.getOrNull(i + 1) in LABIALS) 'm' else 'n')
                c == 'ः' -> sb.append('h')
                c == '्' -> Unit
                else -> sb.append(c)
            }
            i++
        }
        return sb.toString()
    }

    /** Vowel-length-insensitive Latin form: "raahul" → "rahul", "whatsapp" → "vatsap". */
    fun loose(input: String): String {
        var s = toLatin(input).lowercase().filter { it.isLetterOrDigit() || it == ' ' }
        s = s.replace("chh", "\u0001").replace("ch", "\u0001").replace("sh", "s").replace("ph", "f")
            .replace("kh", "k").replace("gh", "g").replace("jh", "j").replace("th", "t").replace("dh", "d")
            .replace("bh", "b").replace("ck", "k").replace("wh", "v").replace("w", "v").replace("z", "j")
            .replace("q", "k").replace("x", "ks").replace("c", "k").replace('\u0001', 'c')
            .replace("ee", "i").replace("ii", "i").replace("oo", "u").replace("uu", "u").replace("aa", "a")
            .replace("ai", "e").replace("ey", "e").replace("ay", "e").replace("au", "o").replace("ou", "o")
            .replace("y", "i")
        // collapse doubled letters
        val sb = StringBuilder()
        for (ch in s) if (sb.isEmpty() || sb.last() != ch) sb.append(ch)
        return sb.toString().trim()
    }

    /** Consonant skeleton: first letter kept, then vowels and 'h' dropped. */
    fun skeleton(input: String): String =
        loose(input).split(' ').filter { it.isNotEmpty() }.joinToString(" ") { w ->
            val first = w.first()
            val rest = w.drop(1).filter { it !in "aeiouh" }
            val sb = StringBuilder().append(first)
            for (ch in rest) if (sb.last() != ch) sb.append(ch)
            sb.toString()
        }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    fun similarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val d = levenshtein(a, b)
        return 1.0 - d.toDouble() / maxOf(a.length, b.length)
    }
}
