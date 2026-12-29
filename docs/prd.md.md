# CueLens

# **CueLens - Product Requirements Document**

Working product name · Version 1.0 · December 2026

**Product vision:** A professional, privacy-first mobile recording studio that combines high-quality video capture, intelligent teleprompting, dual-device recording and effortless video export in a beautifully designed application.

The product should make recording a professional video as simple as opening a camera, reading a script and pressing record.

**Professional recording**

Maximum hardware-supported quality

**Intelligent teleprompter**

Natural, confident delivery

**Dual-device studio**

Two phones, one recording session

**Offline-first**

Private, local and independent

I am treating Android as the primary platform, iOS as a future platform, and CueLens as a temporary product name. The requirements below consolidate everything we discussed, with additional UI/UX, security, reliability and acceptance requirements needed to turn the concept into a production-ready application.

# **01. Product overview**

| Attribute | Description |
| --- | --- |
| Product name | CueLens (working title) |
| Product category | Professional camera and teleprompter |
| Primary platform | Android |
| Secondary platform | iOS |
| Application type | Native mobile application |
| Architecture | Offline-first, local processing |
| Internet requirement | None for core functionality |
| Account requirement | None |
| Target audience | Creators, students, educators, professionals |
| Development approach | Functional engine first, UI/UX refinement second |
| Core development cost | Target ₹0, excluding distribution and hardware |

## **1.1 Problem statement**

Existing camera and teleprompter applications frequently suffer from limitations such as:

- Unnecessary compression and reduced video quality.
- Black bars and incorrect export aspect ratios.
- Watermarks and subscription restrictions.
- Poorly positioned teleprompters that cause unnatural eye movement.
- Limited landscape recording support.
- Expensive physical teleprompter equipment.
- Cluttered interfaces and complicated export workflows.
- Mandatory internet connections for features that could operate locally.
- Limited control over recording hardware.

CueLens aims to solve these problems within a single application without sacrificing recording quality or usability.

## **1.2 Product principles**

| Principle | Requirement |
| --- | --- |
| Quality first | Never unnecessarily compromise recording quality |
| Privacy first | User recordings and scripts remain local by default |
| Simplicity | Common actions require minimal interaction |
| Orientation independence | Portrait and landscape receive equal attention |
| Hardware awareness | Only advertise settings supported by the device |
| User ownership | Users retain complete control over recordings |
| Reliability | Recording must survive non-critical feature failures |
| Beautiful by design | A refined interface without unnecessary decoration |

## **1.3 Target users**

| User | Primary use case |
| --- | --- |
| Content creators | Reels, Shorts and YouTube videos |
| Students | Project demonstrations and presentations |
| Educators | Recorded lectures and tutorials |
| Professionals | Product demos and business presentations |
| Job applicants | Video resumes and introduction videos |
| Journalists | Scripted reporting |
| Independent filmmakers | Controlled mobile video production |
| General users | High-quality everyday recording |

# **02. Application operating modes**

The application shall provide three primary operating modes.

**Mode 01 — Camera + Teleprompter**

Single-device recordingRecord videos while reading a customizable script displayed over the camera preview.

**Mode 02 — Professional Camera**

Standalone or remotely controlledRecord videos without a script overlay, with full access to supported professional camera controls.

**Mode 03 — Teleprompter**

Standalone or paired with another deviceDisplay scripts in a dedicated reading interface, with optional remote control over another phone's camera.

Users shall be able to switch between modes without losing saved scripts, presets or completed recordings.

# **03. Functional requirements**

Priority definitions used throughout this document:

| Priority | Meaning |
| --- | --- |
| P0 | Essential for the MVP |
| P1 | Required for the first feature-complete release |
| P2 | Advanced functionality |
| P3 | Future expansion |

## **FR-01 — Professional camera engine**

The camera engine shall prioritize native hardware access, recording stability and maximum supported video quality.

| ID | Requirement | Priority |
| --- | --- | --- |
| CAM-01 | Front and rear camera recording | P0 |
| CAM-02 | Main, ultrawide and telephoto lens selection | P1 |
| CAM-03 | Automatic camera capability detection | P0 |
| CAM-04 | 720p, 1080p, 1440p and 4K recording where supported | P0 |
| CAM-05 | Optional 8K recording on compatible devices | P2 |
| CAM-06 | 24, 25, 30, 50, 60 and 120 FPS where supported | P1 |
| CAM-07 | Manual ISO control | P1 |
| CAM-08 | Manual shutter speed | P1 |
| CAM-09 | Manual focus | P1 |
| CAM-10 | Tap-to-focus | P0 |
| CAM-11 | Autofocus and exposure locking | P1 |
| CAM-12 | Exposure compensation | P1 |
| CAM-13 | Manual white balance | P1 |
| CAM-14 | Optical and electronic stabilization where supported | P1 |
| CAM-15 | HDR video recording | P2 |
| CAM-16 | 10-bit video recording | P2 |
| CAM-17 | Custom video bitrate | P1 |
| CAM-18 | Hardware-accelerated video encoding | P0 |
| CAM-19 | Digital and optical zoom controls | P1 |
| CAM-20 | Flash and torch control | P1 |
| CAM-21 | Configurable recording countdown | P0 |
| CAM-22 | Composition grid and center guides | P1 |
| CAM-23 | Histogram | P2 |
| CAM-24 | Focus peaking | P2 |
| CAM-25 | Zebra exposure indicators | P2 |
| CAM-26 | Camera configuration presets | P1 |
| CAM-27 | Recording pause and resume | P1 |
| CAM-28 | Optional photo capture | P2 |
| CAM-29 | Recording duration and storage indicators | P0 |
| CAM-30 | Configurable front-camera mirroring | P1 |

### **Recording quality profiles**

| Profile | Resolution | FPS | Target bitrate |
| --- | --- | --- | --- |
| Storage Saver | 720p | 30 | 5 Mbps |
| Standard | 1080p | 30 | 16 Mbps |
| High Quality | 1080p | 60 | 30 Mbps |
| Cinematic | 4K | 24 | 50 Mbps |
| Ultra HD | 4K | 30 | 60 Mbps |
| Professional | 4K | 60 | 100 Mbps |
| Custom | User-defined | User-defined | User-defined |

These profiles are configurable targets. The application must validate every resolution, frame rate, codec and bitrate combination against actual device capabilities.

### **Acceptance criteria**

The camera must produce playable recordings with correct audio synchronization, resolution, orientation and frame rate. Unsupported settings must be disabled or clearly identified rather than silently substituted.

## **FR-02 — Orientation and aspect ratio management**

Portrait and landscape recording shall be equally supported across the application.

| ID | Requirement | Priority |
| --- | --- | --- |
| ORI-01 | Native portrait recording | P0 |
| ORI-02 | Native landscape recording | P0 |
| ORI-03 | Adaptive recording interface | P0 |
| ORI-04 | Adaptive teleprompter layout | P0 |
| ORI-05 | Orientation locking during recording | P0 |
| ORI-06 | Correct output orientation metadata | P0 |
| ORI-07 | Accurate aspect ratio preview | P0 |
| ORI-08 | Adjustable crop framing | P1 |
| ORI-09 | No unwanted black bars | P0 |
| ORI-10 | No stretching or distorted footage | P0 |
| ORI-11 | Dual-aspect-ratio output from a single recording | P2 |
| ORI-12 | Remember orientation-specific preferences | P1 |

### **Supported output formats**

Reels / Shorts

YouTube

Social posts

Square

Traditional

Cinematic

The application shall also support original recording dimensions. Non-native aspect ratios may require cropping or re-encoding; the application must disclose this before export.

## **FR-03 — Built-in teleprompter**

The teleprompter shall operate independently from the recording pipeline and must never appear in exported footage.

| ID | Requirement | Priority |
| --- | --- | --- |
| TEL-01 | Floating script overlay | P0 |
| TEL-02 | Dedicated full-screen teleprompter | P0 |
| TEL-03 | Automatic scrolling | P0 |
| TEL-04 | Adjustable scrolling speed | P0 |
| TEL-05 | Adjustable font size | P0 |
| TEL-06 | Multiple readable font options | P1 |
| TEL-07 | Adjustable text color | P1 |
| TEL-08 | Adjustable background color and opacity | P0 |
| TEL-09 | Draggable teleprompter position | P0 |
| TEL-10 | Resizable teleprompter window | P0 |
| TEL-11 | Current-line highlighting | P1 |
| TEL-12 | Adjustable line spacing | P1 |
| TEL-13 | Adjustable text margins and reading width | P1 |
| TEL-14 | Pause, resume and restart | P0 |
| TEL-15 | Manual scrolling | P0 |
| TEL-16 | Horizontal and vertical mirror modes | P1 |
| TEL-17 | Countdown before scrolling | P0 |
| TEL-18 | Synchronized recording and scrolling | P0 |
| TEL-19 | Bluetooth remote support | P1 |
| TEL-20 | Volume-button controls | P1 |
| TEL-21 | Camera-lens proximity positioning | P1 |
| TEL-22 | Reading progress indicator | P1 |
| TEL-23 | Estimated reading duration | P1 |
| TEL-24 | Voice-following scrolling | P1 |
| TEL-25 | Offline speech recognition | P1 |
| TEL-26 | Automatic pause when the speaker stops | P1 |
| TEL-27 | Resume from last reading position | P1 |
| TEL-28 | Script chapter navigation | P1 |
| TEL-29 | Adjustable reading guide | P1 |
| TEL-30 | Independent brightness control | P1 |

### **Interactive teleprompter design concept**

### **Teleprompter preview**

Interactive concept

PortraitLandscape

Start scrolling

Text size

20px

Reading speed

120 WPM

Background opacity

65%

- [ ]  
    
    Mirror text
    

Script

Every great idea begins with a simple thought.<br><br>Today, I want to share something I've been working on.<br><br>A better way to record, create and tell stories.<br><br>Let's get started.

Illustrative UI prototype. Scroll speed is simulated rather than precisely calibrated to spoken words.

### **Voice-following teleprompter**

Unlike traditional fixed-speed teleprompters, intelligent scrolling shall follow the user's spoken words.

The system should perform incremental speech recognition, match recognized words against the script, estimate the current reading position and adjust scrolling smoothly.

It must tolerate natural pauses, repeated words, minor deviations from the script and skipped sentences. If recognition becomes unreliable, the user shall be able to switch immediately to manual or fixed-speed scrolling.

## **FR-04 — Script management**

The application shall provide a local script library.

| ID | Requirement | Priority |
| --- | --- | --- |
| SCR-01 | Create, edit and delete scripts | P0 |
| SCR-02 | Paste text from clipboard | P0 |
| SCR-03 | Import TXT files | P0 |
| SCR-04 | Import PDF and DOCX text | P1 |
| SCR-05 | Automatic saving | P0 |
| SCR-06 | Script search | P1 |
| SCR-07 | Folders and categories | P1 |
| SCR-08 | Favorite scripts | P1 |
| SCR-09 | Recently used scripts | P1 |
| SCR-10 | Word and character count | P1 |
| SCR-11 | Estimated reading time | P1 |
| SCR-12 | Script duplication | P1 |
| SCR-13 | Script chapter creation | P1 |
| SCR-14 | Import through Android share menu | P1 |
| SCR-15 | Export scripts as text | P1 |
| SCR-16 | Synchronize scripts with paired devices | P0 |
| SCR-17 | Restore recently deleted scripts | P1 |
| SCR-18 | Associate scripts with recording sessions | P1 |

Scripts must remain available without internet access or account authentication.

## **FR-05 — Dual-device recording system**

This is a core product differentiator and shall be included in the MVP.

### **Device connectivity**

| ID | Requirement | Priority |
| --- | --- | --- |
| DUAL-01 | Assign camera and teleprompter device roles | P0 |
| DUAL-02 | Automatic local network discovery | P0 |
| DUAL-03 | Secure QR-code pairing | P0 |
| DUAL-04 | Manual pairing fallback | P0 |
| DUAL-05 | Local Wi-Fi connectivity | P0 |
| DUAL-06 | Mobile hotspot connectivity | P0 |
| DUAL-07 | Wi-Fi Direct support | P1 |
| DUAL-08 | Bluetooth remote control | P1 |
| DUAL-09 | Automatic reconnection | P0 |
| DUAL-10 | Connection strength indicator | P1 |
| DUAL-11 | Secure session authentication | P0 |
| DUAL-12 | Disconnect and revoke paired devices | P0 |

### **Remote recording controls**

| ID | Requirement | Priority |
| --- | --- | --- |
| REM-01 | Remote start and stop recording | P0 |
| REM-02 | Synchronized recording countdown | P0 |
| REM-03 | Remote pause and resume | P1 |
| REM-04 | Remote retake | P1 |
| REM-05 | Remote lens selection | P1 |
| REM-06 | Remote zoom | P1 |
| REM-07 | Remote focus | P1 |
| REM-08 | Remote exposure adjustment | P1 |
| REM-09 | Remote recording quality selection | P1 |
| REM-10 | Recording duration synchronization | P0 |
| REM-11 | Camera battery monitoring | P1 |
| REM-12 | Available storage monitoring | P1 |
| REM-13 | Camera temperature warnings | P1 |
| REM-14 | Remote audio-level monitoring | P1 |
| REM-15 | Low-latency live camera preview | P1 |
| REM-16 | Adjustable preview streaming quality | P1 |
| REM-17 | Wireless original-quality file transfer | P1 |
| REM-18 | Multi-device monitoring | P3 |

### **Connection failure behavior**

Recording shall never depend on the continued availability of the remote teleprompter.

If the connection is lost, the camera shall continue recording locally. The teleprompter shall display a clear disconnection warning, retain the script and attempt reconnection. Once reconnected, the devices shall reconcile their recording state without creating duplicate recordings or executing stale commands.

### **Supported physical configurations**

**Stacked devices**

Script immediately below the camera.

**Side-by-side**

Two smartphones mounted together.

**Reflective glass**

Traditional beam-splitter teleprompter.

**Tablet teleprompter**

Large scripts for distant recording.

## **FR-06 — Professional audio system**

Audio quality must receive the same attention as video quality.

| ID | Requirement | Priority |
| --- | --- | --- |
| AUD-01 | Built-in microphone recording | P0 |
| AUD-02 | External USB microphone support | P1 |
| AUD-03 | Bluetooth microphone support where available | P1 |
| AUD-04 | Audio input selection | P1 |
| AUD-05 | Real-time audio-level meters | P1 |
| AUD-06 | Audio clipping warnings | P1 |
| AUD-07 | Manual gain where supported | P2 |
| AUD-08 | Optional noise reduction | P2 |
| AUD-09 | Wind noise reduction where supported | P2 |
| AUD-10 | Mono and stereo recording options | P1 |
| AUD-11 | Configurable audio bitrate | P1 |
| AUD-12 | Audio-video synchronization | P0 |
| AUD-13 | Microphone mute | P1 |
| AUD-14 | External microphone disconnection warning | P1 |
| AUD-15 | Offline post-recording audio cleanup | P2 |
| AUD-16 | Audio monitoring through headphones where supported | P2 |

Recommended audio defaults are AAC, 48 kHz sampling and a configurable bitrate up to 320 kbps where supported.

Audio enhancement shall be optional. The application should not force aggressive processing onto original recordings.

## **FR-07 — Recording session management**

| ID | Requirement | Priority |
| --- | --- | --- |
| SES-01 | Create named recording sessions | P1 |
| SES-02 | Automatic session naming | P0 |
| SES-03 | Multiple takes per session | P1 |
| SES-04 | Retake without recreating settings | P1 |
| SES-05 | Review recorded takes | P1 |
| SES-06 | Mark preferred takes | P1 |
| SES-07 | Associate script chapters with clips | P1 |
| SES-08 | Save camera and teleprompter settings per session | P1 |
| SES-09 | Recover interrupted sessions where possible | P1 |
| SES-10 | Delete unwanted takes | P0 |
| SES-11 | Merge selected takes | P2 |
| SES-12 | Restore last script reading position | P1 |

Recording a long presentation should not require completing the entire script in a single take.

## **FR-08 — Built-in video editor**

The editor shall focus on essential post-production tools rather than competing with full-scale video editing software.

| ID | Requirement | Priority |
| --- | --- | --- |
| EDT-01 | Video playback and preview | P0 |
| EDT-02 | Trim video | P1 |
| EDT-03 | Split video | P1 |
| EDT-04 | Merge clips | P2 |
| EDT-05 | Crop video | P1 |
| EDT-06 | Change aspect ratio | P1 |
| EDT-07 | Rotate and flip | P1 |
| EDT-08 | Brightness adjustment | P2 |
| EDT-09 | Contrast adjustment | P2 |
| EDT-10 | Saturation adjustment | P2 |
| EDT-11 | Audio volume adjustment | P1 |
| EDT-12 | Remove audio | P1 |
| EDT-13 | Automatic subtitles | P2 |
| EDT-14 | Subtitle editing and styling | P2 |
| EDT-15 | Automatic silence detection | P2 |
| EDT-16 | Optional removal of silent portions | P2 |
| EDT-17 | Undo and redo | P1 |
| EDT-18 | Non-destructive editing | P1 |
| EDT-19 | Save editing drafts | P1 |
| EDT-20 | Export individual script chapters | P2 |

Original recordings must remain unchanged unless the user explicitly chooses to delete or replace them.

## **FR-09 — Export and sharing**

Export shall be fast, transparent and free from unnecessary processing.

| ID | Requirement | Priority |
| --- | --- | --- |
| EXP-01 | One-tap save to device gallery | P0 |
| EXP-02 | Direct Android share-sheet integration | P0 |
| EXP-03 | MP4 output | P0 |
| EXP-04 | H.264 encoding | P0 |
| EXP-05 | H.265 encoding where supported | P1 |
| EXP-06 | Original-quality export | P0 |
| EXP-07 | Avoid re-encoding unchanged footage | P0 |
| EXP-08 | Custom output resolution | P1 |
| EXP-09 | Custom output bitrate | P1 |
| EXP-10 | Custom aspect ratio | P1 |
| EXP-11 | Estimated export file size | P1 |
| EXP-12 | Export progress indicator | P0 |
| EXP-13 | Background export where permitted | P1 |
| EXP-14 | Cancel and retry export | P1 |
| EXP-15 | Custom filename | P1 |
| EXP-16 | No watermark | P0 |
| EXP-17 | No forced compression | P0 |
| EXP-18 | No unwanted black bars | P0 |
| EXP-19 | No teleprompter or interface elements in footage | P0 |
| EXP-20 | Batch export | P2 |
| EXP-21 | Social media export presets | P1 |
| EXP-22 | Original-quality transfer to paired devices | P1 |
| EXP-23 | Export metadata management | P1 |

### **Export quality choices**

### **Export video**

**Project presentation**

4K · 30 FPS · 02:34

**Original quality**

No re-encoding when no edits are applied.

**Custom export**

Choose resolution, bitrate, codec and aspect ratio.

**Social media optimized**

Platform-friendly dimensions and compression.

**Save to gallery**

Proposed export interface.

Exporting unchanged footage should normally involve a file copy, container remux or direct gallery registration, not a second video encoding operation.

## **FR-10 — Media library**

| ID | Requirement | Priority |
| --- | --- | --- |
| LIB-01 | View all recorded videos | P0 |
| LIB-02 | Thumbnail generation | P0 |
| LIB-03 | Sort by date, duration and size | P1 |
| LIB-04 | Search recordings | P1 |
| LIB-05 | Group videos by session | P1 |
| LIB-06 | Favorite recordings | P1 |
| LIB-07 | Rename recordings | P1 |
| LIB-08 | Delete recordings | P0 |
| LIB-09 | Recently deleted recovery | P1 |
| LIB-10 | Display recording metadata | P1 |
| LIB-11 | Multi-select recordings | P1 |
| LIB-12 | Storage usage breakdown | P1 |
| LIB-13 | Import external videos for editing | P2 |

## **FR-11 — Offline intelligent features**

All intelligent features should preferably run locally.

| Feature | Functionality | Priority |
| --- | --- | --- |
| Voice-following teleprompter | Scroll according to spoken words | P1 |
| Smart pause detection | Pause scrolling during silence | P1 |
| Automatic subtitles | Transcribe recorded speech | P2 |
| Subtitle synchronization | Align text with speech timestamps | P2 |
| Silence removal | Identify unnecessary silent portions | P2 |
| Audio enhancement | Reduce background noise | P2 |
| Eye-contact guide | Position text near the active lens | P1 |
| Smart camera presets | Recommend supported recording configurations | P2 |

The application shall detect device capabilities before enabling computationally expensive models. Local AI must never interfere with the stability of the active recording.

# **04. UI/UX design requirements**

The application should feel like a combination of a professional camera, a modern productivity application and a minimal creative tool.

It must not look like a generic template-based Android application.

## **4.1 Design philosophy**

**Minimal. Cinematic. Precise. Quiet.**

The interface should allow the footage to dominate the screen. Controls must remain accessible without competing visually with the subject being recorded.

Design requirements include:

- Clean typography and strong visual hierarchy.
- Restrained use of color.
- Edge-to-edge layouts.
- Consistent spacing and alignment.
- Subtle animations and haptic feedback.
- No unnecessary gradients, decorative graphics or excessive glassmorphism.
- No oversized cards for ordinary settings.
- No advertisements interrupting recording.
- Progressive disclosure of advanced controls.
- Consistent design language across portrait, landscape and tablet layouts.

## **4.2 Visual design system**

# **CueLens.**

A quiet interface for confident creation.

**Dark theme**

Background

#101112

Surface

#1C1E20

Border

#303337

Primary text

#F5F5F3

Secondary text

#96999E

Recording

#E5484D

**Light theme**

Background

#F7F7F5

Surface

#FFFFFF

Border

#E2E3E5

Primary text

#161719

Secondary text

#666A70

Recording

#E5484DTypography direction

# **Make every take count.**

Record beautifully. Speak naturally.

00:02:34

4K · 60 FPS · HEVC

The proposed palette is a starting design direction, not a mandatory final brand identity.

### **Typography**

| Element | Recommended treatment |
| --- | --- |
| Primary typeface | Inter or Manrope |
| Recording timer | Tabular numerals |
| Technical metadata | Monospaced or tabular numerals |
| Script text | User-configurable readable typefaces |
| Screen headings | Medium or semibold |
| Body text | Regular |
| Labels | Medium |
| Typography scaling | Support Android accessibility settings |

### **Layout tokens**

| Token | Value |
| --- | --- |
| Base spacing unit | 4 dp |
| Standard spacing | 8, 12, 16, 24, 32 dp |
| Standard corner radius | 12–16 dp |
| Minimum touch target | 48 × 48 dp |
| Standard icon size | 24 dp |
| Quick animation | 120–180 ms |
| Standard transition | 200–300 ms |

## **4.3 Home screen**

# **CueLens.**

YOUR MOBILE STUDIO

# **Ready when you are.**

Create something worth watching.

## **Start recording**

Camera and teleprompter

**Camera**

Professional mode

**Teleprompter**

Read or connect

**Connect a device**

Set up your dual-device studio

**Recent recordings**

View all

**Project presentation**

4K · 02:34 · Today

Home

Scripts

Record

Library

Proposed home screen design. Sample recording data is illustrative.

### **Home screen requirements**

The home screen must provide immediate access to all three operating modes, device pairing, recent recordings, recent scripts and application settings. It should avoid forcing users through multiple setup screens before recording.

## **4.4 Camera interface**

Portrait recording screen concept.Landscape recording screen concept. Controls remain within comfortable reach while the teleprompter moves closer to the camera.

### **Camera UI requirements**

The camera interface shall provide a full-screen preview with compact controls, clearly distinguish active recording from standby, and keep the record button easily accessible.

Advanced controls should appear through expandable panels rather than permanently occupying the screen.

During recording, the application must prevent accidental navigation, unintended camera switching and unsupported configuration changes.

A distraction-free mode should hide non-essential controls while retaining recording status and a safe way to stop recording.

## **4.5 Script editor**

All changes saved

# **Project presentation**

156 words·~1 min 15 sec

Good morning, everyone.

Today, I want to introduce a project that we've been working on over the past few months.

The idea started with a simple question. How can we make technology more useful, accessible and reliable?

Let's begin.

**Record with this script**

The editor shall provide a distraction-free writing experience, automatic saving, clear text formatting and immediate access to recording.

## **4.6 Device pairing interface**

# **Connect your studio**

Use another phone as your camera or teleprompter.

**This is the camera**

Generate a pairing code

**This is the teleprompter**

Scan the camera's code

**Connect to the same network**

A Wi-Fi network or mobile hotspot is sufficient. Internet access is not required.

Connect manually

The pairing process should take no more than a few simple actions. Users must always understand which device is recording, which is controlling and whether the connection is active.

## **4.7 Screen inventory**

| Screen | Purpose |
| --- | --- |
| Splash screen | Lightweight application initialization |
| Onboarding | Explain core modes and permissions |
| Home | Access primary features |
| Camera | Professional recording |
| Camera + Teleprompter | Integrated scripted recording |
| Full-screen teleprompter | Dedicated script display |
| Script library | Organize saved scripts |
| Script editor | Create and modify scripts |
| Device role selection | Configure dual-device mode |
| Device pairing | Discover and connect devices |
| Remote studio | Control paired camera |
| Session manager | Organize takes |
| Media library | Browse recordings |
| Video preview | Review footage |
| Video editor | Perform basic edits |
| Export | Configure output |
| Transfer manager | Manage wireless file transfers |
| Camera presets | Manage recording configurations |
| Settings | Application preferences |
| Storage management | Monitor and manage local storage |
| Device diagnostics | Inspect supported capabilities |
| Help and tutorials | Explain features and limitations |

## **4.8 Accessibility requirements**

The interface shall support screen readers, scalable typography, sufficient contrast, meaningful control labels, large touch targets and optional reduced motion.

Recording status must never rely on color alone. Visual, textual and optional haptic indicators should communicate important state changes.

Teleprompter customization must include large text sizes and high-contrast reading modes.

# **05. User journeys**

## **5.1 Single-device recording**

1. Open CueLens.
2. Select Camera + Teleprompter.
3. Create, import or select a script.
4. Choose portrait or landscape orientation.
5. Configure recording quality.
6. Position and customize the teleprompter.
7. Start the recording and synchronized scrolling.
8. Stop and review the footage.
9. Export directly or perform optional edits.

## **5.2 Dual-device recording**

1. Open CueLens on both devices.
2. Assign one device as the camera.
3. Assign the second device as the teleprompter.
4. Connect through QR pairing.
5. Select the script and camera configuration.
6. Position both devices.
7. Start recording from either device.
8. Read the synchronized teleprompter.
9. Stop recording remotely.
10. Review and optionally transfer the original footage.

## **5.3 Professional camera recording**

1. Open the standalone camera.
2. Select a quality preset or manual settings.
3. Frame the subject and record.
4. Save directly to the gallery.

# **06. Technical architecture**

## **6.1 Technology stack**

| Layer | Technology |
| --- | --- |
| Android language | Kotlin |
| UI framework | Jetpack Compose |
| Camera abstraction | CameraX |
| Advanced camera access | Camera2 |
| Video encoding | MediaCodec |
| Media container | MediaMuxer |
| Video playback | Media3 ExoPlayer |
| Video editing | Media3 Transformer |
| GPU processing | OpenGL ES |
| Audio capture | AudioRecord / MediaRecorder |
| Local database | Room |
| Preferences | DataStore |
| Media storage | MediaStore |
| File import | Storage Access Framework |
| Asynchronous processing | Kotlin Coroutines and Flow |
| Dependency injection | Hilt |
| Device discovery | Android NSD / mDNS |
| Direct connectivity | Wi-Fi Direct |
| Remote commands | WebSockets |
| Live preview | WebRTC |
| File transfer | Authenticated local HTTPS |
| Speech recognition | Vosk / whisper.cpp |
| Background tasks | WorkManager and appropriate foreground services |
| Testing | JUnit, Compose UI tests, instrumentation tests |
| Version control | Git and GitHub |
| Future iOS implementation | Swift, SwiftUI, AVFoundation |

## **6.2 System architecture**

## **6.3 Recording pipeline**

The camera preview and recorded video must use independent output surfaces.

The application must never use screen recording as a substitute for direct camera recording.

## **6.4 Proposed project structure**

```
CueLens/
├── app/
├── core/
│   ├── common/
│   ├── designsystem/
│   ├── database/
│   ├── permissions/
│   ├── security/
│   └── storage/
├── engine/
│   ├── camera/
│   ├── audio/
│   ├── teleprompter/
│   ├── speech/
│   ├── connectivity/
│   ├── streaming/
│   ├── encoding/
│   └── export/
├── feature/
│   ├── home/
│   ├── camera/
│   ├── teleprompter/
│   ├── scripts/
│   ├── pairing/
│   ├── remotestudio/
│   ├── sessions/
│   ├── library/
│   ├── editor/
│   ├── export/
│   └── settings/
├── domain/
├── data/
├── testing/
└── documentation/
```

The architecture should isolate platform-specific hardware access from business logic to simplify future iOS development.

## **6.5 Local data model**

| Entity | Key information |
| --- | --- |
| Script | ID, title, content, folder, reading position |
| ScriptChapter | Script ID, title, content, sequence |
| Recording | ID, URI, duration, resolution, codec, bitrate |
| RecordingSession | ID, title, script ID, timestamps |
| Take | Session ID, recording ID, sequence, preferred status |
| CameraPreset | Resolution, FPS, codec, exposure settings |
| TeleprompterPreset | Font, size, speed, opacity, position |
| PairedDevice | Device identifier, role, trust information |
| ExportJob | Source, configuration, progress, output URI |
| EditProject | Source clips, edit operations, timestamps |
| TransferJob | Source file, destination, transfer progress |
| AppSettings | Theme, preferences, accessibility settings |

# **07. Non-functional requirements**

## **7.1 Performance**

The following are initial engineering targets, subject to benchmarking on real devices.

| Metric | Target |
| --- | --- |
| Application cold start | Under 2 seconds on reference devices |
| Camera preview initialization | Under 1.5 seconds |
| Interface rendering | Smooth 60 FPS on supported devices |
| Recording start response | Under 500 ms, excluding countdown |
| Remote control latency | Under 200 ms on a healthy local network |
| Live preview latency | Target under 500 ms |
| Audio-video synchronization | Target within 50 ms |
| Local pairing | Under 10 seconds in normal conditions |
| Teleprompter scrolling | Smooth, frame-independent movement |
| Recording frame loss | As close to zero as hardware permits |
| Original-quality export | No unnecessary encoding |
| Continuous recording | Target 60 minutes or more where thermally supported |

The actual recording pipeline must always receive higher resource priority than live streaming, animations or AI processing.

## **7.2 Storage management**

The application shall estimate recording size before capture, monitor available storage during recording and warn the user before storage becomes critically low.

### **Recording storage estimator**

Recording profile

4K 30 · 60 Mbps

Recording duration

**30 minutes**

Estimated video storage

# **13.50 GB**

Actual file size varies with encoder behavior, audio and container overhead.

## **7.3 Thermal and battery management**

The application must monitor device thermal status, battery level and resource usage.

When thermal conditions deteriorate, it should first reduce non-essential workloads such as remote preview quality and offline AI processing. Any proposed change to recording quality must be communicated clearly.

The application shall safely finalize recordings when continued operation becomes unsafe or impossible.

## **7.4 Reliability**

The application must handle:

- Camera hardware failures.
- Microphone disconnection.
- Low storage.
- Low battery.
- Thermal throttling.
- Network interruptions.
- Remote device disconnection.
- Incoming calls and audio interruptions.
- Application lifecycle changes.
- Export cancellation.
- Unexpected process termination.
- Unsupported camera configurations.

Where possible, recordings should be finalized or recovered using crash-resilient recording strategies. Recovery of every interrupted MP4 file cannot be guaranteed.

## **7.5 Compatibility**

| Category | Requirement |
| --- | --- |
| Minimum Android version | Proposed Android 10 / API 29 |
| Target Android version | Latest stable supported SDK at implementation |
| Device categories | Budget, mid-range and flagship smartphones |
| Screen categories | Phones, tablets and foldables |
| Orientation | Portrait and landscape |
| Hardware capabilities | Runtime detection |
| Future compatibility | iOS and Android interoperability |

For testing, your CMF Phone 1 can serve as an initial mid-range reference device, but additional devices from different manufacturers will be necessary to validate Camera2 behavior and recording compatibility.

# **08. Security and privacy requirements**

The application shall not require an account, collect recordings or upload scripts to external services by default.

| ID | Requirement |
| --- | --- |
| SEC-01 | Request only necessary Android permissions |
| SEC-02 | Explain permissions before requesting them |
| SEC-03 | Use scoped storage |
| SEC-04 | Store private scripts in application-controlled storage |
| SEC-05 | Use Android Keystore for sensitive cryptographic material |
| SEC-06 | Authenticate paired devices |
| SEC-07 | Encrypt remote control communication |
| SEC-08 | Use short-lived pairing tokens |
| SEC-09 | Reject unauthorized recording commands |
| SEC-10 | Prevent replay and duplicate remote commands |
| SEC-11 | Require local approval for new camera-control devices |
| SEC-12 | Display visible recording and remote-control indicators |
| SEC-13 | Provide immediate device disconnection |
| SEC-14 | Validate imported files |
| SEC-15 | Prevent unauthorized file access |
| SEC-16 | Validate file transfer integrity |
| SEC-17 | Avoid logging scripts or recording content |
| SEC-18 | Make diagnostics and analytics opt-in |
| SEC-19 | Provide complete local data deletion |
| SEC-20 | Audit third-party dependencies |

Remote recording commands must only be accepted from explicitly authorized devices during an active recording session. Hidden or unauthorized remote camera activation shall not be supported.

# **09. Testing and quality assurance**

## **9.1 Testing strategy**

| Test category | Scope |
| --- | --- |
| Unit testing | Business logic, script processing and state transitions |
| Integration testing | Camera, audio, storage and connectivity |
| UI testing | Navigation and user interactions |
| Instrumentation testing | Real Android hardware behavior |
| Performance testing | Recording stability and resource usage |
| Security testing | Pairing, authorization and file handling |
| Compatibility testing | Different manufacturers and Android versions |
| Stress testing | Long recordings and repeated sessions |
| Regression testing | Previously resolved issues |
| Accessibility testing | TalkBack, contrast and text scaling |

## **9.2 Mandatory test scenarios**

### **Release validation checklist**

0/27

- [ ]  
    
    Record portrait video without black bars
    
- [ ]  
    
    Record landscape video without black bars
    
- [ ]  
    
    Record using front and rear cameras
    
- [ ]  
    
    Verify teleprompter never appears in exported footage
    
- [ ]  
    
    Verify original-quality export without re-encoding
    
- [ ]  
    
    Verify supported resolution and FPS combinations
    
- [ ]  
    
    Record with an external microphone
    
- [ ]  
    
    Verify audio-video synchronization
    
- [ ]  
    
    Pair two devices through QR code
    
- [ ]  
    
    Pair through a mobile hotspot without internet
    
- [ ]  
    
    Start and stop recording remotely
    
- [ ]  
    
    Disconnect teleprompter during recording
    
- [ ]  
    
    Reconnect without interrupting the recording
    
- [ ]  
    
    Reject unauthorized remote commands
    
- [ ]  
    
    Handle low storage during recording
    
- [ ]  
    
    Handle thermal warnings during 4K recording
    
- [ ]  
    
    Record a continuous 60-minute session where supported
    
- [ ]  
    
    Test incoming calls and audio interruptions
    
- [ ]  
    
    Rotate device before and during recording
    
- [ ]  
    
    Recover interrupted recordings where possible
    
- [ ]  
    
    Verify wireless transfer integrity
    
- [ ]  
    
    Test script import and automatic saving
    
- [ ]  
    
    Test voice-following scrolling with pauses
    
- [ ]  
    
    Test editing without modifying the original file
    
- [ ]  
    
    Verify exported videos play in external applications
    
- [ ]  
    
    Test accessibility and large text settings
    
- [ ]  
    
    Test application behavior with all optional permissions denied
    

Reset checklist

# **10. Development roadmap**

The application should be developed in phases, with each phase producing a testable build.

### **Proposed implementation timeline**

Illustrative 16-week schedule for AI-assisted development

| Phase | Deliverables | Estimated effort |
| --- | --- | --- |
| 0 — Foundation | Architecture, permissions, storage, design tokens | 3–5 days |
| 1 — Camera engine | Native recording, quality detection, hardware encoding | 1–2 weeks |
| 2 — Orientation and export | Portrait, landscape, clean export | 1 week |
| 3 — Teleprompter | Script editor, overlay, scrolling, customization | 1–2 weeks |
| 4 — Dual-device core | Discovery, pairing, remote recording | 2 weeks |
| 5 — Audio and sessions | Audio controls, presets, multiple takes | 1–2 weeks |
| 6 — Remote studio | Preview streaming, monitoring, file transfer | 1–2 weeks |
| 7 — Editor and intelligence | Editing, voice scrolling, subtitles | 2–4 weeks |
| 8 — UI/UX refinement | Final design, animations, adaptive layouts | 2 weeks |
| 9 — Release validation | Security, performance, hardware testing | 2–3 weeks |

Some phases may overlap. These are planning estimates, not guaranteed completion dates.

# **11. Release scope**

## **MVP — Version 0.1**

The MVP must demonstrate the product's central promise: high-quality recording with a teleprompter on either the same device or a second device.

| Feature | Included |
| --- | --- |
| Native Android camera | Yes |
| Maximum supported recording quality | Yes |
| Portrait and landscape | Yes |
| Front and rear cameras | Yes |
| Integrated teleprompter | Yes |
| Dedicated teleprompter | Yes |
| Script management | Basic |
| Dual-device pairing | Yes |
| Remote start and stop | Yes |
| Synchronized scrolling | Yes |
| Offline operation | Yes |
| Clean original-quality export | Yes |
| Basic media library | Yes |
| Voice-following scrolling | Later |
| Advanced manual controls | Later |
| Remote live preview | Later |
| Full video editor | Later |

## **Version 1.0 — Public release**

The first feature-complete release should introduce professional manual camera controls, external audio support, intelligent teleprompter scrolling, live remote preview, wireless file transfer, recording sessions, basic video editing, comprehensive accessibility and the finalized design system.

## **Version 2.0 — Advanced studio**

Future expansion may include iOS support, cross-platform pairing, multi-device monitoring, advanced HDR workflows, automatic subtitles, sophisticated audio cleanup, multi-aspect-ratio exports and more advanced video editing.

# **12. Success metrics**

| Metric | Initial target |
| --- | --- |
| Time from opening app to recording | Under 10 seconds for returning users |
| Time to pair two devices | Under 15 seconds under normal conditions |
| Successful recording completion | Above 99% in supported test scenarios |
| Crash-free sessions | Above 99.5% |
| Successful export rate | Above 99% |
| Unwanted black bars | Zero in supported export scenarios |
| Teleprompter leakage into footage | Zero |
| Unauthorized remote recording | Zero |
| Recording interruption due to remote disconnection | Zero in controlled tests |
| Offline core feature availability | 100% |
| Mandatory account requirement | None |
| Forced watermarks | None |

These are acceptance targets and must not be presented as achieved metrics until measured.

# **13. Cost and infrastructure**

| Component | Estimated cost |
| --- | --- |
| Android Studio | ₹0 |
| Kotlin and Jetpack Compose | ₹0 |
| CameraX and Camera2 | ₹0 |
| Media3 | ₹0 |
| Local database | ₹0 |
| Local device communication | ₹0 |
| Offline speech recognition | ₹0 |
| Backend infrastructure | ₹0 |
| Cloud hosting | ₹0 |
| Paid AI APIs | ₹0 |
| Personal APK distribution | ₹0 |

Target recurring infrastructure cost

# **₹0 / month**

Excludes development assistance subscriptions, app store registration, test hardware and optional future cloud services.

The initial product does not need Firebase, Supabase, AWS or any other hosted backend.

# **14. Risks and limitations**

| Risk | Mitigation |
| --- | --- |
| Manufacturer-specific camera restrictions | Runtime capability detection and device testing |
| Third-party camera quality differs from stock camera | Preserve native processing where accessible |
| Overheating during 4K recording | Thermal monitoring and workload prioritization |
| High storage consumption | Storage estimates and warnings |
| Network instability | Independent local recording and reconnection |
| Preview streaming affects recording | Adaptive preview quality and resource isolation |
| Offline speech recognition inaccuracies | Manual and fixed-speed fallback |
| External microphone compatibility | Detect and validate active audio input |
| Android fragmentation | Broad hardware compatibility testing |
| Interrupted MP4 recording | Safe finalization and recoverable recording strategies |
| Scope becomes too large | Strict MVP prioritization |
| iOS architecture differences | Separate native implementations with shared protocols |

The biggest technical uncertainty is not the teleprompter interface. It is delivering consistently high-quality recording across different Android manufacturers while simultaneously supporting remote communication and optional intelligent features.

# **15. Definition of done**

The application shall be considered ready for public release when:

- All P0 and committed P1 requirements are implemented.
- Portrait and landscape recording work reliably.
- The teleprompter never appears in exported footage.
- Original-quality export works without unnecessary re-encoding.
- Dual-device recording works without internet.
- Remote disconnection does not interrupt active recording.
- Unsupported hardware settings are handled gracefully.
- Security and privacy requirements are validated.
- The UI is polished, responsive and accessible.
- No critical recording, export or data-loss defects remain.
- Real-device compatibility testing is completed.
- Installation, usage and technical documentation are available.

# **16. Master feature summary**

| Feature | What it does |
| --- | --- |
| Professional Camera | Records at the maximum quality supported by the device |
| Manual Camera Controls | Provides control over focus, ISO, shutter speed and exposure |
| Multi-Lens Support | Uses available front, main, ultrawide and telephoto cameras |
| Portrait Recording | Produces native vertical videos |
| Landscape Recording | Produces native horizontal videos |
| Full-Frame Export | Removes unwanted padding and black bars through correct framing |
| Quality Presets | Provides convenient recording configurations |
| Custom Bitrate | Controls recording quality and storage consumption |
| HDR Recording | Captures extended dynamic range on supported devices |
| 10-bit Recording | Preserves additional color information where supported |
| Stabilization | Reduces unwanted camera movement |
| Camera Monitoring | Displays histogram, grids, focus and exposure indicators |
| Built-in Teleprompter | Displays scripts over the camera preview |
| Standalone Teleprompter | Converts a phone or tablet into a dedicated script display |
| Customizable Script Overlay | Adjusts script position, size, opacity and typography |
| Automatic Scrolling | Moves scripts at a configurable speed |
| Voice-Following Scrolling | Synchronizes scrolling with spoken words |
| Smart Pause | Stops scrolling when the speaker pauses |
| Mirror Mode | Supports physical reflective teleprompters |
| Eye-Contact Guide | Places scripts near the active camera lens |
| Script Library | Stores and organizes scripts locally |
| Script Import | Imports scripts from supported documents and other apps |
| Script Chapters | Divides long scripts into manageable sections |
| Dual-Device Studio | Uses one phone as a camera and another as a teleprompter |
| QR Pairing | Securely connects devices |
| Offline Connectivity | Enables device communication without internet |
| Remote Recording | Starts and stops recording from another phone |
| Synchronized Countdown | Coordinates recording and script scrolling |
| Remote Camera Controls | Adjusts supported camera settings remotely |
| Live Remote Preview | Displays the camera feed on a second device |
| Automatic Reconnection | Restores interrupted device connections |
| Independent Recording | Continues recording when the remote device disconnects |
| Wireless File Transfer | Transfers original recordings between devices |
| Professional Audio | Captures high-quality synchronized sound |
| External Microphones | Supports compatible external audio devices |
| Audio Monitoring | Displays sound levels and clipping warnings |
| Audio Enhancement | Optionally reduces unwanted noise |
| Recording Sessions | Groups scripts, settings and recordings |
| Retake Manager | Organizes multiple recording attempts |
| Media Library | Browses and manages recorded videos |
| Lightweight Editor | Trims, crops, splits and adjusts footage |
| Automatic Subtitles | Generates captions using local speech recognition |
| Silence Removal | Identifies and removes unnecessary pauses |
| Non-Destructive Editing | Preserves original footage |
| One-Tap Export | Saves videos directly to the device gallery |
| Original-Quality Export | Avoids unnecessary video re-encoding |
| Custom Export | Configures output resolution, bitrate and codec |
| Social Media Presets | Produces platform-friendly video dimensions |
| Direct Sharing | Shares recordings through installed applications |
| Storage Guard | Warns before storage becomes critically low |
| Thermal Guard | Monitors device temperature and recording stability |
| Recording Recovery | Attempts to recover interrupted recordings |
| Camera Presets | Saves frequently used recording configurations |
| Adaptive UI | Optimizes layouts for portrait, landscape and tablets |
| Dark and Light Themes | Provides consistent appearance preferences |
| Accessibility | Supports readable, inclusive controls |
| Local Privacy | Keeps recordings and scripts on the user's device |
| Secure Remote Control | Prevents unauthorized camera access |
| Multi-Device Monitoring | Future support for additional monitoring devices |
| Cross-Platform Support | Future Android and iOS interoperability |

# **17. Final product definition**

# **CueLens.**

# **Your camera. Your script. Your studio.**

A professional mobile recording application built for creators who want complete control over how they record, speak and share.

Maximum supported recording quality

Intelligent teleprompting

Dual-device recording studio

Portrait and landscape without compromise

Clean, original-quality exports

Private and offline-first

No unnecessary compression. No forced watermarks. No mandatory accounts.

**Development recommendation:** Give Codex this PRD as the master specification, but do not instruct it to implement everything in a single prompt. Build and validate the camera engine, orientation handling, export pipeline and dual-device communication first. Once those foundations are reliable, proceed with the intelligent features and final visual refinement.

The proposed UI designs are conceptual rather than production-tested interfaces. Features such as 8K recording, focus peaking, zebra indicators and advanced audio monitoring were added as optional professional enhancements, not essential MVP requirements.