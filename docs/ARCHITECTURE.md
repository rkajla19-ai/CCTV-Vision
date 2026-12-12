# Architecture Overview

CCTV Vision is a single-module Kotlin Android TV / Google TV application built around **Jetpack Compose for TV** and **AndroidX Media3** (`ExoPlayer` + `media3-exoplayer-rtsp`).

---

## High-Level Layers

```text
com.cctvvision
├── CctvVisionApp / MainActivity / Navigation
├── core/
│   ├── model/         # NVR config, channel, grid layout, stream tier & tile state models
│   ├── rtsp/          # RtspUrlBuilder (presets, credential encoding/redaction), GridPagination
│   └── security/      # CredentialStore & AndroidKeystoreCredentialStore (AES-256-GCM)
├── data/repository/   # NvrRepository (Jetpack DataStore Preferences + CredentialStore)
├── player/            # ExoRtspPlayerPool, ChannelStabilityController, StreamWatchdog, surfaces
└── ui/
    ├── live/          # LiveMonitorViewModel, LiveMonitorScreen, CameraGridLayouts, CameraTile
    ├── fullscreen/    # FullscreenCameraScreen
    ├── setup/         # NvrSetupScreen
    └── theme/         # CctvColors, Typography, Material3 TV Theme
```

---

## Navigation & Lifecycle Ownership

`CctvNavigation` (`Navigation.kt`) uses **AndroidX Navigation 3** (`NavDisplay` + `rememberNavBackStack`) across three routes:

1. `LiveMonitorRoute` — Multi-camera live grid (`4 CAM`, `6 CAM`, `1+5`, `8 CAM`)
2. `FullscreenCameraRoute(channelNumber)` — Single-camera fullscreen player with HUD controls
3. `NvrSetupRoute` — NVR connection settings, channel labels, RTSP presets, and connectivity probe

`CctvNavigation` attaches a `LifecycleEventObserver` at the **Activity** lifecycle level rather than per destination entry, ensuring grid ↔ fullscreen transitions do not falsely trigger `ON_STOP` and tear down active `ExoPlayer` instances unless the app itself enters background (`onForegroundChanged(false)`) or `NvrSetupScreen` opens.

---

## Media3 RTSP Playback Engine

### Pooled Players (`ExoRtspPlayerPool`)
`ExoRtspPlayerPool` implements `CameraPlayerEngine` and manages one `Slot` per active camera channel:

- **RTSP Source**: Builds `RtspMediaSource.Factory().setForceUseRtpTcp(slot.forceRtpTcp).setTimeoutMs(6_000L)`.
- **Low-Latency Load Control**: Tuned via `buildRtspLoadControl()` (`minBufferMs = 500`, `maxBufferMs = 1500`, `bufferForPlaybackMs = 150`, `bufferForPlaybackAfterRebufferMs = 300`) for responsive local LAN live viewing.
- **Staggered Synchronization (`StreamSyncScheduler`)**: Staggers stream `.prepare()` calls (`60 ms` steps for `<= 4` tiles, `120 ms` for `> 4` tiles, plus `100 ms`/`180 ms` teardown settle delays) so layout/tier switches do not overwhelm the NVR or MediaCodec allocator simultaneously.

### Surface Management (`PlayerSurfaceView.kt` & `SurfaceBindingRegistry`)
- Both `GridCameraSurface` and `FullscreenCameraSurface` bind `TextureView` surfaces through `SurfaceBindingRegistry`.
- `SurfaceBindingRegistry` enforces single-player surface ownership (evicting any prior channel holding the same view before attaching a new slot).
- `TextureView` is retained for fullscreen `MAIN` streams to ensure compatibility with MediaTek Android TV Codec2 hardware decoders at resolutions above 1080p (e.g., `2880×1620`), avoiding `SurfaceView`/PqLink `NO_MEMORY` allocation rejections.

### Buffering Debounce, Frame Freshness & Isolated Recovery
- **Buffering Debounce**: `ChannelStabilityController` debounces `Player.STATE_BUFFERING` transitions (`650 ms` default via `StreamWatchdog.DEFAULT_BUFFERING_DEBOUNCE_MS`) so brief micro-stalls do not trigger distracting UI overlays.
- **Per-Camera Frame Freshness**: Registers `VideoFrameMetadataListener` per slot to track real rendered video frame timestamps independently of audio packets or `STATE_READY`. If frames stall past the threshold (`4,500 ms` default) while `ExoPlayer` remains `STATE_READY`, `recoverStalledChannel()` tears down and recreates **only** the stalled channel's `ExoPlayer` and MediaCodec instance while all healthy channels remain uninterrupted.
- **Retry Backoff (`StreamWatchdog`)**:
  - Initial handshake timeout: `8,000 ms` (`SUB`) / `11,000 ms` (`MAIN`); steady-state stall timeout: `12,000 ms`.
  - Exponential backoff steps (`2s`, `4s`, `8s`, `15s`) up to `MAX_RETRY_ATTEMPTS = 5`, escalating to `OFFLINE` at attempt 3.
  - Classifies `401 Unauthorized` as `AUTH_ERROR` and non-existent stream codes (`404`, `454`, `403`, etc.) cleanly.

### Audio Policy (`RtspAudioPolicy`)
- **Multi-Camera Grid**: Disables `C.TRACK_TYPE_AUDIO` (`audioEnabled = false`, `0` active `AudioTrack`s) to eliminate redundant audio decoding across concurrent grid tiles.
- **Fullscreen Mode**: Enables `C.TRACK_TYPE_AUDIO` during initial `RtspMediaSource` preparation (`audioEnabled = true`) and controls Mute / Audio On purely via `player.volume` (`0f` / `1f`). Keeping `TRACK_TYPE_AUDIO` prepared prevents Media3's cancelled RTSP RTP loader behavior when unmuting later without requiring a stream reconnect.

---

## Credential Storage Architecture

- **Non-secret configuration** (NVR host, RTSP port, username, preset, custom templates, channel list, layout preference, stream quality preference) is persisted via Jetpack `DataStore<Preferences>` in `NvrRepository`.
- **NVR password** is never written to `DataStore` or plaintext logs. `AndroidKeystoreCredentialStore` generates/retrieves a 256-bit AES-GCM key (`cctv_vision_nvr_aes_key`) inside `AndroidKeyStore`, stores only `Base64(iv):Base64(ciphertext)` in private `SharedPreferences`, and keeps `android:allowBackup="false"` in `AndroidManifest.xml`.
- **Log Safety**: `RtspUrlBuilder.redactPassword` masks userinfo passwords before URL probing or log formatting.
