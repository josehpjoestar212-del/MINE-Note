# MINE Note V2 — Full-Featured Edition

**Simple to start. Capable when needed.**

MINE Note V2 is the full-featured edition of the MINE Note Android app. It provides a block-based note editor, media and PDF tools, reminders, and backup/export features. These capabilities come with a larger APK and potentially higher resource use than V1.

This is a personal hobby project developed with AI agent assistance. The project owner guided feature decisions, project direction, design decisions, and testing.

## Main features

- Block-based notes with text, headings, lists, tables, drawings, charts, comparisons, links, and dividers
- Photo and video attachments with persistent local copies
- Audio recording and playback, audio-file import, and system speech-to-text integration
- In-app PDF viewing, page navigation, zoom, and annotations
- Reminder creation, editing, notification delivery, and reminder management
- Local JSON storage, atomic saves, JSON/ZIP backup, and JSON/ZIP/Markdown/HTML/PDF export options
- Selected-note and notebook widgets
- Material You / Material Design 3 themes, light/dark/system modes, and accent-color options
- Turkish, English, Spanish, and Russian language support

## Android and language support

- Minimum Android version: **Android 6 / API 23**, subject to actual compatibility verification
- Target SDK: **36**
- Supported languages: **Turkish, English, Spanish, Russian**
- Device testing has been limited; compatibility with every Android version from 6 through 17 is not claimed. Build success alone does not prove device compatibility.

## Download and installation

1. Open the [MINE Note V2 release](https://github.com/ramazanefetoptasli144-dotcom/mine-note/releases/tag/v2.0.7).
2. Download `MINE-Note-V2-2.0.7.apk`.
3. Open the APK on your Android device and allow installation from this source if Android asks for permission.

Back up your notes before switching between MINE Note editions. Both editions currently use the package identifier `com.buddyapps.minenotes`; they are separate source and release lines, but they are not side-by-side installable packages.

## Privacy and offline-first design

Notes, reminders, and attachments are stored in the app's private, on-device storage. Basic note taking does not require an account or internet access. Media and audio files are selected through Android's Storage Access Framework. Speech-to-text uses the device's speech recognition service; offline availability depends on the installed service and language packs, and some services may use the network. The app does not include advertising, analytics, or a third-party SDK.

## License

GPL-3.0. See [LICENSE](LICENSE).
