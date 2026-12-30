# vena architecture · Phase 06

## Video library and export · 0.6.3

MovieCatalog queries published MP4s in the original and export folders, scoped to the owning package. MediaStore URIs identify recordings across renames. A retake opens the camera for a new file. Existing Room session links allow an explicit return to the latest version of a linked script. No video permission for other apps’ recordings is requested.

ExportPlan works in upright display pixels. Unchanged copies go directly through GalleryExport. Changed copies use Media3 Transformer to crop and scale uniformly, then validate dimensions, codec and audio presence in private storage. Only a verified result reaches the same pending-row publisher. A codec failure can trigger a software retry. Camera surfaces, text and application controls never supply pixels to the renderer.

## Interface and identity in 0.6.2

Compose owns the presentation. Inter ships locally with its OFL license. The shared theme defines light and dark palettes, type, radii, diffuse lighting and translucent surfaces with highlighted edges. The home artwork uses an Android drawable. Controls composite above the viewfinder without sampling its camera texture. Back navigation and existing route names are preserved. The settings and studio layouts share window and hinge measurements. The editor caps its writing width on larger screens.

The display name is vena. Keep the original application ID, database and key aliases, NSD discovery prefix, wire identifiers and MediaStore paths stable so existing installations, trust entries and recordings remain discoverable.

## Recovery and bounded work in 0.6.1

MovieStore serializes MediaStore inserts and recovery claims for both original recordings and exports. The app only cleans pending copies in the Exports subfolder with the matching owner and generated filename. Published rows are read through a read-only descriptor for last-take restoration. Original pending recordings keep their independent salvage path.

Edits map chapter offsets and the current reading word through the same text change. Draft checkpoints wait for long-script segmentation. Search fetches eight encrypted rows per query and checks cancellation between decryptions. The prompt uses temporary pane-dependent font limits and retains the saved size.

The pairing inbox holds four offers in memory. A full inbox defers the next receipt, leaving that transfer on its sender. Retries are spaced three seconds apart. Heartbeats and controls keep their ordinary cadence. A failed quality bind attempts to restore the previous validated mode.

## Phase 06 · Dual-device recording

The camera screen binds a StudioCamera adapter only during its resumed lifecycle. Pairing establishes identity. A separate local dialog grants control to the current reader session. StudioControl owns the volatile grant and pending command. The adapter reads the current camera and writer state on Main, validates against the bound lens, audio choice, permissions, open dialogs and resource limits, and routes commands through the same engine as local actions. The reader cannot instantiate a camera, request permissions or enable audio remotely.

The [protocol](STUDIO_PROTOCOL.md) preserves Phase 05 pairing and adds negotiated control frames. The domain Director serializes authorization, freshness checks and command execution on Main. Socket I/O stays on the link coroutine. Each socket has a fresh command namespace. Reader and camera sessions retain the script transfer receipts over a reconnect. The command queue is cleared. Neither link cancellation nor a lost acknowledgment calls stop on a running writer. Remote countdown authorization is checked again before starting the camera.

CameraX Start, Pause, Resume and Finalize callbacks drive the camera state. A pending pause does not advance the control state. Paused takes retain their descriptor, orientation lock, resource monitor and local stop. The remote reader uses four monotonic timestamps to estimate the countdown and the age of duration reports. The existing frame clock interpolates motion locally. A matching combined prompt supplies fractional words. Professional Camera uses elapsed media time and the reader’s WPM. Reader brightness and volume keys remain local. A retake uses a fresh MediaStore transaction after publication.

## Phase 05 · Local connectivity

The activity owns a StudioModel through the existing ViewModel factory. Home observes status. Identity access starts in Device Pairing. Network activity starts only after role selection. Each foreground run owns a local network adapter, sockets and a heartbeat watchdog. Leaving the foreground tears them down. A trusted session can resume within the two-hour deadline. Disconnect and revocation clear the active run. A restarted process requires role selection again.

The [wire specification](STUDIO_PROTOCOL.md) describes the binary framing, signed challenges and JSON snapshot. Domain code validates private IPv4 endpoints, QR invitations, message sizes, sequence numbers, proof transcripts, deadlines and duplicate handling. Android adapters own NSD, route selection, TLS, Android Keystore keys and app-private trust records. LocalLan prefers a matching Wi-Fi Network for outbound sockets and supports a directly attached hotspot interface without rebinding the process. Discovery never establishes identity.

PairQr uses CameraX image analysis and local ZXing decoding while the scanner is open. It releases its camera on disposal. No camera or microphone permission is needed to enter the details manually. The v1 link publishes a local recording flag. Control requests in v2 go through the session and camera adapter described above. An incoming snapshot stays in memory until the user accepts it on the pairing screen. PromptModel then saves a local copy through the Phase 04 repository. The connection strip is outside the video surface.

## Phase 04 · Local script library

Room schema 3 extends scripts with nullable encrypted metadata, last-use time and deletion time. The 2→3 migration preserves title and body ciphertext and existing revision timestamps. Version 1 upgrades chain through the existing encryption migration. The metadata blob uses the existing Keystore-backed field protection with its own field identity. It contains folder, category, favorite and ordered chapter names and text offsets. Folders and categories are flat labels. ScriptLibrary reads on IO, searches decrypted rows locally and returns listing summaries. There is no plaintext search index.

PromptModel serializes draft writes, waits for them before switching documents and checkpoints on lifecycle changes. Debounce is 450 ms. A duplicate receives a new identifier and separate progress. Soft deletion preserves the original revision and DataStore position. Permanent removal cascades to session links and clears the checkpoint. Chapter offsets track edits using the common prefix and suffix. Both reader modes translate the selected offset into a word position.

The writer exposes the active MediaStore URI as a session key. On entering Recording the combined UI asynchronously associates that key with the script ID and revision in session_scripts. Script I/O never gates camera capture. The table has no dependency on camera or preview types.

The editor uses OpenDocument and CreateDocument. An incoming ACTION_SEND waits for confirmation in the editor. ScriptDocuments reads bounded streams on IO, decodes UTF-8, streams DOCX ZIP entries through size checks and parses WordprocessingML with XML declarations for external entities rejected. Android 15+ PdfRenderer reads native text from a temporary private file cleaned in a finally block. Imports create new scripts. Exports contain only UTF-8 body text.

## Boundaries

### Phase 03 · Teleprompter

The activity lazily obtains PromptModel through the existing application factory. Opening Scripts, Camera and Teleprompter or Standalone Teleprompter loads the local selection. Professional Camera and Home do not load script text. The existing Room DAO encrypts the title and body and now supports listing IDs and deleting a selected script. Script text stays out of navigation arguments, diagnostic messages, preferences and saved UI state. The editor only reads the clipboard after an explicit Paste action. Draft writes are debounced and serialized with selection changes. PromptStore uses DataStore for three style slots, the current style, selected ID and a word checkpoint bound to each script revision. A body edit restarts reading. Pause, exit and periodic checkpoints preserve progress. No Room migration is required.

ScriptWords uses word boundaries and ReadingClock accumulates elapsed monotonic time in fractional words. LineMap interpolates between measured line centers and maps a manual drag back to the word timeline. Layout changes rebuild a StaticLayout on a worker dispatcher. A clipped Compose canvas draws text with a contrasting outline, a highlighted line and optional guide. Horizontal and vertical transforms apply only to this canvas. The overlay uses fractional coordinates bounded by the available pane. An Android Choreographer callback updates the drawing state while the clock is advancing. Only coarse percentage updates are observed by the controls.

The combined route consumes the existing capture stage in one direction. Waiting for countdown or encoder startup pauses rehearsal. Entering Recording starts the clock, Finalizing and Idle pause it. Manual prompt pauses do not affect the recorder. The camera engine, encoder surface and MediaStore pipeline receive no script, view or prompt state. A foreground lifecycle effect owns window brightness, screen wake and keyboard controls, then restores them on pause or disposal. Standalone mode never creates the camera engine.

```text
:app    CueLens application → MainActivity → CueApp / Navigation Compose → feature
          │                     │                       │
          │                     └── AppModel ← events ──┘
          │                          │
          ├── data adapters ─────────┤
          └── engine adapters ───────┤
                                     ▼
:domain                 preferences, access, recording policy, framing and reading timeline
```

The JVM module `:domain` has no Android or UI dependencies. It defines appearance keys, permission decisions and the ports that the state owner consumes. Only `:app` depends on `:domain`. Inside `:app`, Kotlin packages separate these responsibilities.

| Owner | Responsibility |
| --- | --- |
| CueLens | Application-scoped Room database and a ViewModel factory with explicit constructor injection |
| MainActivity | Edge-to-edge window, system icon contrast, lifecycle, permission host and WindowManager folding observations |
| CueApp | Single navigation host, home start destination, seven named routes, standard Back and duplicate navigation guard |
| AppModel | Read-only StateFlow, user actions, independent jobs for local sources, retry and failure state |
| PromptModel | Script selection, edits, reader state, presets, checkpoints and persistence errors |
| core | Theme tokens, adaptive page, Activity Result permission handling and fixed diagnostic codes |
| data | Preferences DataStore, Room entity and DAO, database and domain adapters |
| engine | DeviceFiles, camera binding, orientation, recording, monitoring, publication and export |
| feature | Home, camera and teleprompter UI, script editor, settings and availability explanations |

The packages inside the app are organizational boundaries. Only the domain boundary is enforced by Gradle. The camera destination creates its engine after permission is granted. Home never initializes the camera. Speech following remains outside this phase.

## State and recovery

The activity collects state only while started. The ViewModel survives rotation. Navigation Compose owns the saved back stack, and DataStore restores appearance after process death. Window geometry and grants are rechecked independently of saved navigation. Home waits for the saved appearance before rendering, with a 750 ms fallback so a stalled load cannot permanently block navigation. Window tracking falls back to available width with a visible notice if its stream fails.

DataStore publishes theme changes. Room construction and collection are deferred to Settings. On resume, Settings starts collection and refreshes the free byte count immediately and every 15 seconds. Pausing stops these jobs. The database opens off the main thread. A failed read leaves unrelated streams operational. Errors are mapped to localized messages with individual retry actions. Failed theme writes retain the pending choice for retry during the ViewModel lifetime. Cancellation propagates. Device diagnostics accept only fixed event codes and require a local debug log tag. No scripts, filenames, URIs, exception messages or analytics payloads enter that interface.

## Local data and permissions

- Room v3 keeps IDs and timestamps queryable. Android Keystore provides the AES-GCM key for title, text and metadata, with independent platform-generated IVs and field/row binding. The public DAO encrypts on write and authenticates on read off the main thread. A transactional migration seals v1 text before swapping tables. Keep all exported schemas in `app/schemas`. No destructive migration fallback is configured.
- A single preferences DataStore named `settings` stores the stable appearance key. Missing values follow the system. An invalid key or DataStore corruption restores the device default with a visible notice until a new selection is persisted. Other IO errors remain retryable.
- DeviceFiles accepts document-provider content URIs and a caller-specified byte ceiling. It streams a bounded private copy through a temporary file, syncs and renames on success, and deletes copies by generated UUID. Providers enforce URI access. A future importer must validate MIME type and contents before parsing. Settings uses ACTION_OPEN_DOCUMENT with a local-only preference for a disposable text-file check, capped at 1 MiB. A mutex serializes staging and startup cleanup, which only targets temporary parts. A failed copy never publishes an incomplete destination. This does not parse or save scripts.
- Camera and microphone access remain optional. Declining sound still permits an explicit silent take. Local sockets require INTERNET. Network state supports interface selection and multicast supports NSD. Device Pairing explains and requests ACCESS_LOCAL_NETWORK on API 37+. There is no background service or broad storage grant.
- Backup is disabled and app files, preferences and databases are excluded from cloud backup and device transfer rules.

## Adaptive layout and future boundaries

Compact windows use a scrollable column. From 640 dp, paired groups share a header and form two columns with bounded width. All separating folds partition the window into safe rectangles. Up to two of the largest rectangles host independently scrollable groups. Single-section pages use the largest one. Typography follows font scale, controls have touch targets of at least 48 dp, and unavailability is expressed in text.

## Native capture

The camera screen owns CameraEngine, a lifecycle-scoped controller with a StateFlow. It receives the application context, navigation lifecycle, PreviewView and CaptureWriter. The writer owns no Activity or preview. It holds the recording strongly through the CameraX callback and can finish MediaStore work after the screen pauses. A process kill can still cut this work short.

1. CameraCatalog examines the CameraX provider on IO. For each front and rear ID, it reads Camera2 private stream sizes, frame durations, autofocus and CameraX exposure ranges. It probes the Android default encoder for each advertised video MIME and releases it. The diagnostics panel distinguishes installed encoders, raw stream data, validated options, runtime rejections and the current session.
2. VideoPolicy uses matching SDR quality, size, surface format, bitrate, rate and session checks. Regular sessions use the rate ranges returned for preview plus VideoCapture. A fixed range wins over a variable range at the same upper rate. Camera2 frame duration and published performance points can rule out a pairing. Unreported performance points limit automatic selection to 30 fps or below. Hardware and confirmed throughput come first, then resolution, proximity to 30 fps and AVC for ties. The UI displays the selected combination. Only automatic selection can try another profile on a bind failure.
3. CameraX binds Preview and VideoCapture to the same lifecycle and lens. PreviewView owns a dedicated viewfinder surface. Recorder uses its own codec input and muxes video and optional AAC. There is no UI frame source. Tap coordinates go through PreviewView’s metering point factory, zoom uses the bound camera range. Capture rotation stays fixed while the viewfinder follows the display. A separate dark control layout moves beside the preview in wide windows and stays in the largest usable pane on a separating fold.
4. A main-thread Take serializes Idle, Countdown, Starting, Recording, Paused and Finalizing. A monotonic deadline drives countdown. CameraX statistics drive elapsed time and signal microphone interruptions. Back stops an active take. An activity lifecycle pause stops capture and unbinds only the owned session. A video pause retains it. Storage and thermal checks run before recording and every second during capture. The low-space warning covers the last estimated minute above a reserve of at least 64 MiB or ten seconds of target data. The descriptor also has a file-size limit.
5. MovieStore creates a unique pending MP4 on the primary shared volume. The CameraX descriptor is duplicated on start. Finalize triggers an IO check for readable samples, dimensions, MIME and requested AAC. Empty rows are removed. Playable video with a discrepancy is published with a warning. Unverified nonempty data stays pending. A failed publish can be retried in the same screen. For clips of at least two seconds with frame-count metadata, throughput below 90% of the lower target excludes that mode from later automatic choices for 24 hours. It remains manually selectable with a warning.

## Phase 01 reliability changes

- DataStore keeps the timestamp of a missed rate per camera, encoder, dimensions, codec, rate range and bitrate. A successful measured retest clears the entry. Missing frame-count metadata triggers a bounded sample scan over at most ten seconds or 1,200 intervals. The diagnostics panel reports the latest measured rate when known.
- The storage budget uses the higher of the target payload and measured average after three seconds, plus 2% headroom. A muted microphone blocks audio starts. CameraX amplitude and audio state drive separate silence and interruption warnings. A difference over 50 ms in track start or end times flags a playback check. No waveform is stored. Unplugged battery warnings start at 10% and capture stops at 2%.
- The orientation sensor chooses video rotation before capture, with a dead band near diagonals and display rotation as fallback. The preview stays aligned with the display. Mismatched framing is flagged. Tap focus ignores letterboxing and releases failed metering.
- Opening Professional Camera checks pending MediaStore videos by owner, primary volume, CueLens folder and generated filename. A process-wide claim set protects active writes and concurrent recovery. After process loss, a readable video with a decodable frame can be published. An empty row is removed. A damaged video stays pending. The user can preserve its bytes in Downloads without changing the source. This operation requires space for a second copy.

VideoMode, VideoPolicy, space thresholds and Take are Android-independent. Future native implementations can reuse those rules without binding platform surfaces to Compose, Android permissions or Room.

## Phase 02 · Framing and original media

CameraEngine passes the physical quarter turn, or the display rotation when unavailable, to VideoCapture. The bound CameraInfo supplies the sensor-relative correction for each lens. The domain Framing combines buffer size with that correction. At the shutter the writer retains this expectation through countdown and finalization. Sensor and display changes continue to update the preview, but the video target remains fixed until Idle. The Activity handles normal orientation configuration changes without replacing the recorder.

The shared CameraX viewport uses the selected video aspect in natural display coordinates. A reduced video crop fails the full-resolution check. A fallback session can retain the original resolution with an explicit edge warning. A centered Compose box fits the display-oriented video aspect inside the available camera pane. PreviewView fills this box by uniformly center-cropping excess preview pixels. Focus taps use local coordinates inside that box. Front preview mirroring can be reversed at the view layer, with horizontal tap compensation. VideoCapture explicitly disables mirroring.

MovieStore inspects track samples with MediaExtractor before publication. It attaches the actual coded dimensions, rotation, presentation size, duration, MIME, measured rate, AAC presence and byte count to the last published take. An unexpected orientation raises a warning while preserving the clip. CameraX may write rotated pixels, a track matrix, or both. The application never captures a window or renders controls into the encoder.

Stop publishes the original MP4 directly. GalleryExport handles an optional second copy on IO, checks available space, streams bytes with progress, syncs and verifies length before clearing IS_PENDING. The Exports subfolder isolates incomplete copies from recording recovery. Cancellation before commit or a write error triggers cleanup of only the pending destination. Opening and sharing use a single content URI with temporary read access. No new storage permissions, transcoder or network dependency are involved.
