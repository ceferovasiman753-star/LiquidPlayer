# Liquid Player

Музыкальный плеер для Android (Kotlin + Jetpack Compose) в стиле iOS Liquid Glass.

- Играет музыку с телефона (MediaStore) — полностью офлайн
- Скачивает треки с YouTube в MP3 (yt-dlp + ffmpeg внутри приложения)
- Bluetooth-колонки, проводные наушники, кнопки гарнитуры, шторка уведомлений, фоновое воспроизведение
- Свайп между вкладками с эффектом «жидкого стекла»

## Сборка APK
Каждый push в `main` запускает GitHub Actions → APK в Artifacts (`LiquidPlayer-apk`) и в Releases.

Локально: `gradle assembleDebug` (JDK 17, Android SDK 35).

## HAZARD 7007 sound panel update

- Added a fifth synthesized tone preset, PULSAR.
- Added three short audio excerpts extracted from the user-provided `1000320717.mp4` as separately playable CLIP 1–3 samples in the PA panel.
- Existing HI-LO / YELP / WAIL / HORN and PTT controls remain available.

Important: the three clips are excerpts from the user's video, not verified factory recordings or identified HAZARD 7007 modes. The synthesized presets are simulations, not recordings of the original siren unit. Do not use the app to imitate emergency vehicles or on public roads.

### External CC0 sound references (not bundled as factory audio)

These third-party effects are CC0 but are AI-generated / generic sound effects, not authentic Premier 7007 recordings:
- Police Wail: https://sfxmint.com/sounds/mechanical-siren-02
- Police Yelp: https://sfxmint.com/sounds/mechanical-siren-31
- Air Horn: https://sfxmint.com/sounds/air-horn-02

They are listed as optional references only; the app does not download or stream them.


## Updated alert tone engine

The generic WAIL, YELP, HI-LO, HORN and PULSAR tones use a richer synthesized waveform, smoother sweeps, harmonic layers, a short attack ramp and soft limiting. These are original synthetic effects, not authentic recordings or factory presets from any emergency service. Use only for private simulation/entertainment, not on public roads or to impersonate emergency services.

## ASIMAN ULTIMATE (v2.0.0 source update)

- Added an animated in-app Liquid Dynamic Island with live track title, playback pulse and quick controls.
- Added Android home-screen shortcut creation: pinned app shortcut plus dynamic quick actions for Player, Equalizer and the sound panel (launcher support may vary).
- Improved service-link recognition for YouTube, TikTok and Instagram links in the existing Import flow. Spotify links are read for metadata, then tracks are matched to available YouTube results by the existing workflow; this is not Spotify audio playback or Spotify offline-download integration.
- Downloads continue to be stored in the app's private music library. On Android 10+, a second copy is also published to `Music/LiquidPlayer` through MediaStore, where it is visible to other music apps. On older Android versions the private app copy remains available.
- Added Subwoofer, Club, Hip-hop and Rock audio presets. Super Bass DSP control now scales up to +64 dB with soft limiting. This is an extreme digital processing range, not a promise of +64 dB acoustic loudness; start low and protect hearing and speakers.
- Lock-screen playback uses Android Media3 MediaSession metadata and system media controls. The exact lock-screen appearance is controlled by the Android version and device manufacturer; the app cannot replace the system lock screen.

### Build and verification

This archive contains the Android Studio / Gradle project source. It is not a prebuilt APK. Build with JDK 17 and Android SDK 35 using Android Studio or `gradle assembleDebug`. The source was reviewed and packaged here; a local Android build could not be run in this environment, so compile/runtime verification remains to be completed on an Android build machine.

## Liquid Glass home-screen widget (2.1.0)
1. Install the app and start playback once.
2. Long-press an empty area of the Android home screen.
3. Open **Widgets**, find **Liquid Player**, then drag the widget onto the home screen.
4. Use play/pause and next directly from the widget; tap the card to open the app.

The widget uses Android RemoteViews and the same Media3 ExoPlayer instance as the app. The system lock-screen and notification controls continue to be supplied by MediaSession.


### v2.2.0 notes
- Home-screen widget refresh no longer initializes an idle audio engine. This reduces unnecessary resource use when Android redraws widgets or recreates the app process.
- Media playback remains owned by the single shared ExoPlayer instance.


## ASIMAN ULTIMATE v2.3.0 — Liquid Glass refinement
- Reworked all shared glass surfaces with a layered translucent tint, broad specular reflection, glossy top band, inner bevel and subtle cyan/magenta edge dispersion.
- The full player now has adaptive ambient colour lighting behind the album artwork and a curved glass panel around track details and the seek bar.
- MediaSession metadata now supplies display title, artist subtitle and album artwork URI for Android lock-screen / notification presentation. The final lock-screen layout and artwork loading still depend on Android and the device manufacturer.
- Rendering remains lightweight and does not add a continuously running backdrop blur.

Build note: this is a source ZIP, not an APK. Full Gradle compilation and device testing still need to be performed with JDK 17 and Android SDK 35.
