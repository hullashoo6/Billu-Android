package app.sahayak.ui
import org.junit.Test
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.net.*
class Network46 {
 @Test fun sample(){
   val dir=InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
   val f=File(dir,"range46.txt")
   val start=android.os.SystemClock.elapsedRealtime()
   val c=URL(VaaniTransfer.SOURCE).openConnection() as HttpURLConnection
   c.setRequestProperty("Range","bytes=0-8191")
   c.setRequestProperty("Accept-Encoding","identity")
   c.connectTimeout=20000;c.readTimeout=30000
   try{
     val code=c.responseCode
     f.writeText("code=$code range="+c.getHeaderField("Content-Range"))
     if(code in 200..299)c.inputStream.use{f.appendText(" first="+it.read(ByteArray(8192)))}
   }catch(e:Exception){f.writeText(e.javaClass.simpleName+" "+e.cause?.javaClass?.simpleName)}
   finally{c.disconnect();f.appendText(" ms="+(android.os.SystemClock.elapsedRealtime()-start))}
 }
}
