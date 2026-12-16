# Privacy Policy — Diemleaf

**Effective Date:** 12 December 2026  
**Application:** Diemleaf (`com.crispvanelabs.diemleaf`)

## 1. Summary: Zero Data Collection

Diemleaf is built with a **strict zero-PII, local-first, offline-first architecture**:

- **No Personal Data Collected:** Diemleaf does **not** collect, transmit, sell, rent, or share any personal information, calendar events, reminders, contacts, location data, advertising IDs, or usage analytics.
- **No `INTERNET` Permission:** The v1.0 Android application omits `android.permission.INTERNET` entirely, providing OS-enforced assurance that your schedules remain exclusively on your device.
- **No User Accounts or Cloud Servers:** All events, reminders, subtasks, and alarm schedules are stored locally in your device's private application sandbox.
- **Cloud Backup Excluded:** Unencrypted Android cloud backup of the local schedule database is disabled (`android:allowBackup="false"`).

## 2. Permissions Used

Diemleaf requests only the minimum permissions required for core Calendar and Reminder functionality:

- **`POST_NOTIFICATIONS`:** Displays local event alerts and due-reminder notifications on your device (lockscreen-private redaction enabled by default).
- **`USE_EXACT_ALARM`:** Fires core calendar event and reminder alerts at the exact scheduled time, with graceful fallback if restricted.
- **`RECEIVE_BOOT_COMPLETED`:** Reschedules your local alarms automatically after a device restart.

## 3. On-Device Natural-Language Parsing & Transparency

- **Australian Privacy Act 1988 (APP 1.7–1.9 Automated Decision-Making):** Diemleaf does not perform automated decision-making that produces legal or similarly significant effects. Its local natural-language parser is a strictly assistive, user-confirmed tool that runs 100% on-device and never transmits text externally.
- **EU AI Act Article 50 Transparency:** Whenever natural-language parsing assists with drafting an event or reminder, Diemleaf displays a clear on-device provenance indicator (`"Parsed locally"` / `"On-device AI"`) and requires explicit user confirmation before saving.

## 4. Data Portability & Deletion (GDPR / UK GDPR / CCPA / APPs)

Because all data resides solely on your device, you retain complete control at all times:

- **Export:** Export your schedules to standard RFC 5545 `.ics` files at any time via **Settings → Export .ics** using Android's Storage Access Framework.
- **Delete:** Delete individual items inside the app, clear app storage in Android Settings, or uninstall Diemleaf to permanently remove all local data immediately.

## 5. Children's Privacy

Diemleaf collects zero personal data from users of any age and contains no accounts, social feeds, user-generated public content, or advertising.

## 6. Changes to This Policy

If future versions introduce optional features that alter data handling, this policy and the Google Play Data Safety section will be updated prior to release, and any such feature will remain strictly opt-in.

## Official Website & Legal Documentation

- **Official Website:** [https://www.crispvanelabs.com/](https://www.crispvanelabs.com/)
- **Privacy Policy:** [https://www.crispvanelabs.com/diemleaf-privacy](https://www.crispvanelabs.com/diemleaf-privacy)
