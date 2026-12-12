# Contributing to CCTV Vision

Thank you for helping improve CCTV Vision!

## Development Workflow

1. Fork the repository and create a topic branch from `main` (e.g., `fix/rtsp-reconnect-backoff` or `docs/update-nvr-presets`).
2. Keep changes focused and modular—avoid mixing unrelated UI/branding updates with Media3 player lifecycle changes.
3. Follow Kotlin official coding conventions and preserve KDoc comments on public APIs and invariants.

## Commit Guidelines

Use clear, descriptive commit messages scoped to the area modified, for example:

- `player: guard texture surface detachment across rapid channel switches`
- `ui: refine TV focus highlight contrast on fullscreen HUD`
- `docs: document Hikvision RTSP preset mapping`

## Testing & Verification Requirements

Before opening a pull request:

1. Run the full local unit test suite and verify zero failures:
   ```bash
   ./gradlew testDebugUnitTest --rerun-tasks
   ```
2. Verify the debug APK builds cleanly:
   ```bash
   ./gradlew assembleDebug
   ```
3. When modifying playback, Media3 RTSP setup, surface lifecycle, or Android TV navigation/UI:
   - Test on a physical Android TV / Google TV device or Android TV emulator.
   - Include only anonymized/redacted test observations—never attach real NVR IPs, RTSP credentials, or unredacted camera imagery.

## Security & Privacy Checklist for Contributors

- Do not commit `local.properties`, `*.keystore`, `*.jks`, `.apk` binaries, or diagnostic dumps.
- Do not include real NVR hostnames/IPs or passwords in unit tests, comments, documentation, or screenshots (use RFC 5737 `192.0.2.x` documentation addresses or placeholders).
