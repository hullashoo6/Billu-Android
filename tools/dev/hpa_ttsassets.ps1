$src = "C:\Users\Public\hpa_models\tts\vits-piper-hi_IN-priyamvada-medium"
$dst = "C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\app\src\main\assets\tts-hi"
Remove-Item $dst -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force $dst | Out-Null
Copy-Item "$src\hi_IN-priyamvada-medium.onnx" "$dst\model.onnx"
Copy-Item "$src\tokens.txt" "$dst\tokens.txt"
Copy-Item "$src\MODEL_CARD" "$dst\MODEL_CARD.txt"
Copy-Item "$src\espeak-ng-data" "$dst\espeak-ng-data" -Recurse
# Only Hindi (and English, for mixed words) pronunciation dictionaries are needed.
Get-ChildItem "$dst\espeak-ng-data" -Filter *_dict | Where-Object { $_.Name -notin @('hi_dict','en_dict') } | Remove-Item
Get-ChildItem "$dst\espeak-ng-data" -Recurse -File | Measure-Object Length -Sum | ForEach-Object { "espeak files: " + $_.Count + "  MB: " + [math]::Round($_.Sum / 1MB, 1) }
"total MB: " + [math]::Round(((Get-ChildItem $dst -Recurse -File | Measure-Object Length -Sum).Sum / 1MB), 1)
Get-Content "$dst\MODEL_CARD.txt"
