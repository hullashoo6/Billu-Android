package app.sahayak.ui
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import android.os.SystemClock
class Speed46 {
 @Test fun onDevice(){
    val ctx=InstrumentationRegistry.getInstrumentation().targetContext
    val report=File(ctx.cacheDir,"speed46.txt")
    report.writeText("supported="+VaaniFast.supported+"\n")
    check(VaaniFast.supported)
    val container=(ctx.applicationContext as app.sahayak.SahayakApplication).container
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
      for((index,q) in listOf("चौदह दिसंबर दो हजार छब्बीस को कौन सा दिन है","बैटरी कितनी बची है","बीस दिसंबर दो हजार छब्बीस को कौन सा दिन है","सात और पाँच कितने होते हैं").withIndex()){
        val wave=tts.generate(q,0,1f)
        val samples=wave.samples
        val pcm=ByteArray(2*(samples.size*16000L/wave.sampleRate).toInt())
        for(i in 0 until pcm.size/2){
           val x=(samples[(i*wave.sampleRate.toLong()/16000).toInt()].coerceIn(-1f,1f)*32767).toInt()
           pcm[i*2]=x.toByte();pcm[i*2+1]=(x shr 8).toByte()
        }
        val modes=if(index%2==0)listOf(false,true) else listOf(true,false)
        repeat(2){round->
          for(fast in if(round==0)modes else modes.reversed()){
            val start=SystemClock.elapsedRealtime()
            val heard=if(fast)VaaniFast.hear(ctx,pcm,pcm.size) else Vaani.standard(ctx,pcm,pcm.size)
            val ms=SystemClock.elapsedRealtime()-start
            val	result=evaluate(heard)
            report.appendText("$index\t$round\t$fast\t$ms\t$result\n")
          }
        }
        pcm.fill(0)
      }
    } finally {voice.release()}
 }
}
