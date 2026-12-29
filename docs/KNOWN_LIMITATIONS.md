# Known limitations · Phase 01

## Recording

- Only the API 37 emulator has exercised the new pipeline. Hardware acceleration, HEVC, QHD, Full HD, 4K, higher frame rates, microphone quality, sustained load and acoustic synchronization need [physical testing](TESTING.md#phase-01-physical-camera-checklist). The Android 10 emulator evidence below predates recording.
- Supported options are regular SDR sessions for the default encoder Android chooses by MIME. Hardware encoders installed alongside a software default are not selectable by name. If the only usable encoder is software, AVC up to 720p30 is explicitly labeled. Devices without a checked HD or better combination can still preview if the camera opens. High-speed sessions, HDR and manual bitrate selection are outside this phase.
- Session checks and performance points cannot predict sustained device load. The emulator missed its 30 fps target. A warning depends on readable frame-count and duration metadata and clips of at least two seconds. Missed targets stay out of automatic selection until the camera screen closes. A previous selection stays visible for manual use. Camera zoom and tap focus depend on the active hardware. The virtual camera rejected one focus attempt.
- Video and audio bitrate settings are targets. Size estimates exclude container overhead. A disabled microphone or privacy switch can produce silent samples even when a valid audio track exists. CameraX handles timestamps. Track presence or duration cannot establish acoustic synchronization.
- Capture runs only in the foreground. Pausing requests stop. A hard process kill, storage removal, writer crash or power failure can prevent finalization. Unverified nonempty MP4s remain pending under Android’s retention rules. Publication retry is in-session and there is no damaged-container repair or crash recovery guarantee. Published movies are shared media visible to authorized gallery apps. They are outside the private script database.
- Orientation is taken from the display at the start of a take. Device rotation lock, fold changes and vendor crop differences need testing. A 16:9 preview is preferred. CameraX can negotiate a different preview aspect on restricted hardware.
- Teleprompting, script editing, in-app media browsing, pairing, transfers and export remain future work.

## Foundation history

See [test evidence and measurements](PHASE_00_HARDENING.md). This review covers the foundation build 0.0.2.

## Remaining validation and risks

- **Startup.** All 20 repeat launches completed without an ADB timeout. API 37 debug launches remain slow at 5.795–7.589 seconds. The optimized build measured 1.201–1.981 seconds on that emulator. Initial display can precede full Home rendering. The old extreme delays have no proven single root cause. Performance under real device load and the reference-device target remain open.
- **Device coverage.** API 29 and 37 emulator tests passed. Real fold hardware, intervening Android versions, manufacturer-specific behavior and spoken TalkBack navigation need independent checks. Synthetic fold bounds and semantic assertions cover only part of this.
- **Data recovery.** Invalid or corrupt theme preferences fall back to the system theme and explain the reset. The previous choice cannot always be recovered. On a stalled preference load, the system theme may still appear after 750 ms. The OS launch window follows the device theme. No general repair of damaged Room databases or lost Keystore keys is claimed.
- **Storage and privacy.** Script title and content are protected at the field level. IDs, timestamps and appearance remain readable inside the app sandbox. This is not whole-database encryption. Legacy SQLite pages may retain old data. The temporary file check uses app-private staging. A killed process can leave a partial file until cleanup runs. Provider stalls, full-volume failures, actual power interruption and OEM document providers still need broader testing.
- **Distribution.** Optimized release packaging is verified. Production signing requires owner-controlled credentials. Store publication and independent security review have not occurred. Hindi and Spanish strings have smoke coverage, with native-language review outstanding.

No analytics or remote logging service is required.
