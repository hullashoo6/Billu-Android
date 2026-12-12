package app.sahayak.engine

import app.sahayak.engine.intent.Everyday
import app.sahayak.engine.intent.IntentType.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EverydayTest {
    private val day=LocalDate.of(2026,12,12)
    private fun engine()=AssistantEngine({day.atStartOfDay()},{0L})
    @Test fun routes() {
        val examples=mapOf(
            "अगला रिमाइंडर कब है" to NEXT_REMINDER,
            "लिस्ट में कितनी चीजें बाकी हैं" to LIST_PENDING_COUNT,
            "क्या क्या खरीद लिया" to LIST_PURCHASED,
            "खरीदारी की सूची नोट में रखो" to LIST_SNAPSHOT,
            "फोन कब से चालू है" to DEVICE_UPTIME,
            "टॉस करो" to FLIP_COIN,
            "पासा फेंको" to ROLL_DIE,
            "सात का पहाडा सुनाओ" to TABLE_OF,
            "लंदन में कितने बजे हैं" to WORLD_CLOCK,
            "दोहा में कितने बजे हैं" to WORLD_CLOCK,
            "अबू धाबी का टाइम बताओ" to WORLD_CLOCK,
            "मस्कट में अभी कितने बजे हैं" to WORLD_CLOCK,
            "45 मिनट बाद कितने बजेंगे" to TIME_AFTER,
            "आज से 45 दिन बाद कौन सी तारीख" to DATE_SHIFT,
            "15 अगस्त 1947 को कौन सा दिन था" to CALENDAR_DAY,
            "15 अगस्त 2000 से मेरी उम्र कितनी है" to AGE_ON_DATE,
            "दिवाली कितने दिन बाद" to FESTIVAL_DISTANCE,
            "900 रुपये का बिल 3 लोगों में बांटो" to BILL_SHARE,
            "500 रुपये पर 10 प्रतिशत टिप" to TIP_AMOUNT,
            "800 रुपये पर 25 प्रतिशत छूट के बाद कीमत" to DISCOUNT_PRICE,
            "2 एकड़ में कितने वर्ग मीटर" to AREA_UNITS,
            "मौसम" to WEATHER_SEARCH,
            "आज की खबरें" to NEWS_SEARCH,
            "रिकॉर्डिंग" to OPEN_RECORDER,
            "टाइमर फोटो" to TIMED_PHOTO,
            "स्लो मोशन वीडियो" to SLOW_VIDEO,
            "टाइम लैप्स वीडियो" to LAPSE_VIDEO,
            "गाना आगे बढ़ाओ" to MEDIA_FORWARD,
            "गाना पीछे करो" to MEDIA_BACK,
            "प्लेबैक बंद करो" to MEDIA_END,
            "आखिरी नोट में जोड़ो दूध" to APPEND_NOTE,
            "वीडियो" to RECORD_VIDEO,
            "रास्ता दिखाओ आगरा" to NAVIGATE,
            "शॉपिंग लिस्ट में दूध डालो" to ADD_TO_LIST,
            "शॉपिंग लिस्ट में दूध टिक करो" to CHECK_LIST_ITEM,
            "शॉपिंग लिस्ट सुनाओ" to SHOW_LIST,
        )
        for ((s,kind) in examples) {
            val a=engine().process(s).actions.filterIsInstance<Action.Execute>().singleOrNull()
            assertEquals(s,kind,a?.command?.intent)
        }
    }
    @Test fun openEndedYoutubeRequestsPreserveContent() {
        for ((s,title) in mapOf(
            "बिल्लू मेरा गाना चला दो" to "मेरा गाना",
            "billu crane pond chla do" to "crane pond",
            "billu youtube kholo aur kesariya chla do" to "kesariya",
            "यूट्यूब खोलो और बारिश की धुन चला दो" to "बारिश की धुन",
            "mujhe kal ho naa ho sunao" to "kal ho naa ho",
            "billu hanuman chalisa chla do" to "hanuman chalisa",
            "बिल्लू हनुमान चालिसा चला दो" to "हनुमान चालिसा",
            "बिल्लू यूट्यूब पर हनुमान चालीसा चला दो" to "हनुमान चालीसा",
            "Billu aarti lga do" to "aarti",
            "billu youtube pe kesariya chla do" to "kesariya",
            "बिल्लू हनुमान जी की आरती लगाओ" to "हनुमान जी की आरती",
            "shiv aarti lga do" to "shiv aarti",
            "play moonlight sonata on youtube" to "moonlight sonata",
            "गायत्री मंत्र सुनाओ" to "गायत्री मंत्र",
            "youtube pe kesariya remix chla do" to "kesariya remix",
            "यूट्यूब पर गणेश आरती लगा दो" to "गणेश आरती",
            "यूट्यूब पर मसाला डोसा बनाने की विधि चला दो" to "मसाला डोसा बनाने की विधि",
            "आरती लगा दो" to "आरती",
            "पिया बसेरा लगा दो" to "पिया बसेरा",
            "बिल्लू बारिश की आवाज़ वाला वीडियो चलाओ" to "बारिश की आवाज़ वाला वीडियो")) {
            val cmd = engine().process(s).actions.filterIsInstance<Action.Execute>().singleOrNull()?.command
            assertEquals(s, PLAY_MUSIC, cmd?.intent)
            assertEquals(s, title, cmd?.entities?.query)
        }
        for (s in listOf("माइक्रोफोन लगाओ", "माइक्रोफ़ोन लगाओ", "माइक चला दो", "phone lga do", "आरती को कॉल करो", "हनुमान चालीसा मत चलाओ", "आरती नहीं लगाओ", "यूट्यूब पर हनुमान चालीसा ढूँढो")) {
            assertFalse(s, engine().process(s).actions.filterIsInstance<Action.Execute>().any { it.command.intent == PLAY_MUSIC })
        }
    }

    @Test fun recoverClippedPlaybackAndChangeTasks() {
        val e = engine()
        fun only(s: String) = e.process(s).actions.filterIsInstance<Action.Execute>().single().command
        assertEquals(Awaiting.CLARIFICATION, e.process("बिल्लू चला दो").awaiting)
        assertEquals(FLASHLIGHT_ON, only("टॉर्च").intent)
        assertEquals(Awaiting.CLARIFICATION, e.process("chla do").awaiting)
        val ask = e.process("kesariya unplugged")
        assertTrue(ask.actions.none { it is Action.Execute })
        assertEquals(Awaiting.CONFIRMATION, ask.awaiting)
        val video = only("हाँ")
        assertEquals(PLAY_MUSIC, video.intent)
        assertEquals("kesariya unplugged", video.entities.query)
        e.process("चला दो")
        assertEquals(DEVICE_UPTIME, only("फोन कब से चालू है").intent)
        assertFalse(e.hasPending)
    }
    @Test fun fragmentsCannotSilentlyLeaveThePhone() {
        var clock = 0L
        val e = AssistantEngine({day.atStartOfDay()},{clock})
        for (s in listOf("नहीं", "cancel", "otp 123456", "माइक्रोफोन", "पासवर्ड", "अभी नहीं")) {
            e.process("चला दो")
            assertFalse(s, e.process(s).actions.any { it is Action.Execute && it.command.intent == PLAY_MUSIC })
            assertFalse(e.hasPending)
        }
        e.process("चला दो")
        clock += 21000
        assertNull(e.process("kesariya unplugged").awaiting)
        e.process("चला दो")
        e.process("kesariya unplugged")
        assertTrue(e.process("नहीं").actions.none { it is Action.Execute })
        assertFalse(e.hasPending)
    }
    @Test fun secondQuestionSurvivesAnswerToFirst() {
        val e = engine()
        val start = e.process("टाइमर लगाओ और अलार्म लगाओ")
        assertEquals(start.toString(), Awaiting.CLARIFICATION, start.awaiting)
        val next = e.process("पाँच मिनट")
        assertEquals(next.toString(), START_TIMER, next.actions.filterIsInstance<Action.Execute>().single().command.intent)
        assertEquals(next.toString(), Awaiting.CLARIFICATION, next.awaiting)
        assertTrue(e.hasPending)
        assertTrue(e.process("रद्द करो").actions.none { it is Action.Execute && it.command.intent == SET_ALARM })
        assertFalse(e.hasPending)
    }
    @Test fun dispatchWaitsForExternalChoiceAndCanBeCancelled() {
        val e = engine()
        fun begin() = e.processStep("बैटरी कितनी है और अभी कितने बजे हैं")
            .actions.filterIsInstance<Action.Execute>().single().command
        val first = begin()
        assertEquals("device.battery_level", first.intent.id)
        e.awaitConfirmation(first, "पक्का?")
        assertTrue(e.nextStep().actions.isEmpty())
        assertTrue(e.processStep("हाँ").actions.filterIsInstance<Action.Execute>().single().command.confirmed)
        assertEquals(CURRENT_TIME, e.nextStep().actions.filterIsInstance<Action.Execute>().single().command.intent)
        assertTrue(e.nextStep().actions.isEmpty())
        e.awaitConfirmation(begin(), "पक्का?")
        e.processStep("नहीं")
        assertTrue(e.nextStep().actions.isEmpty())
    }

    @Test fun staleQueueAndAmbiguousYesCannotRun() {
        var time = 0L
        val e = AssistantEngine({day.atStartOfDay()},{time})
        e.processStep("बैटरी कितनी है और अभी कितने बजे हैं")
        time += 91000
        assertTrue(e.nextStep().actions.isEmpty())
        e.processStep("पाँच मिनट")
        assertEquals("नहीं", e.bestHearing(listOf("हाँ","नहीं")))
        assertTrue(e.processStep("हाँ नहीं").actions.none { it is Action.Execute })
    }

    @Test fun preserveSpokenTitlesAndNegation() {
        val e = engine()
        assertEquals("बिल्लू केसरिया unplugged चला दो", e.bestHearing(listOf("केसरिया चला दो", "बिल्लू केसरिया unplugged चला दो")))
        assertEquals("हनुमान चालीसा चला दो", e.bestHearing(listOf("चला दो", "हनुमान चालीसा चला दो")))
        assertEquals("टॉर्च मत जलाओ", e.bestHearing(listOf("टॉर्च जलाओ", "टॉर्च मत जलाओ")))
    }

    @Test fun localAnswers() {
        assertTrue(Everyday.answer(TABLE_OF,"7.0",day)!!.contains("7 गुना 10, 70"))
        assertNull(Everyday.answer(TABLE_OF,"0",day))
        assertNull(Everyday.answer(TABLE_OF,"101",day))
        assertTrue(Everyday.answer(DATE_SHIFT,"45",day)!!.contains("26 जनवरी 2027"))
        assertTrue(Everyday.answer(CALENDAR_DAY,"1947 8 15",day)!!.contains("शुक्रवार"))
        assertTrue(Everyday.answer(AGE_ON_DATE,"2000 8 15",day)!!.contains("26 साल"))
        assertTrue(Everyday.answer(BILL_SHARE,"900 3",day)!!.contains("300"))
        assertTrue(Everyday.answer(TIP_AMOUNT,"500 10",day)!!.contains("550"))
        assertTrue(Everyday.answer(DISCOUNT_PRICE,"800 25",day)!!.contains("600"))
        assertNull(Everyday.answer(BILL_SHARE,"800 0",day))
        assertNull(Everyday.answer(AGE_ON_DATE,"2001 2 29",day))
    }
    @Test fun confirmations() {
        for (s in listOf("पांच मिनट","आखिरी नोट बदलो दवा लेना","शॉपिंग लिस्ट खाली करो")) {
            val e=engine()
            assertEquals(s,Awaiting.CONFIRMATION,e.process(s).awaiting)
            assertTrue(e.process("नहीं").actions.none { it is Action.Execute })
        }
        val e=engine()
        e.process("पांच मिनट")
        assertEquals(300L,(e.process("हाँ").actions.first() as Action.Execute).command.entities.duration?.seconds)
        val r=engine().process("हर दिन सुबह आठ बजे दवा लेना याद दिलाना")
        assertNotNull((r.actions.first() as Action.Execute).command.entities.time?.recurrence)
    }
}
