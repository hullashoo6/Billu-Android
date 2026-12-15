package app.sahayak.ui

import android.media.AudioManager
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import app.sahayak.speech.VoskModelHolder
import java.util.concurrent.*

class Companion48Device {
 private val ctx get()=InstrumentationRegistry.getInstrumentation().targetContext
 @Test fun volumes(){
   val am=ctx.getSystemService(AudioManager::class.java)
   val streams=listOf(3,2,0,4,1,5)
   fun read()=streams.map { am.getStreamVolume(it) }
   val saved=read()
   val target=streams.map { am.getStreamMaxVolume(it) }
   val f=File(ctx.cacheDir,"levels48.txt")
   f.writeText("media ring call alarm system notification\nbefore=$saved target=$target\n")
   val device=(ctx.applicationContext as app.sahayak.SahayakApplication).container.device
   try{
     for(st in listOf(3,2,4,0))am.setStreamVolume(st,(am.getStreamMaxVolume(st)-2).coerceAtLeast(1),0)
     Thread.sleep(350)
     f.appendText("prepared="+read()+"\n")
     assertEquals(saved.last(),read().last())
     val result=device.maximumExceptNotifications()
     Thread.sleep(650)
     f.appendText("result="+read()+" complete="+result.complete+"\n")
     assertEquals(saved.last(),read().last())
     assertEquals(target.dropLast(1),read().dropLast(1))
     assertTrue(result.complete)
   }finally{
     for((i,st) in streams.withIndex()) if(am.getStreamVolume(st)!=saved[i])am.setStreamVolume(st,saved[i],0)
     Thread.sleep(350)
     f.appendText("restored="+read()+"\n")
     assertEquals(saved,read())
   }
 }
 @Test fun voice(){
    val f=File(ctx.cacheDir,"voice48.tsv")
    f.writeText("")
    val future=CompletableFuture<org.vosk.Model>()
    VoskModelHolder.acquire(ctx){ if(it==null)future.completeExceptionally(Exception("vosk")) else future.complete(it) }
    val model=future.get(90,TimeUnit.SECONDS)
    val voice=app.sahayak.speech.NeuralVoice(ctx)
    val loader=voice.javaClass.getDeclaredMethod("load").apply {isAccessible=true}
    val tts=loader.invoke(voice) as com.k2fsa.sherpa.onnx.OfflineTts
    val cmds=listOf("फोन की आवाज तेज कर दो","फोन की आवाज बढ़ा दो","फोन की घंटी तेज कर दो","फोन की घंटी बढ़ा दो","फोन की आवाज सुनाई नहीं दे रही","फोन की घंटी सुनाई नहीं दे रही","डांस करो","नाचो","दौड़ो","भागो","क्या कर रहे हो","तुम क्या कर रहे हो","कैसे हो","मुझसे बात करो","आवाज मत बढ़ाओ","आवाज कम कर दो","फोन की घंटी बंद करो","डांस मत करो")
    try {
     val engine=app.sahayak.engine.AssistantEngine({java.time.LocalDateTime.now()},{0L})
     for((i,q) in cmds.withIndex()){
       val wave=tts.generate(q,0,1f)
       val pcm=ByteArray(2*(wave.samples.size*16000L/wave.sampleRate).toInt())
       for(j in 0 until pcm.size/2){
          val x=(wave.samples[(j*wave.sampleRate.toLong()/16000).toInt()].coerceIn(-1f,1f)*32767).toInt()
          pcm[j*2]=x.toByte();pcm[j*2+1]=(x shr 8).toByte()
       }
       val readings=listOf(true,false).map{bias->
         (if(bias) org.vosk.Recognizer(model,16000f,app.sahayak.speech.VoskCommandRecognizer.grammar()) else org.vosk.Recognizer(model,16000f)).use { rec ->
           val out=mutableListOf<String>()
           if(rec.acceptWaveForm(pcm,pcm.size))out.add(org.json.JSONObject(rec.result).optString("text"))
           out.add(org.json.JSONObject(rec.finalResult).optString("text"))
           out.joinToString(" ").trim()
         }
       }
       val candidates=app.sahayak.speech.VoskCommandRecognizer.clarifyTrick(model,pcm,pcm.size,readings.filter{it.isNotBlank()}.distinct())
       val selected=if(candidates.isEmpty()) "" else BilluDialogue.choose(candidates)?:engine.bestHearing(candidates)
       val tag=BilluDialogue.key(selected)
       f.appendText(listOf(i,q,BilluDialogue.key(q),readings[0],readings[1],selected,tag).joinToString("\t")+"\n")
       pcm.fill(0)
     }
    } finally {voice.release();VoskModelHolder.release()}
 }
}
