# Device test matrix

## Phase 01 follow-up · 0.1.1

See [recording evidence](PHASE_01_HARDENING.md) and [manual checks](TESTING.md#phase-01-recovery-and-guard-checks).

| Environment | Checks | Result |
| --- | --- | --- |
| Windows and SDK 37.2 | Debug and release builds, JVM tests, lint and APK signature | Passed, 23 JVM tests, clean lint, v2 debug signature |
| API 29 AOSP x86_64 emulator | Regular suite and opt-in recording, pending recovery and raw copy | 17 + 1 passed. Final SD clip measured 28.19 fps with AAC. Earlier 720p take missed its target. |
| API 37 Medium Phone x86_64 emulator | Same regular and opt-in tests | 17 + 1 passed. 720p AVC with AAC measured 20.12 fps. Timing and throughput targets remain open. |
| Physical phones and foldables | Hardware codecs, 1080p through 4K, acoustic sync, sustained load, focus, sensor and hinge behavior | Pending. No physical hardware connected. |

## Phase 01 · 0.1.0

[Camera report](PHASE_01_REPORT.md) · [Test procedure](TESTING.md#phase-01-physical-camera-checklist)

| Environment | Checks | Result |
| --- | --- | --- |
| Windows, Android Studio runtime, Android SDK 37.2 | JVM suites, debug and release builds, lint and debug APK verification | 18 JVM tests passed, lint clean, signature v2 verified, unsigned release APK and bundle built |
| API 37 Medium Phone AVD, 720 × 1280, 280 dpi, 2 virtual cores | Regular Android tests, includes rationale, manifest, empty and interrupted pending videos | 16 passed |
| Same AVD with emulated cameras and host audio disabled | Opt-in capture, publish, read AAC and video samples, decode first frame | 1 passed, rear portrait software AVC 1280 × 720, 5.142 seconds, 28.98 fps measured |
| Same AVD, manual development checks | Rear portrait silent, front landscape with AAC, rear 15 fps with AAC, rotation, zoom, diagnostics, cancel and repeat | MP4s published with expected dimensions and rotations. Zoom reached 3.9×. Canceled countdown added no movie. One focus request reported failure. Two early 30 fps trials ran below target. |
| API 29–36 phones, CMF Phone 1, flagship, limited and single-camera models | Both lenses, all listed qualities and rates, hardware AVC/HEVC, actual playback, frame loss, battery, sustained sessions | Pending |
| Physical phones with microphone and speaker | Permission denial, privacy switches, interruption, acoustic synchronization and drift | Pending |
| Tablet, folding phone, split window, TalkBack, real storage and thermal limits | Capture controls, resizing, safe finalization, vendor and accessibility behavior | Pending |

No physical camera hardware has been validated. Earlier emulator findings below refer only to the foundation.

## Phase 00 · 0.0.2

“Passed” applies only to the checks in the corresponding row. See [manual steps](TESTING.md) and [follow-up evidence](PHASE_00_HARDENING.md).

| Environment | Checks | Evidence |
| --- | --- | --- |
| Windows, Android Studio JBR 25, API 37.2 SDK | Debug and release packaging, lint, JVM tests | Passed, 8 JVM tests and no reported lint issues |
| Android 10 API 29 x86_64 AOSP emulator | 13 instrumentation tests, private staging through system picker, debug and optimized launches | Passed. Original TXT checksum preserved, staging empty after success |
| Android 17 API 37 x86_64 Medium Phone AVD | Same 13 instrumentation tests, large type in two locales, startup | Functional tests passed. Slow debug launch, system services timed out during boot |
| Both emulators | Single and multiple synthetic separating folds, navigation, permission manifest, private files, theme recovery, migration and Unicode round trip | Passed, no physical hinge validation |
| Android 17 API 37 at 1.6 font scale | Read accessibility tree for Hindi and Spanish Home | Both reported all six information rows and a named Settings action |
| Android 12–16, budget devices, CMF Phone 1, flagship devices | Startup, power, lifecycle, window and vendor differences | Pending, no matching devices connected |
| Physical tablet and foldable | Split-screen resize, fold mechanics, actual cutouts and touch targets | Pending |
| TalkBack | Spoken labels, focus order and gestures | Manual pass pending. Semantics tests cover labels and control roles only |

Record model, OS build, target build, posture, navigation mode, steps and actual result for each follow-up. Avoid recording any private content or device identifiers. Camera performance and recording were outside Phase 00. Remote-device scenarios are outside both phases.
