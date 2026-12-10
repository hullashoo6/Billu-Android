package app.sahayak.engine.calc

import app.sahayak.engine.number.HindiNumbers
import app.sahayak.engine.number.NumberSpan
import app.sahayak.engine.text.Concept
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

enum class CalcKind { ARITHMETIC, PERCENT_OF, DISCOUNT, GST, SQUARE, SQUARE_ROOT, ERROR }

data class CalcResult(
    val kind: CalcKind,
    val value: BigDecimal?,
    /** Spoken Hindi answer, digits left for the TTS engine to read. */
    val spoken: String,
    /** Short visual form, e.g. "250 × 18% = 45". */
    val display: String,
    val error: String? = null,
)

/**
 * Safe local arithmetic over Hindi phrasings. No expression is ever evaluated as code:
 * numbers and operator words are matched against a closed set of patterns and a tiny
 * precedence parser. Large values are bounded to avoid pathological input.
 */
object Calculator {
    private val MC = MathContext(20, RoundingMode.HALF_UP)
    private val LIMIT = BigDecimal("1e15")

    private fun bd(d: Double) = BigDecimal(HindiNumbers.format(d, 6))
    private fun fmt(v: BigDecimal): String {
        val s = v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (s.scale() < 0) s.setScale(0).toPlainString() else s.toPlainString()
    }

    private fun err(msg: String) = CalcResult(CalcKind.ERROR, null, msg, msg, msg)

    /**
     * @param tokens normalised tokens; @param concepts lexicon concepts per token.
     * Returns null when the clause is not a calculation.
     */
    fun evaluate(tokens: List<String>, concepts: List<Set<Concept>>): CalcResult? {
        if (tokens.size > 60) return null
        val spans = HindiNumbers.findAll(tokens).filter { it.digits == null || it.digits.length <= 6 }
        if (spans.isEmpty()) return null
        fun has(c: Concept) = concepts.any { c in it }
        fun between(a: NumberSpan, b: NumberSpan, c: Concept) =
            (a.endExclusive until b.start).any { c in concepts[it] }
        fun after(a: NumberSpan, c: Concept, window: Int = 2) =
            (a.endExclusive until minOf(tokens.size, a.endExclusive + window)).any { c in concepts[it] }
        fun anyOver(vararg s: NumberSpan) = s.any { bd(it.value).abs() > LIMIT }

        // ---- GST / tax with user-given rate
        if ((has(Concept.GST) || has(Concept.TAX)) && spans.isNotEmpty()) {
            val rateSpan = spans.firstOrNull { after(it, Concept.PERCENT) }
            val amountSpan = spans.firstOrNull { it != rateSpan }
            if (amountSpan == null) return null
            if (rateSpan == null) return err("कितने प्रतिशत जीएसटी लगाना है, यह भी बताइए।")
            if (anyOver(amountSpan, rateSpan)) return err("यह संख्या बहुत बड़ी है।")
            val amount = bd(amountSpan.value); val rate = bd(rateSpan.value)
            val tax = amount.multiply(rate, MC).divide(BigDecimal(100), MC)
            val total = amount.add(tax, MC)
            return CalcResult(CalcKind.GST, total,
                "${fmt(amount)} पर ${fmt(rate)} प्रतिशत जीएसटी ${fmt(tax)} रुपये होगा। कुल ${fmt(total)} रुपये।",
                "${fmt(amount)} + ${fmt(rate)}% = ${fmt(total)}  (टैक्स ${fmt(tax)})")
        }

        // ---- discount: "1500 रुपये पर 20 प्रतिशत छूट"
        if (has(Concept.DISCOUNT) && spans.size >= 2) {
            val rateSpan = spans.firstOrNull { after(it, Concept.PERCENT) } ?: return null
            val priceSpan = spans.firstOrNull { it != rateSpan } ?: return null
            if (anyOver(priceSpan, rateSpan)) return err("यह संख्या बहुत बड़ी है।")
            val price = bd(priceSpan.value); val rate = bd(rateSpan.value)
            val off = price.multiply(rate, MC).divide(BigDecimal(100), MC)
            val final = price.subtract(off, MC)
            return CalcResult(CalcKind.DISCOUNT, off,
                "${fmt(price)} रुपये पर ${fmt(rate)} प्रतिशत छूट ${fmt(off)} रुपये होगी। छूट के बाद ${fmt(final)} रुपये देने होंगे।",
                "${fmt(price)} − ${fmt(rate)}% = ${fmt(final)}  (छूट ${fmt(off)})")
        }

        // ---- percent of: "250 का 18 प्रतिशत", "18 प्रतिशत of 250"
        if (has(Concept.PERCENT) && spans.size >= 2) {
            val pctSpan = spans.firstOrNull { after(it, Concept.PERCENT) }
            val other = spans.firstOrNull { it != pctSpan }
            if (pctSpan != null && other != null) {
                if (anyOver(pctSpan, other)) return err("यह संख्या बहुत बड़ी है।")
                val base = bd(other.value); val pct = bd(pctSpan.value)
                val v = base.multiply(pct, MC).divide(BigDecimal(100), MC)
                return CalcResult(CalcKind.PERCENT_OF, v, "${fmt(base)} का ${fmt(pct)} प्रतिशत ${fmt(v)} होता है।",
                    "${fmt(base)} × ${fmt(pct)}% = ${fmt(v)}")
            }
        }

        // ---- square / square root
        if (has(Concept.ROOT) && spans.size == 1) {
            val x = bd(spans[0].value)
            if (x.signum() < 0) return err("ऋण संख्या का वर्गमूल नहीं निकलता।")
            val v = x.sqrt(MC)
            return CalcResult(CalcKind.SQUARE_ROOT, v, "${fmt(x)} का वर्गमूल ${fmt(v)} है।", "√${fmt(x)} = ${fmt(v)}")
        }
        if (has(Concept.SQUARE) && !has(Concept.ROOT) && spans.size == 1) {
            val x = bd(spans[0].value)
            if (x.abs() > BigDecimal("1e7")) return err("यह संख्या बहुत बड़ी है।")
            val v = x.multiply(x, MC)
            return CalcResult(CalcKind.SQUARE, v, "${fmt(x)} का वर्ग ${fmt(v)} है।", "${fmt(x)}² = ${fmt(v)}")
        }

        if (spans.size < 2) return null
        if (anyOver(*spans.toTypedArray())) return err("यह संख्या बहुत बड़ी है।")

        // ---- Hindi word-order patterns with two numbers
        val a = spans[0]; val b = spans[1]
        val A = bd(a.value); val B = bd(b.value)
        val verbAdd = has(Concept.ADD) || has(Concept.PLUS)
        val verbSub = has(Concept.MINUS) || (has(Concept.DECREASE) && tokens.any { it == "घटाओ" || it == "घटा" || it == "निकालो" })
        val verbMul = has(Concept.TIMES)
        val verbDiv = has(Concept.DIVIDE)
        if (spans.size == 2) {
            // "500 में से 120 घटाओ" / "500 में से 120 कम करो"
            if ((verbSub || has(Concept.DECREASE)) && between(a, b, Concept.MEIN) && between(a, b, Concept.SE))
                return arith(A, B, '-')
            // "120 को 500 में से घटाओ"
            if (verbSub && between(a, b, Concept.KO)) return arith(B, A, '-')
            // "500 में 120 जोड़ो", "500 और 120 जोड़ो"
            if (verbAdd && !verbMul && !verbDiv && !verbSub) return arith(A, B, '+')
            // "25 को 4 से गुणा करो", "100 को 4 से भाग दो"
            if (verbMul && !verbAdd && !verbSub && !verbDiv) return arith(A, B, '*')
            if (verbDiv && !verbAdd && !verbSub && !verbMul) return arith(A, B, '/')
            if (verbSub && !verbAdd) return arith(A, B, '-')
        }

        // ---- infix chain: n op n op n …
        val items = ArrayList<Any>() // BigDecimal | Char
        var i = 0
        var si = 0
        while (i < tokens.size) {
            if (si < spans.size && spans[si].start == i) {
                if (items.isNotEmpty() && items.last() is BigDecimal) return null
                items.add(bd(spans[si].value)); i = spans[si].endExclusive; si++; continue
            }
            val c = concepts[i]
            val op = when {
                Concept.PLUS in c -> '+'
                Concept.MINUS in c -> '-'
                Concept.TIMES in c -> '*'
                Concept.DIVIDE in c -> '/'
                else -> null
            }
            if (op != null && items.isNotEmpty() && items.last() is BigDecimal) items.add(op)
            i++
        }
        if (items.size < 3 || items.last() !is BigDecimal) return null
        // precedence: * and / first
        val stack = ArrayList<Any>()
        var k = 0
        while (k < items.size) {
            val it = items[k]
            if (it is Char && (it == '*' || it == '/')) {
                val left = stack.removeAt(stack.size - 1) as BigDecimal
                val right = items[k + 1] as BigDecimal
                val r = op(left, right, it) ?: return err("शून्य से भाग नहीं दिया जा सकता।")
                stack.add(r); k += 2; continue
            }
            stack.add(it); k++
        }
        var acc = stack[0] as BigDecimal
        var m = 1
        while (m < stack.size) {
            acc = op(acc, stack[m + 1] as BigDecimal, stack[m] as Char)!!; m += 2
        }
        val expr = items.joinToString(" ") { if (it is BigDecimal) fmt(it) else sym(it as Char) }
        return CalcResult(CalcKind.ARITHMETIC, acc, "जवाब ${fmt(acc)} है।", "$expr = ${fmt(acc)}")
    }

    private fun sym(c: Char) = when (c) { '*' -> "×"; '/' -> "÷"; '-' -> "−"; else -> "+" }

    private fun op(a: BigDecimal, b: BigDecimal, c: Char): BigDecimal? = when (c) {
        '+' -> a.add(b, MC)
        '-' -> a.subtract(b, MC)
        '*' -> a.multiply(b, MC)
        '/' -> if (b.signum() == 0) null else a.divide(b, MC)
        else -> null
    }

    private fun arith(a: BigDecimal, b: BigDecimal, c: Char): CalcResult {
        val v = op(a, b, c) ?: return err("शून्य से भाग नहीं दिया जा सकता।")
        val spoken = when (c) {
            '+' -> "${fmt(a)} और ${fmt(b)} का जोड़ ${fmt(v)} है।"
            '-' -> "${fmt(a)} में से ${fmt(b)} घटाने पर ${fmt(v)} बचता है।"
            '*' -> "${fmt(a)} गुणा ${fmt(b)} ${fmt(v)} होता है।"
            else -> "${fmt(a)} को ${fmt(b)} से भाग देने पर ${fmt(v)} आता है।"
        }
        return CalcResult(CalcKind.ARITHMETIC, v, spoken, "${fmt(a)} ${sym(c)} ${fmt(b)} = ${fmt(v)}")
    }
}
