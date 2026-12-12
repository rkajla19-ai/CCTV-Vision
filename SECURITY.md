# Security Policy

## Reporting a Vulnerability

If you discover a security or privacy vulnerability in CCTV Vision (for example: credential storage weaknesses, RTSP URL leakage in logs, intent/component exposure, or unsafe deserialization):

1. **Do not** open a public GitHub issue containing exploit details, credentials, or private network captures.
2. Report the finding privately to the repository maintainer via GitHub Private Vulnerability Reporting (Security Advisories tab) or direct private contact.
3. Include a clear description of the affected file/component, reproduction steps using synthetic test values, and potential impact.

## Safe Reporting Rules

When reporting bugs or security issues, **never include**:

- Real NVR IP addresses, hostnames, port-forwarding endpoints, or SSIDs
- Real RTSP usernames, passwords, or URLs containing userinfo
- Unredacted ADB logcat dumps showing private LAN topology or camera streams
- Raw screenshots or video recordings of real surveillance cameras

Use synthetic RFC 5737 addresses (e.g., `192.0.2.10`) and masked credentials (`rtsp://user:****@192.0.2.10:554/...`) in all reports.

## Security Architecture Highlights

- **Encrypted Password Storage**: NVR passwords are encrypted via AES-256-GCM using hardware/OS-backed `AndroidKeyStore` keys (`AndroidKeystoreCredentialStore`).
- **Credential Redaction**: `RtspUrlBuilder.redactPassword` strips userinfo secrets before probing or logging RTSP URLs.
- **Backup Disabled**: `android:allowBackup="false"` is configured in `AndroidManifest.xml` to prevent cloud/ADB backup extraction of app preferences.
- **Cleartext Traffic Scope**: `android:usesCleartextTraffic="true"` is declared solely to support local LAN RTSP TCP/HTTP NVR integrations on private networks.
