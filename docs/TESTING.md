# Testing & Verification Guide

---

## 1. Local JVM Unit Tests

The repository includes 7 JVM unit test suites covering RTSP URL generation, pagination, buffering debounce, frame-freshness stall detection, watchdog backoff, player lifecycle, and ViewModel state transitions:

| Test Suite | Coverage | Tests |
|---|---|---:|
| `GridPaginationTest` | Page slicing and channel pagination | 3 |
| `RtspUrlBuilderTest` | Preset templates, custom tokens, password encoding & redaction | 8 |
| `ChannelStabilityControllerTest` | Buffering debounce, audio-only freeze detection, stall hysteresis | 10 |
| `ExoRtspPlayerPoolConfigTest` | LoadControl, buffering thresholds, and surface registry | 3 |
| `ExoRtspPlayerPoolLifecycleTest` | Slot lifecycle, surface eviction, `MAIN`→`SUB` settle delays, audio policy | 10 |
| `StreamWatchdogTest` | Timeout selection (`SUB` vs `MAIN`), retry limits, HTTP/RTSP error classification | 6 |
| `LiveMonitorViewModelTest` | Grid/fullscreen stream requests, mute state persistence | 4 |
| **Total** | | **44** |

Run all unit tests locally:

```bash
./gradlew testDebugUnitTest --rerun-tasks
```

*(Windows PowerShell: `.\gradlew.bat testDebugUnitTest --rerun-tasks`)*

---

## 2. Debug APK Build Verification

Verify full resource compilation, Manifest merging, Kotlin compilation, and APK packaging:

```bash
./gradlew assembleDebug
```

Output path: `app/build/outputs/apk/debug/app-debug.apk`.

Automated verification on every push/pull request to `main` is configured via GitHub Actions in `.github/workflows/android-ci.yml`.

---

## 3. Physical Hardware Testing Summary (Toshiba Google TV — Android 12)

Validated on a physical **Toshiba Google TV (Android 12, 1080p UI / `xhdpi`)** over local 5 GHz Wi-Fi against a 4-channel RTSP NVR (`CAM 01` AVC `H.264`, `CAM 02`–`CAM 04` HEVC `H.265`, G.711 μ-law `8000 Hz` mono audio):

- **4-Camera Grid (`2×2`, `SUB`)**: All 4 channels reach `LIVE` cleanly with `0` active `AudioTrack`s and debounced buffering overlays.
- **Fullscreen `MAIN` Playback**: All 4 cameras render in `TextureView` fullscreen without MediaTek `NO_MEMORY` (`0xfffffff4`) errors, including `2880×1620` AVC/HEVC streams (`CAM 01`–`CAM 03`) and `1920×1080` (`CAM 04`).
- **Fullscreen Audio & Mute**: Unmuting transitions from silent (`volume = 0f`) to audible PCM output via `AudioFlinger` without RTSP reconnect; mute state persists across camera switches and reconnects; returning to grid releases the active `AudioTrack`.
- **Google TV Launcher Branding**: Installed APK renders the circular **Sentinel Optic** adaptive icon cleanly in Google TV's **Your apps** row with focus halo and launches directly into the 4-camera grid.

---

## 4. Known Limitations

- **Decoder Concurrency**: Total simultaneous streams in `6 CAM` / `8 CAM` layouts depends on hardware MediaCodec instance limits on the target Android TV device.
- **Google TV Banner Visibility**: Google TV `LauncherX` home rows render circular adaptive icons (`@mipmap/ic_launcher`) rather than `320×180 dp` rectangular Leanback banners (`@drawable/tv_banner`); banner artwork is included for Leanback-compatible launchers and system views.
- **Acoustic Feedback**: Unmuting fullscreen audio from an indoor camera placed physically near the TV speakers can produce acoustic feedback through the camera microphone into the NVR stream; mute the channel when viewing nearby cameras.
