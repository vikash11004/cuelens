# Implementation status

**Phase 01 · Native recording** is implemented in version 0.1.1. See the [hardening report](PHASE_01_HARDENING.md) for the latest build. See the [camera report](PHASE_01_REPORT.md), [foundation report](PHASE_00_HARDENING.md) and [device matrix](DEVICE_TEST_MATRIX.md). Physical camera validation remains open.

| Scope | Delivered |
| --- | --- |
| Build and boundaries | Kotlin DSL, Android app, JVM domain, Kotlin and Compose, checked-in Gradle wrapper, version catalog, runtime lockfiles, Git exclusions |
| Injection and state | Application-owned graph, AndroidX ViewModel factory, Coroutines, Flow, lifecycle-aware collection, scoped failures and retries |
| Local persistence | Room v2 and v1 migration, protected script fields, lazy count observation, theme and corruption recovery |
| Device integration | Manifest and permission checks, gated Activity Result launcher, temporary local document check, interrupted file cleanup, periodic capacity checks and fixed-code diagnostics |
| UI | English, Hindi and Spanish, adaptive scrollable home and settings, multiple separating folds, heading semantics, color, type, spacing, shape and motion tokens, Navigation Compose |
| Validation | JUnit, coroutine tests, Android instrumentation, Compose navigation tests, fold layout checks and lint |

## Availability in this build

| Destination | Behavior |
| --- | --- |
| Camera and Teleprompter | Unavailable, information only |
| Professional Camera | Live preview, front/rear selection, diagnostics, focus, zoom, quality and countdown, microphone or silent MP4, timer and storage |
| Standalone Teleprompter | Unavailable, information only |
| Scripts | Unavailable, information only |
| Media Library | Unavailable, information only |
| Device Pairing | Unavailable, information only |
| Settings | Change appearance, review local data and permission status, test file access |

The quality selector lists individual lens, size, codec, target fps and bitrate combinations. CameraX binds separate preview and recording outputs. The app checks track samples before publishing to Movies/CueLens. Opening Professional Camera also retries pending publication, protects active rows, offers a raw copy for damaged files and loads 24-hour rate history. Capture now monitors silence, track timing, battery, storage throughput and framing. A device passing configuration checks still requires recording and playback tests. Hardware throughput, sustained recording and acoustic synchronization have no physical sign-off. Phase 02 and later work remain unstarted.
