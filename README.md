# Lyra Music Player

Lyra Music is a modern, high-performance Android music streaming and DJ automix application built with Jetpack Compose and AndroidX Media3. It combines Apple Music-inspired fluid glass design with YouTube InnerTube high-resolution audio streaming, time-synced karaoke lyrics, and an automated Best Part DJ transition engine.

## Key Features

- **Apple Music & Liquid Glass UI**: Fluid background color extraction from album artwork, frosted glass navigation bars, and GPU-accelerated floating player sheets with spring physics.
- **Best Part Automix & Peak Highlights**: Automatically analyzes YouTube "Most Replayed" heatmaps and synced lyrics chorus repetition to locate the peak highlight of every song. Cues playback 5 seconds before the best part peak and crossfades seamlessly with 5s DJ transitions.
- **BPM & Harmonic Key Matching**: Automatically sorts playlist tracks by tempo (BPM) and Camelot key compatibility for seamless DJ sets.
- **Time-Synced Lyrics & Karaoke**: Synchronized lyrics with syllable-level glow illumination and instant best-part jumping.
- **10-Band Equalizer & Sound Effects**: Hardware equalizer, Bass Boost, virtualizer, and custom genre presets.
- **Android Auto Support**: Full MediaBrowser service supporting car head unit browsing and on-screen Equalizer preset controls.
- **YT Music Studio Audio First**: Prioritizes official YouTube Music studio audio (`ATV`) over music video clips (`OMV`) to eliminate video skit intros and ensure exact lyrics synchronization.
- **Optimized Release APK**: Fully optimized with R8 code and resource shrinking down to **9.4 MB**.

## Tech Stack

- **UI**: Jetpack Compose, Material 3, Haze (Frosted Glass Blur)
- **Audio Playback**: AndroidX Media3 (ExoPlayer, MediaSession, MediaLibraryService)
- **Networking**: OkHttp, YouTube InnerTube API Engine
- **Language**: 100% Kotlin & Coroutines

## Build Instructions

```bash
./gradlew :app:assembleRelease
```
Output: `app/build/outputs/apk/release/app-release.apk` (9.4 MB)

## License

MIT License
