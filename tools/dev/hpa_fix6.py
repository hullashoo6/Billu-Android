import pathlib
E = pathlib.Path(r"C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant\engine\src\main\kotlin\app\sahayak\engine")
def sub(path, old, new):
    p = E / path; s = p.read_text(encoding="utf-8")
    if old not in s: raise SystemExit(f"NOT FOUND in {path}: {old[:90]}")
    p.write_text(s.replace(old, new, 1), encoding="utf-8")
sub("intent/Clause.kt", '(t.endsWith("ो") || t.endsWith("िए")', '(t.endsWith("ो") || t.endsWith("ओ") || t.endsWith("इए") || t.endsWith("िए")')
sub("intent/Matchers.kt", "        PRIVACY, RELATION, EVENT, SELFIE, SCAN, QR, YOUTUBE, NEARBY, HOME, OFFICE, WEATHER, NEWS)",
    "        PRIVACY, RELATION, EVENT, SELFIE, SCAN, QR, YOUTUBE, NEARBY, HOME, OFFICE, WEATHER, NEWS, NETWORK, DATA_USAGE, UPDATE,\n        DATE, TIME, TTS_VOICE, ZOOM, MAGNIFY, DEFAULT, ASSISTANT, TEXT_SIZE, NIGHT_LIGHT, PASSWORD)")
print("ok")
