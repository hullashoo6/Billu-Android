package app.sahayak.engine.calc

import app.sahayak.engine.number.HindiNumbers
import app.sahayak.engine.text.TextNormalizer
import java.math.BigDecimal
import java.math.RoundingMode

enum class Dimension { LENGTH, WEIGHT, VOLUME, TIME, TEMPERATURE }

data class UnitDef(val key: String, val hindi: String, val dim: Dimension, val toBase: Double)

data class Conversion(val input: Double, val from: UnitDef, val to: UnitDef, val result: Double, val spoken: String, val display: String)

/** Local unit conversion. Factors are exact SI/imperial definitions; तोला uses 11.6638 g. */
object UnitConverter {
    private val units = ArrayList<UnitDef>()
    private val byToken = HashMap<String, UnitDef>()

    private fun u(forms: String, hindi: String, dim: Dimension, toBase: Double) {
        val def = UnitDef(forms.substringBefore(',').trim(), hindi, dim, toBase)
        units.add(def)
        forms.split(',').forEach { byToken[TextNormalizer.key(it.trim())] = def }
    }

    init {
        val L = Dimension.LENGTH; val W = Dimension.WEIGHT; val V = Dimension.VOLUME; val T = Dimension.TIME
        u("मिलीमीटर, mm, millimeter, millimetre", "मिलीमीटर", L, 0.001)
        u("सेंटीमीटर, सेमी, सेंटीमीटर्स, cm, centimeter, centimetre", "सेंटीमीटर", L, 0.01)
        u("मीटर, m, meter, metre, meters, मीटर्स", "मीटर", L, 1.0)
        u("किलोमीटर, किमी, km, kilometer, kilometre, kilometers", "किलोमीटर", L, 1000.0)
        u("इंच, inch, inches", "इंच", L, 0.0254)
        u("फुट, फीट, foot, feet, ft", "फुट", L, 0.3048)
        u("गज, yard, yards", "गज", L, 0.9144)
        u("मील, mile, miles", "मील", L, 1609.344)
        u("मिलीग्राम, mg, milligram", "मिलीग्राम", W, 0.001)
        u("ग्राम, gram, grams, gm, g", "ग्राम", W, 1.0)
        u("किलो, किलोग्राम, kg, kilo, kilogram, kilograms", "किलो", W, 1000.0)
        u("क्विंटल, quintal", "क्विंटल", W, 100_000.0)
        u("टन, ton, tonne", "टन", W, 1_000_000.0)
        u("पाउंड, pound, pounds, lb", "पाउंड", W, 453.59237)
        u("तोला, tola", "तोला", W, 11.6638)
        u("औंस, ounce, oz", "औंस", W, 28.349523125)
        u("मिलीलीटर, ml, millilitre, milliliter", "मिलीलीटर", V, 1.0)
        u("लीटर, लिटर, litre, liter, litres, liters, l", "लीटर", V, 1000.0)
        u("गैलन, gallon", "गैलन", V, 3785.411784)
        u("सेकंड, सेकेंड, second, seconds, sec", "सेकंड", T, 1.0)
        u("मिनट, minute, minutes, min", "मिनट", T, 60.0)
        u("घंटा, घंटे, hour, hours", "घंटे", T, 3600.0)
        u("दिन, day, days", "दिन", T, 86400.0)
        u("हफ्ता, हफ्ते, सप्ताह, week, weeks", "हफ्ते", T, 604800.0)
        u("साल, वर्ष, year, years", "साल (365 दिन)", T, 31_536_000.0)
        u("सेल्सियस, सेंटीग्रेड, डिग्री, celsius, centigrade, degree", "डिग्री सेल्सियस", Dimension.TEMPERATURE, 0.0)
        u("फारेनहाइट, फ़ारेनहाइट, फैरनहाइट, fahrenheit", "डिग्री फारेनहाइट", Dimension.TEMPERATURE, 1.0)
        u("केल्विन, kelvin", "केल्विन", Dimension.TEMPERATURE, 2.0)
    }

    fun unitOf(token: String): UnitDef? = byToken[token]

    /** "2 किलो में कितने ग्राम", "5 फुट 6 इंच कितने सेंटीमीटर", "100 फारेनहाइट को सेल्सियस में बदलो". */
    fun convert(tokens: List<String>): Conversion? {
        val spans = HindiNumbers.findAll(tokens)
        if (spans.isEmpty()) return null
        // value-unit pairs
        data class Q(val value: Double, val unit: UnitDef, val end: Int)
        val qs = ArrayList<Q>()
        for (s in spans) {
            var j = s.endExclusive
            if (tokens.getOrNull(j) == "डिग्री" || tokens.getOrNull(j) == "degree") {
                val nx = tokens.getOrNull(j + 1)?.let { byToken[it] }
                if (nx != null && nx.dim == Dimension.TEMPERATURE) j++
            }
            val ud = tokens.getOrNull(j)?.let { byToken[it] } ?: continue
            qs.add(Q(s.value, ud, j))
        }
        if (qs.isEmpty()) return null
        val first = qs[0]
        // all further units after the last quantity that are not part of a quantity
        val lastQEnd = qs.filter { it.unit.dim == first.unit.dim }.maxOf { it.end }
        val target = (lastQEnd + 1 until tokens.size).mapNotNull { byToken[tokens[it]] }
            .firstOrNull { it.dim == first.unit.dim && it != first.unit } ?: return null
        val fromUnit: UnitDef
        val value: Double
        if (first.unit.dim == Dimension.TEMPERATURE) {
            fromUnit = first.unit; value = first.value
        } else {
            // sum compound quantities of the same dimension: 5 फुट 6 इंच
            val sameDim = qs.filter { it.unit.dim == first.unit.dim }
            val base = sameDim.sumOf { it.value * it.unit.toBase }
            fromUnit = if (sameDim.size == 1) first.unit else sameDim.minBy { it.unit.toBase }.unit
            value = base / fromUnit.toBase
        }
        val result = if (fromUnit.dim == Dimension.TEMPERATURE) temp(value, fromUnit.toBase.toInt(), target.toBase.toInt())
        else value * fromUnit.toBase / target.toBase
        val r = round(result)
        val v = round(value)
        val inputText = if (first.unit.dim != Dimension.TEMPERATURE && qs.count { it.unit.dim == first.unit.dim } > 1)
            qs.filter { it.unit.dim == first.unit.dim }.joinToString(" ") { "${round(it.value)} ${it.unit.hindi}" } else "$v ${fromUnit.hindi}"
        return Conversion(value, fromUnit, target, result, "$inputText ${r} ${target.hindi} के बराबर है।", "$inputText = $r ${target.hindi}")
    }

    private fun temp(v: Double, from: Int, to: Int): Double {
        val c = when (from) { 0 -> v; 1 -> (v - 32) * 5 / 9; else -> v - 273.15 }
        return when (to) { 0 -> c; 1 -> c * 9 / 5 + 32; else -> c + 273.15 }
    }

    private fun round(d: Double): String {
        val bd = BigDecimal(d).setScale(if (Math.abs(d) < 1) 4 else 2, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (bd.scale() < 0) bd.setScale(0).toPlainString() else bd.toPlainString()
    }
}
