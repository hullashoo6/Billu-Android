# बिल्लू (Billu) — Handoff for the next session

Last updated 2026-12-12 IST, session 10 closing checkpoint. Read the closing notes at the very end. Character engine master d02e433.
**START HERE — read the latest notes at the END first, then this entire file. Session 10 supersedes older sitting, verification, and network instructions.**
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
- Session 10 explicit owner exception: optional YouTube Data API search using an existing key. INTERNET now declared. Send only requested search terms when configured. No other online services in Billu. Otherwise local data only; backup disabled; history off by default; no personal data in logs (debug-only "BilluHeard" logs exist, release builds don't log).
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

### Session 10 · 2026-12-12 · in progress
- Read full handoff. Clean start at app 5e4c751 and character engine caa087f. Two ADB checks empty. Baseline offline rerun XML shows 42 engine and 9 app tests with zero failures, errors or skips. No phone testing yet. Preserve data, no push. Owner requests a full Hindi UI audit and refinement, ginger only. Review voice and asset rights before any commercial delivery.
- Session 10 update: prior entry describes start only. Lava now connected. Original session 9 source built incl lint. First revised Lava run passed Filament 1, capabilities 15, wake 4 (synthetic). Found existing timerLifecycle used cancelAll and notesAndLists cleared named test list before running; first run used those tests, no prior inventory to establish impact. Replaced initial clears with skip guards, added reminder guard and empty-shopping-only snapshot/dedup test. No uninstall or app reset.
- Session 10 source: negation and grooming stops, Roman Hindi, softer ear motion, ginger shadow position, world clocks for eight more cities, Hindi recognition status now checks Google pack, custom voice preset state + wrapping buttons, home layout and idle mic animation. ADB on Lava only. Pre-change recordings sampled to Public billu10_daudo_frames.png and billu10_nacho_frames.png. Blender rig preview billu10_sheet.png vs billu10_rig2_sheet.png is motion only, uses original white patches. New scripts/modeling/ginger_s10.py run via bundled Blender background, uses session 9 GLB, changes just ginger paw/chest rotations, retains orange materials. SHA256 6f1f1f5fe0275978ca3604a8ef2cd4eb260c2ce4ed5f8d9fcb8b6667f470d1ea, validator 0 errors / 0 warnings / 12 infos. No tongue geometry.
- Final offline Gradle after test guards: reran 42 engine + 10 app unit tests (zero failures/errors/skips), corpus dev 1413/1413 and reused heldout 261/261, both debug APKs and lintDebug successful, hpa_build.log EXIT=0. See next entry for device results.

### Session 10 · latest playback changes — supersedes earlier numbers and sitting plans
- Owner wants goals completed directly. Examples "billu hanuman chalisa chla do" and "billu aarti lga do". No sitting for orange Billu. Disabled autonomous ginger sit, blocked spoken sit for ginger, grooming returns to standing. Existing wash clips still flex hind legs. Other coat assets untouched. Earlier Lava recording Public/billu10_groom_crop.mp4 and billu10_phone.png showed contact partly obscured from front. Later changed angle, removed premature completion badge on cat responses, fixed compact greeting and suggestion layout. Keep auditing large fonts.
- First shopping snapshot test failed because 2.5 s repeated-input guard skipped immediate identical phrase. Two distinct commands now exercise the executor twice, passed on Lava 15:33 pre-music run. No new app permissions. Unchanged policy: no Internet in Billu. YouTube itself needs connectivity, may show ads, sign-in or other prompts. PLAY_MUSIC requests YouTube package first. Exact defaults Hanuman Chalisa AETFvQonfV8 and Om Jai Jagdish Hare trO9IOn2z3I use direct watch intents. Other titles use MEDIA_PLAY_FROM_SEARCH, explicit searches remain search. Results DELEGATED, never report actual playback from intent success alone. Lava resolves both activity types. Do not use Accessibility or control external UI in the app.
- Initial playback patch caused reused heldout L242 ("youtube par gaane chalao") to route to PLAY_MUSIC. Restored generic no-title search, no corpus edit. Latest hpa_build.log EXIT=0, debug APKs and Android lint successful, 43 engine + 10 app tests rerun without failures, errors or skips. Dev 1413/1413, reused heldout 261/261, zero reported safety violations. No Samsung, human wake, long battery or interruption measurements yet.

### Session 10 · user clarification supersedes ALL fixed playback examples above
- Goal: ANY video/song from a natural description should start directly on YouTube. The 15:38 Lava run passed 1+16+4. That build only played two hardcoded videos: Android reported PLAYING + matching metadata and screenshots for both typed examples. Generic MEDIA_PLAY_FROM_SEARCH only foregrounded a stopped previous video for Kesariya. Additional audio focus and plain query attempts did not solve it. VIDEO_PLAY_FROM_SEARCH has NO YouTube handler on this Lava. Removed the entire hardcoded video catalog and mappings. Earlier direct playback results do NOT describe the current source.
- Generic phrases now preserve arbitrary title or description. Prefer the package-specific Android VIDEO_PLAY_FROM_SEARCH action, then YouTube results via encoded HTTPS URL. No Internet permission in Billu. General autoplay NOT solved. User has not authorized a YouTube Data API key / network access. Keep current offline rules unless owner changes them. Avoid task automation of external UI. Regression fixes preserved Play Store, device actions and story requests and resolved volume vs rain-sound video collision. Character gesture now consumed once by viewmodel to avoid replay on theme/keyboard changes. See C:/Users/Public/billu10_final.log for latest build (old hpa_build.log has a superseded failed run).

### Session 10 · newest owner authorization overrides earlier network prohibition
- User explicitly selected “Allow optional YouTube lookup with an existing API key”. No paid services, new accounts or other network use. Added INTERNET and updated onboarding and privacy. No YouTube credential found by project setting name or Windows environment variable name. Never paste a key into chat, source, CLI, logs or screenshots. User can enter their own key privately on the Lava via सेटिंग → यूट्यूब पर सीधे चलाएँ → चाबी जोड़ें. Off by default. Android Keystore AES-GCM, clear by disabling or erasing data, no backup. Only title goes in q. HTTPS youtube.googleapis.com search.list, part=snippet, type=video, IN, one relevance match, key in header, Android restriction headers. No embedded video choices. Validated video ID → watch link to YouTube, no playback guarantee, fallback to generic Android video-play / results page. Only DELEGATED. Google request, key restrictions, ranking, ads and live playback from search remain unverified until real key and network test. No app-controlled external clicks.
- Automated check uses a fake key and injected response only. First test attempted instrumentation package storage, save returned false on Lava. Changed to isolated test-only preferences in target sandbox. First run 15:57 is not a pass. Latest source and new results below.

### Session 10 · product audit and navigation pass, 12 Dec 2026
- Owner asks for a demanding founder review and improvements. North star is an actual completed task from another app, especially arbitrary video playback. Retain the optional default-off button until real voice tests justify removal. No ginger sitting. Do not change other cats.
- On Lava with enlarged text, inspected home, settings index, command guide and editable toss preview in Public/s10b_aud*.png. Tapping a guide example previously submitted a command. Now filter by Hindi category/example, review/edit then send or cancel. Latest update chooses the first matching example. Shorter first run with a first task, appearance stays in settings. Settings index gives access to notes, wake, recognition, voice, coat, calling, permissions, privacy and YouTube. Key path now सेटिंग → यूट्यूब → चाबी जोड़ें. Home has a shorter prompt, clear typing and mimic labels, explicit keyboard focus and blank input guard. Tap reply area to read latest conversation. Weak reference for bubble service.
- Intermediate 16:15 Lava suite passed 1+17+4 including simulated lookup but only 10/12 synthetic commands. A clipped torch phrase became चला दो and मम्मी को फोन लगाओ became माइक्रोफोन लगाओ and incorrectly routed to media. Added microphone and phone exclusions and regression cases. Do not guess the caller or flashlight from lost audio. Need real human wake, Hindi accents, end-to-end latency, interruptions, background battery drain and false triggers in conversation. No Samsung connected.
- Prioritize voice recognition and correctly verified completion over breadth. Keep ads, login and network errors distinct from successful playback. No API key supplied. Release risks include non-commercial voice, 16 KB alignment warnings for native libraries and a large debug build (~285 MiB, release size unknown). Revisit standing silhouette and transitions from live recordings. First-use flow still needs fresh-profile QA without clearing the user's data.

- Pre-final 16:22:34 full hpa_s7_tests.ps1 passed 1 Filament + 17 capabilities + 4 wake. 11/12 synthetic offline (torch clipped), wake 3/3, 0/9 synthetic decoys, 6/6 each one-breath path. Typed freeform Billu youtube pe lofi rain sounds chla do opened YouTube search, media STOPPED on Lava without key. Home labels and example layout, settings, wake section and back visually checked with large text. Both saved wake and floating button were ON, left alone.
- Pre-final Public/billu10audit_phone.png exposed a real missed groom despite text response. IME closing replaced the compact cat composable after consuming the command. Hoisted living engine to HomeScreen shared between both layouts. Final code built debug app and androidTest, engine 43 and app 10 passed (no failures, errors or skips). 1413 dev + reused 261 heldout passed. Lint 0 errors 68 warnings 2 hints. Public/billu10_final.log EXIT=0. Installed app update on Lava via adb install -r, no data reset. New recording Public/billu10ime_groom_crop.mp4 and 20 sampled frames billu10ime_phone.png verify paw raise and face wash, chest bend and standing return after keyboard closes. Still stiff and paw contact imperfect. No claim of realistic tongue or full visual acceptance.
- Automatic approval review rejected repeating the full suite after that last edit due to early timer/list risk. Rechecked skip guards, latest-item operations still deserve isolated test storage. Avoid running destructive test cases on user data. hpa_s7_tests.log is pre-final. No Samsung, live API or human speech results.

- Post-IME edit Lava read-only selection passed 9 tests via AndroidJUnitRunner. Filament 1, wake 4, capability checks for device info, calculation, parsing latency and speech services 4. Public/billu10_readonly.log. This does not cover the remaining 13 instrumentation cases on final source.

### Priority 1 · 12 Dec 2026 · goal completion
- Focus now on getting the task done. Lava LXX503 only. No new accounts, paid APIs or broader network access. Keep other session 10 decisions. Device tests below are selected cases, not the risky full hpa_s7_tests.ps1.
- Engine: clipped "चला दो" now asks a real question. Within 20s "टॉर्च" completes the request, a bare media title needs confirmation before leaving the device and fresh commands supersede the question. One-shot requests still work. Added Hindi and Hinglish "open YouTube and play" shortcut, mujhe…sunao, compound continuation preserves awaiting/options when a second question follows. New tests include cancel/expiry, interruption and timer then alarm.
- UI: wait for voice answers in the main assistant when responses are spoken, cancel delayed retry on new input/navigation/pause, removed debug logging of voice alternatives. Verified pause/resume now requires a before/after audio change. Stale play lookup result ignored after interruption. Playback through external apps remains delegated, never reported verified by Billu.
- Settings → यूट्यूब → वीडियो जोड़ें saves a local phrase and validated YouTube ID. Explicit lookup priority before optional Data API. No embedded title catalogue. Reject invalid hosts/IDs, duplicate names and control conflicts. Clear saved links individually or via erase-all. No credential needed for a saved name, YouTube itself requires connectivity. Unsaved free-form titles still need the optional key for lookup. No actual key supplied or live Data API result tested.
- Intermediate Lava: 7 selected tests passed including isolated preferences for saved links and mocked API. Screenshots Public/s8_b11ask, confirm, cancel verified typed chla do → kesariya unplugged → नहीं. Through the app UI added a temporary crane pond name; typed billu crane pond chla do. Public/billu11_video_save.log and yt11watch.png show correct YouTube metadata, BUFFERING then PLAYING, paused by tester. No real human speech verification. Next check final compound playback and remove temporary shortcut.

- Latest Priority 1 app code built and installed via adb install -r on Lava. Final 46 engine and 10 app tests with zero failures/errors/skips, dev 1413/1413 and reused heldout 261/261. lintDebug 0 errors, 73 warnings, 2 hints, five additional UseKtx suggestions. Public/billu10_final.log EXIT=0. AndroidJUnitRunner selected 11 tests OK (Public/billu11_finaltests.log) including Filament, 6 capabilities with isolated local-link/API checks, 4 synthetic wake tests. No destructive cases rerun. No Samsung attached. App now lists saved names first, API lookup below. Full composer cancellation path was verified before latest changes. Final compound UI test paused because device entered a call, then locked. User asked to unlock. Test shortcut name crane pond belongs to this session only, remove just that one after verification. No proof of arbitrary title autoplay without key.

- Final update superseding locked-phone note. After the phone unlocked, typed "billu youtube kholo aur crane pond chla do" reached the correct YouTube video. An incoming call appeared during this trial. Session reported STOPPED, so the final playback trial is inconclusive. Removed the temporary crane pond shortcut via the name-specific confirmation dialog and verified absence (Public/billu11_cleanup_remove.log). No user action needed for cleanup. Earlier intermediate PLAYING result is for saved-title input only. Next test with human speech, app interruption, and an approved existing key if available privately on the phone. No commit until owner says closing.

### Priority 1 continuation · 12 December 2026
- User confirms no API key, willing to speak test phrases. Existing optional lookup remains off, no new online services or accounts. No Samsung attached. App and test APK updates only, no uninstall. Continue to exclude destructive instrumentation cases.
- New stepwise dispatch keeps remaining clauses available after Android has to pause for permissions, selections and confirmation. Cancel and expiry discard them. Automatic speech retry on missed popup/follow-up bounded to one. Stop listening on interruption. Guard voice capture and callbacks during calls and lock. Recheck eligibility after async model load. New shared selection of recognition alternatives retains richer media title and prioritizes cancellation and negation. Debug timing logs contain only status and elapsed ms from wake trigger or mic start to execution report. No audio or transcript in timing logs. Standalone engine run passed after these brain edits. First app build failed Kotlin recursive type inference in ensureListening, added explicit Boolean return. Final verification follows.

## SESSION 10 CLOSING NOTES · 12 December 2026 IST · supersede earlier instructions

The user is in incognito. This is the Android checkpoint on main after 5e4c751. Use git log -1 for its hash. Character engine master d02e433 is committed locally. No push or release. User asked to close now. Priority 1 remains unfinished. Preserve app data, work only on ginger, no sitting. No paid services or new accounts. See earlier session 10 sections for code changes, design review, licence risks and recording evidence.

### Wake and final verification
- Lava BL1XBV23FB039700 only. User confirmed battery and time worked slowly from another app, third summon missed. Outcomes took 6.520 and 2.429 seconds from wake detection to execution report. The listener restarted, microphone not silenced. Changed wake energy check to retain 1.2 seconds of levels, kept strict name and decoy logic, used the real detector in tests.
- On that intermediate revision, user reported three appearances in four repeated time requests with uncertain spacing. Outcomes 6.219, 2.330 and 2.084 seconds. These are not end-of-speech latency measurements. Intermediate selected 11 Lava tests passed (C:/Users/Public/billu12_tests.log and billu12_metrics.log). Synthetic offline 11/12, torch clipped to चला दो. Wake 3/3 and 0/9 decoys, one-breath 6/6 per path. Do not treat this as final or production reliability.
- FINAL code shortened cooldown to 2500 ms, follow-on wait to 3200 ms, end silence to 750 ms, listens earlier, logs capture timing and tests 15 decoys. Final offline Gradle debug APKs + lint successful in 2m40s, EXIT=0 C:/Users/Public/billu10_final.log. XML 49 engine and 10 app tests, zero failures/errors/skips. Dev 1413/1413 and reused heldout 261/261. Lint zero errors, 73 warnings and 2 hints. git diff --check clean before closing notes.
- Final timing build NOT verified on a phone. After reading this file check adb devices -l first. Install with adb install -r only, preserve settings/data, check unlocked and no call in progress. Recheck repeated human wake in other apps, battery, interruptions, decoys, cancellation, slow first result and goal completion. Samsung Galaxy M05 still pending.
- Existing hpa_s7_tests.ps1 previously ran destructive timer/list cleanup before inventory. Unknown whether any pre-existing items were affected. Skip guards added but latest-item operations still need isolation. Automatic approval review blocked full replay. Use isolated data before full suite. Previously selected AndroidJUnitRunner tests were BilluFilamentLoadTest, WakeWordTest and OnDeviceCapabilityTest methods localVideoNamesResolveWithoutSearch, optionalYoutubeLookupUsesOnlyStructuredVideoResults, deviceInformationIsVerified, calculationIsLocalAndCorrect, parsingLatencyOnDevice, reportSpeechServices. No resets or uninstalls.

### New YouTube authorization and next priorities
- User confirmed no existing key and explicitly authorized setting up a NEW restricted YouTube Data API key in an EXISTING Google Cloud account WITHOUT billing. No spending, enabling billing, paid products or new accounts. No Cloud changes or key creation done. No gcloud, Google auth Python library or default credentials found on PC. Use official console and user sign-in as needed. Restrict to YouTube Data API v3 and Android package app.sahayak, debug SHA-1 6A:56:D3:CA:18:BC:B4:B3:CB:DA:93:C4:CC:60:71:F4:F4:23:DE:6F (verify against APK). Never expose key in chat, source, logs, screenshots or CLI. Enter privately on phone under सेटिंग → यूट्यूब → चाबी जोड़ें. Only optional YouTube title lookup is allowed online inside Billu.
- Verify arbitrary UNSAVED songs and videos with matching metadata and PLAYING. Keyless search did not reliably play. Saved name worked in a typed test, interrupted retest inconclusive. Test shortcut removed. Public/billu12_watch.py prepared but not run. Never hardcode examples or automate external UI inside Billu.
- Then continue premium Hindi UX, real ginger animation and lighting, offline capabilities and code cleanup. Do not touch other cats without owner approval. At next close update this file, commit both trees locally where changed, and provide another incognito continuation prompt.

## Session 11 CP04 engineering | H003
14 December 2026 | H003 | Original CP04 partial. Android history and diagnostics built. See Desktop Billu/15 Diagnostics/CP04-v0.1 and 03 Handoffs/H003. No ADB device, no installation. Next verify the isolated history, wake, consent and export tests. Workspace Git 36c76ce. Android local changes preserved with scoped patch.

14 December 2026 | H004 | CP04 partial. Lava updated in place. See 03 Handoffs/H004/CURRENT.md and 15 Diagnostics/CP04-v0.2. Workspace ad0c390. Verified Billu-Transfer-H004.zip.
# H004 | 14 December 2026 | CP04 partial
Lava LXX503 ARM64 updated in place to 0.1.0-v1-nano5-20m-cp042. APK verified by device hash. Cold launch 1873 ms. V5 unchanged 19,670,977 parameters. Debug installer 170,280,326 bytes vs 317,785,906. ARM64 filter and compressed native libraries. Retains offline recogniser and voice. 150 MB target open. Installer size excludes installed data and extracted libraries.
SHA256 a6cf670192ffc097446c02d0ee66aec3745417fd2d6c1df7191c2f44a47d99e3

First real-device model run 325/400 raw intent matches across 11 mapped goals. Median 60.13 ms, p95 63.32 ms. No speech, argument, safety or execution credit. See lava.tsv and cases.tsv. Debug app JVM suite 17 tests. Nine diagnostic fixture checks. Additional isolated device probe passed with 200 note and history cycles, reopening, retention and clear. This does not verify voice-to-history wiring. No personal audio collected. Separate opt-in debug recording allows a six-second repetition for manual local export. Never infer consent from diagnostics.

Matched desktop replay on 12 CP03 Hindi clips, 339 reference words. Vosk small hi 0.22 205 edits (60.47%). Whisper tiny Q5_1 345 edits (101.77%). Same PCM hashes. Script mismatch matters, including Roman output on one inspected Whisper clip. Keep Vosk for now. No mobile recognition or task success estimate. Do not train on evaluation cases.

Next run supervised consent and interruption tests, home wake to saved history off/on and redacted export on an isolated profile. Pair observed outcomes and separately consented WAVs with intent references. Test contact, alarm, uninstall and app-open confusions with synthetic targets and no external effects. Benchmark a stronger Hindi recogniser and test a smaller voice model for intelligibility before changing distribution. Prior CP02 human validation and CP03 acceptance remain open. See 04/v02/README.md. Desktop APK and evidence in 15 Diagnostics/CP04-v0.2. Transfer archive excludes APK, engines, raw audio and full Android checkout.


14 December 2026 | H005 | CP04 partial. Lava updated in place. See 03 Handoffs/H005/CURRENT.md and 15 Diagnostics/CP04-v0.3. Workspace f00a72b. Verified Billu-Transfer-H005.zip.
# H005 | 14 December 2026 | CP04 partial
Lava LXX503 updated in place to 0.1.0-v1-nano5-20m-cp043c. V5 unchanged. SHA256 8b9c029fa11d9e43ef1dd08f295f734f2f8570ccbdab2490a4ebd71172d37929. Launch verified. Split QA APK 107140896 bytes plus identical 63145178 byte offline ONNX pack. Combined first installation exceeds 150 MB. Pack hash matched CP042 and real synthesis produced nonzero PCM. No subjective voice rating. Prior CP042, CP043 and CP043b retained. Use 04/v03/README.md. Do not install the APK alone on a clean device.

400 repeat diagnostic cases. Raw 325 correct, 75 wrong. Projected guard 334 matches, 32 holds, 34 wrong. Wrong call proposals 23 to 0. First guard version held too many requests, 319 matches. Refined call phrasing and alarm and deletion checks. See result.log for timing. Six guard assertions and disposable database tests passed. Simulated routing excludes actual dispatch, observer and ASR. Do not claim zero risk. Re-evaluate with independently collected speech, including compound and pending commands.

CP042 owner reported correct Monday from home and history visible. One six-second approved introduction exported with wake still enabled, non-silent. Small recogniser lost the start of a name. Large Hindi recogniser closer, still approximate. No private audio, names or transcripts in this bundle. No trace proving automatic fault detection. 75 observer goals with scorer. Owner reported 2/3 follow-up tasks succeeded (arithmetic and no-call). Spoken December failed. Build c adds bounded spoken date conversion and Android assertions, still needs voice retest. The name probe was not a task. Vaani approximated name but changed surname spelling. See goals.csv. Continue with genuine consented commands, denial and interruption, screen-off and history disabled, capture metadata only with opt-in.

Vaani is the small Hindi Whisper Vaani Q6 checkpoint. No personal samples included in WER. Matched desktop speech scores (engine, words, edits, WER percent, clips better and worse than small) [('small', 339, 205, 60.47, 0, 0), ('vosk', 339, 185, 54.57, 8, 1), ('fast', 339, 458, 135.1, 0, 12), ('vaani', 339, 127, 37.46, 10, 1)]. Small is the production Hindi Vosk. vosk is full Hindi 0.22. fast is Hindi Whisper Base greedy. Malformed UTF-8 replaced before normalization, so treat Whisper as a pipeline diagnostic. Vaani results only if complete. Keep small until name accuracy, task completion, latency and mobile memory are evaluated. No training. CP02 human validation and CP03 acceptance still open.


# H007 | 14 December 2026 | CP04 partial, CP05 audit underway
Lava LXX503 updated in place with owner approval. CP044 cold launch 2037 ms. Split QA APK 107148136 bytes SHA256 b0f3e0658dff43a65a122712190e7e71f16e2d6a87ee656367af494741f07058. Existing 63145178 byte ONNX voice retained. Automatic JobScheduler download observed growing in private storage. Vaani Hindi small Q6 206820806 bytes verified by independent adb SHA256 0c177e83f5924fcf9e94e729038314e1ba80e3e750ada5d379e977d79cd1ba74. No manual staging on phone for Vaani. Network type not measured. Vosk remains active. No GGML inference, performance comparison on Android, automatic activation or rollback yet. No training or model release. H006 mobile-first delivery rules still apply.

CP043c owner report 0/1 weekday probe. Maps opened unexpectedly for 14 Dec 2026 (Monday). Exact ASR, wake and history unknown. CP044 now checks travel cues and date conflicts and adds limited normalization. May reject genuine dated travel and some indirect/pending requests. No claim of a live fix. Sample cancellation now wipes the shared PCM buffer and cancelled export discards the sample. 30/30 app JVM tests passed including 7 transfer and 6 CP44 tests. Four synthetic replay cases passed. Human consent decline, interruption, screen-off, history off/restart, true end-state and spoken retest still open.

CP05 first audit. Candidate v1.2 only, 116430 rows, 109342 distinct normalized strings, 7088 repeat occurrences. 388 strings across 979 rows have multiple (label, mode, execute) plans. Zero conflicting groups with identical full context, but every text/context pair was unique. No contradiction clearance. Review context-review.csv by candidate ID before filtering. No normalized exact or digit-masked overlap with the 50000 exposed CP02 inputs. This does not test semantic or family leakage. V5 107497 rows, 20000 bench rows, six V5/V6 weight hashes. 102726 distinct V5 strings also in candidate. No private trials accessed.

Next continue original CP05. Reconcile V1–V4, Instinct and 132317 projection provenance with V5 revision. Audit template/semantic overlap, slots, consent and missing scenarios, index 66 private attempts separately without copying them. Keep CP02/03 acceptance open. Separately benchmark Android whisper.cpp compatibility, memory, latency, battery, names and goals before any activation. Retest CP044 date, navigation and privacy with consent.

Android main 361950e plus existing working changes including app/build.gradle.kts version suffix. Billu-Nano master 8f540aa. See 04/v04, 05 and STATUS.txt. Keep all rules and update all affected files and verify a new transfer before every checkpoint or session end. H006 and previous versions retained. No APK, private audio, weights or full Android repo in transfer.


## H008 | CP045b | 14 December 2026
CP045b Lava QA, 14 Dec 2026. Debug arm64 only. Android SHA256 b36ab46572b902d3666690b754c5fe54057c2637aebabc29ad634b7f2354e17e
Vosk captures the live command, still provides endpoint detection and fallback. On the built-in recognizer path nonempty free text allows local Vaani decoding of the same PCM. Only fresh battery, weekday and bounded addition questions may substitute a hypothesis. System recognition paths may bypass both. No evidence for general replacement. High latency and persistent native model memory remain issues.
Build from Android Studio JBR with gradlew.bat --offline --console=plain -PlavaCompact=true -PvoicePack=true :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest. Split APK needs existing voice43 pack. Never clear data. Use CP044 saved APK to roll back on the same QA installation if needed.
Native rebuild: clone ggml-org/whisper.cpp at 4979e04f5dcaccb36057e059bbaed8a2f5288315 into Billu-Nano/Workspace/whisper-android, install Android SDK ndk;27.2.12479018 and cmake;3.22.1. Copy native.py and backup.py (from Billu-Nano/Workspace/H008) to Workspace/H008, run python -B native.py. Copy native/libbilluvaani.so to app/src/main/jniLibs/arm64-v8a. MIT license in assets. Offline inference, no upload. Run python -B restart.py there with JBR on PATH or set ProgramFiles. Requires local CP04v3/vaani.bin plus a real HTTPS tail fetch. Do not run deployment helpers blindly.
Run adb shell am instrument -w -e class app.sahayak.ui.VaaniProbe app.sahayak.test/androidx.test.runner.AndroidJUnitRunner after installing matching APKs on authorized QA device. Read adb shell run-as app.sahayak cat cache/v45.txt. Test synthesizes four fixed questions. Same 16 kHz PCM to both, raw Vosk final vs Vaani with eligibility filtering. Engine and allowlisted read-only Android executor only. Excludes wake, real mic, V5 and live fallback. No claims of field acceptance. 3/4 vs 2/4. Latencies include model setup unevenly. Missing native file forces fallback and persisted failure marker blocks another try. Real OS process crash, reboot, corruption and binary upgrade rollback not proven.

See Desktop Billu H008 for tracker and current status. Carry forward all permanent instructions.

CP045c supersedes CP045b. New SHA256 ec00b89ac945d50abe90ab2f045db6e990dcc014a5d161419692c6e50c7f3e55. CP045b owner reported 20 December Sunday, addition 12 and 100% charging, all correct. Two live Vaani selections logged (6609 and 4678 ms), not enough evidence to assign engines per turn. CP044 user had today's weekday rather than an unambiguous date, missed arithmetic, correct battery. Different dates and parser changes preclude controlled comparison. User found CP045b slow. CP045c now skips the second pass on clear supported questions and unrelated text. Ambiguous question fragments can still trigger a slow pass or be missed. This is a limited QA experiment, not general ASR replacement. Live CP045c timings require retest. The current VaaniProbe measures selective routing. Use commit 74e6e23 for forced comparison. Excludes live V5 gating and final spoken playback.

## H009 | 14 December 2026
CP046 Android, 14 December 2026. Use the self-contained Samsung build for fresh arm64 QA. Lava split requires its retained voice43 pack. Source and tests in Billu-Android. Android Studio JBR, gradlew.bat --offline --console=plain -PlavaCompact=true :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest. Only add -PvoicePack=true for the historical split QA build. Fast decoder build uses the same pinned upstream and toolchain as CP045. Run fast.py from Workspace/H009 with backup.py, copy libbilluvaanifast.so into app/src/main/jniLibs/arm64-v8a. ARMv8.2 dot product and half precision, 64 frames of extra audio context versus 128 previously. Existing library is retained. Speed46 compares both on the same synthesized PCM in alternating order twice per question, including cold initialization. No microphone, V5, final playback or real-world latency claim. Results transcribed for Lava, direct file for Samsung. Changing two variables prevents attributing the improvement to just one. Vaani remains limited to selected read-only questions. Samsung held both 14 December trials as CURRENT_DAY. No deadline or broad release acceptance.
Run adb shell am instrument -w -e class app.sahayak.ui.Speed46 app.sahayak.test/androidx.test.runner.AndroidJUnitRunner on a consenting test device with installed matching packages. Read cache/speed46.txt via run-as. Network46 did not finish before testing switched to USB verified bytes. No network success claim. Recovery46 and OfflineRecovery46 are one-shot fixtures, require explicit reboot approval and isolated app data. Never use the reboot scripts indiscriminately. Reinspect the phone and obtain confirmation first.
See Desktop Billu/03 Handoffs/H009 for final results and all prior rules.

## H009 CP046b
Freshly installed CP046 then updated in place to CP046b on Samsung SM-M055F. USB staging SHA256 matched. Automatic Samsung delivery failed before transfer. Network probe interrupted by QA, root cause unresolved. Verification interruption test on boot 26 to 27 exposed missing job. CP046b schedules unfinished checks at boot, package replacement and launch. Recovered existing full partial file offline after update and launch. Checked corrupt digest, injected incompatible load and stale marker with fallback to prior file, rejected repeats and verified SHA of both copies. QA fixture, not full crash or production model promotion. No confirmed autonomous post-fix reboot pass. Lava was rebooted after real network interruption at 204789753 bytes, boot 34. Disconnected before verification. Reconnect and inspect no_backup/recovery46/result before running Recovery46#verify. Distinguish full file finalization from resuming a partial HTTP transfer. No unqualified recovery claim.
Keep all owner closeout rules. Public source only at https://github.com/hullashoo6/Billu. H009 archive is private.

## CP046b Samsung recovery | 14 December 2026

Samsung passed the second reboot test. After deliberate removal of the scheduled job, automatic verification of a fully staged file finished before UI launch. The instrumented check passed and confirmed the previous file and verified copy matched the pinned digest. Injected failure cases covered a wrong digest, loader failure and stale trial marker. A healthy trial was accepted. Actual partial HTTP resumption across reboot and a real failed production upgrade remain unverified. The Samsung model was staged by USB after the network attempt stalled.

H010 supersedes the pending Samsung result in H009. Boot 27 to 28. Lava readback remains pending. CP05 audit estimate 8/10 work areas, independent Hindi and provenance review and approval of the frozen dataset outstanding. Preserve all permanent rules, versions and previous evidence. Next investigate automatic mobile download, explicit date accuracy and real response time. No training or release.


## H013 | 15 December 2026 | CP047 on Lava and Samsung | CP06 partial

On Lava the H009 recovery fixture stopped after 204789753 bytes at boot 34. Before removing the old install, read verified boot 35, checked the pinned SHA256 of the final 206820806-byte model and ran Recovery46 verification successfully. This demonstrates recovery after a physical reboot. It does not quantify bytes retransmitted. Failed upgrades remain injected tests only. Then removed the Lava test and app packages, installed CP047 fresh, launched successfully and observed the normal app transfer from empty storage to verified digest without USB model staging. APK SHA256 6215fdce6b81f96f55c154dbd8793a47e73293cf1ecaf66d2dbe30d335e0ef59. Automation did not change microphone permissions. Check microphone and wake setup interactively after reinstall. Samsung CP047 was an in-place install. Public source 27c04de. Only private evidence and original source were committed to private repositories.

38 JVM tests passed. Kotlin provisional family classification 72/72, including all 11 old Python misses. First run failed on regional terms, corrected before delivery. Echo only, no new contact selection. Clarify ambiguous roles even where the template expects a label. Voice operation with live follow-up remains open. No model training or release.
CP06 collection includes 100 Hindi-containing conversations with 319 turn pairs, seven local FLEURS WAV samples and a separate evaluation of ten unfamiliar Bhojpuri benchmark expressions across three districts. No reliable unique speaker count. No training clearance. See 06/v03/REPRODUCE.md, source licenses and local assets. Exclude raw speech and private dialogue from Git.
On 45 text diagnostics V5 head 39, V5 cosine 37, MiniLM 33, MuRIL cosine 27 and Qwen teacher constrained prompt 16. Retain V5. The first polling window expired while bytes were still arriving. The extended wait verified the file without resetting the download. Open defects include regional recognition errors, unstable names, weak teacher prompt performance, untested pending corrections and no independent live family acceptance.
Samsung clips synthetic exact /8 Vosk, Vaani [7, 5]. Word edits [17, 14] / 81 on 7 clips.
Samsung regional synthetic exact /8 Vosk, Vaani [5, 4]. Word edits [56, 42] / 78 on 10 clips.
Lava clips synthetic exact /8 Vosk, Vaani [7, 3]. Word edits [17, 14] / 81 on 7 clips.
Lava regional synthetic exact /8 Vosk, Vaani [7, 4]. Word edits [58, 42] / 78 on 10 clips.
Two human clips of the same name, each pair in Vosk then Vaani order. Samsung [[1,0],[1,1]]. Lava name in human speech [[1, 0], [1, 1]]
Next collect consented fictional correction commands, check silent cancellations and false contact proposals, test name confusion across speakers and leave contact automation off. Independent CP05 review and freeze still required. Carry forward all permanent rules. ZIP excludes binaries, external raw resources, test environments and model weights.

## CP048 | 15 December 2026

Billu is a conversational tomcat with phone abilities. Common conversational turns and direct dance and run requests get a separate route on ordinary non-pending turns. Short context expires after 45 seconds. Local authored vocabulary includes 298 forms across 30 topics. No model retraining. Keep automatic contact selection disabled.
Volume-up and max requests now target media, ringtone, voice call, alarm and system, with notification exclusion and readback. One Lava physical test reached the requested levels and restored the original settings. Linked controls and other phones require separate validation.
43 JVM tests and two instrumented tests passed on the corresponding private build. Generated speech route counts in order volume /6, tricks /4, social /4 and control cases /4 were [5, 3, 3, 4] then [6, 4, 4, 4]. Control cases score route classification only. Reused development phrases, no human recognition rate implied. Main character stage 94 to 126 dp, quick view 64 to 84 dp. Revised lighting, posture and motion. No commercial release.

## CP049 | 15 December 2026 | CP06 partial
Local dialogue state composes replies using up to three preferences, a correction, mood and cause across short exchanges. Two minutes of inactivity ends recall. Forget clears these slots only, not existing transcript history. Keep pending tasks and mimic separate. No model training. Regional greetings and moods, Hinglish, three rotating jokes, listening and recovery replies are limited authored coverage. Ginger rig uses coordinated gaze, attentive ears, chest and idle jaw offsets, reduced ambient light and stronger rim on existing fur. No new mesh or fur asset. Test continuous motion and sustained frame time.
49 app JVM tests passed including six conversation tests. Compare live speech separately. BilluTurnCount debug events final, asr_miss and route_fallback contain labels only and miss some failure modes. No human fallback improvement claim.

## CP049b | 15 December 2026 | CP06 partial
Owner-reported live speech on Lava, one speaker, build and ASR transcript unknown. Two everyday turns. Greeting plus what are you doing got only Namaste, partial. Standalone what are you doing got an appropriate answer. Strict missed goal 1/2, generic fallback 0/2. No evidence of a population rate. Keep owner utterances out of training.
Added complete greeting-question recognition and preference for a fuller doing question over greeting-only readings. No inference from hello alone. 51 JVM tests including 8 conversation tests. Recheck both turns aloud on CP049b including natural pauses. If recognition ends on hello alone, inspect endpoint timing. Never claim measured speech reduction from typed tests. Retain H015 CP049 tests and all limitations.
