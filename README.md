# Dub Studio for Android

An early Android foundation for a video dubbing application. This repository started empty; this preview is **not** a complete AI dubbing system.

## What works

- Open a video using Android's document picker, with persistent access where the provider permits it. Play, pause, seek, change speed and volume, and resume the last position. Local files work offline.
- Keep references to opened videos in a small on-device library and remove references without deleting the source file.
- Open valid YouTube links in the YouTube app or browser. YouTube playback is handled by the official client, not downloaded or embedded.
- Download direct HTTPS video files that you are authorized to download using Android Download Manager; check actual system status and open a completed download. The system handles transfer and network interruptions. YouTube URLs are not accepted by this downloader.
- Edit and save original/translated notes per video and speak the translated text using an installed Android text-to-speech voice. This is a reading aid, **not** synchronized dubbing or translation. TTS availability and offline behavior depend on the selected Android engine and installed voice data.
- Persist settings locally. The app does not contain or request API keys.

## Not yet implemented

NVIDIA model discovery/inference, video transcription, machine translation, generated synchronized audio tracks, background separation, captions/subtitle import/export, offline AI model management/inference, YouTube metadata/audio track discovery, a local HTTP range server, and full download pause/cancel/progress controls are not implemented. Android's media framework streams and seeks content URIs directly; it is not a local HTTP server. No feature silently falls back to a cloud AI provider. For private or restricted media, use a provider's authorized export and Android's file picker. Do not use this application to circumvent access controls or copyright restrictions.

## Build / preview release

Android Studio with JDK 17, Android SDK 35 and Gradle 8.9: `gradle assembleDebug`. The APK is `app/build/outputs/apk/debug/app-debug.apk`. CI builds the same APK and uploads it as a workflow artifact. To publish a GitHub prerelease, run the **Android APK** workflow on the desired branch and enter a new release tag. The preview APK uses the debug signing key and should not be used as a production release. Production distribution requires a securely managed release signing key, testing on devices, and an appropriate versioning/release process.

## Privacy

Library references, playback position, notes, and settings are stored in the app's private preferences. Files selected through the picker remain with their original provider. Downloads are managed by Android in the public Downloads collection. Removing a library entry does not erase its source. Android's text-to-speech engine may have its own network and privacy policy; select an offline voice in system settings when needed.
