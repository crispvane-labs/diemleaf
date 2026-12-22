# Architectural Blueprint: Integrated Android Reminders & Calendar App

> **Document Status:** Phase 1 Complete — Brand Cleared & Locked (Ready for Phase 2 Scaffolding)  
> **Official App Name:** **Diemleaf** *(Locked 12 December 2026 via Phase 1 Step 3 clearance)*  
> **Android Application ID:** `com.crispvanelabs.diemleaf`  
> **Neutral Git Identity:** `Diemleaf Contributors <contributors@users.noreply.github.com>`  
> **Baseline Verification Date:** 12 December 2026  
> **Target Platform:** Android (Phones, Foldables, Tablets) — Google Play Store  
> **Architecture Style:** Local-First, Offline-First Clean Architecture (Kotlin + Jetpack Compose + Room + On-Device AI)

---

## 1. Executive Summary & Unified Product Vision

Most mobile productivity workflows force users to split their time across two disconnected apps: a **Calendar** for fixed appointments and a **Reminders / To-Do** app for tasks. That split breaks daily planning, hides task overload from time blocks, and creates duplicate notifications.

This blueprint defines a **single, integrated Android Reminders & Calendar application** built on a **unified temporal data model**, **local-first storage**, **reliable exact/inexact alarm scheduling**, and **on-device natural-language capture**.

### Core Architectural Pillars
1. **Single Unified Engine (Not Two Bolted-Together Apps):** Events, floating reminders, time-pinned reminders, and time-blocked tasks share one normalized local database and one unified timeline UI—allowing any reminder to be dragged onto the calendar without duplicating data.
2. **Local-First by Design:** No user accounts, Diemleaf-operated cloud servers, telemetry SDKs, ad trackers, or cloud LLM transmission of personal schedules. Data is stored on-device by default. Users may choose a folder supplied by Android's Storage Access Framework for the Markdown vault or ICS files; a cloud-backed document provider may synchronize those files remotely under its own terms and privacy policy.
3. **Android 16 (API 36) Native Excellence:** Built with 100% Kotlin, Jetpack Compose (Material 3 Adaptive), Edge-to-Edge, Predictive Back, Jetpack Glance widgets, and strict compliance with Google Play's **1 February 2027** 16 KB page-size mandate and **15 February 2027** Memory P90 and DEX optimization mandates.
4. **Offline-First Two-Tier Local AI:** Instant deterministic Kotlin NLP parsing on 100% of Android devices, seamlessly enhanced by **ML Kit GenAI / Gemini Nano via AICore** on supported hardware—adding **0 MB** to the `.aab` bundle and incurring **\$0** cloud cost.
5. **Global Legal, Store & Security Compliance by Design:** Engineered from day one for OWASP MASVS v2.1, WCAG 2.2 AA accessibility, Australian Privacy Act 1988 (including 10 Dec 2026 APP 1.7–1.9 ADM transparency), GDPR, EU AI Act Art. 50, EU CRA Art. 14, and Google Play Developer Program Policies.

---

## 2. Date-Stamped Regulatory, Legal & Google Play Compliance Gate (12 December 2026)

### 2.1 Android & Google Play Technical Mandates

| Requirement | Effective / Deadline | Architectural Enforcement |
| :--- | :--- | :--- |
| **Target API Level (`API 36`)** | Active (since 31 Aug 2026) | `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26` (native `java.time` without heavy desugaring; covers >99% active devices). |
| **16 KB Memory Page Size** | **1 February 2027** | Pure Kotlin/Jetpack stack avoids unnecessary native `.so` binaries. Any native library (if ever added) must be compiled with NDK r28+ and verified for 16 KB ELF alignment (`readelf -l` + Android 16 16 KB emulator). |
| **Memory Usage Optimization (P90)** | **15 February 2027** | Keep anonymous RSS + swap and bitmap memory well below Play Console Android Vitals P90 thresholds on phones & tablets: vector drawables only, zero large cached bitmaps, Paging/windowed calendar rendering, lifecycle-aware state collection (`collectAsStateWithLifecycle`). |
| **DEX Code Optimization (`>= 25%`)** | **15 February 2027** | Enable R8 full mode (`isMinifyEnabled = true`, `isShrinkResources = true`) across all release builds; verify `>= 25%` optimization/shrinking/obfuscation in Play Console App Bundle Explorer. |
| **AAB Download Size Budget** | Active | Target compressed `.aab` base download **< 15 MB** (well under Google Play's 200 MB base cap); measure every RC with `bundletool get-size total`. |
| **Exact Alarm Policy (`USE_EXACT_ALARM` vs. `SCHEDULE_EXACT_ALARM`)** | Active (Strict Enforcement) | Google Play restricts `USE_EXACT_ALARM` strictly to **Alarm Clock** and **Calendar** apps, requiring a Play Console **Permissions Declaration**. Because core Calendar event alerts are a primary function, the app qualifies for `USE_EXACT_ALARM`—**and** the `AlarmScheduler` abstraction includes a clean fallback path to `SCHEDULE_EXACT_ALARM` + `canScheduleExactAlarms()` / inexact `WorkManager` alerts if permissions are restricted or policy shifts. Block accidental third-party manifest injection via `tools:node="remove"` checks. |
| **Play Age Signals API** | **1 Jan 2027** (CA AB 1043 / TX SB 2420) | Local-first utility with no accounts, UGC, ads, or social features; maintain an isolated `AgeComplianceGate` seam if age-gated features are ever introduced. |
| **Personal Account Closed Testing** | Active | Plan **16–20 opted-in active testers** (buffer above mandatory 12) for **14 continuous days** in Google Play Closed Testing prior to Production Access application. |

### 2.2 Global Legal & Alphabet Ecosystem Compliance Matrix

- **Australian Law:**
  - *Privacy Act 1988 & APPs (including 10 Dec 2026 APP 1.7–1.9 Automated Decision-Making disclosures):* Disclose the local-first default and optional provider-backed folder storage accurately. State in `PRIVACY.md` and the live Privacy Policy that on-device NLP parsing is user-confirmed assistive parsing, not automated decision-making with legal or similarly significant effects.
  - *Australian Consumer Law (ACL):* Non-excludable consumer guarantees respected; truthful store descriptions and screenshots.
  - *Copyright & Trade Marks:* Original code, icons, and assets; mandatory pre-code IP Australia TM Checker + ATMS Nice Class 9 & 42 clearance before finalizing brand name.
- **International Law:**
  - *GDPR / UK GDPR & CCPA/CPRA:* Minimize data by default; explain that clearing local app data or uninstalling does not necessarily remove files already written to a provider-backed folder.
  - *EU AI Act Art. 50:* Visible in-UI indicator (`"Parsed on-device"`) whenever Gemini Nano / local AI assists with natural-language parsing or agenda summaries.
  - *EU Cyber Resilience Act (CRA) Art. 14 (active 11 Sept 2026; full compliance 11 Dec 2027):* Generate CycloneDX/SPDX SBOM per release, publish `SECURITY.md` with vulnerability intake process, and maintain 24h/72h ENISA patch readiness.
  - *European Accessibility Act (EAA) / WCAG 2.2 AA:* Full TalkBack support, `>= 48x48 dp` touch targets, `>= 4.5:1` text contrast, and 200% font-scaling resilience.
  - *EU DSA:* Verify Trader/Non-Trader status in Google Play Console.
- **Alphabet & Google Play Policies:**
  - Reassess Google Play Data Safety answers for optional user-selected provider-backed files; do not make a blanket “No data collected/shared” claim solely because the app omits `INTERNET` or analytics SDKs.
  - Zero government seals or deceptive UI elements (10 Dec 2026 Deceptive Behavior update).
  - Zero personal developer PII, local filesystem paths, or signing secrets in Git/GitHub repositories.

---

## 3. High-Level System Architecture

The application follows **Unidirectional Data Flow (UDF)** with **Clean Architecture** and strict feature/core Gradle modularization.

```mermaid
flowchart TD
    subgraph UI["Presentation Layer (Jetpack Compose + Material 3 Adaptive)"]
        Agenda["Agenda / Today Screen"]
        Cal["Calendar Views (Month / Week / 3-Day / Day)"]
        Rem["Reminders Lists & Smart Filters"]
        QuickAdd["Quick-Add Omnibox Sheet"]
        Widgets["Jetpack Glance Widgets"]
        Settings["Settings, .ics Interop & Alarm Health"]
    end

    subgraph Domain["Domain Layer (:core:model + Use Cases)"]
        UC_Schedule["ScheduleItem Use Cases (CRUD, Time-Block, Complete, Snooze)"]
        UC_Recur["RFC 5545 Recurrence Expander (DST-Safe)"]
        UC_NLP["NaturalLanguageCapture Pipeline"]
        UC_Interop["RFC 5545 .ics Import / Export"]
    end

    subgraph Data["Data & System Layer"]
        Room["Room SQLite + FTS5 (:core:database)"]
        DS["Preferences DataStore (:core:datastore)"]
        Alarm["AlarmScheduler + BroadcastReceivers (:core:scheduling)"]
        WM["WorkManager Horizon Refresher"]
        Tier1["Tier 1: Deterministic Kotlin NLP Parser"]
        Tier2["Tier 2: ML Kit GenAI / Gemini Nano (AICore)"]
    end

    Agenda & Cal & Rem & QuickAdd & Widgets & Settings --> Domain
    UC_Schedule --> Room
    UC_Schedule --> Alarm
    UC_Recur --> Room
    UC_Recur --> WM
    WM --> Alarm
    UC_NLP --> Tier1
    UC_NLP -.->|"Optional on supported hardware"| Tier2
    UC_Interop --> Room
    Settings --> DS
```

### 3.1 Gradle Multi-Module Structure

| Module | Responsibility | Dependencies |
| :--- | :--- | :--- |
| `:app` | Application entry point, Hilt DI graph, adaptive `NavigationSuiteScaffold`, manifest permissions, ProGuard/R8 rules. | All `:feature:*` and `:core:*` |
| `:core:model` | Pure Kotlin domain models (`ScheduleItem`, `RecurrenceRule`, `AlertOffset`, `ItemKind`, `ParsedDraft`), `java.time` value objects. | Pure Kotlin JVM (zero Android SDK dependency) |
| `:core:database` | Room database, entities, DAOs, FTS5 virtual tables, schema export (`schemas/`), versioned migrations. | `:core:model`, Room |
| `:core:datastore` | Typed user preferences (default view, start of week, default snooze, theme, lockscreen privacy mode, AI toggle). | Jetpack DataStore |
| `:core:scheduling` | `AlarmManager` abstraction (`USE_EXACT_ALARM` + `SCHEDULE_EXACT_ALARM` fallback), `WorkManager` rolling horizon worker, system `BroadcastReceiver`s, Notification channels & inline actions. | `:core:model`, `:core:database`, WorkManager |
| `:core:nlp` | `NaturalLanguageParser` interface, Tier 1 deterministic Kotlin parser, Tier 2 optional ML Kit GenAI (`Gemini Nano` / AICore) adapter with strict schema validator. | `:core:model` |
| `:core:interop` | RFC 5545 `.ics` (`VEVENT` + `VTODO`) streaming parser/serializer with DoS limits, plus SAF encrypted JSON backup/restore. | `:core:model` |
| `:core:designsystem` | Material 3 Expressive typography, dynamic color tokens, WCAG 2.2 AA contrast-checked surfaces, reusable chips/cards/dividers. | Compose Material 3 |
| `:feature:agenda` | Unified Today & Upcoming timeline combining calendar events and reminders chronologically. | `:core:model`, `:core:designsystem` |
| `:feature:calendar` | Month, Week, 3-Day, and Day time-grid views with drag-to-timeblock for reminders. | `:core:model`, `:core:designsystem` |
| `:feature:reminders` | Smart lists (Inbox, Today, Scheduled, Flagged, Completed), custom lists, priority badges, nested subtasks. | `:core:model`, `:core:designsystem` |
| `:feature:quickadd` | Natural-language omnibox bottom sheet with live editable chips and on-device AI provenance badge. | `:core:model`, `:core:nlp`, `:core:designsystem` |
| `:feature:widgets` | Jetpack Glance home-screen widgets (Unified Today Agenda + Quick-Add shortcut). | `:core:model`, `:core:database`, Glance |
| `:feature:settings` | Local-first privacy information, `.ics` Import/Export, Alarm & Notification Health diagnostic panel, Accessibility & Theme controls. | `:core:datastore`, `:core:interop`, `:core:scheduling` |

---

## 4. Unified Temporal Data Model (Single Source of Truth)

A unified database schema eliminates synchronization bugs between calendar events and reminders while keeping queries fast and memory-light.

### 4.1 Entity-Relationship Overview

```mermaid
erDiagram
    COLLECTION ||--o{ SCHEDULE_ITEM : contains
    SCHEDULE_ITEM ||--o{ SUBTASK : has
    SCHEDULE_ITEM ||--o{ ALERT_RULE : defines
    SCHEDULE_ITEM ||--o{ RECURRENCE_EXCEPTION : overrides
    SCHEDULE_ITEM ||--o{ ALARM_TRIGGER : materializes
    SCHEDULE_ITEM }o--o{ TAG : labeled_with

    COLLECTION {
        string id PK
        string name
        string color_token
        string icon_key
        int sort_order
        bool is_visible
    }

    SCHEDULE_ITEM {
        string id PK
        string collection_id FK
        string kind "EVENT | REMINDER | TIME_BLOCK"
        string title
        string notes
        string location_text
        long start_epoch_ms "nullable for floating reminders"
        long end_epoch_ms "nullable for point reminders"
        string zone_id "IANA ZoneId e.g. Australia/Sydney"
        bool is_all_day
        string rrule "nullable RFC 5545 RRULE"
        string status "ACTIVE | COMPLETED | CANCELLED"
        long completed_at_ms "nullable"
        int priority "0=NONE, 1=LOW, 2=MED, 3=HIGH"
        bool is_flagged
        long created_at_ms
        long updated_at_ms
    }

    SUBTASK {
        string id PK
        string item_id FK
        string title
        bool is_completed
        int sort_order
    }

    ALERT_RULE {
        string id PK
        string item_id FK
        int offset_minutes "e.g. 0, -15, -60, -1440"
        string delivery_mode "NOTIFICATION | HIGH_PRIORITY_ALERT"
    }

    RECURRENCE_EXCEPTION {
        string id PK
        string item_id FK
        long original_occurrence_epoch_ms
        string exception_type "SKIPPED | COMPLETED | MODIFIED"
        long modified_start_epoch_ms "nullable"
        long modified_end_epoch_ms "nullable"
        string modified_title "nullable"
    }

    ALARM_TRIGGER {
        long trigger_id PK
        string item_id FK
        long occurrence_epoch_ms
        long fire_at_epoch_ms
        int snooze_count
        string state "SCHEDULED | FIRED | SNOOZED | DISMISSED"
    }

    TAG {
        string id PK
        string name
    }
```

### 4.2 Key Data Engineering Decisions
- **Seamless Reminder-to-Calendar Time-Blocking:** Dragging a `REMINDER` onto a 2:00–3:00 PM calendar slot simply populates `start_epoch_ms`, `end_epoch_ms`, and updates `kind = TIME_BLOCK`. Completing it marks it done in both the Calendar and Reminders views simultaneously.
- **DST-Safe Recurrence Handling:** Every scheduled item stores both UTC epoch milliseconds (for fast SQL range indexing and `AlarmManager` triggers) and its original IANA `zone_id` (e.g., `Australia/Sydney`). When expanding an `RRULE`, `ZonedDateTime.ofInstant(..., ZoneId.of(zoneId))` computes wall-clock occurrences so a daily 9:00 AM reminder stays at 9:00 AM across Daylight Saving Time transitions.
- **FTS5 Instant Search:** A Room `@Fts4` / `@Fts5` shadow table indexes `title`, `notes`, and `location_text` for sub-10ms offline search without loading full tables into RAM.
- **User-Provided Location Field:** `location_text` is a plain user-typed string. The app requests **zero** location permissions (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` are omitted completely).

---

## 5. Reliable Alarm, Notification & Background Scheduling Engine

Android's Doze mode, App Standby Buckets, reboots, and OEM battery managers frequently break naive reminder apps. The `:core:scheduling` module solves this deterministically:

1. **Rolling 14-Day Horizon Materialization:**
   - Rather than scheduling thousands of alarms for infinite recurrences, a `WorkManager` periodic job (`RecurrenceHorizonWorker`, every 12 hours) plus immediate triggers on any item create/edit/delete expands all active `RRULE` items over the next **14 days** into `ALARM_TRIGGER` rows.
   - Only the **earliest upcoming trigger** (or small active batch) is registered with `AlarmManager` (`setAlarmClock()` for user-flagged urgent reminders or `setExactAndAllowWhileIdle()` for standard calendar/reminder alerts), minimizing system wakeups and battery drain.
2. **Dual-Mode Exact Alarm Resilience:**
   - **Primary Mode (Calendar Core):** Declares `USE_EXACT_ALARM` with complete Google Play Console Permissions Declaration justification tied to core Calendar event notifications.
   - **Graceful Fallback Mode:** `AlarmScheduler` checks `AlarmManager.canScheduleExactAlarms()`. If unavailable or revoked, it degrades cleanly to `setAndAllowWhileIdle()` / `WorkManager` with an unobtrusive banner in the **Alarm Health** screen—never crashing with `SecurityException`.
3. **System Lifecycle Recovery (`BroadcastReceiver`s):**
   - `ACTION_BOOT_COMPLETED` & `ACTION_MY_PACKAGE_REPLACED`: Rebuilds and re-registers pending `AlarmManager` triggers after device restart or app update.
   - `ACTION_TIMEZONE_CHANGED` & `ACTION_TIME_CHANGED`: Recomputes wall-clock triggers for floating/recurring items immediately when the user travels across time zones.
4. **Actionable Notifications & Lockscreen Privacy:**
   - Dedicated notification channels: `Calendar Events`, `Reminders`, `Urgent Alerts`, and `Daily Agenda Digest`.
   - Inline actions (`Complete`, `Snooze 15m`, `Snooze 1h`, `Tomorrow 9 AM`) execute in a lightweight `NotificationActionReceiver` using `goAsync()` + coroutine scope—zero cold-start UI overhead.
   - Lockscreen Privacy Toggle (`VISIBILITY_PRIVATE` by default option): Redacts sensitive event/reminder titles on the lock screen (displaying `"Upcoming reminder"` until unlocked).

---

## 6. Two-Tier On-Device AI & Natural Language Pipeline

Users should be able to type or dictate *"Dentist next Thu 2:30pm for 45m, remind me 2h before"* and get a structured Calendar Event + Reminder in one tap—without ever sending their private life to a cloud server.

### 6.1 Tiered Execution Strategy

| Tier | Engine | Availability | APK/AAB Overhead | Privacy & Cost |
| :--- | :--- | :--- | :--- | :--- |
| **Tier 1 (Always-On Base)** | Pure-Kotlin Deterministic NLP Parser | 100% of Android devices (API 26+) | ~50 KB | 100% on-device, \$0, <5 ms latency |
| **Tier 2 (Enhanced Local AI)** | ML Kit GenAI (`Gemini Nano` via Android **AICore**) | Supported Android devices with AICore | **0 MB** (OS-managed model) | 100% on-device, \$0, zero network calls |

### 6.2 AI Safety, UX & Legal Guardrails
- **Strict Typed Output Contract:** Tier 2 (Gemini Nano) is constrained to return a strict JSON schema (`title`, `kind`, `isoStart`, `durationMinutes`, `rrule`, `alertOffsetsMinutes`, `priority`). Outputs are validated and clamped by `:core:model` before reaching the UI.
- **Human-in-the-Loop Confirmation:** Neither Tier 1 nor Tier 2 ever writes directly to Room. Parsed results populate interactive Material 3 chips inside the Quick-Add sheet so the user sees and confirms the exact date, time, recurrence, and alert before saving.
- **EU AI Act Art. 50 Transparency:** When Tier 2 assists parsing or generates an optional on-device Daily Agenda Summary, the UI displays a clear `"On-device AI"` pill and allows one-tap disablement in Settings.
- **Prompt Injection Mitigation (OWASP LLM Top 10):** User input is wrapped as untrusted data with max character limits (`<= 500 chars` for quick-add); the model has **zero** tool access to delete items, export files, or modify settings.

---

## 7. UI/UX, Adaptive Form Factors & WCAG 2.2 AA Accessibility

### 7.1 Navigation & Adaptive Layout
- **Material 3 `NavigationSuiteScaffold`:**
  - **Compact (Phones):** Bottom Navigation Bar with 4 top-level destinations (**Today**, **Calendar**, **Reminders**, **Settings**) + prominent floating **Quick-Add (`+`)** FAB.
  - **Medium / Expanded (Foldables & Tablets):** Navigation Rail / Permanent Drawer + **Two-Pane Adaptive Layout** (e.g., Month/Week grid on the left, live Day Timeline & Reminder Inspector on the right).
- **Android 16 UX Standards:** Full Edge-to-Edge (`enableEdgeToEdge()`), system bar scrim protection, and Predictive Back gesture animations across sheets and detail panes.

### 7.2 WCAG 2.2 AA Accessibility Checklist (Built Into `:core:designsystem`)
- **Touch Targets:** Minimum `48 x 48 dp` interactive hitboxes across all calendar day cells, checkboxes, and snooze buttons (exceeding WCAG 2.2 AA `24 x 24 px`).
- **Color & Contrast:** Never rely on color alone to distinguish Events vs. Reminders or Overdue status—pair color tokens with distinct shapes/icons (e.g., filled vertical bar for Events, circular checkbox for Reminders, warning badge for Overdue). Enforce `>= 4.5:1` text contrast and `>= 3:1` graphical contrast in Light, Dark, and Dynamic Color modes.
- **TalkBack & Switch Access:** Logical `semantics(mergeDescendants = true)` grouping per agenda card, custom accessibility actions (`"Mark complete"`, `"Snooze 15 minutes"`, `"Move to tomorrow"`), and explicit state descriptions.
- **Font Scaling:** Verified layout integrity up to **200% system font scale** with zero clipped buttons or overlapping timestamps.

---

## 8. Security Hardening (OWASP MASVS v2.1) & Threat Model

| Threat Vector | Severity | Mitigation |
| :--- | :--- | :--- |
| **Malicious `.ics` Import (DoS / Injection)** | High | Stream-parse `.ics` via SAF with strict file size cap (`<= 10 MB`), max event count per import, bounded `RRULE` expansion, and plain-text sanitization (strip HTML/scripts from `DESCRIPTION` and `SUMMARY`). |
| **Sensitive Schedule Leakage on Lockscreen / Recents** | Medium | Optional `VISIBILITY_PRIVATE` notification redaction; optional `FLAG_SECURE` toggle in Settings for privacy-conscious users; `android:allowBackup="false"` (or strict `data_extraction_rules.xml` excluding DB from unencrypted cloud backup). |
| **Exported Component / Intent Spoofing** | High | Set `android:exported="false"` on all internal services, providers, and notification action receivers; validate action strings and extras on system broadcast receivers. |
| **PII / Secret Leakage in Git or Logs** | High | Strip all `Log.d`/`Log.v` in Release builds via R8 `-assumenosideeffects`; never log event titles, notes, or locations; enforce pre-commit zero-PII/path/secret hooks and `audit_project.py --target github --strict`. |
| **Supply-Chain Compromise** | Medium | Pin Gradle dependencies via `libs.versions.toml` + Gradle dependency verification metadata; generate CycloneDX SBOM on every RC build; avoid third-party analytics/ad SDKs completely. |

### Minimal Permission Footprint (`AndroidManifest.xml`)
- `POST_NOTIFICATIONS` (runtime, requested contextually when user creates their first timed reminder/event)
- `USE_EXACT_ALARM` (declared in Play Console for core Calendar alerts; with `SCHEDULE_EXACT_ALARM` fallback architecture)
- `RECEIVE_BOOT_COMPLETED` (reschedule local alarms after device reboot)
- **Explicitly Omitted:** `INTERNET` (the Android app does not directly make network requests), `ACCESS_FINE_LOCATION`, `READ_CONTACTS`, `READ_EXTERNAL_STORAGE`, `AD_ID`.

> **Architectural Highlight — No Direct `INTERNET` Permission:** Omitting `android.permission.INTERNET` prevents the Android app from making ordinary network requests, but is not proof that data stays exclusively on-device: a user-selected document provider can sync files written through the Storage Access Framework. Disclose that distinction to users and in store materials.

---

## 9. Testing, Verification & Performance Budget

- **Unit Tests (JVM, `:core:*`):** Exhaustive tests for RFC 5545 `RRULE` expansion across DST spring-forward/fall-back dates, leap years, timezone travel, Tier 1 NLP edge cases, and `.ics` malformed-file fuzzing.
- **Instrumented & UI Tests (`:app`, `:feature:*`):** Room migration tests (`MigrationTestHelper`), Compose UI tests with Accessibility Checks enabled (`AccessibilityChecks`), and `WorkManager` / `AlarmScheduler` integration tests.
- **16 KB, Memory P90 & DEX Verification:**
  - Run automated smoke tests on an **Android 16 (API 36) 16 KB page-size emulator**.
  - Verify `.aab` compressed download size via `bundletool` (`< 15 MB` target).
  - Profile heap/RSS/bitmap allocations in Android Studio Profiler across 1,000+ recurring items to ensure comfortable margin below Google Play's 15 Feb 2027 P90 thresholds.
  - Verify R8 DEX shrinking coverage (`>= 25%`) via Play Console App Bundle Explorer.

---

## 10. End-to-End 5-Phase Delivery Roadmap (Aligned to Master Blueprint)

| Phase | Milestone | Key Deliverables & Gates |
| :--- | :--- | :--- |
| **Phase 1: Discovery & Clearance** | **Step 1–3 (Pre-Code)** | Architectural Blueprint (this doc) → **Mandatory Trademark & Namespace Clearance** for `Diemleaf` + 2 backup names across IP Australia (TM Checker + ATMS Nice Class 9 & 42), ASIC/ABN, domains, WIPO, USPTO, Google Play, and GitHub (`q`/`p`/`z` gate). |
| **Phase 2: Zero-PII Scaffolding & MVP Build** | **Step 4–5** | Neutral-identity local Git (`<Project> Contributors <contributors@users.noreply.github.com>`), strict `.gitignore`, Gradle multi-module scaffold, Room + DST-safe Recurrence Engine, Unified Agenda/Calendar/Reminders UI, Tier 1 NLP + Alarm Engine, Glance Widget, WCAG 2.2 AA pass. *(4 refinement options `q`/`p`/`z`/`m` at each milestone.)* |
| **Phase 3: Hardening & RC Audit** | **Step 6–7** | Tier 2 Gemini Nano (AICore) optional integration, `.ics` import/export, OWASP MASVS v2.1 audit, R8 DEX + 16 KB + Memory P90 verification, CycloneDX SBOM, `PRIVACY.md` / `SECURITY.md` / `TRADEMARK_NOTICE.md`, `audit_project.py` (`github` + `android`), trademark delta check. |
| **Phase 4: Private GitHub & Play Launch** | **Step 8–11** `[Touch ID required]` | Push RC to Private GitHub Enterprise (`crispvane-labs`), enable Secret Scanning & SLSA Provenance → Publish live static Privacy Policy Page → Upload signed `.aab` to Play Closed Testing (**16–20 testers / 14 continuous days**) → Production Access review → Phased rollout (`10% -> 25% -> 50% -> 100%`). |
| **Phase 5: Public Release & Day-2 Ops** | **Step 12–13** `[Touch ID required]` | Zero-PII `git log -p` audit → Strategic Public GitHub flip (only if explicitly requested) → Ongoing Android Vitals P90 monitoring, EU CRA 24h/72h patch readiness, and policy-drift checks before every update. |

---

## 11. MVP vs. Post-MVP Scope Boundary

- **v1.0 MVP (Zero-`INTERNET`, Lean & Bulletproof):**
  - Unified Today/Agenda, Month/Week/Day Calendar, Reminders Lists & Subtasks, Drag-to-Timeblock.
  - Exact/Inexact Alarm Engine with Snooze/Complete actions, Reboot/Timezone recovery, and Alarm Health diagnostics.
  - Tier 1 Deterministic NLP Quick-Add + Tier 2 On-Device Gemini Nano (AICore) on supported devices.
  - RFC 5545 `.ics` Import/Export & Local Backup via SAF.
  - Jetpack Glance Unified Today Widget + Material 3 Adaptive Phone/Tablet UI + WCAG 2.2 AA.
- **v1.1+ Post-MVP (Strictly Opt-In Enhancements):**
  - Optional Android `CalendarContract` read/write bridge (opt-in runtime permissions).
  - Optional Wear OS companion tile/app.
  - Optional end-to-end encrypted CalDAV / self-hosted sync (only if user explicitly opts in, preserving the local-first default).
