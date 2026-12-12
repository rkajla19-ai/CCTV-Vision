# Changelog

All notable validated milestones for **CCTV Vision** are documented in this file.

## [1.0.0] - 2026-12-12

### Added — App Branding & Visual Identity
- Designed original **Sentinel Optic** launcher icon combining a geometric security shield, watchful eye contour arcs, and multi-element optical camera lens in dark navy (`#070B14`/`#162744`) with electric cyan (`#38BDF8`/`#7DD3FC`) accents.
- Added adaptive icon vector layers (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`) with all foreground artwork constrained within the circular safe zone.
- Generated anti-aliased legacy launcher icons (`ic_launcher.png`, `ic_launcher_round.png`) across `mdpi` through `xxxhdpi`.
- Added density-matched Android TV launcher banners (`tv_banner.png` at `320×180 dp` across `mdpi`, `xhdpi`, `xxhdpi`).
- Updated `Theme.CCTVVision` `windowBackground` to `#070A0F` for seamless Android 12 launch continuity.

### Fixed & Stabilized — RTSP Playback, Decoder Recovery & Fullscreen Audio
- **Grid & Fullscreen Playback Stability**:
  - Eliminated multi-camera grid `TRACK_TYPE_AUDIO` overhead (`0` active `AudioTrack`s in grid view).
  - Added per-camera buffering presentation debounce (`650 ms` default) so transient micro-stalls do not flash distracting overlays.
  - Added per-camera `VideoFrameMetadataListener` frame-freshness monitoring (`ChannelStabilityController`) to detect stalled hardware decoders even when ExoPlayer remains in `STATE_READY`, triggering isolated single-channel decoder recovery without interrupting healthy cameras.
  - Added staggered stream synchronization (`StreamSyncScheduler`) across layout and tier transitions.
- **MediaTek TV Fullscreen Compatibility**:
  - Unified `FullscreenCameraSurface` on `TextureView` so hardware decoders on Android TV handle high-resolution `MAIN` streams (`>1080p`, up to `2880×1620` AVC/HEVC) reliably without `SurfaceView`/PqLink `NO_MEMORY` rejections.
  - Added `MAIN`-specific `11s` initial connect timeout in `StreamWatchdog` while preserving `8s` for `SUB` streams.
- **Fullscreen Audio Control**:
  - Enabled `TRACK_TYPE_AUDIO` during initial fullscreen `RtspMediaSource` preparation and mapped Mute/Unmute exclusively to `player.volume` (`0f` / `1f`) via `RtspAudioPolicy`, avoiding Media3's cancelled-audio-loader limitation and preserving mute preference across camera switching and reconnects.
