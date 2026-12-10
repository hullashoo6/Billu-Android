$ErrorActionPreference = 'Stop'
$sdk = 'C:\Users\mengh\AppData\Local\Android\Sdk'
New-Item -ItemType Directory -Force "$sdk\cmdline-tools" | Out-Null
$zip = "$env:TEMP\cmdtools.zip"
$ProgressPreference = 'SilentlyContinue'
Invoke-WebRequest https://dl.google.com/android/repository/commandlinetools-win-17093898_latest.zip -OutFile $zip -UseBasicParsing
Expand-Archive $zip -DestinationPath "$env:TEMP\cmdtools_x" -Force
if (Test-Path "$sdk\cmdline-tools\latest") { Remove-Item -Recurse -Force "$sdk\cmdline-tools\latest" }
Move-Item "$env:TEMP\cmdtools_x\cmdline-tools" "$sdk\cmdline-tools\latest"
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$sm = "$sdk\cmdline-tools\latest\bin\sdkmanager.bat"
& $sm --version
& $sm --list 2>$null | Select-String 'platforms;android-3[4-9]|build-tools;3[5-9]|platform-tools|emulator |system-images;android-3[4-6];google_apis;x86_64' | Select -First 40
