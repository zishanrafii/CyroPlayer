# CyroPlayer

CyroPlayer is an Android audio and video player built with Kotlin, Jetpack Compose, and AndroidX Media3.

## Product principles

- **Primary language:** English for all app screens, dialogs, controls, notifications, and user-facing messages.
- **Easy navigation:** keep the primary destinations clear (Music, Videos, Playlists, Network, Search).
- **Progressive disclosure:** keep common playback actions visible and place advanced controls in clearly named sections or sheets.
- **Privacy first:** do not persist embedded network usernames/passwords in recent history or backup files.
- **Data safety:** never silently erase the Room database during a schema upgrade; add explicit migrations for future schema changes.

## Main technology

- Kotlin 2.0.21
- Android Gradle Plugin 8.5.0
- Gradle 8.7
- Jetpack Compose + Material 3
- AndroidX Media3 / ExoPlayer
- Room, DataStore, Hilt, WorkManager

## Build setup

1. Open the `CyroPlayer` folder in Android Studio.
2. Install the Android SDK for `compileSdk 34` and JDK 17.
3. Let Android Studio create a machine-specific `local.properties` file.
4. Sync Gradle and build the `app` configuration.

The Gradle wrapper distribution is configured for Gradle 8.7. The wrapper JAR is not included in this source archive. Install Gradle 8.7 locally and run `gradle wrapper --gradle-version 8.7` from the project root to regenerate the standard wrapper JAR and scripts before using `./gradlew`.

## Important implementation notes

- Room database is version 6 (with an explicit 5-to-6 migration). Do not increment the version without adding and testing a matching migration.
- PINs use PBKDF2-HMAC-SHA256. Legacy salted SHA-256 PIN hashes are accepted and upgraded after successful verification.
- Android 13+ notification permission is not a prerequisite for opening the media library.
- Android 14 selected-media access is accepted for video library access.
- Android system backup excludes the Room database because it contains privacy lock hashes; use the in-app JSON backup for supported non-sensitive metadata.
- Generated media is removed from cache only after a successful MediaStore publish.
- Backup import applies Room changes in a transaction. App Lock and Folder Lock PINs and media files are not included in backups.

## Verification status

A full Android build and device-level test run must be completed in an Android SDK environment. Static source checks and the standalone PIN-hasher compatibility check are not substitutes for an APK build or real-device QA.
