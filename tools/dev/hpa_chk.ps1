$adb = "C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb shell dumpsys power | Select-String "mWakefulness=" | Select-Object -First 1
& $adb logcat -d -b crash | Select-Object -Last 30
& $adb shell dumpsys activity activities | Select-String "topResumedActivity|mResumedActivity" | Select-Object -First 2
