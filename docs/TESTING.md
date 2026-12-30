# Testing

Use [the video export checks](VIDEO_EXPORT.md#manual-checks) for 0.6.3. The Android test APK includes short synthetic green-frame clips with deliberate black borders and silent AAC. Only the rotated fixture has a 90° display matrix.

For version 0.6.2 see [vena visual and navigation checks](VENA_UI.md#manual-checks). Earlier instructions use CueLens for vena, Professional Camera for Pro Camera and Camera and Teleprompter for the combined studio.

Follow the [Windows setup and installation instructions](../README.md) first. Use a disposable emulator for connected tests. The runner installs and removes test packages and can remove application data. The Phase 01 follow-up uses dedicated API 29 and 37 virtual devices. Start with capture permissions ungranted for the rationale test. The connected runner installs its own test build. Do not use a personal device containing irreplaceable app data.

## Automated checks

From the repository root in PowerShell, with the environment from the README, run the following.

```powershell
.\gradlew.bat clean :app:assembleDebug :domain:test :app:testDebugUnitTest :app:lintDebug
adb devices -l
.\gradlew.bat :app:connectedDebugAndroidTest
```

Use one connected test device. For a clean repeat once dependencies are cached, append `--offline --no-build-cache --max-workers=3`. On macOS or Linux set the corresponding SDK and JDK paths and use `sh ./gradlew` in place of the batch wrapper.

| Suite | Evidence |
| --- | --- |
| Domain | Appearance decoding, permission decisions, tuple validation, performance ranking, measured frame rates, storage, stop races and retry |
| App JVM | Failed write and retry, independent database and storage recovery, cancellation, launch isolation and a stalled theme load |
| Android instrumentation | Room upsert and protected v1 migration, corrupt preferences, raw URI rejection, staging failures and cleanup, pending movie cleanup, manifest policy, permission rationale, navigation and Back, accessibility semantics, DataStore and recreation, single and multiple hinges, reader controls and resume |

Find local JVM results under `domain/build/reports/tests/test/` and `app/build/reports/tests/testDebugUnitTest/`. Android reports are under `app/build/reports/androidTests/connected/`. Lint writes `app/build/reports/lint-results-debug.html` and its text counterpart.

## Verify the packaged artifact

```powershell
$tools = "$env:ANDROID_HOME\build-tools\36.0.0"
$apk = ".\app\build\outputs\apk\debug\app-debug.apk"
& "$tools\apksigner.bat" verify --verbose $apk
& "$tools\aapt.exe" dump badging $apk
Get-FileHash $apk -Algorithm SHA256
```

Expect package `app.cuelens`, launcher `app.cuelens.MainActivity`, minimum 29 and target 37. An app-specific AndroidX receiver permission may appear. Expect CAMERA, RECORD_AUDIO, INTERNET for sockets, ACCESS_NETWORK_STATE, CHANGE_WIFI_MULTICAST_STATE and ACCESS_LOCAL_NETWORK. Camera and microphone hardware remain optional. No broad storage grant is needed.

## Manual checklist

1. Install the APK with the README commands. Launch offline. Confirm the app opens to Home without a sign-in, permission prompt or camera indicator.
2. Media Library should say **Unavailable**. Open it, verify the explanation and test both Back controls. Device Pairing should offer two roles. The three reader routes should open the editor when there is no script.
3. Open the sliders icon labeled **Settings**. Check for the script count, available storage and **Not allowed** beside Camera and Microphone on a fresh install. A fresh database has zero scripts. Free space depends on the device.
4. Select Dark, leave the screen and relaunch using the commands below. Confirm Dark remains selected. Repeat with Light. Choose Use device theme and change Android’s theme.
5. Rotate on Home and Settings. Verify all controls remain reachable by scrolling, with no cutout overlap. Resize in split-screen. On a foldable, exercise book and tabletop postures, then unfold. Check hinge clearance and preservation of the current destination.
6. Choose a local TXT file in File access check. Confirm the original remains unchanged and the check reports temporary copy removal. Cancel the picker, then try an oversized file and verify that a valid file still works.
7. Repeat with large text and TalkBack. Verify labels, heading order, selected radio state and Back. Confirm no color-only availability indicator.
8. On a dedicated test device, put the app in the background and return. Capacity should refresh. Check the [device matrix](DEVICE_TEST_MATRIX.md) before reporting hardware coverage.

```powershell
adb shell am force-stop app.cuelens
adb shell am start -W -n app.cuelens/.MainActivity
```

## Repeatable launch and release checks

With a disposable emulator or dedicated test phone, install the APK and run `.\tools\Measure-Startup.ps1 -Serial SERIAL -Samples 5`. Each sample force-stops the test package and records Android’s initial display time. This is a process-cold measurement with a potentially warm filesystem. It does not measure readiness to record. Keep all samples, failures, hardware, system image and power conditions in the report.

For a clean signing environment, leave all four CUELENS variables unset and run the following.

```powershell
.\gradlew.bat :app:assembleRelease :app:bundleRelease --max-workers=2
```

This builds an unsigned optimized APK and app bundle. For an authorized distribution build only, provide `CUELENS_KEYSTORE` (absolute path outside the checkout), `CUELENS_KEY_ALIAS`, `CUELENS_STORE_PASSWORD` and `CUELENS_KEY_PASSWORD` via the signing environment and run the same tasks. Do not commit signing files or secrets. Confirm the release certificate and ownership before any distribution.

## Opt-in recording test

The regular suite leaves capture off. The separate test below **records a real video with audio and keeps it**. Use only a dedicated test device with consent, a nonprivate scene and one connected ADB target. Grant camera and microphone in the app first. The API 37 emulator run used emulated cameras, disabled host audio and ADB test grants. The test requires a working microphone path, starts the recommended mode, waits for recording, stops it, checks video and AAC samples, and decodes a frame from the new file. It copies that take to a temporary pending row, verifies that active work is skipped, simulates losing the in-process claim and checks that recovery publishes the copy exactly once. The test removes the copy.

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb install -r -t .\app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
adb shell am instrument -w -e notClass app.cuelens.CaptureSmokeTest app.cuelens.test/androidx.test.runner.AndroidJUnitRunner
# Grant access from Professional Camera and return Home before this opt-in command.
adb shell am instrument -w -e class app.cuelens.CaptureSmokeTest -e allowTestRecording yes app.cuelens.test/androidx.test.runner.AndroidJUnitRunner
```

## Phase 01 physical camera checklist

Use a dedicated API 29+ phone with space for the test, a nonprivate test scene and a subject who consents to the test. Do not erase the app or existing footage to repeat a test. Log device model, Android build, lens, orientation, mode, target and actual frame rates, codec, bytes, timing, thermal state and failures. Never log identifiers or personal content.

1. Open Professional Camera. Deny camera access once, try again, and test the settings link after Android blocks prompts. Grant access and check the preview. Deny microphone access, choose silent video and confirm there is no audio track. Enable the microphone from the camera screen, grant it, and confirm the mic indicator appears during recording. Check Settings after both grant and revocation.
2. Open the information icon. Compare front and rear camera sizes, exposure ranges, encoder names, hardware labels and checked combinations. Verify missing modes cannot be selected. Switch cameras before each series. On fixed-focus or single-lens hardware check that the unavailable controls stay inactive. On supported hardware tap near and far targets, drag zoom to both ends and check framing and focus during playback.
3. Tap the quality row. Select highest sustainable quality, then each offered 720p, 1080p, 1440p and 4K option, both AVC and HEVC, and each offered rate, including variable ranges. Record a moving subject for at least 30 seconds per combination. Compare target with file metadata and measured rate. Verify no silent downgrade. Repeat one take for 10 minutes and the recommended mode for 60 minutes where safe. Stop on a thermal warning. Keep actual failures and unsupported modes in separate columns.
4. Test 0, 3, 5 and 10 second countdowns. Cancel once using Back and once using the square. Confirm no empty gallery item. Start again and verify elapsed time begins with recording. Stop promptly, double tap Stop, then start a new take only after finalization. Repeat in portrait, both landscape directions and with rotation during a take. The capture orientation should follow the physical device at the shutter press, falling back to the starting display without a usable sensor. Repeat with auto-rotate locked. Check that taps outside the fitted preview do not move focus. Verify all corners, front-camera text direction, aspect ratio and playback in two players. No zoom slider, timer, focus ring, system bar or other UI should be visible.
5. With sound enabled, record a visible clap with a sharp sound near the microphone at the start and end of a long take. Inspect the first frame of hand contact against the waveform onset in an editor. Log signed offsets in milliseconds and drift. Target absolute error is at most 50 ms at both ends. Similar track durations alone cannot establish sync. Verify intelligibility, dropouts and interruption behavior when the microphone privacy switch changes.
6. Verify the estimate against elapsed time and resulting bytes. On a spare volume or isolated test device check the low-storage warning, automatic stop and subsequent retry after space is restored. Check interruption by Home, lock screen, another camera client and a normal phone call. Confirm the camera indicator clears and playable files appear once under Movies/CueLens. Test returning, switching lens and starting another take. Do not deliberately overheat a phone.
7. Optional desktop verification with FFmpeg tools on a copy of each test clip follows. Check for one H.264 or HEVC stream and AAC only when selected. Review the rotation tag or display matrix, nominal and average rate and all decode errors.

```powershell
ffprobe -v error -show_streams -show_format -of json .\take.mp4
ffmpeg -v error -i .\take.mp4 -f null -
```

## Phase 01 recovery and guard checks

1. On a disposable device, interrupt a test recording with Home, return and check the result. For a separate process-loss test use `adb shell am force-stop app.cuelens` during a nonprivate take. Reopen Professional Camera. Verify an empty pending item disappears, a finalized playable item is published once, or damaged data stays pending with an explanation. Never expect an interrupted MP4 to be repairable.
2. For damaged output choose **Save raw copy in Downloads** and check the copy under Download/CueLens. Verify the original remains pending. Ensure another app’s media, already published clips and active writes stay untouched.
3. Compare measured fps in diagnostics with an external inspection. After a slow result, reopen the camera, verify automatic selection excludes that combination, then manually retest it. A successful measurement should restore eligibility. Try each available SD fallback as well.
4. Test Android microphone mute and a quiet scene separately. Confirm the mute warning before capture and a silence warning after three seconds without a signal. Verify that a returning signal clears the live silence indicator. Confirm an audio interruption never discards a playable video.
5. On an emulator only, use `adb shell dumpsys battery unplug` and `adb shell dumpsys battery set level 9` for the warning. Change the level to 2 during a test take and check finalization. Always restore with `adb shell dumpsys battery reset`. Repeat on a charged device to confirm recovery.

## Phase 02 orientation and export

Use the [physical device matrix](DEVICE_TEST_MATRIX.md) and the build and install steps in the README. Test only nonprivate scenes and use an offline player. Keep original files intact.

1. Set a camera on a support facing a level, asymmetrical chart with text, a circle and distinct corner markers. Open Professional Camera. Select each available HD or higher profile in turn. Rotate upright, upside down, left and right. Check the ratio label, focus near both edges and zoom. Test auto-rotate enabled and locked. The viewfinder should show the video boundaries, even on a tall phone, tablet or fold. No focus response is expected in the margins.
2. With the front lens, open Recording options and toggle **Mirror front preview**. Confirm the preview and focus target flip together. Record both ways. The saved chart should remain readable in both takes. Repeat with the rear lens. Compare the four edges at the same zoom and position. Investigate any crop warning.
3. Record at least 15 seconds per cell. Rotate halfway through a take, during countdown and immediately before the next take. The interface should adapt, Stop should remain accessible, and the entire file should keep the shutter orientation. Physical rotation changes the scene within that fixed frame. Replay from start to finish. Check for clipped edges, distortion, inserted bars, focus or zoom UI, timer, status and navigation bars. Repeat with silent video and with AAC.
4. Tap Stop once. Confirm the saving indicator and a single gallery entry in Movies/CueLens. Open **Last take · Export** and compare presentation and coded sizes, rotation, duration, codec, audio, measured fps and file size against inspection on a computer. Open **Play**, the device gallery and a second independent player. Check both the original and copy. Confirm **Share** opens Android’s chooser. Cancel without sending, or use a locally controlled test receiver and verify read access only.
5. Tap **Save gallery copy** once. Verify progress for a large take. Confirm one separate MP4 in Movies/CueLens/Exports. Copy the files to a test folder and run `Get-FileHash -Algorithm SHA256 .\original.mp4, .\copy.mp4`. Hashes must match. On another large take, cancel before completion. Check no partial gallery item appears and retry. On an isolated volume with insufficient free space confirm the error and preserve the original.
6. With a recent FFmpeg build, run `ffmpeg -v error -xerror -i .\original.mp4 -map 0 -fps_mode:v passthrough -enc_time_base:v demux -f null -`. This preserves variable-rate timestamp precision for the decode check. Inspect the display matrix with ffprobe as above. A 1280 × 720 track with 90° or 270° rotation presents as 720 × 1280. A player may put margins around a mismatched screen.

### Synthetic recording regression

Use a disposable API 37 portrait-natural emulator with both cameras emulated, host audio disabled, a checked 720p AVC mode and the APKs from the opt-in section installed. Run only on that emulator. The test records real MP4 files from synthetic inputs, exercises the save-copy button, compares SHA-256, removes the extra copy and leaves the original. It places a magenta square over the UI, checks three decoded samples for the marker and checks preview bounds after rotating the display. A midpoint JPEG is written to the test app cache only in synthetic mode.

```powershell
adb shell pm grant app.cuelens android.permission.CAMERA
adb shell pm grant app.cuelens android.permission.RECORD_AUDIO
foreach ($front in 'no','yes') {
    foreach ($ratio in '9:16','16:9') {
        if ($ratio -eq '9:16') { adb emu sensor set acceleration 0:9.776:0.812 }
        else { adb emu sensor set acceleration 9.776:0:0.812 }
        adb shell am instrument -w -e class app.cuelens.CaptureSmokeTest -e allowTestRecording yes -e synthetic yes -e ratio $ratio -e front $front -e rotateDuring yes app.cuelens.test/androidx.test.runner.AndroidJUnitRunner
    }
}
```

## Phase 03 teleprompter

1. Start offline with both capture permissions denied. Open **Scripts** and create a disposable script. Type a title, paste plain text over a selection and add paragraph breaks. Check blank input, empty clipboard, word count and duration. Wait for the save indicator. Reopen the script list, switch scripts and check confirmed deletion.
2. Choose **Read full screen**. Tap the WPM value for reading settings. Try each font, size, spacing, width, margins, colors and opacity, highlight, guide height and each combination of mirrors. Save a preset, change appearance, then apply it. At 120 WPM a 120-word script should take about a minute plus the chosen countdown.
3. Start, cancel a countdown, play again, pause, drag through the script, resume and use the round arrow to restart. Hide and restore controls. Rotate, resize, switch apps, return and reopen after a cold start. Check the same passage is visible after reflow, background time is excluded and saved progress resumes paused. Body edits reset progress.
4. Try brightness at zero and a custom value. The screen should stay awake in the reader and return to its previous settings on exit. Volume keys should work normally by default. Enable them to toggle playback with Volume Up and reset with Volume Down. Pair a keyboard or clicker through Android. Test Space, Enter or Play/Pause to toggle, Home to reset and Page Up/Down, Left/Right or Previous/Next to move five words. Test while the reader has focus.
5. Choose **Record with script** and grant capture permissions. Drag the upper-left handle toward the active lens and the lower-right handle to resize. Rehearse with Play. Set a countdown, then record from a known position. Verify only one countdown runs, the script starts with the recording and speed can change during the take. Pause, drag, restart and let the script finish. Verify video continues until stopped. Also stop during scrolling and check the reader pauses. Check cancellation, camera failure and app backgrounding.
6. Complete the [device matrix](DEVICE_TEST_MATRIX.md) and the Phase 02 playback checks. Record matching takes in Professional Camera and combined mode with the same scene, device temperature, codec, lens, resolution and target rate. Include prolonged tests, resizing and fast scrolling. Inspect presentation timestamp gaps and dropped frames, microphone sync, app responsiveness and gallery exports. Review decoded frames for text, guides, controls and system UI.

### Opt-in capture on a disposable synthetic emulator

Use only emulated cameras and disable host audio input. The test writes a sample script and leaves a video in the gallery. Start upright with the default reader settings. After the normal build and tests, run these commands with one emulator connected.

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant app.cuelens android.permission.CAMERA
adb shell pm grant app.cuelens android.permission.RECORD_AUDIO
adb shell am instrument -w -e class app.cuelens.CaptureSmokeTest -e allowTestRecording yes -e synthetic yes -e ratio 9:16 -e rotateDuring yes -e prompt yes app.cuelens.test/androidx.test.runner.AndroidJUnitRunner
```

For landscape, change the emulator acceleration to landscape before starting and pass `-e ratio 16:9`. Add `-e front yes` to switch lenses. Omit `-e prompt yes` for Professional Camera. The test verifies the recording tracks, orientation, sample frames, absence of a bright magenta UI marker, byte-identical export and recovery. The combined run checks reader motion across rotation and pause on stop.

## Phase 04 local scripts

1. Use the build and emulator commands above. On a disposable device upgrade an installation containing older scripts using the same signing key. Work in airplane mode. Check previously saved script text and reading positions before editing.
2. Open Scripts, choose New, enter a title and paste a paragraph. Rename in the title field. Observe saving, saved and word, character and reading time feedback. Type rapidly, rotate, background immediately and reopen. After the saved indicator appears, force-stop and verify a cold restart.
3. Use Tools → Organize to assign a folder and category and toggle favorite. Use Tools → Duplicate, change the copy and verify the original. In Script library try title, body and chapter searches, filters, sorting, recent items and direct Read and Camera actions.
4. Place the insertion cursor at a paragraph start. Use Tools → Chapters to add a name. Insert text before it. Check chapter navigation in the editor and both readers. Read part of the script and exit. Delete it, open Script library → Deleted, restore and verify progress. Test permanent deletion only on a disposable copy.
5. Use Tools → Import with a UTF-8 TXT, DOCX with multiple paragraphs, selectable PDF and scanned PDF. Verify the API-specific PDF guidance. Try cancel, invalid UTF-8, wrong extension, oversized content, truncated archives, malformed XML and password protection. Failed imports should leave the draft intact.
6. In another app share text or a supported document to CueLens. Cancel once, then confirm. Verify a new local script. Use Tools → Export TXT with device storage, inspect the UTF-8 file and import it into a new script. Check permission denial and storage failure. Never use real private scripts for diagnostics.
7. Run the Phase 03 synthetic recording command. The combined test now checks that the recorded URI resolves to the selected script and revision. Repeat the physical camera checks with an imported script in both orientations.

## Phase 05 two-device pairing

Use two disposable devices running Android 10 or newer. Record each model, OS, app version and network type. Use synthetic scripts. Do not include pairing codes, full identifiers, QR images or private text in logs or screenshots.

1. Build once with the README setup. Use the same APK and signing key on both. Replace CAMERA_SERIAL and READER_SERIAL below with the serials shown by ADB.

```powershell
.\gradlew.bat :app:assembleDebug
adb devices -l
adb -s CAMERA_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s READER_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

2. Disable cellular data on both. Connect to the same private Wi-Fi network with WAN disconnected. If Android warns that internet is unavailable, choose to stay connected. Launch once offline, create a distinctive test script with a chapter on A and set a different font and WPM. Confirm each device can read locally before pairing.
3. Open Device Pairing on each. On Android 17 and above deny local network permission first. Verify a clear explanation, working Settings path and unaffected standalone reading. Grant access. Choose **This is the camera** on A and **This is the teleprompter** on B. Check that discovery lists A with the correct local address and port. Allow a few seconds for multicast. With multiple interfaces choose A’s address on the shared network.
4. On B use **Scan camera QR**. Deny camera access once and test manual entry. Then grant it and scan A’s code under different lighting and rotations. Check the populated address, port and fingerprint against A. Choose **Connect and trust**. On A compare the full reader identity with B. Decline the first attempt. Verify neither side has exchanged any script or started capture. Disconnect B, generate a new code on A and repeat. Approve only after the two reader identities match.
5. Verify Connected, peer identity and round-trip time on both. On A choose **Send selected script and settings**. Check delivery and local approval on B. Discard once and resend. Save and verify body, chapter positions, WPM, font, colors, mirrors and guide. Check B’s original script, brightness, volume key choice and presets remain available. Send a changed copy from B to A. Confirm a saved copy remains readable after disconnect and relaunch.
6. Open the local camera on A and the teleprompter on B. Start recording locally with a supported profile. Verify the recording indicator on B. Disconnect B’s Wi-Fi during a take for at least 15 seconds. A must keep recording and B must retain its script and show loss. Restore Wi-Fi. Wait for automatic reconnection and current recording status. Check that only one take exists, inspect frame timestamps, play audio and verify clean video. Repeat after changing the camera IP. If multicast is blocked, disconnect, select roles again and reconnect with the updated address.
7. Background B, wait and return. Expect the sockets to close and an approved pair to reconnect. Do not background A during a take unless testing normal foreground recording safeguards. Rotate both, lock and unlock, exit the app and relaunch. Process restart should require role selection. After two hours an active session should expire. Saved trust alone must never start recording.
8. Test **Disconnect** and **Forget trusted devices** on both. After revocation, a previously saved pin alone must not permit access. Try a wrong fingerprint, wrong code, five incorrect attempts, a code older than 120 seconds, a used code with a new reader identity and an unrelated QR. Verify a new identity needs a new invitation and explicit approval. Only perform these tests with test-owned installations.
9. Repeat using **Connect manually** with A’s private IPv4 address, port, complete fingerprint and ten-digit code. A known camera may omit the code when both sides retain trust. Repeat after swapping the roles. Test with multicast blocked and with client isolation enabled. Expect manual connection to work with blocked multicast when unicast routing is available. Client isolation can prevent both.
10. Turn off external Wi-Fi and use Android Settings to start a mobile hotspot on A with cellular data disabled. Join B and repeat steps 3–6. Reverse hotspot owner, then swap camera and reader roles. Include one network without a default internet route. Record unsupported hotspot policies separately from application failures.

### Automated studio checks

The normal JVM suite tests framing, proofs and policy. Android instrumentation runs the Keystore TLS, QR and snapshot checks. Tests that advertise a listener have explicit arguments. On an isolated API 37 emulator with the debug and test APKs installed, run the following.

```powershell
adb shell pm grant app.cuelens android.permission.ACCESS_LOCAL_NETWORK
adb shell am instrument -w -e class app.cuelens.StudioDeviceTest -e studio yes app.cuelens.test/androidx.test.runner.AndroidJUnitRunner
```

The isolated capture regression uses the Phase 03 synthetic command with `-e studioLoss yes` on an installation without trusted peers. This test temporarily approves a local test identity and removes it afterward. For the two-installation exercise use the procedure in the [phase report](PHASE_05_REPORT.md).

## Phase 06 dual-device recording

Use two test phones running the same 0.6.0 APK. Use synthetic text and a subject you have permission to record. Follow [the pairing steps](#phase-05-two-device-pairing) through the first successful connection. Test once with Wi-Fi disconnected from the internet and once with each phone hosting an offline hotspot. Keep both apps in the foreground. Record OS, model, lens, exact mode, orientation on each phone, thermal conditions and results without recording pairing credentials.

1. On B choose **This is the teleprompter** and on A choose **This is the camera**. After pairing, open **Choose or edit script** on B. Select a saved script with several paragraphs and chapters. Open the reader, adjust WPM, size, margins and guide. Return to Device Pairing and send the selected script and settings. On A save a copy. Confirm the source survives and the received copy opens with the expected settings. Use **Camera and Teleprompter** on A for matching cues or **Professional Camera** for video alone.
2. On A allow the camera. Resolve the microphone prompt locally or choose silent video. On B open the teleprompter and check that the record button remains unavailable. On A tap **Allow control**, check the reader fingerprint, decline, then repeat and approve. Leaving the camera or revoking control should require a fresh grant. A trusted identity alone must never open the lens or trigger capture.
3. Tap the camera status on B. Compare lens, audio selection, battery, free storage and Android thermal status with A. Inspect the available qualities against A’s lens diagnostics. Select a validated mode, wait for readiness, and compare the selected mode on both. Try with storage constrained on a dedicated test device. A blocked camera must not indicate readiness. Do not induce overheating.
4. With matching combined scripts, apply B’s reader settings to A from the status panel while idle. Check A’s font, guide and WPM and confirm that its brightness and volume key preferences are unchanged. With different scripts check the mismatch notice. Reading remains local on B with Professional Camera.
5. Pick a three-second countdown on B. Press **Record** and cancel during the countdown. Confirm no take was published. Repeat and revoke control on A during countdown. Then approve again, start, and compare countdowns and scrolling. Confirm B shows startup until A reports recording. Press Record twice quickly and confirm only one take. Repeat with 0, 5 and 10 seconds and with a start on A.
6. Read aloud and clap as a reference. Compare recording time on both phones at 10 and 30 seconds. Pause video on B for five seconds and resume. Check timers and scrolling freeze, then resume. Inspect the saved clip around the pause for audio drift or gaps. If a request fails check for a visible warning and use Stop on A. Pause just the script on B, drag to another paragraph and check that incoming reports leave the manual position alone. Tap **Sync to camera** to resume following the active take.
7. While recording, disconnect B from Wi-Fi for 15 seconds. B should keep its script, report unknown camera state and disable commands. A must continue recording. Rejoin, wait for the actual state and current time, then stop remotely. Perform a second run stopping locally during the outage. On reconnect confirm B returns to idle without restarting. Repeat with B backgrounded and with a lost link just after pressing Record. Check that a stale acknowledgment cannot start another take.
8. After the save result, choose **Retake** on B. Cancel once, then confirm. Verify that the prompt starts again and a second MP4 appears after stopping. Review both via the gallery on A. Check orientation, audio, framing and absence of all UI. Inspect a take with a warning before relying on it.
9. Start a new clip. Tap B’s status and confirm **End studio session**. Verify both sessions end and the active take continues on A. Stop on A, check the file, then reconnect. Repeat using A’s immediate **Disconnect** and **Revoke control**. Check backgrounding A separately, since Android lifecycle handling can finalize a local clip when the camera leaves the foreground.
10. Repeat with roles reversed. Test portrait/portrait, portrait/landscape, landscape/portrait and landscape/landscape. Rotate B mid-take, then A. Check both screens remain usable and A’s recorded orientation stays locked. Record actual control latency, drift, reconnect delay and duplicate file count. Repeat on a tablet if available.

For the opt-in two-emulator recording test, follow [the Phase 06 report](PHASE_06_REPORT.md). Do not run that test on personal devices.

## Follow-up through Phase 06

1. Use disposable synthetic media. Record two clips, leave the camera and reopen it. Check that the newer clip opens in Last take. Start a large gallery copy and interrupt the test process. Reopen the camera and check that unpublished copies are cleaned up, both originals play and published copies remain intact.
2. Open a long script, advance, pause, then insert a paragraph above the current word. Verify chapter and reading position after relaunch. Repeat with rapid edits above 4,096 characters. Load saved preset 12 after relaunch. Narrow the pane with large text and check that widening restores the selected size.
3. Import UTF-8, BOM-marked UTF-16 LE and BE and malformed TXT. Test a searchable and a scanned PDF on each platform variant in the device matrix. Check clearly unsupported cases. Search a library of more than eight scripts while changing the query.
4. Pair two installations. Send five small offers without accepting any. The first four should queue. Accept or discard one and verify delivery of the fifth without overwriting the others. Repeat during a link interruption. Check that a failed quality selection leaves the original profile selected when it can be rebound.

## Dependency changes

Edit `gradle/libs.versions.toml` deliberately. After reviewing compatibility, regenerate runtime locks using `.\gradlew.bat :app:dependencies :domain:dependencies --write-locks`. Review both lockfile diffs for unexpected transitive changes and run the full check again. Do not edit generated Room schema JSON manually.
