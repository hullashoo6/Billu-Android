import io
R = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak"
def edit(rel, pairs):
    p = R + rel
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (rel, a[:70])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

edit(r"\ui\AssistantViewModel.kt", [
 # remember what was heard; log it in debug builds only
 ("WakeWordService.resume(); submit(bestAlternative(ev.alternatives)) }",
  "WakeWordService.resume()\n                if (app.sahayak.BuildConfig.DEBUG) android.util.Log.i(\"BilluHeard\", ev.alternatives.joinToString(\" | \"))\n                heardByVoice = true\n                submit(bestAlternative(ev.alternatives)) }"),
 # not understood: say what was heard, and listen again once if it came from the voice
 ("                is Action.Say -> say(a.text, when (a.kind) {",
  """                is Action.Say -> if (a.kind == SayKind.NOT_UNDERSTOOD) {
                    val heard = _state.value.transcript.lastOrNull { it.fromUser }?.text.orEmpty()
                    val retry = heardByVoice && !retriedOnce
                    say("मैंने सुना: “$heard” — पर इसका मतलब समझ नहीं पाया। " +
                        if (retry) "एक बार फिर बोलिए, जैसे “टॉर्च जला दो” या “बैटरी कितनी है”।" else "आप “मैं क्या कर सकता हूँ” वाली सूची से भी चुन सकते हैं।",
                        ExecutionStatus.FAILED)
                    if (retry) { retriedOnce = true; listenAgainAfterSpeaking() }
                } else say(a.text, when (a.kind) {"""),
 ("    private fun addUserTurn(t: String)",
  """    /** The last input came from the microphone (not typed). */
    private var heardByVoice = false
    private var retriedOnce = false

    /** After बिल्लू finishes speaking, opens the microphone once more (only after a misunderstanding). */
    private fun listenAgainAfterSpeaking() {
        viewModelScope.launch {
            delay(400)
            c.speechOut.speaking.first { !it }
            delay(250)
            if (_state.value.phase != Phase.LISTENING && hasMicPermission()) onMicTapped(true)
        }
    }

    private fun addUserTurn(t: String)"""),
])
p = R + r"\ui\AssistantViewModel.kt"
s = io.open(p, encoding="utf-8").read()
# Typed input resets the voice flags; a successful voice command resets the retry.
s = s.replace("        hintJob?.cancel()\n        _state.update { it.copy(pointAt = null) }\n        if (handleCatTalk(t)) return\n",
              "        hintJob?.cancel()\n        _state.update { it.copy(pointAt = null) }\n        val fromVoice = heardByVoice; heardByVoice = false\n        if (!fromVoice) retriedOnce = false\n        heardByVoice = fromVoice\n        if (handleCatTalk(t)) return\n", 1)
s = s.replace("    private suspend fun report(cmd: Command, r: ExecutionResult) {\n",
              "    private suspend fun report(cmd: Command, r: ExecutionResult) {\n        retriedOnce = false; heardByVoice = false\n", 1)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)

edit(r"\ui\QuickAssistActivity.kt", [
 ("                                style = MaterialTheme.typography.bodyLarge, maxLines = 7,\n                                modifier = Modifier.weight(1f).padding(start = 12.dp, top = 12.dp),\n                            )",
  """                                style = MaterialTheme.typography.bodyLarge, maxLines = 7,
                                modifier = Modifier.weight(1f).padding(start = 12.dp, top = 12.dp),
                            )
                        }
                        st.transcript.lastOrNull { it.fromUser }?.takeIf { st.phase != Phase.LISTENING }?.let {
                            Text("आपने कहा: ${it.text}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))"""),
])
print("ok")
