# Quick Start Guide

Get your first live camera grid running on Android TV or Google TV in a few minutes.

---

## Before You Install

Make sure you have:

1. An **Android TV or Google TV** device running Android 8.0 (API 26) or newer.
2. An **RTSP-capable NVR or IP camera** connected to the **same local network (LAN / Wi-Fi)** as your TV.
3. Your NVR details handy *(example fictional values shown below)*:
   - **NVR Local IP**: e.g., `192.0.2.10`
   - **RTSP Port**: `554` *(standard)*
   - **Username & Password**: e.g., `viewer` / `YOUR_RTSP_PASSWORD`
   - **Channel count & firmware preset** (Dahua/A1+, Hikvision, etc.)

*(If you still need to sideload the app, see [INSTALLATION.md](INSTALLATION.md).)*

---

## Step-by-Step First-Time Setup

### Step 1 — Launch CCTV Vision
1. Open **Apps** -> **CCTV Vision** from your TV launcher.

   ![CCTV Vision App Icon on Google TV](images/tv-launcher-focused.png)

2. On the welcome card, press **OK** on **Configure A1+ NVR**.

### Step 2 — Enter Fictional Example NVR Settings (Replace with Yours)
1. Fill out the **A1+ NVR Configuration** form:
   - **NVR Name**: `Home NVR`
   - **NVR IP / Hostname**: `192.0.2.10` *(replace with your real LAN IP)*
   - **RTSP Port**: `554`
   - **Username**: `viewer` *(replace with your NVR username)*
   - **Password**: `YOUR_RTSP_PASSWORD`
2. Select your matching **A1+ RTSP Stream Format Preset** (for example, **`A1+ / Dahua (/cam/realmonitor)`**).
3. Leave **Channels** on **`4 CH (Recommended)`** and **Transport** on **`Transport: RTSP over TCP (Recommended)`**.

### Step 3 — Verify Reachability & Save
1. Select **Test Channel 1 Connection** and press **OK**.
2. Confirm you see **`Success: ...`** or **`Reachable (...) — Digest/Basic auth active`**.
   - If you see **`Unreachable: ...`**, verify your TV and NVR are on the same local subnet and port `554` is enabled on the NVR (see [TROUBLESHOOTING.md](TROUBLESHOOTING.md)).
3. Navigate to the top-right and press **OK** on **Save & Start Monitoring**.

### Step 4 — Confirm First Live Playback
1. Within a few seconds, all active tiles transition from **`CONNECTING`** to green **`● LIVE`**.

   ![4-Camera Live Grid](images/tv-live-grid.png)

2. Use **D-Pad** arrows to highlight **`CAM 01`** and press **OK** to test Fullscreen (`MAIN` stream when `Stream: Auto` is active).
3. Press **Back** on your remote anytime to return to the multi-camera grid.

---

## Next Guides

- Full remote buttons & HUD controls: [REMOTE_CONTROLS.md](REMOTE_CONTROLS.md)
- Detailed features, layouts, and audio controls: [USER_MANUAL.md](USER_MANUAL.md)
- NVR presets & offline LAN notes: [NVR_SETUP.md](NVR_SETUP.md)
