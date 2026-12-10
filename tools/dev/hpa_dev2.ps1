$adb = "C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe"
"model: " + (& $adb shell getprop ro.product.model) + " / " + (& $adb shell getprop ro.product.manufacturer)
"android: " + (& $adb shell getprop ro.build.version.release) + " sdk " + (& $adb shell getprop ro.build.version.sdk)
"soc: " + (& $adb shell getprop ro.soc.model) + " " + (& $adb shell getprop ro.board.platform)
"size: " + (& $adb shell wm size) + " density: " + (& $adb shell wm density)
"font_scale: " + (& $adb shell settings get system font_scale)
"mem: " + ((& $adb shell cat /proc/meminfo) | Select-Object -First 2)
"recognizer: " + (& $adb shell settings get secure voice_recognition_service)
"assistant: " + (& $adb shell settings get secure assistant)
"tts: " + (& $adb shell settings get secure tts_default_synth)
"tts pkgs: " + ((& $adb shell pm list packages) | Select-String "tts|speech|lool|nbu.files" | ForEach-Object { $_.ToString() }) -join ", "
