<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png" width="96" alt="CurSimple">

# CurSimple

**Timetables, events, course notes, and reminders**

CurSimple is a free, ad-free, open-source Android app. Import your school timetable, fit classes, exams, and personal events into one schedule, and keep notes and upcoming lessons on your home screen.

[![CI](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml) [![Stable](https://img.shields.io/badge/stable-v1.0.1-2e8b57)](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.1) [![License](https://img.shields.io/github/license/cursimple/cursimple-app)](LICENSE)

[Website](https://cursimple.github.io/?lang=en) · [Downloads](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.1) · [School plugins](https://cursimple.github.io/cursimple-plugins/) · [Components](https://cursimple.github.io/cursimple-components/)

[简体中文](README.md) · [繁體中文](README_zh-TW.md) · [English](README_en.md)

</div>

## Download and install

The current stable release is **v1.0.2** and requires Android 7.0 or later. Most phones use `CurSimple-arm64-v8a.apk`. If you are unsure, choose `CurSimple-universal.apk`. The release also includes `armeabi-v7a`, `x86`, and `x86_64` builds. Newer APKs with the same signing certificate can install over the existing app. Export a backup before changing signing sources or downgrading. See the [release notes and screenshots](docs/release-notes/v1.0.2.en.md).

### AI Import and timetable assistant

Open AI Import from Import / Export Courses. Enter the URL and API key for a compatible service, and CurSimple fetches the models available to that key. Send a picture, a supported document, or a message. Review the draft or compare a full timetable with existing classes to find gaps and possible duplicates before saving. Built-in tools can read your timetable when asked. Sensitive permissions still require your confirmation in system settings.

### HarmonyOS home-screen widgets

The native Next class and Today widgets for HarmonyOS NEXT are currently available as [source code](feature-widget/harmony/) only. A store release is on hold. Even if CurSimple runs in an Android compatibility environment, its APK cannot add either native widget. The HarmonyOS atomic service needs a separate build and signing in DevEco Studio. It still needs testing on a HarmonyOS device.

The widgets use a local JSON file exported from CurSimple and imported by hand. Export and import again after timetable changes.

On phones that support Android widgets, pinch the home screen and open Cards → All cards. Look for CurSimple under Plugins or Widgets at the bottom.

## Getting started

1. Set the term start date and class periods, then check the teaching week.
2. Open “Import from your university,” find your school, and follow the plugin’s sign-in and sync steps. If there is no school plugin, try generic portal import, a share code, manual entry, or AI Import.
3. Review notification and exact alarm permissions in Settings. Home-screen widgets, notification presentation, and background refresh depend on device and launcher settings.

## Features

| Feature | What you can do |
|---|---|
| Timetable and events | Switch between week and day views. Schedule odd, even, or custom weeks, consecutive periods, exams, and moved classes. Events use exact start and end times, with event counts beside the date. |
| Term and course management | Keep a timetable and period settings per term. Reuse course titles, instructors, and rooms, or set instructor and room overrides for individual weeks. |
| Notes | Organize notes by course or keep standalone notes. Add images, checklists, priorities, pins, and full-text search. Share one or more notes as a CurSimple file, QR code, text code, image, Word document, Markdown, or plain text. |
| Reminders and alarms | Manage class notifications, per-class reminders, manual alarms, and period rules separately. Choose lead time, ringtone, vibration, and holiday exceptions. Verify exported alarms in your system Clock app. |
| Home-screen widgets | See the daily agenda, next class, alarms, or a weekly and monthly calendar. Check off note tasks from the home screen and add widgets provided by enabled components. |
| Backup and sharing | Export local ZIP backups, use WebDAV, share a timetable as an image or QR code, or export `.ics`. Preview changes before restoring. Standard backups exclude account passwords and tokens. |
| Appearance and language | Pinch to zoom and customize colors, cards, grid lines, and backgrounds. Choose Simplified Chinese, Traditional Chinese, or English, and set the app’s time zone. |

### Academic imports and backups

- Generic import accepts your school’s academic system URL. After signing in, open the current semester’s timetable and tap **Upload timetable**. If parsing fails, the app reports the missing information and keeps your existing timetable available.
- Share a timetable as an image, QR code, or `.ics` file, or add it to your phone’s calendar. Use a CurSimple note file for longer notes with images. Markdown exports that include images come as ZIP files.
- Choose which data categories to include in a local backup. Review the additions, edits, and removals before restoring to your device.

## What’s new in 1.0.1

[Read the full release notes and see the screenshots](docs/release-notes/v1.0.1.en.md).

- Pick several dates and set periods separately for each date. Copy a class or exam to new dates with its details.
- Set several reminder dates on one note or repeat daily, weekly, or monthly. Preview Word and PDF files and play common MP3 and MP4 files. Inspect Excel and PowerPoint filenames, formats, and sizes before opening them in another app.
- The daily widget defaults to 4×2 and the mini timetable to 4×5. Set a GIF timetable background and choose the widget background separately. Updates show a dot by default, with optional pop-ups in About.

## Screenshots

These Android emulator screenshots use sample classes and notes. Each README shows the app in its own language.

| Weekly timetable | Daily timetable | Pinch to zoom |
|:--:|:--:|:--:|
| <img src="docs/screenshots/en/week.webp" alt="Weekly timetable" width="234"> | <img src="docs/screenshots/en/day.webp" alt="Daily timetable" width="234"> | <img src="docs/screenshots/en/zoom.webp" alt="Pinch to zoom" width="234"> |

| Notes | Checklist and attachment | Event management |
|:--:|:--:|:--:|
| <img src="docs/screenshots/en/memo.webp" alt="Notes" width="234"> | <img src="docs/screenshots/en/memo-detail.webp" alt="Checklist and attachment" width="234"> | <img src="docs/screenshots/en/library.webp" alt="Event management" width="234"> |

| Daily agenda widget | Mini timetable widget | Reminders and alarms |
|:--:|:--:|:--:|
| <img src="docs/screenshots/en/widget-today.webp" alt="Daily agenda widget" width="234"> | <img src="docs/screenshots/en/widget-calendar.webp" alt="Mini timetable widget" width="234"> | <img src="docs/screenshots/en/reminder.webp" alt="Reminders and alarms" width="234"> |

| Plugin market | Settings | Timetable colors |
|:--:|:--:|:--:|
| <img src="docs/screenshots/en/market.webp" alt="Plugin market" width="234"> | <img src="docs/screenshots/en/settings.webp" alt="Settings" width="234"> | <img src="docs/screenshots/en/color-picker.webp" alt="Timetable colors" width="234"> |

## School plugins and components

School plugins import timetables, and independent components extend the app. Install from the in-app market or import a ZIP from the package’s Releases page. Check the package for its minimum version and supported features.

| Package | What it does |
|---|---|
| [Yangtze University academic portal](https://github.com/cursimple/YangtzU_course_plugin) | Imports the academic timetable and provides grade, student record, curriculum, and credit queries. |
| [Rain Classroom notifications](https://github.com/cursimple/YuKeTang_notice_plugin) | Syncs assignments, exams, announcements, and courseware tasks. Provides reminders, a calendar, and home-screen widgets. |
| [Multi-platform notifications](https://github.com/cursimple/cursimple-notify-component) | Routes selected reminders to configured recipients on channels such as WeChat, QQ, Feishu, WeCom, DingTalk, and email. |

Plugins and components maintain separate market sources. You can add a registry or an individual repository. Private GitHub repositories use a token with the required read access, stored on your device. Use a component’s home page to sign in or link notification channels after installation.

## Troubleshooting

<details>
<summary>Missing notifications or alarms</summary>

In Settings → Permissions, check notifications, notification channels, and exact alarms. Review battery restrictions, background permissions, and Do Not Disturb. Reopen the app after force-stopping it.

</details>

<details>
<summary>School import fails or misses classes</summary>

Confirm that you are signed in and on the timetable page for the correct term. Check that the portal lists course names, weeks, and periods. Try the dedicated plugin or generic import. Include the school, term, app version, and sanitized information when reporting a problem.

</details>

<details>
<summary>A note does not fit in a QR code</summary>

For notes with images, attachments, or large amounts of text, share a CurSimple note file. The recipient can review the import before confirming.

</details>

## Build from source

Use JDK 17 and the Android SDK with `platforms;android-36`.

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew testDebugUnitTest lintDebug
```

See the [developer notes](README_dev.md) for signing and release steps. Version settings live in `gradle.properties`. See the [plugin guide](docs/plugin-system.md) to write a school plugin or component.

## Feedback and contributions

- [Report an issue](https://github.com/cursimple/cursimple-app/issues)
- [Discussions](https://github.com/cursimple/cursimple-app/discussions)
- [Contribute a school plugin](https://github.com/cursimple/cursimple-plugins)
- [Contribute a component](https://github.com/cursimple/cursimple-components#contribute)

## License

[MIT License](LICENSE) · Copyright © 2026 CurSimple
