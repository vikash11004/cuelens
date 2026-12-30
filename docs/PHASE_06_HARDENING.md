# CueLens 0.6.1 · Follow-up through Phase 06

Build 10 keeps API 29 as the minimum and targets API 37. This follow-up retains the existing dependencies, Room schema, local-only storage model and explicit camera authorization.

## Changes

- **Foundation and recording.** The latest published original can be rediscovered through MediaStore. Recovery protects live writes and only removes abandoned pending export copies matching the owner, folder and generated name. The separate recovery path for incomplete originals remains available. A new take or a confirmed pause or resume clears a prior pause error.
- **Reader.** Twelve preset slots, temporary font fitting in narrow panes and two-second progress checkpoints reduce setup and recovery work. Edits map chapters and reading position through unchanged text. Long edits wait for segmentation before checkpointing.
- **Library.** Search reads encrypted rows eight at a time. TXT accepts strict UTF-8 and BOM-marked UTF-16 in either byte order. Searchable PDF import also checks for S extension 13 on Android 12–14. Scanned pages still require a text source.
- **Pairing and remote control.** The receiver queues four offers. A fifth remains pending on the sender, which spaces retries three seconds apart. A failed remote quality change attempts to rebind the previous mode. The camera still determines readiness and recording state.

## Executed checks

- Release APK and Android App Bundle builds passed. Lint reported zero errors and one UseKtx advisory. The trust store checks the result of the synchronous preference commit, which the suggested extension does not return. The Git whitespace check passed.

- 53 JVM tests passed with no skips. The debug app and instrumentation APKs built. The debug APK installed on two disposable API 37 emulators. APK Signature Scheme v2 verification passed.
- 27 standard instrumentation tests passed after correcting the export test cleanup and aligning the last-slot preset assertion with slot 12.
- Five single-installation studio checks ran with the studio flag. The separate two-installation method in that class requires role arguments and is excluded from this count. A synthetic portrait recording with prompting, rotation and connection loss passed.
- The dedicated two-emulator remote capture test passed on both endpoints in one role arrangement. It covered reconnection, publication and retake. Test files carried the pairing information in place of optical QR scanning.
- Debug APK SHA-256 `E26215D0C36127E89C0E6D877977FDDDE22DFC3227397AC95BC44213E3E1FC9D`.

## Reproduce

```powershell
.\gradlew.bat --offline :app:assembleDebug :app:assembleDebugAndroidTest :domain:test :app:testDebugUnitTest
.\gradlew.bat --offline :app:lintDebug :app:assembleRelease :app:bundleRelease
adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk
```

Replace `<serial>` with the device ID from `adb devices`. Use the [follow-up checks](TESTING.md#follow-up-through-phase-06), [two-phone procedure](TESTING.md#phase-06-dual-device-recording) and [device matrix](DEVICE_TEST_MATRIX.md). The [Phase 06 report](PHASE_06_REPORT.md) includes the synthetic test setup.

## Open verification

No physical phone was tested in this follow-up. The Android 12–14 PDF extension path, real microphone timing, lens orientation, encoder sustainability, actual thermal load, hotspot behavior and optical pairing need device evidence. Older emulator results are historical. Production signing requires owner credentials. Independent security, accessibility and translation reviews remain open. See [known limitations](KNOWN_LIMITATIONS.md) for retained bounds, failure cases and future scope.
