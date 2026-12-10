@echo off
set JAVA_HOME=C:\Program Files\Android\Android Studio\jbr
set ANDROID_HOME=C:\Users\mengh\AppData\Local\Android\Sdk
cd /d C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant
C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe shell input keyevent KEYCODE_WAKEUP
C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe logcat -c
call gradlew.bat --console=plain %* > C:\Users\Public\hpa_build.log 2>&1
echo EXIT=%ERRORLEVEL% >> C:\Users\Public\hpa_build.log
C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe logcat -d -s SahayakQA:I > C:\Users\Public\hpa_qa.log
