package app.sahayak.ui
import org.junit.Test
import org.junit.Assert.*
import kotlinx.coroutines.*
import app.sahayak.engine.AssistantEngine
import app.sahayak.engine.intent.Everyday
import java.time.LocalDate
class CP44Test {
 @Test fun monday() {
    val engine=AssistantEngine({java.time.LocalDateTime.now()},{0L})
    for(q in listOf("चौदह दिसंबर दो हज़ार छब्बीस को कौन सा दिन है","चौदा दिसम्बर दो हजार छब्बीस को कोन सा दिन है","१४ दिसंबर २०२६ को कौनसा वार है")) {
      val fixed=requireNotNull(Guard.calendar(q))
      assertEquals("14/12/2026 को कौन सा वार पड़ेगा",fixed)
      val parsed=engine.recognize(fixed)
      assertEquals("CALENDAR_DAY",parsed.intent.name)
      assertTrue(Everyday.answer(parsed.intent,"2026 12 14",LocalDate.now())!!.contains("सोमवार"))
      assertFalse(Guard.allows(q,"NAVIGATE"))
    }
 }
 @Test fun damaged() {
    for(q in listOf("चौदह","चौदह जाना कौन सा दिन है","चौदह दिसंबर जाने का रास्ता","दो हजार छब्बीस जाना है","चौदा जाने का रास्ता कौनसा दिन","14/12/2026 रास्ता","चौदह दिसम्बर कोनसा वार")) {
       assertFalse(q,Guard.allows(q,"NAVIGATE"))
       assertTrue(Guard.conflict(q,"NAVIGATE","NAVIGATE"))
    }
    assertNull(Guard.calendar("इकतीस फरवरी 2026 को कौन सा दिन है"))
    assertNull(Guard.calendar("चौदह दिसंबर 2026 को कॉल करो"))
 }
 @Test fun travel() {
    for(q in listOf("जयपुर रेलवे स्टेशन का रास्ता दिखाओ","रास्ता दिखाओ आगरा","दिल्ली जाना है","navigate to Jaipur","घर जाने का रास्ता दिखाओ")) assertTrue(q,Guard.allows(q,"NAVIGATE"))
    assertTrue(Guard.allows("पास में अस्पताल खोजो","FIND_NEARBY"))
 }
 @Test fun declined() = runBlocking { assertNull(sampleBytes(false){error("mic")}) }
 @Test fun interrupted() = runBlocking {
    lateinit var raw:ByteArray
    val job=launch(start=CoroutineStart.UNDISPATCHED) {
        sampleBytes(true){raw=it;it.fill(11);awaitCancellation()}
        fail("unexpected export")
    }
    job.cancelAndJoin()
    assertTrue(raw.all{it==0.toByte()})
 }
 @Test fun complete() = runBlocking {
    lateinit var raw:ByteArray
    val wav=sampleBytes(true){raw=it;it.fill(9)}!!
    assertEquals(192044,wav.size)
    assertEquals(9,wav.last().toInt())
    assertTrue(raw.all{it==0.toByte()})
 }
}
