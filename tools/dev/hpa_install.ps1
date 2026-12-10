$adb = 'C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe'
"android=" + (& $adb shell getprop ro.build.version.release) + " sdk=" + (& $adb shell getprop ro.build.version.sdk) + " oneui=" + (& $adb shell getprop ro.build.version.oneui)
"ram=" + ((& $adb shell cat /proc/meminfo | Select -First 1))
"cpu=" + (& $adb shell getprop ro.soc.model) + " " + (& $adb shell getprop ro.board.platform)
"locale=" + (& $adb shell getprop persist.sys.locale)
"recognizers:"; & $adb shell cmd package query-services -a android.speech.RecognitionService | Select-String 'packageName|name=' | Select -First 6
"tts:"; & $adb shell cmd package query-services -a android.intent.action.TTS_SERVICE | Select-String 'packageName' | Select -First 4
"install:"; & $adb install -r -g C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\build\outputs\apk\debug\app-debug.apk
