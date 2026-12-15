package app.sahayak.ui

import org.junit.Assert.*
import org.junit.Test

class ConversationTest {
    private val chat = Conversation()
    private fun turn(s: String) = requireNotNull(chat.reply(s, 300))
    @Test fun composeAndRepair() {
        turn("मुझे अदरक वाली चाय पसंद है")
        turn("और आम भी")
        turn("नहीं, लीची")
        turn("का हाल बा")
        val answer = turn("मुझे क्या पसंद है?")
        assertTrue("अदरक वाली चाय और लीची" in answer && "आम" !in answer)
    }
    @Test fun expireAndForget() {
        turn("mujhe coffee pasand hai")
        assertFalse("coffee" in chat.reply("what do i like", 120300)!!)
        turn("मुझे खीर पसंद है")
        turn("भूल जाओ")
        assertFalse("खीर" in turn("मुझे क्या पसंद है"))
    }
    @Test fun moodAcrossTopics() {
        turn("billu aaj mera mood off hai")
        turn("office ki wajah se")
        assertNotEquals(turn("हंसाओ"),turn("एक और"))
        assertTrue("काम" in turn("मेरा मूड कैसा था"))
        assertTrue("काम" in turn("अब बेहतर लग रहा है"))
    }
    @Test fun noActions() {
        for (s in listOf("नहीं कॉल करो","कॉल करो","नाचो मत","आवाज बढ़ा दो","लाइट बंद करो","रहने दो","stop","मुझे चाय पसंद नहीं है","नहीं रहने दो")) {
            turn("मुझे चाय पसंद है")
            assertNull(s,chat.reply(s,301))
        }
        assertNull(chat.reply("एक और",302))
    }
    @Test fun regional() {
        for (s in listOf("खम्मा घणी","के हाल सै","कइसन बाड़ा","मन नइखे लागत","kya scene hai","म्हारो मन ना लागे","आज मैं बहुत खुश हूँ")) turn(s)
    }
    @Test fun novelCombinations() {
        for (food in listOf("अमरूद","आम","जामुन","संतरा")) for (quality in listOf("स्वाद","खुशबू","उसका रंग")) {
            turn("मुझे $food पसंद है")
            val line = turn(quality)
            assertTrue(food in line && quality in line)
        }
    }
    @Test fun greetingWithQuestion() {
        for (s in listOf("billu, hello, kya kr rhe ho","billu kya k rhe ho","हेलो क्या कर रहे हो","बिल्लू हैलो क्या कर रहे हो","नमस्ते आप क्या कर रहे हैं"))
            assertEquals(s,"doing",BilluDialogue.key(s))
        for (s in listOf("hello क्या कर रहे हो मत","hello फोन करो","hello","हेलो नाचो"))
            assertNotEquals("doing",BilluDialogue.key(s))
    }
    @Test fun longerSocialReading() {
        val full = "हेलो क्या कर रहे हो"
        assertEquals(full,BilluDialogue.choose(listOf(full,"हेलो")))
        assertEquals(full,BilluDialogue.choose(listOf("हेलो",full)))
        assertNotEquals(full,BilluDialogue.choose(listOf(full,"मत करो")))
    }
}
