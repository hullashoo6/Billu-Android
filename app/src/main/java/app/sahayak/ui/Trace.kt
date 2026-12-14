package app.sahayak.ui

import app.sahayak.BuildConfig
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import java.util.Locale

// Process-local, default off. No export of speech, names, digits from input or arbitrary arguments.
internal class TraceBuffer(private val now: () -> Long) {
    private var expires = 0L
    private var speech = false
    private var sequence = 0L
    private var generation = 0L
    private val started = linkedMapOf<Long, Long>()
    private val events = ArrayDeque<Pair<String,String>>()
    @Synchronized fun clear() { expires=0; speech=false; events.clear(); started.clear() }
    @Synchronized fun enable(includeText: Boolean): Long {
        clear(); speech=includeText; expires=now()+600000; return ++generation
    }
    @Synchronized fun expire(id:Long) { if (generation==id) clear() }
    @Synchronized fun active():Boolean { if(now()>=expires) clear(); return expires>0 }
    @Synchronized fun begin(kind:String):Long {
        if(!active()) return 0
        val id=++sequence
        if(started.size>=40) started.remove(started.keys.first())
        started[id]=now(); mark(id,"start",kind); return id
    }
    @Synchronized fun mark(id:Long,stage:String,data:String="",privateText:List<String> = emptyList()) {
        if(!active()) return
        val start=started[id] ?: return
        // data is built at call sites exclusively from enums, static flags and model labels.
        require(stage.matches(Regex("[a-z_]+")))
        val safe=data.take(300).replace(Regex("[^a-zA-Z0-9_.=, +:-]"),"_")
        val row="v1\tV5-20M\t$id\t${now()-start}\t$stage\t$safe"
        if(events.size>=200) events.removeFirst()
        events.addLast(row to if(speech) privateText.take(4).joinToString(" / "){it.take(160)} else "")
    }
    @Synchronized fun view(local:Boolean=false):String {
        if(!active()) return ""
        return events.joinToString("\n"){ (row,raw) -> if(local && raw.isNotEmpty()) "$row | $raw" else row }
    }
}
internal object Diagnostics {
    private val wakes=java.util.WeakHashMap<Any,Long>()
    @Synchronized fun wake(key:Any) {
        val id=begin("wake")
        if(id!=0L){wakes[key]=id;record(id,"wake","detected")}
    }
    @Synchronized fun consume(key:Any):Long = wakes.remove(key) ?: begin("popup")
    @Synchronized fun rejected(key:Any){record(wakes.remove(key) ?: 0L,"wake","screen_or_call_or_paused")}
    val log = TraceBuffer { SystemClock.elapsedRealtime() }
    fun enable(text:Boolean) {
        if(!BuildConfig.DEBUG) return
        val id=log.enable(text)
        Handler(Looper.getMainLooper()).postDelayed({log.expire(id)},600000)
    }
    fun begin(kind:String)=if(BuildConfig.DEBUG) log.begin(kind) else 0L
    fun record(id:Long,stage:String,data:String="",local:List<String> = emptyList()) {
        if(id!=0L) log.mark(id,stage,data,local)
    }
}
