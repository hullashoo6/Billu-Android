$adb = 'C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe'
"display: " + ((& $adb shell dumpsys power | Select-String 'mWakefulness=|Display Power: state') -join ' ; ')
"locked: " + ((& $adb shell dumpsys window | Select-String 'mDreamingLockscreen|isKeyguardShowing|mShowingLockscreen' | Select -First 2) -join ' ; ')
"top: " + ((& $adb shell dumpsys activity activities | Select-String 'topResumedActivity' | Select -First 1))
"crashes:"; & $adb logcat -d -b crash -t 60
"app log:"; & $adb logcat -d -t 400 | Select-String 'app.sahayak|AndroidRuntime|FATAL' | Select -Last 25
