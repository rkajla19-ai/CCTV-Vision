# Troubleshooting Guide

Use this guide to diagnose common setup, network, video, and audio issues on Android TV and Google TV.

> **Important**: Device compatibility varies across Android TV manufacturers, SoCs, and firmware versions. Never share real NVR IP addresses, usernames, passwords, or unredacted camera screenshots when seeking help.

---

## 1. Camera Not Connecting (`CONNECTING` / `RETRYING` / `OFFLINE`)

1. Open **NVR Setup** from the top control bar and verify:
   - **NVR IP / Hostname** and **RTSP Port** (commonly `554`).
   - **Transport** is set to **`Transport: RTSP over TCP (Recommended)`** (many Wi-Fi networks drop UDP RTP packets).
2. Press **Test Channel 1 Connection**:
   - If **`Unreachable`**: your TV cannot open a TCP socket to that IP/port. Check that the NVR is powered on and both TV and NVR are on the same local subnet (not isolated by a guest Wi-Fi SSID or AP/client isolation).
   - If **`Success`** or **`Reachable`**: network connectivity works; check the **A1+ RTSP Stream Format Preset** (next section).
3. Remember: **Internet is not required** for local LAN cameras, **but** your router/Wi-Fi access point between the TV and NVR must stay powered on.

---

## 2. Incorrect RTSP URL or `Authentication failed` (`AUTH ERROR`)

- **Symptom**: Tile shows red **`AUTH ERROR`** or **`Authentication failed`**, or `404` / `454` error messages appear after retries.
- **Fix**:
  1. Re-enter **Username** and **Password** in **NVR Setup** (`Password` is masked; re-type it carefully if unsure).
  2. Check **CH 01 Main** and **CH 01 Sub** preview URLs displayed inside **NVR Setup**.
  3. Try the other built-in presets (`A1+ / Dahua`, `A1+ 3110 NVR 4K`, `A1+ / Hikvision`, `A1+ Standard`, `A1+ Live`), or select **`Custom RTSP Template`** if your camera uses a custom path.
  4. Avoid characters blocked by NVR firmware if authentication still fails (URL-special characters like `@` and spaces are automatically percent-encoded by CCTV Vision, though some older NVR HTTP/RTSP parsers reject unusual symbols).

---

## 3. Black Screen

- **If tile shows `LIVE` but video appears black**:
  - Verify the camera itself is producing video in your NVR's web UI or monitor.
  - Check whether your NVR channel uses an unsupported codec or profile (standard **H.264 / AVC** and **H.265 / HEVC** are supported by most Android TV decoders).
  - Switch the grid stream or fullscreen stream via **Stream: Sub** (`FORCE_SUB`) temporarily to test whether the `SUB` stream decodes cleanly when the `MAIN` stream fails.
- **If many tiles go black in `6 CAM` or `8 CAM` layout**:
  - Your TV hardware may only support 4 simultaneous MediaCodec video decoders. Switch back to **`4 CAM`** (`2×2`).

---

## 4. Buffering or Frozen Image

- **Short micro-stalls** (`< 650 ms`) are debounced automatically and will not show a buffering popup.
- **If `BUFFERING` or `STALLED` appears frequently**:
  1. Confirm **Transport: RTSP over TCP (Recommended)** is enabled.
  2. Move the TV closer to the 5 GHz Wi-Fi access point or connect the TV and NVR via wired Ethernet.
  3. Lower the camera's **Sub Stream** bitrate/resolution on the NVR (e.g., `640×360` at `15–20 fps`, `256–512 kbps`) so 4+ streams share Wi-Fi cleanly.
  4. When a camera shows **`STALLED`** (`Stream stalled — recovering...`), CCTV Vision automatically tears down and recreates **only that channel's decoder** without interrupting other cameras.

---

## 5. MAIN Stream Decoder Compatibility in Fullscreen

- **Issue**: Some Android TV SoCs (such as MediaTek platforms) reject ultra-high-resolution streams (> `1920×1080`, e.g., `2880×1620` or 4K) if rendered on certain hardware overlay surfaces or when decoder memory is tight.
- **Built-in Mitigation**: Fullscreen renders on `TextureView` (`FullscreenCameraSurface`) and allows `11s` initial connect time for `MAIN` streams. This has been physically verified on Toshiba Google TV up to `2880×1620` (AVC and HEVC).
- **If your specific TV model still cannot decode `MAIN` stream**:
  - Press **Up/Down/Menu** in fullscreen and tap **`Stream: AUTO`** -> switch to **`Stream: FORCE_SUB`**, or reduce the camera's Main Stream resolution in your NVR settings (e.g., to `1080p` H.264/H.265).

---

## 6. No Audio or Echo / Repeating Audio in Fullscreen

- **No audio in Grid view**: Expected by design—grid tiles disable `TRACK_TYPE_AUDIO` to save CPU and avoid 4 overlapping microphones.
- **No audio in Fullscreen**:
  1. Press **Up / Down / Menu** to open the bottom HUD and make sure **`Audio: On`** is active (fullscreen always starts muted: **`Audio: Muted`**).
  2. Verify the TV speaker volume is turned up and not muted at the TV OS level.
  3. Verify your NVR **Main Stream** actually includes an audio track and microphone audio is enabled in the NVR channel encoding settings (`audio/g711-mlaw` `8000 Hz` mono was verified on Toshiba Google TV; note some cameras/streams ship with audio disabled or AAC formats that vary by NVR).
- **Echo / repeating sound in Fullscreen**:
  - If the camera is mounted in the same room as the TV, the camera microphone can pick up the TV speaker output and feed it back through the RTSP stream with ~0.5–1s delay. Mute fullscreen audio (`Audio: Muted`) when viewing nearby indoor cameras.

---

## 7. Collecting Safe Diagnostic Information

Before sharing logs or screenshots for troubleshooting:

1. **Sanitize screenshots**: Blur/crop private camera feeds and mask your real LAN IP address (replace real IPs with fictional RFC 5737 placeholders such as `192.0.2.10`).
2. **Capture filtered logcat safely** via ADB:
   ```bash
   adb logcat -d -v time ExoRtspPlayerPool:I ExoPlayerImpl:I *:S
   ```
3. **Inspect logs before sharing** and redact any real IPs (`192.168.x.x`, `10.x.x.x`, public IPs), Wi-Fi SSIDs, MAC addresses, or RTSP credentials. Note that CCTV Vision redacts passwords automatically (`RtspUrlBuilder.redactPassword`), but always verify your full log snippet before posting publicly.
