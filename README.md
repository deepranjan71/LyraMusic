# 🎵 Lyra Music Player (v2.0.0)

**Lyra** is a high-fidelity, Apple Music & Spotify inspired Android music streaming application built natively with **Jetpack Compose**, **AndroidX Media3 (ExoPlayer)**, and **Kotlin**. It delivers 320kbps audio resolution, live time-synced karaoke lyrics, a full 5-band in-app equalizer with Bass Boost, and seamless multi-category search.

---

## 📲 Direct Download
Download the signed production APK directly to any Android 11+ phone:
👉 **[Download Lyra v2.0.0 Release APK](https://github.com/deepranjan71/Lyra-Music-Player/raw/main/release/Lyra-v2.0.0-release.apk)**

---

## ✨ Key Features

- 🎧 **320kbps High-Fidelity Audio**: Real-time stream decryption and playback using native ExoPlayer engine.
- 🎤 **Time-Synced Karaoke Lyrics**: Real-time auto-scrolling lyrics with active line scale/color animations and tap-to-seek functionality powered by LrcLib.
- 🎛️ **Advanced In-App Equalizer**: Full 5-band equalizer (-15 dB to +15 dB), Bass Boost slider, 3D Surround Virtualizer, and presets (*Bass Heavy*, *Flat*, *Pop*, *Rock*, *Jazz*, *Vocal Boost*).
- 🧑‍🎤 **Full Artist Discography & Bio**: View artist biography, top popular hits, and **ALL albums & singles** with step-by-step backstack navigation.
- 🔍 **Multi-Category Rich Search**: Debounced live search across Songs, Albums, Playlists, and Artists.
- 🟢 **Spotify Playlists Integration**: Browse Spotify featured playlists with automatic stream matching.
- 📱 **Connected Audio Device Info**: Detects and displays connected Bluetooth / audio output devices (e.g. `🎧 Nothing Ear`, `🎧 AirPods Pro`, `🎧 Phone Speaker`).
- 📞 **Smart Interruption & Audio Focus**: Notification sounds pass by quietly without interrupting playback, while incoming phone calls automatically pause and resume.
- 🖤 **120Hz Dark Slate UI**: Sleek `#121214` dark slate theme, Apple Music capsule sliders without thumb circles, shimmer skeleton placeholders, custom playlists, and full-screen settings page.

---

## 🛠️ Tech Stack & Libraries

| Component | Technology / Library |
| :--- | :--- |
| **Language** | Kotlin 2.0+ |
| **UI Framework** | Jetpack Compose + Material 3 |
| **Audio Engine** | AndroidX Media3 ExoPlayer (`v1.3.1`) + MediaSessionService |
| **Audio Effects** | Android AudioFX API (`Equalizer`, `BassBoost`, `Virtualizer`) |
| **Network & Parsing** | OkHttp 4 + Gson + Org.JSON |
| **Image Loading** | Coil Compose 2.6+ & AndroidX Palette |
| **Decryption** | DES / PKCS5Padding |
| **Min SDK** | Android 11 (API 30+) |
| **Target SDK** | Android 15 (API 35) |

---

## 🚀 Getting Started

### Prerequisites
- Android Studio Jellyfish / Ladybug or newer
- JDK 17
- Android SDK 35

### Building the Project

1. **Clone the repository:**
   ```bash
   git clone https://github.com/deepranjan71/Lyra-Music-Player.git
   cd Lyra-Music-Player
   ```

2. **Open in Android Studio** and let Gradle sync.

3. **Build & Run:**
   ```bash
   ./gradlew assembleDebug
   ```

---

## ⚖️ Legal & Content Disclaimer

> [!NOTE]
> **Lyra** is an open-source educational media player application created for demonstration and personal research purposes. 
> - Lyra does **not** host, store, copy, or re-distribute copyrighted audio files or media content.
> - All track metadata, album artwork, lyrics, and audio streams are retrieved dynamically via public web APIs and belong entirely to their respective content owners and trademark holders.
> - This project contains **no private developer API keys, passwords, database credentials, or secret access tokens**.

---

## 👤 Developer

- **Developer**: **Deep Ranjan**
- **App Version**: `v2.0.0`
- **License**: Open Source / MIT

---

*Enjoy seamless, high-fidelity music streaming with Lyra!* 🎶