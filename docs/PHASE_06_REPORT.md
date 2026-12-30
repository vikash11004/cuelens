# Phase 06 · Dual-device recording studio

CueLens 0.6.0 (9) runs on API 29 and later and targets API 37. Install the [debug APK](../app/build/outputs/apk/debug/app-debug.apk) on both devices using the [Windows setup](../README.md#build-and-run-on-windows). Follow the [physical test walkthrough](TESTING.md#phase-06-dual-device-recording) and record results in the [device matrix](DEVICE_TEST_MATRIX.md).

## What changed

- Both roles use the existing offline authenticated transport. The [control protocol](STUDIO_PROTOCOL.md) adds negotiated commands, unique IDs, explicit acknowledgments, a camera-owned state revision and a fresh command namespace on each connection. No new dependencies, permissions or Room migrations were introduced.
- The camera operator explicitly authorizes a reader on the open preview. Local stop, revocation and disconnect remain available. CameraX events determine capture state. Reader commands go through the existing camera configuration and MediaStore pipeline. Failed and stale requests receive a negative acknowledgment. An accepted request never substitutes for a recording event.
- The reader can select a validated mode for the active lens, apply settings to an idle combined camera, start with countdown, pause, resume, stop, retake and end the session. The camera status opens monitoring for battery, free bytes, thermal level and audio selection. Scripts move by explicit send and save. Retake preserves the existing clip and starts a new one.
- Reader motion uses the camera’s countdown deadline and media duration. Matching combined scripts use the camera’s fractional word position and speed. Manual pauses and jumps can be followed by **Sync to camera**. After an interruption, old commands are discarded and the current camera report determines the next available actions.
- The connection can end while the camera continues recording. Use **Stop** separately. Original recordings remain on the camera. No streaming, file transfer or later-phase work was added.

## Validation

The final offline Gradle run built the debug and instrumentation APKs, the minified unsigned release APK and the release bundle. Distribution signing is not configured in this environment. Lint returned zero errors and one existing `UseKtx` advisory. The explicit trust-store commit check preserves the ability to report failed writes and revocations.

The final debug APK was verified with Android APK Signature Scheme v2. Its SHA-256 is `6619A94FA87D4BEF0E987BF5809981AD0E8D0786BC3E17080C75B9768A46F9C5`. The emulator runs preceded a lint-only rename of the internal Compose function `followCamera`. The tested build had SHA-256 `99EE2B72C0580DC96F2AB1E251E5B9F467E218EEF5566CE32619CF818A1228DD`.

- 52 JVM tests passed, comprising 42 domain tests and 10 app tests. They cover event transitions, authorization, duplicate and stale commands, expiry, framing, capabilities, clock differences and manual reader override.
- 26 Android regression tests passed on API 37. Five single-installation studio checks passed. The sixth method ran separately on two installations, matched the camera endpoint through mDNS, exchanged script settings and reconnected. The synthetic camera test also passed after reader disconnection, including rotation, prompt progress, MP4 inspection and byte-identical gallery copy.
- Two independent API 37 emulators exercised both role assignments on virtual Wi-Fi with emulated cameras and host audio disabled. The test used the private invitation exchange in the helper, then the production TLS transport and current camera and reader screens. It sent and accepted a synthetic script, checked denial before approval, approved on the camera, selected 720p, configured the prompt, started and paused video, resumed, suspended the reader transport, reconnected to the same take, stopped, recorded a retake and closed the session. The camera asserted exactly two new published rows. The final reader test also canceled a countdown and checked the initial reading cue against camera position.
- The first automated attempt timed out during navigation because the test did not advance the Compose clock. The test now uses the Compose v2 rule and frame-aware waits. Commands are issued through the reader controller in the test. The [manual procedure](TESTING.md#phase-06-dual-device-recording) covers physical taps and the optical QR step.

Physical network loss, hotspot policies, cross-manufacturer support, long takes, real microphone synchronization, thermal limits and numeric latency targets have no hardware sign-off. See [known limitations](KNOWN_LIMITATIONS.md).

## Reproduce

Run from the project root with the SDK environment in the README. Omit `--offline` if Maven dependencies are not already cached.

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :domain:test :app:testDebugUnitTest --offline --max-workers=2
.\gradlew.bat :app:lintDebug :app:assembleRelease :app:bundleRelease --offline --max-workers=2
```

For automated recording, start two disposable API 37 emulators on shared virtual Wi-Fi with emulated cameras, 720p AVC support and host audio disabled. Use empty installations with no trusted peers. This opt-in test writes test scripts and recordings and clears test trust afterward. Do not use personal installations.

```powershell
adb devices -l
$a = Read-Host "First emulator serial"
$b = Read-Host "Second emulator serial"
foreach ($device in @($a, $b)) {
    adb -s $device install -r app/build/outputs/apk/debug/app-debug.apk
    adb -s $device install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
    foreach ($permission in "ACCESS_LOCAL_NETWORK","CAMERA","RECORD_AUDIO") {
        adb -s $device shell pm grant app.cuelens "android.permission.$permission"
    }
}
adb -s $a shell am instrument -w -e class app.cuelens.StudioDeviceTest -e studio yes app.cuelens.test/androidx.test.runner.AndroidJUnitRunner
.\tools\Test-Studio.ps1 -Camera $a -Reader $b -SyntheticRecording
.\tools\Test-Studio.ps1 -Camera $b -Reader $a -SyntheticRecording
```

The helper requires a completion marker and a passing instrumentation result on both sides. Without `-SyntheticRecording` it runs the earlier discovery and exchange test. Android test commands and the separate rotation and capture checks are described in [Testing](TESTING.md).
