import io
p = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak\speech\WakeWordService.kt"
s = io.open(p, encoding="utf-8").read()
def rep(a, b):
    global s
    assert a in s, a[:60]
    s = s.replace(a, b, 1)
# Count recordings instead of matching session ids (other apps' details are hidden by Android).
rep("""            val mine = mySessionId
            val others = configs.any { it.clientAudioSessionId != mine }""",
    """            val ours = if (speech != null) 1 else 0
            val others = configs.size > ours""")
rep("""    @Volatile private var mySessionId = -1""", "")
rep("""
            // Our own capture is the one that appeared just now; remember its session.
            main.postDelayed({
                getSystemService(AudioManager::class.java).activeRecordingConfigurations
                    .lastOrNull()?.let { mySessionId = it.clientAudioSessionId }
            }, 300)""", "")
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("ok")
