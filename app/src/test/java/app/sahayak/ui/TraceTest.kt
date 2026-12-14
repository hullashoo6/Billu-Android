package app.sahayak.ui
import org.junit.Assert.*
import org.junit.Test

class TraceTest {
    private var now=10L
    private val b=TraceBuffer { now }
    @Test fun disabled(){assertEquals(0L,b.begin("wake"));assertEquals("",b.view(true))}
    @Test fun noImplicitSpeech(){b.enable(false);b.mark(b.begin("mic"),"input","",listOf("निजी"));assertFalse(b.view(true).contains("निजी"))}
    @Test fun localOnly(){b.enable(true);b.mark(b.begin("mic"),"input","",listOf("SECRET123"));assertTrue(b.view(true).contains("SECRET123"));assertFalse(b.view().contains("SECRET123"))}
    @Test fun expire(){b.enable(true);b.begin("typed");now+=600000;assertEquals("",b.view(true))}
    @Test fun revoke(){b.enable(true);val id=b.begin("typed");b.clear();b.enable(false);b.mark(id,"model","old");assertEquals("",b.view())}
    @Test fun capped(){b.enable(false);val id=b.begin("mic");repeat(255){b.mark(id,"input")};assertEquals(200,b.view().lines().size)}
    @Test fun overlap(){b.enable(false);val a=b.begin("mic");now+=44;val z=b.begin("wake");b.mark(a,"outcome");assertTrue(b.view().contains("\t44\toutcome"));assertNotEquals(a,z)}
}
