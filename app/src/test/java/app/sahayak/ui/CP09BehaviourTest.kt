package app.sahayak.ui

import org.junit.Assert.*
import org.junit.Test

/** Development-only CP09 regression: text coordinator is NOT speech or end-to-end phone proof. */
class CP09BehaviourTest {
    @Test fun transientLikesAndCorrection() {
        val c = Conversation()
        assertNotNull(c.reply("mujhe coffee pasand hai", 1000))
        assertTrue(c.reply("mujhe kya pasand hai", 2000)!!.contains("coffee"))
        c.reply("nahi chai", 3000)
        val corrected = c.reply("mujhe kya pasand hai", 4000)!!
        assertTrue(corrected.contains("chai"))
        assertFalse(corrected.contains("coffee"))
    }
    @Test fun noFalsePersonalMemoryAndExpiry() {
        val c = Conversation()
        val unknown = c.reply("mujhe kya pasand hai", 1000)!!
        assertTrue(unknown.contains("पता नहीं"))
        c.reply("mujhe coffee pasand hai", 2000)
        val later = c.reply("mujhe kya pasand hai", 125000)!!
        assertFalse(later.contains("coffee"))
    }
    @Test fun forgetDoesNotRetainPreference() {
        val c = Conversation()
        c.reply("mujhe coffee pasand hai", 1000)
        c.reply("bhool jao", 2000)
        assertFalse(c.reply("mujhe kya pasand hai", 3000)!!.contains("coffee"))
    }
    @Test fun humourVariationWithoutReplayLoop() {
        val c = Conversation()
        val one = c.reply("joke sunao", 1000)
        val two = c.reply("ek aur", 2000)
        val three = c.reply("ek aur", 3000)
        assertNotNull(one); assertNotNull(two); assertNotNull(three)
        assertEquals(3, setOf(one,two,three).size)
    }
    @Test fun incidentalReportedOrQuotedSpeechCannotActInSocialState() {
        val c = Conversation()
        for (s in listOf("usne kaha phone lagao", "TV par bola call karo", "message bhej do", "call karo", "stop"))
            assertNull(s, c.reply(s, 1000))
    }
    @Test fun regionalGreetingsAndNaturalHandoff() {
        for (s in listOf("khamma ghani", "ka haal ba", "ke haal se"))
            assertNotNull(s, Conversation().reply(s, 1000))
        val c = Conversation()
        assertNotNull(c.reply("khamma ghani", 1000))
        assertNull(c.reply("bye", 2000))
        assertNull(c.reply("phone karo", 3000))
    }
    @Test fun greetingWithQuestionBeatsGreetingOnly() {
        assertEquals("doing", BilluDialogue.key("billu hello kya kr rhe ho"))
        assertNotEquals("doing", BilluDialogue.key("hello"))
    }
    @Test fun unknownContextDoesNotClaimRecall() {
        val c = Conversation()
        assertNull(c.reply("kal jo train wali baat hui thi yaad hai", 1000))
        assertNull(c.reply("tumne meri dadi ko dekha tha", 2000))
    }
}