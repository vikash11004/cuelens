# Known limitations · Phase 05

## Local pairing · 0.5.0

- One camera and one reader per session, with one saved peer per role. Replacing a trusted peer requires new approval. Forget removes the local trust entries. Disconnect both devices and forget on each to remove trust in both directions. Clearing app data or reinstalling can change the identity.
- Both devices need an attached private IPv4 LAN. Enable or join the hotspot in Android settings. IPv6-only networks, isolated clients, restricted work profiles and vendor hotspot firewalls can block discovery or transport. Manual entry helps when multicast is blocked. It cannot override network isolation. Wi-Fi Direct is an optional design extension only.
- Keep both apps foregrounded. Backgrounding closes the sockets and cancels unapproved invitations. Temporary loss prompts automatic redial within the active session. A new address or port can require a fresh scan when mDNS is unavailable. The quality indicator measures heartbeat round-trip time, independent of Wi-Fi signal bars.
- Script synchronization is an explicit exchange of the selected text, chapters and reader style. Only the latest incoming offer is held in memory. Delivery means receipt by the peer app. Saving creates a new local copy. There is no continuous collaborative editing, automatic overwrite, progress mirroring, remote shutter, preview streaming or movie transfer.
- Phone hardware, live QR optics, OEM hotspot behavior, sustained recording during radio loss and interoperability with an independent iOS implementation have no physical sign-off. Security tests cover specific cases. Independent protocol and release security reviews remain open.

## Local scripts · 0.4.0

- Files must be at most 8 MiB and produce at most 100,000 UTF-16 units. TXT uses strict UTF-8. DOCX supports ordinary WordprocessingML body text, paragraph breaks, tabs and line breaks. Up to 512 ZIP entries and 16 MiB total expanded data are allowed. Password protection, layout fidelity, headers, images, macros and embedded attachments are outside the importer.
- PDF text extraction uses [PdfRenderer.Page.getTextContents](https://developer.android.com/reference/android/graphics/pdf/PdfRenderer.Page#getTextContents()) on API 35 and above. Use TXT or paste on earlier versions. Maximum 150 pages. Scans without text return a specific notice. Mixed PDFs yield available text only. Check reading order and column breaks. No OCR or online conversion.
- One folder and one category per script, each up to 80 UTF-16 units. Matching names group scripts. Empty groups disappear. Each script supports 250 chapter anchors with names up to 100 units. Replacing a whole passage can move anchors within it to the start of the edit. Review chapters after large rewrites.
- Library searches decrypt candidate rows on device. Large libraries can take longer to search. Trash is retained until explicitly purged. Session links store script identity and revision against the capture URI. They do not archive historical text or track subsequent external movie deletion.
- Android shares support one plain text or compatible content URI at a time. In an active reader or camera the request waits until the editor or Home is reached. The system picker can include third-party providers. Choose device storage to keep exported plaintext local. Exported copies and clipboard data are outside CueLens protection.

## Teleprompter · 0.3.0

- The editor accepts up to 100,000 UTF-16 units per script body and 160 per title. Word counts use local language boundaries. Punctuation, long unbroken text and scripts without word spaces can affect timing. The guide follows measured lines. The last line stays in place until its speaking time expires.
- The app stores three numbered presets shared across both reading modes. Position follows the saved script revision. Changing the body resets it. Sudden process loss can lose an edit still awaiting autosave or progress since the last checkpoint (normally five seconds while reading). The clipboard and keyboard are controlled by Android and the selected keyboard provider.
- Volume controls require opt-in. A Bluetooth remote must be paired in Android and deliver a recognized key to the foreground reader. Android or another media app may intercept media keys. No proprietary remote protocols, background controls or speech following are included.
- The overlay stays inside the available viewfinder pane. Extreme type sizes and small windows can clip lines. Adjust type, margins, guide and overlay size to suit the device. Swipe the control row horizontally when space is tight.
- Physical camera throughput with the overlay, thermal behavior, bright sunlight readability, hardware brightness limits, Bluetooth key routing and actual tablet or folding displays still need the [device checks](DEVICE_TEST_MATRIX.md). Synthetic video cannot qualify these conditions.

## Orientation and export · 0.2.0

- The [device matrix](DEVICE_TEST_MATRIX.md) has no physical sign-off. Android 17 emulation showed variable frame rates and some audio boundary discrepancies. Google Photos on that emulator failed playback of both CameraX files and a separately generated H.264/AAC control. Android 10 Gallery played all four final clips and FFmpeg decoded them. Real gallery, player, share receiver and microphone checks remain necessary.
- HD and higher use the full native 16:9 stream with its playback transform. Some players ignore MP4 rotation. SD retains the actual sensor stream ratio. In a mismatched window, margins outside the viewfinder or player content do not form part of the file. If a common sensor viewport would cost recording pixels the app warns about possible differences at the preview edges.
- The front preview can be mirrored independently. Files are always unmirrored. The lock preserves one orientation from shutter through finalization. Turning the phone changes how the scene appears inside the locked frame. No horizon correction is applied. The API 29 front landscape test pattern looked inverted relative to the rear despite matching the requested 180° transform. Physical upright text verification is pending.
- Last take is scoped to the current camera screen. Originals remain in Movies/CueLens. A second gallery copy needs equivalent storage plus a reserve. Interrupted copies may stay pending until Android expires them after process death. A receiving app may recompress a shared video. Background jobs, custom crop, format conversion and editable exports remain outside Phase 02.

## Recording · 0.1.1

See [Phase 01 follow-up](PHASE_01_HARDENING.md) and [physical testing](TESTING.md#phase-01-physical-camera-checklist).

- **Hardware evidence.** Emulators exercise the MP4 path using synthetic cameras. A physical device is still needed to qualify hardware acceleration, HEVC, Full HD, QHD, 4K, high frame rates, actual focus and zoom, long sessions, microphone quality and acoustic sync. No phone was connected.
- **Encoder choice.** CameraX 1.7.0 Recorder chooses the default encoder by MIME. Diagnostics identify defaults separately from installed alternatives. There is no public named encoder override in this pipeline. Only validated regular SDR sessions are available. Software fallback is explicitly labeled AVC up to 720p30. Checked SD options extend compatibility below HD. Preview alone remains available if no recording mode passes. High-speed sessions, HDR and manual bitrate selection remain outside this phase.
- **Throughput.** Performance points and historical results cannot guarantee load or temperature. A measured miss removes the specific mode from automatic choices for 24 hours or until a successful measured retest. The active selection remains visible for manual use. Very short or unreadable clips may lack reliable measurements. A fallback scan samples up to 1,200 intervals or ten seconds. Capacity estimates include 2% headroom and observed data rate, but variable bitrate and competing storage writes can change actual consumption.
- **Audio.** The app checks Android mute, CameraX audio state, sustained zero amplitude and track boundaries. Quiet surroundings can also trigger a warning. Playback and a physical clap test remain necessary to verify lip sync and drift.
- **Interruption.** Recording is foreground only. Opening Professional Camera retries eligible pending rows, including after process loss. Android can expire pending files before recovery runs. An MP4 missing its index may be impossible to decode. Saving a raw copy in Downloads preserves bytes for possible repair and requires extra space. The original stays pending and may be offered again. Published movies and chosen raw copies are shared local media outside the encrypted script database.
- **Orientation and framing.** Sensor orientation at the start of a take overrides a locked display when available. The display is the fallback. Vendor crop differences, natural tablet orientation, separating folds and physical rotation still require checks. Preview aspect mismatches produce a warning.
- In-app media browsing, device pairing and transfers remain future work.

## Foundation history

See [test evidence and measurements](PHASE_00_HARDENING.md). This review covers the foundation build 0.0.2.

## Remaining validation and risks

- **Startup.** All 20 repeat launches completed without an ADB timeout. API 37 debug launches remain slow at 5.795–7.589 seconds. The optimized build measured 1.201–1.981 seconds on that emulator. Initial display can precede full Home rendering. The old extreme delays have no proven single root cause. Performance under real device load and the reference-device target remain open.
- **Device coverage.** API 29 and 37 emulator tests passed. Real fold hardware, intervening Android versions, manufacturer-specific behavior and spoken TalkBack navigation need independent checks. Synthetic fold bounds and semantic assertions cover only part of this.
- **Data recovery.** Invalid or corrupt theme preferences fall back to the system theme and explain the reset. The previous choice cannot always be recovered. On a stalled preference load, the system theme may still appear after 750 ms. The OS launch window follows the device theme. No general repair of damaged Room databases or lost Keystore keys is claimed.
- **Storage and privacy.** Script title and content are protected at the field level. IDs, timestamps and appearance remain readable inside the app sandbox. This is not whole-database encryption. Legacy SQLite pages may retain old data. The temporary file check uses app-private staging. A killed process can leave a partial file until cleanup runs. Provider stalls, full-volume failures, actual power interruption and OEM document providers still need broader testing.
- **Distribution.** Optimized release packaging is verified. Production signing requires owner-controlled credentials. Store publication and independent security review have not occurred. Hindi and Spanish strings have smoke coverage, with native-language review outstanding.

No analytics or remote logging service is required.
