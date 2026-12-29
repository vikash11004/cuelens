# Phase 02 · Orientation and original-quality export

CueLens 0.2.0, version code 5. API 29 minimum, target 37, compile 37.2. The existing CameraX 1.7.0, Camera2 backend, Kotlin and Compose stack is unchanged. No new runtime dependencies or permissions. Work stops at Phase 02.

## Using this build

In Professional Camera, turn the phone before pressing Record. The quality row shows the output ratio. HD and above use 9:16 or 16:9. SD keeps its native ratio. The front preview has a mirror switch in Recording options. The saved view is always unmirrored. Orientation locks at Record, including countdown, and resets after finalization. Keep the camera level during a take.

Tap Stop once to publish the original to Movies/CueLens. **Last take · Export** shows presentation and encoded dimensions, rotation, duration, frame rate, size, video MIME and audio presence. Play opens an Android player. Share invokes the system chooser with temporary read access. **Save gallery copy** creates a second identical MP4 under Movies/CueLens/Exports with progress, cancellation and retry. The latest take is available within the camera screen. Existing gallery originals persist after leaving.

## Build and automated verification

- Built the debug application and instrumentation APK, unsigned optimized release APK and release bundle. Debug lint reported no issues. Release vital lint passed.
- Verified the [debug APK](../app/build/outputs/apk/debug/app-debug.apk) signature v2 and inspected version, SDK levels and permissions. SHA-256 `051B6F7995D95CFAB5E8BB4ED56DB8E7727E1C36042DECDC99A97FD34824AC42`.
- 29 JVM tests passed, including six new tests for rotation, lock priority, ratios, center cropping, invalid dimensions and MP4 transforms.
- API 29 passed 19 regular instrumentation tests and an opt-in automatic-quality recording with a 1280 × 720 AVC track, AAC and a matching export hash. The test now explicitly waits for the Home destination after a cold startup race. The first Android 10 boot also timed out registering virtual cameras. CameraX reported no cameras and CueLens showed a retry message. After reboot the OS listed both cameras and the capture test passed.
- API 37 passed 19 regular instrumentation tests including cancellation cleanup and read-only share intents. The four final opt-in camera runs below also passed. Each rotated the display while recording and checked the preview aspect after rotation. The test checked recorded AAC and video samples, decoded frames, used the gallery-copy action, compared SHA-256 and exercised pending recovery. A first pass revealed a potential delay in preview sizing. The final build reads display rotation on configuration changes as well as display events.

## API 29 rotation checks

The four additional synthetic rotation runs also passed on Android 10. Both portrait tracks used 90°. Rear landscape used 0° and front landscape used 180°. All matched the CameraX target and the requested presentation ratio. The AOSP front landscape test pattern appeared inverted relative to the rear pattern. Injected accelerometer readings and virtual camera artwork cannot establish the real-world upright direction. Repeat with a physical text chart before sign-off. The API 29 rotation runs averaged 21.90–25.75 fps and contained 592 frames. Independent decoding and marker and edge checks found no embedded UI marker or solid black edge.

## Final API 37 recording measurements

Emulated front and rear cameras, software AVC at 1280 × 720, target 30 fps, AAC with host audio disabled. Every row retained the original dimensions. Measured media durations include emulator scheduling delays.

| Camera and pose | MP4 rotation | Playback | Frames | Average fps | Video seconds | Audio seconds |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| Rear portrait | 90° | 720 × 1280 | 198 | 28.58 | 6.927 | 6.920 |
| Rear landscape | 0° | 1280 × 720 | 200 | 28.30 | 7.068 | 6.943 |
| Front portrait | 270° | 720 × 1280 | 242 | 28.39 | 8.523 | 8.499 |
| Front landscape | 0° | 1280 × 720 | 271 | 28.38 | 9.550 | 9.520 |

The marker was visible on the test UI. Three sampled frames per take were checked on Android. FFmpeg independently decoded all 911 final frames and the audio tracks with the source time base. A 96 × 96 scan of every decoded frame found no magenta marker pixels or solid black edges. Visual review found no timer, zoom control, system bars or other interface elements in the sampled footage. This is evidence for the synthetic scenes. The teleprompter is a later phase.

All four originals also played with correct framing in the Android 10 AOSP Gallery player. The gallery was observed during playback and reported frame progression. Some emulator playback frames dropped. The MediaStore orientation column was null on API 29. Android 17 Google Photos displayed oriented thumbnails but failed playback with codec buffer errors, including on a separately generated H.264/AAC control MP4. This remains an open compatibility check. No workaround modified the originals.

## Remaining checks

The rear landscape track durations differed by 125 ms. Earlier loaded emulator runs had larger discrepancies and lower frame rates. Track durations do not establish lip sync. No physical capture, real microphone, hardware HEVC, 4K, manufacturer-specific gallery, external share receiver or physical foldable qualification was performed. See the [test matrix](DEVICE_TEST_MATRIX.md), [manual procedure](TESTING.md#phase-02-orientation-and-export), [build and install instructions](../README.md), [decisions](DECISIONS.md) and [limitations](KNOWN_LIMITATIONS.md).
