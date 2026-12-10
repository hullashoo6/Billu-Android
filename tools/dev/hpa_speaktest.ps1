$adb = "C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb install -r -g C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\build\outputs\apk\debug\app-debug.apk | Select-Object -Last 1
& $adb logcat -c
& $adb shell input keyevent KEYCODE_WAKEUP
& $adb shell am start -n app.sahayak/.ui.MainActivity | Out-Null
Start-Sleep 6
& $adb shell uiautomator dump /sdcard/ui.xml | Out-Null
$xml = (& $adb shell cat /sdcard/ui.xml) -join ''
$m = [regex]::Match($xml, 'text="बैटरी कितनी है"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
if ($m.Success) {
  $x = ([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2; $y = ([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2
  & $adb shell input tap $x $y; "tapped battery example"
} else { "example not found" }
Start-Sleep 7
& $adb logcat -d | Select-String -Pattern 'BilluVoice|sherpa-onnx.*(Fail|fail|error|Error)|phoneme|AndroidRuntime' | Select-Object -Last 15
