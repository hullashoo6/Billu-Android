# बिल्लू (Billu) — Handoff for the next session

Last updated: 2026-12-12 IST (session 9 closing). App branch main, use git log -1 for current commit. Character Engine master caa087f.
**START HERE — read the closing notes at the END first, then the entire file. They supersede the session 7 backlog and old test/install state. Final grooming edits are unbuilt and untested.**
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
  - `character/` (session 4–6) — `BilluAssetCache.kt` (process-wide 2-entry DirectByteBuffer LRU + off-thread `prewarm`/`loadAsync`, trimmed to active coat in `SahayakApplication.onTrimMemory`); `BilluAudioEffects.kt` (static in-memory `<15 ms` PCM wake/mic chime `playWakeEarcon`, `playAssetSound`, touch sounds `meow_gentle.ogg` / `meow_playful.ogg` / `silver_collar_bell.ogg` with `purr_quiet.ogg` removed per user feedback, `pulsePurrHaptic`); `BilluFilamentView.kt` (`BilluCat` async GLB upload via `ResourceLoader.asyncBeginLoad`/`asyncUpdateLoad` with `beginFrame`/`endFrame` pumping while pending and 2 s sync safety fallback, soft radial contact shadow `Canvas`, spring scale/fade entrance, 360° horizontal yaw + vertical tilt drag orbit with spin inertia, `ACTION_BATTERY_CHANGED` ambient observer, automatic 2D `Cat(...)` fallback); `BilluLivingEngine.kt` (autonomous idling, `onOrbitDrag`/`onOrbitRelease`, `onAmbientPhoneState`, battery/sleep adaptive FPS `5..30`, sleep/wake bridges, smooth crossfades, bounded stage movement, `executeCommand()`); `BilluCommandParser.kt` (offline Hindi/Hinglish parser with `PHONE_GUARD_WORDS`, `speakReply`/`replyDelayMs`, aligned with `TextNormalizer`).
  - `ui/Screens.kt` (session 4–6: extracted shared `CharacterCoatPicker` with crisp single-line labels `"नारंगी"`, `"चाँदी"`, `"काला"`, `"देसी"` used by both Settings and interactive `"बिल्लू से मिलिए! 🐾"` 3D `OnboardingScreen` with inline Wake Word + Overlay quick toggle), `ui/Theme.kt`.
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
| Samsung Galaxy M05 (`SM-M055F`, Android 16, session 6 final build fresh install after uninstall) | Verified after uninstalling old `app.sahayak` & `app.sahayak.test` and installing session 6 build | session 6 (Samsung) |
| — Engine `:engine:test` (`--rerun-tasks`) | **BUILD SUCCESSFUL** (`dev.tsv` 1387/1387, `heldout.tsv` 261/261, 0 safety violations) | session 6 (latest) |
| — App `:app:testDebugUnitTest` | **OK (6/6 in `BilluLivingEngineTest`, 0 skipped)** — includes `onStroke`, `onOrbitDrag`/`onOrbitRelease`, ambient battery/charging, `MEOW` zero-overlap flag | session 6 (latest) |
| — App `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest` | **BUILD SUCCESSFUL** | session 6 (latest) |
| — `BilluFilamentLoadTest` (M05) | **OK (1/1 in 0.734 s)** — all 4 GLBs (`47` anims each) | session 6 (M05) |
| — `OnDeviceCapabilityTest` (M05) | **OK (14/14 in 34.689 s)** | session 6 (M05) |
| — `WakeWordTest` pass 1 + cold pass 2 (M05, TTS speech) | **OK (4/4 in 93.302 s)** + **pass 2 `oneBreathWithAppPath` OK (1/1 in 28.807 s)** — `wake hits=3/3`, `falseAlarms=0/9`, `offline commands 11/12`, cold pass 2 skipped Google pipe wait (`6861 ms → 3312 ms`) | session 6 (M05) |
| — Live 3D async load, onboarding, 360° orbit & popup check (M05) | `Billu3D` loaded GLBs asynchronously in **17–69 ms**; screenshots `final_home.png`, `final_sideview.png` (confirming 360° drag rotation showing back/tail), and `final_quick.png` rendered cleanly with contact shadow | session 6 (M05) |
| Session 6 APK on Lava LXX503 | **NOT INSTALLED / NOT RUN YET** (`adb devices -l` showed only Samsung `R9ZY70GWVFT`) | pending Lava USB connection |
| Session 7 `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug` (run after the final edit) | **BUILD SUCCESSFUL** (3m 8s, `EXIT=0`) | session 7 (latest) |
| Session 7 visual check on Samsung M05 (font scale 1.5, light mode) | Installed with `hpa_install.ps1`; screenshots `C:\Users\Public\hpa_s7_home_s.png`, `hpa_s7_set_s.png` (before: `hpa_ev_home2_s.png`, `hpa_ev_set2_s.png`) show the fixes below | session 7 (M05) |
| Session 7 instrumented tests (`OnDeviceCapabilityTest`, `WakeWordTest`, `BilluFilamentLoadTest`), `:engine:test` | Run on the M05 at 23:13–23:15 on the session 7 build (`C:\Users\Public\hpa_s7_tests.ps1`, log `hpa_s7_tests.log`): `BilluFilamentLoadTest` **OK (1 test, 0.455 s)**, `OnDeviceCapabilityTest` **OK (14 tests, 33.2 s)**, `WakeWordTest` **OK (4 tests, 100.9 s)** — wake 3/3, false alarms 0/9, offline commands 11/12 (TTS speech, not human). `:engine:test` **not re-run** (engine untouched). | session 7 (M05) |
| Session 7 half-heard change: `:engine:test` (run after the final engine edit) | **BUILD SUCCESSFUL** — `dev.tsv` 1387/1387, `heldout.tsv` 261/261, 0 safety violations, new `HalfHeardTest` 2/2 | session 7 (latest) |
| Session 7 half-heard build on the M05 | Installed over the previous build (app data kept); `OnDeviceCapabilityTest` **OK (14 tests, 32.2 s)** at 23:25. `WakeWordTest` and `BilluFilamentLoadTest` not re-run after this engine change (last run 23:13 on the UI build). Not yet tried with a real voice. | session 7 (M05) |
| Real human speech (orbit drag, meow tap without khhrrrr, earcons, follow-ups, voice commands) | **ready for user on Samsung M05** (`app.sahayak` freshly installed & past onboarding; user needs to re-enable Wake Word + Display Over Other Apps in Settings) | needs the user |

---

## 5. State at closing (what the user was doing)

- Session 6 fixed and verified on **Samsung SM-M055F (`R9ZY70GWVFT`)**:
  1. **Async Filament upload visibility fix**: Diagnosed via `Billu3D` logcat that `asyncUpdateLoad()` stalled at `0.5` when `asset == null` skipped `beginFrame()`/`endFrame()` plus duplicate `loadCharacter` calls; fixed frame pumping + guarded duplicates (`17–69 ms` async commit on M05) and added a `2 s` sync safety fallback.
  2. **360° interactive 3D orbit rotation**: Added `onOrbitDrag`/`onOrbitRelease` with yaw + clamped pitch + spin inertia (`Ry * Rx` transform matrix), visually verified via `final_home.png` vs `final_sideview.png` showing Billu's striped back and tail.
  3. **Removed `"khhhrrrr"` (`purr_quiet.ogg`) sound**: Switched `playTouchSound` head tap to `meow_gentle.ogg` (body `meow_playful.ogg`, silver body `silver_collar_bell.ogg`), removed drag purr audio playback, and replaced `"पुर्र्र…"` line in `AssistantViewModel.onCatTapped`.
  4. **Onboarding typography polish**: Updated `Screens.kt` to `"नीचे अपना पसंदीदा बिल्लू चुनें"` and crisp single-line coat labels (`"नारंगी"`, `"चाँदी"`, `"काला"`, `"देसी"`).

### Session 7 (UI/UX audit on the M05, short session: user had ~3 % weekly usage left)

Fixed, built and seen on the M05:
1. **Theme was half-defined** (`ui/Theme.kt`): sliders, chips, sheets, cards and the mimic pill fell back to Material's default **purple/lavender**. Both schemes now define every role in warm tones (secondary/tertiary containers, `surfaceContainer*`, outlines, dark `on*`). Added `headlineSmall`/`titleSmall`/`bodySmall`/`labelSmall` with Devanagari-safe line heights.
2. **Grey box inside the speech bubble** and dull pills/option cards (`ui/Home.kt`): translucent `Surface` + elevation shows its own shadow through. Fills are now opaque (white / `0xFF2C2638` dark).
3. **Two look-alike top icons** (Menu vs List): history = list icon, "what can I do" = info icon.
4. **Voice preset buttons broke words letter by letter** at font scale 1.5 (`Screens.kt` `VoiceSection`): single-line labels `प्यारी / हल्की / सामान्य` (middle one was "हल्की प्यारी"; values unchanged).
5. **Slider tick dots** removed (speed and pitch are continuous now).
6. **Grey system scrim behind the 3-button bar**: `isNavigationBarContrastEnforced = false` in `AssistantHostActivity.onCreate`.

**Half-heard requests (user request, session 7, `engine/.../AssistantEngine.kt`, tests in `HalfHeardTest.kt`):** the user wants a bare key word to be enough ("यूट्यूब" instead of "यूट्यूब खोल दो"). A probe showed the engine already did this for apps, torch, battery, date etc. Gaps closed:
- `decide()`: a weak but **harmless** guess (LOW risk and read-only, or `OPEN_SETTINGS`; not ambiguous) is now executed instead of the vague "क्या आप चाहते हैं कि मैं यह काम करूँ?". So "वाईफाई / ब्लूटूथ / हॉटस्पॉट / लोकेशन / ब्राइटनेस" open their settings page, "आवाज़" tells the volume, "स्टोरेज" tells storage.
- `salvage()` (only when nothing was recognised, at most 2 content words): drops glue words and retries ("यूट्यूब को" → opens YouTube; LOW risk only), then bare-word defaults: समय/टाइम → time, फोटो → gallery, गाना → resume/play media, मैसेज → messages app, फोन → dialer, "जला दो" → torch on; "खोल दो"/"चला दो" → asks "क्या खोलूँ?/क्या चलाऊँ?". **Deliberately not guessed:** "मम्मी को", "पांच मिनट", anything with an unknown word, anything above LOW risk.
- `LEVEL_KAAM`: "आवाज़/ब्राइटनेस … काम करो" (कम misheard as काम) is read as "कम करो"; "आवाज़ काम नहीं कर रही" is left alone.
- Still not understood as bare words: वीडियो, मौसम (no weather intent), रिकॉर्डिंग. Vosk's "टॉर्च जला दो" → "चला दो" mishear now gets "क्या चलाऊँ?" instead of a failure, but is still not fixed.
- Capability count for the user: `IntentType` has 135 entries, `CapabilityRegistry.all` lists 125 user-facing capabilities.

Audit findings NOT fixed yet (ordered by customer impact) — see §7 step 0a.

---

## 6. Known problems / gotchas

1. **Samsung SM-M055F has the session 7 debug build (installed over 4240089, app data kept); Lava LXX503 still awaits install**: Samsung M05 (`R9ZY70GWVFT`) has the final Session 6 APK cleanly installed and all automated + screenshot checks passed (`BilluFilamentLoadTest 1/1`, `OnDeviceCapabilityTest 14/14`, `WakeWordTest 4/4` + pass 2, `6/6` JVM unit tests). Only Lava LXX503 needs installation when plugged in (`hpa_install.ps1`). Remember on Samsung M05 after fresh uninstall, re-enable **Wake Word** + **Display Over Other Apps** in Settings before hands-free voice use.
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

**Historical session 7 backlog, partially implemented in sessions 8–9. See closing notes** — session 7 only added the half-heard behaviour (§5). The user was told Billu has 125 capabilities and that roughly 40–60 more fit the rules (an estimate). For each one: add the intent/matcher in `:engine`, the executor in `capabilities/CommandExecutor`, a `CapabilityRegistry` entry with Hindi examples, corpus lines and unit tests; keep honest statuses; run `:engine:test` and the on-device tests after the final edit.
   1. **More bare-word and mishear coverage**: वीडियो, मौसम, रिकॉर्डिंग as bare words; "पांच मिनट" (ask "टाइमर लगाऊँ?" rather than guess); Vosk's "टॉर्च जला दो" → "चला दो"; more variants taken from `adb logcat -s BilluHeard` during real use.
   2. **Offline answers**: more unit conversions, date maths ("दिवाली कितने दिन बाद", "आज से 45 दिन बाद कौन सी तारीख"), age/day-of-week, percentages, tip and bill split.
   3. **Notes, lists and reminders**: edit/append a note, recurring reminders, shopping-list actions (add, tick off, read out, clear with confirmation).
   4. **Hand-offs to other apps** (the other app uses the internet, Billu does not): weather, news, navigation to a spoken place, specific app screens via official intents/deep links. Status must stay DELEGATED.
   5. **Media and camera**: more playback controls, timer photo, video recording modes, open the sound recorder.
   Out of reach under the rules (do not attempt): tapping inside other apps, reading other apps' screens, closing other apps, screenshots, payments, OTPs.
   After that, continue with step 0a (UI audit backlog) below.

0a. **Session 7 audit backlog (premium polish, not done yet):**
   - On one launch the cat stood **with its back to the user while "सुन रहा हूँ…" was showing** (`hpa_ev_home_s.png`). Cause not investigated (leftover `TURN_AROUND`/orbit yaw, or a wake). Make the cat face front whenever `phase == LISTENING` and on resume; also find out why listening had started at launch.
   - Home has large empty bands above/below the 155 dp cat; the cat reads small and a bit dark. Try a taller stage on roomy screens (e.g. up to ~240 dp) and a brighter key light.
   - Settings is one long wall of text at font scale 1.5: long subtitles under every toggle, no cards/grouping, the Switch sits mid-paragraph. Group into cards (रूप / आवाज़ / सुनना / बिल्लू को बुलाना / निजता), shorten subtitles to one line, move the licence note to Privacy.
   - Suggestion pills are cut at the screen edge with no fade hint; at big fonts only ~1.5 pills fit.
   - No selected state on the voice preset buttons; slider value labels show raw numbers ("1.40") which mean nothing to a customer — use words (धीमी / सामान्य / तेज़).
   - Dark mode not looked at on a device after the new scheme (home gradient is purple-ish `0xFF15131F…`, pages are warm brown — unify).
   - Onboarding, Commands, Aliases, Notes, Privacy, Diagnostics and the quick popup were **not** re-screened this session.
   - After a fresh install the user must re-enable Wake Word + overlay by hand; onboarding should end with a clear "सब तैयार है" check.

0. (Session 6) On **Samsung SM-M055F** (`R9ZY70GWVFT`, freshly installed & verified with Session 6 APK): open Settings → enable Wake Word + Display Over Other Apps → try 360° 3D rotation (swipe horizontally across Billu), tap Billu (`meow_gentle` / `meow_playful`, no `"khhhrrrr"`), and test real-voice wake (`"बिल्लू, नाचो"`, `"बिल्लू, म्याऊँ करो"`, `"आवाज़ कम करो"` → `"थोड़ा और"`). Later install on **Lava LXX503** via `C:\Users\Public\hpa_install.ps1`.
1. With the user: confirm the voice is audible and liked; tune presets (pitch 1.0–1.4, speed) if needed.
2. With the user: confirm Google Hindi offline pack installed; test 10–20 real spoken commands; read `adb logcat -s BilluHeard` to see what was heard; fix engine gaps from real transcripts (add lexicon variants such as Vosk/Google spellings: "लगाव"→"लगाओ", plus cat-activity Vosk variants if misheard).
3. Re-run: `:engine:test`, `:app:lintDebug`, `:app:assembleRelease` (measure size), `:app:connectedDebugAndroidTest` on the Lava (then on the M05).
4. Test on device: floating button, quick sheet, wake word in real use, mic step-aside during a call / WhatsApp voice note, phone-slow helper (Device Care / Files), close-app, tap-guidance pointing.
5. Spec deliverables still missing: fresh blind `heldout2.tsv` (≥250) + honest score; corpus total ≥2000 (now 1648); docs (README, ARCHITECTURE, PRODUCT_SCOPE, CAPABILITY_REGISTRY, ANDROID_COMPATIBILITY, HINDI_LANGUAGE_ENGINE, SPEECH_ENGINE, SECURITY, THREAT_MODEL, PRIVACY, PERMISSIONS, TESTING, PERFORMANCE, KNOWN_LIMITATIONS incl. licences, BUILD_AND_RELEASE, COST_MODEL, FUTURE_ROADMAP, CHANGELOG); GitHub Actions CI; capability counts per class; final deliverables A–F report.
6. Roadmap: AGP 9.5 + compileSdk 37 (Compose 1.12+); a commercially licensed cute voice; better offline ASR.

---

## 8. Commit history (newest first)

Sessions 8–9 combined closing commit: git log -1 at handoff. Standalone assets caa087f.
```
(next)  Session 7b: half-heard requests (bare key words, harmless guesses done without a vague confirm, काम→कम), HalfHeardTest
b77f494 Handoff: session 7 on-device test results on Samsung M05
b9e6a49 Session 7: warm full colour scheme, opaque bubble/pills, distinct top icons, one-line voice presets, plain sliders, no nav-bar scrim, UI audit backlog
4240089 Session 6: async Filament pump fix, 360° 3D drag orbit, remove purr/khhrrrr audio, Samsung SM-M055F full verification
6218c12 Session 5: World-class UX smoothness upgrade (async 3D, caches, earcons, haptics, recovery, onboarding)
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

## Session 8 in progress
Desktop connected at 21eab10. First adb check empty. Added Everyday intent routes, note changes and tests. Verification pending. User wants compact ginger only with natural movement. Skip the proposed enlargement.

### 2026-12-12 · session 8 · working tree (not a closing commit)
The user now prioritizes a small, cute, realistic orange Billu, smooth movement, multi-part dancing and running across the screen. Leave all other coats untouched until asked. Supersedes §7's larger stage proposal. Windows standalone project already had a BlenderKit rig, so keep its 47 clips. Do not replace with the earlier 15-track study. Session 8 material script C:\Billu-Character-Engine\scripts\modeling\ginger_s8.py rebuilds from Android git 21eab10, updates packed PNGs, adjusts specular and head scale. The matching rendering script is scripts\rendering\ginger_s8_preview.py. Khronos reported 0 errors and 0 warnings for candidate SHA256 9ec7a59be2f20ecb46c2ed75bc6711cad833a0c2caf959110fc06e2dae313bc0. Blender previews are desktop approximations. Coat is still a surface texture. No claim of photorealism or release rights.
- Reduced full home / popup / floating button to 120 / 82 / 48 dp. New shadow follows horizontal travel. Listening and resume clear orbit inertia. Launcher ACTION_MAIN does not call the mic. QuickAssistActivity deliberately does; wake handoff and re-listen can also do so. The precise earlier launch incident was not reproduced. Fixed the interpolation direction in Filament 1.70.2 and eased the blend. Default dance steps, turns and hops. Movement is within Billu's window. No cross-app control or hidden APIs.
- Settings cards, selected presets, descriptive pitch/rate, warmer dark palette, scrolling hint, note-delete confirmation, private voice licence reminder. Input uses offline preference even if the legacy online-recognizer setting was saved. No new permissions.
- Added 19 intent types and registry examples, Everyday.kt, EverydayTest.kt, extra dev corpus. Bare video/recorder/weather, timer confirmation, torch variants. "चला दो" alone stays a clarification. Offline date arithmetic, date/day, age, split, tip, discount, area. Diwali table limited to 2026 and 2027 (https://www.timeanddate.com/holidays/india/diwali?year=2026). Existing discount wording keeps calc.arithmetic; use "800 रुपये पर 25 प्रतिशत छूट के बाद कीमत" for the new handler. Weather/news are external app handoffs, navigation already existed. Recorder and camera modes need user action. Added media key requests, guarded last-note append/replace, shopping list variants; daily reminders already existed. Do not overstate coverage of spontaneous speech.
- First test caught a discount route collision, subsequently fixed without changing heldout.tsv. First motion tests caught a missing sleep-exit bridge and पूरे incorrectly treated as a speed modifier. Corrected both. Lava connected after initial empty adb. Final tests pending. Check C:\Users\Public\billu8_final.log and hpa_s7_tests.log for fresh results. No changes to signing, no publishing.

#### Session 8 final verification (supersedes pending above)
- After final code and asset edits, offline Gradle :engine:test --rerun :app:testDebugUnitTest --rerun :app:assembleDebug :app:assembleDebugAndroidTest succeeded (billu8_final.log, exit 0). XML 42 engine + 7 app unit tests passed. Corpus 1413/1413 dev, 261/261 previously used heldout, zero safety violations. :app:lintDebug succeeded (hpa_build.log). Ginger glTF validator 0 errors, 0 warnings, 4 infos. git diff --check clean. No INTERNET permission found in installed package.
- hpa_s7_tests.ps1 on Lava LXX503 only, both installs succeeded retaining data. Filament 1/1, capabilities 15/15 including temporary note edits and cleanup, wake 4/4. Synthetic speech triggers 3/3, decoys 0/9 triggered, commands 11/12, both one-breath sets 6/6. No new live human speech test. Samsung disconnected, still needs this build and checks.
- Typed nacho and daudo on Lava. Reviewed actual device frames (Public s8_dance.png, s8_run.png), home light/dark (night mode restored to custom_bedtime), history sheet, command list, settings cards, voice and contact sections. No FPS measurement. Run can still show हो गया while moving. Voice preset buttons appeared outlined at saved pitch despite प्यारा description. Check exact preset matches vs intermediate values. Settings reports missing Hindi pack despite successful offline speech probe, investigate before relying on status. Remaining UI audit includes onboarding without wiping user data, deeper settings subpages and dark mode beyond home. No changes to other coats. No session-close commit yet.

### Session 9 · 2026-12-12 · miniature orange Billu
- User wants ginger only, fully orange including paws/chest/muzzle, even smaller, expressive and smooth. Regenerate from commit 21eab10 with C:\Billu-Character-Engine\scripts\modeling\ginger_s9.py (writes app GLB). 1024 coat map with fine directional markings, fuller pupils, head scale 1.135. GLB SHA256 1dd4742956e2f168fe29b8b829840e00074616ad648199e9ae2f072112632750, 47 clips, validator 0 errors / 0 warnings / 4 infos. Blender ginger_s9_preview.py renders pose approximations. Surface fur, not strand simulation.
- Ginger-specific eye lead, delayed head turn and independent ear flick layered after Filament blend. Final braking for runs. Home 94 dp, tight 86 dp, onboarding 90 dp, popup 64 dp. Retain static floating button 48 dp. With overlay permission + floating button enabled, quick horizontal flick runs, flick up dances, ordinary drag still moves. One 60 dp tall moving window for ~6s, touch to stop. No new permissions. No screen inspection in app. Tests and live verification below when finished.

#### Session 9 closing — next session priorities
- Owner requested stop, save and commit now. FINAL SOURCE UNVERIFIED. Last edits in BilluLivingEngine, BilluCommandParser and BilluLivingEngineTest sequence ginger paw → face → chest → seated with listening interruption, autonomous and spoken grooming. Existing clips only. No new tongue mesh. Build and run tests before claiming results. Check पंजे चाटो, अपने बाल साफ करो, groom, negation, stop, sleep exit, actual visible mouth/paw contact and fur licking. Inspect rendered playback for robotic movement. Keep other coats unchanged until explicitly asked. Aim small, very cute and realistic with smooth expressive movement.
- Voice first. The existing offline WakeWordService invokes QuickAssistActivity over supported apps while unlocked, screen on, permissions granted. Voice toggle now first. Floating button optional, default false, preserve existing settings. Both were enabled on Lava. Owner asked whether to remove it, no removal requested. Verify real human Hindi wake, interruptions, auto-dismiss, touch behavior and battery on both phones. Before final edits observed a moving 253x135 px overlay over Clock on Lava after a sideways flick. In-app dance and run recordings on PC under C:/Users/Public/billu9_*_crop.mp4. No claim of universal overlay support.
- Ten further offline intents in Everyday, registry and CommandExecutor: next reminder, pending shopping count, purchased items, list to note, device uptime, coin, die, multiplication table, world clocks for selected cities, time after interval. Check list snapshot and duplicate prevention with disposable data, including interaction with cat parser. Continue useful offline outcomes and remaining UI checks. Verify selected voice preset state, Hindi pack discrepancy, status timing and dark mode.
- Latest PRE-GROOM build from C:/Users/Public/billu9_check.cmd succeeded incl lint, 42 engine + 8 app unit tests, dev 1413/1413 and reused heldout 261/261. Pre-groom installed on Lava LXX503 only. Filament 1/1 and capabilities 15/15 in that run, see hpa_s7_tests.log for WakeWordTest. Samsung Galaxy M05 still needs current build. No final-source test results. First check adb devices -l. Rerun offline engine/app tests, build, lint and hpa_s7_tests.ps1 after final edit. billu9_check.cmd has a Lava-only serial guard. Keep app data. No publishing or push.
