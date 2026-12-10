import io
A = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak"
def edit(p, pairs):
    s = io.open(p, encoding="utf-8").read()
    for a, b in pairs:
        assert a in s, (p[-40:], a[:80])
        s = s.replace(a, b, 1)
    io.open(p, "w", encoding="utf-8", newline="\n").write(s)

edit(A + r"\speech\SpeechInput.kt", [
 ("        val tries = listOf(\n",
  "        val tries = listOf(\n            // Google's public \"download a recognition language\" dialog (verified on a Lava LXX503: shows \"Download हिन्दी (भारत)\").\n            Intent(\"com.google.recognition.action.DOWNLOAD_LANGUAGE\").setPackage(GOOGLE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, \"hi-IN\"),\n"),
])
edit(A + r"\ui\AssistantViewModel.kt", [
 ("            speakGuide(\"Google की भाषा वाली सूची खुल गई है। उसमें 'हिन्दी' या 'Hindi (India)' ढूँढिए और उसके आगे वाले डाउनलोड के निशान को दबाइए। डाउनलोड पूरा होने पर पीछे आइए — फिर मैं आपकी बात बहुत अच्छे से समझूँगा।\")",
  "            speakGuide(\"स्क्रीन पर Google की एक छोटी खिड़की खुली है — उसमें नीचे दाईं ओर नीले 'Download' शब्द को दबाइए। लगभग साठ एमबी का पैक आएगा। उसके बाद मैं बिना इंटरनेट आपकी बात बहुत अच्छे से समझूँगा।\")"),
])
# Floating cat: start a bit higher so it does not sit on dialog buttons in the middle of the screen
edit(A + r"\quickaccess\BubbleService.kt", [
 ("            y = (resources.displayMetrics.heightPixels * 0.55).toInt()", "            y = (resources.displayMetrics.heightPixels * 0.72).toInt()"),
])
print("ok")
