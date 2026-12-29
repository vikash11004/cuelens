# Phase 00 completion report · 0.0.1

Historical baseline. See the [Phase 00 follow-up](PHASE_00_HARDENING.md) for the current APK, validation and open items.

## Delivered

Native Kotlin and Jetpack Compose foundation, API 29 through target 37, development version 0.0.1. The [status page](IMPLEMENTATION_STATUS.md) lists the implemented boundaries and all seven destinations. See [architecture](ARCHITECTURE.md), [decisions](DECISIONS.md) and [limitations](KNOWN_LIMITATIONS.md). The only product document present was [prd.md.md](prd.md.md), the path specified by the fallback in AGENTS.md. No prior phase build or issue report existed.

## Verification

| Executed check | Result |
| --- | --- |
| Gradle wrapper and Android metadata resolution | Passed |
| Clean debug assembly | Passed |
| JVM tests | 3 domain and 3 application tests passed |
| Android instrumentation | 7 passed on API 37, including 2 synthetic hinge cases |
| Debug lint | 0 errors, 14 available-version warnings on the online run |
| APK verification | One debug signer, APK Signature Scheme v2 verified. The JDK emitted a native-access warning for the SDK signing utility. |
| Packaged manifest | API 29 minimum, compile and target 37, AndroidX private receiver permission only |
| Debug installation and launch | Passed on the Android 17 Medium Phone emulator |

The final clean offline run executed all 91 tasks with the build cache disabled. Offline lint reported no issues. The online run also checked for newer versions.

The emulator’s System UI process showed a timeout during its initial cold boot before the first app launch. It was dismissed before testing. The final debug APK launched in 5.947 seconds after installation. Two later force-stop restarts timed out in ADB. Android subsequently logged display times of 54.574 seconds and 28.179 seconds. Home became usable, and checks of portrait, landscape and 800 dp width showed the expected layout. The delay has no confirmed cause. Emulator launch timings are unsuitable for judging the PRD’s performance targets.

A final cold restart completed in 4.411 seconds. The previously selected Dark theme persisted across the process restart. The emulator ran in read-only mode and was shut down after testing.

## Reproduction

```powershell
.\gradlew.bat clean :app:assembleDebug :domain:test :app:testDebugUnitTest :app:lintDebug :app:connectedDebugAndroidTest --offline --no-build-cache --max-workers=3
```

Run online first to populate Gradle’s dependency cache. Follow the [setup and installation instructions](../README.md), [test plan](TESTING.md) and [device matrix](DEVICE_TEST_MATRIX.md). Reinstall after the connected test runner finishes.

The original 0.0.1 debug APK had SHA-256 `9BCE8F22EB7C98E5DC29AC3443662A56764F0D33ED53AF7335C7CB67068E0A7A`. This identifies this artifact only. Rebuilds on other machines can use different debug keys.

## Scope boundary

No physical phone, tablet or folding hardware was tested. API 29 runtime behavior and real capture permissions remain unverified. Recording, teleprompting and remote features are unavailable. Work stops at Phase 00.
