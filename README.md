# vena for Android

Version 0.6.3 opens **Media Library** for recordings and exports. Choose a clip to play, rename, share, retake, export or delete it. Use **Original** for an unchanged copy. Choose 9:16 or 16:9 for a filled portrait or landscape frame, and zoom in if the source itself contains borders. See [framing and export](docs/VIDEO_EXPORT.md).

Version 0.6.2 introduces the [vena interface](docs/VENA_UI.md). Tap **Open studio** to record with a script, **Pro Camera** to film independently, or **Teleprompter** to read full screen. Start in **Scripts** to write or import a document. **Device Pairing** connects two devices. The sliders at the top open Settings. Earlier releases used the name CueLens.

Version 0.6.1 improves last-take recovery, interrupted exports, reader positioning, document import and queued script transfers. See the [Phase 06 follow-up](docs/PHASE_06_HARDENING.md) and [remaining limitations](docs/KNOWN_LIMITATIONS.md).

Version 0.6.0 adds [dual-device recording](docs/PHASE_06_REPORT.md). Pair two phones, choose or transfer a script, then open the camera on A and the teleprompter on B. On A choose **Allow control** and verify the reader identity. On B tap the camera status to see battery, storage, thermal status, countdown and available quality options. Record, pause, resume and stop from B. Wait for the save result before choosing **Retake**. **Disconnect** leaves an active recording running on A. See [the complete two-phone walkthrough](docs/TESTING.md#phase-06-dual-device-recording).

Version 0.5.0 adds [offline dual-device pairing](docs/PHASE_05_REPORT.md). Install the same APK on both devices. Join one private Wi-Fi network or hotspot, open **Device Pairing** on both and choose complementary roles. Scan the camera QR from the reader or enter the details manually. Compare the identities and approve on the camera. Send the selected script and settings, then choose **Save copy and apply settings** on the other device. See [two-device testing](docs/TESTING.md#phase-05-two-device-pairing) and the [versioned protocol](docs/STUDIO_PROTOCOL.md). Recording remains local. No internet service or account is needed.

Version 0.4.0 adds the [local script library](docs/PHASE_04_REPORT.md). Open **Scripts** to edit the last selection. Use **Script library** to search, filter, restore or launch a script directly. **Tools** contains organization, chapter, duplication, import and TXT export actions. The editor saves automatically. See the [manual checks](docs/TESTING.md#phase-04-local-scripts) for supported formats and the [limitations](docs/KNOWN_LIMITATIONS.md) before importing documents.

Version 0.3.0 adds the [Phase 03 teleprompter](docs/PHASE_03_REPORT.md). Open **Scripts**, type or paste text and choose **Read full screen** or **Record with script**. Both studio modes reopen the selected script at its saved position. Tap the WPM button to set speed, text, guide, mirrors, brightness, countdown, volume controls and twelve presets. Drag the text to pause and scroll. The round arrow returns to the start.

In Camera and Teleprompter, use the top-left handle to move the script close to the lens and the lower-right handle to resize it. Play rehearses. Record starts scrolling when recording starts. Pause and restart affect only the script. Stop finalizes video. See the [testing guide](docs/TESTING.md#phase-03-teleprompter) before using it for a take.

Version 0.2.0 includes [Phase 02 orientation and original-quality export](docs/PHASE_02_REPORT.md). Turn the device before recording and check the displayed aspect ratio. Tap Stop once to save to the gallery. Use **Last take · Export** to inspect, play, share or save an additional byte-for-byte copy. Open Professional Camera to retry unfinished clips. If a video cannot be decoded, you can save the raw bytes locally for possible repair.

Phase 01 adds offline video capture under **Professional Camera**. Allow camera access there, use the quality row to choose a checked recording mode and countdown, then choose microphone or silent video. The red button starts a take and the square stops it. Wait for the save result before leaving. Published MP4 files are in **Movies/CueLens**. Open the information icon to inspect both cameras and encoders.

Settings retains appearance, local storage, script count, permission status and the optional file access check. Media Library remains unavailable. See the [Phase 01 report](docs/PHASE_01_REPORT.md) for test results and [physical checks](docs/TESTING.md#phase-01-physical-camera-checklist) before relying on a device.

## Build and run on Windows

Install Android Studio with its bundled runtime. In SDK Manager install Android SDK Platform 37.2, Build Tools 36.0.0 and Platform Tools. The initial build needs access to the Gradle and Maven repositories. Run in PowerShell from the project root with the default Studio and SDK paths.

```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$HOME\AppData\Local\Android\Sdk"
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:Path"
.\gradlew.bat :app:assembleDebug
```

The APK is at [app/build/outputs/apk/debug/app-debug.apk](app/build/outputs/apk/debug/app-debug.apk). Android Studio can also open the root folder directly. Use the checked-in Gradle wrapper.

Start one API 29+ emulator in Device Manager, or enable USB debugging on a test device, connect it and approve the computer on the device. Confirm the intended serial is listed as `device`.

```powershell
adb devices -l
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -W -n app.cuelens/.MainActivity
```

With multiple devices, insert `-s SERIAL` after `adb` in both commands. A different signing key can prevent updates. Preserve any data and use a matching key or a separate emulator. The debug build is for development only.

## Project guide

- [Permanent instructions](AGENTS.md) and [product specification](docs/prd.md.md)
- [Architecture](docs/ARCHITECTURE.md) and [decisions](docs/DECISIONS.md)
- [Testing commands and manual checks](docs/TESTING.md) and [device matrix](docs/DEVICE_TEST_MATRIX.md)
- [Status](docs/IMPLEMENTATION_STATUS.md), [limitations](docs/KNOWN_LIMITATIONS.md) and [original report](docs/PHASE_00_REPORT.md) and [Phase 00 follow-up](docs/PHASE_00_HARDENING.md)

Keep the wrapper, version catalog and exported Room schemas in source control. Local SDK paths, build outputs, logs and signing material are ignored.
