# Changelog

## 2.3.2
- Fixed the Liquid Glass inner highlight drawing in `Glass.kt` by replacing the unresolved `drawOutline` call with a supported stroked draw operation.
- Preserved the existing glass gradients, reflections, tinting, and outer rim.
- Bumped Android versionCode to 7.

# ASIMAN ULTIMATE — Changelog

## v2.3.1
- Fixed the Compose `drawOutline` compilation error by removing an invalid top-level import; `drawOutline` is resolved from the `DrawScope` receiver inside `drawBehind`.
- Bumped Android version to 2.3.1 (versionCode 6).

# ASIMAN ULTIMATE — LiquidPlayer 2.0.0

## Included in this source update

- Existing Kotlin + Jetpack Compose app preserved; no full rewrite to Rust.
- New animated in-app Liquid Glass Dynamic Island with playback pulse, current track and quick play/pause/next controls.
- Home screen action to create Android shortcuts. Adds quick actions for Player, Equalizer and sound panel to the app icon menu and requests a pinned home-screen shortcut. Availability depends on launcher support.
- Expanded supported import-link recognition to YouTube, TikTok and Instagram, alongside the existing Spotify metadata import.
- Downloads remain in the app's private music library. Android 10+ also gets a second MediaStore copy under `Music/LiquidPlayer`.
- Super Bass DSP scale increased to +64 dB with soft limiting, plus Subwoofer, Club, Hip-hop and Rock presets.
- Existing siren panel, audio controls, library, favorites, playback, search, visual design, and creator credit retained.
- Android Media3 MediaSession continues to provide background playback and system lock-screen media controls with track metadata/artwork.

## Important limits

- The Dynamic Island is an in-app Android UI, not a replacement for the Android system status bar or a true system-level iPhone Dynamic Island.
- Android controls the exact lock-screen media card appearance by device and OS version.
- Public-folder export uses MediaStore on Android 10+. On Android 8/9, the app-private download remains available.
- Platform import/download availability varies by service, region, login state and content permissions. Only save material you have permission to download.
- +64 dB is an extreme digital DSP gain setting, not guaranteed acoustic loudness. The limiter reduces digital clipping but cannot guarantee speaker/headphone safety.

## Build

Open the `LiquidPlayer` folder in Android Studio with JDK 17 and Android SDK 35, then build `app` → `assembleDebug`. This archive is source code, not an APK. The current environment did not have Gradle or an Android SDK available, so a device build and runtime test still need to be performed.

## 2.1.0 — Home Widget & Performance
- Added a Liquid Glass Android home-screen widget with track title, artist, play/pause and next controls.
- Widget metadata refreshes when playback state or the current track changes.
- Reduced pager blur radius and only applies blur to pages farther from the active page to reduce GPU load while preserving depth transitions.
- Added widget setup instructions to README.


## v2.2.0 — Widget & playback lifecycle optimization
- Widget rendering now reads the already-running shared player without creating an idle ExoPlayer/audio session.
- Widget refreshes are lighter and avoid unnecessary audio-resource allocation after process recreation.
- PlaybackService removes its widget listener only from an existing player, avoiding accidental player creation during teardown.
- Version bumped to 2.2.0 (versionCode 4).


## v2.3.0 — Liquid Glass refinement
- Reworked the shared glass material: layered translucent tint, broad specular reflection, glossy upper band, subtle inner bevel, and refractive cyan/magenta edge accents.
- Added adaptive ambient colour pools behind the full player artwork for a more dimensional Now Playing screen.
- Kept the material rendering lightweight: no expensive continuous backdrop blur was added.


## v2.3.3 — Download reliability
- Isolated every yt-dlp run in a unique temporary directory and process ID, preventing stale output from being mistaken for a new download.
- Verify the generated MP3 is present and non-empty before reporting success; publish it atomically to the app library.
- Re-check/update the public Music/LiquidPlayer MediaStore copy instead of treating an existing entry as proof that a fresh copy is complete.
- Keep the app-private verified copy even if exporting to public Music fails.
