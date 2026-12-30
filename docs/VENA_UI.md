# vena · Android interface update 0.6.2

Build 11 updates the presentation through Phase 06. Existing installations can upgrade with the same signing key. The launcher and translated interface use the name vena. Shared media paths, application ID, internal keys and discovery identifiers retain CueLens for compatibility.

## Experience

- A crescent and two points of light identify the app. The adaptive launcher uses a radial glow and a separate monochrome layer. The studio artwork is a bundled illustration of moonlight on a mountain lake.
- Open studio starts the combined flow. Pro Camera and Teleprompter open independently. When a script is required and empty, the app opens the writing surface first. The workspace links to scripts, pairing and media availability.
- A short landscape window uses compact mode controls. Portrait tablets use a centered reading width. Wide landscape windows split modes and workspace. Existing hinge handling splits separating displays.
- Inter ships under the SIL Open Font License in the APK. Glass effects use tinted native surfaces, edge highlights and diffuse lighting. The camera and prompt controls keep a dark background. Android supplies system dialogs.
- Returning from a mode opened by pairing takes the user back to pairing. Script writing, paste and counts share a panel. Delete sits away from launch controls and requires confirmation.

## Manual checks

1. Build with `.\gradlew.bat :app:assembleDebug`. Run `adb devices` and install with `adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk` using the intended device serial.
2. Check the launcher name and icon. Launch with camera permissions ungranted. Confirm the three modes and workspace rows. Pro Camera should explain camera access before requesting permission.
3. Choose Settings with the sliders button. Try all appearance options and relaunch. Check status bar contrast, larger text, TalkBack labels and scroll reachability.
4. Open Scripts. Create a script, paste text, close the keyboard and check autosave. Launch both reader and recording modes. Verify controls after turning the device. Check an exported clip for clean camera footage.
5. Open Device Pairing on two devices. Follow the [two-phone procedure](TESTING.md#phase-06-dual-device-recording), return to pairing from each mode and check local stop and disconnect.
6. Repeat with opposite orientations, a tablet in both orientations, split screen and a separating fold. Verify that narrow windows can scroll and no controls cross the hinge. Check Hindi and Spanish at large font sizes.

## Verification

- 53 JVM tests and 28 standard Android instrumentation tests passed. The new navigation test checks the lowercase label, each home destination, the studio call to action and return navigation.
- On a dedicated API 37 emulator, five applicable studio tests ran. The two-installation case requires separate roles and was skipped in this run. A synthetic capture with the teleprompter, rotation and connection interruption passed. No microphone or lens quality inference follows from synthetic media.
- Reviewed the home screen at 400 × 870 dp and 870 × 400 dp, plus tablet-sized 800 × 1200 dp and 1200 × 800 dp viewports. Also checked the dark phone theme and the empty script editor. Changes after the initial review included compact mode shortcuts in landscape, a portrait tablet layout and smoother shadows.
- The emulator run preceded removal of three unused resources. After cleanup the debug APK, instrumentation APK, unsigned release APK and release bundle built successfully. The final debug APK passed APK Signature Scheme v2 verification. Lint reported zero errors and one existing UseKtx advisory where the trust store checks the commit result. The package label is vena and the application ID remains app.cuelens. SHA-256 is `929455691F64236DF8F097C95806DF92B04199047B8B928053FE16DAE47B4056`.

Physical hardware, independent accessibility review and native-language review remain pending. See the [device matrix](DEVICE_TEST_MATRIX.md) and [remaining constraints](KNOWN_LIMITATIONS.md).
