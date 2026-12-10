$libs = "C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\libs"
New-Item -ItemType Directory -Force $libs | Out-Null
$aar = "$libs\sherpa-onnx-2.0.3.aar"
if (-not (Test-Path $aar)) { curl.exe -L -s -o $aar https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-2.0.3.aar }
"aar bytes: " + (Get-Item $aar).Length
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z = [System.IO.Compression.ZipFile]::OpenRead($aar)
$z.Entries | Where-Object { $_.FullName -match '^jni/|classes.jar|AndroidManifest' } | ForEach-Object { "{0,10} {1}" -f $_.Length, $_.FullName }
$cj = $z.Entries | Where-Object { $_.FullName -eq 'classes.jar' }
$tmp = "$env:TEMP\sherpa_classes.jar"
[System.IO.Compression.ZipFileExtensions]::ExtractToFile($cj, $tmp, $true)
$z.Dispose()
$c = [System.IO.Compression.ZipFile]::OpenRead($tmp)
$c.Entries | Where-Object { $_.FullName -match 'OfflineTts|GeneratedAudio' } | ForEach-Object { $_.FullName }
$c.Dispose()
