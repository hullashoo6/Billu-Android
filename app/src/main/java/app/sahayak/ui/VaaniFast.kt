package app.sahayak.ui

import android.content.Context
import java.io.File

internal object VaaniFast {
    private external fun decode(path:String,pcm:ByteArray,len:Int):ByteArray?
    val supported by lazy { runCatching {
        val features=File("/proc/cpuinfo").readLines().filter { it.startsWith("Features") }
        features.isNotEmpty() && features.all { it.split(Regex("\\s+")).containsAll(listOf("asimddp","asimdhp","fphp")) }
    }.getOrDefault(false) }
    private var validated=false
    @Synchronized fun hear(ctx:Context,pcm:ByteArray,n:Int):String? {
        if(!supported || n !in 6400..minOf(pcm.size,480000))return null
        val root=ctx.noBackupFilesDir
        val file=File(root,VaaniTransfer.NAME+".bin")
        val block=File(root,VaaniTransfer.NAME+".fast46.failed")
        return Activation(block).attempt {
            if(!validated){
                if(file.length()!=VaaniTransfer.SIZE || VaaniTransfer.hash(file){false}!=VaaniTransfer.SHA) return@attempt null
                System.loadLibrary("billuvaanifast")
                validated=true
            }
            val bytes=decode(file.absolutePath,pcm,n)?:return@attempt null
            bytes.toString(Charsets.UTF_8).trim().trimEnd('।','?','!','.')
        }
    }
}

// Only accept a digest-pinned, health-checked candidate. Never modify the old pack.
internal object PackTrial {
    @Synchronized fun choose(stable:File, candidate:File, digest:String, health:(File)->Boolean):File {
        require(stable.canonicalFile!=candidate.canonicalFile)
        require(digest.matches(Regex("[0-9a-f]{64}")))
        if(!candidate.isFile)return stable
        val parent=requireNotNull(candidate.parentFile)
        val marker=File(parent,"$digest.blocked")
        val ok=Activation(marker).attempt {
            if(VaaniTransfer.hash(candidate){false}!=digest || !health(candidate))null else "ok"
        }
        return if(ok=="ok") candidate else stable
    }
}
