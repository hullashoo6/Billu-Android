import io, os
ROOT = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant"
A = ROOT + r"\app\src\main\java\app\sahayak"
def edit(p, pairs):
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (p[-40:], a[:80])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

# 1) library: 1.12.14 (includes the espeak-ng phonemizer that Piper voices need; 2.x does not)
edit(ROOT + r"\app\build.gradle.kts", [
 ("    // On-device neural Hindi voice (sherpa-onnx v2.0.3, Apache-2.0), from its GitHub release.\n    implementation(files(\"libs/sherpa-onnx-2.0.3.aar\"))",
  "    // On-device neural Hindi voice (sherpa-onnx v1.12.14, Apache-2.0), from its GitHub release.\n    // Not 2.x: those builds dropped the espeak-ng phonemizer, so Piper voices produce no audio (seen on device).\n    implementation(files(\"libs/sherpa-onnx-1.12.14.aar\"))"),
])
old = ROOT + r"\app\libs\sherpa-onnx-2.0.3.aar"
if os.path.exists(old): os.remove(old)

# 2) NeuralVoice reports whether anything was actually played
p = A + r"\speech\NeuralVoice.kt"
edit(p, [
 ("onPulse: () -> Unit, onDone: () -> Unit) {", "onPulse: () -> Unit, onDone: (played: Boolean) -> Unit) {"),
 ("            if (t == null || my != generation) { onDone(); return@execute }", "            if (t == null || my != generation) { onDone(false); return@execute }"),
 ("                    val pcm = audio.samples\n", "                    val pcm = audio.samples\n                    if (pcm.isEmpty()) { Log.w(TAG, \"no audio for a sentence\"); if (!started) { failed = true; break } else continue }\n"),
 ("                onDone()\n            }\n        }\n    }", "                onDone(started)\n            }\n        }\n    }"),
])

# 3) SpeechOutput: fall back to the phone's voice if the natural voice played nothing; system-voice preview
p = A + r"\speech\SpeechOutput.kt"
edit(p, [
 ("                onDone = { if (my == utterance) _speaking.value = false })\n            return\n        }",
  """                onDone = { played ->
                    if (my != utterance) return@speak
                    if (played) _speaking.value = false
                    else android.os.Handler(context.mainLooper).post { if (my == utterance) speakWithPhoneVoice(text, pitchOverride) }
                })
            return
        }
        speakWithPhoneVoice(text, pitchOverride)
    }

    /** The phone's own text-to-speech voice (fallback, and for previewing those voices). */
    fun speakWithPhoneVoice(text: String, pitchOverride: Float? = null) {"""),
])
s = io.open(p, encoding="utf-8").read()
# the original body continued with `val t = tts` etc.; nothing else to change
io.open(p, "w", encoding="utf-8", newline="\n").write(s)

# 4) ViewModel: "सुनें" next to a phone voice plays THAT voice; separate preview for बिल्लू's voice
edit(A + r"\ui\AssistantViewModel.kt", [
 ("""    fun previewVoice(name: String) {
        val s = settings.value
        c.speechOut.configure(s.speechRate, s.voicePitch, name, s.naturalVoice)
        c.speechOut.speak("नमस्ते! मैं बिल्लू हूँ। क्या यह आवाज़ आपको पसंद है?")
    }""",
  """    fun previewVoice(name: String) {
        val s = settings.value
        c.speechOut.configure(s.speechRate, s.voicePitch, name, s.naturalVoice)
        c.speechOut.speak("नमस्ते! मैं बिल्लू हूँ। क्या यह आवाज़ आपको पसंद है?")
    }

    /** Plays one of the phone's own voices, even while बिल्लू's natural voice is on. */
    fun previewPhoneVoice(name: String) {
        val s = settings.value
        c.speechOut.configure(s.speechRate, s.voicePitch, name, s.naturalVoice)
        c.speechOut.stop()
        c.speechOut.speakWithPhoneVoice("नमस्ते! मैं बिल्लू हूँ। क्या यह आवाज़ आपको पसंद है?")
    }"""),
])
edit(A + r"\ui\Screens.kt", [
 ("                    vm.updateSettings { it.copy(voiceName = v.name) }\n                    vm.previewVoice(v.name)",
  "                    vm.updateSettings { it.copy(voiceName = v.name) }\n                    vm.previewPhoneVoice(v.name)"),
 ("        Text(\"आवाज़ चुनिए\", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))",
  "        OutlinedButton(onClick = { vm.previewVoice(s.voiceName) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(top = 4.dp)) { Text(\"बिल्लू की आवाज़ सुनें\") }\n        Text(if (s.naturalVoice) \"फोन की आवाज़ें (बिल्लू की आवाज़ बंद करने पर काम आती हैं)\" else \"आवाज़ चुनिए\", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))"),
])
print("ok")
