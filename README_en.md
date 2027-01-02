<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp" width="96" alt="CurSimple">

# CurSimple

**Timetables, events, course notes, and reminders**

CurSimple is a free, ad-free, open-source Android app. Import your school timetable, fit classes, exams, and personal events into one schedule, and keep notes and upcoming lessons on your home screen.

[![CI](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml) [![Stable](https://img.shields.io/badge/stable-v1.0.3-2e8b57)](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.3) [![License](https://img.shields.io/github/license/cursimple/cursimple-app)](LICENSE)

[Website](https://cursimple.github.io/?lang=en) · [Downloads](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.3) · [School plugins](https://cursimple.github.io/cursimple-plugins/) · [Components](https://cursimple.github.io/cursimple-components/)

[简体中文](README.md) · [繁體中文](README_zh-TW.md) · [English](README_en.md)

</div>

## Download and install

The current stable release is **v1.0.3** and requires Android 7.0 or later. Most phones use `CurSimple-arm64-v8a.apk`; if unsure, choose `CurSimple-universal.apk`. The release also includes `armeabi-v7a`, `x86`, and `x86_64` builds.

Newer APKs with the same signing certificate install over the existing app. Export a backup before switching signing sources or downgrading. See the [v1.0.3 release notes and screenshots](docs/release-notes/v1.0.3.en.md).

<details>
<summary>HarmonyOS NEXT home-screen widgets</summary>

The native Next class and Today widgets for HarmonyOS NEXT are currently available as [source code](feature-widget/harmony/) only; store release is on hold. Even in an Android compatibility environment, the APK cannot add either native widget. The HarmonyOS atomic service needs a separate build and signing in DevEco Studio and has not been tested on HarmonyOS hardware yet. Today, widgets read a local JSON file exported from CurSimple and imported by hand, which must be re-imported after timetable changes.

On phones supporting Android widgets, pinch the home screen and open Cards → All cards, then find CurSimple under Plugins or Widgets at the bottom.

</details>

## Getting started

1. Set the term start date and class periods, then verify the teaching week.
2. Open **Import / Export Courses → Import from your university**, find your school, and follow the plugin's sign-in and sync steps. If no dedicated plugin exists, use generic portal import, a share code, manual entry, or AI Import.
3. Choose sidebar or built-in bottom navigation during onboarding or under **Settings → Navigation layout**, and review notification and exact alarm permissions in **Settings → Permissions**. Widgets, notifications, and background refresh depend on device and launcher settings.

## Key features

| Feature | What you can do |
|---|---|
| Timetable and events | Switch between week and day views with odd, even, or custom weeks, consecutive periods, exams, moved or canceled classes, and placeholders. Overlapping classes appear side by side when space allows, with folding for crowded slots. Personal events use exact start and end times with daily counts beside the date. |
| Terms, library, and statistics | Keep separate timetables and period schedules per term. Toggle the management library between list and grid views with independent search and cross-column drag sorting. Open **Statistics** from Term management to inspect full-term or weekly load, progress, and attendance filtered by early-morning, evening, or weekend classes. |
| Notes and sharing | Organize notes by course or standalone, with images (thumbnails, pinch zoom), checklists, attachments (in-app Word/PDF preview, common MP3/MP4 playback), priorities, pins, multiple or repeating reminders, and full-text search. Share or import one or all notes via CurSimple file, share code, QR code, image, Word, Markdown (ZIP when containing images), or plain text. |
| Reminders and alarms | Group upcoming alarms, automatic rules, and default settings. Configure class notifications, per-class reminders, manual alarms, and period rules separately with lead times, ringtones, vibration, and holiday exceptions. Single-class alarms follow reschedules; verify exported alarms in your Clock app. |
| Home-screen widgets | Daily agenda, next class, alarms, mini weekly/monthly calendar (with current-slot highlight and read-only detail preview), and interactive task cards. Check-off asks for confirmation in a floating prompt, and tapping content opens a mini editor without leaving the home screen. |
| AI Import and assistant | Configure any compatible service URL and API key to fetch available models. Send pictures, documents, or text to generate drafts or compare a full timetable against existing classes to catch gaps and duplicates before saving. Supports multi-turn chats and built-in query tools; sensitive permissions still require system confirmation. |
| Import, backup, and share | Generic portal import accepts your school's URL. Export timetables as previewed images, QR/share codes, `.ics` files, or calendar entries. Back up locally as selectable ZIPs (with restore diff preview) or via WebDAV; standard backups exclude passwords and tokens. |
| Appearance, navigation, and language | Pinch to zoom and customize colors, cards, grid lines, and static or GIF backgrounds. Switch freely between sidebar and built-in bottom navigation. Available in Simplified Chinese, Traditional Chinese, and English with an independent time zone setting. |

## What's new in 1.0.3

See the full [v1.0.3 release notes](docs/release-notes/v1.0.3.en.md) for details and screenshots.

- **Refreshed desktop task widget**: Single-circle check controls with priority stripes and floating confirmation before completing; tap content for a fixed-size mini editor or `+` to add a task with its course.
- **Note images and sharing**: Insert images with a compact scrolling toolbar; share or preview-import one or all notes via share code, QR code, or CurSimple file. Word and image exports embed images; Markdown with images bundles as ZIP.
- **Timetable share preview & reorganized reminders**: Save/share timetable QR codes, import share codes, and preview timetable images before sending. Alarms and reminders are grouped into upcoming alarms, automatic rules, and defaults.
- **Placeholder picker**: Select weekdays directly and pick start/end times with time pickers; weeks and names tuck into More options.
- **Navigation, stats, and polish**: Built-in bottom navigation out of the box, library grid view, term statistics, side-by-side overlapping courses, per-week teacher/location overrides, cross-term course reuse, swipeable month pickers, session counts in course details, and current-slot highlight plus read-only details on the mini weekly widget.

## Screenshots

Screenshots are captured from an Android emulator using sample courses and notes.

### Highlights in 1.0.3

<p align="center">
  <img src="docs/release-notes/images/v1.0.3/en/desktop-todo.webp" alt="Home screen tasks: complete, edit and add" width="460">
</p>

| Share and import notes | Timetable share preview | Placeholder picker |
|:--:|:--:|:--:|
| <img src="docs/release-notes/images/v1.0.3/en/memo-transfer.webp" alt="Share and import notes" width="234"> | <img src="docs/release-notes/images/v1.0.3/en/schedule-share.webp" alt="Timetable share preview" width="234"> | <img src="docs/release-notes/images/v1.0.3/en/placeholder.webp" alt="Placeholder picker" width="234"> |

### Core screens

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

School plugins import timetables, and independent components extend the app. Install from the in-app market or import ZIPs from each Releases page. Plugins and components maintain their own changelogs.

| Package | What it does |
|---|---|
| [Yangtze University academic portal](https://github.com/cursimple/YangtzU_course_plugin) | Imports the academic timetable and provides student record, grade, external grade, exam, curriculum, and credit queries. |
| [Rain Classroom notifications](https://github.com/cursimple/YuKeTang_notice_plugin) | Syncs assignments, exams, announcements, and courseware tasks with reminders, a calendar, and home-screen widgets. |
| [Multi-platform notifications](https://github.com/cursimple/cursimple-notify-component) | Routes selected reminders to configured targets across WeChat, QQ, Feishu, WeCom, DingTalk, email, and more. |
| [Layout component](https://github.com/cursimple/cursimple-layout-component) | Optional bottom-bar and layout extension (built-in bottom navigation is included out of the box in v1.0.3). |

Plugins and components maintain separate market sources; you can add registries or individual repositories. Private GitHub repositories use a read-scoped token stored only on your device. Sign in or bind channels from each package's own home page after installation.

## Troubleshooting

<details>
<summary>Missing notifications or alarms</summary>

In Settings → Permissions, check notifications, notification channels, and exact alarms, then review battery restrictions, background limits, and Do Not Disturb. Reopen the app after force-stopping it.

</details>

<details>
<summary>School import fails or misses classes</summary>

Confirm you are signed in and on the correct term's timetable page, verify course names, weeks, and periods are visible, then try the dedicated plugin or generic import. Include your school, term, app version, and sanitized details when reporting issues.

</details>

<details>
<summary>A note does not fit in a QR code</summary>

For notes with images, attachments, or long text, share a CurSimple note file instead. The recipient can review the preview before confirming the import.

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
