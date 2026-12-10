$ErrorActionPreference = 'Stop'
$xml = (Invoke-WebRequest https://dl.google.com/android/repository/repository2-3.xml -UseBasicParsing -TimeoutSec 60).Content
$m = [regex]::Matches($xml, 'commandlinetools-win-\d+_latest\.zip') | % Value | Sort-Object -Unique
$m
$pl = [regex]::Matches($xml, 'path="platforms;android-[0-9.]+"') | % Value | Select -Last 6
$pl
$bt = [regex]::Matches($xml, 'path="build-tools;[0-9.]+"') | % Value | Select -Last 4
$bt
