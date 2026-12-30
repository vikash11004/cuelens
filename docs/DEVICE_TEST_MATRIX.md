# Device test matrix

## Video export · 0.6.3

Run [the video library checks](VIDEO_EXPORT.md#manual-checks) on both lenses with portrait and landscape sources, AVC and HEVC where supported, audio on and off, and front-facing text. Repeat on API 29, API 30+ and two vendors. Verify decoded edges and gallery playback separately. Physical-device results remain pending.

## vena presentation · 0.6.2

Reviewed API 37 emulator home screenshots at 400 × 870, 870 × 400, 800 × 1200 and 1200 × 800 dp. The two larger windows use display overrides on the same virtual device. See the [interface report](VENA_UI.md#verification).

Check a narrow portrait phone, a short landscape phone, a tablet in each orientation and a separating fold. Repeat with light and dark appearance, larger fonts, Spanish and Hindi. Check controls after opening the keyboard and after rotation. Use [the walkthrough](VENA_UI.md#manual-checks). Physical results are pending.

## Follow-up through Phase 06 · 0.6.1

Physical verification is pending for all cases. Run [the follow-up checks](TESTING.md#follow-up-through-phase-06) on API 29–30, API 31–34 with and without S extension 13, and API 35+. Include a small split-screen pane, a foldable, an offline hotspot, interrupted exports and a provider with limited space. Record actual results independently for each OS and device.

## Phase 06 · 0.6.0

Use the [two-phone walkthrough](TESTING.md#phase-06-dual-device-recording) and reverse roles on each network. All physical cells are pending. Test every portrait and landscape combination.

| Scenario | API 37 emulators | Two phones on private Wi-Fi | Offline hotspot owned by A and then B |
| --- | --- | --- | --- |
| Separate authorization and control grant, matching script and remote style | Passed | Pending | Pending |
| Validated 720p selection, countdown, pause, resume and stop | Passed | Pending | Pending |
| Reader link drops and reconnects during take | Passed with reader transport suspension | Pending | Pending |
| Retake, two published files, end both sessions | Passed | Pending | Pending |
| Portrait camera with portrait reader or landscape reader | Passed in separate runs | Pending | Pending |
| Landscape camera display with portrait reader | Passed with rotated emulator display | Pending | Pending |
| Mid-take camera rotation after reader loss | Passed with second local identity | Pending | Pending |
| Both devices landscape, front and rear, 4K where available | Pending | Pending | Pending |
| Real Wi-Fi loss, different DHCP address, thermal, low battery and storage, A/V sync | Pending | Pending | Pending |

Record elapsed clock differences during countdown, pause and rejoin, time from press to confirmed camera status, frame timestamps and file counts. Preserve all completed takes for comparison. Keep credentials, script text and personal media out of logs.

## Phase 05 · 0.5.0

Follow [two-device testing](TESTING.md#phase-05-two-device-pairing). Repeat each case in both role directions. Physical validation is pending.

| Case | Two API 37 emulators | Physical API 29–36 + API 37 | Physical phones or tablets from different vendors |
| --- | --- | --- | --- |
| Private Wi-Fi, discovery, approval, send both ways, reconnect | Passed both role directions on virtual Wi-Fi | Pending | Pending |
| Camera hosts hotspot without WAN | Unverified | Pending | Pending |
| Reader hosts hotspot without WAN | Unverified | Pending | Pending |
| QR optics, manual entry and wrong identity | Matrix round trip and scanner acquisition tested separately | Pending | Pending |
| Interrupted take, rotation and clean video | Single emulator capture with separate reader identity passed | Pending | Pending |
| Multicast blocked, DHCP change, roaming, client isolation | Unverified | Pending | Pending |
| Expiry, replay, denial and revocation | Policy, TLS and local trust tests passed | Pending | Pending |

Record OS versions, hotspot owner, network policy, whether WAN was disconnected, discovery time, round-trip latency, time to reconnect, local recording continuity and any duplicate scripts or takes. Exclude credentials and identifying content from the report.

## Phase 04 · 0.4.0

Use the [script checklist](TESTING.md#phase-04-local-scripts). Record the OS, device, document provider, actual file type and outcome. Each physical cell is pending.

| Case | API 29–34 | API 35+ | Tablet or foldable |
| --- | --- | --- | --- |
| Upgrade v1 and v2, edit offline, cold resume, trash and restore | Pending | Pending | Pending |
| TXT and DOCX, clipboard, incoming shares, output cancellation and round trip | Pending | Pending | Pending |
| PDF text and image-only pages | Verify older-device guidance | Verify text and scan notice | Check OS behavior |
| Search, organize, duplicate, chapter jump and both direct launches | Pending | Pending | Pending |
| Portrait, landscape, keyboard, large type, TalkBack and recording associations | Pending | Pending | Pending |

## Phase 03 · 0.3.0

Follow the [reader procedure](TESTING.md#phase-03-teleprompter). These columns track physical acceptance separately from [emulator evidence](PHASE_03_REPORT.md). Repeat phone cases on API 29 and a recent Android release.

| Mode | Orientations and conditions | Phone | Tablet or foldable |
| --- | --- | --- | --- |
| Standalone | Portrait, landscape, split window, system bars hidden, large system type, rotate while reading | Pending | Pending |
| Rear combined | Portrait and landscape, rotate mid-take, guide at each edge, move and resize while reading | Pending | Pending |
| Front combined | Portrait and landscape, preview mirror on and off, both text axes, lens-side placement | Pending | Pending |
| Input and persistence | Local paste, lifecycle, cold resume, brightness and wake restoration, volume keys, Bluetooth keyboard and clicker | Pending | Pending |
| Sustained capture | Match Professional Camera and combined takes for each checked configuration. Compare frame timestamps, audio offset, thermal state and export | Pending | Pending |

Record model, OS, posture, Android key codes delivered, font scale, lens, codec, resolution, WPM, duration, frame counts and longest frame gap. Check multiple decoded frames during motion for any script, controls or guides. Test short and long scripts against dark and bright scenes. Report unsupported device controls separately.

API 37 emulator checks passed for standalone at 720 × 1280 and 1600 × 1200, combined rear portrait and front landscape with mid-take rotation, and a Professional Camera rear portrait comparison. The large window used a phone emulator with a display override. No Bluetooth hardware was connected.

## Phase 02 · 0.2.0

Use the [Phase 02 procedure](TESTING.md#phase-02-orientation-and-export) and [evidence report](PHASE_02_REPORT.md). Each physical cell below is a separate acceptance run. No physical device was available.

| Lens | Start | Expected playback for HD and above | Physical phone | Landscape-natural tablet or foldable | API 37 synthetic capture |
| --- | --- | --- | --- | --- | --- |
| Rear | Upright portrait | 9:16, readable chart | Pending | Pending | 720 × 1280, 90°, passed |
| Rear | Landscape | 16:9, level chart | Pending | Pending | 1280 × 720, 0°, passed |
| Front | Upright portrait | 9:16, readable with either preview setting | Pending | Pending | 720 × 1280, 270°, passed |
| Front | Landscape | 16:9, readable with either preview setting | Pending | Pending | 1280 × 720, 0°, passed |

For each physical cell include the reverse orientation, auto-rotate on and off, mid-take rotation, countdown, focus, zoom and both preview mirror settings where applicable. Compare corner markers, circle shape, text direction, UI exclusion, MP4 rotation, coded and displayed sizes, SHA-256 equality, gallery playback, second-player playback and Android sharing. Check SD at its actual ratio. Exercise each available AVC and HEVC profile from 720p through 4K. Record model, Android build, posture, lens, selected mode and measured result. Mark unavailable configurations separately from failures.

The API 37 column covers output geometry, mid-take display rotation, preview bounds and original-copy equality. The emulated Google Photos playback failure also affected an independent control MP4. Sensor calibration, text direction, optical framing and playback on real hardware remain open.

Both API 29 and API 37 passed 19 regular instrumentation tests. Android 10 AOSP Gallery played each of the four API 37 files with correct orientation despite a null MediaStore orientation column. The minimum-SDK capture and gallery-copy test passed after the emulator registered both cameras. Some frames dropped during emulated playback.

The four additional API 29 rotation runs passed the ratio, lock, preview bounds, marker and copy checks. The front landscape MP4 used a 180° matrix matching CameraX. Its synthetic scene appeared inverted relative to the rear scene. Confirm upright text on physical cameras.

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
