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

A free, open-source AirPlay, Chromecast, and Miracast receiver for **Android TV and Google TV**. Turn your TV into a receiver for AirPlay screen mirroring, music, photos, and video from iPhone, iPad, and Mac, plus experimental Chromecast media casting and a Miracast receiver screen on supported TVs. No ads, accounts, subscriptions, analytics, or paid feature gates.

Licensed under [GPLv3](LICENSE).

**[Download MirrorTV (latest APK)](https://github.com/softwarecrackonly-bot/mirrortv/releases/latest)** · [All releases](https://github.com/softwarecrackonly-bot/mirrortv/releases) · [Build from source](BUILD.md)

## Screenshots

<p align="center">
  <img src="docs/screenshots/overview.png" alt="MirrorTV overview screen with Ready for AirPlay status" width="49%"/>
  <img src="docs/screenshots/settings.png" alt="MirrorTV settings screen with display and theme options" width="49%"/>
  <br/>
  <sub><b>Overview</b> and <b>Settings</b> on Android TV</sub>
</p>

<p align="center">
  <img src="docs/screenshots/mirroring.png" alt="iPhone home screen mirrored to the TV with MirrorTV" width="100%"/>
  <br/>
  <sub><b>Screen mirroring:</b> an iPhone home screen shown on the TV through MirrorTV</sub>
</p>

## What it does

- **Mirror your screen:** iPhone, iPad, and Mac screen mirroring with H.264/HEVC hardware decoding, up to 4K, optional HDR passthrough, and GLES Contrast-Adaptive Sharpening (CAS).
- **Play music:** AAC-ELD, AAC-LC, and ALAC audio, album artwork, metadata, and media controls.
- **Cast video:** AirPlay URL/HLS playback with fast-start 4K buffering, auto frame-rate matching (`24p`/`25p`/`50p`/`60p`), live subtitles, audio track switching, and TV-remote controls.
- **Cast photos:** Send a photo from an iPhone or iPad to show it full screen on the TV.
- **Chromecast (experimental):** Cast V2 media receiver for media links from permissive senders such as VLC or pychromecast. It uses the first free port from 8009 to 8020.
- **Miracast receiver screen:** Wi-Fi Display sink on TVs that support Wi-Fi Direct and Miracast.
- **Speaker mode:** Use the receiver as an audio-only AirPlay speaker, like a HomePod-style endpoint.
- **Fit your TV:** D-pad navigation, live display/HDR/network status bar, Stats HUD, OLED pixel shift, picture-in-picture, and light/dark themes.
- **Stay available:** Optional PIN, boot start, mDNS discovery recovery on network changes, background operation, and automatic port fallback when another app already holds AirPlay port 7000.

### Version 3.1.0 highlights

- Added an experimental Cast V2 media receiver under **Settings → Casting**. VLC and pychromecast can load media links; stock YouTube, Google Home, and Chromecast screen mirroring are not supported.
- Added a Miracast receiver screen under **Settings → Casting**. It works only on TVs with Wi-Fi Direct and Wi-Fi Display.
- Added a **Casting** section in Settings, with a switch for the Chromecast receiver and a button for the Miracast screen.
- Fixed upstream issues: malformed `/scrub` and `/rate` requests, oversized mirror and NAL payloads, pairing/auth input bounds, HLS playlist and language crashes, BLE discovery evicting the active session, HLS master query handling, DACP ID padding and mDNS fallback, and HLS retry for extension-less playlist URLs. See [docs/UPSTREAM-ISSUES.md](docs/UPSTREAM-ISSUES.md).

### Version 3.0.1 highlights

- Fixed screen-mirroring audio glitches and delay after silent pauses. Silent RTP frames stay on the audio timeline, so sound no longer builds a multi-second delay, bursts after a pause, or clicks when it starts again.
- Existing installs update in place; the package ID is unchanged.

### Version 3.0.0 highlights

- App name: **MirrorTV** (`dev.airplaytv.receiver`; the package ID is unchanged, so existing installs update in place).
- Photo casting and Speaker mode.
- Fixed AirPlay ports (RTSP/HTTP 7000, mirror data 7100, UDP timing 7011, control 6001, data 6000) with automatic fallback if the port is busy.
- More stable audio: larger adaptive jitter cushion, 99th-percentile target by default, slower jitter history decay, a wider trim ceiling, and a larger low-latency hardware output buffer. These changes are intended to reduce the audio cuts and underruns seen during screen mirroring.

## Install

**[Download the latest signed release APK](https://github.com/softwarecrackonly-bot/mirrortv/releases/latest)** (about 26 MB), then:

1. Install it on your Android TV or Google TV device. You can copy the APK to the TV and open it, or use ADB:

   ```bash
   adb connect <TV-IP>:5555   # optional, only if ADB is enabled on the TV
   adb install -r MirrorTV-*-release.apk   # use the downloaded APK file name
   ```

2. Open **MirrorTV**. Allow **Display over other apps** if you want incoming casts to open automatically.
3. Connect the phone and TV to the same Wi-Fi/LAN. On the iPhone, open **Control Center → Screen Mirroring** and choose **MirrorTV**, or use the **AirPlay** button in a media app.

Updates signed with the same release key keep app data. If another receiver app holds port 7000, MirrorTV tries the next ports and advertises the active port.

## Requirements and compatibility

- **TV:** Android TV or Google TV on Android 7.0 (API 24) or newer. Tested on Google TV Streamer (Android 14) and an Android TV emulator (Android 16, x86_64).
- **Sender:** iPhone, iPad, or Mac with AirPlay.
- **Network:** Both devices must be on the same Wi-Fi or local network. The network must allow mDNS discovery. MirrorTV uses AirPlay port 7000 by default and tries the next ports if it is busy.
- **APK:** Signed release build with `arm64-v8a`, `armeabi-v7a`, and `x86_64` native libraries. No root or account is required.

## Limits

- DRM-protected video, including protected Apple TV content, is not supported.
- AirPlay 2 multi-room audio is not supported.
- Chromecast receiving is experimental and limited to media URL casting from permissive senders. Stock Cast senders reject the self-signed receiver certificate. Cast screen mirroring and DRM are not supported.
- Miracast requires TV firmware that supports Wi-Fi Direct and Wi-Fi Display. Google TV Streamer does not, so the Miracast screen shows an unsupported message there.
- Network and sender compatibility can vary.
- UxPlay includes a reverse-engineered FairPlay compatibility component whose upstream project describes its legal status as unclear. Review the laws that apply where you use or distribute it.

## Privacy

MirrorTV has no ads, accounts, analytics, telemetry, subscriptions, or paid features. Network traffic is used only for local AirPlay, Cast, and Miracast discovery, control, and media.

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

| Component | Used for | License |
| --- | --- | --- |
| [UxPlay](https://github.com/FDH2/UxPlay) | AirPlay protocol and mirroring engine | GPL-3.0 |
| [FFmpeg](https://ffmpeg.org) | Software ALAC audio decoder (minimal build) | LGPL-2.1-or-later |
| [libplist](https://github.com/libimobiledevice/libplist) | Apple property list parsing | LGPL-2.1-or-later |
| [OpenSSL](https://www.openssl.org) | Cryptography for AirPlay pairing and encryption | Apache-2.0 |
| [openssl-cmake](https://github.com/viaduck/openssl-cmake) | OpenSSL build scripts | MIT |
| [Oboe](https://github.com/google/oboe) | Low-latency Android audio output | Apache-2.0 |
| [Next Player](https://github.com/anilbeesetti/nextplayer) | UI and player design reference | GPL-3.0 |
| [MiracastReceiver](https://github.com/weekdayjast/MiracastReceiver) | Experimental Cast V2 media receiver reference | MIT |
| [openchromecast](https://github.com/yukarikaname/openchromecast) | Cast V2 protocol reference | MIT |
| [wireless-display-receiver](https://github.com/p3perLTU/wireless-display-receiver) | Miracast (Wi-Fi Display) receiver reference | MIT |
| AndroidX, Media3, Compose, Hilt, Kotlin | Android app libraries | Apache-2.0 |

Not affiliated with Apple Inc. Product names and trademarks belong to their respective owners.

## Special thanks

- [jqssun](https://github.com/jqssun) for the original [android-airplay-server](https://github.com/jqssun/android-airplay-server).
- [ebreen](https://github.com/ebreen) for [shield-airplay](https://github.com/ebreen/shield-airplay), the Android TV base.
- [FDH2](https://github.com/FDH2) and the UxPlay contributors for the AirPlay server and protocol work.
- [null-dev](https://github.com/null-dev), [cosminmocan](https://github.com/cosminmocan), [BasedLFO](https://github.com/BasedLFO), [TheSkyentist](https://github.com/TheSkyentist), [c0mrrr](https://github.com/c0mrrr), and [scavin](https://github.com/scavin) for their contributions to the upstream projects.
- [weekdayjast](https://github.com/weekdayjast) and [yukarikaname](https://github.com/yukarikaname) for the Cast V2 receiver reference and openchromecast work.
- [p3perLTU](https://github.com/p3perLTU) for the Miracast (Wi-Fi Display) receiver reference.
- The FFmpeg, libplist, OpenSSL, Oboe, and Next Player projects for the tools and design work they share.
