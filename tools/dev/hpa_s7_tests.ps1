$adb = 'C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$root = 'C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\build\outputs\apk'
$log = 'C:\Users\Public\hpa_s7_tests.log'
"start $(Get-Date)" | Out-File $log
& $adb shell input keyevent KEYCODE_WAKEUP
& $adb install -r -g "$root\debug\app-debug.apk" *>> $log
& $adb install -r -g "$root\androidTest\debug\app-debug-androidTest.apk" *>> $log
$inst = (& $adb shell pm list instrumentation) | Select-String 'sahayak' | Select -First 1
$runner = ($inst -replace '^instrumentation:', '' -replace ' \(target=.*$', '').Trim()
& $adb logcat -c
foreach ($c in 'BilluFilamentLoadTest','OnDeviceCapabilityTest','WakeWordTest') {
  "== $c" | Out-File $log -Append
  & $adb shell am instrument -w -e class "app.sahayak.$c" $runner *>> $log
}
& $adb logcat -d -s SahayakQA:I *>> $log
"EXIT=done" | Out-File $log -Append
