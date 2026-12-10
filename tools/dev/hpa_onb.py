import io
p = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java\app\sahayak\ui\Screens.kt"
s = io.open(p, encoding="utf-8").read()
pairs = [
 ("• माइक सिर्फ़ तब चलता है जब आप माइक बटन दबाते हैं। हम आवाज़ रिकॉर्ड करके नहीं रखते।",
  "• माइक तब चलता है जब आप माइक बटन दबाते हैं — या, अगर आपने \"बिल्लू\" बोलकर जगाना चालू किया है, तो स्क्रीन चालू होने पर सिर्फ़ \"बिल्लू\" नाम सुनने के लिए। यह पहचान फोन में ही होती है; आवाज़ कहीं भेजी या रखी नहीं जाती।"),
 ("मैं आपका फोन सहायक हूँ। आप हिंदी में बोलिए",
  "मैं बिल्लू हूँ, आपका फोन सहायक। आप हिंदी में बोलिए"),
 ("• माइक सिर्फ़ तब चलेगा जब आप माइक बटन दबाएँगे।\\n",
  "• माइक तभी चलेगा जब आप माइक दबाएँगे। चाहें तो सेटिंग में \\\"बिल्लू\\\" बोलकर जगाना चालू कर सकते हैं।\\n"),
]
for a, b in pairs:
    assert a in s, a[:40]
    s = s.replace(a, b, 1)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)

g = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\build.gradle.kts"
t = io.open(g, encoding="utf-8").read()
if "abiFilters" not in t:
    t = t.replace("            isShrinkResources = true\n",
      "            isShrinkResources = true\n            // Phones only (the wake-word engine ships native code per CPU type).\n            ndk { abiFilters += listOf(\"arm64-v8a\", \"armeabi-v7a\") }\n", 1)
    io.open(g, "w", encoding="utf-8", newline="\n").write(t)
print("ok")
