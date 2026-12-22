# Privacy Policy — Diemleaf

**Effective Date:** 12 December 2026  
**Application:** Diemleaf (`com.crispvanelabs.diemleaf`)

## 1. Summary: Local-First, No Direct App Networking

Diemleaf is built with a **local-first, offline-first architecture**:

- **No Diemleaf account or service:** Diemleaf has no account system, advertising, analytics, or Diemleaf-operated cloud server.
- **No direct Android networking:** The Android app omits `android.permission.INTERNET`; it does not itself send schedule data to a Diemleaf server.
- **Local by default:** Events, reminders, subtasks, settings, and alarm schedules are stored in the app's local database and private storage by default. Android cloud backup of app data is disabled (`android:allowBackup="false"`).
- **Optional provider-backed files:** On Android, a user-selected Storage Access Framework folder can be backed by Google Drive, OneDrive, Dropbox, iCloud Drive, or another document provider. On Apple platforms, user-selected files/folders or the macOS vault folder may also be provider-backed. Diemleaf reads and writes files through the operating system's file APIs; the provider may sync or store them remotely under its own account, terms, and privacy policy. This is separate from Diemleaf's direct networking and means your data is not necessarily device-exclusive.
- **No sale or advertising use:** Diemleaf does not sell schedule data or use it for advertising.

## 2. Permissions Used

Diemleaf requests only the minimum permissions required for core Calendar and Reminder functionality:

- **`POST_NOTIFICATIONS`:** Displays local event alerts and due-reminder notifications on your device (lockscreen-private redaction enabled by default).
- **`USE_EXACT_ALARM`:** Fires core calendar event and reminder alerts at the exact scheduled time, with graceful fallback if restricted.
- **`RECEIVE_BOOT_COMPLETED`:** Reschedules your local alarms automatically after a device restart.

## 3. On-Device Natural-Language Parsing & Transparency

- **Australian Privacy Act 1988 (APP 1.7–1.9 Automated Decision-Making):** Diemleaf does not perform automated decision-making that produces legal or similarly significant effects. Its local natural-language parser is a strictly assistive, user-confirmed tool that runs 100% on-device and never transmits text externally.
- **EU AI Act Article 50 Transparency:** Whenever natural-language parsing assists with drafting an event or reminder, Diemleaf displays a clear on-device provenance indicator (`"Parsed locally"` / `"On-device AI"`) and requires explicit user confirmation before saving.

## 4. Data Portability & Deletion (GDPR / UK GDPR / CCPA / APPs)

You can export schedules using **Settings → Export .ics**. Imported files are read through Android's Storage Access Framework. Your selected Markdown vault may be local or provider-backed:

- **Delete:** Delete items in Diemleaf or remove the app's local data using Android Settings. Uninstalling or clearing local app storage does not necessarily delete files already written to a provider-backed vault; manage those files with the selected provider.
- **Provider access:** You can switch back to the local vault in Settings. Provider account access, synchronization, retention, and deletion are governed by that provider.

## 5. Children's Privacy

Diemleaf collects zero personal data from users of any age and contains no accounts, social feeds, user-generated public content, or advertising.

## 6. Changes to This Policy

Any change to data handling, including provider-backed storage, will be reflected in this policy and the applicable Google Play Data Safety disclosures before release.

## Official Website & Legal Documentation

- **Official Website:** [https://www.crispvanelabs.com/](https://www.crispvanelabs.com/)
- **Privacy Policy:** [https://www.crispvanelabs.com/diemleaf-privacy](https://www.crispvanelabs.com/diemleaf-privacy)
