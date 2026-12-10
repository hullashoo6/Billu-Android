$ErrorActionPreference = 'Stop'
$R = 'C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant'
$S = 'C:\Users\mengh\AndroidStudioProjects\SlapPhone'
New-Item -ItemType Directory -Force $R, "$R\gradle\wrapper" | Out-Null
Copy-Item "$S\gradlew","$S\gradlew.bat" $R -Force
Copy-Item "$S\gradle\wrapper\*" "$R\gradle\wrapper\" -Force
"sdk.dir=C\:\\Users\\mengh\\AppData\\Local\\Android\\Sdk" | Set-Content -Encoding ascii "$R\local.properties"
$dirs = @(
 'engine\src\main\kotlin\app\sahayak\engine',
 'engine\src\test\kotlin\app\sahayak\engine',
 'engine\src\test\resources\corpus',
 'app\src\main\java\app\sahayak',
 'app\src\main\res\values','app\src\main\res\xml','app\src\main\res\drawable','app\src\main\res\layout','app\src\main\res\mipmap-anydpi-v26',
 'app\src\test\java\app\sahayak','app\src\androidTest\java\app\sahayak',
 'documentation','scripts','.github\workflows'
)
foreach ($d in $dirs) { New-Item -ItemType Directory -Force "$R\$d" | Out-Null }
Get-ChildItem $R -Recurse -Depth 1 -Name
