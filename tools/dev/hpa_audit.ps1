$sdk = "$env:LOCALAPPDATA\Android\Sdk"
"SDK exists: $(Test-Path $sdk)"
if (Test-Path $sdk) {
  "platforms:"; Get-ChildItem "$sdk\platforms" -Name -ErrorAction SilentlyContinue
  "build-tools:"; Get-ChildItem "$sdk\build-tools" -Name -ErrorAction SilentlyContinue
  "adb:"; Test-Path "$sdk\platform-tools\adb.exe"
  "emulator:"; Test-Path "$sdk\emulator\emulator.exe"
  "sysimages:"; Get-ChildItem "$sdk\system-images" -Recurse -Depth 2 -Name -ErrorAction SilentlyContinue
}
"ANDROID_HOME=$env:ANDROID_HOME JAVA_HOME=$env:JAVA_HOME"
"studio jbr: $(Test-Path 'C:\Program Files\Android\Android Studio\jbr\bin\java.exe')"
"gradle dists:"; Get-ChildItem "$env:USERPROFILE\.gradle\wrapper\dists" -Name -ErrorAction SilentlyContinue
"projects:"; Get-ChildItem "$env:USERPROFILE\AndroidStudioProjects" -Name
"avds:"; Get-ChildItem "$env:USERPROFILE\.android\avd" -Name -ErrorAction SilentlyContinue
git --version
try { "google maven: " + (Invoke-WebRequest https://dl.google.com/android/maven2/master-index.xml -UseBasicParsing -TimeoutSec 10).StatusCode } catch { "google maven: $($_.Exception.Message)" }
try { "maven central: " + (Invoke-WebRequest https://repo.maven.apache.org/maven2/ -UseBasicParsing -TimeoutSec 10).StatusCode } catch { "central: $($_.Exception.Message)" }
