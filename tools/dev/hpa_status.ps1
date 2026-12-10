& C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe devices -l
"--- build log"
Get-Content C:\Users\Public\hpa_build.log | Select-String 'EXIT|BUILD|Lint found|What went wrong|^e:' | Select -First 15
"--- apks"
Get-ChildItem -Recurse C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\build\outputs\apk -Filter *.apk -ErrorAction SilentlyContinue | % { $_.FullName + '  ' + $_.Length }
"--- emu install"
Get-Content C:\Users\Public\hpa_emu_install.log -Tail 2
