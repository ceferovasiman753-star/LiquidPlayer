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
