package app.sahayak.ui
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class ActivationTest {
    @Test fun selectiveDecode(){
        for(s in listOf("चौदह दिसंबर दो हज़ार छब्बीस को कौन सा दिन हैं","सात और पाँच कितने होते हैं","बैटरी कितनी बची है")){
            assertNotNull(Guard.quickQuestion(s));assertFalse(Guard.needsSecondPass(s))
        }
        for(s in listOf("बैठी कितनी बची है","बीस दिसंबर दो हज़ार छब्बीस को कौन सा देन है"))assertTrue(Guard.needsSecondPass(s))
        for(s in listOf("माँ को कॉल करो","बत्ती जला दो","बैटरी कितनी बची है और फोन करो","")){
            assertNull(Guard.quickQuestion(s))
        }
        assertFalse(Guard.needsSecondPass("बत्ती जला दो"))
    }
    @Test fun spokenMath() {
        var now=10000L; val engine=app.sahayak.engine.AssistantEngine({java.time.LocalDateTime.now()},{now})
        for(t in listOf("सात और पाँच कितने होते हैं","सात और पांच कितने होते है","७ और ५ कितने होते हैं")){
            now+=5000; val q=requireNotNull(Guard.spokenSum(t))
            val parsed=engine.recognize(q)
            assertEquals("CALCULATE",parsed.intent.name)
            assertTrue((engine.processStep(q).actions.single() as app.sahayak.engine.Action.Execute).command.entities.calc.toString().contains("12"))
        }
        assertNull(Guard.spokenSum("सात और पांच को कॉल करो"))
        assertEquals("20/12/2026 को कौन सा वार पड़ेगा",Guard.calendar("बीस दिसंबर दो हज़ार छब्बीस को कौन सा दिन हैं"))
    }
    @Test fun brokenLoadAndRestart() {
        val f=File.createTempFile("billu","failed");f.delete()
        try {
            assertEquals("vosk",Activation(f).attempt { throw UnsatisfiedLinkError() }?:"vosk")
            assertEquals("vosk",Activation(f).attempt { fail("broken version retried");"bad" }?:"vosk")
        } finally {f.delete()}
    }
    @Test fun crashMarker() {
        val f=File.createTempFile("billu","failed")
        try {assertNull(Activation(f).attempt { fail("unsafe retry");"bad" })} finally {f.delete()}
    }
    @Test fun healthy() {
        val f=File.createTempFile("billu","failed");f.delete()
        repeat(2){assertEquals("ok",Activation(f).attempt{"ok"});assertFalse(f.exists())}
    }
}
