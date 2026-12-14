package app.sahayak.ui
import android.app.job.*
import android.content.ComponentName
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.io.InterruptedIOException

class OfflineRecovery46 {
 private val ctx=InstrumentationRegistry.getInstrumentation().targetContext
 private val dir=File(ctx.noBackupFilesDir,"recovery46")
 private val stable=File(ctx.noBackupFilesDir,VaaniTransfer.NAME+".bin")
 private val ready=File(dir,stable.name)
 private val report=File(dir,"evidence")
 private val scheduler=ctx.getSystemService(JobScheduler::class.java)
 private fun boot()=android.provider.Settings.Global.getInt(ctx.contentResolver,"boot_count",-1)
 private fun hash(f:File)=VaaniTransfer.hash(f){false}
 private fun stableOK(){check(stable.length()==VaaniTransfer.SIZE && hash(stable)==VaaniTransfer.SHA)}
 private fun failures() {
    val bad=File(dir,"broken")
    val hash=File(dir,"digest").readText()
    check(PackTrial.choose(stable,bad,hash){error("broken release retried")}==stable)
    val interrupted=File(dir,"crash")
    val id=hash(interrupted)
    check(PackTrial.choose(stable,interrupted,id){error("crash retried")}==stable)
 }
 @Test fun prepare() {
    stableOK()
    check(boot()>=0 && scheduler.getPendingJob(45029)==null)
    if(dir.exists()){
        check(report.readText().contains("healthy trial accepted"))
        check(!ready.exists())
        check(dir.name=="recovery46" && dir.parentFile==ctx.noBackupFilesDir)
        dir.listFiles()!!.forEach{check(it.isFile && it.delete())}
    }else check(dir.mkdir())
    report.writeText("started boot="+boot()+"\n")
    val broken=File(dir,"broken").apply{writeBytes(ByteArray(8192){1})}
    val id=hash(broken)
    File(dir,"digest").writeText(id)
    var ran=false
    check(PackTrial.choose(stable,broken,id){ran=true;throw UnsatisfiedLinkError("incompatible")}==stable)
    check(ran)
    val corrupt=File(dir,"corrupt").apply{writeText("partial")}
    check(PackTrial.choose(stable,corrupt,"1".repeat(64)){error("corrupt pack reached loader")}==stable)
    val crash=File(dir,"crash").apply{writeText("unfinished")}
    File(dir,hash(crash)+".blocked").writeText("")
    failures()
    report.appendText("bad digest, loader failure, stale trial marker -> previous version\n")
    val part=File(dir,VaaniTransfer.NAME+".part")
    stable.copyTo(part)
    // Simulate process loss after transfer and before the atomic move, without network access.
    var polls=0
    try {
        VaaniTransfer.stage(dir){ ++polls>3 }
        error("expected interrupted verification")
    } catch(_:InterruptedIOException){}
    check(!ready.exists() && part.length()==VaaniTransfer.SIZE)
    report.appendText("interrupted before verification finished, bytes="+part.length()+"\\n")
    val job=JobInfo.Builder(45029,ComponentName(ctx,VaaniJob::class.java))
        .setPersisted(true)
        .setMinimumLatency(120000).setOverrideDeadline(190000).build()
    // Deliberately remove the pending job to prove reconstruction after reboot.
    check(scheduler.schedule(job)==JobScheduler.RESULT_SUCCESS)
    check(scheduler.getPendingJob(45029)?.isPersisted==true)
    scheduler.cancel(45029)
    check(scheduler.getPendingJob(45029)==null)
    report.appendText("job removed deliberately, persisted\n")
 }
 @Test fun verify(){
    val current=boot()
    check(current>report.readLines().first().substringAfter("boot=").toInt())
    val result=File(dir,"result").readText()
    check(result=="verified boot="+current)
    stableOK()
    check(ready.length()==VaaniTransfer.SIZE && hash(ready)==VaaniTransfer.SHA)
    failures()
    check(PackTrial.choose(stable,ready,VaaniTransfer.SHA){true}==ready)
    report.appendText("verified boot=$current digest="+hash(ready)+" failed versions skipped, healthy trial accepted\n")
    check(ready.delete())
 }
}
