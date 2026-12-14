package app.sahayak.ui

import android.content.Context
import java.io.File

internal class Activation(private val marker:File) {
    @Synchronized fun attempt(action:()->String?):String? {
        return try {
            if(!marker.createNewFile()) return null
            val result=action()
            if(result!=null) marker.delete()
            result
        } catch(_:Exception){null} catch(_:LinkageError){null}
    }
}

internal object Vaani {
    private external fun decode(path:String,pcm:ByteArray,len:Int):ByteArray?
    private var checked=false
    private val safe=Regex("""(?:बैटरी|चार्ज|कौन\s*सा\s*(?:दिन|वार)|कोन\s*सा\s*(?:दिन|वार)|कितने होते|जोड़ो|जोडो|प्लस|हिसाब|कितना हुआ|कितना होता|कितना है)""")
    @Synchronized fun hear(ctx:Context,pcm:ByteArray,n:Int):String? {
        if(!app.sahayak.BuildConfig.DEBUG)return null
        val fast=VaaniFast.hear(ctx,pcm,n)
        if(fast==null)return standard(ctx,pcm,n)
        return accepted(fast)
    }
    private fun accepted(s:String)=s.takeIf { it.isNotBlank() && it.length<=180 && '\uFFFD' !in it && safe.containsMatchIn(it) }
    @Synchronized fun standard(ctx:Context,pcm:ByteArray,n:Int):String? {
        if(n<6400 || n>pcm.size || !app.sahayak.BuildConfig.DEBUG)return null
        val file=File(ctx.noBackupFilesDir,VaaniTransfer.NAME+".bin")
        if(file.length()!=VaaniTransfer.SIZE)return null
        val guard=Activation(File(ctx.noBackupFilesDir,VaaniTransfer.NAME+".cp045.failed"))
        return guard.attempt {
            if(!checked) {
                if(VaaniTransfer.hash(file){false}!=VaaniTransfer.SHA)return@attempt null
                System.loadLibrary("billuvaani")
                checked=true
            }
            val start=android.os.SystemClock.elapsedRealtime()
            val bytes=decode(file.absolutePath,pcm,n)?:return@attempt null
            val s=bytes.toString(Charsets.UTF_8).trim().trimEnd('।','?','!','.')
            android.util.Log.i("BilluVaani","decode_ms="+(android.os.SystemClock.elapsedRealtime()-start)+" nonempty="+s.isNotBlank())
            s
        }?.takeIf { it.isNotBlank() && it.length<=180 && '\uFFFD' !in it && safe.containsMatchIn(it) }
    }
}
