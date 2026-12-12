# Installation Guide

CCTV Vision targets **Android TV** and **Google TV** devices running **Android 8.0 (API 26) or newer** with `android.software.leanback`.

---

## Prerequisites

- An Android TV or Google TV device connected to the same local network (LAN / 5 GHz Wi-Fi / Ethernet) as your NVR.
- **Developer Options** enabled on the TV (Settings -> System -> About -> click *Android TV OS build* 7 times) with **USB debugging** or **Network / Wireless debugging** turned on.
- Android SDK Platform-Tools (`adb`) installed on your workstation.

---

## Option 1: Build from Source & Install via ADB

1. Clone the repository:
   ```bash
   git clone https://github.com/<your-account>/CCTV-Vision.git
   cd CCTV-Vision
   ```
2. Configure Android SDK path (if `ANDROID_HOME` is not already set) by creating `local.properties`:
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```
3. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
   *(On Windows PowerShell: `.\gradlew.bat assembleDebug`)*
4. Connect to your Android TV / Google TV over ADB and install:
   ```bash
   adb connect <TV_IP>:5555
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
5. Accept the **Allow USB debugging** prompt on the TV screen if connecting for the first time.

---

## Option 2: Sideload an Existing APK

If installing from a locally built APK:

```bash
adb connect <TV_IP>:5555
adb install -r path/to/app-debug.apk
```

After installation:
- On **Google TV**, open the **Apps** tab and scroll to **CCTV Vision** under **Your apps**.
- Or launch directly via ADB:
  ```bash
  adb shell am start -n com.cctvvision/.MainActivity
  ```

---

## Device Compatibility Notes

- **Leanback Requirement**: `AndroidManifest.xml` declares `<uses-feature android:name="android.software.leanback" android:required="true" />`. Standard phones/tablets without Leanback support will treat the APK as TV-targeted, though `android.hardware.touchscreen` is marked `required="false"` so touch/mouse inputs also work when testing.
- **Hardware Decoder Limits**: Simultaneous `4 CAM` (`2×2`), `6 CAM`, and `8 CAM` grid views depend on how many concurrent MediaCodec hardware video decoders your TV SoC supports. Keeping **Stream Quality** on **Auto** (`SUB` streams in grid, `MAIN` stream in fullscreen) keeps decoder memory/bandwidth usage within TV SoC limits.
- **Landscape Lock**: `MainActivity` locks orientation to `landscape` for widescreen TV presentation.
