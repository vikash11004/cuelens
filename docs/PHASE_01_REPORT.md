# Phase 01 · CueLens 0.1.0

The Professional Camera destination provides live CameraX preview and local MP4 recording on Android 10 and newer. The [architecture](ARCHITECTURE.md#native-capture) and [decisions](DECISIONS.md) describe the boundaries. The repository's [product specification](prd.md.md) uses the alternate filename in AGENTS.md.

## Use the build

Follow the [Windows setup](../README.md#build-and-run-on-windows) to set the JDK and SDK paths. With one authorized test device connected, run the following from the project root.

```powershell
.\gradlew.bat :app:assembleDebug
adb devices -l
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -W -n app.cuelens/.MainActivity
```

Select **Professional Camera**. Grant access, open the information icon to inspect detected options, then tap the format row to choose a quality and countdown. Select audio or silent capture, start with the red button and stop with the square. Check the save result and open Movies/CueLens in a gallery. The camera and microphone are optional hardware. A camera without a compatible recording session may only preview.

## Implementation

- CameraX 1.7.0, Camera2 characteristics and Android MediaCodec probes validate SDR AVC and HEVC modes. The engine checks 1280 × 720, 1920 × 1080, 2560 × 1440 and 3840 × 2160 individually. Recording options show only compatible tuples. Frame-rate labels are targets. Hardware encoders are preferred, with a labeled software AVC fallback bounded to 720p30.
- Preview and recording are separate camera outputs. The app never supplies screen pixels to the recorder. The video target rotation stays fixed for a take. Focus and zoom depend on camera support. Audio uses CameraX timestamp handling and an AAC track when enabled.
- Live capacity, estimated bytes per minute, countdown, elapsed time, lifecycle stop and storage and thermal guards are integrated. Pending MediaStore writes are inspected before publication. The session can retry a failed publish and warns about missing samples, changed formats and low measured frame rate.
- The other five future destinations remain unavailable. Camera and Teleprompter has no recording or script integration in this phase.

## Executed checks

```powershell
.\gradlew.bat :app:assembleDebug :domain:test :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:lintDebug --continue --max-workers=2
.\gradlew.bat :app:assembleRelease :app:bundleRelease --max-workers=2
```

- Debug and instrumentation APK assembly, optimized unsigned release APK and AAB packaging, R8 and release vital lint passed. Only the debug app was installed and run. No production signing or distribution occurred.
- 13 domain and 5 app JVM tests passed. Cases include invalid camera and encoder pairings, fixed versus variable rate, performance preference, storage, interrupted preparation, duplicate events, retry and earlier foundation behavior.
- Debug lint reported no issues. The [debug APK](../app/build/outputs/apk/debug/app-debug.apk) verified with one v2 signer and SHA-256 `EC5757181C8F3A75336A5F1C75EB8DE246EB379CBDE6F26BC90309918FE02532`. The packaged version is 3, minimum SDK 29, target 37. The manifest contains camera, microphone and the private AndroidX receiver permission. An inherited Media3 network-state permission was removed and covered by a test.
- The API 37 emulator passed 16 regular instrumentation cases, including both pending movie cases. An initial test attempted cleanup after the empty row had already been removed. Correcting the double deletion resolved the test failure. The separate [opt-in recording test](TESTING.md#opt-in-recording-test) passed on the same AVD using the final debug build. It verified published video and AAC samples and decoded a frame.
- Test environment used a read-only Medium Phone AVD, 720 × 1280 at 280 dpi, two virtual cores, software graphics and synthetic front and rear cameras. Host audio was disabled. Android System UI showed a startup timeout before camera testing. The emulator was shut down afterward.

## Recorded evidence

MP4 sample tables supplied the video counts and track durations below. All four were 1280 × 720 H.264 on the emulator’s software path. MediaStore reported each as published. The first three were development runs. The fourth used the final debug APK.

| Camera and orientation | Target fps | Video frames | Video seconds | Average fps | AAC seconds | Rotation |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Rear portrait, silent | 30 | 34 | 2.471 | 13.76 | None | 90° |
| Front landscape | 30 | 133 | 6.996 | 19.01 | 7.036 | 0° |
| Rear portrait, five-second countdown | 15 | 114 | 7.617 | 14.97 | 7.523 | 90° |
| Rear portrait, automated | 30 | 149 | 5.142 | 28.98 | 5.108 | 90° |

The first two trials missed their target. This motivated the measured-rate warning and exclusion from subsequent automatic selections for the current screen when sufficient metadata exists. The policy has JVM coverage. A five-second countdown was canceled without adding a movie. Diagnostics listed the virtual lenses and software encoders. The zoom readout changed from 1× to 3.9×. A tap reported a focus failure on the virtual rear camera.

## Pending physical acceptance

No physical device was attached. The runs do not verify acoustic synchronization, real autofocus, hardware acceleration, 1080p, 1440p, 4K, HEVC, high frame rates or endurance. Read the [manual checklist](TESTING.md#phase-01-physical-camera-checklist), [device matrix](DEVICE_TEST_MATRIX.md) and [known limitations](KNOWN_LIMITATIONS.md). Phase 02 was not started.
