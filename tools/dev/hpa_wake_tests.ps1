$adb = 'C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$root = 'C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\build\outputs\apk'
$log = 'C:\Users\Public\hpa_wake_tests.log'
"start $(Get-Date)" | Out-File $log
& $adb install -r -g "$root\debug\app-debug.apk" *>> $log
& $adb install -r -g "$root\androidTest\debug\app-debug-androidTest.apk" *>> $log
$inst = (& $adb shell pm list instrumentation) | Select-String 'sahayak' | Select -First 1
"instr: $inst" | Out-File $log -Append
$runner = ($inst -replace '^instrumentation:', '' -replace ' \(target=.*$', '').Trim()
& $adb logcat -c
& $adb shell am instrument -w -e class app.sahayak.WakeWordTest $runner *>> $log
& $adb logcat -d -s SahayakQA:I BilluHeard:I *>> $log
"EXIT=done" | Out-File $log -Append
