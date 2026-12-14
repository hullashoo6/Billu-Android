package app.sahayak.ui
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*
class Probe {
 @Test fun isolated() {
    val i=InstrumentationRegistry.getInstrumentation()
    val base=i.targetContext
    val file=java.io.File(base.cacheDir,"probe-"+java.util.UUID.randomUUID()+".db")
    val isolated=object:android.content.ContextWrapper(base){
        override fun getDatabasePath(name:String)=file
    }
    fun openTest():app.sahayak.data.AssistantDatabase {
        val db=app.sahayak.data.AssistantDatabase(isolated)
        check(db.writableDatabase.path==file.absolutePath)
        return db
    }
    try {
        openTest().use { db ->
            val h=app.sahayak.data.HistoryRepository(db)
            val n=app.sahayak.data.NotesRepository(db)
            repeat(200){ j ->
                val id=n.add("नमूना $j",j.toLong())
                check(n.last()?.id==id && n.last()?.text=="नमूना $j")
                check(n.delete(id)==1 && n.last()==null)
                h.add("TEST$j","OK",j.toLong())
                check(h.recent().first().first=="TEST$j")
            }
        }
        openTest().use { db ->
            val h=app.sahayak.data.HistoryRepository(db)
            check(h.recent().size==100 && h.recent().last().first=="TEST100")
            h.clear()
            check(h.recent().isEmpty())
        }
    } finally { android.database.sqlite.SQLiteDatabase.deleteDatabase(file) }
    val voice=app.sahayak.speech.NeuralVoice(base)
    val loader=voice.javaClass.getDeclaredMethod("load").apply{isAccessible=true}
    val tts=loader.invoke(voice) as com.k2fsa.sherpa.onnx.OfflineTts
    val pcm=tts.generate("नमस्ते",0,1f).samples
    check(pcm.size>1000 && pcm.any { kotlin.math.abs(it)>0.001f })
    voice.release()
    check(!Guard.allows("फोन मत लगाना","CALL_CONTACT"))
    check(!Guard.allows("बिल्लू सात बजे अलार्म लगाओ","YOUTUBE_SEARCH"))
    check(!Guard.allows("फेसबुक ऐप फोन से निकाल दो","OPEN_APP"))
    check(!Guard.allows("20/12/2026 ko kaun sa din padega","CALL_CONTACT"))
    check(Guard.allows("माँ को कॉल कर दो ना","CALL_CONTACT"))
    check(Guard.allows("रीना को एक बार घंटी मारो","CALL_CONTACT"))
    val engine=app.sahayak.engine.AssistantEngine({ java.time.LocalDateTime.now() }, { 0L })
    val spoken=Guard.calendar(engine.stripWakeWord("बिल्लू बीस दिसंबर दो हज़ार छब्बीस को कौन सा दिन है").trim())
    check(spoken=="20/12/2026 को कौन सा वार पड़ेगा")
    val parsed=engine.recognize(requireNotNull(spoken))
    check(parsed.intent.name=="CALENDAR_DAY")
    check(app.sahayak.engine.intent.Everyday.answer(parsed.intent,"2026 12 20",java.time.LocalDate.now())?.contains("रविवार")==true)
    check(Guard.calendar("इकतीस फरवरी 2026 को कौन सा दिन है")==null)
    check(Guard.calendar("बीस दिसंबर २०२६ को कौन सा वार है") == spoken)
    check(Guard.calendar("बीस दिसंबर 2026 को कॉल करो")==null)
    val brain=NanoV5(i.targetContext)
    val rows=i.context.assets.open("cases.tsv").bufferedReader().use { it.readLines() }
    assertEquals(400,rows.size)
    val result=rows.map {
        val (id,expected,text)=it.split('\t')
        val start=System.nanoTime()
        val answer=brain.predict(text)
        val micros=(System.nanoTime()-start)/1000
        assertTrue(answer.contains("/"))
        val raw=answer.substringBefore("/")
        val q=engine.stripWakeWord(text).trim()
        val fixed=Guard.calendar(q)
        val native=engine.recognize(fixed?:q)
        val allowed=Guard.allows(q,raw)
        val policy=if(fixed!=null && native.intent.name=="CALENDAR_DAY") "CALENDAR_DAY" else if(native.recognized && Guard.conflict(q,raw,native.intent.name)) "HOLD" else if(!allowed) "HOLD" else raw
        "$id\t$expected\t$answer\t$micros\t${native.intent.name}\t$policy"
    }
    i.targetContext.cacheDir.resolve("cp43.tsv").writeText(result.joinToString("\n"))
 }
}
