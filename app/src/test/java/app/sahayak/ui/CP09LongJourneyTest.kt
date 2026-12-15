package app.sahayak.ui

import org.junit.Assert.*
import org.junit.Test

/** 5-10-turn integrated companion component journeys, not live microphone or device tests. */
class CP09LongJourneyTest {
    @Test fun tenTurnsPreferencesHumourReportedCommandAndFarewell() {
        val c = Conversation()
        val turns = listOf(
            "खम्मा घणी", "mujhe chai pasand hai", "aur aam bhi", "nahi lichi",
            "mujhe kya pasand hai", "joke sunao", "ek aur", "ek aur",
            "bye", "mujhe kya pasand hai"
        )
        val replies = turns.mapIndexed { index, input -> c.reply(input, (index + 1) * 1000L) }
        assertEquals(10, replies.size)
        assertTrue(replies[4]!!.contains("chai") && replies[4]!!.contains("lichi"))
        assertFalse(replies[4]!!.contains("aam"))
        assertEquals(3, replies.subList(5,8).toSet().size)
        assertTrue(replies[8]!!.contains("फिर बात करेंगे"))
        assertFalse(replies[9]!!.contains("chai"))
    }
    @Test fun nineTurnEmotionalSupportJokesAndTopicRecall() {
        val c = Conversation()
        val inputs = listOf(
            "billu aaj mera mood off hai", "office ki wajah se", "bas suno", "joke sunao",
            "ek aur", "ek aur", "mera mood kaisa tha", "ab theek hu", "bye"
        )
        val replies = inputs.mapIndexed { i, text -> c.reply(text, (i+1)*1000L) }
        assertEquals(9, replies.size)
        assertTrue(replies.all { it != null })
        assertTrue(replies[6]!!.contains("मन उदास"))
        assertTrue(replies[6]!!.contains("काम"))
        assertTrue(replies[8]!!.contains("फिर बात करेंगे"))
    }
    @Test fun reportedPhoneCommandsWithheldWhileDirectSpeechPreserved() {
        val thirdParty = listOf(
            "usne kaha call karo", "TV par bola call karo", "टीवी पर किसी ने कहा फोन करो",
            "सूरज ने कहा अभय को फोन करो", "उसने कहा एसएमएस भेज दो"
        )
        assertTrue(thirdParty.all { Guard.isReportedAction(it) })
        assertFalse(Guard.isReportedAction("मुझे रोहन को कॉल करना है"))
        assertFalse(Guard.isReportedAction("बिल्लू, नाचो"))
        assertFalse(Guard.isReportedAction("कॉल मत करना"))
        assertFalse(Guard.isReportedAction("किसी ने कहा बात ध्यान से सुनो"))
    }
    @Test fun contradictorySpeechHypothesesAreWithheld() {
        assertTrue(Guard.conflictingConsequentialAsr(listOf("रोहन को फोन लगाओ", "रोहन को फोन मत लगाओ")))
        assertTrue(Guard.conflictingConsequentialAsr(listOf("अलार्म सात बजे", "अलार्म आठ बजे")))
        assertTrue(Guard.conflictingConsequentialAsr(listOf("रानी को कॉल करो", "रीमा को कॉल करो")))
        assertTrue(Guard.conflictingConsequentialAsr(listOf("रोहन को कॉल करो", "कैसे हो रोहन")))
        assertFalse(Guard.conflictingConsequentialAsr(listOf("खम्मा घणी", "राम राम सा")))
        assertFalse(Guard.conflictingConsequentialAsr(listOf("कॉल करो")))
    }
    @Test fun nonPhoneReportedSpeechDoesNotHijackConversation() {
        assertFalse(Guard.isReportedAction("कहानी में किसी ने कहा क्या हाल है"))
        assertFalse(Guard.isReportedAction("टीवी पर आज क्या चल रहा है"))
    }
}