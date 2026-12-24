<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" alt="Luna Music Logo" width="120"/>

  # Luna Music

  <p align="center">
    <strong>A modern Android music player built with Kotlin, Jetpack Compose, Media3, custom audio DSP, and free World Online Radio.</strong>
  </p>

  <p align="center">
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/License-GPLv3-blue.svg?style=for-the-badge" alt="GNU GPL v3.0" />
    </a>
    <img src="https://img.shields.io/badge/Kotlin-2.0.20-7F52FF?style=for-the-badge&logo=kotlin" alt="Kotlin" />
    <img src="https://img.shields.io/badge/Jetpack_Compose-UI-4285F4?style=for-the-badge&logo=android" alt="Jetpack Compose" />
  </p>

  [**Features**](#features) · [**Tech Stack**](#tech-stack) · [**Building**](#building-from-source) · [**Open Source**](#open-source) · [**Contributing**](#contributing) · [**Disclaimer**](#disclaimer) · [**License**](#license)
</div>

> [!IMPORTANT]
> Luna Music is an independent third-party audio player and client. It is not affiliated with, endorsed by, or connected to YouTube, Google, Spotify, or any third-party service in any way. Use it at your own discretion.

---

**Luna Music** is a feature-rich open-source Android audio player combining local lossless playback (including native `libFLAC` decoding), streaming support, free global online radio, fluid synced lyrics with shader-driven visuals, and a custom Material 3 Compose UI.

## <a id="features"></a>Features

- **Modern Compose UI:** Reactive interface built with Jetpack Compose and Material 3.
- **Free World Online Radio:** Live stations across UK / EU, Africa, Americas, USA / Canada, and Asia powered by the open-source [Radio Browser](https://www.radio-browser.info/) directory, with country filters, saved favorites, and live ICY Now Playing titles.
- **Immersive Player & Fluid Visuals:** Full-screen player with real-time dynamic warp visuals, frosted glass blur surfaces, animated canvas art, and physics-driven transitions.
- **Real-Time Synced Lyrics:** Line- and word-level synced lyrics with multiple visual styles, translation support, and multiple lyric providers.
- **Custom Audio DSP:** Powered by **Media3 (ExoPlayer)**, native **libFLAC** decoding, precision audio sink, crossfade/automix transitions, and **JadOO DSP** audio processing.
- **Native System Integration:** Media3 `MediaSessionService` background playback, lock-screen media controls, home-screen widgets, and sleep timer.
- **Library & Import Support:** Local folder scanning, playlists, liked tracks, offline downloads with embedded metadata tags, and playlist/track import backed by Room Database.

## <a id="tech-stack"></a>Tech Stack

- **Language & Build:** Kotlin (`2.0.20`), Android Gradle Plugin (`8.9.1`), KSP
- **UI:** Jetpack Compose, Material 3, Haze, Cupertino Compose
- **Playback & Audio:** AndroidX Media3 (`ExoPlayer`, `HLS`, `DASH`, `Session`), native `libFLAC` (C/C++ via NDK & CMake)
- **Architecture & DI:** MVVM, Coroutines & Flow, Dagger Hilt
- **Networking & Storage:** OkHttp, Coil, Room Database, WorkManager

## <a id="building-from-source"></a>Building from Source

### Prerequisites
- **JDK:** 17
- **Android Studio** (or Android SDK CLI tools)
- **Android SDK:** `compileSdk 36` (`minSdk 24`, `targetSdk 35`)
- **NDK:** `27.0.12077973`
- **CMake:** `3.22.1`

### Steps

1. Clone the repository:
   ```bash
   git clone https://github.com/fgeorge0307/Luna_music-.git
   cd Luna_music-
   ```
2. Open the project in **Android Studio** (or set `ANDROID_HOME` in your environment).
3. Build a debug APK (release signing via `keystore.properties` is optional—see [keystore.properties.example](keystore.properties.example)—and falls back to debug signing when absent):
   ```bash
   ./gradlew assembleDebug
   ```
4. Run unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```
5. Install directly from Android Studio (**Run**) or via `adb install`.

## <a id="open-source"></a>Open Source & Attribution

- **Source Repository:** [fgeorge0307/Luna_music-](https://github.com/fgeorge0307/Luna_music-)
- **Upstream Open-Source Project:** Based on the GPLv3 open-source [Varun7009/Obsidian-Music](https://github.com/Varun7009/Obsidian-Music) codebase.
- **Radio Directory:** Powered by the free, community-maintained [Radio Browser API](https://www.radio-browser.info/).
- **Third-Party Credits:** See [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) for third-party libraries, `libFLAC`, shaders, and audio DSP attributions.

## <a id="contributing"></a>Contributing

Contributions are welcome! Please review our [Contributing Guide](CONTRIBUTING.md), [Code of Conduct](CODE_OF_CONDUCT.md), and [Security Policy](SECURITY.md) before submitting a Pull Request.

[**Contributing Guide**](CONTRIBUTING.md) · [**Code of Conduct**](CODE_OF_CONDUCT.md) · [**Maintainers**](MAINTAINERS.md) · [**Security Policy**](SECURITY.md) · [**Third-Party Licenses**](THIRD_PARTY_LICENSES.md)

## <a id="disclaimer"></a>Disclaimer & Legal Notice

Luna Music is an independent, community-driven audio player and client. It is **not** affiliated with Google LLC, YouTube, Spotify, or any of their parent companies.

- **No Media Hosting:** Luna Music does not host, upload, or store copyrighted media files. It operates strictly as a local player and client interface to user-accessible or public APIs.
- **User Responsibility:** Users are responsible for ensuring their use of external streaming or metadata services complies with applicable local laws and service terms.
- **Copyleft:** Luna Music is free software under the GPLv3. Any redistribution of binaries must also provide the Corresponding Source under the same license.

## <a id="license"></a>License

Luna Music is free software released under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) for the full license text.
