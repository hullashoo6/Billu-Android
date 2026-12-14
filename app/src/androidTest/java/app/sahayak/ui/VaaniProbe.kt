package app.sahayak.ui
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import android.os.SystemClock
class VaaniProbe {
 @Test fun onDevice(){
    val ctx=InstrumentationRegistry.getInstrumentation().targetContext
    val guard=File(ctx.cacheDir,"simulation-"+java.util.UUID.randomUUID())
    val report=File(ctx.cacheDir,"v45.txt")
    report.writeText("")
    try {
        System.loadLibrary("billuvaani")
        val method=Vaani::class.java.getDeclaredMethod("decode",String::class.java,ByteArray::class.java,Int::class.javaPrimitiveType).apply{isAccessible=true}
        val failed=Activation(guard).attempt {
            val bad=method.invoke(Vaani,guard.path+".missing",ByteArray(32000),32000) as ByteArray?
            bad?.decodeToString()
        }?:"vosk"
        assertEquals("vosk",failed)
        assertTrue(guard.isFile)
        assertEquals("vosk",Activation(guard).attempt{error("retried")}?:"vosk")
        report.appendText("missing model fallback and restart marker passed\n")
    } finally {guard.delete()}
    val container=(ctx.applicationContext as app.sahayak.SahayakApplication).container
    val loaded=java.util.concurrent.CompletableFuture<org.vosk.Model?>()
    app.sahayak.speech.VoskModelHolder.acquire(ctx){loaded.complete(it)}
    val model=requireNotNull(loaded.get(30,java.util.concurrent.TimeUnit.SECONDS))
    fun evaluate(text:String?):String {
        if(text==null)return "abstained"
        val e=app.sahayak.engine.AssistantEngine({java.time.LocalDateTime.now()},{android.os.SystemClock.elapsedRealtime()})
        val fixed=Guard.calendar(text)?:Guard.spokenSum(text)?:text
        val act=e.processStep(fixed).actions.singleOrNull() as? app.sahayak.engine.Action.Execute?:return "no_single_action"
        val cmd=act.command
        if(cmd.intent.name !in listOf("CALCULATE","BATTERY_LEVEL","CALENDAR_DAY") || !Guard.allows(cmd.utterance,cmd.intent.name))return "held_"+cmd.intent.name
        val done=kotlinx.coroutines.runBlocking {
            container.executor.execute(cmd,app.sahayak.data.AssistantSettings())
        } as? app.sahayak.capabilities.Outcome.Done?:return "not_done"
        return cmd.intent.name+" "+done.result.status.name+" "+done.result.message
    }
    val voice=app.sahayak.speech.NeuralVoice(ctx)
    val loader=voice.javaClass.getDeclaredMethod("load").apply {isAccessible=true}
    val tts=loader.invoke(voice) as com.k2fsa.sherpa.onnx.OfflineTts
    val engine=app.sahayak.engine.AssistantEngine({java.time.LocalDateTime.now()},{0L})
    try {
      for(q in listOf("चौदह दिसंबर दो हजार छब्बीस को कौन सा दिन है","बैटरी कितनी बची है","बीस दिसंबर दो हजार छब्बीस को कौन सा दिन है","सात और पाँच कितने होते हैं")){
        val wave=tts.generate(q,0,1f)
        val samples=wave.samples
        val pcm=ByteArray(2*(samples.size*16000L/wave.sampleRate).toInt())
        for(i in 0 until pcm.size/2){
           val x=(samples[(i*wave.sampleRate.toLong()/16000).toInt()].coerceIn(-1f,1f)*32767).toInt()
           pcm[i*2]=x.toByte();pcm[i*2+1]=(x shr 8).toByte()
        }
        val t0=SystemClock.elapsedRealtime()
        val raw=org.vosk.Recognizer(model,16000f).use { rec ->
             rec.acceptWaveForm(pcm,pcm.size)
             org.json.JSONObject(rec.finalResult).optString("text")
        }
        report.appendText("Vosk "+(SystemClock.elapsedRealtime()-t0)+" ms "+raw+" -> "+evaluate(raw)+"\n")
        val t=SystemClock.elapsedRealtime()
        val second=Guard.needsSecondPass(raw)
        val heard=if(second)Vaani.hear(ctx,pcm,pcm.size) else Guard.quickQuestion(raw)?:raw
        val ms=SystemClock.elapsedRealtime()-t
        val goal=heard?.let{engine.recognize(Guard.calendar(it)?:Guard.spokenSum(it)?:it).intent.name}
        report.appendText("selective second=$second $ms ms $goal $heard -> "+evaluate(heard)+"\n")
      }
    } finally {voice.release();app.sahayak.speech.VoskModelHolder.release()}
    assertFalse(File(ctx.noBackupFilesDir,VaaniTransfer.NAME+".cp045.failed").exists())
 }
}
