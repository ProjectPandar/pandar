# Pandar Android app

A Jetpack Compose + Material 3 Android client for `pandar-hub`. Located at
`mobile/android/` with package `zip.iptables.pandar.android`.

See also the Material Design 3 design canvas in `design/pandar-android/` and
earlier design notes:
[`docs/superpowers/specs/2026-07-05-android-compose-app-design.md`](superpowers/specs/2026-07-05-android-compose-app-design.md)
and
[`docs/superpowers/specs/2026-07-08-android-hub-browser-login-design.md`](superpowers/specs/2026-07-08-android-hub-browser-login-design.md).

## Features

- **Onboarding & Auth**: Hub URL setup with `/api/v1/auth/status` connection
  probe (`SetupScreen`), OAuth / PKCE browser sign-in via `/mobile-sign-in`
  (`LoginScreen`), and server switching.
- **Devices (`设备`)**: Fleet health overview, Needs Attention alerts (HMS
  warnings, stalled/failed jobs, offline agents), docked search & status
  filters, live WebSocket updates, and `LinkPrinterSheet` for both Bambu Lab
  and Klipper / Moonraker printers.
- **Printer Console**: Live authenticated fMP4 camera playback via Media3
  ExoPlayer (`camera.mp4`) with fullscreen mode and active print overlay, 2×2
  quick controls (pause/resume, confirmed stop, chamber light, X/Y/Z axis jog &
  confirmed auto-homing), print speed selector (`Silent` / `Standard` / `Sport`
  / `Ludicrous`), multi-nozzle toolhead selector (`select_extruder`), hotend /
  bed / chamber temperature sheets, controllable cooling fan speed sliders,
  visual AMS / Moonraker filament channel tiles (load / unload / reread RFID /
  refresh materials), HMS & compatibility summary, edit/delete printer, and
  per-printer recent jobs.
- **Jobs (`任务`)**: Searchable, filterable job history with expandable
  details, retry-dispatch, reprint, delete, clear history, and full
  **Dispatch Job** workflow (`OpenDocument` file picker, 3MF metadata preview,
  plate selection, AMS slot mapping, timelapse & auto-bed-leveling options).
- **Agents & Diagnostics (`Agent`)**: Paired agents list, pairing bundle
  generation (`agent_env`), credential rotation, printer sync, LAN discovery
  with one-tap prefilled linking, and per-printer connectivity diagnostics
  checklist (`DiagnosticsScreen`).
- **Settings & Administration (`设置`)**: Workspace summary & rename,
  WebSocket live status & reconnect, persisted light/dark/system theme and
  language preferences, **Members & Invites** (`UsersScreen`), and **API Tokens
  & Audit Events** (`AccessSecurityScreen`).

## Build prerequisites

- Android Studio Ladybug or newer (or a JDK 17 + Android SDK 36 command-line
  setup).
- Android SDK platform 36 and build-tools.
- The Gradle wrapper scripts are committed, but the `gradle-wrapper.jar` binary
  is not. If it is missing, generate it once with:

  ```bash
  cd mobile/android
  gradle wrapper --gradle-version 8.13
  ```

  (or simply open the project in Android Studio, which supplies the wrapper jar).

## Build and test

```bash
cd mobile/android
./gradlew :app:testDebugUnitTest           # JVM unit tests
./gradlew :app:compileDebugAndroidTestKotlin # Compose androidTest compile check
./gradlew :app:lintDebug                   # Android lint
./gradlew :app:assembleDebug               # debug APK
./gradlew :app:connectedDebugAndroidTest   # emulator/device Compose tests
```

The axis Compose instrumentation tests exercise local callbacks only. They do
not send movement or Home commands to a Hub or a real printer.

The Rust workspace and the Next.js frontend are unaffected by this module; the
repo-wide `cargo fmt` / `cargo clippy --workspace` / `cargo nextest run
--workspace` and `npm run build:web` checks do not cover it.

## Architecture

Single-module app (`:app`), no Hilt. `AppContainer` (created in
`PandarApplication`) owns `SettingsRepository`, `AuthRepository`,
`authenticatedOkHttpClient` (shared with Media3 `OkHttpDataSource`),
`PrinterEventsRepository`, and `PandarRepository`, plus the Retrofit
`PandarApi` rebuilt when the hub base URL changes. Networking uses OkHttp +
Retrofit + `kotlinx.serialization` (single `appJson` instance). Semantic status
colors are dark-mode aware (`LocalPandarStatusColors`) and always paired with an
icon and text label.

Remaining follow-ups: Keystore-backed encrypted token storage (tokens are
currently stored in plain DataStore) and expanding Hub `mobile:session` admin
authorization for workspace rename, join links, and agent pairing endpoints.
