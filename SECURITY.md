# Security Policy — Diemleaf

## Supported Versions

| Version | Supported |
| :--- | :--- |
| `0.x` / `1.x` (Current Release) | Yes |

## Security Architecture Highlights (OWASP MASVS v2.1)

- **Zero Network Attack Surface (v1.0):** `android.permission.INTERNET` is omitted from the application manifest.
- **IPC Isolation:** Internal broadcast receivers (`AlarmFiredReceiver`, `NotificationActionReceiver`) are strictly non-exported (`android:exported="false"`). System receivers validate intent actions against an explicit allowlist.
- **Untrusted `.ics` Defense:** RFC 5545 import enforces a strict `10 MB` byte cap, `2,000`-item ceiling, bounded recurrence expansion, and HTML/script/control-character sanitization.
- **Release Hardening:** R8 full mode (`isMinifyEnabled = true`, `isShrinkResources = true`), release `android.util.Log` stripping, and `android:allowBackup="false"`.

## Reporting a Vulnerability (EU CRA Art. 14 Readiness)

If you discover a security vulnerability in Diemleaf, **please do not open a public issue**.

1. Use **GitHub Private Vulnerability Reporting** under this repository's **Security → Advisories** tab.
2. Include reproduction steps, affected version/module, and potential impact.
3. **Response Targets:**
   - **Acknowledgement:** Within **24 hours** for actively exploited or critical vulnerabilities (within 72 hours for all other reports).
   - **Assessment & Remediation:** Coordinated patch release and advisory publication in alignment with EU Cyber Resilience Act (CRA) Article 14 timelines.
