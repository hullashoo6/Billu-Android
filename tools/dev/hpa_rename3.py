import io, os, re
root = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\java"
n = 0
for d, _, fs in os.walk(root):
    for f in fs:
        if not f.endswith(".kt"): continue
        p = os.path.join(d, f)
        s = io.open(p, encoding="utf-8").read()
        t = s.replace("'फोन सहायक'", "'बिल्लू'")
        if t != s:
            io.open(p, "w", encoding="utf-8", newline="\n").write(t); n += 1; print("renamed in", f)
# Version catalog + dependency
cat = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\gradle\libs.versions.toml"
s = io.open(cat, encoding="utf-8").read()
if "vosk" not in s:
    s = s.replace("[versions]\n", "[versions]\nvosk = \"0.3.47\"\njna = \"5.13.0\"\n", 1)
    s = s.replace("[libraries]\n", "[libraries]\nvosk-android = { group = \"com.alphacephei\", name = \"vosk-android\", version.ref = \"vosk\" }\njna = { group = \"net.java.dev.jna\", name = \"jna\", version.ref = \"jna\" }\n", 1)
    io.open(cat, "w", encoding="utf-8", newline="\n").write(s)
g = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\build.gradle.kts"
s = io.open(g, encoding="utf-8").read()
if "vosk" not in s:
    s = s.replace("    implementation(project(\":engine\"))\n",
        "    implementation(project(\":engine\"))\n    // Offline wake word \"बिल्लू\" (Apache-2.0); JNA is needed as an AAR for its native bridge.\n    implementation(libs.vosk.android) { exclude(group = \"net.java.dev.jna\") }\n    implementation(libs.jna) { artifact { type = \"aar\" } }\n", 1)
    io.open(g, "w", encoding="utf-8", newline="\n").write(s)
print("ok", n)
