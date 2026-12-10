$adb = "C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb shell input keyevent KEYCODE_WAKEUP
& $adb shell input tap 130 1338      # pencil: open the text box
Start-Sleep 1
& $adb shell uiautomator dump /sdcard/ui.xml | Out-Null
$xml = & $adb shell cat /sdcard/ui.xml
$m = [regex]::Match($xml, 'class="android.widget.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
if ($m.Success) { $x = ([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2; $y = ([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2; & $adb shell input tap $x $y } else { "no edittext" }
Start-Sleep 1
& $adb shell input text "phone%ssilent%skar%sdo"
& $adb shell input keyevent KEYCODE_ENTER
Start-Sleep 2
Start-Sleep 1
& C:\Users\Public\hpa_shot.ps1 -name confirm
Start-Sleep 18
& $adb shell input keyevent KEYCODE_WAKEUP
& C:\Users\Public\hpa_shot.ps1 -name pointing
