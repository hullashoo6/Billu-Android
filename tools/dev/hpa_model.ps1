$zip = "C:\Users\Public\hpa_models\vosk-model-small-hi-0.22.zip"
$tmp = "C:\Users\Public\hpa_models\x"
$dst = "C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\assets\model-hi"
Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
Expand-Archive $zip $tmp
$src = Get-ChildItem $tmp | Select-Object -First 1
Remove-Item $dst -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force (Split-Path $dst) | Out-Null
Copy-Item $src.FullName $dst -Recurse
# Vosk's StorageService unpacks assets once per model version, keyed by this file.
Set-Content -Path "$dst\uuid" -Value "vosk-model-small-hi-0.22" -NoNewline -Encoding ascii
Get-ChildItem $dst -Recurse -File | ForEach-Object { "{0,12} {1}" -f $_.Length, $_.FullName.Substring($dst.Length) }
"total MB: " + [math]::Round(((Get-ChildItem $dst -Recurse -File | Measure-Object Length -Sum).Sum / 1MB), 1)
