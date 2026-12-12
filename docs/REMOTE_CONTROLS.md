# TV Remote Controls & Shortcuts

This reference documents **only** the remote key handlers and on-screen buttons actually implemented in CCTV Vision (`LiveMonitorScreen.kt`, `CameraTile.kt`, `FullscreenCameraScreen.kt`, `NvrSetupScreen.kt`).

> **Hardware Note**: Remote control key codes vary slightly across TV brands (some remotes omit dedicated `Menu`, `Info`, or `Page Up/Down` buttons). Every action also has an on-screen D-Pad-accessible button so you never depend on optional physical remote keys.

---

## 1. Multi-Camera Grid Screen

| Remote Key / Action | Result | Implementation Notes |
|---|---|---|
| **D-Pad Up / Down / Left / Right** | Moves focus across camera tiles and top bar buttons | Focused tiles show a cyan border and `OK: Fullscreen` badge |
| **OK / Select / Enter** *(on a camera tile)* | Opens focused camera in **Fullscreen** | Uses `MAIN` stream when `Stream: Auto` is active |
| **Menu** or **Info** *(or select **Controls (Menu)** at bottom-center)* | Shows or hides the top control bar | Top bar auto-hides after **7 seconds** when NVR is streaming |
| **Channel Up** or **Page Up** | Jumps to the next camera grid page | Applies when total enabled channels exceed current grid layout capacity |
| **Channel Down** or **Page Down** | Jumps to the previous camera grid page | Same as pressing **`◀ Pg X/Y`** in the top bar |

### Grid Top Control Bar Buttons
When visible, **Left / Right** moves focus across:
- **`4 CAM`**, **`6 CAM`**, **`1+5`**, **`8 CAM`** — Switch grid layout
- **`◀ Pg X/Y`** and **`▶`** *(shown only when `totalPages > 1`)* — Switch camera pages
- **`Stream: Auto`** / **`Stream: Sub`** / **`Stream: Main`** — Cycle stream quality mode
- **`Reconnect`** — Restart all visible streams
- **`NVR Setup`** — Open NVR configuration
- **`Hide`** — Immediately hide the top control bar

---

## 2. Fullscreen Camera Screen

Fullscreen behavior adapts cleanly depending on whether the bottom HUD bar is currently **hidden** or **visible** (the HUD auto-hides after **5 seconds** of inactivity):

| Remote Key / Action | When Bottom HUD is **Hidden** | When Bottom HUD is **Visible** |
|---|---|---|
| **Left** (`DirectionLeft`) | Switch immediately to **Previous** enabled camera | Move focus left along HUD buttons |
| **Right** (`DirectionRight`) | Switch immediately to **Next** enabled camera | Move focus right along HUD buttons |
| **Channel Down** | Switch to **Previous** enabled camera | Passes through (`DirectionLeft`/`ChannelDown` shortcut only intercepts while HUD is hidden) |
| **Channel Up** | Switch to **Next** enabled camera | Passes through |
| **Up / Down / Menu / Info / OK on video** | Shows the bottom HUD bar | Navigates HUD buttons (**Menu**/**Info** leave HUD visible; clicking/tapping the video surface toggles HUD) |
| **Back** | **Exits Fullscreen** and returns immediately to Grid view | **Exits Fullscreen** and returns immediately to Grid view |

### Fullscreen Bottom HUD Buttons
When visible, default focus lands on **`◀ Prev`**. Available buttons left-to-right:
1. **`◀ Prev`** — Previous enabled channel
2. **`Next ▶`** — Next enabled channel
3. **`Audio: Muted`** / **`Audio: On`** — Instant volume toggle (`player.volume` `0f` ↔ `1f`) without RTSP reconnect
4. **`Stream: AUTO`** / **`Stream: FORCE_SUB`** / **`Stream: FORCE_MAIN`** — Cycle stream quality mode
5. **`Reconnect`** — Manually restart the current fullscreen channel
6. **`Grid View`** — Return to the multi-camera grid

---

## 3. NVR Setup Screen

- **D-Pad Up / Down / Left / Right**: Navigate text fields, preset chips, channel counts, and action buttons (screen scrolls automatically as focus moves).
- **OK / Select**: Activate on-screen keyboard inside text fields (`NVR Name`, `NVR IP / Hostname`, `RTSP Port`, `Username`, `Password`, custom templates, channel labels) or toggle preset/channel/transport pills.
- **Save & Start Monitoring** / **Cancel**: Commit changes or exit setup (note: `Cancel` appears only if an NVR host was already saved previously).

---

## 4. Verification Status

- **Physically verified on Toshiba Google TV**: D-Pad grid navigation, **OK** to open Fullscreen, **Back** to return to Grid, on-screen Fullscreen HUD buttons (`◀ Prev`, `Next ▶`, `Audio: Muted`/`Audio: On`, `Reconnect`, `Grid View`), and Grid top-bar controls.
- **Implemented in source (remote hardware dependent)**: Dedicated `Menu`, `Info`, `Page Up`, `Page Down`, `Channel Up`, and `Channel Down` key shortcuts.
