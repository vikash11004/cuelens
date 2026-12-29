# Phase 00 follow-up · CueLens 0.0.2

This update addresses foundation issues from the [original report](PHASE_00_REPORT.md). It preserves the seven destinations, offline behavior and API 29 minimum. No recording or other later-phase feature was enabled.

## Changes and evidence

| Area | Result |
| --- | --- |
| Startup | Home no longer opens Room or checks capacity. Theme initialization has a bounded fallback. The application schedules temporary file cleanup on IO. |
| Settings | Capacity refreshes every 15 seconds while resumed. A picker-based private file check handles invalid selections, size limits, low space and cleanup. |
| Data | Room v2 protects titles and content with Keystore-backed AES-GCM. Migration from v1, Unicode readback, write and count passed. Damaged DataStore preferences reset to system appearance with an explicit notice. |
| Layout | Multiple separating folds are processed. Semantics tests check labels and roles. The Android 17 accessibility tree exposed both added translations at 160% font scale. |
| Toolchain | Updated the wrapper, catalog and runtime locks. Compose UI 1.13.1 required compile SDK 37.1 or newer. Installed stable 37.2 revision 2 and retained target 37. |
| Build | Gradle 9.9.4 built the debug and instrumentation APKs, optimized unsigned release APK and AAB. Debug lint reported no issues. Release vital lint passed. The debug APK signature verified. |
| Privacy | The packaged manifest contains the app-specific AndroidX receiver permission only. No internet, camera, microphone or broad storage permissions were added. |

## Executed tests

- JVM tests passed in both modules, with five app and three domain cases.
- All 13 instrumentation cases passed on **each** of API 29 and API 37. Both runs installed the generated test and app APKs and invoked AndroidJUnitRunner via ADB. Coverage includes single and multiple folds, role labels, six information routes, navigation, activity recreation, preferences, manifest policy, Room migration, capacity and staging. Low-space tests inject a capacity limit. Interrupted cleanup tests create an abandoned part.
- A separate API 29 system picker check selected a local 48-byte TXT document. The UI reported success, the staging directory was empty and the original SHA-256 was unchanged.
- Both optimized builds opened Home and Settings with a real script count and capacity value. A disposable certificate signed only the test copy. The key was discarded and the distribution outputs remain unsigned. Both emulators were shut down. The temporary Android 10 image was removed.

## Startup samples

The [measurement script](../tools/Measure-Startup.ps1) force-stops the process before each sample. Times are Android Activity Manager initial display measurements in milliseconds. Filesystem and runtime caches may be warm.

| AVD | Variant | Five samples in order | Median |
| --- | --- | --- | --- |
| Android 10 AOSP | Debug | 446, 401, 403, 616, 397 | 403 |
| Android 10 AOSP | Optimized | 338, 252, 250, 239, 299 | 252 |
| Android 17 Play Store | Debug | 5795, 6041, 6267, 7554, 7589 | 6267 |
| Android 17 Play Store | Optimized | 1981, 1770, 1201, 1973, 1760 | 1770 |

The Windows host ran one headless x86_64 emulator at a time with two virtual cores, software graphics and 1536 MiB requested RAM. The Android 17 emulator logged unresponsive System UI and Play services during boot. The System UI dialog was dismissed. The previous 28 and 55 second waits did not recur in these samples. The optimized results do not establish release performance on physical phones.

## Reproduce

Use the [build and install guide](../README.md) and [test steps](TESTING.md). The [installable development APK](../app/build/outputs/apk/debug/app-debug.apk) has SHA-256 `D1AC9749EFCAB6421D7ABC847708CD037D8AD3050D947EBBB89FD330AE13CE98` for this build.

Remaining work is listed in [known limitations](KNOWN_LIMITATIONS.md) and the [device matrix](DEVICE_TEST_MATRIX.md). Phase 01 remains unstarted.
