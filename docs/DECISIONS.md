# CueLens decisions

## Phase 06

| Decision | Rationale |
| --- | --- |
| Separate peer trust and camera control | Trust can persist. The grant requires an open, resumed camera screen and explicit local confirmation. It is never stored. |
| Negotiate controls using TLS ALPN | Both endpoints must negotiate `cuelens/2`. Earlier builds keep the v1 pairing and transfer path. See [Android SSLParameters](https://developer.android.com/reference/javax/net/ssl/SSLParameters#setApplicationProtocols(java.lang.String%5B%5D)). |
| One outstanding command with an acknowledgment | Duplicate IDs do not repeat a shutter action. After a network break the current camera state replaces outstanding requests. |
| Use [CameraX recording events](https://developer.android.com/reference/androidx/camera/video/VideoRecordEvent) | The pinned camera-video 1.7.0 exposes pause and resume. Requests remain pending until the corresponding event or timeout. Stop remains available. |
| End and stop are separate | Ending a session releases control on both phones. The local recorder owns every active file through finalization. A retake always preserves the last file. |

## Phase 05

| Decision | Rationale |
| --- | --- |
| TLS 1.3 over TCP with length-prefixed v1 frames | Native Android and future iOS clients need one ordered, reliable channel for status and small snapshots. There is no browser or HTTP endpoint. Frame lengths and role-specific operations are bounded. |
| QR-pinned camera and signed reader challenge | Verify the camera before sending the pairing code. Bind the reader proof to a unique challenge, both public identities and the code. Require approval on the camera before exchanging data with a new reader. |
| Camera advertises via Android NSD | Service records contain a routing hint. A scan or manual entry supplies the trusted camera fingerprint. Wi-Fi Direct group formation can be added independently later. |
| Foreground sessions only | No background listener, remote recording commands or streaming. Camera recording does not depend on session state. |
| Explicit script synchronization | Either user can send a snapshot. The other chooses whether to save the copy locally and apply the style. Brightness and volume shortcuts remain device preferences. |
| ZXing Core 3.6.0 | Pinned Apache-2.0 QR encoder and decoder with no network service or downloaded model. The app uses CameraX for the scanner. |

## Phase 04

| Decision | Reason and consequence |
| --- | --- |
| Room schema 3 with encrypted organization fields | Existing script identities and ciphertext survive upgrades. Local search can include the body without indexing private text in SQLite. |
| Ordered character anchors | Chapters do not add spoken headings or markup to exported text. The editor repositions anchors after edits and readers translate them to the word timeline. |
| Recoverable deletion | A deletion timestamp hides scripts from active views and counts. Users choose when to purge them. |
| Native document APIs | Android handles user-selected URIs. PDF text needs API 35. TXT and DOCX can be processed back to the existing minimum SDK without new runtime dependencies. |
| Recording association | MediaStore URI keys can be resolved against a script ID and revision later. Video writing stays independent of the library. |

## Phase 03

| Decision | Reason and consequence |
| --- | --- |
| One word timeline for both readers | A window resize, font change or rotation rewraps the current script while preserving the position. Frame timestamps keep time independent of display refresh and animation scale. |
| Separate reader and recorder lifetimes | The reader observes capture stage transitions. Pausing, restarting or reaching the end of the script leaves recording under the operator’s control. |
| Local scripts and settings | Reuse encrypted Room fields. Keep styling and revision-specific positions in DataStore. The clipboard is read only on explicit paste. |
| Foreground window and input controls | Change brightness on this window and accept Android key events from paired devices. No new permissions or pairing service are needed. |

## Phase 02

| Decision | Reason and consequence |
| --- | --- |
| Use CameraX sensor correction and lock the video target | [CameraInfo](https://developer.android.com/reference/androidx/camera/core/CameraInfo) accounts for the lens facing and sensor mounting. [VideoCapture](https://developer.android.com/reference/androidx/camera/video/VideoCapture) can combine a container rotation and physical rotation. Inspect encoded geometry and presentation geometry separately. |
| Prefer the full video frame | A shared [ViewPort](https://developer.android.com/reference/androidx/camera/core/ViewPort) aligns center crops. If sharing would reduce the encoder frame, keep the original dimensions and flag possible preview drift. The display shape never determines the stored frame. |
| Publish directly and copy only on request | MediaStore already contains the muxed original. Stop publishes it once. A separate user-requested gallery copy preserves all bytes. The [Android Sharesheet](https://developer.android.com/training/sharing/send) receives temporary read access to the original. |
| No destructive transforms | Metadata rotation can be remuxed without changing compressed frames. Baking a rotation or crop into pixels, changing resolution or converting codecs normally requires decoding and re-encoding. Those operations are unavailable here. Any future conversion should disclose the quality impact, retain the original, use the source frame rate and color characteristics, avoid upscaling, and encode once at the highest validated practical quality. |

## Phase 01

| Decision | Reason and consequence |
| --- | --- |
| CameraX 1.7.0 with the Camera2 backend | Verified the pinned stable Google Maven artifacts against SDK 37.2. This version exposes QHD, codec-specific video capabilities and session frame-rate queries. [CameraX recording](https://developer.android.com/media/camera/camerax/video-capture) handles camera timestamps, encoding and muxing. No parallel Camera2 session or custom audio clock. |
| Explicit AVC or HEVC and AAC in SDR | Use the default encoder selected by MIME, check its surface format, rate, dimensions and bitrate. Prefer hardware and published performance points. Bound software AVC to 720p and at most 30 fps for compatibility and label it in the UI. Do not enable high-speed, HDR or custom bitrate controls. |
| Probe both streams | Query [CameraInfo](https://developer.android.com/reference/androidx/camera/core/CameraInfo) with preview and the exact video use case, bind by camera identity and check the negotiated size. Fail closed on an unsupported manual selection. |
| Pending MediaStore descriptor | [Scoped media storage](https://developer.android.com/training/data-storage/shared/media) on API 29+ lets the app check the finished file before publication. No temporary second copy, re-encoding or shared storage grant. Interrupted containers may be unrecoverable. |
| Foreground lifetime | The navigation entry owns capture and reuses the preview on window size and orientation changes. Freeze the video rotation at the start of a take. Pause cancels countdown or requests finalization. No background capture service. |

## Phase 00

| Decision | Reason and consequence |
| --- | --- |
| API 29 minimum, compile 37.2 and target 37 | Android 10 is the requested floor. The stable 37.2 platform replaces 37.0 because Compose UI 1.13.1 requires at least 37.1. Build Tools 36.0.0 and Gradle 9.9.4 meet the [AGP 9.5 compatibility requirements](https://developer.android.com/build/releases/agp-9-5-0-release-notes). |
| AGP 9.5.3, Kotlin and Compose plugin 2.5.0, Java 17 bytecode | Use AGP built-in Kotlin for Android and the Kotlin JVM plugin for the domain. The build ran with Studio JBR 25.0.4.1. No preview APIs are needed. |
| Two modules | The domain can run on the JVM. Small Android concerns remain packages until an independent consumer or compile boundary warrants extraction. |
| Constructor injection via AndroidX ViewModel factory | The graph consists of one model and four dependencies. The application owns the database and DataStore. Tests pass controlled implementations directly. This replaces the PRD’s suggested Hilt setup for this phase. Reconsider at multiple scopes or independently assembled features. |
| Navigation Compose with an enum of destinations | Destinations take no arguments. A single registry provides labels, icons and route identifiers. Future arguments should use validated typed routes. |
| Room 2.8.5 with KSP 2.3.16, [Preferences DataStore](https://developer.android.com/jetpack/androidx/releases/datastore) 1.3.0 | Structured private data and small user preferences have separate lifecycles. No external database or account is required. |
| DeviceFiles and no capture declarations | Read capacity without access prompts. Stage only user-granted documents in private storage. Defer MediaStore publication and capture permissions to the phases that use them. |
| Keystore field protection | Only title and content require decryption for script reads. IDs and timestamps remain usable for indexing. A failed migration aborts the transaction. Key loss cannot be repaired by generating a replacement. See the [Android Keystore guide](https://developer.android.com/privacy-and-security/keystore). |
| Resource localization | Hindi and Spanish are initial additional languages. Android resource resolution selects a supported locale, with English as the fallback. |
| Pinned build inputs | The wrapper verifies the distribution SHA-256. The version catalog pins plugins, direct dependencies and a stable Compose BOM. Runtime classpaths use Gradle lockfiles. Upgrade related tooling as a tested set. Debug signing keys are per-machine. |
| Application ID `app.cuelens` | A development identifier for this working title. Confirm ownership before publishing. Release builds use R8 and resource shrinking. Local builds remain unsigned unless all four external signing inputs are configured. |
