# Dub Studio for Android

An early Android foundation for a video dubbing application. This repository started empty; this preview is **not** a complete AI dubbing system.

## What works

- Open a video using Android's document picker, with persistent access where the provider permits it. Play, pause, seek, change speed and volume, and resume the last position. Local files work offline.
- Keep references to opened videos in a small on-device library and remove references without deleting the source file.
- Fetch public YouTube titles, channel names and thumbnails via oEmbed, and open valid YouTube links in the YouTube app or browser. YouTube playback is handled by the official client, not downloaded or embedded.
- Download authorized direct HTTPS video files into app-private storage with pause, resume and cancel. YouTube URLs are not accepted by this downloader.
- Edit and save original/translated notes per video and speak the translated text using an installed Android text-to-speech voice. Notes can be translated with NVIDIA and synthesized as untimed speech; imported subtitles can also be translated and used for timed offline speech. TTS availability and offline behavior depend on the selected Android engine and installed voice data.
- Persist settings locally. An optional NVIDIA API key is stored encrypted using Android Keystore.

## Not yet implemented

background separation, embedded captions, YouTube duration/audio track discovery, are not implemented. Seekable content URIs are served through a loopback-only, random-token local HTTP endpoint with byte-range support. Providers that cannot expose seekable files fall back to direct Android media playback. The server does not enable cross-origin browser access. No feature silently falls back to a cloud AI provider. For private or restricted media, use a provider's authorized export and Android's file picker. Do not use this application to circumvent access controls or copyright restrictions.

## Build / preview release

Android Studio with JDK 17, Android SDK 35 and Gradle 8.9: `gradle assembleDebug`. The APK is `app/build/outputs/apk/debug/app-debug.apk`. CI builds the same APK and uploads it as a workflow artifact. To publish a GitHub prerelease, run the **Android APK** workflow on the desired branch and enter a new release tag. The preview APK uses the debug signing key and should not be used as a production release. Production distribution requires a securely managed release signing key, testing on devices, and an appropriate versioning/release process.

## Privacy

Library references, playback position, notes, and settings are stored in the app's private preferences. Files selected through the picker remain with their original provider. New downloads are kept in app-private storage; earlier Android Download Manager files remain in public Downloads. Removing a library entry does not erase its source. Android's text-to-speech engine may have its own network and privacy policy; select an offline voice in system settings when needed.

## AI translation and speech track

In Settings, save an NVIDIA Build API key and choose a model from the live NVIDIA model catalog. The key is encrypted with a non-exportable Android Keystore key. NVIDIA's catalog may include models that do not support chat or are not available to your account; select an appropriate chat model and check NVIDIA's current pricing and quota. With a video open, enter an original transcript and press **Translate with NVIDIA**. Only transcript text is sent; the app does not upload the video. Successful translations are cached locally. Translation may be inaccurate and should be reviewed.

Select a language tag and install an offline Android TTS voice for it, then generate a speech track from the translated text. The app only chooses voices reported by Android as offline-capable. Engine behavior and voice installation depend on the device; review the engine's privacy policy. Generated audio is stored in private app storage and can be played as a separate track or deleted without touching the video. The untimed notes track starts at the video beginning. For timed dubbing, import SRT/VTT captions, optionally translate them, and select **Generate timed offline dub from captions**. A separate on-device audio file is generated for each cue. The player starts each cue at its timestamp and cuts off speech at the cue end; speech can be accelerated up to 2× to fit, so long lines may still be cut off. Overlapping or out-of-order cues must be edited before generation. It does not identify speakers. Disable original audio in Settings if you don't want both tracks playing. Automatic language detection and speaker diarization are not yet implemented. Caption translation sends one request per uncached cue to NVIDIA; this can consume significant quota. No original video or audio is uploaded.

SRT and WebVTT caption files can be imported into the player. They are stored per video and shown according to the player position, independently of the speech track. Styled cues and embedded captions are not supported; captions can be edited and exported as SRT.

## On-device translation

In Settings set different source and target language tags. Under Offline Models, explicitly download the required Google ML Kit models over Wi-Fi. Afterwards, use **Translate notes on device** or **Translate captions on device**. Translation calls do not request model downloads; if the models are missing, the operation fails with an instruction to install them. The model manager can list and remove installed translation models. Model download connects to Google and is subject to its terms and availability. Model sizes are not reported by this integration. Offline video transcription uses an imported Vosk speech model as described below.

## Offline video transcription

Open **Offline Models**, follow the link to Vosk's model catalog, download a model for the video's spoken language, and import the ZIP. The app validates the model using Vosk and stores it privately. Then open an authorized local video and select **Transcribe video offline**. Android decodes the first audio track incrementally, and Vosk generates approximate timed captions entirely on device. Review and correct recognition errors; the selected model determines the language and there is no automatic language detection or speaker identification. Use the existing caption translation and timed dub controls afterwards. SRT export is available in the player. Processing may be slow or use substantial memory; keep the app open.

## NVIDIA speech

Optionally select a voice using **Discover NVIDIA speech voices** in Settings. Set a full BCP-47 target tag such as `en-US`, then use **Generate timed NVIDIA speech (online)** with timed captions. The app asks for confirmation before sending each caption's text to NVIDIA's documented Magpie speech endpoint; the video and audio are not uploaded. Each cue is a separate request and may consume quota. The result uses the same timed playback mechanism as offline speech. API availability, voice support, pricing and terms are controlled by NVIDIA. There is no voice cloning.

## NVIDIA online transcription

With an NVIDIA API key and a full source language tag (for example `en-US`) configured, the player offers **Transcribe with NVIDIA (online)**. After confirmation, the app decodes the first audio track locally and sends only 12-second mono WAV chunks to NVIDIA's documented Parakeet transcription endpoint, not the video file. This endpoint returns text without word timestamps, so captions use approximate chunk boundaries and require review and editing. Requests may consume quota; languages and account access are controlled by NVIDIA. The offline Vosk button never invokes this endpoint.

The player has independent original and current/translated caption switches, so both can be displayed together. Caption font size, color, background opacity and timing delay are saved independently of dubbing. Captions are displayed below the video rather than overlaid.

## Managed direct downloads

The Downloads screen can transfer an authorized public HTTPS video into app-private storage, with pause, resume, cancel, speed and estimated time. WorkManager keeps a transfer scheduled across process restarts. Resume uses HTTP Range and a strong ETag or Last-Modified validator; if the server does not provide one, a paused transfer restarts from the beginning instead of appending potentially different content. YouTube and restricted streams are not supported. Android may pause or stop long-running transfers due to system limits. Previously downloaded public files remain accessible through Android Downloads.

## Automatic offline dubbing

After installing the Vosk speech model, the ML Kit source/target language models and an offline Android voice, open a local video and choose **Start automatic offline dub**. The app transcribes the video, translates the resulting captions locally, and synthesizes timed speech. Each stage can be disabled independently in Settings; if transcription is off, import or generate captions first. The automatic offline pipeline does not call NVIDIA. The app must remain open during processing. Review the transcript, translation and timing: these models are not guaranteed to be accurate, and speech that cannot fit a cue can be cut off.

The player also exposes original-audio volume and available embedded audio tracks. Picture-in-picture is offered only when Android reports device support; hardware keyboard space and arrow keys control playback and seeking. Device and media-format support varies.

For background preservation, the player can link and play a separately prepared background-audio track alongside the dub, synchronized to the video position. Import an authorized track that begins at the same time as the video and disable original audio if needed. The app does not automatically separate music or effects from dialogue; without an imported background track, original audio can instead be mixed with the dub.

**Start automatic dub** offers three explicitly selected modes: offline (Vosk + ML Kit + Android voice), hybrid (Vosk + NVIDIA text translation + Android voice), or online (NVIDIA transcription, translation and speech). The app asks before transmitting audio or text. Enabled pipeline stages are controlled independently in Settings. Online transcription uses coarse twelve-second boundaries and all results require review.

When importing a Vosk ZIP, you may enter a trusted SHA-256 digest obtained independently from the model distributor. The archive is checked before extraction; without a digest, only structural and Vosk model-load validation is performed.

The library displays available duration and video thumbnails, language preferences, generated-track status and whether a file is app-private or provider-managed. **Manage generated files** removes captions, notes, a generated dub or a background reference independently without deleting the source video. Provider-managed files may require their own offline availability settings.

Use **Fullscreen** to move the active video and captions into a fullscreen player without reopening the media. The back button or **Exit fullscreen** restores the workspace.

The target-language settings let you choose an installed offline Android TTS voice and adjust its speech-generation rate. NVIDIA voices are selected separately through live voice discovery.

**Export dubbed audio as WAV** writes a separate speech track to a location you choose. Timed cue files are stitched incrementally with silence and timing fit. Export supports consistent 16-bit mono/stereo PCM WAV cues; Android engines that produce another WAV encoding cannot be stitched and will show an error. The exported track does not include original or background audio.

Settings includes an **offline-only** switch that blocks new NVIDIA AI jobs and discovery requests. It does not cancel requests already in progress or block explicit model downloads. Video transcription, translation and speech in the offline pipeline remain on-device.

Download auto-open and automatic playback are separate switches. When the Downloads screen observes completion, auto-open loads the file; playback starts only if its separate switch is enabled.

Caption appearance also supports font family and positioning above or below the video; fullscreen captions are shown over the video near its bottom.

The Offline Models screen samples the app's process CPU and memory usage and shows available system RAM and app storage. CPU percentage is measured relative to one core and can exceed 100% on multicore devices.

Successful transcripts are cached for sources that expose reliable file size and last-modified metadata. Cache keys include the source identity, metadata, recognition provider and model/language; sources without enough metadata are transcribed again rather than risking stale results. Android may clear these cached transcripts to reclaim storage.

The caption editor exports the current subtitles in either SRT or WebVTT format.

For videos that permit embedding, **Watch embedded** uses YouTube's official no-cookie embed in a WebView. Playback requires internet and is governed by YouTube; it is not a download or a source of audio for local dubbing. The embed may be unavailable for restricted or non-embeddable videos; open those in YouTube instead.

NVIDIA requests retry selected temporary HTTP and network errors with bounded exponential backoff. A timeout can occur after the provider has processed a request, so a retry may consume additional quota.

The CI device test downloads a checksum-pinned Vosk English model and upstream Vosk test speech solely as test fixtures. It verifies offline model import and transcription on an Android emulator; these fixtures are not bundled into the released app.

Speech model imports copy the chosen archive into app-private temporary storage and verify that exact copy before extraction, preventing a changing document provider from substituting unverified bytes. Imports require temporary free storage for both the archive and extracted model.
