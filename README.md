# ScriptPad

An offline-first Android screenwriting app inspired by Celtx, built with Kotlin, Jetpack Compose, Room, and Android's built-in `PdfDocument` API.

## Features

- **100% Offline**: No cloud account or `INTERNET` permission required. All scripts auto-save locally in SQLite via Room.
- **Structured Screenplay Editor**: Supports Scene Heading, Action, Character, Dialogue, Parenthetical, Transition, and Shot blocks with smart Enter/Tab transitions, a sticky keyboard accessory toolbar, and live autocomplete for recurring character names, locations, and time-of-day slugs.
- **Scene Navigator & Index Cards**: Color-coded scene beat cards with 1/8th-page length estimates, beat notes, character pills, and whole-scene reordering.
- **Breakdown View**: Automatic cast, location, and INT/EXT statistics with jump-to-scene chips.
- **Industry-Standard PDF Export**: US Letter (`8.5" × 11"`), 12pt monospace Courier, 54 lines/page, WGA/Hollywood margins, unnumbered title page & page 1, orphan protection, and `(MORE)` / `(CONT'D)` dialogue page-break handling.
- **Local Backups**: Export and import `.json` project backups directly on-device.

## Installing the APK

Download `ScriptPad-v1.0.0-debug.apk` from the **Releases** page on your Android device (Android 8.0 / API 26+) and open it to install (you may need to allow "Install unknown apps" for your browser or file manager).

## Building Locally

1. Open this folder in **Android Studio** (or build via CLI with JDK 17+ and Android SDK 35).
2. Run tests and build the debug APK:
   ```bash
   gradle testDebugUnitTest assembleDebug
   ```
