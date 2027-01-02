# Development

[中文](../README_dev.md)

CurSimple is a modular Android timetable app. School and service protocols belong in independently distributed plugins or extension components.

## Build and test

Use JDK 17 and Android SDK platform 36. Configure `local.properties` with your SDK path, or set `ANDROID_HOME`.

```sh
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest lintDebug
python3 -m unittest discover -s scripts/tests
```

Debug APKs use `com.x500x.cursimple.ci` and the debug certificate. They install alongside the release app, `com.x500x.cursimple`, with separate data. Output is under `app/build/outputs/apk/debug/`; the universal APK supports every configured ABI.

Instrumentation tests that modify device state require an explicit `*Qa=true` argument and a dedicated emulator. Widget tests also require widget-binding access. These tests restore their temporary preferences and fixtures; do not run them on a personal device.

## Modules

| Module | Responsibility |
|---|---|
| `app` | Dependency wiring, navigation, notifications, updates and downloads |
| `core-kernel` | Shared models, schedule/date resolution and pure contracts |
| `core-data` | Persistent schedules, notes, preferences and notification outbox |
| `core-plugin` | Bundle validation, installation, permissions and GitHub access |
| `core-reminder` | Rules, planning, dispatch and device permission guidance |
| `feature-schedule` | Timetable, notes, course editing and import workflows |
| `feature-plugin` | Marketplace, component pages and restricted WebView runtime |
| `feature-widget` | RemoteViews providers, rendering and refresh scheduling |

Keep platform adapters out of the host. The development host supports plugin API **11**; compatibility is defined by `PluginApiVersion` and each bundle's manifest, independently of app version names. See the [plugin API guide](plugin-system.md).

## Signing and releases

Debug builds and JVM tests need no private signing files. Release builds require the values in `keystore.example.properties`, supplied through ignored `keystore.properties` or matching environment variables:

- `CLASS_VIEWER_KEYSTORE_FILE`
- `CLASS_VIEWER_KEYSTORE_PASSWORD`
- `CLASS_VIEWER_KEY_ALIAS`
- `CLASS_VIEWER_KEY_PASSWORD`

Use forward slashes in properties paths. `scripts/load-signing-env.ps1` optionally decodes `CLASS_VIEWER_KEYSTORE_BASE64` from the environment; it does not fetch credentials. Keep certificates, passwords and local configuration outside Git.

```sh
./gradlew :app:assembleRelease
```

Maintain `app.versionCode`, `app.versionName` and `app.releaseChannel` in `gradle.properties`. A `v<app.versionName>` tag triggers the release workflow. Channel metadata determines GitHub prerelease status, including tags without a beta suffix. Release signing checks compare all five APK certificates with the published certificate; temporary local signing cannot replace it.

Beta and stable releases come only from `main`; CI rejects ordinary tags that are not on `main`. Test builds from the `pre` branch use `v<version>-pre.N` tags (with `app.versionName` set to `<version>-pre.N` and the channel left at `beta`). They are published as GitHub prereleases for testers, never enter the update feed, and are ignored by in-app update checks and update history. When the change ships from `main`, raise `app.versionCode` above the test build so testers receive it.

| Workflow | Purpose |
|---|---|
| `.github/workflows/android-ci.yml` | Build and tests for pull requests and main-branch changes |
| `.github/workflows/android-release.yml` | Signed APKs, release metadata and stable/beta update feeds |
| `.github/workflows/pages.yml` | Redirect page for the old website URL (`/cursimple-app/`); the website itself lives in the [cursimple.github.io](https://github.com/cursimple/cursimple.github.io) repository |

## Release announcements

Store release text in `docs/release-notes/v<version>.md`, with images under `docs/release-notes/images/v<version>/`. Tagged raw URLs keep announcement assets tied to their release. Image-bearing `##` sections become highlight pages; remaining text forms the final page.

Local announcement assets live in the Debug-only `app/src/debug/assets/release-preview/` directory. Release builds exclude these assets.

Update checks run silently and report through badges. Users select beta updates in the check dialog or settings. Notes and eligible images are prefetched into local cache; metered-network prefetch stores text only. See [networking](networking.md) for transfer and cache behavior.

## Calendar data

Foreground calendar refresh has a one-hour cooldown and retains cached data after failure. Published holidays cover the current year and two following years when available. Festival dates are generated into `data/calendar/cn-festivals.json`:

```sh
python3 -m pip install sxtwl
python3 scripts/gen_cn_calendar.py 2024 2060
```

Data-only updates do not require an app release. Teaching-week anchors remain Monday-based even when the display starts on Sunday.

## Maintenance conventions

Write concise English comments explaining constraints or non-obvious behavior. Keep edit histories in commits and user-facing changes in release notes. Use generic institutions and accounts in fixtures. Preserve localized product text and technical identifiers such as IANA time zones.

Before removing code, check call sites, reflection, manifest registrations, persisted formats and plugin bridges. Keep compatibility paths that still read supported user data. Exclude caches, temporary reports and generated build output from the repository.

Additional guides: [website (separate repository)](https://github.com/cursimple/cursimple.github.io), [today overview](today-overview.md), [holiday alarm policy](holiday-alarm-policy.md).

Widgets use native `RemoteViews`. Their historical receiver class names remain stable for existing launcher bindings. Shared QR encoding, camera scanning and crop calculations live in `feature-schedule/sharing` and serve both timetable and note import.

Compare APK sizes using the same build type and ABI. Debug skips R8. Release APKs compress DEX after R8, keep all three languages, collapse text resource names and use v2 signing on Android 7.0 and newer. Reference new text through `R`. Exempt resources looked up by name in `app/build.gradle.kts`. After upgrading the Android Gradle plugin, check the packaged DEX files, signatures and cold startup for each ABI.

`feature-plugin` extracts the extended icons in use from the official Material Icons library at build time. Each vector is parsed and cached on first use. Prefer explicit imports for new icons. After upgrading Compose, run `./gradlew :feature-plugin:testDebugUnitTest --tests '*MaterialVectorTest'` to compare the vectors with the originals. Release APKs group identical AndroidX licenses with their module names. Restore the `kotlin_builtins` resources if adding `kotlin-reflect`. Android extracts compressed native libraries for the device ABI at install time. Compare APK size and installed size again if adding large native libraries.
