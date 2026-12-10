package app.sahayak.engine.time

import app.sahayak.engine.number.HindiNumbers
import app.sahayak.engine.text.TextNormalizer
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

enum class DayPart { MORNING, NOON, AFTERNOON, EVENING, NIGHT }

sealed interface Recurrence {
    data object Daily : Recurrence
    data class Weekly(val days: Set<DayOfWeek>) : Recurrence
    data class MonthlyOnDay(val dayOfMonth: Int) : Recurrence
}

/**
 * Result of interpreting time words in an utterance. All fields are optional; a scheduling
 * capability decides which combination it needs.
 */
data class TimeExpression(
    /** Exact moment, when it could be determined unambiguously. */
    val dateTime: LocalDateTime? = null,
    /** Calendar day only ("कल", "शुक्रवार") when no clock time was spoken. */
    val date: LocalDate? = null,
    /** Clock time without a day. */
    val clock: LocalTime? = null,
    /** "पांच मिनट", "डेढ़ घंटा" — a length of time (timers) or offset ("... बाद"). */
    val duration: Duration? = null,
    val isRelativeOffset: Boolean = false,
    val dayPart: DayPart? = null,
    val dayPartDefaulted: Boolean = false,
    val recurrence: Recurrence? = null,
    /** Two candidate moments when the hour is 1–12 and no सुबह/शाम was given. */
    val amPmOptions: Pair<LocalDateTime, LocalDateTime>? = null,
    val isInPast: Boolean = false,
    val refersToPast: Boolean = false,
    /** Token indices that were consumed as time words, so payload extraction can skip them. */
    val consumed: Set<Int> = emptySet(),
) {
    val hasAnything: Boolean get() = dateTime != null || date != null || clock != null || duration != null ||
        dayPart != null || recurrence != null || amPmOptions != null
    val isAmbiguousAmPm: Boolean get() = amPmOptions != null
}

/**
 * Deterministic Hindi date/time interpretation against an injected clock.
 * Never schedules into the past silently: a time already gone today rolls to tomorrow unless
 * "आज" was explicit, in which case [TimeExpression.isInPast] is set.
 */
class HindiTimeParser(private val now: () -> LocalDateTime) {

    private val k = { s: String -> TextNormalizer.key(s) }
    private fun set(vararg s: String) = s.flatMap { it.split(',') }.map { k(it.trim()) }.filter { it.isNotEmpty() }.toSet()

    private val minuteWords = set("मिनट, मिनिट, मिनटों, minute, minutes, min, mins, mint")
    private val secondWords = set("सेकंड, सेकेंड, सेकण्ड, सेकंडों, second, seconds, sec, secs")
    private val hourWords = set("घंटा, घंटे, घण्टा, घण्टे, घंटों, hour, hours, ghanta, ghante, hr, hrs")
    private val dayWords = set("दिन, दिनों, day, days, din")
    private val weekWords = set("हफ्ता, हफ्ते, सप्ताह, week, weeks, hafte")
    private val afterWords = set("बाद, में, के बाद, baad, bad, after, later, mein, me")
    private val oClock = set("बजे, बज, बजकर, बजके, बजा, baje, baj, o'clock, oclock, बजने")
    private val minuteJoin = set("मिनट, मिनिट, minute, minutes")
    private val today = set("आज, aaj, today, आज ही")
    private val tomorrow = set("कल, kal, tomorrow, आने वाला कल, आनेवाले कल")
    private val dayAfter = set("परसों, परसो, parson, parso, day after tomorrow")
    private val yesterdayWords = set("yesterday, बीता कल")
    private val now0 = set("अभी, abhi, now, तुरंत")
    private val morning = set("सुबह, सवेरे, सुबह सुबह, प्रातः, subah, subha, morning, am, a.m, सवेरा")
    private val noon = set("दोपहर, दुपहर, dopahar, dopehar, noon, afternoon")
    private val evening = set("शाम, सायं, saam, shaam, sham, evening, pm, p.m")
    private val night = set("रात, रात्रि, raat, rat, night, tonight")
    private val daily = set("रोज, रोज़, रोजाना, रोज़ाना, प्रतिदिन, हर दिन, हररोज, daily, roz, roj, rozana, every day, everyday, नित्य")
    private val every = set("हर, प्रत्येक, har, every, each")
    private val next = set("अगले, अगला, अगली, आने वाले, आने वाला, आनेवाले, agle, agla, next, coming")
    private val thisW = set("इस, इसी, is, this")
    private val dateWord = set("तारीख, तारीख़, तारीखको, दिनांक, tarikh, date")
    private val pastMarkers = set("था, थी, थे, गया, गई, गए, बीता, थीं, tha, thi, was, gaya")
    private val fromWord = set("से, se, from")
    private val monthNames: Map<String, Int> = buildMap {
        listOf(
            "जनवरी, january, jan", "फरवरी, फ़रवरी, february, feb", "मार्च, march, mar", "अप्रैल, अप्रेल, april, apr",
            "मई, may", "जून, june, jun", "जुलाई, july, jul", "अगस्त, august, aug", "सितंबर, सितम्बर, september, sep, sept",
            "अक्टूबर, अक्तूबर, october, oct", "नवंबर, नवम्बर, november, nov", "दिसंबर, दिसम्बर, december, dec",
        ).forEachIndexed { idx, forms -> forms.split(',').forEach { put(k(it.trim()), idx + 1) } }
    }
    private val weekdays: Map<String, DayOfWeek> = buildMap {
        mapOf(
            DayOfWeek.MONDAY to "सोमवार, सोम, monday, somvar, somwar",
            DayOfWeek.TUESDAY to "मंगलवार, मंगल, tuesday, mangalvar, mangalwar",
            DayOfWeek.WEDNESDAY to "बुधवार, बुध, wednesday, budhvar, budhwar",
            DayOfWeek.THURSDAY to "गुरुवार, गुरूवार, बृहस्पतिवार, वीरवार, thursday, guruvar, guruwar, veervar",
            DayOfWeek.FRIDAY to "शुक्रवार, शुक्र, friday, shukravar, shukrawar",
            DayOfWeek.SATURDAY to "शनिवार, शनि, saturday, shanivar, shaniwar",
            DayOfWeek.SUNDAY to "रविवार, इतवार, रवि, sunday, ravivar, raviwar, itwar",
        ).forEach { (d, forms) -> forms.split(',').forEach { put(k(it.trim()), d) } }
    }
    private val ordinalDay: Map<String, Int> = buildMap {
        listOf("पहली, पहला, first, 1st" to 1, "दूसरी, second, 2nd" to 2, "तीसरी, third, 3rd" to 3, "चौथी, fourth" to 4,
            "पांचवीं, पांचवी, fifth" to 5, "आखिरी, last" to -1)
            .forEach { (forms, v) -> forms.split(',').forEach { put(k(it.trim()), v) } }
    }

    fun isTimeWord(t: String): Boolean = t in minuteWords || t in secondWords || t in hourWords || t in oClock ||
        t in today || t in tomorrow || t in dayAfter || t in morning || t in noon || t in evening || t in night ||
        t in daily || weekdays.containsKey(t) || monthNames.containsKey(t) || t in dateWord

    /** Parses a duration ("पांच मिनट", "डेढ़ घंटे", "1 घंटा 30 मिनट", "आधा घंटा"). */
    fun parseDuration(tokens: List<String>): Pair<Duration, Set<Int>>? {
        var total = Duration.ZERO
        val used = HashSet<Int>()
        var i = 0
        var found = false
        while (i < tokens.size) {
            val t = tokens[i]
            // "आधा घंटा" / "आधे घंटे"
            val span = HindiNumbers.parseAt(tokens, i)
            val unitIdx = if (span != null) span.endExclusive else -1
            if (span != null && unitIdx < tokens.size) {
                val u = tokens[unitIdx]
                val seconds = when (u) {
                    in secondWords -> 1.0
                    in minuteWords -> 60.0
                    in hourWords -> 3600.0
                    in dayWords -> 86400.0
                    in weekWords -> 7 * 86400.0
                    else -> null
                }
                if (seconds != null) {
                    total = total.plusMillis((span.value * seconds * 1000).toLong())
                    for (j in span.start..unitIdx) used.add(j)
                    found = true
                    i = unitIdx + 1
                    continue
                }
            }
            if ((t in hourWords || t in minuteWords) && !found && i > 0 && tokens[i - 1] in set("एक, ek, a, one")) { i++; continue }
            i++
        }
        return if (found && !total.isZero) total to used else null
    }

    fun parse(tokens: List<String>): TimeExpression {
        val ref = now()
        val used = HashSet<Int>()
        var refersToPast = tokens.any { it in pastMarkers }

        // ---- relative offset: "दस मिनट बाद", "आधे घंटे में", "अभी से दो घंटे बाद", "तीन दिन बाद"
        val dur = parseDuration(tokens)
        var offset: Duration? = null
        var rawDuration: Duration? = null
        if (dur != null) {
            val lastIdx = dur.second.max()
            val after = tokens.getOrNull(lastIdx + 1)
            val after2 = tokens.getOrNull(lastIdx + 2)
            if ((after != null && after in afterWords) || (after != null && after in set("के") && after2 != null && after2 in afterWords)) {
                offset = dur.first
                used.addAll(dur.second); used.add(lastIdx + 1); if (after !in afterWords) used.add(lastIdx + 2)
            } else {
                rawDuration = dur.first
                used.addAll(dur.second)
            }
            // "अभी से" / "आज से"
            for (i in tokens.indices) if (tokens[i] in now0 && tokens.getOrNull(i + 1) in fromWord) { used.add(i); used.add(i + 1) }
        }

        // ---- day words
        var date: LocalDate? = null
        var explicitToday = false
        var recurrence: Recurrence? = null
        for (i in tokens.indices) {
            val t = tokens[i]
            when {
                t in today -> {
                    if (tokens.getOrNull(i + 1) in fromWord) { used.add(i); used.add(i + 1); continue }
                    explicitToday = true; date = ref.toLocalDate(); used.add(i)
                }
                t in tomorrow -> {
                    date = if (refersToPast) ref.toLocalDate().minusDays(1) else ref.toLocalDate().plusDays(1)
                    used.add(i)
                }
                t in yesterdayWords -> { date = ref.toLocalDate().minusDays(1); refersToPast = true; used.add(i) }
                t in dayAfter -> { date = ref.toLocalDate().plusDays(2); used.add(i) }
                t in daily -> { recurrence = Recurrence.Daily; used.add(i) }
                weekdays.containsKey(t) -> {
                    val dow = weekdays.getValue(t)
                    val prev = tokens.getOrNull(i - 1)
                    used.add(i)
                    if (prev != null && prev in every) {
                        used.add(i - 1)
                        val existing = (recurrence as? Recurrence.Weekly)?.days ?: emptySet()
                        recurrence = Recurrence.Weekly(existing + dow)
                    } else if (recurrence is Recurrence.Weekly && prev != null && prev in set("और, aur, and")) {
                        recurrence = Recurrence.Weekly((recurrence as Recurrence.Weekly).days + dow)
                    } else {
                        if (prev != null && (prev in next || prev in thisW)) used.add(i - 1)
                        val strictlyAfter = prev != null && prev in next
                        val coming = ref.toLocalDate().with(TemporalAdjusters.next(dow))
                        val nextMonday = ref.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                        date = if (strictlyAfter) (if (coming.isBefore(nextMonday)) coming.plusWeeks(1) else coming)
                        else ref.toLocalDate().with(TemporalAdjusters.nextOrSame(dow))
                    }
                }
                t in every && i + 1 < tokens.size && tokens[i + 1] in dayWords -> {
                    recurrence = Recurrence.Daily; used.add(i); used.add(i + 1)
                }
            }
        }
        // "हर महीने की पहली तारीख", "15 तारीख", "15 जनवरी"
        for (i in tokens.indices) {
            val t = tokens[i]
            if (t in dateWord) {
                val prev = tokens.getOrNull(i - 1)
                val dom: Int? = prev?.let { p -> ordinalDay[p] ?: HindiNumbers.parseAt(tokens, i - 1)?.takeIf { it.endExclusive == i }?.asLong?.toInt() }
                    ?: (if (i >= 2) HindiNumbers.findAll(tokens.subList(0, i)).lastOrNull()?.takeIf { it.endExclusive == i }?.asLong?.toInt() else null)
                if (dom != null && dom in 1..31 || dom == -1) {
                    used.add(i); if (i - 1 >= 0) used.add(i - 1)
                    val monthly = tokens.any { it in set("हर, every, har") } && tokens.any { it in set("महीने, महीना, month, mahine") }
                    if (monthly) {
                        recurrence = Recurrence.MonthlyOnDay(if (dom == -1) 31 else dom!!)
                        tokens.forEachIndexed { idx, s -> if (s in set("हर, every, har, महीने, महीना, month, mahine, की, के")) used.add(idx) }
                    } else if (dom != -1) {
                        var d = ref.toLocalDate().withDayOfMonth(minOf(dom!!, ref.toLocalDate().lengthOfMonth()))
                        if (d.isBefore(ref.toLocalDate())) d = d.plusMonths(1).let { it.withDayOfMonth(minOf(dom, it.lengthOfMonth())) }
                        date = d
                    }
                }
            }
            monthNames[t]?.let { month ->
                val span = HindiNumbers.findAll(tokens).lastOrNull { it.endExclusive == i }
                val dom = span?.asLong?.toInt()
                if (dom != null && dom in 1..31) {
                    var year = ref.year
                    val nextNum = HindiNumbers.parseAt(tokens, i + 1)
                    if (nextNum != null && nextNum.value in 2000.0..2100.0) { year = nextNum.asLong.toInt(); for (j in nextNum.start until nextNum.endExclusive) used.add(j) }
                    var d = runCatching { LocalDate.of(year, month, minOf(dom, java.time.YearMonth.of(year, month).lengthOfMonth())) }.getOrNull()
                    if (d != null && nextNum == null && d.isBefore(ref.toLocalDate())) d = d.plusYears(1)
                    if (d != null) { date = d; for (j in span!!.start..i) used.add(j) }
                }
            }
        }

        // ---- day part
        var dayPart: DayPart? = null
        for (i in tokens.indices) {
            val t = tokens[i]
            val dp = when (t) {
                in morning -> DayPart.MORNING
                in noon -> if (t in set("afternoon")) DayPart.AFTERNOON else DayPart.NOON
                in evening -> DayPart.EVENING
                in night -> DayPart.NIGHT
                else -> null
            }
            if (dp != null) {
                dayPart = dp; used.add(i)
                if (tokens.getOrNull(i + 1) in set("को, ko, के, में")) used.add(i + 1)
            }
        }
        if (tokens.any { it in set("tonight") }) { dayPart = DayPart.NIGHT; if (date == null) date = ref.toLocalDate() }

        // ---- clock time: "सात बजे", "साढ़े सात बजे", "7:30", "सात बजकर पंद्रह मिनट", "पौने आठ"
        var clock: LocalTime? = null
        var hourWasAmbiguous = false
        for (i in tokens.indices) {
            val t = tokens[i]
            if (t.contains(':')) {
                val parts = t.split(':')
                val h = parts[0].toIntOrNull(); val m = parts.getOrNull(1)?.toIntOrNull()
                if (h != null && m != null && h in 0..23 && m in 0..59) {
                    clock = LocalTime.of(h, m); hourWasAmbiguous = h in 1..12; used.add(i)
                    if (tokens.getOrNull(i + 1) in oClock) used.add(i + 1)
                }
            }
        }
        if (clock == null) {
            for (i in tokens.indices) {
                if (tokens[i] !in oClock) continue
                // number immediately before बजे
                val span = HindiNumbers.findAll(tokens).lastOrNull { it.endExclusive == i } ?: continue
                val v = span.value
                if (v < 0 || v > 24.0) continue
                var hour = Math.floor(v).toInt()
                var minute = Math.round((v - hour) * 60).toInt()
                // "सात बजकर पंद्रह मिनट"
                val after = HindiNumbers.parseAt(tokens, i + 1)
                if (after != null && tokens[i] in set("बजकर, बजके") && after.value in 0.0..59.0) {
                    minute = after.asLong.toInt()
                    for (j in after.start until after.endExclusive) used.add(j)
                    if (tokens.getOrNull(after.endExclusive) in minuteJoin) used.add(after.endExclusive)
                }
                if (hour == 24) hour = 0
                clock = LocalTime.of(hour % 24, minute.coerceIn(0, 59))
                hourWasAmbiguous = hour in 1..12
                for (j in span.start..i) used.add(j)
                if (tokens.getOrNull(i + 1) in set("का, की, के, को")) used.add(i + 1)
                break
            }
        }
        // "साढ़े सात" / "सवा छह" / "पौने नौ" without बजे, in a scheduling context
        if (clock == null) {
            for (span in HindiNumbers.findAll(tokens)) {
                if (!span.hasFractionPrefix || span.value > 12.9) continue
                val nextTok = tokens.getOrNull(span.endExclusive)
                if (nextTok != null && (nextTok in minuteWords || nextTok in hourWords || nextTok in secondWords)) continue
                val hour = Math.floor(span.value).toInt(); val minute = Math.round((span.value - hour) * 60).toInt()
                clock = LocalTime.of(hour % 24, minute); hourWasAmbiguous = hour in 1..12
                for (j in span.start until span.endExclusive) used.add(j)
                break
            }
        }

        // ---- assemble
        if (offset != null) {
            val dt = ref.plus(offset)
            return TimeExpression(dateTime = dt, duration = offset, isRelativeOffset = true, recurrence = recurrence,
                consumed = used, refersToPast = refersToPast)
        }

        var amPm: Pair<LocalDateTime, LocalDateTime>? = null
        var dateTime: LocalDateTime? = null
        var isPast = false
        var dpDefaulted = false
        if (clock != null) {
            var c = clock
            if (dayPart != null && hourWasAmbiguous) {
                c = applyDayPart(c, dayPart)
                hourWasAmbiguous = false
            }
            val baseDate = date ?: ref.toLocalDate()
            if (hourWasAmbiguous) {
                val am = LocalTime.of(c.hour % 12, c.minute)
                val pm = LocalTime.of(c.hour % 12 + 12, c.minute)
                var a = LocalDateTime.of(baseDate, am)
                var p = LocalDateTime.of(baseDate, pm)
                if (date == null) {
                    if (!a.isAfter(ref)) a = a.plusDays(1)
                    if (!p.isAfter(ref)) p = p.plusDays(1)
                }
                // Recurring schedules and explicit dates keep both options for the user to choose.
                amPm = a to p // morning option first, as people say "सुबह या शाम"
            } else {
                dateTime = LocalDateTime.of(baseDate, c)
                if (!dateTime.isAfter(ref) && recurrence == null) {
                    if (date == null) dateTime = dateTime.plusDays(1)
                    else if (!refersToPast) isPast = true
                }
            }
        } else if (dayPart != null) {
            // Only a part of the day: use a conventional default and say so in the response.
            val c = when (dayPart) {
                DayPart.MORNING -> LocalTime.of(8, 0)
                DayPart.NOON -> LocalTime.of(13, 0)
                DayPart.AFTERNOON -> LocalTime.of(15, 0)
                DayPart.EVENING -> LocalTime.of(18, 0)
                DayPart.NIGHT -> LocalTime.of(21, 0)
            }
            dpDefaulted = true
            val baseDate = date ?: ref.toLocalDate()
            dateTime = LocalDateTime.of(baseDate, c)
            if (!dateTime.isAfter(ref) && recurrence == null) {
                if (date == null) {
                    // "शाम को" said at 19:00 → still this evening is gone; move to next day
                    dateTime = dateTime.plusDays(1)
                } else isPast = true
            }
        }
        // Recurring schedule without a clock time: conventional 9 AM, stated in the reply.
        if (recurrence != null && clock == null && dayPart == null) {
            dateTime = LocalDateTime.of(date ?: ref.toLocalDate(), LocalTime.of(9, 0)); dpDefaulted = true
        }
        // First occurrence of a recurring schedule must be in the future and on a valid day.
        if (recurrence != null && dateTime != null) {
            dateTime = nextOccurrence(dateTime.toLocalTime(), recurrence, ref, dateTime.toLocalDate())
            isPast = false
        }
        if (explicitToday && dateTime != null && dateTime.toLocalDate() != ref.toLocalDate() && clock != null && recurrence == null) {
            dateTime = LocalDateTime.of(ref.toLocalDate(), dateTime.toLocalTime()); isPast = !dateTime.isAfter(ref)
        }
        if (tokens.any { it in now0 } && dateTime == null && clock == null && date == null && rawDuration == null) {
            // "अभी" alone means now.
        }

        return TimeExpression(
            dateTime = dateTime,
            date = if (dateTime == null && amPm == null) date else null,
            clock = clock,
            duration = rawDuration,
            dayPart = dayPart,
            dayPartDefaulted = dpDefaulted,
            recurrence = recurrence,
            amPmOptions = amPm,
            isInPast = isPast,
            refersToPast = refersToPast,
            consumed = used,
        )
    }

    private fun applyDayPart(c: LocalTime, dp: DayPart): LocalTime {
        val h = c.hour % 12
        val hour = when (dp) {
            DayPart.MORNING -> if (c.hour == 12) 0 else h            // सुबह 12 is unusual; treat as midnight
            DayPart.NOON -> if (h in 1..4 || h == 0) h + 12 else h   // दोपहर 12/1/2/3 → PM; दोपहर 11 → 11
            DayPart.AFTERNOON -> h + 12
            DayPart.EVENING -> h + 12
            DayPart.NIGHT -> when (h) { 0 -> 0; in 1..4 -> h; else -> h + 12 } // रात 1 बजे → 01:00, रात 9 → 21:00
        }
        return LocalTime.of(hour % 24, c.minute)
    }

    /** Spoken Hindi form of a moment relative to now, e.g. "कल सुबह 7:00 बजे". */
    fun describe(dt: LocalDateTime): String {
        val ref = now().toLocalDate()
        val day = when (dt.toLocalDate()) {
            ref -> "आज"
            ref.plusDays(1) -> "कल"
            ref.plusDays(2) -> "परसों"
            else -> "${dt.dayOfMonth} ${MONTHS_HI[dt.monthValue - 1]}"
        }
        return "$day ${describeClock(dt.toLocalTime())}"
    }

    companion object {
        val MONTHS_HI = listOf("जनवरी", "फरवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर")
        val DAYS_HI = mapOf(
            DayOfWeek.MONDAY to "सोमवार", DayOfWeek.TUESDAY to "मंगलवार", DayOfWeek.WEDNESDAY to "बुधवार",
            DayOfWeek.THURSDAY to "गुरुवार", DayOfWeek.FRIDAY to "शुक्रवार", DayOfWeek.SATURDAY to "शनिवार", DayOfWeek.SUNDAY to "रविवार",
        )

        /** Next moment strictly after [after] at [time] that satisfies [rule], starting from [from]. */
        fun nextOccurrence(time: LocalTime, rule: Recurrence, after: LocalDateTime, from: LocalDate = after.toLocalDate()): LocalDateTime {
            var d = if (from.isBefore(after.toLocalDate())) after.toLocalDate() else from
            repeat(400) {
                val ok = when (rule) {
                    Recurrence.Daily -> true
                    is Recurrence.Weekly -> d.dayOfWeek in rule.days
                    is Recurrence.MonthlyOnDay -> d.dayOfMonth == minOf(rule.dayOfMonth, d.lengthOfMonth())
                }
                val candidate = LocalDateTime.of(d, time)
                if (ok && candidate.isAfter(after)) return candidate
                d = d.plusDays(1)
            }
            return LocalDateTime.of(after.toLocalDate().plusDays(1), time)
        }

        fun dayPartOf(t: LocalTime): String = when (t.hour) {
            in 4..11 -> "सुबह"
            in 12..15 -> "दोपहर"
            in 16..19 -> "शाम"
            else -> "रात"
        }

        fun describeClock(t: LocalTime): String {
            val h12 = if (t.hour % 12 == 0) 12 else t.hour % 12
            val time = when (t.minute) {
                0 -> "$h12 बजे"
                15 -> "सवा $h12 बजे"
                30 -> when (h12) { 1 -> "डेढ़ बजे"; 2 -> "ढाई बजे"; else -> "साढ़े $h12 बजे" }
                45 -> "पौने ${if (h12 == 12) 1 else h12 + 1} बजे"
                else -> "$h12 बजकर ${t.minute} मिनट"
            }
            return "${dayPartOf(t)} $time"
        }

        fun describeDuration(d: Duration): String {
            val total = d.seconds
            val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
            val parts = ArrayList<String>()
            if (h > 0) parts.add("$h घंटे")
            if (m > 0) parts.add("$m मिनट")
            if (s > 0 && h == 0L) parts.add("$s सेकंड")
            return if (parts.isEmpty()) "0 सेकंड" else parts.joinToString(" ")
        }
    }
}
