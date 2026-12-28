<p align="center">
  <img src="docs/banner.png" alt="MirrorTV - free, open-source AirPlay receiver for Android TV and Google TV" width="100%"/>
</p>

<p align="center">
  <a href="https://github.com/softwarecrackonly-bot/mirrortv/releases/latest"><img src="https://img.shields.io/github/v/release/softwarecrackonly-bot/mirrortv?style=flat-square" alt="Latest release"/></a>
  <img src="https://img.shields.io/github/license/softwarecrackonly-bot/mirrortv?style=flat-square" alt="GPLv3 license"/>
  <img src="https://img.shields.io/badge/Android%20TV%20%7C%20Google%20TV-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android TV and Google TV"/>
  <img src="https://img.shields.io/badge/ads-none-brightgreen?style=flat-square" alt="No ads"/>
</p>

# MirrorTV

A free, open-source AirPlay receiver for **Android TV and Google TV**. No ads, subscriptions, analytics, or paid feature gates.

Licensed under [GPLv3](LICENSE).

## What it does

- **Mirror your screen:** iPhone, iPad, and Mac screen mirroring with H.264/HEVC hardware decoding, up to 4K, optional HDR passthrough, and GLES Contrast-Adaptive Sharpening (CAS).
- **Play music:** AAC-ELD, AAC-LC, and ALAC audio, album artwork, metadata, and media controls.
- **Cast video:** AirPlay URL/HLS playback with fast-start 4K buffering, auto frame-rate matching (`24p`/`25p`/`50p`/`60p`), live subtitles, audio track switching, and TV-remote controls.
- **Cast photos:** Send a photo from an iPhone or iPad to show it full screen on the TV.
- **Speaker mode:** Use the receiver as an audio-only AirPlay speaker, like a HomePod-style endpoint.
- **Fit your TV:** D-pad navigation, live display/HDR/network status bar, Stats HUD, OLED pixel shift, picture-in-picture, and light/dark themes.
- **Stay available:** Optional PIN, boot start, mDNS discovery recovery on network changes, background operation, and automatic port fallback when another app already holds AirPlay port 7000.

### Version 3.0.0 highlights

- App name: **MirrorTV** (`dev.airplaytv.receiver`; the package ID is unchanged, so existing installs update in place).
- Photo casting and Speaker mode.
- Fixed AirPlay ports (RTSP/HTTP 7000, mirror data 7100, UDP timing 7011, control 6001, data 6000) with automatic fallback if the port is busy.
- More stable audio: larger adaptive jitter cushion, 99th-percentile target by default, slower jitter history decay, a wider trim ceiling, and a larger low-latency hardware output buffer. These changes are intended to reduce the audio cuts and underruns seen during screen mirroring.

## Install

1. Download the latest signed release APK (`MirrorTV-3.0.0-release.apk`) from the **Releases** page of this repository.
2. Install it on your Android TV or Google TV device, or use ADB:

   ```bash
   adb install -r MirrorTV-3.0.0-release.apk
   ```

3. Open **MirrorTV**. Allow **Display over other apps** if you want incoming casts to open automatically.
4. Connect the phone and TV to the same Wi-Fi/LAN. On the iPhone, open **Control Center → Screen Mirroring** and choose **MirrorTV**, or use the **AirPlay** button in a media app.

Updates signed with the same release key keep app data. If another receiver app holds port 7000, MirrorTV tries the next ports and advertises the active port.

## Limits

- DRM-protected video, including protected Apple TV content, is not supported.
- AirPlay 2 multi-room audio is not supported.
- Network and sender compatibility can vary.
- UxPlay includes a reverse-engineered FairPlay compatibility component whose upstream project describes its legal status as unclear. Review the laws that apply where you use or distribute it.

## Build and contribute

```bash
git clone --recurse-submodules https://github.com/softwarecrackonly-bot/mirrortv.git mirrortv
cd mirrortv
```

- **[Build guide](BUILD.md):** pinned toolchain, signing, and release commands.
- **[Development guide](AGENTS.md):** architecture, privacy rules, lifecycle behaviour, and device acceptance.
- **[Code of Conduct](CODE_OF_CONDUCT.md):** rules for respectful participation and how to report problems.
- **CI:** `.github/workflows/ci.yml` runs unit tests, lint, and a debug APK build on pushes and pull requests.

Keep APKs, build caches, signing keys, `local.properties`, device captures, and private logs out of Git. Distributable binaries belong in Releases.

## License and credits

MirrorTV is licensed under [GPLv3](LICENSE). Corresponding source and upstream attribution must remain available when you distribute modified builds.

This project is a modified fork of [ebreen/shield-airplay](https://github.com/ebreen/shield-airplay), which is based on [jqssun/android-airplay-server](https://github.com/jqssun/android-airplay-server). It also uses work from [UxPlay](https://github.com/FDH2/UxPlay), [FFmpeg](https://ffmpeg.org), [libplist](https://github.com/libimobiledevice/libplist), [OpenSSL](https://www.openssl.org), [Oboe](https://github.com/google/oboe), and [Next Player](https://github.com/anilbeesetti/nextplayer). Bundled third-party components keep their own licenses; see their source trees and `app/src/main/cpp/third_party/`.

Not affiliated with Apple Inc. Product names and trademarks belong to their respective owners.
