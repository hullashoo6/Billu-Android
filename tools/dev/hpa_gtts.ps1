$adb = "C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe"
$d = & $adb shell dumpsys package com.google.android.tts
$out = @(); $grab = $false
foreach ($l in $d) {
  if ($l -match 'Activity Resolver Table') { $grab = $true }
  if ($l -match 'Receiver Resolver Table|Service Resolver Table') { $grab = $false }
  if ($grab) { $out += $l }
}
$out | Select-Object -First 80
"---- try starting candidates (no UI is changed if they fail)"
foreach ($a in @(
  "com.google.android.libraries.speech.modelmanager.languagepack.settings.AddLanguagesActivity",
  "com.google.android.libraries.speech.modelmanager.languagepack.settings.SettingsActivity")) {
  "$a -> " + ((& $adb shell am start -a $a -p com.google.android.tts 2>&1) -join ' ')
  Start-Sleep 2
  & $adb shell input keyevent KEYCODE_BACK
}
