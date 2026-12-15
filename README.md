# CALLY

**Your calls. Your patterns. Your insights.**

CALLY is a private, offline-first native Android application that archives your cellular call history locally and turns it into clear activity statistics, interactive charts, heatmaps, and contact-level insights.

---

## Principles

- **Privacy-First:** Zero `INTERNET` permission in the manifest. No accounts, no cloud backend, no ads, and no telemetry.
- **Offline-First:** Every import, filter, chart, heatmap, and backup runs strictly on-device.
- **Long-Term Retention:** Android's system call log overwrites old entries past its device limit (e.g., `2,000` calls on One UI). CALLY archives records in a local Room database so your history stays preserved across time.
- **Deterministic & Honest Analytics:** Zero-duration outgoing attempts are separated from completed conversations, never inflated into talk-time averages or synthetic stats.
- **Minimalist Craft:** Unified Forest-Emerald & Chartreuse-Lime identity across tailored **Light** and **Forest Dark** themes, with `Outfit` and `DM Sans` typography.

---

## Features

- **Overview:** Timeframe selector (`7D · 30D · 90D · All`), talk-time hero card with period-over-period delta, clickable frequent contacts, interactive Weekly Report (`Bars / Line` + daily caller drill-down), Dual-SIM breakdown (where exposed by Android), and recent activity preview.
- **Calls (`Timeline | People`):** Unified workspace combining a searchable chronological call timeline (`Date Range`, `Call Type`, and `SIM` bottom-sheet filters) with multi-number per-person contact profiles and stats.
- **Insights:**
  - **Calling Activity Calendar:** `Week · Month · Qtr` grid with daily totals, missed-call indicators, and tap-to-inspect day summaries.
  - **Weekly Activity Heatmap:** `7×24` AM/PM rhythm (`12 AM – 11 PM`) with 1-tap **`Calls | Talk Time`**, **`All | Incoming | Outgoing | Missed`**, and **`7D · 30D · 90D · Full`** controls.
  - **Facts About You:** Conversational story highlights covering your busiest hour, weekday, calendar date, month, longest chat, and period delta.
  - **Calling Patterns & Longest Conversations:** AM/PM hourly curves, monthly trends, outcome mix (`Donut / Stacked`), and top record calls.
- **Settings & Local Backup:** Theme selector (`System`, `Light`, `Dark`), privacy number masking, sync diagnostics/controls, and versioned local JSON backup & restore with SHA-256 integrity verification.

---

## Tech Stack

- **Language & Build:** Kotlin `2.2.10`, Java `17`, Android Gradle Plugin `9.1.0`, KSP `2.3.6`, Gradle `9.3.1`
- **Android SDK:** `minSdk 26` (Android 8.0) – `targetSdk 36`
- **UI & Visualization:** Jetpack Compose (BOM `2025.12.00`), Material 3, custom Compose `Canvas` charts/heatmaps, Compose animations
- **Architecture:** MVVM (`Lifecycle 2.9.0`, `StateFlow` / Kotlin `Flow`) + Repository pattern
- **Persistence & Background Work:** Room `2.8.5` (SQLite with non-destructive versioned migrations), WorkManager `2.12.0`, foreground `ContentObserver`
- **Platform APIs:** `CallLog.Calls`, `ContactsContract`, `SubscriptionManager` / `TelecomManager`, Storage Access Framework

---

## Project Structure

```text
Cally/
├── README.md
├── INSTALL.md
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── gradle/
│   └── libs.versions.toml
└── app/
    ├── build.gradle.kts
    ├── schemas/
    └── src/
        ├── main/
        ├── test/
        └── androidTest/
```

---

## Build & Verify

Run JVM unit tests and build the debug APK:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

See [`INSTALL.md`](INSTALL.md) for ADB and direct APK installation instructions (including Android 13+ Restricted Settings steps).
