# Phase 01 follow-up · CueLens 0.1.1

## Scope

This update addresses the recording risks in the [original camera report](PHASE_01_REPORT.md). It retains CameraX 1.7.0 and the Camera2 backend, API 29 minimum, target 37 and the existing Android and domain modules. No dependencies or permissions were added. No later-phase features were started.

- The camera recovers pending movies after reopening. It checks ownership and the generated name, skips live writes, removes empty entries and requires a decodable frame to publish recovered footage. An explicit rescue action copies damaged bytes to Downloads without overwriting the original.
- Measured rate results persist for 24 hours for the exact mode. Manual retesting can clear the warning. Diagnostics distinguish default and alternative encoders. The selector checks SD candidates and retries variable ranges if a fixed range fails validation.
- Capture monitors battery, microphone mute, prolonged zero audio amplitude, track timing, thermal status and storage. A 2% allowance and observed recording rate inform the space estimate. Sensor-based video orientation supports rotation-locked displays. The viewfinder warns about different framing and rejects focus taps in letterbox margins.

## Evidence

- Gradle assembled both debug APKs, the optimized unsigned release APK and the app bundle. Release vital lint passed. Only the debug app was exercised on Android.

- The signed [debug APK](../app/build/outputs/apk/debug/app-debug.apk) has version code 4 and SHA-256 `453129A065834624FC14E837714345A830916ED2C2C49ABEBA57C4CDDF5C86F9`. Signature scheme v2 verified. Camera, audio and the app-private receiver permission are the only declarations.
- 23 JVM tests passed. Debug lint reported no issues. Test coverage includes timing thresholds, silence, storage, preview geometry, rotation hysteresis, recovery state and camera mode checks.
- The Android 10 AOSP emulator passed 17 instrumentation tests and a separate opt-in recording test. A first run exposed a new empty MediaStore row without a backing file. Opening the pending descriptor with non-truncating read/write access fixed cleanup. The final recording contained 144 AVC frames over 5.108 seconds at 640 × 480, a 90° MP4 rotation matrix and 5.085 seconds of AAC. MediaStore reported null orientation on this image. A previous 720p take measured 23.65 fps against 30 fps before the next run selected SD.
- The opt-in test records on emulated hardware with host audio disabled. It decodes a frame, checks AAC and video samples, duplicates the test clip to an isolated pending row, simulates loss of the live claim and checks exactly-once publication. The malformed-file test compares preserved bytes and the original. This does not test an actual power loss.

- Android 17 passed the same 17 instrumentation tests and one opt-in capture test. System UI timed out during emulator startup and the dialog was dismissed. The published 1280 × 720 MP4 had a 90° rotation matrix, 116 AVC frames over 5.765 seconds (20.12 fps) and 5.642 seconds of AAC. The frame rate fell short of 30 fps. The 123 ms difference in track lengths warrants review and does not measure acoustic sync. Both emulators were shut down. The temporary Android 10 image was removed.

## Reproduction

Use the [build and install guide](../README.md) and the [instrumentation commands](TESTING.md#opt-in-recording-test). Review the [device matrix](DEVICE_TEST_MATRIX.md) and [remaining limitations](KNOWN_LIMITATIONS.md). The [manual checklist](TESTING.md#phase-01-physical-camera-checklist) covers hardware qualification. No physical phone was connected. CameraX can select a codec by MIME but the public recorder builder does not expose a named encoder override. No acoustic synchronization, hardware encoding, high-resolution or endurance claim follows from the emulator tests.
