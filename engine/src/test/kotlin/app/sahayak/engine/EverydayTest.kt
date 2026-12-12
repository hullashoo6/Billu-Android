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
