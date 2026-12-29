# Phase 04 · Local script management

CueLens 0.4.0 (7) keeps API 29 as the minimum and targets API 37. Room 2.8.5 and the existing dependency locks remain in use. No additional runtime permissions, accounts or online services are required.

## Using the library

Open Scripts to resume the editor. Use New to start a draft and edit the title to rename it. The editor supports paste, word and character counts, time estimates, a 450 ms autosave delay and lifecycle checkpoints. Wait for the saved indicator before force-stopping the app.

Use Tools to duplicate, organize, mark favorites, insert chapters at the cursor, import documents or export the body as UTF-8 TXT. Open Script library to search titles, content, folders, categories and chapters. Filter by favorites or recent use and cycle the sort order. Edit, Read and Camera actions open a saved script directly. Deleted retains scripts and progress until restored or permanently removed.

Both readers support chapter jumps. Combined camera sessions record a local mapping from the MediaStore URI to the script ID and revision. The camera continues independently of script persistence. See [architecture](ARCHITECTURE.md) and [constraints](KNOWN_LIMITATIONS.md).

## Executed checks

- Offline debug APK, test APK, optimized unsigned release APK and release bundle builds succeeded. Debug lint reported no issues. The debug APK passed v2 verification with SHA-256 `66089695559493DE3E6CFEDF209A079AC2C17660020627CF3E7D2CE934D81ABB`.
- 39 JVM tests passed. A regression test caught an insertion at a chapter boundary. The corrected mapping passed insertion, reversal, replacement and clearing checks.
- 25 regular API 37 emulator tests passed. Coverage includes migrations from v1 and v2, protected metadata, search, repository lifecycle, session cascade, editor duplication and rename, chapter jumps, trash recovery with progress, TXT validation, DOCX XML and archive handling, native PDF extraction and a no-text PDF.
- One separate synthetic recording test passed, including script association, rotation while prompting, video and AAC tracks, decoded UI marker checks, byte-identical video export and pending-file recovery.
- Manually exercised incoming plain text via ACTION_SEND and confirmation. Through the emulator Downloads provider, exported a 416-byte TXT and reimported it. The editor body exactly matched the original 416 characters, 64 words and 32-second estimate at 120 WPM.

## Repeat verification

Follow [setup and installation](../README.md#build-and-run-on-windows). With dependencies cached, run the following from the repository root.

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :domain:test :app:testDebugUnitTest --offline --max-workers=2
.\gradlew.bat :app:lintDebug :app:assembleRelease :app:bundleRelease --offline --max-workers=2
```

See [test procedures](TESTING.md#phase-04-local-scripts) and [device matrix](DEVICE_TEST_MATRIX.md). No physical device, older Android image, external provider or real microphone was qualified in Phase 04. PDF extraction requires API 35 and selectable text. Scans need external OCR. The app does not archive past script versions or synchronize devices. Work stops at Phase 04.
