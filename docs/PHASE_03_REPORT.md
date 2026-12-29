# Phase 03 · Basic teleprompter

CueLens 0.3.0 (6) keeps the existing API 29 minimum, target 37 and compile 37.2. The build reuses the locked Kotlin, Compose, CameraX, Room, DataStore and AndroidX dependencies. No new runtime permissions or services were added.

## Delivered

- **Scripts** supports local authoring, explicit paste, selection, autosave and confirmed deletion. Title and body use the existing protected Room fields. Changing a script body resets its position. Each saved revision has its own fractional word checkpoint.
- **Standalone Teleprompter** offers an immersive reader, adjustable guide and highlight, independent text mirrors, manual scrolling, playback controls, reading time and progress. The WPM menu includes 30–360 WPM, 16–80 sp, three typefaces, colors, opacity, line spacing, reading width, margins, brightness, optional volume control, countdown and three shared preset slots. The default speed is 120 WPM.
- **Camera and Teleprompter** adds a movable, resizable panel over the existing viewfinder. Play rehearses. Record uses one countdown and starts prompting on the recording transition. Stopping pauses the script. Reading controls and script completion never stop a take. The preview, recording surfaces and export code keep their Phase 02 separation.
- The clock uses display timestamps. Text layout runs on a worker and redraws in a clipped layer. Long drafts are segmented off the main thread. The reader restores window brightness and screen wake behavior on exit. A paired keyboard or Bluetooth remote can control the foreground reader through compatible Android key events.

## Verification

The debug APK, instrumentation APK, optimized release APK and release bundle built offline. Release packaging used no distribution credentials. Debug lint reported no issues. All 37 JVM tests passed, including frame-rate independence, progress, pause and resume, countdown, stage synchronization, word boundaries, wrapping, inverse line positioning and overlay bounds.

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :domain:test :app:testDebugUnitTest :app:lintDebug --offline --max-workers=2
.\gradlew.bat :app:assembleRelease :app:bundleRelease --offline --max-workers=2
```

The debug APK passed signature verification with v2. SHA-256 was `700F03CE5DE77A0FDD05A3A9ECDA014041163E37F432D76DF05E641C39F55DD4`. See [build and install](../README.md#build-and-run-on-windows), [manual and automated checks](TESTING.md#phase-03-teleprompter) and [physical acceptance](DEVICE_TEST_MATRIX.md).

## Synthetic recording evidence

All 20 regular instrumentation tests passed on the Android API 37 emulator. This included creating and saving a script, manual scrolling, key handlers, a preset round trip, checking persisted progress and revision invalidation, pausing, recreating the activity and deleting the test script. The standalone scenario also passed in a 1600 × 1200 window at 280 dpi. Only the API 37 system image was installed for this phase.

Three separate opt-in capture tests passed on the same emulator with synthetic cameras and host microphone input disabled. Each used 720p AVC and AAC with a 30 fps target. All three rotated the display mid-take. The combined tests also moved and resized the prompt, checked advancement across rotation and checked pause on stop. Each run decoded frames at 25%, 50% and 75%, checked the expected ratio and absence of a magenta UI marker, compared the exported copy by SHA-256 and exercised pending-file recovery. Visual inspection of earlier combined midpoint frames showed only the synthetic camera pattern.

| Final take | Display size | Video frames | Video seconds | AAC seconds | Mean fps | Longest sample interval |
| --- | --- | --- | --- | --- | --- | --- |
| Combined rear portrait | 720 × 1280 | 156 | 5.440 | 5.410 | 28.68 | 42.00 ms |
| Combined front landscape | 1280 × 720 | 165 | 5.719 | 5.712 | 28.85 | 44.80 ms |
| Professional rear portrait | 720 × 1280 | 238 | 8.275 | 8.243 | 28.76 | 42.06 ms |

These figures come from MP4 sample counts, media timescales, track durations and time-to-sample entries. They do not measure acoustic sync. An earlier combined rear run had a 166 ms video interval and only 3.344 seconds of AAC for 5.880 seconds of video. The final comparison followed changes to isolate canvas drawing and coalesce relayout. Short emulator runs cannot establish causality or rule out dropped frames on hardware.

## Scope

Physical sign-off remains open for hardware capture, audio synchronization, sustained frame delivery, lens placement, real remote buttons and tablet or foldable behavior. See [known limitations](KNOWN_LIMITATIONS.md). Speech recognition, voice following and subsequent phases were excluded.
