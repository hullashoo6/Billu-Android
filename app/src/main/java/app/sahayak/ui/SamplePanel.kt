package app.sahayak.ui
import android.media.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.*
import java.nio.*

internal fun wave(data:ByteArray):ByteArray {
 val b=ByteBuffer.allocate(44+data.size).order(ByteOrder.LITTLE_ENDIAN)
 b.put("RIFF".toByteArray()).putInt(36+data.size).put("WAVEfmt ".toByteArray())
 b.putInt(16).putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
 return b.put("data".toByteArray()).putInt(data.size).put(data).array()
}
// Keep ownership outside the dispatcher boundary so a cancelled return cannot orphan a WAV.
internal suspend fun sampleBytes(consented:Boolean, capture:suspend (ByteArray)->Unit):ByteArray? {
 if(!consented) return null
 val pcm=ByteArray(192000)
 return try {
    capture(pcm)
    currentCoroutineContext().ensureActive()
    wave(pcm)
 } finally { pcm.fill(0) }
}
@Composable internal fun SamplePanel(){
 val ctx=LocalContext.current
 val view=LocalView.current
 val scope=rememberCoroutineScope()
 var consent by remember { mutableStateOf(false) }
 var audio by remember { mutableStateOf<ByteArray?>(null) }
 var task by remember { mutableStateOf<Job?>(null) }
 var info by remember { mutableStateOf("") }
 val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
    val bytes=audio
    if(bytes!=null){
       if(uri==null) info="नमूना मिटा दिया।" else
       info=if(runCatching { requireNotNull(ctx.contentResolver.openOutputStream(uri)).use{it.write(bytes)} }.isSuccess) "नमूना सहेजा।" else "सहेज नहीं पाए।"
       bytes.fill(0);audio=null
    }
 }
 DisposableEffect(view){
    val observer=view.viewTreeObserver
    val listener=android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused -> if(!focused) task?.cancel() }
    observer.addOnWindowFocusChangeListener(listener)
    onDispose { if(observer.isAlive) observer.removeOnWindowFocusChangeListener(listener);task?.cancel();audio?.fill(0) }
 }
 if(info.isNotEmpty()) Text(info)
 if(task!=null) TextButton(onClick={task?.cancel()}){Text("रिकॉर्डिंग रोकें और मिटाएँ")}
 else if(audio!=null){
    TextButton(onClick={export.launch("Billu-"+System.currentTimeMillis()+".wav")}){Text("फ़ोन पर आवाज़ सहेजें")}
    TextButton(onClick={audio?.fill(0);audio=null;info=""}){Text("नमूना मिटाएँ")}
 } else TextButton(onClick={consent=true}){Text("आवाज़ का नमूना दें")}
 if(consent) AlertDialog(onDismissRequest={consent=false},title={Text("छह सेकंड रिकॉर्ड करें?")},text={Text("पहले बिल्लू की सुनने की सुविधा रोकें। पहचान की जाँच के लिए अपनी बात दोहराएँ। किसी और की आवाज़ या निजी जानकारी न दें। नमूना अलग से सहेजने पर ही रहेगा। सिर्फ़ फ़ोन की जगह चुनें।")},
 dismissButton={TextButton(onClick={consent=false}){Text("नहीं")}},
 confirmButton={TextButton(onClick={
    val approved=consent
    consent=false
    if(ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){info="पहले माइक की अनुमति दें।";return@TextButton}
    info="अब बोलें…"
    task=scope.launch {
       try {
        audio=sampleBytes(consented=approved) { buf ->
         withContext(Dispatchers.IO){
         val c=AudioFormat.CHANNEL_IN_MONO
         val f=AudioFormat.ENCODING_PCM_16BIT
         val r=AudioRecord(MediaRecorder.AudioSource.MIC,16000,c,f,maxOf(8192,AudioRecord.getMinBufferSize(16000,c,f)))

         try{
          r.startRecording()
          var n=0
          withTimeout(8500){
           while(n<buf.size){
            ensureActive()
            val read=r.read(buf,n,minOf(3200,buf.size-n),AudioRecord.READ_NON_BLOCKING)
            check(read>=0)
            if(read==0) delay(15) else n+=read
           }
          }
          check(buf.any{it.toInt()!=0})

         } finally { r.release() }
         }
        }
        info="नमूना तैयार है।"
       }catch(e:Exception){info="नमूना नहीं रखा गया।"}finally{task=null}
    }
 }){Text("सहमति है, शुरू करें")}})
}
