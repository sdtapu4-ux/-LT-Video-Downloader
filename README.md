# LT Video Downloader

**Developer:** LT Tapu Sutradhar  
**Package:** `com.lt.videodownloader`  
**Minimum SDK:** 24 (Android 7.0+)  

LT Video Downloader is a share-first Android video download manager built with Kotlin, Jetpack Compose, Material 3, Room, WorkManager, OkHttp, DataStore, and AndroidX Media3 ExoPlayer.

## Core Workflow

1. Open a supported video app or browser and tap **Share**.
2. Select **LT Video Downloader** from the Android Share Sheet (`ACTION_SEND` / `ACTION_VIEW`).
3. The app validates the shared URL, identifies the authorized source adapter, and displays video metadata and available quality levels.
4. Select your preferred quality and tap **Download**.
5. Track live transfer progress in the **Download Manager**, and play or share saved files from **Completed** using the built-in Media3 ExoPlayer.

## Architecture & Source Adapters

- **MVVM + Clean Architecture** organized under `core/`, `data/`, `domain/`, `source/`, `downloader/`, `media/`, `navigation/`, and `ui/`.
- **Modular `VideoSourceAdapter` System**:
  - `DirectMediaAdapter`: Direct MP4/WEBM/MOV files with HTTP `HEAD` / Range inspection.
  - `OfficialApiAdapter`: Authorized JSON media APIs returning multi-quality streams.
  - `AuthorizedWebsiteAdapter`: Public HTML5 `<video>` and OpenGraph media metadata.
  - `UnsupportedSourceAdapter`: Explicit policy-compliant recognition for restricted sources (including YouTube Terms of Service & DRM guard).
- **Security**: HTTPS/HTTP validation, private-network / loopback blocking, safe redirect hop verification, and filename sanitization.

## Build & Test Commands

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```
