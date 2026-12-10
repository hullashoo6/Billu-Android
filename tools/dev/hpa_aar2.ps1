$libs = "C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\libs"
$aar = "$libs\sherpa-onnx-1.12.14.aar"
if (-not (Test-Path $aar)) { curl.exe -L -s -o $aar https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.14/sherpa-onnx-1.12.14.aar }
"aar bytes: " + (Get-Item $aar).Length
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z = [System.IO.Compression.ZipFile]::OpenRead($aar)
$z.Entries | Where-Object { $_.FullName -match '^jni/arm64' } | ForEach-Object { "{0,10} {1}" -f $_.Length, $_.FullName }
$cj = $z.Entries | Where-Object { $_.FullName -eq 'classes.jar' }
$tmp = "$env:TEMP\sherpa1_classes.jar"
[System.IO.Compression.ZipFileExtensions]::ExtractToFile($cj, $tmp, $true)
$z.Dispose()
& "C:\Program Files\Android\Android Studio\jbr\bin\javap.exe" -cp $tmp com.k2fsa.sherpa.onnx.OfflineTtsModelConfig com.k2fsa.sherpa.onnx.OfflineTtsConfig | Select-String "public com.k2fsa"
