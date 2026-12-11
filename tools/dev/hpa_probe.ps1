cd C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$p = (Get-ChildItem engine\src\test -Recurse -Filter probe.txt).FullName
Copy-Item C:\Users\Public\hpa_probe_bare.txt $p -Force
cmd /c C:\Users\Public\hpa_gradle.cmd :engine:test --tests app.sahayak.engine.ProbeTest
Copy-Item C:\Users\Public\hpa_probe_orig.txt $p -Force
Select-String -Path C:\Users\Public\hpa_build.log -Pattern '^e: |BUILD|EXIT=' | ForEach-Object { $_.Line }
python -c "import io,re,sys;s=io.open(r'engine\build\reports\corpus\probe.txt',encoding='utf-8').read();s=re.sub(r' clause=\[.*?\]\n','\n',s,flags=re.S);s=s.replace('\n   \u2192 ',' -> ').replace('\n   \u21d2 ',' => ');sys.stdout.reconfigure(encoding='utf-8');print('\n'.join(l[:105] for l in s.split('\n')))"
