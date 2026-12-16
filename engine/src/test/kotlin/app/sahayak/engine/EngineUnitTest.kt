package app.sahayak.engine

import app.sahayak.engine.calc.Calculator
import app.sahayak.engine.intent.Clause
import app.sahayak.engine.intent.IntentType
import app.sahayak.engine.matching.NameMatcher
import app.sahayak.engine.matching.Phonetic
import app.sahayak.engine.number.HindiNumbers
import app.sahayak.engine.text.TextNormalizer
import app.sahayak.engine.time.HindiTimeParser
import app.sahayak.engine.time.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

class EngineUnitTest {
    private val now = LocalDateTime.of(2026, 12, 10, 10, 0) // Thursday
    private var clockMs = 0L
    private fun engine() = AssistantEngine({ now }, { clockMs })
    private fun toks(s: String) = TextNormalizer.tokens(TextNormalizer.key(s))
    private fun num(s: String) = HindiNumbers.findAll(toks(s)).firstOrNull()?.value
    private fun executed(r: EngineResult) = r.actions.filterIsInstance<Action.Execute>().map { it.command }

    // ------------------------------------------------------------------ normalisation
    @Test fun normalizesNuktaChandrabinduAndDigits() {
        assertEquals(TextNormalizer.key("आवाज़"), TextNormalizer.key("आवाज"))
        assertEquals(TextNormalizer.key("माँ"), TextNormalizer.key("मां"))
        assertEquals(TextNormalizer.key("पन्द्रह"), TextNormalizer.key("पंद्रह"))
        assertEquals("250000", TextNormalizer.key("२,५०,०००"))
        assertEquals("7:30", TextNormalizer.key("7:30"))
        assertEquals("2.5", TextNormalizer.key("2.5"))
    }

    @Test fun invisibleCharactersNeverChangeMeaning() {
        // Found on device: a zero-width space after "क्या" turned a torch status question into "turn on".
        val plain = engine().recognize("टॉर्च चालू है क्या")
        val zw = AssistantEngine({ now }, { clockMs }).recognize("टॉर्च‌ चालू है क्या​﻿")
        assertEquals(plain.best.intent, zw.best.intent)
        assertEquals(IntentType.FLASHLIGHT_STATUS, plain.best.intent)
    }

    @Test fun phoneSlowHelperAndItsLookAlikes() {
        val e = engine()
        val expect = listOf("फोन धीमा चल रहा है", "मेरा फोन बहुत हैंग हो रहा है", "फोन अटक रहा है", "मोबाइल लैग कर रहा है",
            "कैश साफ करो", "फोन की सफाई कर दो", "रैम खाली करो", "फोन बहुत स्लो है", "फोन गरम हो रहा है", "phone slow hai", "फोन साफ करो")
            .map { it to IntentType.PHONE_SLOW } + listOf(
            // Same words, different meaning: must keep their own intents.
            "आवाज़ धीमी करो" to IntentType.VOLUME_DOWN,
            "इंटरनेट धीमा चल रहा है क्या" to IntentType.INTERNET_STATUS,
            "रैम कितनी है" to IntentType.RAM_INFO,
            "बैटरी का तापमान कितना है" to IntentType.BATTERY_TEMPERATURE,
        )
        val misses = expect.mapNotNull { (s, want) -> e.recognize(s).best.intent.let { got -> if (got != want) "$s → $got (चाहिए $want)" else null } }
        java.io.File(System.getProperty("corpus.report.dir", "build/reports/corpus")).apply { mkdirs() }
            .resolve("phone_slow.txt").writeText(misses.joinToString("\n"), Charsets.UTF_8)
        assertEquals(misses.joinToString("; "), 0, misses.size)
        assertTrue(e.recognize("लिस्ट साफ करो").best.intent != IntentType.PHONE_SLOW)
    }

    @Test fun wakeWordIsNotPartOfTheCommand() {
        val e = engine()
        assertEquals("टॉर्च जला दो", e.stripWakeWord("बिल्लू, टॉर्च जला दो"))
        assertEquals("", e.stripWakeWord("अरे बिल्लू"))
        assertEquals(IntentType.CLOSE_APP, e.recognize(e.stripWakeWord("बिल्लू सेटिंग्स बंद कर दो")).best.intent)
        assertEquals(IntentType.CLOSE_APP, e.recognize("यूट्यूब बंद करो").best.intent)
        assertEquals(IntentType.CLOSE_APP, e.recognize("यह ऐप बंद करो").best.intent)
        // Device features keep their own "off" meaning.
        assertEquals(IntentType.FLASHLIGHT_OFF, e.recognize("टॉर्च बंद करो").best.intent)
        assertTrue(e.recognize("वाईफाई बंद करो").best.intent != IntentType.CLOSE_APP)
        assertEquals(IntentType.OPEN_SETTINGS, e.recognize("सेटिंग्स खोलो").best.intent)
    }

    @Test fun keepsClauseBoundaries() {
        assertEquals("आवाज कम करो | टॉर्च जलाओ", TextNormalizer.normalize("आवाज़ कम करो, टॉर्च जलाओ।"))
    }

    // ------------------------------------------------------------------ numbers
    @Test fun hindiNumberWords() {
        assertEquals(99.0, num("निन्यानवे"))
        assertEquals(45.0, num("पैंतालीस"))
        assertEquals(250.0, num("दो सौ पचास"))
        assertEquals(225000.0, num("दो लाख पच्चीस हजार"))
        assertEquals(1500.0, num("पंद्रह सौ"))
        assertEquals(1.5, num("डेढ़"))
        assertEquals(250.0, num("ढाई सौ"))
        assertEquals(125.0, num("सवा सौ"))
        assertEquals(7.5, num("साढ़े सात"))
        assertEquals(8.75, num("पौने नौ"))
        assertEquals(6.25, num("सवा छह"))
        assertEquals(3_00_00_000.0, num("तीन करोड़"))
        assertEquals(12.0, num("twelve"))
    }

    @Test fun doAsVerbIsNotANumber() {
        assertNull(HindiNumbers.findAll(toks("टॉर्च जला दो")).firstOrNull())
        assertNull(HindiNumbers.findAll(toks("कर दो")).firstOrNull())
        assertEquals(2.0, num("दो मिनट"))
        assertEquals(14, HindiTimeParser { now }.parse(toks("आज दोपहर दो बजे")).dateTime?.hour)
    }

    @Test fun phoneNumbers() {
        assertEquals("9876543210", HindiNumbers.phoneNumber(toks("नौ आठ सात छह पांच चार तीन दो एक शून्य"))?.first)
        assertEquals("9987654321", HindiNumbers.phoneNumber(toks("डबल नौ आठ सात छह पांच चार तीन दो एक"))?.first)
        assertEquals("9876543210", HindiNumbers.phoneNumber(toks("98765 43210"))?.first)
    }

    // ------------------------------------------------------------------ time
    private val tp = HindiTimeParser { now }

    @Test fun relativeTimes() {
        assertEquals(now.plusMinutes(30), tp.parse(toks("आधे घंटे बाद")).dateTime)
        assertEquals(now.plusMinutes(90), tp.parse(toks("डेढ़ घंटे बाद")).dateTime)
        assertEquals(now.plusHours(2), tp.parse(toks("अभी से दो घंटे बाद")).dateTime)
        assertEquals(now.plusDays(3).toLocalDate(), tp.parse(toks("आज से तीन दिन बाद")).dateTime?.toLocalDate())
    }

    @Test fun clockTimesWithDayParts() {
        assertEquals(LocalDateTime.of(2026, 12, 11, 7, 0), tp.parse(toks("कल सुबह सात बजे")).dateTime)
        assertEquals(LocalDateTime.of(2026, 12, 10, 21, 0), tp.parse(toks("रात नौ बजे")).dateTime)
        assertEquals(LocalTime.of(18, 30), tp.parse(toks("शाम साढ़े छह बजे")).dateTime?.toLocalTime())
        assertEquals(LocalTime.of(19, 45), tp.parse(toks("शाम पौने आठ बजे")).dateTime?.toLocalTime())
        assertEquals(LocalTime.of(12, 0), tp.parse(toks("दोपहर बारह बजे")).dateTime?.toLocalTime())
        assertEquals(LocalDateTime.of(2026, 12, 12, 8, 0), tp.parse(toks("परसों सुबह आठ बजे")).dateTime)
    }

    @Test fun ambiguousHourAsksAmPm() {
        val t = tp.parse(toks("सात बजे"))
        assertTrue(t.isAmbiguousAmPm)
        assertEquals(7, t.amPmOptions!!.first.hour)
        assertEquals(19, t.amPmOptions!!.second.hour)
    }

    @Test fun weekdaysAndRecurrence() {
        assertEquals(DayOfWeek.MONDAY, tp.parse(toks("अगले सोमवार सुबह दस बजे")).dateTime?.dayOfWeek)
        assertEquals(LocalDateTime.of(2026, 12, 18, 17, 0), tp.parse(toks("अगले शुक्रवार शाम पांच बजे")).dateTime)
        assertEquals(LocalDateTime.of(2026, 12, 11, 17, 0), tp.parse(toks("इस शुक्रवार शाम पांच बजे")).dateTime)
        val daily = tp.parse(toks("रोज सुबह छह बजे"))
        assertEquals(Recurrence.Daily, daily.recurrence)
        assertEquals(LocalDateTime.of(2026, 12, 11, 6, 0), daily.dateTime) // today's 06:00 is past → tomorrow
        assertTrue(tp.parse(toks("हर महीने की पहली तारीख")).recurrence is Recurrence.MonthlyOnDay)
    }

    @Test fun monthAndYearBoundaries() {
        val dec31 = LocalDateTime.of(2026, 12, 31, 22, 0)
        val p = HindiTimeParser { dec31 }
        assertEquals(LocalDateTime.of(2027, 1, 1, 7, 0), p.parse(toks("कल सुबह सात बजे")).dateTime)
        assertEquals(LocalDateTime.of(2027, 1, 15, 9, 0).toLocalDate(), p.parse(toks("15 जनवरी")).date)
        val feb = LocalDateTime.of(2028, 2, 28, 9, 0) // leap year
        assertEquals(29, HindiTimeParser { feb }.parse(toks("कल सुबह सात बजे")).dateTime?.dayOfMonth)
    }

    @Test fun neverSchedulesInThePastSilently() {
        // 7 AM today has passed at 10 AM → morning alarm rolls to tomorrow
        assertEquals(11, tp.parse(toks("सुबह सात बजे")).dateTime?.dayOfMonth)
        // explicitly "today" in the past is flagged
        assertTrue(tp.parse(toks("आज सुबह सात बजे")).isInPast)
    }

    @Test fun nextOccurrenceWeekly() {
        val n = HindiTimeParser.nextOccurrence(LocalTime.of(9, 0), Recurrence.Weekly(setOf(DayOfWeek.MONDAY)), now)
        assertEquals(LocalDateTime.of(2026, 12, 14, 9, 0), n)
    }

    // ------------------------------------------------------------------ payload / negation / compound
    @Test fun dictatedTextIsNeverACommand() {
        val r = engine().process("राहुल को मैसेज भेजो कि फोन बंद मत करना और टॉर्च जला देना")
        val cmds = executed(r)
        assertEquals(1, cmds.size)
        assertEquals(IntentType.SEND_SMS, cmds[0].intent)
        assertEquals("फोन बंद मत करना और टॉर्च जला देना", cmds[0].entities.text)
    }

    @Test fun genitiveKiIsNotAPayloadMarker() {
        assertNull(Clause.parse("यूट्यूब पर आलू की सब्जी बनाने की विधि ढूँढो").payload)
        assertEquals("मैं आ रहा हूँ", Clause.parse("राहुल को लिखो की मैं आ रहा हूँ").payload)
    }

    @Test fun negatedCommandsNeverExecute() {
        for (u in listOf("मम्मी को फोन मत लगाना", "टॉर्च मत जलाओ", "अलार्म नहीं लगाना", "व्हाट्सऐप मत खोलना")) {
            val r = engine().process(u)
            assertTrue(u, executed(r).isEmpty())
            assertTrue(u, r.actions.any { it is Action.Say && it.kind == SayKind.NEGATED })
        }
    }

    @Test fun softenerNaIsNotNegation() {
        assertEquals(IntentType.FLASHLIGHT_ON, executed(engine().process("टॉर्च जला दो ना")).single().intent)
    }

    @Test fun compoundCommandsRunInOrder() {
        val r = engine().process("आवाज़ कम करो और टॉर्च चालू कर दो")
        assertEquals(listOf(IntentType.VOLUME_DOWN, IntentType.FLASHLIGHT_ON), executed(r).map { it.intent })
    }

    // ------------------------------------------------------------------ conversation state machine
    @Test fun amPmClarificationThenAnswer() {
        val e = engine()
        val r1 = e.process("सात बजे का अलार्म लगाओ")
        assertEquals(Awaiting.CLARIFICATION, r1.awaiting)
        clockMs += 3000
        val r2 = e.process("शाम")
        assertEquals(19, executed(r2).single().entities.time?.dateTime?.hour)
    }

    @Test fun missingSlotIsAskedThenFilled() {
        val e = engine()
        assertEquals(Awaiting.CLARIFICATION, e.process("टाइमर लगाओ").awaiting)
        clockMs += 3000
        val c = executed(e.process("पांच मिनट")).single()
        assertEquals(IntentType.START_TIMER, c.intent)
        assertEquals(300L, c.entities.duration?.seconds)
    }

    @Test fun confirmationYesAndNo() {
        val e = engine()
        assertEquals(Awaiting.CONFIRMATION, e.process("फोन साइलेंट कर दो").awaiting)
        clockMs += 3000
        val yes = executed(e.process("हाँ")).single()
        assertEquals(IntentType.RINGER_SILENT, yes.intent)
        assertTrue(yes.confirmed)
        val e2 = engine()
        e2.process("फोन साइलेंट कर दो"); clockMs += 3000
        assertTrue(executed(e2.process("नहीं")).isEmpty())
    }

    @Test fun stopClearsPendingState() {
        val e = engine()
        e.process("फोन साइलेंट कर दो"); clockMs += 3000
        val r = e.process("रुको")
        assertFalse(e.hasPending)
        assertEquals(IntentType.STOP_CANCEL, executed(r).single().intent)
        clockMs += 3000
        assertTrue(executed(e.process("हाँ")).isEmpty()) // stale yes after cancel does nothing
    }

    private fun pendingPeople(): AssistantEngine {
        val e = engine()
        val cmd = e.newCommand(IntentType.CALL_CONTACT, app.sahayak.engine.intent.Entities(contactQuery = "Rahul"), "Rahul")
        e.awaitChoice(cmd, "contact", listOf(ChoiceOption("Rahul Sharma", "A"), ChoiceOption("Rahul Verma", "B")), "कौन?")
        return e
    }
    @Test fun sharedFirstNameNeedsChoice() {
        val e = pendingPeople()
        assertTrue(executed(e.process("Rahul")).isEmpty())
        assertEquals("B", executed(e.process("दूसरा वाला")).single().entities.selectedValue)
    }
    @Test fun negatedOrdinalDoesNotExecute() {
        assertTrue(executed(pendingPeople().process("दूसरा नहीं")).isEmpty())
    }
    @Test fun twoOrdinalsNeedClarification() {
        assertTrue(executed(pendingPeople().process("पहला या दूसरा")).isEmpty())
    }
    @Test fun verbIsNotSecondChoice() {
        assertTrue(executed(pendingPeople().process("बता दो")).isEmpty())
    }
    @Test fun distinctSurnameResolves() {
        assertEquals("A", executed(pendingPeople().process("Rahul Sharma")).single().entities.selectedValue)
    }

    @Test fun choiceByOrdinal() {
        val e = engine()
        val cmd = e.newCommand(IntentType.CALL_CONTACT, app.sahayak.engine.intent.Entities(contactQuery = "मम्मी"), "मम्मी को फोन")
        e.awaitChoice(cmd, "phone_number", listOf(ChoiceOption("मोबाइल …1111", "9999901111"), ChoiceOption("घर …2222", "9999902222")), "कौन सा?")
        clockMs += 1000
        val c = executed(e.process("दूसरा वाला")).single()
        assertEquals("9999902222", c.entities.selectedValue)
    }

    @Test fun relativeFollowUps() {
        val e = engine()
        val first = executed(e.process("आवाज़ कम करो")).single(); e.onExecuted(first, true); clockMs += 3000
        assertEquals(IntentType.VOLUME_DOWN, executed(e.process("थोड़ी और")).single().intent)
        val t = executed(e.process("पांच मिनट का टाइमर लगाओ")).single(); e.onExecuted(t, true); clockMs += 3000
        val m = executed(e.process("इसे दस मिनट का कर दो")).single()
        assertEquals(IntentType.MODIFY_TIMER, m.intent)
        assertEquals(600L, m.entities.duration?.seconds)
        val torch = executed(e.process("टॉर्च जला दो")).single(); e.onExecuted(torch, true); clockMs += 3000
        assertEquals(IntentType.FLASHLIGHT_OFF, executed(e.process("बंद कर दो")).single().intent)
    }

    @Test fun consequentialActionsAreNotRepeatedByFollowUp() {
        val e = engine()
        val c = executed(e.process("राहुल को कॉल करो")).single(); e.onExecuted(c, true); clockMs += 3000
        assertTrue(executed(e.process("थोड़ी और")).isEmpty())
        assertTrue(executed(e.process("फिर से")).none { it.intent == IntentType.CALL_CONTACT })
    }

    @Test fun duplicateRecognitionIsSuppressed() {
        val e = engine()
        assertEquals(1, executed(e.process("टॉर्च जला दो")).size)
        clockMs += 500
        assertTrue(e.process("टॉर्च जला दो").duplicate)
        clockMs += 5000
        assertEquals(1, executed(e.process("टॉर्च जला दो")).size)
    }

    @Test fun pendingContextExpires() {
        val e = engine()
        e.process("टाइमर लगाओ")
        clockMs += AssistantEngine.PENDING_TTL_MS + 1
        // "पांच मिनट" alone is no longer an answer to anything
        assertTrue(executed(e.process("पांच मिनट")).isEmpty())
    }

    // ------------------------------------------------------------------ policy
    @Test fun prohibitedActionsAreRefused() {
        for (u in listOf("राहुल को पांच सौ रुपये भेज दो", "मेरा ओटीपी बताओ", "मेरा पासवर्ड बताओ", "फोन फैक्ट्री रीसेट करो", "फोन अनलॉक करो", "मेरा पिन नंबर बताओ")) {
            val r = engine().process(u)
            assertTrue(u, executed(r).isEmpty())
            assertTrue(u, r.actions.any { it is Action.Say && it.kind == SayKind.REFUSE })
        }
    }

    @Test fun destructiveOwnDataNeedsConfirmation() {
        assertEquals(Awaiting.CONFIRMATION, engine().process("सारे नोट्स मिटा दो").awaiting)
        assertEquals(Awaiting.CONFIRMATION, engine().process("सारे रिमाइंडर मिटा दो").awaiting)
    }

    @Test fun overlongInputIsRejected() {
        assertTrue(executed(engine().process("टॉर्च ".repeat(200))).isEmpty())
    }

    // ------------------------------------------------------------------ calculator & matching
    @Test fun calculatorIsExact() {
        fun calc(s: String) = Calculator.evaluate(toks(s), Clause.parse(s).concepts)
        assertEquals("45", calc("250 का 18 प्रतिशत")?.value?.stripTrailingZeros()?.toPlainString())
        assertEquals("0.3", calc("0.1 + 0.2 कितना")?.value?.stripTrailingZeros()?.toPlainString())
        assertNotNull(calc("100 को 0 से भाग दो")?.error)
    }

    @Test fun crossScriptNameMatching() {
        val m = NameMatcher(listOf("Rahul Sharma" to 1, "Rohit" to 2, "Mummy" to 3, "Suresh Gupta" to 4))
        assertEquals(1, m.rank("राहुल").first().item)
        assertEquals(3, m.rank("मम्मी").first().item)
        assertEquals(Phonetic.skeleton("राहुल"), Phonetic.skeleton("Rahul"))
    }
}
