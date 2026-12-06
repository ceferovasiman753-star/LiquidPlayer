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
