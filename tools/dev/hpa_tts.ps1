Set-Location C:\Users\Public\hpa_models
Remove-Item tts -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory tts | Out-Null
tar -xjf vits-hi.tar.bz2 -C tts
Get-ChildItem tts -Recurse -File | Where-Object { $_.Length -gt 100000 -or $_.Name -match 'tokens|README|MODEL|LICENSE|json' } | ForEach-Object { "{0,12} {1}" -f $_.Length, $_.FullName.Substring(30) }
"files: " + (Get-ChildItem tts -Recurse -File).Count + "  MB: " + [math]::Round(((Get-ChildItem tts -Recurse -File | Measure-Object Length -Sum).Sum / 1MB), 1)
$meta = (Invoke-WebRequest -UseBasicParsing https://repo1.maven.org/maven2/com/k2fsa/sherpa/onnx/sherpa-onnx-android/maven-metadata.xml).Content
"maven: " + ([regex]::Matches($meta, '<version>([^<]+)</version>') | Select-Object -Last 5 | ForEach-Object { $_.Groups[1].Value }) -join ', '
