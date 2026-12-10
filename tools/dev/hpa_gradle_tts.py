import io
g = r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\build.gradle.kts"
s = io.open(g, encoding="utf-8").read()
if "sherpa-onnx" not in s:
    s = s.replace("    implementation(libs.jna) { artifact { type = \"aar\" } }\n",
        "    implementation(libs.jna) { artifact { type = \"aar\" } }\n    // On-device neural Hindi voice (sherpa-onnx v2.0.3, Apache-2.0), from its GitHub release.\n    implementation(files(\"libs/sherpa-onnx-2.0.3.aar\"))\n", 1)
    s = s.replace("        androidResources { localeFilters += listOf(\"hi\") }\n",
        "        androidResources {\n            localeFilters += listOf(\"hi\")\n            // Voice model is read straight from the APK; storing it uncompressed avoids an extra copy in RAM.\n            noCompress += listOf(\"onnx\")\n        }\n", 1)
    io.open(g, "w", encoding="utf-8", newline="\n").write(s)
print("ok", "sherpa" in s, "noCompress" in s)
