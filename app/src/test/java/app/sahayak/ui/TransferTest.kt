package app.sahayak.ui
import java.io.*
import org.junit.Assert.*
import org.junit.Test

class TransferTest {
 private fun trial(test:(File)->Unit){
    val f=File.createTempFile("billu","part")
    try { f.writeText("ab"); test(f) } finally { f.delete() }
 }
 private fun get(f:File,s:String="cd",code:Int=206,r:String="bytes 2-3/4",stop:Boolean=false) {
    VaaniTransfer.receive(f,4L,code,r,s.byteInputStream()){stop}
 }
 @Test fun resume()=trial {get(it);assertEquals("abcd",it.readText())}
 @Test fun restart()=trial {get(it,"wxyz",200);assertEquals("wxyz",it.readText())}
 @Test fun wrongRange()=trial {assertTrue(runCatching{get(it,r="bytes 1-3/4")}.isFailure);assertEquals("ab",it.readText())}
 @Test fun cut()=trial {assertTrue(runCatching{get(it,"c")}.isFailure);assertEquals("abc",it.readText());get(it,"d",r="bytes 3-3/4");assertEquals("abcd",it.readText())}
 @Test fun cancelled()=trial {assertTrue(runCatching{get(it,stop=true)}.isFailure);assertEquals("ab",it.readText())}
 @Test fun oversize()=trial {assertTrue(runCatching{get(it,"cde")}.isFailure);assertEquals("ab",it.readText())}
 @Test fun sha()=trial {it.writeText("abc");assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",VaaniTransfer.hash(it){false})}
}
