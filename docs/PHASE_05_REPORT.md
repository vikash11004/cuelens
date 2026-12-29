# Phase 05 · Secure offline connectivity

CueLens 0.5.0 (8) targets API 37 with minimum API 29. Install the same debug APK on both devices. The [setup and install instructions](../README.md#build-and-run-on-windows), [two-device walkthrough](TESTING.md#phase-05-two-device-pairing), [wire protocol](STUDIO_PROTOCOL.md) and [physical acceptance matrix](DEVICE_TEST_MATRIX.md) cover this release.

## Design and scope

- Choose camera or teleprompter on either device. The camera advertises an Android NSD service and displays a QR invitation. Scanning uses CameraX and [ZXing Core 3.6.0](https://github.com/zxing/zxing/releases/tag/zxing-3.6.0), pinned in the version catalog and both app runtime locks. Manual entry is available without scanner access.
- TCP and TLS 1.3 carry framed messages. An operator-verified camera public-key fingerprint establishes the certificate trust anchor. The reader signs a fresh camera challenge with a Keystore key. The camera requires local approval before trusting a new identity. Codes last two minutes with five attempts and one redemption. A session lasts at most two hours. No server, online model or external identity service is needed.
- [Android 17 local network access](https://developer.android.com/reference/android/net/nsd/NsdManager) is requested from Device Pairing. INTERNET is a platform socket permission. The app uses local network state and multicast for discovery. There are no remote service URLs, third-party analytics or cloud accounts.
- The connected screens report role, peer identity, heartbeat latency, lost connections, reconnect state and camera recording status. Either peer can offer a script copy with chapters and reading configuration. Operators decide whether to save. Disconnect ends the local session. Forget clears incoming and outgoing peer trust on this installation.
- Wi-Fi Direct is a future network adapter. No remote preview, video transfer, remote camera commands or later phase work was added.

## Executed verification

- The offline debug and instrumentation builds succeeded. Android's APK signer verified the debug APK using signature scheme v2. Package inspection confirmed `app.cuelens`, version 0.5.0 (8), min SDK 29 and target SDK 37. The tested debug APK has SHA-256 `EBA42F7A6F4365C2DEB0C7668F4B4354AA4C89BE64BCF6976302B49CF98C695B`.
- The minified release APK and AAB built offline. Distribution signing was not configured. Debug lint returned zero errors and one `UseKtx` suggestion. Trust storage checks the Boolean disk commit result so it can report failed writes and revocations. The suggested KTX helper returns Unit. The `CustomX509TrustManager` lint exception is scoped to the pin-checking TLS client factory and covered by a wrong-pin handshake test.
- All 45 JVM tests passed, including six protocol tests covering subnet boundaries, identity proofs, invitation validation and expiration, retry timing, serialization, malformed frames and duplicates.
- The API 37 emulator passed 26 existing Android tests and four single-installation studio tests. These exercised QR encoding and decoding, snapshot limits and receipts, saving a separate script with chapters, device preferences, Android Keystore, TLS 1.3, incorrect pins, unauthorized readers, approved transfer, reconnect and revocation. The two-installation test has a separate launch argument and is counted separately.
- Two API 37 emulator installations on shared virtual Wi-Fi passed in both role directions. Each reader discovered the advertised endpoint by mDNS. Both sides acknowledged a transfer with different reading speeds. After a reader background and foreground cycle, both resumed the session and the reader saw the camera status update. One back-to-back role swap failed to launch the second instrumentation process. The reverse run passed after a clean test restart. The helper now waits between runs and records launcher errors separately.
- A separate opt-in recording test on one emulator disconnected a second local reader identity during a 9:16 take. Recording continued, the prompt advanced after rotation and the MP4 finalized. Video samples excluded the test overlay marker, the audio track was present and the exported copy matched the original. The inputs were synthetic. This does not measure microphone synchronization or prove sustained hardware performance.
- Device Pairing, the role screens, QR display and CameraX scanner acquisition and release were checked on the emulator. Testing a physical scan, completing the manual form between phones, using a hotspot without WAN, changing IP addresses and interrupting real radios remain open. Session expiration was checked at the policy boundary without a two-hour soak. Independent security review and iOS interoperability remain open.

## Repeating the tests

Use the SDK variables from the README. Run the following with dependencies cached.

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :domain:test :app:testDebugUnitTest --offline --max-workers=2
.\gradlew.bat :app:lintDebug :app:assembleRelease :app:bundleRelease --offline --max-workers=2
```

For the automated two-installation check start two independent disposable API 37 emulators on shared virtual Wi-Fi. Use the serials reported by ADB. These tests use synthetic script data and disposable identities. Do not run them against a personal installation.

```powershell
adb devices -l
$camera = Read-Host "Camera emulator serial"
$reader = Read-Host "Reader emulator serial"
foreach ($device in @($camera, $reader)) {
    adb -s $device install -r app/build/outputs/apk/debug/app-debug.apk
    adb -s $device install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
    adb -s $device shell pm grant app.cuelens android.permission.ACCESS_LOCAL_NETWORK
}
.\tools\Test-Studio.ps1 -Camera $camera -Reader $reader
.\tools\Test-Studio.ps1 -Camera $reader -Reader $camera
```

The helper substitutes a private debug-only exchange of the short-lived invitation and reader fingerprint for the human scan and comparison. Discovery is checked separately. Normal authentication, approval decision, heartbeat, configuration transfer and reconnection use the production link. ADB does not forward the connection. A physical QR, user approval, hardware hotspot and OEM lifecycle test remain necessary.
