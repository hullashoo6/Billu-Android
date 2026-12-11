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
  - `ui/AssistantViewModel.kt` — pipeline; `setVoiceOnlyPopup(true)` forces spoken responses (trimming routine successes to 1 crisp sentence while keeping full details in transcript) and auto-reopens the mic via `listenAgainAfterSpeaking()` whenever confirmation/clarification options (`awaiting != null`) arise in voice-only popup mode; `characterCommand` `StateFlow` emits parsed `CharacterCommand`s from `handleCatTalk()` via `BilluCommandParser.parse(...)` (zero TTS overlap on `MEOW`, `replyDelayMs` spacing on `WAKE`/`WAVE_PAW`/`PLAY`/`HAPPY`); 15s relative follow-up resolution (`"थोड़ा और"`, `"और कम करो"`, `"और बढ़ाओ"` after volume/brightness commands); 2-strike recovery pills (`RECOVERY_PILLS` shown when `consecutiveMisses >= 2`); prewarms `BilluAssetCache` for active `characterId`; spaced touch reactions (`onCatTapped`); tap-hint timer (8 s in full app); "कहाँ दबाऊँ?"; mimic mode ("मेरी नकल करो"/"नकल बंद करो"); says "मैंने सुना: …" when not understood and listens once more; picks the best of several speech readings (`bestAlternative`); wake-word hold/resume; `openHindiPack()`.
  - `ui/QuickAssistActivity.kt` (session 3–5) — **voice-only transparent cat popup** (`106.dp` tall full-width bottom `BilluCat` 3D stage with `playTouchFx = false` so tapping to listen doesn't clash with mic, dialog dim `0.08` in `themes.xml`). Stays pure cat normally; surfaces 3 quick fallback pills ONLY when `consecutiveMisses >= 2`. Holds open while `phase != IDLE || talking || commandBusy` and auto-dismisses ~1.4 s after finishing. (`MainActivity` retains full home/settings/commands UI; `Home.kt` uses half-size centered `155.dp` stage + recovery pills.)
  - `character/` (session 4–5) — `BilluAssetCache.kt` (process-wide 2-entry DirectByteBuffer LRU + off-thread `prewarm`/`loadAsync`, trimmed to active coat in `SahayakApplication.onTrimMemory`); `BilluAudioEffects.kt` (static in-memory `<15 ms` PCM wake/mic chime `playWakeEarcon`, `playAssetSound`, throttled `playStrokePurr` + `pulsePurrHaptic`); `BilluFilamentView.kt` (`BilluCat` async GLB upload via `ResourceLoader.asyncBeginLoad`/`asyncUpdateLoad`, soft radial contact shadow `Canvas`, spring scale/fade entrance, `detectDragGestures` petting, `ACTION_BATTERY_CHANGED` ambient observer, automatic 2D `Cat(...)` fallback); `BilluLivingEngine.kt` (autonomous idling, `onStroke`, `onAmbientPhoneState`, battery/sleep adaptive FPS `5..30`, sleep/wake bridges, smooth crossfades, bounded stage movement, `executeCommand()`); `BilluCommandParser.kt` (offline Hindi/Hinglish parser with `PHONE_GUARD_WORDS`, `speakReply`/`replyDelayMs`, aligned with `TextNormalizer`).
  - `ui/Screens.kt` (session 4–5: extracted shared `CharacterCoatPicker` used by both Settings and new interactive `"बिल्लू से मिलिए! 🐾"` 3D `OnboardingScreen` with live purr-on-touch & inline Wake Word + Overlay quick toggle), `ui/Theme.kt`.
  - `speech/SpeechInput.kt` — recogniser choice: **Google offline (if its Hindi pack is installed) → phone on-device recogniser → our own Vosk model**; language error → falls back to Vosk silently. `openGoogleLanguagePacks()` uses `com.google.recognition.action.DOWNLOAD_LANGUAGE` (+EXTRA_LANGUAGE hi-IN) — verified on the Lava to show "Download हिन्दी (भारत) update, 61.34 MB".
  - `speech/VoskHindi.kt` — shared `VoskModelHolder`; `VoskCommandRecognizer` runs two recognisers on one mic stream (free + biased to बिल्लू's vocabulary).
  - `speech/WakeWordService.kt` — mic foreground service with its own `AudioRecord` loop. Session 3 tightened wake gating against casual-speech false alarms: strict `WAKE_FORMS` = `{"बिल्लू", "बिल्लु"}` (removed `"बिलू"`/`"बिल्लो"`), expanded competing `DECOYS` (19 near-miss Hindi words; intentionally excluded `-ीलू`/`मिलो` which stole `"बिल्लू, टॉर्च जला दो"` in Lava tests), `Recognizer.setWords(true)` confidence gating (`WAKE_MIN_CONF = 0.70` in `isConfirmedWakeResult`), `isStrongPartial()` (rejects phrases with decoys or `>4` tokens), `PARTIAL_HIT_CHUNKS = 4` (400 ms sustained), `PREROLL_CHUNKS = 20` (2.0 s pre-roll), noise-floor RMS gate (`max(floor * 2.5, 320.0)`), `COOLDOWN_MS = 3500 ms`. AcousticEchoCanceler on; ignores own speech when `ownSpeechHasName` is true. Screen-off frees model; steps aside when others record or during calls.
  - `speech/WakeHandoff.kt` (new) — `WakeUtterance` (in-memory PCM, multi-reader, `cancel()`), `WakeHandoff` (offer/take/consumer).
  - One-breath recognition: `SpeechInput.startFrom(u, …)` → Android 13+ phone recogniser with `EXTRA_AUDIO_SOURCE` (pipe) when Google Hindi offline is present; empty result/error → replays audio into `VoskCommandRecognizer.startFrom(u)` and **persists `phoneIgnoresAudioSource`** per `Build.FINGERPRINT` in `billu_speech_prefs` (eliminating the ~3.5–6.8 s dead wait on subsequent wakes). In stream mode Vosk joins segments and `dropMisheardWake()` removes leading misheard names.
  - `AssistantViewModel.onWakeUtterance(u)`; `say(text, status, spoken)` + `brief()` — failure/unsupported/not-installed/cancelled replies are **spoken short** (up to the sentence with the negation + a closing offer question, max 2 sentences; full text stays on screen). Not-understood is spoken as "समझ नहीं आया। फिर से बोलिए।".
  - `speech/NeuralVoice.kt` — sherpa-onnx Piper voice (2–3 CPU threads); generates slower and plays faster (pitch ↑ = cute, pace natural); **16-entry in-memory LRU PCM cache + startup prewarm** of frequent short confirmations for 0 ms repeat playback; mouth pulses from audio loudness; falls back to phone TTS if nothing played.
  - `speech/SpeechOutput.kt` — chooses neural vs phone TTS; `speakWithPhoneVoice()` for previews/fallback.
  - `capabilities/` — `CommandExecutor` (all intents, honest statuses), `DeviceControls`, `Resolvers`, `PhoneCare` (phone-slow helper: measures RAM/storage/temp, clears own cache, opens Device Care/Files/Storage; says plainly other apps' caches can't be cleared), `CapabilityRegistry`.
  - `quickaccess/BubbleService.kt` (coat-tinted floating cat over other apps with haptic click & GLB prewarm on tap; hides while बिल्लू is on screen; long-press removes), `quickaccess/QuickAccess.kt` (QS tile + widget → quick sheet).
  - `data/` — SQLite repos, `SettingsStore` (schema 3: `characterId` default `"ginger"`, rate, pitch default 1.25, naturalVoice, voiceName, bubble, tapGuidance, wakeWordEnabled…).
- Assets:
  - `assets/model-hi/` (Vosk small Hindi 0.22, 78 MB unpacked, Apache-2.0),
  - `assets/tts-hi/` (Piper priyamvada model.onnx 63 MB + tokens + trimmed espeak-ng-data, CC BY-NC-SA 4.0),
  - `assets/billu/` (session 4): 4 compressed 512px PNG + `EXT_meshopt_compression` GLBs (`billu_ginger.glb` 1883.4 KB, `billu_silver.glb` 1862.2 KB, `billu_tuxedo.glb` 1746.3 KB, `billu_brown_tabby.glb` 1857.1 KB; 47 animations each) + 9 `.ogg` clips under `assets/billu/audio/`. (Note: `@gltf-transform/cli` PNG + meshopt was chosen over `gltfpack -tw` WebP + `KHR_texture_transform`, which broke UVs/textures in `gltfio-android:1.70.2`.)
- Libraries: `com.alphacephei:vosk-android:0.3.47` + JNA 5.13.0 aar; **`app/libs/sherpa-onnx-1.12.14.aar`** (do NOT upgrade to 2.x: it dropped the espeak phonemizer → silent voice, seen on device); **`com.google.android.filament:filament-android:1.70.2`** & **`gltfio-android:1.70.2`** (`minCompileSdk=1`, compatible with `compileSdk 36`; 1.81.2 requires `compileSdk 37`); `glb` in `androidResources.noCompress`.
- Tests: `engine/src/test/...` (`CorpusTest` dev+heldout, `EngineUnitTest`, `ProbeTest`), `app/src/test/...` (`BilluLivingEngineTest` 6 unit tests), `app/src/androidTest/...` (`OnDeviceCapabilityTest` 14 tests, `WakeWordTest`, `BilluFilamentLoadTest`).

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
| App `:app:lintDebug` (session 4 post-edit) | **BUILD SUCCESSFUL** (`app/build/reports/lint-results-debug.html`) | session 4 (latest) |
| Engine `:engine:test` (session 4 `--rerun-tasks`) | **BUILD SUCCESSFUL** (`dev.tsv` 1387/1387, `heldout.tsv` 261/261, 0 safety violations) | session 4 (latest) |
| App `:app:testDebugUnitTest` (session 4) | **OK (5/5 in `BilluLivingEngineTest`, 0 skipped)** — state transitions, `BilluCommandParser`, phone-command non-collision, `executeCommand` | session 4 (latest) |
| App `:app:assembleDebug` + `:app:assembleDebugAndroidTest` (session 4) | **BUILD SUCCESSFUL** (APKs built cleanly after latest edit) | session 4 (latest) |
| Lava LXX503 Filament asset smoke (`BilluFilamentLoadTest`, prior 3D build) | **OK (1/1 in 0.386 s)** — loaded all 4 GLBs (`47` animations each) + `C:\Users\Public\hpa_3d_home_v2_s.png` verified orange tabby render | session 4 pre-command build (**re-run needed on latest APK**) |
| Samsung Galaxy M05 (`SM-M055F`, Android 16, `6bd6b74` fresh install after uninstall) | Verified after uninstalling old `app.sahayak` & `app.sahayak.test` and installing `6bd6b74` | session 4 (Samsung) |
| — `BilluFilamentLoadTest` (M05) | **OK (1/1 in 0.62 s)** — all 4 GLBs (`ginger` 1883 KB, `silver` 1862 KB, `tuxedo` 1746 KB, `brown_tabby` 1857 KB, `anims=47` each) | M05 (`6bd6b74`) |
| — `OnDeviceCapabilityTest` (M05) | **OK (14/14 in 33.549 s)** (`parse latency ms p50=7.73 p95=8.70 max=17.74`, `asr.hindiInstalled=true`, `asr.onDevice=true`) | M05 (`6bd6b74`) |
| — `WakeWordTest` (M05, TTS speech) | **OK (4/4 in 106.256 s)** — `wake hits=3/3`, `falseAlarms=0/9`, `offline commands 11/12` (miss: `"टॉर्च जला दो"`), `own-model one-breath 6/6`, `app-path one-breath 6/6` | M05 (`6bd6b74`) |
| — Visual & Filament runtime check (M05) | `MainActivity` (`C:\Users\Public\m05_home2.png`) and `QuickAssistActivity` (`C:\Users\Public\m05_quick2.png`) initialized OpenGL ES 3.2 `Mali-G52 MC2` with zero `gltfio:E`/`AndroidRuntime:E` errors; Ginger 3D cat renders cleanly at half size & bottom transparent popup | M05 (`6bd6b74`) |
| Session 4 latest APK on Lava LXX503 | **NOT INSTALLED / NOT RUN YET** (`adb devices -l` showed only Samsung `R9ZY70GWVFT`) | pending Lava USB connection |
| Engine `:engine:test` (session 5 `--rerun-tasks`) | **BUILD SUCCESSFUL** (`dev.tsv` 1387/1387, `heldout.tsv` 261/261, 0 safety violations) | session 5 (latest) |
| App `:app:testDebugUnitTest` (session 5) | **OK (6/6 in `BilluLivingEngineTest`, 0 skipped)** — includes `onStroke`, ambient battery/charging reactions, `MEOW` zero-overlap flag | session 5 (latest) |
| App `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest` (session 5) | **BUILD SUCCESSFUL** (APKs built cleanly after latest edit) | session 5 (latest) |
| Session 5 latest APKs on Samsung M05 / Lava LXX503 | **NOT INSTALLED / NOT RUN YET** (`adb devices -l` empty at session 5 close) | pending USB connection |
| Real human speech (UX smoothness upgrades, async 3D, petting haptics, earcons, follow-ups, interactive onboarding) | **not yet tested on phone** (latest Session 5 APK awaits USB install onto Samsung M05 / Lava) | needs the user |

---

## 5. State at closing (what the user was doing)

- Session 5 (2026-12-11) implemented the full 5-pillar customer experience & smoothness upgrade in code:
  1. **Zero dead air**: Persistent `phoneIgnoresAudioSource` (`SharedPreferences` scoped by `Build.FINGERPRINT`), instant sub-15 ms PCM wake/mic earcon (`BilluAudioEffects.playWakeEarcon`), 16-entry `NeuralVoice` LRU PCM cache + prewarm, clean zero-overlap `MEOW` audio (`speakReply = false` + `replyDelayMs` on sound-first tricks), and crisp 1-sentence spoken confirmations in `QuickAssistActivity`.
  2. **Buttery-smooth 3D**: Process-wide GLB `DirectByteBuffer` cache (`BilluAssetCache`), off-thread APK read + non-blocking Filament `ResourceLoader.asyncBeginLoad`/`asyncUpdateLoad`, soft contact shadow oval + bouncy spring entrance animation.
  3. **Tactile & living presence**: Continuous finger-stroke petting (`detectDragGestures` → `onStroke` + throttled haptic/audio purr), ambient battery/charging awareness (`ACTION_BATTERY_CHANGED`), and coat-matched floating `BubbleService`.
  4. **Effortless flow**: 15s relative follow-up memory (`"थोड़ा और"`, `"और कम करो"`, `"और बढ़ाओ"`), plus 2-strike quick suggestion pills (`RECOVERY_PILLS`) in both `Home.kt` and `QuickAssistActivity.kt`.
  5. **Interactive onboarding**: Replaced the scrolling text wall in `Screens.kt` with a live 3D `"बिल्लू से मिलिए! 🐾"` picker + inline Wake Word / Overlay toggle using a shared `CharacterCoatPicker`.
- All PC checks (`:engine:test`, `:app:testDebugUnitTest` 6/6, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest`) passed after the final code edit; no phone was connected via USB (`adb devices -l` empty), so on-device installation and live verification await the next USB connection.

---

## 6. Known problems / gotchas

1. **Session 5 APK awaits device install**: Both Samsung M05 (`R9ZY70GWVFT`, verified earlier at `6bd6b74`) and Lava LXX503 need the newly built Session 5 APKs installed via `adb install -r -g` / `C:\Users\Public\hpa_wake_tests.ps1` and live UI/voice verification of the new async 3D loader, petting haptics, earcons, follow-ups, and interactive onboarding.
2. **Listening accuracy** is the #1 user complaint. Our own Vosk small model mishears real speech. Fix path = Google's offline Hindi pack (user's choice). After it is installed, verify `RecognitionStatus.googleHindiOffline == true` (debug log tag `BilluHeard` prints status and what was heard) and that commands are understood.
3. On the Lava, asking the phone's on-device service (AiAi) for Hindi **queued the English (India) 113 MB pack** instead. Never auto-trigger `triggerModelDownload`. (Auto-download was removed.) Tell the user if that en-IN download is pending (may wait for Wi-Fi).
4. Google's language-list activities are **not exported**; only `com.google.recognition.action.DOWNLOAD_LANGUAGE` works.
5. Neural voice licence is **non-commercial**. Before any commercial plans: swap the voice (or train/buy one).
6. APK size: debug ~280 MB (all ABIs); release estimated ~145+ MB (arm only + ~7.4 MB GLBs/audio). Vosk/sherpa `.so` are unstripped; check 16 KB page-size compatibility before any Play release.
7. `gltfpack -tw` WebP + `KHR_texture_transform` broke UVs/textures in `gltfio-android:1.70.2`; keep 512px PNG + `EXT_meshopt_compression` via `@gltf-transform/cli`. Also keep `filament` at `1.70.2` until `compileSdk` is upgraded to `37`.
8. Wake word can't start after reboot until the app is opened once (Android 14 microphone-FGS rule).
9. Mic-sharing logic (step aside when others record) is implemented but **not tested on device**.
10. "Close app" can only go to the home screen (Android forbids closing other apps without Accessibility).
11. Quick sheet text can be cut off at large fonts; floating cat start position may still cover dialog buttons (moved to 72 % height).
12. Samsung M05 re-tested in Session 4 (`6bd6b74`): `OnDeviceCapabilityTest` 14/14, `WakeWordTest` 4/4, `BilluFilamentLoadTest` 1/1, and visual 3D screenshots all passed. (Lava LXX503 still awaits `6bd6b74` install.)
13. Engine probe text for not-understood reply: "माफ़ कीजिए, मैं ठीक से समझ नहीं पाया" is now replaced in the VM by "मैंने सुना: … पर समझ नहीं पाया" + one automatic re-listen.
14. (Session 2) On the M05, Google's recogniser **ignores `EXTRA_AUDIO_SOURCE`** (gets the audio, returns empty) → one-breath requests use our own Vosk model there; same observed on Lava in Session 3 (`97896` bytes piped, empty result → Vosk fallback). A tap on the mic still uses Google live.
15. (Session 2) Barge-in by voice needs the wake word on and depends on the echo canceller; untested with real speech. Tap on the mic always interrupts.

---

## 7. Next steps (in order)

0. (Session 5) Connect **Samsung SM-M055F** or **Lava LXX503** over USB, install the newly built Session 5 debug APKs (`C:\Users\Public\hpa_install.ps1` / `C:\Users\Public\hpa_wake_tests.ps1`), re-run `BilluFilamentLoadTest`, `OnDeviceCapabilityTest`, and `WakeWordTest`, and test live:
   - Async 3D appearance smoothness (zero UI stall on `MainActivity`, `OnboardingScreen`, and `QuickAssistActivity`), contact ground shadow, and drag-stroke petting purr haptics.
   - Zero dead air: instant `<15 ms` wake/mic chime, skipped Google pipe delay after first pass, cached short Hindi confirmations, clean solo `.ogg` meow on `"बिल्लू, म्याऊँ करो"`, relative follow-ups (`"आवाज़ कम करो"` → `"थोड़ा और"`), and 2-strike quick recovery pills.
1. With the user: confirm the voice is audible and liked; tune presets (pitch 1.0–1.4, speed) if needed.
2. With the user: confirm Google Hindi offline pack installed; test 10–20 real spoken commands; read `adb logcat -s BilluHeard` to see what was heard; fix engine gaps from real transcripts (add lexicon variants such as Vosk/Google spellings: "लगाव"→"लगाओ", plus cat-activity Vosk variants if misheard).
3. Re-run: `:engine:test`, `:app:lintDebug`, `:app:assembleRelease` (measure size), `:app:connectedDebugAndroidTest` on the Lava (then on the M05).
4. Test on device: floating button, quick sheet, wake word in real use, mic step-aside during a call / WhatsApp voice note, phone-slow helper (Device Care / Files), close-app, tap-guidance pointing.
5. Spec deliverables still missing: fresh blind `heldout2.tsv` (≥250) + honest score; corpus total ≥2000 (now 1648); docs (README, ARCHITECTURE, PRODUCT_SCOPE, CAPABILITY_REGISTRY, ANDROID_COMPATIBILITY, HINDI_LANGUAGE_ENGINE, SPEECH_ENGINE, SECURITY, THREAT_MODEL, PRIVACY, PERMISSIONS, TESTING, PERFORMANCE, KNOWN_LIMITATIONS incl. licences, BUILD_AND_RELEASE, COST_MODEL, FUTURE_ROADMAP, CHANGELOG); GitHub Actions CI; capability counts per class; final deliverables A–F report.
6. Roadmap: AGP 9.5 + compileSdk 37 (Compose 1.12+); a commercially licensed cute voice; better offline ASR.

---

## 8. Commit history (newest first)
```
(next)  Session 5: UX smoothness upgrade (async Filament loading, GLB/PCM caches, wake earcon, haptics/stroke petting, follow-ups, 2-strike recovery, 3D onboarding)
daafd5d Handoff: Samsung SM-M055F verification results for 6bd6b74
6bd6b74 Session 4: 3D Filament Billu integration (4 cats, half-size stage), BilluCommandParser + Hindi cat activities in BilluLivingEngine
e0f29d3 Session 3: strict wake-word gating, voice-only cat popup, SDK recovery & fresh Lava install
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
