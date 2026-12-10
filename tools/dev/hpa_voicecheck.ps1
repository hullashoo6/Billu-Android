$adb = "C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe"
$apk = "C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\build\outputs\apk\debug\app-debug.apk"
"apk MB: " + [math]::Round((Get-Item $apk).Length / 1MB, 1) + "  built: " + (Get-Item $apk).LastWriteTime
& $adb install -r -g $apk | Select-Object -Last 1
& $adb logcat -c
& $adb shell input keyevent KEYCODE_WAKEUP
& $adb shell am start -n app.sahayak/.ui.MainActivity | Out-Null
Start-Sleep 6
# tap the cat's head (centre of the screen, upper middle) -> it speaks a short line
& $adb shell input tap 360 900
Start-Sleep 6
& $adb logcat -d -s BilluVoice:* BilluHeard:* AndroidRuntime:E | Select-Object -Last 20
& C:\Users\Public\hpa_shot.ps1 -name voice
