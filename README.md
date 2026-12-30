# vena for Android

**Offline-first teleprompter, pro video recorder, script library, and dual-device recording studio for Android.**

**Current version:** `0.6.3` (`versionCode 12`) · **Package ID:** `app.cuelens` · **Min SDK:** Android 10 (API 29) · **Target SDK:** API 37

> Earlier releases used the name **CueLens**. The launcher and UI now use **vena**, while the package ID (`app.cuelens`), media folders (`Movies/CueLens`), database keys, and discovery prefixes stay unchanged so existing installations, pairings, and recordings remain compatible.

---

## Core Principles

- **Offline-first & private:** No accounts, cloud sync, analytics, ads, watermarks, or subscriptions. Cloud backup and device-transfer extraction are disabled.
- **Clean camera footage:** Video is captured through native CameraX/Camera2 pipelines—never screen recording. Teleprompter text, controls, and system bars never appear in exported MP4 files.
- **Original quality preserved:** Recordings stay untouched in `Movies/CueLens`. Unchanged copies and shares avoid re-encoding.
- **Local recording stays resilient:** Recording never depends on remote connectivity, Wi-Fi stability, or teleprompter state.
- **Portrait and landscape as equals:** Orientation locks at shutter press (including countdown) and unlocks after finalization. Layouts adapt to phones, tablets, split-screen, and folding displays.

---

## Features

### Open Studio (`Camera and Teleprompter`)
- Records video while displaying a movable, resizable teleprompter overlay on top of the viewfinder.
- Drag the top-left handle to align text near the lens; drag the lower-right handle to resize.
- **Play** rehearses without recording. **Record** runs one countdown and begins scrolling as capture starts.
- Pausing, dragging, restarting, or finishing the script never stops an active recording.
- Asynchronously links each recorded MediaStore URI to the selected script ID and revision.

### Pro Camera (`Professional Camera`)
- Live CameraX/Camera2 viewfinder with front/rear switching, tap-to-focus (ignoring letterbox margins), zoom range, and optional front-preview mirroring (saved video is always unmirrored).
- Capability-validated quality selector listing each lens, resolution, codec, target FPS, and bitrate combination—no silent downgrades.
- Hardware/encoder diagnostics panel (default vs. alternative encoders, raw stream sizes, autofocus, exposure ranges, and 24-hour measured frame-rate history).
- Countdown options (`0`, `3`, `5`, `10 s`), microphone or silent MP4 recording, elapsed timer, and **Last take · Export** metadata card.
- Reliability guards: unplugged battery warnings (10% warn / 2% auto-stop), thermal monitoring, microphone mute & silence warnings, track-timing checks, storage estimates with 2% headroom, and automatic pending-file recovery (plus raw-byte rescue to `Download/CueLens` if an interrupted clip cannot be decoded).

### Standalone Teleprompter
- Full-screen, edge-to-edge reader with monotonic frame-clock scrolling (`30–360 WPM`, default `120 WPM`).
- Adjustable font size (`16–80 sp`), three typefaces, colors, opacity, line spacing, reading width, margins, reading guide, highlight line, and horizontal/vertical mirror toggles.
- Twelve numbered presets shared across both reader modes.
- Drag-to-pause and scroll, chapter jumps, progress checkpoints saved every two seconds and bound to script revisions, temporary pane-dependent font fitting in narrow windows, keep-screen-on & custom brightness (restored on exit).
- Optional volume-key controls and foreground keyboard/Bluetooth remote key support (`Space`/`Enter`/Play-Pause, `Home`, `Page Up`/`Down`, `Left`/`Right`, `Prev`/`Next`).

### Scripts & Local Library
- On-device authoring with `450 ms` autosave, lifecycle checkpoints, explicit clipboard **Paste**, word/character counts, and reading-time estimates.
- **Android Keystore AES-GCM** field encryption for script titles, bodies, and metadata.
- Organization with folders, categories, favorites, recent filter, sorting, duplication, search (batched local decryption), and soft-delete **Trash** with restore or permanent purge.
- Chapter anchors that track edits through common prefixes/suffixes (up to 250 chapters per script).
- Local document import/export (up to 8 MiB / 100,000 UTF-16 units):
  - **TXT:** strict UTF-8 or BOM-marked UTF-16 (LE/BE) import; UTF-8 body export.
  - **DOCX:** WordprocessingML text, paragraphs, tabs, and line breaks (safe bounded ZIP/XML parsing).
  - **PDF:** selectable text on Android 15+ (`PdfRenderer.Page.getTextContents`) and Android 12–14 with S extension 13+ (`PdfRendererPreV`), up to 150 pages. Scanned PDFs require external OCR.
  - **Android Share target:** receives single plain text, PDF, or DOCX shares (`ACTION_SEND`) with explicit confirmation before saving.

### Media Library & Video Export
- Browse accessible app-owned MP4 recordings and exports across `Movies/CueLens` and `Movies/CueLens/Exports`.
- Search by filename or date label; filter takes vs. exports; sort by newest, longest, or largest.
- Actions: **Play**, **Share** (temporary read URI), **Rename**, **Retake** (keeps the original; can reopen the linked script), **Export**, and confirmed permanent **Delete**.
- Export modes:
  - **Original:** byte-for-byte copy without re-encoding.
  - **Cropped H.264 MP4:** center-crop to `9:16`, `16:9`, `1:1`, or `4:5`, optional resolution limit, and manual zoom (with still-frame crop preview). Rendered via Media3 Transformer with software fallback and verified for display size and audio presence before publishing.

### Device Pairing & Dual-Device Studio
- Connect two Android 10+ devices over a private IPv4 Wi-Fi network or hotspot—no internet or server needed.
- **mDNS/NSD discovery**, **QR code scanning** (CameraX + ZXing Core 3.6.0), or **manual entry**.
- **Security:** TCP + **TLS 1.3** with pinned camera public-key fingerprint, Keystore-signed challenge proofs, one-time pairing codes (2 min expiry, 5 attempts), 2-hour max session lifetime, and explicit local approval before trusting a peer or granting remote control.
- **Script & style sync:** explicit send and **Save copy and apply settings** (4-offer inbox queue, retries every 3 s).
- **Remote studio control:** camera operator grants control via **Allow control** on the open preview. The reader monitors lens, audio, battery, free storage, and thermal status, selects validated quality modes, configures idle combined-camera prompt settings, and sends countdown, record, pause, resume, stop, retake, and end-session commands.
- Disconnecting or ending a studio session leaves an active recording running safely on the camera.

### Settings, Localization & Adaptive UI
- Light, Dark, and Follow Device themes persisted in DataStore with corruption recovery.
- Shows active script count, available storage, Camera/Microphone permission status, and an optional temporary local TXT file-access check.
- Localized in **English**, **Hindi**, and **Spanish** (bundled **Inter** font under SIL Open Font License).
- Adaptive single-column, two-column (`>= 640 dp`), portrait/landscape tablet, and separating-fold/hinge layouts with `>= 48 dp` touch targets.

---

## Requirements & Permissions

- **Minimum OS:** Android 10 (API 29) · **Target OS:** Android 17 (API 37)
- **Hardware:** Camera and microphone features are marked optional so standalone reading and script editing work on any supported device.

| Permission | Why it is used |
| --- | --- |
| `CAMERA` | Pro Camera, Open Studio, and QR pairing scanner (requested only when needed) |
| `RECORD_AUDIO` | Optional microphone track during video recording (silent video works without it) |
| `INTERNET` | Local LAN TCP/TLS sockets for dual-device pairing and control (no cloud calls) |
| `ACCESS_NETWORK_STATE` | Selecting an attached private IPv4 Wi-Fi/hotspot interface |
| `CHANGE_WIFI_MULTICAST_STATE` | NSD/mDNS discovery on the local network |
| `ACCESS_LOCAL_NETWORK` | Local network discovery/pairing on Android 17+ (API 37+) |

No broad storage permissions (`READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE`) or `REQUEST_INSTALL_PACKAGES` are requested.

---

## Quick Start

1. **Solo recording with a script:** Open **Scripts**, create or import a script, wait for *Saved*, then tap **Open studio** (or go home and tap **Open studio**). Align the overlay near the lens, choose quality and countdown, and tap **Record**.
2. **Solo camera:** Open **Pro Camera**, allow camera access, pick a checked mode and audio option, lock your framing, and record. Tap **Last take · Export** after saving to inspect, play, share, or export.
3. **Dual-device studio:** Install the exact same APK on both phones on one private Wi-Fi/hotspot. Open **Device Pairing** on both, pick **This is the camera** (A) and **This is the teleprompter** (B), scan A's QR or enter details manually, verify identities, and approve on A. Open the camera on A (**Allow control**), open Teleprompter on B, and run the take from B.

---

## Install & Distribute Updates

Because vena is not on the Play Store yet, updates are distributed as **signed release APKs** via [GitHub Releases](https://github.com/vikash11004/cuelens/releases) (optionally tracked with [Obtainium](https://github.com/ImranR98/Obtainium) for automatic update notifications).

### Release rules for in-place updates
1. Keep `applicationId = "app.cuelens"` unchanged.
2. Reuse the **exact same release keystore** for every update (back it up outside this repository).
3. Increment `versionCode` (and update `versionName`) in [app/build.gradle.kts](app/build.gradle.kts#L14-L19).

> **Switching from a debug build:** Anyone on `app-debug.apk` must uninstall once before installing a release-signed APK. Export important scripts via **Tools → Export TXT** first. Published videos in `Movies/CueLens` stay in the gallery.

### Build, sign, verify, and publish (Windows)
Use [tools/Build-Release.ps1](tools/Build-Release.ps1). Signing files and passwords remain outside the repository and are never printed or saved.

1. *(One-time, optional for auto-upload)* Install GitHub CLI and sign in:
   ```powershell
   winget install --id GitHub.cli
   gh auth login
   ```
2. Build, sign, verify, tag, and publish to GitHub Releases:
   ```powershell
   .\tools\Build-Release.ps1 -PublishGitHubRelease
   ```
   Omit `-PublishGitHubRelease` to produce `app\build\outputs\apk\release\vena-<version>.apk`, verify it with `apksigner`, print its SHA-256 hash, and upload manually in the browser.

*(On first run, the script creates `%USERPROFILE%\.cuelens-signing\vena-release.jks`. Back up that file and its password securely.)*

---

## Build & Run on Windows

### Prerequisites
- **Android Studio** (using its bundled JBR)
- In **Tools → SDK Manager**, install:
  - **Android SDK Platform 37.2**
  - **Build-Tools 36.0.0**
  - **Platform-Tools**
- Internet access on the first build to fetch Gradle/Maven dependencies (subsequent builds work with `--offline`).

### Open in Android Studio
Open `c:\Vikash\Projects\teleprompter` directly, let Gradle sync finish, pick the **`app`** run configuration, select an API 29+ emulator or USB-debugging device, and press **Run (▶)**.

### Build & install via PowerShell
```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$HOME\AppData\Local\Android\Sdk"
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:Path"

.\gradlew.bat :app:assembleDebug
adb devices -l
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -W -n app.cuelens/.MainActivity
```

With multiple connected devices, insert `-s SERIAL` after `adb` in both commands.

---

## Testing & Verification

Run the standard automated checks (use a **disposable** emulator or test device for connected tests—they install/remove test packages and can clear app data):

```powershell
.\gradlew.bat :domain:test :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

Release build check without signing credentials (produces an **unsigned**, non-installable APK and AAB):

```powershell
.\gradlew.bat :app:assembleRelease :app:bundleRelease --max-workers=2
```

Opt-in suites require extra instrumentation flags and are documented in [docs/TESTING.md](docs/TESTING.md):
- Synthetic/real camera capture & recovery (`CaptureSmokeTest`)
- Single-installation Keystore/TLS/QR studio checks (`StudioDeviceTest`)
- Two-emulator studio control & reconnect script ([tools/Test-Studio.ps1](tools/Test-Studio.ps1))
- Cold-start timing helper ([tools/Measure-Startup.ps1](tools/Measure-Startup.ps1))

---

## Project Structure

```text
.
├── app/                          # Android app (Jetpack Compose, CameraX, Room, DataStore, Media3)
│   ├── schemas/                  # Exported Room schemas (v1, v2, v3)
│   ├── src/main/kotlin/app/cuelens/
│   │   ├── core/                 # Design tokens, adaptive layouts, permissions, diagnostics
│   │   ├── data/                 # Room DB, encryption, preferences, script library & import/export
│   │   ├── engine/               # DeviceFiles, CameraX capture, recovery, MediaStore catalog & export
│   │   ├── connectivity/         # NSD/LAN, TLS 1.3 protocol, Keystore identity, studio control
│   │   └── feature/              # Home, Camera, Teleprompter, Scripts, Media Library, Pairing, Settings
│   ├── src/test/                 # App JVM unit tests
│   └── src/androidTest/          # Instrumentation, Compose, export, and studio tests
├── domain/                       # Pure JVM module (no Android/UI dependencies)
├── gradle/                       # Version catalog, daemon JVM config, Gradle wrapper
├── tools/                        # Release, startup timing, and two-emulator test scripts
└── docs/                         # PRD, architecture, protocol, testing, reports, and limitations
```

Runtime dependency locking is enabled on `debugRuntimeClasspath` and `releaseRuntimeClasspath` via `app/gradle.lockfile`, `domain/gradle.lockfile`, and `settings-gradle.lockfile`.

---

## Status & Known Limitations

Automated JVM tests, lint, release packaging, and API 29/37 emulator suites (including synthetic camera recording, export geometry, and two-emulator pairing/control) are implemented through **0.6.3**. **Physical device qualification remains open** for:

- Real phone cameras, hardware HEVC/4K/high-fps encoding, focus/zoom, and sustained thermal behavior
- Real microphone quality and clap-based acoustic A/V sync
- Live QR optics, real Wi-Fi/hotspot outages, client isolation, and manufacturer-specific network policies
- Real foldable hardware, external share receivers, third-party gallery apps, and independent iOS interoperability
- Native-language review of Hindi/Spanish strings and independent security review of the local protocol

See [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md) and [docs/DEVICE_TEST_MATRIX.md](docs/DEVICE_TEST_MATRIX.md) for full details.

---

## Documentation Index

| Document | Contents |
| --- | --- |
| [AGENTS.md](AGENTS.md) | Permanent product principles, engineering rules, and phase workflow |
| [docs/prd.md.md](docs/prd.md.md) | Full product requirements document |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Module boundaries, state management, encryption, capture, and export design |
| [docs/STUDIO_PROTOCOL.md](docs/STUDIO_PROTOCOL.md) | Offline TLS 1.3 pairing and dual-device control wire specification |
| [docs/DECISIONS.md](docs/DECISIONS.md) | Technical decisions and rationale |
| [docs/TESTING.md](docs/TESTING.md) | Automated commands, opt-in suites, and manual physical checklists |
| [docs/DEVICE_TEST_MATRIX.md](docs/DEVICE_TEST_MATRIX.md) | Device/OS acceptance matrix |
| [docs/IMPLEMENTATION_STATUS.md](docs/IMPLEMENTATION_STATUS.md) | Summary of delivered phases and destination status |
| [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md) | Known issues, edge cases, and unverified hardware areas |
| [docs/VIDEO_EXPORT.md](docs/VIDEO_EXPORT.md) | Media Library and video crop/export guide (`0.6.3`) |
| [docs/VENA_UI.md](docs/VENA_UI.md) | vena interface & identity update (`0.6.2`) |
| [docs/PHASE_06_HARDENING.md](docs/PHASE_06_HARDENING.md) | Follow-up hardening through Phase 06 (`0.6.1`) |
| [docs/PHASE_06_REPORT.md](docs/PHASE_06_REPORT.md) | Dual-device studio control (`0.6.0`) |
| [docs/PHASE_05_REPORT.md](docs/PHASE_05_REPORT.md) | Secure offline pairing (`0.5.0`) |
| [docs/PHASE_04_REPORT.md](docs/PHASE_04_REPORT.md) | Local script library (`0.4.0`) |
| [docs/PHASE_03_REPORT.md](docs/PHASE_03_REPORT.md) | Basic teleprompter (`0.3.0`) |
| [docs/PHASE_02_REPORT.md](docs/PHASE_02_REPORT.md) | Orientation & original-quality export (`0.2.0`) |
| [docs/PHASE_01_HARDENING.md](docs/PHASE_01_HARDENING.md) | Camera recovery & health hardening (`0.1.1`) |
| [docs/PHASE_01_REPORT.md](docs/PHASE_01_REPORT.md) | Native recording (`0.1.0`) |
| [docs/PHASE_00_HARDENING.md](docs/PHASE_00_HARDENING.md) | Foundation hardening (`0.0.2`) |
| [docs/PHASE_00_REPORT.md](docs/PHASE_00_REPORT.md) | Initial foundation (`0.0.1`) |

---

## Source Control Hygiene

Keep the Gradle wrapper, version catalog (`gradle/libs.versions.toml`), lockfiles, and exported Room schemas (`app/schemas/`) in source control. Keystores, signing credentials, `local.properties`, build outputs, APKs/AABs, logs, and generated IDE folders (`**/bin/`) are excluded via `.gitignore`.
