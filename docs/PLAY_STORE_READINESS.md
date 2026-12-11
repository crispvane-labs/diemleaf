# Google Play Store Readiness & Reviewer Declaration Kit — Diemleaf

> **Baseline Date:** 12 December 2026  
> **Application ID:** `com.crispvanelabs.diemleaf`  
> **Verified RC Build:** `app-release.aab` (`4.42 MB`, `targetSdk = 36`, `minSdk = 26`, R8 full mode DEX `2.69 MB` uncompressed / `1.27 MB` compressed, 16 KB ELF alignment 100% verified, zero `INTERNET` permission)

---

## 1. Exact Alarm Permissions Declaration (`USE_EXACT_ALARM`)

**Play Console Path:** `Policy and programmes → App content → Permissions declaration → Exact alarm`

- **Eligible Category:** Calendar app showing event notifications.
- **Copy-Ready Reviewer Justification:**
  > Diemleaf is an integrated Calendar and Reminders application. Its core user-facing functionality is displaying a monthly/daily calendar and firing precise, user-scheduled notifications for Calendar Events and time-blocked tasks at the exact minute selected by the user (including pre-event alerts such as 15 minutes or 2 hours before an appointment). All scheduling is 100% local and user-initiated; the app has no `INTERNET` permission and performs no background network polling. If exact alarm scheduling is ever restricted by the OS, Diemleaf degrades gracefully to inexact alarms without crashing and surfaces status in **Settings → Alarm & Notification Health**.

---

## 2. Data Safety Form Mapping

**Play Console Path:** `Policy and programmes → App content → Data safety`

| Question | Answer | Technical Proof |
| :--- | :--- | :--- |
| Does your app collect or share any of the required user data types? | **No** | `android.permission.INTERNET` is omitted from the merged release manifest; zero analytics, crash-reporting, or ad SDKs are included. |
| Is all of the user data collected by your app encrypted in transit? | **N/A (No data collected)** | 100% offline local Room storage (`android:allowBackup="false"`). |
| Do you provide a way for users to request that their data is deleted? | **N/A (No accounts / No off-device data)** | Users can delete items in-app, clear storage, or uninstall at any time. |
| Privacy Policy URL | `<live-public-https-privacy-policy-url>` | Host `PRIVACY.md` content on a live HTTPS static page before upload. |

---

## 3. Store Listing Copy (Policy-Safe & Trademark-Clean)

- **App Name (`<= 30 chars`):** `Diemleaf: Calendar & Reminders` *(30 chars)*
- **Short Description (`<= 80 chars`):**
  > `Private offline calendar & reminders in one unified timeline. Zero accounts.` *(76 chars)*
- **Full Description Highlights:**
  - Unifies Calendar Events, Reminders, and Time-Blocked tasks in one clean timeline.
  - 100% offline with zero accounts, zero tracking, and zero `INTERNET` permission.
  - Natural-language Quick-Add (`"Dentist next Thu 2:30pm for 45m, 2h before"`) parsed locally on-device.
  - DST-safe recurring schedules, reliable local notifications with inline Complete/Snooze actions, Jetpack Glance Today widget, and standard `.ics` import/export.
  - Designed for Android 16 phones, foldables, and tablets with Material 3 Adaptive UI and WCAG 2.2 AA accessibility.

---

## 4. Visual Asset Checklist (Strip EXIF/PNG Metadata Before Upload)

- [ ] **App Icon:** `512 × 512 px`, 32-bit PNG, max `1024 KB`, original Diemleaf artwork (no Google/Android/government seals).
- [ ] **Feature Graphic:** `1024 × 500 px`, 24-bit PNG (no alpha) or JPEG, max `15 MB`.
- [ ] **Phone Screenshots (min 2, recommended 4–6):** 16:9 or 9:16, min `320 px` / max `3840 px`, capturing real `Today`, `Calendar`, `Reminders`, `Quick-Add`, and `Settings` screens.
- [ ] **7-inch & 10-inch Tablet Screenshots:** Adaptive `NavigationSuiteScaffold` layout verified on large screens.

---

## 5. Regulatory & 2026–2027 Compliance Gate

- [ ] **EU DSA Trader / Non-Trader Status:** Verified in Google Play Console before EU distribution.
- [ ] **IARC Content Rating:** Complete questionnaire (Expected: Everyone / PEGI 3 — no UGC, chat, ads, IAP, or location sharing).
- [ ] **16 KB Memory Page Size (1 Feb 2027 Mandate):** Verified `PT_LOAD` align = `16384` on all 64-bit `.so` libs (`arm64-v8a` & `x86_64`).
- [ ] **Memory P90 & DEX 25% Optimization (15 Feb 2027 Mandate):** R8 full mode active (`2.69 MB` DEX, `< 10 MB` cap); zero large cached bitmaps; monitor Android Vitals P90 after launch.
- [ ] **Australian Privacy Act (10 Dec 2026 APP 1.7–1.9) & EU AI Act Art. 50:** Non-ADM statement in `PRIVACY.md` + visible `"Parsed locally"` provenance pill in Quick-Add UI.

---

## 6. Personal Account Closed Testing Plan (14 Continuous Days)

1. **Signing Key:** Generate an isolated off-repo upload keystore (never committed to Git) and enroll in **Play App Signing**.
2. **Closed Testing Track:** Upload signed `app-release.aab` to a Closed Testing track.
3. **Tester Pool (Buffer Above 12 Minimum):** Onboard **16–20 opted-in active Android testers** for **14 continuous days**.
4. **Tester Verification Checklist:**
   - Capture events & reminders via `+` Quick-Add (`"Dentist tomorrow 2:30pm for 45m, 2h before"`).
   - Verify items appear immediately in **Today**, **Calendar** month dots, **Reminders**, and the **Glance Today Widget**.
   - Test one-tap **Time-block** on a reminder and inline notification **Complete / Snooze 15m / Snooze 1h** actions.
   - Test **Settings → Export .ics** and **Import .ics** round-trip and reboot alarm recovery.
5. **Production Access & Phased Rollout:** After 14 continuous days with clean crash/ANR vitals, apply for Production Access and roll out via phased percentage (`10% → 25% → 50% → 100%`).
