# CALLY

**Your calls. Your patterns. Your insights.**

CALLY (formerly CallScope) is a private, offline-first Android call analytics application that preserves cellular call records locally and turns them into clear trends, interactive activity patterns, and contact-level insights.

## Product goals

- Preserve call history locally beyond the retention window of Android's system call log.
- Show call duration, call counts, trends, and contact-level statistics.
- Make call history searchable and easy to explore.
- Support dual-SIM devices where Android exposes the relevant metadata.
- Provide local backup and restore.
- Offer a polished, minimal interface with light and dark themes.

## Product principles

- Privacy-first: no account, cloud backend, advertising, or third-party analytics.
- Offline-first: core functionality works without an internet connection.
- Reliable: synchronization must be repeatable and must not create duplicate records.
- Transparent: permissions and data handling are clearly explained.
- Compatible: support a broad range of Android versions and manufacturers where platform restrictions permit.

## Technology direction

- Kotlin
- Jetpack Compose and Material 3
- Room / SQLite
- MVVM with repositories
- Kotlin Coroutines and Flow
- WorkManager for deferred background synchronization
- Android Call Log and Contacts APIs

Dependencies should be added only when they serve an approved requirement.

## Project structure

```text
CallScope/
├── README.md
├── PROJECT_SPEC.md
├── ARCHITECTURE.md
├── DEVELOPMENT_PLAN.md
├── DECISIONS.md
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── gradle/
│   └── libs.versions.toml
└── app/
    ├── build.gradle.kts
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/callscope/app/
        │   └── res/
        └── test/
```

The exact source package structure may grow as features are implemented. Keep the five project documents at the repository root. Do not create unnecessary Gradle modules.

## Development workflow

Work in small, reviewable milestones. For each milestone:

1. Inspect the current project before changing it.
2. Implement only the approved scope.
3. Run builds and relevant tests.
4. Report changed files, dependencies, test evidence, and limitations.
5. Update the project documentation.
6. Commit completed work to Git when configured.

Do not proceed to the next milestone without review and approval.

## Current status

**Milestone 7 — Compatibility, polish, and APK release — completed (`1.0.0`, `versionCode = 8`).**

- Room `2.8.5` (`CallScopeDatabase` **v3**, with `MIGRATION_1_2`, `MIGRATION_2_3`, exported schemas `1.json`–`3.json`, zero-cloud `dataExtractionRules`, and `allowBackup="false"`) stores `call_records`, `sync_metadata`, `contacts`, and `phone_number_mappings`.
- Adaptive launcher icon, screen-reader `semantics` labels on all custom Compose `Canvas` charts, horizontally scrollable chip strips for large text-scaling compatibility, R8 minification & resource shrinking enabled on `release` (`app-release-unsigned.apk`), and full tester/install documentation in [`INSTALL.md`](INSTALL.md).
- Latest verified test suite: **35 JVM unit tests** (`0` failures, `0` skipped) and **18 Android instrumented tests on Samsung `SM-A155F` (Android 15)** (`0` failures, `0` skipped).

See `DEVELOPMENT_PLAN.md`, `ARCHITECTURE.md`, and `DECISIONS.md`.
