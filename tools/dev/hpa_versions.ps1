$ProgressPreference = 'SilentlyContinue'
$arts = @(
 'g|com.android.tools.build|gradle',
 'g|androidx.compose|compose-bom',
 'g|androidx.activity|activity-compose',
 'g|androidx.lifecycle|lifecycle-viewmodel-compose',
 'g|androidx.lifecycle|lifecycle-runtime-compose',
 'g|androidx.core|core-ktx',
 'g|androidx.datastore|datastore-preferences',
 'g|androidx.navigation|navigation-compose',
 'g|androidx.test.ext|junit',
 'g|androidx.test|runner',
 'g|androidx.test.uiautomator|uiautomator',
 'c|org.jetbrains.kotlin|kotlin-gradle-plugin',
 'c|org.jetbrains.kotlinx|kotlinx-coroutines-core',
 'c|junit|junit'
)
foreach ($a in $arts) {
  $p = $a.Split('|'); $path = $p[1].Replace('.','/') + '/' + $p[2] + '/maven-metadata.xml'
  $base = if ($p[0] -eq 'g') { 'https://dl.google.com/android/maven2/' } else { 'https://repo.maven.apache.org/maven2/' }
  try {
    [xml]$x = (Invoke-WebRequest ($base + $path) -UseBasicParsing -TimeoutSec 30).Content
    $stable = $x.metadata.versioning.versions.version | ? { $_ -notmatch 'alpha|beta|rc|RC|dev|Beta|M\d|eap' } | Select -Last 3
    "$($p[1]):$($p[2]) -> $($stable -join ', ')"
  } catch { "$($p[2]) FAILED $($_.Exception.Message)" }
}
