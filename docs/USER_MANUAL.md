# CCTV Vision User Manual

This manual walks through everyday setup and monitoring on **Android TV** and **Google TV** using your TV remote control.

> **Note on Device Compatibility & Verification**
> Hardware video decoding capacity varies across TVs and Android TV streaming boxes. Features verified directly on a physical **Toshiba Google TV (Android 12)** with 4 cameras (`CAM 01`–`CAM 04`) are noted below, while larger layouts (`6 CAM`, `1+5`, `8 CAM`) and multi-page setups are implemented in code and depend on your TV SoC's simultaneous hardware decoder limits.

---

## 1. First Launch & App Home Screen

1. Open the **Apps** tab on Google TV (or your Android TV launcher) and select **CCTV Vision**.

   ![CCTV Vision on Google TV Launcher](images/tv-launcher-focused.png)

2. When CCTV Vision opens for the first time (before an NVR is configured), you will see the welcome screen:
   - Title: **CCTV Vision**
   - Subtitle: *"Connect your A1+ NVR to monitor 4–8 live RTSP camera feeds on Android TV."*
   - Focused button: **Configure A1+ NVR**
3. Press **OK / Select** on your remote to open **A1+ NVR Configuration**.

Once your NVR is saved, the app launches directly into the live monitoring screen:

![CCTV Vision 4-Camera Live Grid](images/tv-live-grid.png)

Each camera tile displays:
- **Top-left badges**: Channel name (e.g., `CAM 01`), active stream tier (`SUB` or `MAIN`, or `FEATURED · SUB` in `1+5` layout), and video resolution once decoded (e.g., `640×360`).
- **Top-right status pill**: Live connection status (`LIVE`, `CONNECTING`, `BUFFERING`, `STALLED`, `RETRYING`, `OFFLINE`, `AUTH ERROR`, or `IDLE`).
- **Bottom-right focus hint** *(when highlighted)*: **`OK: Fullscreen`**.
- **Top control bar** *(auto-hides after 7 seconds while streaming; press **Menu**, **Info**, or select **Controls (Menu)** at the bottom center to reopen)*.

---

## 2. Adding and Configuring an NVR

You can open setup anytime from the top control bar by selecting **NVR Setup** (`Menu` / `Info` -> navigate to **NVR Setup** -> press **OK**).

### Entering NVR IP, Port, and Credentials

1. **NVR Name**: Friendly label shown at the top-left of the grid HUD (default: `A1+ NVR`).
2. **NVR IP / Hostname**: Local LAN IP address or hostname of your NVR on the same network as your TV (for example, `192.0.2.10`).
3. **RTSP Port**: Standard RTSP port is **`554`** (digits only; valid range `1–65535`).
4. **Username**: RTSP login username on your NVR (default placeholder: `admin`).
5. **Password**: RTSP password for that user. Characters are masked while typing and encrypted on the TV using `AndroidKeyStore` AES-256-GCM before saving.
6. **A1+ RTSP Stream Format Preset**: Choose the path format your NVR uses:
   - `A1+ / Dahua (/cam/realmonitor)`
   - `A1+ 3110 NVR 4K (/live/{ch}/MAIN)`
   - `A1+ / Hikvision (/Streaming/Channels)`
   - `A1+ Standard (/ch01/0)`
   - `A1+ Live (/live/ch01_0)`
   - `Custom RTSP Template` *(reveals **Custom Main Stream Template** and **Custom Sub Stream Template** fields)*
7. **Transport**: Toggle between **`Transport: RTSP over TCP (Recommended)`** (best for Wi-Fi reliability) and **`Transport: UDP Auto`**.
8. Review the read-only **CH 01 Main** and **CH 01 Sub** preview lines (passwords are automatically masked as `****`).
9. Select **Test Channel 1 Connection** to check reachability before saving:
   - Green **`Success: ...`** or **`Reachable (...) — Digest/Basic auth active`** means the TV can reach your NVR's RTSP port.
   - Red **`Unreachable: ...`** means the IP, port, network, or NVR RTSP service is blocking the connection.
10. Select **Save & Start Monitoring** (or **Cancel** if updating an existing setup and you want to discard changes).

> **Offline LAN Streaming Note**
> CCTV Vision connects directly over your local network (`192.0.2.10:554`) and does **not** require internet access. However, your local Wi-Fi router, access point, or Ethernet switch between the TV and the NVR must remain powered on and connected.

---

## 3. Configuring Camera Channels

Inside **A1+ NVR Configuration**:

1. Under **Channels**, choose your NVR channel count preset: **`4 CH (Recommended)`**, **`6 CH`**, **`8 CH`**, **`10 CH`**, or **`16 CH`**.
2. Scroll to **Camera Channel Labels** and select **Edit Channel Labels**.
3. For each channel (`CH 01`, `CH 02`, ...):
   - Edit the channel name shown on tiles and in fullscreen (e.g., `Front Gate`, `Driveway`).
   - Toggle **`ON`** / **`OFF`** next to a channel to enable or disable it without deleting its label.
4. Select **Save & Start Monitoring** to apply changes.

---

## 4. MAIN vs SUB Streams Explained

Most NVRs provide two RTSP streams per camera:

- **SUB Stream (`SUB`)**: Lower resolution and lower bitrate (for example `640×360`). Designed for multi-camera grid views so your TV can decode 4–8 streams smoothly without exhausting hardware video decoder memory or saturating Wi-Fi.
- **MAIN Stream (`MAIN`)**: Full native camera resolution (such as `1920×1080` or `2880×1620`). Uses significantly more Wi-Fi bandwidth and hardware decoder memory.

### Switching Stream Quality Modes

In the Grid top bar or Fullscreen bottom bar, select the **Stream** button to cycle through:

| Grid Label | Fullscreen Label | Behavior |
|---|---|---|
| `Stream: Auto` | `Stream: AUTO` | Uses **SUB** in multi-camera grids and automatically switches to **MAIN** in fullscreen *(Recommended)*. |
| `Stream: Sub` | `Stream: FORCE_SUB` | Uses **SUB** in both grid and fullscreen (useful on slower Wi-Fi or older TV hardware). |
| `Stream: Main` | `Stream: FORCE_MAIN` | Uses **MAIN** in both grid and fullscreen (requires high LAN bandwidth and capable TV hardware decoders). |

---

## 5. Selecting Camera Layouts (1, 4, 6, or 8 Cameras)

- **1 Camera (Single-Camera View)**: Select any camera tile in the grid and press **OK** to open Fullscreen mode (full-screen 1-camera display, with `MAIN` quality in `Auto` mode).
- **Multi-Camera Grid Layouts** *(from the Grid top control bar)*:
  - **`4 CAM`** *(2×2 grid — physically verified on Toshiba Google TV)*
  - **`6 CAM`** *(3×2 grid — depends on TV hardware decoder capacity)*
  - **`1+5`** *(Featured camera in large top-left slot + 5 smaller tiles — depends on TV hardware decoder capacity)*
  - **`8 CAM`** *(4×2 grid — depends on TV hardware decoder capacity)*

*(Dedicated 2-camera or 3-camera split layouts are not separate grid presets; to monitor fewer than 4 cameras, use `4 CAM` and turn unused channels `OFF` in **NVR Setup** -> **Edit Channel Labels**.)*

If you enable more channels than fit on one grid page (e.g., `8 CH` or `16 CH` viewed in `4 CAM`), pagination buttons **`◀ Pg X/Y`** and **`▶`** appear in the top control bar (you can also use remote **Page Up / Channel Up** and **Page Down / Channel Down** keys).

---

## 6. Navigating with the TV Remote, Fullscreen & Camera Switching

1. **Navigate Grid**: Press **D-Pad Up / Down / Left / Right** to highlight any camera tile (highlighted with a bright cyan border and `OK: Fullscreen` pill).
2. **Open Fullscreen**: Press **OK / Center** on the highlighted tile.
3. **Show / Hide Controls**:
   - In Grid mode: Press **Menu** or **Info** (or focus and press **Controls (Menu)** at bottom-center). The bar auto-hides after **7 seconds**; choose **Hide** to dismiss it immediately.
   - In Fullscreen mode: The bottom bar auto-hides after **5 seconds**. Press **Up**, **Down**, **Menu**, **Info**, or click/tap the video to bring it back.
4. **Switch Cameras in Fullscreen**:
   - When the bottom HUD is **hidden**: press **Left** (`◀`) for the previous enabled camera or **Right** (`▶`) for the next enabled camera (or **Channel Down / Channel Up**).
   - When the bottom HUD is **visible**: select **`◀ Prev`** or **`Next ▶`** and press **OK**.

---

## 7. Audio Mute / Unmute

- **Grid Mode**: Audio is **intentionally disabled** in multi-camera grid mode so multiple camera microphones do not play simultaneously or overload the TV audio pipeline.
- **Fullscreen Mode**:
  1. Press **Up**, **Down**, **Menu**, or **Info** (if the HUD is hidden) to display the bottom bar.
  2. Navigate to **`Audio: Muted`** / **`Audio: On`** and press **OK**.
  3. Audio starts immediately without restarting the video stream.
  4. Your mute/unmute choice is remembered when pressing **`◀ Prev` / `Next ▶`** or **`Reconnect`**, and audio is automatically released again when you return to the grid.

> **Important Note for Indoor Cameras**
> If a camera with a built-in microphone sits in the same room as the TV speakers, turning on audio may cause an echo or feedback loop as the camera picks up sound from the TV. Keep **`Audio: Muted`** when viewing nearby indoor cameras.

---

## 8. Reconnection & Status Indicators

Each camera operates independently—one slow or disconnected camera will not stop the others:

| Status Pill | Meaning | User Action Needed |
|---|---|---|
| `LIVE` *(green)* | Video frames are arriving and rendering cleanly | None |
| `CONNECTING` *(blue)* | Opening RTSP connection and waiting for first frame | Wait a few seconds (`8s` SUB / `11s` MAIN initial timeout) |
| `BUFFERING` *(blue)* | Stream buffer refilling (only shown if stall lasts > `650 ms`) | Automatic recovery |
| `STALLED` *(amber)* | Audio or socket open, but rendered video froze (> `4.5s`) | App automatically resets that single channel's decoder |
| `RETRYING` *(amber)* | Automatic reconnect attempt in progress (`2s` -> `4s` -> `8s` -> `15s` backoff) | Wait or press **Reconnect** |
| `OFFLINE` *(red)* | Channel failed consecutive retries (escalates at attempt 3; max 5 auto-retries) | Check NVR/camera power or press **Reconnect** |
| `AUTH ERROR` *(red)* | NVR returned `401 Unauthorized` | Open **NVR Setup** and re-enter Username / Password |

Manual **Reconnect** buttons exist in both the Grid top bar (reconnects all active slots cleanly) and Fullscreen bottom bar (reconnects the current channel).

---

## 9. Exiting Fullscreen & Returning to Grid

From Fullscreen mode, do either of the following:
- Press the **Back** button on your TV remote, **or**
- Show the bottom HUD and select **`Grid View`**.

All grid tiles resume `SUB` monitoring (when in `Auto` mode), and fullscreen audio resources are released cleanly.

---

## Verified vs. Untested Behavior Summary

- **Physically verified on Toshiba Google TV (Android 12)**: Google TV app icon launch, first-launch `4 CAM` (`2×2`) `SUB` live playback across `CAM 01`–`CAM 04`, `MAIN` fullscreen playback on `TextureView` up to `2880×1620` (AVC and HEVC), fullscreen `Audio: Muted` ↔ `Audio: On` toggling, `◀ Prev` / `Next ▶` camera switching, `Reconnect`, returning to grid, and debounced buffering overlays.
- **Implemented & unit-tested (hardware behavior varies by TV model)**: `6 CAM`, `1+5`, `8 CAM` layouts, `10 CH` / `16 CH` pagination, `Channel Up/Down` and `Page Up/Down` remote shortcuts, `Custom RTSP Template`, `UDP Auto` transport, and OEM-specific `Info`/`Menu` keys on third-party remotes.
