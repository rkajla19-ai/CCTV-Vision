# NVR & RTSP Setup Guide

CCTV Vision connects directly to your NVR or IP cameras over local LAN RTSP.

---

## Preparing Your NVR

1. Ensure the NVR is reachable on your local network (e.g., static DHCP lease on your router, such as `192.0.2.10`).
2. Confirm RTSP service is enabled on the NVR (standard port: `554`).
3. Create or verify a dedicated RTSP user account on the NVR (avoid sharing full admin credentials if your NVR supports viewer-only users).
4. Enable **Sub Stream** (`subtype=1` / `/SUB` / lower resolution such as `640×360` H.264/H.265) alongside **Main Stream** on each active channel so multi-camera grid views stay lightweight and responsive.

---

## In-App NVR Configuration

1. Launch **CCTV Vision**.
2. Press **Menu** or **Down** on your TV remote to reveal the top HUD, then select **NVR Setup**.
3. Fill in:
   - **NVR Name**: Display label shown in the HUD (e.g., `A1+ NVR`).
   - **Host / IP**: Local IP or hostname of your NVR (e.g., `192.0.2.10`).
   - **RTSP Port**: Usually `554`.
   - **Username & Password**: Saved encrypted via `AndroidKeyStore`.
   - **Preset**: Choose the RTSP URL pattern matching your NVR firmware (see table below).
   - **Channels**: Number of cameras to configure (`1` to `16`).
   - **Transport**: Keep **`Transport: RTSP over TCP (Recommended)`** enabled over Wi-Fi and most LAN setups to avoid UDP packet loss/reordering artifacts.
4. Click **Test Channel 1 Connection** to verify Channel 1 `SUB` connectivity before saving.

---

## Built-In RTSP Presets

Replace placeholders (`<user>`, `<pass>`, `<host>`, `<port>`) as configured in the app:

| Preset | Main Stream Path | Sub Stream Path |
|---|---|---|
| `A1_PLUS_3110` | `/live/{ch}/MAIN` | `/live/{ch}/SUB` |
| `A1_PLUS_DAHUA` | `/cam/realmonitor?channel={ch}&subtype=0` | `/cam/realmonitor?channel={ch}&subtype=1` |
| `A1_PLUS_HIKVISION` | `/Streaming/Channels/{ch}01` | `/Streaming/Channels/{ch}02` |
| `A1_PLUS_CH` | `/ch{ch2}/0` | `/ch{ch2}/1` |
| `A1_PLUS_LIVE` | `/live/ch{ch2}_0` | `/live/ch{ch2}_1` |
| `CUSTOM_TEMPLATE` | User-defined main URI template | User-defined sub URI template |

### Supported Template Tokens

- `{host}` — Configured NVR host/IP (IPv6 literals are bracketed automatically)
- `{port}` — RTSP port (`554` default)
- `{user}`, `{pass}` — Percent-encoded credentials
- `{ch}`, `{channel}` — 1-based channel index (`1`, `2`, ...)
- `{ch2}`, `{channel2}` — Zero-padded 2-digit channel index (`01`, `02`, ...)
- `{sub}`, `{sub0}` — `0` for `MAIN`, `1` for `SUB`
- `{sub1}` — `1` for `MAIN`, `2` for `SUB`

---

## Stream Tiers & Network Guidelines

- **`Auto` (Recommended)**: Plays `SUB` streams across `4 CAM`, `6 CAM`, `1+5`, and `8 CAM` grids, and switches to `MAIN` stream when entering single-camera Fullscreen.
- **`Sub Stream`**: Forces `SUB` in both grid and fullscreen (useful on weak Wi-Fi or low-memory devices).
- **`Main Stream`**: Forces `MAIN` everywhere (only recommended for small grids on high-bandwidth wired/5 GHz links with sufficient hardware decoder capacity).
- **Offline LAN Operation**: CCTV Vision makes zero cloud calls; as long as your TV and NVR share local LAN/Wi-Fi reachability, live viewing works even when internet WAN access is disconnected.
