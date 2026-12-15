package app.sahayak.ui
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.io.File
import app.sahayak.speech.VoskModelHolder
import java.util.concurrent.*
class Names47 {
 @Test fun paired(){
    val ctx=InstrumentationRegistry.getInstrumentation().targetContext
    val report=File(ctx.cacheDir,"names47.tsv")
    val future=CompletableFuture<org.vosk.Model>()
    VoskModelHolder.acquire(ctx){ if(it==null)future.completeExceptionally(Exception("vosk")) else future.complete(it) }
    val model=future.get(90,TimeUnit.SECONDS)
    val voice=app.sahayak.speech.NeuralVoice(ctx)
    val loader=voice.javaClass.getDeclaredMethod("load").apply {isAccessible=true}
    val tts=loader.invoke(voice) as com.k2fsa.sherpa.onnx.OfflineTts
    val dir=File(ctx.cacheDir,"fixture47")
    val clips=dir.listFiles()?.filter{it.name.matches(Regex("sample[0-9]+[.]pcm"))}?.sortedBy{it.name}?:emptyList()
    val names=listOf("रीमा","सीमा","कमला","विकास","लक्ष्मी","शिवानी","पूजा","वंदना")
    report.writeText("")
    try {
     for(index in 0 until names.size+clips.size){
        val label=names.getOrNull(index)?:clips[index-names.size].name
        val pcm=if(index>=names.size)clips[index-names.size].readBytes() else {
          val wave=tts.generate(label+" को फोन लगाओ",0,1f)
          val samples=wave.samples
          val buf=ByteArray(2*(samples.size*16000L/wave.sampleRate).toInt())
          for(i in 0 until buf.size/2){
            val x=(samples[(i*wave.sampleRate.toLong()/16000).toInt()].coerceIn(-1f,1f)*32767).toInt()
            buf[i*2]=x.toByte();buf[i*2+1]=(x shr 8).toByte()
          }
          buf
        }
        val v=org.vosk.Recognizer(model,16000f).use { rec ->
            val out=mutableListOf<String>()
            if(rec.acceptWaveForm(pcm,pcm.size))out.add(org.json.JSONObject(rec.result).optString("text"))
            out.add(org.json.JSONObject(rec.finalResult).optString("text"))
            out.joinToString(" ").trim()
        }
        val h=VaaniFast.hear(ctx,pcm,pcm.size)?:""
        report.appendText(listOf(label,v,h).joinToString("\t")+"\n")
        pcm.fill(0)
     }
    } finally {voice.release();VoskModelHolder.release()}
 }
}