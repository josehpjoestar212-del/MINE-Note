# MINE Note V1 — Lightweight Edition

**Simple to start. Capable when needed.**

MINE Note V1 is a small, offline-first note-taking app for Android. It is intended for users who prefer a lightweight, simple application with essential note-taking tools and minimal resource use.

This is a personal hobby project developed with AI agent assistance. The project owner guided feature decisions, project direction, design decisions, and testing.

## Main features

- Notebooks and notes with local JSON storage and atomic saves
- Block-based editing for text, headings, lists, tables, drawings, charts, comparisons, links, and dividers
- Photo/video attachments and drawing support
- JSON, ZIP, Markdown, and HTML export; JSON and ZIP import
- Selected-note and notebook widgets
- Light/dark appearance and accent-color options
- Turkish, English, Spanish, and Russian language support

V1 deliberately avoids the audio, PDF, and reminder systems provided by V2. It focuses on a smaller and simpler note-taking experience.

## Android and language support

- Minimum Android version: **Android 6 / API 23**
- Target SDK: **37** (the release was built with the available API 36 Android SDK)
- Supported languages: **Turkish, English, Spanish, Russian**
- Compatibility with every Android version from 6 through 17 has not been verified on a device. Build success is not a substitute for device testing.

## Download and installation

1. Open the [MINE Note V1 release](https://github.com/ramazanefetoptasli144-dotcom/mine-note/releases/tag/v1.1.1).
2. Download `MINE-Note-V1-1.1.1.apk`.
3. Open the APK on your Android device and allow installation from this source if Android asks for permission.

Back up your notes before switching between MINE Note editions. Both editions currently use the package identifier `com.buddyapps.minenotes`; they are separate source and release lines, but they are not side-by-side installable packages.

## Privacy and offline-first design

Notes and attachments are stored in the app's private, on-device storage. The app does not require an account or an internet connection for basic note taking. It does not include advertising, analytics, or a third-party SDK. Export and import use Android's document picker rather than broad storage permissions.

## License

GPL-3.0. See [LICENSE](LICENSE).
