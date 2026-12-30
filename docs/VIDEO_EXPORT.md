# vena 0.6.3 · Recording library and video export

## Workflow

Open **Media Library** or tap **Last take · Export** after saving. The library reads published local recordings and exports from the two app-owned MediaStore folders. Search filenames or generated date labels. Filter takes and exports or sort by newest, longest or largest.

- **Play** and **Share** open the original selection in Android. **Rename** changes its display name while retaining its URI. Delete requires confirmation and permanently removes only the selected file.
- **Retake** keeps the existing video. Check the camera and tap Record when ready. From Last take, the camera keeps the current setup and resets the prompt. From the library, choose Pro Camera or the current version of a linked script if it is still available. Old recordings do not store every camera setting.
- Leave **Original**, full resolution and 100% zoom for an unchanged MP4. A matching aspect and resolution also skip encoding. The original is already in the gallery. Save gallery copy creates an additional file.
- Select **9:16** for vertical or **16:9** for horizontal. **1:1** and **4:5** are also available. A center crop fills the chosen canvas. The still preview shows the area retained. Framing can cut off edge content. Use zoom if a source already contains padding. Resolution choices limit the shorter side when the source supports them.
- Changed framing or resolution creates a separate H.264 MP4. Keep the app open. The renderer may retry with software codecs. It checks the resulting display dimensions and audio track presence before publishing. Use **Share export** to send the result. Cancel stops processing before publication. An already published file remains in the library.

## Manual checks

1. Install with `adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk`. Record a short take in both orientations on each lens with a colorful scene extending beyond the edges. Repeat with sound off and on.
2. From Last take inspect dimensions, export unchanged, and compare file hashes. Check upright playback and the absence of UI. Compare the actual decoded pixels with the player's viewport. A mismatched screen can display margins around an unpadded file.
3. Open a take in Media Library. Choose the opposite orientation, then try square, 4:5 and zoom. Check preview framing before saving. Inspect decoded frames at the start, middle and end. Verify audio, duration and lip sync. Confirm Share export sends the new copy.
4. Rename a take, leave and reopen the library, search for its new name and verify playback. Try a duplicate or invalid name. Retake, check settings, record and confirm both files remain. Repeat with a linked script. Cancel deletion once, then delete a disposable export and confirm its source remains.
5. Cancel a longer render, retry, test low space, background the app, and rotate in both the camera and library flows. Verify no partial publication. Test on tablets, small phones and a separating fold.

## Automated coverage

`ExportPlanTest` checks rotation-aware geometry, aspect selection, bounds and naming. `ExportDeviceTest` uses two small H.264 clips with a green image inside a black border and silent AAC. One uses a 90° MP4 rotation matrix. Tests compare original bytes, check the audio track, decode three timestamps, inspect every edge pixel and delete an export independently. `LibraryJourneyTest` exercises rename and retake navigation with a disposable recording.

## Results for build 12

- The debug app, instrumentation APK, unsigned release APK and release bundle built. Debug signature verification passed. Lint found zero errors and one existing UseKtx advisory in the trust store.
- 56 JVM tests and 28 standard API 37 emulator tests passed. Separate runs passed the rename and retake journey, four export and cleanup tests, the applicable single-installation studio checks and synthetic recording with rotation and a connection interruption. The two-phone journey was not repeated.
- The emulator's default AVC decoder failed on the bordered fixtures. The software retry completed. Landscape, portrait and square crops at 125% zoom passed the decoded edge checks. Source and direct-copy bytes matched.
- A manual library export converted a 720 × 1280 upright synthetic take into a 704 × 396 landscape copy. MediaStore reported 6,174 ms for both. FFmpeg decoded the H.264 and AAC streams using the source time base. All 80 frames passed an outer-edge scan for solid black rows and columns. These checks cover synthetic footage only.

## Limits

No player can fill every possible screen shape with a single unchanged frame while preserving every edge. vena adds no padding to its crop presets. Full-frame copies preserve existing pixels, including pre-existing black borders. The zoom adjustment is manual and centered. The preview shows one frame. Check other parts of the video for subject movement. A third-party viewer or sharing service controls its own display and compression.

Requires room for a working file and a gallery copy. Long jobs can be interrupted by Android. The app keeps original footage even when an encoder cannot satisfy the selected size. Device-specific performance, audio sync and external app behavior require the physical checks above.
