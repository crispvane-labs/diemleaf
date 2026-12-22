# Diemleaf

**Diemleaf** is a local-first, offline-first Android application that unifies **Calendar Events** and **Reminders** into a single cohesive timeline.

## Key Capabilities

- **Single Unified Temporal Engine:** Calendar events, floating reminders, time-pinned reminders, and time-blocked tasks live in one local Room + FTS4 database—converting a reminder into a calendar time-block never duplicates records.
- **No Direct App Networking:** Version 1.0 omits `android.permission.INTERNET`; there are no Diemleaf accounts, cloud servers, analytics SDKs, or ad trackers. An optional Markdown vault can use a folder supplied by Android's Storage Access Framework; if that folder is backed by a cloud document provider, that provider may sync the files remotely under its own terms.
- **Offline Natural-Language Quick-Add:** Instant pure-Kotlin deterministic parsing (`"Dentist next Thu 2:30pm for 45m, remind me 2h before"`) with human-in-the-loop editable chips before saving.
- **DST-Safe RFC 5545 Recurrence & Reliable Alarms:** Preserves local wall-clock time across Daylight Saving Time transitions, with dual-mode `USE_EXACT_ALARM` / inexact fallback scheduling, reboot/timezone recovery, and lockscreen-private notifications (`Complete`, `Snooze 15m`, `Snooze 1h`).
- **Offline Data Portability (`.ics`):** Security-hardened RFC 5545 `VEVENT` + `VTODO` import and export via Android Storage Access Framework (`<= 10 MB` cap, HTML/script stripping).
- **Android 16 Native & Accessible:** Built with Kotlin, Jetpack Compose, Material 3 Adaptive (`NavigationSuiteScaffold`), Jetpack Glance Today widget, Edge-to-Edge, Predictive Back, 16 KB ELF page-size alignment, and WCAG 2.2 AA accessibility.

## Architecture

- `:app` — Application shell, Hilt DI, adaptive navigation, zero-`INTERNET` manifest
- `:core:model` — Pure Kotlin domain models & DST-safe RFC 5545 `RecurrenceExpander`
- `:core:database` — Unified Room + FTS4 database, DAOs, exported schemas
- `:core:datastore` — Local Preferences DataStore
- `:core:scheduling` — Dual-mode `AlarmScheduler`, 14-day `RecurrenceHorizonWorker`, recovery receivers
- `:core:nlp` — Tier 1 deterministic offline NLP parser
- `:core:interop` — Security-hardened RFC 5545 `.ics` importer/exporter and optional local/provider-backed Markdown vault
- `:core:designsystem` — Material 3 theme & WCAG 2.2 AA tokens
- `:feature:agenda`, `:feature:calendar`, `:feature:reminders`, `:feature:quickadd`, `:feature:widgets`, `:feature:settings`

## Building & Testing

Requires JDK 17+ (verified with JDK 21) and Android SDK 36:

```bash
./gradlew :core:model:test :core:database:testDebugUnitTest :core:nlp:testDebugUnitTest :core:scheduling:testDebugUnitTest :core:interop:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:bundleRelease
```

## Documentation & Governance

- [Architectural Blueprint](docs/ARCHITECTURAL_BLUEPRINT.md)
- [Privacy Policy](PRIVACY.md)
- [Security Policy](SECURITY.md)
- [Trademark Notice](TRADEMARK_NOTICE.md)
- [License](LICENSE)
- [Third-Party Notices](THIRD_PARTY_NOTICES.md)

## Official Website & Legal Documentation

- **Official Website:** [https://www.crispvanelabs.com/](https://www.crispvanelabs.com/)
- **Privacy Policy:** [https://www.crispvanelabs.com/diemleaf-privacy](https://www.crispvanelabs.com/diemleaf-privacy)
