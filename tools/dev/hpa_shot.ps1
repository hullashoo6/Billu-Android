param([string]$name = "shot", [switch]$launch)
$adb = 'C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe'
if ($launch) { & $adb shell am start -W -n app.sahayak/.ui.MainActivity | Select-String 'TotalTime|WaitTime|Status' ; Start-Sleep 3 }
$out = "C:\Users\Public\hpa_$name.png"
cmd /c "`"$adb`" exec-out screencap -p > `"$out`""
Add-Type -AssemblyName System.Drawing
$img = [System.Drawing.Image]::FromFile($out)
$w = [int]($img.Width / 2.5); $h = [int]($img.Height / 2.5)
$bmp = New-Object System.Drawing.Bitmap $w, $h
$g = [System.Drawing.Graphics]::FromImage($bmp); $g.DrawImage($img, 0, 0, $w, $h)
$small = "C:\Users\Public\hpa_${name}_s.png"; $bmp.Save($small, [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $bmp.Dispose(); $img.Dispose()
$small
