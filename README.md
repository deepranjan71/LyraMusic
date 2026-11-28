# Lyra Music Player 🎵 (v4.5.0 Stable)

[![Android](https://img.shields.io/badge/Platform-Android%2010%2B-green.svg)](https://developer.android.com)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-blue.svg)](https://developer.android.com/jetpack/compose)
[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

**Lyra Music** is a modern, high-performance, open-source Android music player combining Apple Music-inspired fluid glass design with advanced DJ mixing capabilities, YouTube InnerTube audio streaming, and time-synced lyrics.

---

## ✨ Key Features in v4.5.0 Stable

### ⚡ **Best Part Automix & DJ Transitions**
- **Heatmap & Chorus Analysis**: Automatically analyzes YouTube "Most Replayed" heatmaps and synced lyrics to locate the exact peak highlight ("Best Part") of every track.
- **5-Second Pre-Lead & Post-Lead**: Automatically starts playback 5 seconds before the best part peak, plays through the highlight, and smoothly crossfades over 5 seconds into the next track's cue point.
- **BPM & Harmonic Key Matching**: Groups and optimizes playlist sequences by tempo (BPM) and Camelot key compatibility for seamless transitions.

### 🍎 **Apple Music & Liquid Glass UI**
- **Frosted Glass Actions**: Immersive glass blur context menus for playlists and albums.
- **Dynamic Color Backdrops**: Extracts dominant color palettes from album artwork for live fluid background glows.
- **Fluid Mini & Full Player**: GPU-accelerated floating player sheet with smooth spring animations.

### 🎵 **High-Resolution Streaming & YT Music First**
- **InnerTube Multi-Client Resolver**: Resolves high-bitrate Opus/AAC audio streams directly from YouTube Music label catalogs.
- **Studio Audio Preference**: Prioritizes clean studio audio (`ATV`) over music video clips (`OMV`) to eliminate video skit intros and ensure exact lyrics synchronization.

### 🎤 **Synced Lyrics & Karaoke**
- Time-synced lyrics with syllable-level glow illumination and instant best-part jumping.

### 🎛️ **10-Band Equalizer & Sound Effects**
- Built-in hardware equalizer, bass boost, virtualizer, and custom genre presets.

### 🚗 **Android Auto Support**
- Full media browser service supporting car head unit browsing (For You, Recent, Liked, Playlists, Downloads, Equalizer presets) and on-screen EQ quick-controls.

---

## 📱 Build & Installation

Lyra Music is fully optimized with R8 code and resource shrinking, resulting in a lightweight **9.4 MB release APK**.

### Build Release APK
```bash
./gradlew :app:assembleRelease
```
The compiled APK will be available at:
`app/build/outputs/apk/release/app-release.apk`

---

## 🛠️ Tech Stack
- **UI**: Jetpack Compose, Material 3, Haze (Frosted Glass Blur)
- **Playback**: AndroidX Media3 (ExoPlayer & MediaSession)
- **Networking**: OkHttp, YouTube InnerTube API Engine
- **Audio Processing**: Custom AudioProcessors, Equalizer, DJ Crossfade Engine

---

## 📄 License
Lyra Music is open-source software released under the [MIT License](LICENSE).
