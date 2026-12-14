package app.sahayak.ui

import android.app.job.*
import android.content.*
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class VaaniJob : JobService() {
    companion object {
        private const val ID=45026
        fun schedule(ctx:Context) {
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
    private var token:AtomicBoolean?=null
    override fun onStartJob(params:JobParameters):Boolean {
        val stopped=AtomicBoolean()
        token=stopped
        Thread {
            val again=try {
                val qa=params.jobId==45029 && app.sahayak.BuildConfig.DEBUG
                val root=if(qa)File(noBackupFilesDir,"recovery46") else noBackupFilesDir
                val result=VaaniTransfer.stage(root){stopped.get()}
                if(qa)File(root,"result").writeText(result+" boot="+android.provider.Settings.Global.getInt(contentResolver,"boot_count",-1))
                result=="space"
            } catch(_:Exception){true}
            android.os.Handler(mainLooper).post {
                if(!stopped.get() && token===stopped) {
                    token=null
                    jobFinished(params,again)
                }
            }
        }.start()
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean {
        token?.set(true)
        token=null
        return true
    }
}
