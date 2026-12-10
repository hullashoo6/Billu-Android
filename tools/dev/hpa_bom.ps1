$ProgressPreference = 'SilentlyContinue'
foreach ($v in '2026.04.01','2026.06.01','2026.08.00','2026.09.00','2026.11.01') {
  $r = Invoke-WebRequest "https://dl.google.com/android/maven2/androidx/compose/compose-bom/$v/compose-bom-$v.pom" -UseBasicParsing
  $pom = if ($r.Content -is [byte[]]) { [Text.Encoding]::UTF8.GetString($r.Content) } else { $r.Content }
  $f = [regex]::Match($pom, '<artifactId>foundation</artifactId>\s*<version>([^<]+)</version>').Groups[1].Value
  $m3 = [regex]::Match($pom, '<artifactId>material3</artifactId>\s*<version>([^<]+)</version>').Groups[1].Value
  "$v foundation=$f material3=$m3"
}
