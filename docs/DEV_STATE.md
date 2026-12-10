# Development state (resume point)

Last updated: 2026-12-10. Keep this file current so work can resume without repetition.

## Build environment
- Builds run on the Windows PC: JDK = Android Studio JBR, SDK at `%LOCALAPPDATA%\Android\Sdk`
  (platform 36, build-tools 36.1.0, platform-tools).
- Gradle 9.3.1, AGP 9.1.0 (built-in Kotlin), Kotlin 2.4.21, compile/target SDK 36, min SDK 26.
- Compose BOM 2026.06.01 is the newest that compiles against API 36 with AGP 9.1.
- Commands: `gradlew :engine:test`, `:app:assembleDebug`, `:app:lintDebug`, `:app:assembleRelease`,
  `:app:connectedDebugAndroidTest` (needs a USB-debugging phone).

## Verified results (actually executed)
| Check | Result |
|---|---|
| `:engine:test` dev corpus | 1387/1387, 0 safety violations |
| `:engine:test` held-out corpus | first blind run 240/261 = 91.95 % with 1 safety violation; 261/261 after fixes (set is no longer blind) |
| Engine unit tests | 32/32 |
| `:app:lintDebug` | passes (abortOnError = true) |
| `:app:assembleRelease` | builds; unsigned APK 1,529,009 bytes (R8 minify + shrink) |
| `:app:connectedDebugAndroidTest` on Samsung Galaxy M05 (Android 16) | 14/14 pass |
| On-device parse latency | p50 7.1 ms, p95 8.5 ms |
| On-device speech | on-device recogniser present; Hindi model not installed but downloadable; offline Hindi TTS voice `hi-in-x-hia-local` ready |

## Bugs found on the real device and fixed
- Onboarding button pushed off-screen at font scale 1.5 → content scrolls, button pinned.
- Example chips clipped wrapped Hindi → custom growing buttons.
- Zero-width characters changed meaning ("टॉर्च चालू है क्या" + ZWSP → torch ON) → normaliser strips them.

## Next steps (in order)
1. Author `heldout2.tsv` (fresh, unseen, ≥250 cases) and report its first-run score honestly.
2. Expand the generated dev corpus so the total test cases reach ≥ 2000.
3. Manual device pass: permission flows after revoking (`adb shell pm revoke`), voice input, alarms in the clock app,
   SMS/WhatsApp composer, quick-settings tile, widget, shortcuts.
4. Docs listed in the master prompt (README, ARCHITECTURE, … CHANGELOG) and capability counts per class.
5. GitHub Actions CI: `:engine:test :app:lintDebug :app:assembleRelease`.
6. Roadmap: AGP 9.5 + compileSdk 37 to use Compose 1.12+.
