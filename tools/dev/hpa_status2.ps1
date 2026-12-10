do { Start-Sleep 5 } until ((Get-Content C:\Users\Public\hpa_build.log -Raw) -match 'EXIT=')
Get-Content C:\Users\Public\hpa_build.log | Select-String -Pattern 'e: |BUILD|EXIT='
if ((Get-Content C:\Users\Public\hpa_build.log -Raw) -notmatch 'EXIT=0') { return }
$adb = "C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb install -r -g C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\build\outputs\apk\debug\app-debug.apk | Select-Object -Last 1
& $adb logcat -c
& $adb shell input keyevent KEYCODE_WAKEUP
& $adb shell am start -n app.sahayak/.ui.MainActivity | Out-Null
Start-Sleep 7
& $adb logcat -d -s BilluHeard:* BilluVoice:* AndroidRuntime:E | Out-File -Encoding utf8 C:\Users\Public\hpa_status2.txt
& C:\Users\Public\hpa_shot.ps1 -name status2
