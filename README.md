# CCTV Vision

Android TV and Google TV CCTV viewer with multi-camera RTSP streaming, fullscreen playback, and NVR support.

Built in Kotlin with Jetpack Compose for TV, Material 3, and AndroidX Media3 (`ExoPlayer` + `media3-exoplayer-rtsp`), designed specifically for 10-foot D-Pad navigation on local LAN surveillance deployments.

---

## Screenshots

### Multi-Camera Live Grid (`2×2` View — Video Sanitized)
![CCTV Vision 4-Camera Live Grid](docs/images/tv-live-grid.png)

### Google TV Launcher & Brand Identity
| Google TV Apps Shelf (Focused) | Brand Identity & TV Banner Preview |
|---|---|
| ![CCTV Vision Focused on Google TV Launcher](docs/images/tv-launcher-focused.png) | ![CCTV Vision Brand Identity Preview](docs/images/branding-preview.png) |

---

## Features

- **Multi-Camera Grid Layouts**: Switch between `2×2` (`4 CAM`), `3×2` (`6 CAM`), `1+5` featured (`1+5`), and `4×2` (`8 CAM`) views, with multi-page camera pagination up to 16 NVR channels.
- **Dual-Tier RTSP Streaming (`AUTO`, `SUB`, `MAIN`)**: Uses low-bandwidth `SUB` streams inside multi-camera grid views and promotes the selected camera to its full-resolution `MAIN` stream in fullscreen (configurable to `FORCE_SUB` or `FORCE_MAIN`).
- **Low-Latency RTSP-over-TCP & Watchdog Recovery**:
  - Configurable `RtspMediaSource` (`forceUseRtpTcp`, 6s RTSP timeout) tuned for live LAN surveillance (`minBufferMs = 500`, `maxBufferMs = 1500`).
  - Debounced buffering overlay (`650 ms` default) prevents flicker on sub-second network micro-stalls.
  - Per-camera `VideoFrameMetadataListener` frame-freshness monitoring detects decoder freezes even when `ExoPlayer` stays in `STATE_READY`, isolating recovery cleanly to the affected camera slot.
- **Fullscreen Audio & Mute Policy**:
  - Disables `TRACK_TYPE_AUDIO` for all tiles in multi-camera grid mode (`0` active app `AudioTrack`s) to save decoder/CPU overhead.
  - Prepares fullscreen `MAIN` streams with audio enabled and toggles audibility cleanly via `player.volume` without forcing an RTSP reconnect.
  - Preserves mute preference across `Next` / `Previous` channel switching and reconnects.
- **TV-First D-Pad Navigation**: Clean focus borders, quick `OK` to enter fullscreen, `Menu` / `Down` for HUD controls, and `Back` to return to the grid.
- **Encrypted Credential Storage**: NVR passwords are encrypted at rest using AES-256-GCM keys backed by `AndroidKeyStore`.
- **Offline LAN Friendly**: Operates directly on local LAN IP/hostname without requiring cloud accounts or internet connectivity.

---

## Supported Devices & Requirements

- **Platform**: Android TV & Google TV (`android.software.leanback` required, touchscreen optional)
- **Minimum Android Version**: Android 8.0 Oreo (`minSdk = 26`, targetSdk `35`)
- **Primary Tested Device**: Toshiba Google TV (Android 12, MediaTek hardware decoders, 1080p TV UI / `xhdpi`)
- **Network**: Local LAN / Wi-Fi connectivity to an RTSP-capable NVR or IP camera (TCP/UDP port `554` or custom RTSP port)
- **Build Toolchain**: Android Gradle Plugin `9.0.1`, Gradle `9.1.0`, Kotlin `2.3.20`, JDK `21`, Android SDK `compileSdk = 36`

---

## Installation

See [docs/INSTALLATION.md](docs/INSTALLATION.md) for full details.

Quick ADB sideload onto an Android TV / Google TV device over network debugging:

```bash
adb connect <TV_IP>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Launch from the Google TV **Apps** row (`CCTV Vision`) or via ADB:

```bash
adb shell am start -n com.cctvvision/.MainActivity
```

---

## NVR & RTSP Configuration

Open **NVR Setup** from the top control HUD on first launch (or press `Menu` / `Down` -> **NVR Setup**):

1. Enter your NVR host IP (e.g., `192.0.2.10`), RTSP port (`554`), username, and password.
2. Select one of the built-in presets or configure a custom template:
   - **A1+ / Dahua**: `rtsp://<user>:<pass>@<host>:<port>/cam/realmonitor?channel={ch}&subtype={sub0}`
   - **A1+ 3110 NVR 4K**: `rtsp://<user>:<pass>@<host>:<port>/live/{ch}/MAIN` and `/SUB`
   - **A1+ / Hikvision**: `rtsp://<user>:<pass>@<host>:<port>/Streaming/Channels/{ch}01` and `{ch}02`
   - **A1+ Standard**: `rtsp://<user>:<pass>@<host>:<port>/ch{ch2}/0` and `/ch{ch2}/1`
   - **A1+ Live**: `rtsp://<user>:<pass>@<host>:<port>/live/ch{ch2}_0` and `_1`
   - **Custom Template**: Supports `{host}`, `{port}`, `{user}`, `{pass}`, `{ch}`, `{ch2}`, `{channel}`, `{channel2}`, `{sub}`, `{sub0}`, `{sub1}`
3. Set visible channel count (`1–16`) and toggle **Force RTP over TCP** (recommended over Wi-Fi).
4. Use **Test Stream** to probe RTSP connectivity before saving.

See [docs/NVR_SETUP.md](docs/NVR_SETUP.md) for stream tuning, offline LAN notes, and per-channel overrides.

---

## Grid, Fullscreen & Audio Controls

- **Grid View**:
  - **OK / Center**: Open focused camera tile in Fullscreen (`MAIN` stream when `Stream: Auto`).
  - **Menu / Down** (or **Controls (Menu)**): Show/hide the top bar (`4 CAM`, `6 CAM`, `1+5`, `8 CAM`, page selector, `Stream: Auto/Sub/Main`, `Reconnect`, `NVR Setup`, `Hide`).
- **Fullscreen View**:
  - **Left / Right** or **Previous / Next**: Switch between enabled channels while retaining mute state.
  - **Audio: Muted / Audio: On**: Instant volume toggle (`0f` / `1f`) without restarting the RTSP connection.
  - **Stream Quality (`Auto` / `Sub` / `Main`)**, **Reconnect**, **Back to Grid**.

---

## Troubleshooting

- **Channel stuck in `CONNECTING` / `RETRYING` / `AUTH ERROR`**:
  - Verify RTSP credentials and preset format in **NVR Setup** -> **Test Stream**.
  - Confirm **Force RTP over TCP** is enabled if your TV connects over Wi-Fi.
- **Hardware decoder errors on >1080p `MAIN` streams in fullscreen**:
  - Ensure you are running the latest validated build where `FullscreenCameraSurface` uses `TextureView` to avoid MediaTek TV `SurfaceView` PqLink/`NO_MEMORY` issues on high-resolution streams (e.g., `2880×1620`).
- **Echo or repeating audio when camera is near the TV**:
  - If a camera microphone is physically close to the TV speakers, acoustic feedback can loop speaker audio back into the camera microphone and RTSP stream; keep fullscreen audio muted when viewing nearby indoor cameras.

---

## Build Instructions

```bash
# Run local unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

Create a local `local.properties` (never committed) pointing to your Android SDK if `ANDROID_HOME` / `ANDROID_SDK_ROOT` is not set:

```properties
sdk.dir=/path/to/Android/Sdk
```

---

## Security & Privacy Notes

- NVR passwords are stored locally using `AndroidKeyStore` AES-256-GCM encryption (`AndroidKeystoreCredentialStore`).
- Diagnostic logs and UI previews redact RTSP passwords (`RtspUrlBuilder.redactPassword`).
- `android:allowBackup="false"` is enforced in `AndroidManifest.xml`.
- Never commit `local.properties`, keystores (`*.jks`, `*.keystore`), real credentials, real private LAN IPs, or raw camera logs. See [SECURITY.md](SECURITY.md).

---

## Project Status

- Validated multi-camera grid and fullscreen RTSP playback across AVC (`H.264`) and HEVC (`H.265`) streams up to `2880×1620` on physical Toshiba Google TV hardware.
- Sentinel Optic adaptive launcher icons, legacy density mipmaps, and Android TV banner integrated and verified.
- All **44** local JVM unit tests passing. See [CHANGELOG.md](CHANGELOG.md) and [docs/TESTING.md](docs/TESTING.md).
