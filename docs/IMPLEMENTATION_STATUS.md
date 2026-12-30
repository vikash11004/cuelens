# Implementation status

**0.6.3 · Video library and export** adds a searchable take browser, file actions, linked-script retakes, original copies and cropped renders. See the [report and manual checks](VIDEO_EXPORT.md).

**0.6.2 · vena** updates the Android experience through Phase 06. See the [interface report](VENA_UI.md). The package remains `app.cuelens` for upgrades.

**0.6.1 · Follow-up through Phase 06.** See the [hardening report](PHASE_06_HARDENING.md) for recovery, reader, document import, pairing and control changes. Device-specific qualification and owner signing are still open.

**Phase 06 · Dual-device studio** adds explicit local control authorization, recording controls, status and resource monitoring, timed prompting, capability selection, retake and session termination in 0.6.0. See the [report](PHASE_06_REPORT.md), [two-phone test procedure](TESTING.md#phase-06-dual-device-recording) and [device matrix](DEVICE_TEST_MATRIX.md). Physical acceptance is pending.

**Phase 05 · Offline dual-device connectivity** shipped in 0.5.0. See the [verification report](PHASE_05_REPORT.md), [two-device instructions](TESTING.md#phase-05-two-device-pairing) and [protocol](STUDIO_PROTOCOL.md). Physical Wi-Fi and hotspot acceptance remain open.

**Phase 04 · Local scripts** shipped in 0.4.0. [Phase report](PHASE_04_REPORT.md) and [testing](TESTING.md#phase-04-local-scripts) cover Room upgrades, library organization, search, recent and favorite filters, chapter navigation, trash, local document exchange and recording links. Physical device testing remains open.

**Phase 03 · Basic teleprompter** is implemented in version 0.3.0. See the [phase report](PHASE_03_REPORT.md), [orientation and export](PHASE_02_REPORT.md), [camera hardening](PHASE_01_HARDENING.md) and [device matrix](DEVICE_TEST_MATRIX.md). Physical validation remains open.

| Scope | Delivered |
| --- | --- |
| Build and boundaries | Kotlin DSL, Android app, JVM domain, Kotlin and Compose, checked-in Gradle wrapper, version catalog, runtime lockfiles, Git exclusions |
| Injection and state | Application-owned graph, AndroidX ViewModel factory, Coroutines, Flow, lifecycle-aware collection, scoped failures and retries |
| Local persistence | Room v3 with v1 and v2 migrations, protected script fields and metadata, active script counts, theme and corruption recovery |
| Device integration | Manifest and permission checks, gated Activity Result launcher, temporary local document check, interrupted file cleanup, periodic capacity checks and fixed-code diagnostics |
| UI | English, Hindi and Spanish, adaptive scrollable home and settings, multiple separating folds, heading semantics, color, type, spacing, shape and motion tokens, Navigation Compose |
| Validation | JUnit, coroutine tests, Android instrumentation, Compose navigation tests, fold layout checks and lint |

## Availability in this build

| Destination | Behavior |
| --- | --- |
| Camera and Teleprompter | Camera controls and export plus a draggable, resizable, synchronized UI-only script |
| Professional Camera | Fitted preview, front/rear selection, diagnostics, focus, zoom, quality and countdown, microphone or silent MP4, orientation lock, timer, storage, last-take metadata, gallery export, playback and sharing |
| Standalone Teleprompter | Full-screen reader, manual and timed scrolling, mirrors, guide, custom typography and colors, presets, countdown, brightness and foreground key controls |
| Scripts | Protected editor, autosave, duplication, organization, search and sorting, recoverable deletion, progress, chapters, imports, Android shares, TXT export and direct reader launch |
| Media Library | Unavailable, information only |
| Device Pairing | Camera or reader role, NSD, QR and manual pairing, pinned TLS, signed challenge, local approval and trust, heartbeat, reconnection, remote studio, script and configuration exchange |
| Settings | Change appearance, review local data and permission status, test file access |

The quality selector lists individual lens, size, codec, target fps and bitrate combinations. CameraX binds separate preview and recording outputs. The app checks track samples before publishing to Movies/CueLens. Opening Professional Camera also retries pending publication, protects active rows, offers a raw copy for damaged files and loads 24-hour rate history. Capture monitors silence, track timing, battery, storage throughput and framing. A device passing configuration checks still requires recording and playback tests. Hardware throughput, sustained recording and acoustic synchronization have no physical sign-off.
