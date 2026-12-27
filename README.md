# ScriptPad

An offline-first screenwriting studio inspired by Celtx, available both as a **native Android app** (Kotlin + Jetpack Compose + Room) and a **single-file Desktop Web App** (`ScriptPad-Desktop.html`, zero external dependencies).

## Downloads (`releases` branch)

| Platform | File | How to Use |
| :--- | :--- | :--- |
| **Android (8.0+ / API 26+)** | [`ScriptPad-v1.0.0-debug.apk`](https://github.com/democratese/ScriptPad/raw/releases/ScriptPad-v1.0.0-debug.apk) | Download on your Android device and open to install (allow "Install unknown apps" if prompted). |
| **Desktop (Windows / macOS / Linux)** | [`ScriptPad-Desktop.html`](https://github.com/democratese/ScriptPad/raw/releases/ScriptPad-Desktop.html) | Save the single `.html` file anywhere on your computer and double-click to open in any modern browser—works 100% offline. |

## Features

- **100% Offline**: No cloud account or internet connection required. Android stores projects in Room (SQLite); Desktop stores projects in `localStorage`.
- **Cross-Device Local Backups (`.json`)**: Both the Android app and Desktop HTML app share the exact same `.json` backup format, so you can move scripts between phone and desktop offline.
- **Structured Screenplay Editor**: Supports Scene Heading, Action, Character, Dialogue, Parenthetical, Transition, and Shot blocks with smart `Enter`/`Tab` transitions, `Ctrl+1–7` shortcuts on desktop, and live autocomplete for recurring character names, locations, and time-of-day slugs.
- **Scene Navigator & Index Cards**: Color-coded scene beat cards with 1/8th-page length estimates, beat notes, character pills, and whole-scene reordering (drag-and-drop on desktop).
- **Breakdown View**: Automatic cast, location, and INT/EXT statistics with jump-to-scene chips.
- **Industry-Standard PDF Export**: US Letter (`8.5" × 11"`), 12pt Courier, 54 lines/page, WGA/Hollywood margins, unnumbered title page & page 1, orphan protection, and `(MORE)` / `(CONT'D)` dialogue page-break handling—generated completely offline.

## Building Android Locally

1. Open this folder in **Android Studio** (or build via CLI with JDK 17+ and Android SDK 35).
2. Run tests and build the debug APK:
   ```bash
   gradle testDebugUnitTest assembleDebug
   ```
