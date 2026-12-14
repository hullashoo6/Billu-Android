package app.sahayak.ui

import android.app.job.*
import app.sahayak.BuildConfig
import android.content.*
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class VaaniJob : JobService() {
    companion object {
        private const val ID=45026
        // A persisted job can disappear on restart. Reconstruct from app-private state.
        // Complete partial files need verification only, which must work offline.
        @Synchronized fun recover(ctx:Context) {
            val app=ctx.applicationContext
            val scheduler=app.getSystemService(JobScheduler::class.java)
            fun restore(dir:File,id:Int){
                val name=VaaniTransfer.NAME
                val part=File(dir,"$name.part")
                if(!part.isFile || File(dir,"$name.bad").exists())return
                val complete=part.length()==VaaniTransfer.SIZE
                val prior=scheduler.getPendingJob(id)
                if(prior!=null && (!complete || prior.networkType==JobInfo.NETWORK_TYPE_NONE))return
                val b=JobInfo.Builder(id,ComponentName(app,VaaniJob::class.java))
                    .setPersisted(true).setBackoffCriteria(60000,JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                if(complete)b.setOverrideDeadline(15000)
                else b.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresStorageNotLow(true)
                scheduler.schedule(b.build())
            }
            restore(app.noBackupFilesDir,ID)
            if(BuildConfig.DEBUG)restore(File(app.noBackupFilesDir,"recovery46"),45029)
        }
        fun schedule(ctx:Context) {
            runCatching { recover(ctx) }
            val app=ctx.applicationContext
            Thread {
                runCatching {
                    val scheduler=app.getSystemService(JobScheduler::class.java)
                    val dir=app.noBackupFilesDir
                    val name=VaaniTransfer.NAME
                    if(File(dir,"$name.bad").exists() || scheduler.getPendingJob(ID)!=null) return@runCatching
                    val ready=File(dir,"$name.bin")
                    if(ready.length()==VaaniTransfer.SIZE && VaaniTransfer.SHA==VaaniTransfer.hash(ready){false}) return@runCatching
                    val request=JobInfo.Builder(ID,ComponentName(app,VaaniJob::class.java))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .setRequiresStorageNotLow(true)
                        .setBackoffCriteria(60000,JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                        .build()
                    scheduler.schedule(request)
                }
            }.start()
        }
    }
    private val tokens=mutableMapOf<Int,AtomicBoolean>()
    override fun onStartJob(params:JobParameters):Boolean {
        val stopped=AtomicBoolean()
        tokens.put(params.jobId,stopped)?.set(true)
        Thread {
            val again=try {
                val qa=params.jobId==45029 && app.sahayak.BuildConfig.DEBUG
                val root=if(qa)File(noBackupFilesDir,"recovery46") else noBackupFilesDir
                val result=VaaniTransfer.stage(root){stopped.get()}
                if(qa)File(root,"result").writeText(result+" boot="+android.provider.Settings.Global.getInt(contentResolver,"boot_count",-1))
                result=="space"
            } catch(_:Exception){true}
            android.os.Handler(mainLooper).post {
                if(!stopped.get() && tokens[params.jobId]===stopped) {
                    tokens.remove(params.jobId)
                    jobFinished(params,again)
                }
            }
        }.start()
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean {
        tokens.remove(params.jobId)?.set(true)
        return true
    }
}
