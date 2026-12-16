package app.sahayak.engine

import app.sahayak.engine.matching.PersonalVocabulary
import app.sahayak.engine.matching.PersonalVocabulary.*
import app.sahayak.engine.matching.PersonalVocabulary.Kind.*
import org.junit.Assert.*
import org.junit.Test

class PersonalVocabularyTest {
    private val v = PersonalVocabulary("one", listOf(
        Entry("a", CONTACT, "Rahul Sharma", listOf("राहुल", "बेटा", "Chintu")),
        Entry("b", CONTACT, "Rahul Verma", listOf("राहुल", "बेटा")),
        Entry("c", APP, "Chintu", listOf("चिंटू")),
        Entry("d", CONTACT, "Neha", listOf("नेहा", "बहन"))))
    private fun lookup(s: String) = v.resolve("one", CONTACT, s)
    @Test fun relation() = assertEquals(listOf("d"), lookup("बहन").ids)
    @Test fun duplicateRelation() = assertEquals(Step.CLARIFY, lookup("बेटा").step)
    @Test fun duplicateName() = assertEquals(2, lookup("राहुल").ids.size)
    @Test fun namespace() {
        assertEquals(listOf("c"), v.resolve("one", APP, "Chintu").ids)
        assertEquals(listOf("a"), lookup("chintu").ids)
    }
    @Test fun pronunciation() = assertEquals(Step.CONFIRM, lookup("नेहा").step)
    @Test fun unknown() = assertEquals(Step.UNKNOWN, lookup("zxqzz").step)
    @Test fun correction() {
        assertFalse(v.remember("one", CONTACT, "Gudiya", "d", false))
        assertTrue(v.remember("one", CONTACT, "Gudiya", "d", true))
        assertEquals(listOf("d"), lookup("gudiya").ids)
        assertTrue(v.remember("one", CONTACT, "Gudiya", "b", true))
        assertEquals(listOf("b"), lookup("Gudiya").ids)
    }
    @Test fun collision() {
        v.remember("one", CONTACT, "Neha", "b", true)
        assertEquals(Step.CLARIFY, lookup("Neha").step)
    }
    @Test fun isolation() {
        assertFalse(v.remember("two", CONTACT, "Didi", "a", true))
        assertEquals(Step.BLOCKED, v.resolve("two", CONTACT, "Neha").step)
        v.close()
        assertEquals(Step.BLOCKED, lookup("Neha").step)
    }
    @Test fun wrongKind() = assertFalse(v.remember("one", CONTACT, "test", "c", true))
}
