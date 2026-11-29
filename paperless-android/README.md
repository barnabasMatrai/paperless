# paperless-android

Android (Kotlin) smartphone client for **Paperless**.

It does not re-implement anything: it opens a full Android `WebView` that
displays **PaperlessWebUI** — the website served by the `paperless-web`
container (**nginx on port 80**, which also proxies `/api` to `paperless-rest`).
Everything you can do in the browser you can do here, including uploading
documents, searching, etc.

## Target server

`BuildConfig.PAPERLESS_URL`, set by `paperlessUrl` in `gradle.properties`
(default `http://10.0.2.2`). Override per build:

- **Android Emulator** (host machine = `10.0.2.2`): `http://10.0.2.2` (port 80)
  → `http://10.0.2.2`, or `http://10.0.2.2:80`.
- **Real device**: the host's **LAN IP** where `paperless-web` is reachable,
  e.g. `-PpaperlessUrl=http://192.168.1.10`. The device must reach the host
  (same network; no emulator-only `10.0.2.2`). Make sure `paperless-web`
  publishes port `80` (`ports: ["80:80"]` in `docker-compose.yml`).
- Plain HTTP is allowed (`usesCleartextTraffic` + `network_security_config`);
  use `https://...` if you front Paperless with TLS.

```bash
./gradlew installDebug -PpaperlessUrl=http://192.168.1.10
```

## Open & run in Android Studio

1. **File → Open** this folder (`paperless-android`). Android Studio will
   configure Gradle (it can create `gradle-wrapper.jar` if missing; a JDK 17+
   is used; `compileSdk 35`, `minSdk 24`, `targetSdk 35`, Kotlin `2.0.21`,
   Android Gradle Plugin `8.5.2`, Gradle `8.9`).
2. Ensure an Android SDK + a running emulator/device.
3. **Run** (green ▶) on `app`.

### Gradle wrapper note

`gradle-wrapper.properties`, `gradlew`, `gradlew.bat` are included; the binary
`gradle/wrapper/gradle-wrapper.jar` is not (can't be generated offline). If
`gradlew` complains about a missing wrapper jar, either let **Android Studio
generate it**, or run `gradle wrapper` once with a system Gradle installed.
`local.properties` (`sdk.dir=...`) is normally written by Android Studio; it's
gitignored.

## Features (full web behaviour)

- JavaScript, DOM storage, cookies (login session persisted; flushed on
  pause/resume), `MIXED_CONTENT_COMPATIBILITY_MODE`, UTF-8.
- **File upload** `<input type="file">` (`onShowFileChooser`, incl. multiple
  selection + `FLAG_GRANT_READ_URI_PERMISSION`) → `PaperlessREST` uploads.
- **Downloads** (`setDownloadListener` → `DownloadManager`, incl. `Cookie`
  forwarding, filename guessing, `DIRECTORY_DOWNLOADS`).
- **JS dialogs** `alert`/`confirm`, link handling (`http(s)` stays in-app;
  `mailto:`/`tel:`/`intent:` → Android), `_blank`/window handling, zoom,
  pull-to-refresh, **back button** → WebView history, state save/restore,
  `INTERNET` + `ACCESS_NETWORK_STATE` + `WRITE_EXTERNAL_STORAGE`(≤28)
  permissions, adaptive launcher icon, `PaperlessApplication`.

## Structure

```
paperless-android/
  build.gradle.kts / settings.gradle.kts / gradle.properties
  gradle/wrapper/gradle-wrapper.properties
  app/
    build.gradle.kts
    src/main/AndroidManifest.xml
    src/main/java/at/technikum/paperless/android/
      PaperlessApplication.kt
      MainActivity.kt
    src/main/res/...
```
