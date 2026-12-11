# बिल्लू (Billu) — Handoff for the next session

Last updated: 2026-12-11 14:35 IST (session 3). Branch `main`; see §8 for the latest commit.
Read this whole file before doing anything. It replaces any earlier memory of the project.

---

## 1. What this project is

A **Hindi-first Android phone assistant** called **बिल्लू (Billu)**, built from the user's long
"MASTER DEVELOPMENT PROMPT — HINDI-FIRST NATIVE ANDROID PHONE ASSISTANT V1". The user speaks or types
Hindi / Hinglish / Roman Hindi; बिल्लू does phone tasks through official Android APIs and intents.

Mascot: **an original ginger-tabby cat drawn in code** (amber eyes, forehead stripes, cream muzzle, swaying
tail). The user first asked for "a Tom cat"; we deliberately did NOT copy Talking Tom / any existing character —
keep it original.

### Hard rules from the master prompt (still binding)
- Layer 1 only: official Android APIs/intents. **No cloud/LLM APIs, no paid APIs, no backend, no accounts, no ads/analytics.**
- **No INTERNET permission** in the app (still true). Local data only; backup disabled; history off by default; no personal data in logs (debug-only "BilluHeard" logs exist, release builds don't log).
- No root/ADB tricks/hidden APIs, **no AccessibilityService automation**, no security bypass.
- Hindi-only UI and speech. Honest result statuses (COMPLETED_AND_VERIFIED vs DELEGATED vs USER_ACTION_REQUIRED…), never claim a task was done when it wasn't.
- Risk policy: payments, OTP, passwords, factory reset, unlock are **prohibited**; destructive/high-risk things need confirmation.
- Don't publish, don't buy anything, don't create paid accounts, don't commit signing keys/secrets, don't claim tests passed unless actually run.
- On interruption: persist state (this file) so work resumes without repetition.

### Decisions the user made during the session (respect them)
| Topic | Decision |
|---|---|
| App name / icon | App is called **बिल्लू**; launcher icon is the cat's face (adaptive + monochrome). |
| Wake word | "बिल्लू" wakes it **only while the screen is on and phone unlocked**; off until the user enables it in Settings. Accepted: mic dot + some battery. |
| Wake-word model | Bundle the offline model in the APK (size growth accepted). |
| Voice | Wants a **natural, cute/childish** voice. Chose the on-device neural voice **Piper "priyamvada" (CC BY-NC-SA 4.0 → personal/non-commercial use only)**. Selling the app later would need a different voice. |
| Listening (speech-to-text) | Chose **Google's offline Hindi pack** (via Speech Services by Google). Not Google online. |
| Hindi pack download | User asked for it to start automatically; this turned out wrong on the Lava (see §6) — now a "पैक लगाएँ" button opens Google's own download dialog. |
| Tap guidance | Billu must say by voice where to tap and point with its paw (in-app); for other apps it can only describe by voice. |
| Next sessions | User will use incognito: everything must be in this repo. |
| Voice pitch (session 2) | User heard the natural voice on the Lava; wants it **higher / cuter**. Default pitch 1.25 → **1.4** (settings schema 3 migrates an untouched 1.25). Presets now प्यारी 1.5 / हल्की प्यारी 1.3 / सामान्य 1.0; slider 0.8–1.7. Awaiting user's opinion. |
| Google Hindi pack (session 2) | User confirmed it is **installed on the Lava**. The M05 also reports `googleHindiOffline=true`. |
| Seamless talk (session 2) | User wants "बिल्लू settings खोल दो" in **one breath** (previously the words after बिल्लू were lost) and **no waiting** through long "can't do" sentences before speaking again. Researched how Alexa/Google/TVs do it (rolling pre-roll buffer, keep the mic after the wake word, barge-in stops TTS, echo cancelling) and applied it (§3). |
| Strict wake word & voice-only popup (session 3) | User reported frequent false wake-ups during casual talk and asked that **only Billu (the cat) appear when summoned — no extra text, cards, or buttons**, purely voice-in / voice-out + task execution. Applied strict RMS/confidence/decoy wake gating and converted `QuickAssistActivity` to a cat-only voice popup (§3). |

---

## 2. Build environment (the user's Windows PC)

- The cloud container cannot reach Google Maven → **all builds run on the user's PC** through the Desktop Commander
  plugin tools (`mcp__remote-devices__plugin_8d52a3a6-…_desktop-commander__start_process / read_process_output / write_file / edit_block / read_file`).
  The cmd shell mangles inline PowerShell `$` vars → write `.ps1`/`.py` files and run them.
- Project: `C:\Users\mengh\AndroidStudioProjects\HindiPhoneAssistant` (git, branch `main`).
- JDK: `C:\Program Files\Android\Android Studio\jbr`. SDK: `C:\Users\mengh\AppData\Local\Android\Sdk` (platform 36, build-tools 36.1.0, platform-tools; installed with the user's consent).
- adb: `C:\Users\mengh\AppData\Local\Android\Sdk\platform-tools\adb.exe`. Python is available on the PC.
- Toolchain: Gradle 9.3.1, AGP 9.1.0 (built-in Kotlin), Kotlin 2.4.21, compile/target SDK 36, min SDK 26, Compose BOM 2026.06.01 (newest that compiles on API 36; Compose 1.12+ needs compileSdk 37 + AGP 9.5 — roadmap).
- Helper scripts (copies in `tools/dev/`, originals in `C:\Users\Public\`):
  - `hpa_gradle.cmd <tasks>` → runs gradlew, log in `C:\Users\Public\hpa_build.log`, ends with `EXIT=<code>`. **start_process often returns before the build ends: poll the log for `EXIT=`.**
  - `hpa_ct.cmd <tasks>` → like above + clears/dumps logcat tag `SahayakQA` to `C:\Users\Public\hpa_qa.log` (for connected tests).
  - `hpa_install.ps1` → `adb install -r -g` of the debug APK. `hpa_shot.ps1 -name X [-launch]` → screenshot to `C:\Users\Public\hpa_X_s.png` (downscaled 2.5×; tap coords = image coords × 2.5).
  - `hpa_commit.ps1 -msg "..."` → `git add -A` + commit with the Claude co-author lines.
  - Screen dozes quickly: send `adb shell input keyevent KEYCODE_WAKEUP` first. If the lock screen shows, ask the user to unlock (never type a PIN).
  - adb `input text` can't type Devanagari → type Roman Hindi (engine understands it) or use instrumented tests.
- **SDK note (session 3)**: `C:\Users\mengh\AppData\Local\Android\Sdk` was missing at start of session 3 and was freshly reinstalled (`platform-tools 37.0.4`, `platforms;android-36`, `build-tools 36.1.0` via SHA-1-verified `repository2-3.xml` archives + Gradle `36.0.0`, licenses accepted). Note that `sdkmanager` under Android Studio JBR failed PKIX TLS validation against `dl.google.com` on this host date (`2026-12-11`), whereas OS-verified HTTPS download worked cleanly.
- Test phones (one connected at a time):
  - **Lava LXX503** (serial `BL1XBV23FB039700`), Android 14, MT6833, 6 GB RAM, 720×1600, font scale 1.3. Default recogniser = Google (`com.google.android.tts`); its on-device service (AiAi) has **no Hindi pack**. **Currently connected; previous Billu build was uninstalled (`adb uninstall app.sahayak`) and latest session-3 debug build was freshly installed.**
  - **Samsung Galaxy M05** (serial `R9ZY70GWVFT`), Android 16, One UI 8, 3.7 GB RAM, font scale 1.5. Has older session-2 build (`3229da4`).

---

## 3. Architecture (where things are)

- `:engine` — pure Kotlin/JVM, fully unit-tested. `engine/src/main/kotlin/app/sahayak/engine/`
  - `text/TextNormalizer` (NFC, nukta drop, chandrabindu→anusvara, digits, invisible chars stripped), `text/Lexicon` (concept dictionary; `vocabulary()` feeds the speech recogniser), `text/Concept`.
  - `number/HindiNumbers`, `time/HindiTime` (dates/times/recurrence), `matching/*` (phonetic name matching, KnownApps).
  - `intent/IntentType` (~140 intents incl. new `PHONE_SLOW` "device.phone_slow", `CLOSE_APP` "apps.close"), `intent/Matchers.kt` (23 matchers), `intent/IntentRecognizer`, `intent/Clause`, `intent/Extract`.
  - `AssistantEngine` (policy, context, confirmations, follow-ups, splitting; `stripWakeWord()` removes a leading "बिल्लू/अरे बिल्लू").
  - `calc/Calculator`, `calc/UnitConverter`, `result/*` (statuses, Hindi replies).
- `:app` — `app/src/main/java/app/sahayak/`
  - `SahayakApplication` (AppContainer DI; `onTrimMemory` frees voice+mic when hidden; trims own cache >8 MB).
  - `ui/Home.kt` — **main screen**: gradient, cat + speech bubble (tight layout puts cat beside bubble), big mic, pencil (typing), mimic button, history sheet, **pointing overlay** (ring + dashed trail; `TapTarget` MIC/YES/OPTIONS/HINDI_PACK).
  - `ui/Cat.kt` — the original cat (Canvas): moods IDLE/LISTENING/THINKING/HAPPY/SAD, blink, tail, ears react to mic level, mouth driven by `wordPulse`, raised paw to point.
  - `ui/AssistantViewModel.kt` — pipeline; `setVoiceOnlyPopup(true)` forces spoken responses and auto-reopens the mic via `listenAgainAfterSpeaking()` whenever confirmation/clarification options (`awaiting != null`) arise in voice-only popup mode; tap-hint timer (8 s in full app); "कहाँ दबाऊँ?"; mimic mode ("मेरी नकल करो"/"नकल बंद करो"); says "मैंने सुना: …" when not understood and listens once more; picks the best of several speech readings (`bestAlternative`); wake-word hold/resume; `openHindiPack()`.
  - `ui/QuickAssistActivity.kt` (session 3) — **voice-only floating cat popup** over any app (tap outside to dismiss, tap cat to listen/toggle, zero text cards/buttons/transcripts). Shows `Cat(...)` reacting live (`LISTENING`/`THINKING`/`HAPPY`/`SAD`/`talking`/`wordPulse`) and auto-dismisses ~1.4 s after speech + work finish (`phase == IDLE && !talking && awaiting == null`). (`MainActivity` retains full home/settings/commands UI.)
  - `ui/Screens.kt`, `ui/Theme.kt`.
  - `speech/SpeechInput.kt` — recogniser choice: **Google offline (if its Hindi pack is installed) → phone on-device recogniser → our own Vosk model**; language error → falls back to Vosk silently. `openGoogleLanguagePacks()` uses `com.google.recognition.action.DOWNLOAD_LANGUAGE` (+EXTRA_LANGUAGE hi-IN) — verified on the Lava to show "Download हिन्दी (भारत) update, 61.34 MB".
  - `speech/VoskHindi.kt` — shared `VoskModelHolder`; `VoskCommandRecognizer` runs two recognisers on one mic stream (free + biased to बिल्लू's vocabulary).
  - `speech/WakeWordService.kt` — mic foreground service with its own `AudioRecord` loop. Session 3 tightened wake gating against casual-speech false alarms: strict `WAKE_FORMS` = `{"बिल्लू", "बिल्लु"}` (removed `"बिलू"`/`"बिल्लो"`), expanded competing `DECOYS` (19 near-miss Hindi words; intentionally excluded `-ीलू`/`मिलो` which stole `"बिल्लू, टॉर्च जला दो"` in Lava tests), `Recognizer.setWords(true)` confidence gating (`WAKE_MIN_CONF = 0.70` in `isConfirmedWakeResult`), `isStrongPartial()` (rejects phrases with decoys or `>4` tokens), `PARTIAL_HIT_CHUNKS = 4` (400 ms sustained), `PREROLL_CHUNKS = 20` (2.0 s pre-roll), noise-floor RMS gate (`max(floor * 2.5, 320.0)`), `COOLDOWN_MS = 3500 ms`. AcousticEchoCanceler on; ignores own speech when `ownSpeechHasName` is true. Screen-off frees model; steps aside when others record or during calls.
  - `speech/WakeHandoff.kt` (new) — `WakeUtterance` (in-memory PCM, multi-reader, `cancel()`), `WakeHandoff` (offer/take/consumer).
  - One-breath recognition: `SpeechInput.startFrom(u, …)` → Android 13+ phone recogniser with `EXTRA_AUDIO_SOURCE` (pipe) when Google Hindi offline is present; empty result/error → replays the same audio into `VoskCommandRecognizer.startFrom(u)` and sets `phoneIgnoresAudioSource` (go straight to own model afterwards). In stream mode Vosk joins segments (a pause after बिल्लू does not end it), the biased grammar includes बिल्लू, and `dropMisheardWake()` removes a leading misheard name ("नहीं", "नई यू", "बिल्ली"…) — important, a leading "नहीं" could read as "don't".
  - `AssistantViewModel.onWakeUtterance(u)`; `say(text, status, spoken)` + `brief()` — failure/unsupported/not-installed/cancelled replies are **spoken short** (up to the sentence with the negation + a closing offer question, max 2 sentences; full text stays on screen). Not-understood is spoken as "समझ नहीं आया। फिर से बोलिए।".
  - `speech/NeuralVoice.kt` — sherpa-onnx Piper voice; generates slower and plays faster (pitch ↑ = cute, pace natural); mouth pulses from audio loudness; reports `played` so `SpeechOutput` falls back to the phone's TTS if nothing played.
  - `speech/SpeechOutput.kt` — chooses neural vs phone TTS; `speakWithPhoneVoice()` for previews/fallback.
  - `capabilities/` — `CommandExecutor` (all intents, honest statuses), `DeviceControls`, `Resolvers`, `PhoneCare` (phone-slow helper: measures RAM/storage/temp, clears own cache, opens Device Care/Files/Storage; says plainly other apps' caches can't be cleared), `CapabilityRegistry`.
  - `quickaccess/BubbleService.kt` (floating cat over other apps; hides while बिल्लू is on screen; long-press removes), `quickaccess/QuickAccess.kt` (QS tile + widget → quick sheet).
  - `data/` — SQLite repos, `SettingsStore` (schema 2: rate, pitch default 1.25, naturalVoice, voiceName, bubble, tapGuidance, wakeWordEnabled…).
- Assets: `assets/model-hi/` (Vosk small Hindi 0.22, 78 MB unpacked, Apache-2.0), `assets/tts-hi/` (Piper priyamvada model.onnx 63 MB + tokens + trimmed espeak-ng-data, CC BY-NC-SA 4.0).
- Libraries: `com.alphacephei:vosk-android:0.3.47` + JNA 5.13.0 aar; **`app/libs/sherpa-onnx-1.12.14.aar`** (do NOT upgrade to 2.x: it dropped the espeak phonemizer → silent voice, seen on device).
- Tests: `engine/src/test/...` (CorpusTest dev+heldout, EngineUnitTest, ProbeTest), `app/src/androidTest/...` (OnDeviceCapabilityTest 14 tests, WakeWordTest: wake word + offline commands using TTS-synthesised speech).

---

## 4. Verified results (actually executed)

| Check | Result | When |
|---|---|---|
| Engine dev corpus | 1387/1387, 0 safety violations | latest build |
| Engine held-out corpus | 261/261 now; **first blind run was 240/261 = 91.95 % with 1 safety violation** (fixed since; set no longer blind) | |
| Engine unit tests | all pass (incl. phone-slow look-alikes, wake-word stripping, close-app) | latest build |
| On-device tests, Galaxy M05 | 14/14 (`OnDeviceCapabilityTest`) | before UI/voice rework — **re-run needed** |
| Wake word on Lava (TTS speech) | 3/3 wakes, 0/5 false (incl. "बिल्ली") | |
| Offline commands via own Vosk model on Lava (TTS speech) | 11/12 (miss: "टॉर्च जला दो" heard "चला दो") | real human speech is clearly worse (user reported many mishears) |
| Parse latency (M05) | p50 7 ms, p95 8.5 ms | |
| Neural voice | loads in ~3.8 s on Lava; after the 1.12.14 fix the log shows no generation errors | **user has not yet confirmed hearing it** |
| Lint / release build | passed at `1e6a290` (release 63.5 MB then) | **not re-run since sherpa + voice; release will be ~140 MB** |
| Session 2, Galaxy M05 (`WakeWordTest`, 4 tests, run via `C:\Users\Public\hpa_wake_tests.ps1` = adb install + `am instrument`, keeps app data) | **OK (4 tests)** | TTS speech, not human |
| — wake word | 3/3 wakes, 0/5 false | M05 |
| — offline commands (own model, mic path) | 11/12 (same miss "टॉर्च जला दो"→"चला दो") | M05 |
| — one breath "बिल्लू <command>", own model | **6/6**, ~3.5–4 s from start of speech incl. ~3 s of speaking | M05 |
| — one breath, app path (`SpeechInput.startFrom`) | **6/6**; Google got all audio via pipe (78–108 KB) but returned **no text** → fallback to own model; first request 6.7 s, then ~3.6–4 s | M05; Lava not tested yet |
| — before the "नहीं" fix | own-model 5–6/6 but transcripts began "नहीं …" | fixed by `dropMisheardWake` |
| Engine `:engine:test` (`--rerun-tasks`) | **BUILD SUCCESSFUL** (1387/1387 dev corpus, 0 safety violations, held-out & unit tests pass) | session 3 |
| On-device tests, Lava LXX503 (`OnDeviceCapabilityTest`) | **OK (14 tests)** in 28.773 s | session 3 |
| Session 3, Lava LXX503 (`WakeWordTest`, 4 tests, run via `C:\Users\Public\hpa_wake_tests.ps1`, TTS speech) | **OK (4 tests)** | session 3 |
| — wake word (strict grammar + decoys) | **3/3 wakes**, **0/9 false alarms** (casual Hindi/near-misses) | Lava |
| — offline commands (own model, mic path) | 11/12 (same miss "टॉर्च जला दो"→"चला दो") | Lava |
| — one breath, own model | **6/6** (~2.8–3.7 s) | Lava |
| — one breath, app path (`SpeechInput.startFrom`) | **6/6** (Google got `97896` bytes via pipe, returned no text → own model fallback) | Lava |
| Voice-only cat popup visual check | `QuickAssistActivity` launched on Lava & screenshotted (`C:\Users\Public\hpa_quick_cat_s.png`): renders only Billu cat + mic dot, zero text cards/buttons | Lava |
| App `:app:lintDebug` | **BUILD SUCCESSFUL** (report `app/build/reports/lint-results-debug.html`) | session 3 |
| Real human speech (false-wake fix, voice-only popup, one-breath, barge-in, pitch 1.4) | **not yet tested by user** (fresh APK installed; user needs to re-enable Wake Word + Display Over Other Apps in Settings) | needs the user |

---

## 5. State at closing (what the user was doing)

- Session 3 closed 2026-12-11 14:35 IST. Old Billu APK was cleanly uninstalled (`adb uninstall app.sahayak`) on the connected **Lava LXX503**, and the latest session-3 debug build (strict wake word + voice-only cat popup + session-2 one-breath/barge-in/short replies/pitch 1.4) was freshly installed.
- Note: because `app.sahayak` was freshly uninstalled & reinstalled on Lava, app settings and `SYSTEM_ALERT_WINDOW` ("Display over other apps") were reset. User should open **बिल्लू** once, re-enable Wake Word in Settings (grant overlay permission when asked), and test with real voice.
- Separate 3D Billu asset repo exists at `C:\Billu-Character-Engine` (4 cats, 47 animations, mobile GLBs, Filament harness) — untouched during session 3 unless user chooses to integrate 3D later.

---

## 6. Known problems / gotchas

1. **Listening accuracy** is the #1 user complaint. Our own Vosk small model mishears real speech. Fix path = Google's offline Hindi pack (user's choice). After it is installed, verify `RecognitionStatus.googleHindiOffline == true` (debug log tag `BilluHeard` prints status and what was heard) and that commands are understood.
2. On the Lava, asking the phone's on-device service (AiAi) for Hindi **queued the English (India) 113 MB pack** instead. Never auto-trigger `triggerModelDownload`. (Auto-download was removed.) Tell the user if that en-IN download is pending (may wait for Wi-Fi).
3. Google's language-list activities are **not exported**; only `com.google.recognition.action.DOWNLOAD_LANGUAGE` works.
4. Neural voice licence is **non-commercial**. Before any commercial plans: swap the voice (or train/buy one).
5. APK size: debug ~280 MB (all ABIs); release estimated ~140 MB (arm only). Vosk/sherpa `.so` are unstripped; check 16 KB page-size compatibility before any Play release.
6. Wake word can't start after reboot until the app is opened once (Android 14 microphone-FGS rule).
7. Mic-sharing logic (step aside when others record) is implemented but **not tested on device**.
8. "Close app" can only go to the home screen (Android forbids closing other apps without Accessibility).
9. Quick sheet text can be cut off at large fonts; floating cat start position may still cover dialog buttons (moved to 72 % height).
10. Samsung M05 not re-tested since the rework; `OnDeviceCapabilityTest` not re-run.
11. Engine probe text for not-understood reply: "माफ़ कीजिए, मैं ठीक से समझ नहीं पाया" is now replaced in the VM by "मैंने सुना: … पर समझ नहीं पाया" + one automatic re-listen.
12. (Session 2) On the M05, Google's recogniser **ignores `EXTRA_AUDIO_SOURCE`** (gets the audio, returns empty) → one-breath requests use our own Vosk model there. Try the Lava; if Google ignores it there too, the one-breath path is always Vosk (accuracy lower than Google on real speech). A tap on the mic still uses Google live.
13. (Session 2) Barge-in by voice needs the wake word on and depends on the echo canceller; untested with real speech. Tap on the mic always interrupts.

---

## 7. Next steps (in order)

0. (Session 3) With the user on the **Lava LXX503** (and later Galaxy M05): open बिल्लू → re-enable Wake Word + Display Over Other Apps → test real speech in a noisy room:
   - Does Billu stay quiet during normal conversation (check `adb logcat -s BilluWake` for RMS/floor thresholds; tune `MIN_WAKE_RMS` 320 / `PARTIAL_HIT_CHUNKS` 4 / `WAKE_MIN_CONF` 0.70 if needed)?
   - Does `"बिल्लू, सेटिंग खोल दो"` in one breath pop up **only Billu the cat** (no text cards/buttons), do the task, and reply purely by voice?
   - Does saying `"बिल्लू …"` while talking trigger barge-in, are failure replies short, and how does pitch `1.4` sound?
1. With the user: confirm the voice is audible and liked; tune presets (pitch 1.0–1.4, speed) if needed.
2. With the user: confirm Google Hindi offline pack installed; test 10–20 real spoken commands; read `adb logcat -s BilluHeard` to see what was heard; fix engine gaps from real transcripts (add lexicon variants such as Vosk/Google spellings: "लगाव"→"लगाओ", etc.).
3. Re-run: `:engine:test`, `:app:lintDebug`, `:app:assembleRelease` (measure size), `:app:connectedDebugAndroidTest` on the Lava (then on the M05).
4. Test on device: floating button, quick sheet, wake word in real use, mic step-aside during a call / WhatsApp voice note, phone-slow helper (Device Care / Files), close-app, tap-guidance pointing.
5. Spec deliverables still missing: fresh blind `heldout2.tsv` (≥250) + honest score; corpus total ≥2000 (now 1648); docs (README, ARCHITECTURE, PRODUCT_SCOPE, CAPABILITY_REGISTRY, ANDROID_COMPATIBILITY, HINDI_LANGUAGE_ENGINE, SPEECH_ENGINE, SECURITY, THREAT_MODEL, PRIVACY, PERMISSIONS, TESTING, PERFORMANCE, KNOWN_LIMITATIONS incl. licences, BUILD_AND_RELEASE, COST_MODEL, FUTURE_ROADMAP, CHANGELOG); GitHub Actions CI; capability counts per class; final deliverables A–F report.
6. Roadmap: AGP 9.5 + compileSdk 37 (Compose 1.12+); a commercially licensed cute voice; better offline ASR.

---

## 8. Commit history (newest first)
```
(next)  Session 3: strict wake-word gating, voice-only cat QuickAssistActivity popup, fresh Lava install + SDK recovery + Lava test results
37ef495 Handoff: session 2 closing state
3229da4 One-breath wake word (pre-roll + keep mic + hand-off), barge-in, short spoken failure replies, pitch 1.4, one-breath device tests
0c4561a Handoff: docs/HANDOFF.md with full context and next steps; dev helper scripts under tools/dev
1dc6724 Fix silent voice: sherpa-onnx 1.12.14; phone-voice fallback; correct previews
723019e Close-app command; ignore leading wake word; Hindi pack via Google DOWNLOAD_LANGUAGE dialog
a0f8c16 Natural on-device neural voice (Piper priyamvada, cute pitch); Google offline pack path; heard-text + retry; mic step-aside
721cb2d Own offline Hindi recogniser (free + vocabulary-biased, 11/12 on device)
1e6a290 Rename to Billu + cat icon; offline wake word (3/3, 0/5 false); compact layouts; release ABI filter
3051d09 Billu: original talking cat, premium home, voice picker, tap guidance + pointing, mimic, floating button + quick sheet, phone-slow helper
cd4f24e Persist development state; .gitattributes
91cfe4e On-device tests (14 on Galaxy M05), zero-width fix, onboarding scroll
6f70e9c Android app: capabilities, speech, scheduling, Compose UI, quick access
b272129 Engine: Hindi understanding, policy, context, calculator, corpus tests
```
