import io
E = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\engine\src"
A = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak"
def edit(p, pairs):
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (p[-40:], a[:80])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

edit(E + r"\main\kotlin\app\sahayak\engine\intent\IntentType.kt", [
 ('    PHONE_SLOW("device.phone_slow", DEVICE_INFO, LOW, GUIDED),',
  '    PHONE_SLOW("device.phone_slow", DEVICE_INFO, LOW, GUIDED),\n    /** "सेटिंग्स बंद करो / यह ऐप बंद करो": go to the home screen (Android does not let one app close another). */\n    CLOSE_APP("apps.close", DEVICE_INFO, LOW, GUIDED),'),
])

edit(E + r"\main\kotlin\app\sahayak\engine\intent\Matchers.kt", [
 # Settings matcher: "सेटिंग्स बंद करो" is about closing, not opening
 ("        page ?: return emptyList()\n        val strong = cl.has(SETTINGS) || cl.has(OPEN)",
  "        page ?: return emptyList()\n        if (page == SettingsPage.MAIN && cl.has(OFF) && !cl.has(OPEN)) return emptyList()\n        val strong = cl.has(SETTINGS) || cl.has(OPEN)"),
 # Apps matcher: close an app (after the notification-settings rules)
 ("        if (app != null && app.system == null && cl.hasAny(INFO, SETTINGS, NOTIFICATION, PERMISSION) && !cl.hasAny(SEARCH, PLAY)) return out\n",
  """        if (app != null && app.system == null && cl.hasAny(INFO, SETTINGS, NOTIFICATION, PERMISSION) && !cl.hasAny(SEARCH, PLAY)) return out

        // "सेटिंग्स बंद कर दो", "यूट्यूब बंद करो", "यह ऐप बंद करो" → leave the app (home screen)
        if (cl.has(OFF) && !cl.has(NEGATION) && !cl.hasAny(NOTIFICATION, OPEN)) {
            val otherObjects = objectConcepts - setOf(SETTINGS, YOUTUBE)
            val thisApp = cl.has(APP_WORD) && (cl.hasAnyWord("यह", "ये", "इस", "इसे", "ye", "yeh", "is") || cl.size <= 3)
            val target = when {
                app != null && !cl.hasAny(*otherObjects.toTypedArray()) -> app.key
                cl.has(SETTINGS) && !cl.hasAny(*otherObjects.toTypedArray()) -> "settings"
                thisApp && !cl.hasAny(*otherObjects.toTypedArray()) -> "current"
                else -> null
            }
            if (target != null) { out += c(CLOSE_APP, 0.93, Entities(appQuery = target)); return out }
        }
"""),
])

# Engine: strip a leading wake word ("बिल्लू, टॉर्च जला दो")
p = E + r"\main\kotlin\app\sahayak\engine\AssistantEngine.kt"
s = io.open(p, encoding="utf-8").read()
idx = s.index("    fun process(input: String): EngineResult {")
s = s[:idx] + '''    /** "बिल्लू, टॉर्च जला दो" → "टॉर्च जला दो". The assistant's own name is not part of a command. */
    fun stripWakeWord(input: String): String = WAKE_PREFIX.replace(input, "").trim()

''' + s[idx:]
s = s.replace("    fun process(input: String): EngineResult {", "    fun process(rawInput: String): EngineResult {\n        val input = stripWakeWord(rawInput).ifEmpty { rawInput }", 1)
# companion constant
if "WAKE_PREFIX" not in s.split("fun stripWakeWord")[1]:
    pass
s = s.rstrip()
assert s.endswith("}")
s = s[:-1] + '''
    private companion object WakeWord {
        val WAKE_PREFIX = Regex("^\\\\s*(अरे|अरी|ओ|हे|hey|arre|are|o)?\\\\s*(बिल्लू|बिल्लु|बिलू|बिल्लो|billu|bilu|billo)\\\\s*(जी|ji)?[\\\\s,।!.?]*", RegexOption.IGNORE_CASE)
    }
}
'''
io.open(p, "w", encoding="utf-8", newline="\n").write(s)

# Replies/registry/executor
edit(A + r"\capabilities\CapabilityRegistry.kt", [
 ("        d(PHONE_SLOW,", "        d(CLOSE_APP, \"home screen shown; other apps cannot be force-closed by a normal app\", \"सेटिंग्स बंद कर दो\", \"यूट्यूब बंद करो\", \"यह ऐप बंद करो\"),\n        d(PHONE_SLOW,"),
])
edit(A + r"\capabilities\CommandExecutor.kt", [
 ("            PHONE_SLOW -> {",
  """            CLOSE_APP -> {
                // Android lets no ordinary app close another; going to the home screen takes it off the screen.
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (context.tryStart(home)) ok("होम स्क्रीन पर ले आया, ऐप सामने से हट गया। पूरी तरह बंद करना हो तो नीचे 'हाल के ऐप' वाला बटन दबाकर उस ऐप को ऊपर की ओर खिसका दीजिए।")
                else fail("होम स्क्रीन नहीं खुल पाई। होम बटन दबा दीजिए।")
            }
            PHONE_SLOW -> {"""),
])

# VM: "बिल्लू" alone → "जी, बोलिए" and listen again
edit(A + r"\ui\AssistantViewModel.kt", [
 ("        if (handleCatTalk(t)) return\n",
  "        if (handleCatTalk(t)) return\n        if (engine.stripWakeWord(t).isEmpty()) {\n            addUserTurn(t)\n            say(\"जी, बोलिए! मैं सुन रहा हूँ।\", ExecutionStatus.COMPLETED_AND_VERIFIED)\n            listenAgainAfterSpeaking(); return\n        }\n"),
])

# Unit tests
edit(E + r"\test\kotlin\app\sahayak\engine\EngineUnitTest.kt", [
 ("    @Test fun keepsClauseBoundaries() {",
  """    @Test fun wakeWordIsNotPartOfTheCommand() {
        val e = engine()
        assertEquals("टॉर्च जला दो", e.stripWakeWord("बिल्लू, टॉर्च जला दो"))
        assertEquals("", e.stripWakeWord("अरे बिल्लू"))
        assertEquals(IntentType.CLOSE_APP, e.recognize(e.stripWakeWord("बिल्लू सेटिंग्स बंद कर दो")).best.intent)
        assertEquals(IntentType.CLOSE_APP, e.recognize("यूट्यूब बंद करो").best.intent)
        assertEquals(IntentType.CLOSE_APP, e.recognize("यह ऐप बंद करो").best.intent)
        // Device features keep their own "off" meaning.
        assertEquals(IntentType.FLASHLIGHT_OFF, e.recognize("टॉर्च बंद करो").best.intent)
        assertTrue(e.recognize("वाईफाई बंद करो").best.intent != IntentType.CLOSE_APP)
        assertEquals(IntentType.OPEN_SETTINGS, e.recognize("सेटिंग्स खोलो").best.intent)
    }

    @Test fun keepsClauseBoundaries() {"""),
])
print("ok")
