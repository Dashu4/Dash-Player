# Dash Player

A lightweight, high-performance Android music player built with **Kotlin**, **Jetpack Compose**, and **Media3** — supporting **Android 6.0+**, **Android Auto**, **Audio Lab / DSP**, **USB OTG + USB DAC**, and **offline/online lyrics**.

## Features
- **Name:** Dash Player (`settings.gradle.kts`, `strings.xml`, UI, Android Auto root label)
- **Android 6.0+ (`minSdk = 23`):** Core library desugaring enabled, API 23+ storage/permission fallbacks, vector icon compatibility.
- **Android Auto Launcher Icon Fix:**
  - `res/xml/automotive_app_desc.xml` declares `<uses name="media" />` **only**.
  - Pure `OfflineMusicService : MediaLibraryService()` (no `CarAppService`, no `<uses name="template" />`, no `minCarApiLevel = 8`).
  - Browse tree: `All Songs`, `Albums`, `Artists`, `OTG Drives` + voice search.
- **Zero Modules:** No dynamic `:modules:*` packs, no module store, no remote streaming providers.
- **Audio Lab / DSP / Equalizer (Lab Tab):**
  - Attached directly to ExoPlayer's `audioSessionId` (with safe API 23+ fallback guards).
  - Multi-band **Equalizer** with presets (`Flat`, `Bass Boost`, `Vocal`, `Rock`, `Pop`, `Jazz`, `Classical`, `Electronic`, `Custom`) + per-band sliders.
  - **Bass Boost**, **Virtualizer / Surround**, and **Loudness Enhancer**.
  - Master Audio Lab on/off toggle; all settings persisted.
- **USB OTG & USB DAC Support:**
  - **USB OTG:** SAF folder picker (`ACTION_OPEN_DOCUMENT_TREE`) with persisted read permissions, recursive scanning, removable volume detection, `StorageEventReceiver` for plug/eject events, and direct `ACTION_VIEW` playback.
  - **USB DAC:** Live detection via `AudioManager.getDevices()` + `AudioDeviceCallback` (API 23+), displaying DAC name and supported sample rates inside the **Lab** tab and **Now Playing** header.
- **Lyrics with Enable/Disable & Online Fetch:**
  - Checks: (1) local sidecar `.lrc`, (2) OTG sidecar `.lrc`, (3) local disk cache (`cacheDir/lyrics`), (4) **LRCLIB** online (`https://lrclib.net/api/get`, free/no API key).
  - Quick lyrics toggle button in **Now Playing** + separate **Enable Lyrics** and **Fetch Lyrics Online** switches in **Settings**.
  - `INTERNET` permission is used **solely** for optional lyrics fetching.

## How to Build the APK
> This machine did not have JDK 17, Gradle, or the Android SDK installed, so open the project in Android Studio or run Gradle once those are installed.

1. Open `C:\Users\Phoenix Solutions\.gemini\antigravity\scratch\DashPlayer` in **Android Studio**.
2. Sync Gradle, then run **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
   - Or CLI: `gradle assembleDebug`
3. Output APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Android Auto Setup Note (Sideloaded APKs)
1. On your phone: **Android Auto settings → Version** → tap 10 times to unlock Developer mode.
2. Menu → **Developer settings → Unknown sources** → turn on.
3. Open **Customize launcher** and verify **Dash Player** is checked.
