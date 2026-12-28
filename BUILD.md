# MirrorTV build

`MirrorTV` is a GPLv3 AirPlay receiver for Android TV and Google TV. It is a modified
fork of [`ebreen/shield-airplay`](https://github.com/ebreen/shield-airplay), which is
based on [`jqssun/android-airplay-server`](https://github.com/jqssun/android-airplay-server).
It contains no subscriptions, advertisements, analytics, or in-app purchases.

## Source provenance

- Direct fork base: `ebreen/shield-airplay` at `9949f34`
- Original base upstream: `jqssun/android-airplay-server` at `c8defdd` (Shield AirPlay 2.0 provenance)
- Release pin: use `git rev-parse HEAD` to pin a MirrorTV release commit.
- UxPlay: `462153392f2e30937424922039ff9f0cda5e7b1a` plus the tracked patch stack
- Cast V2 receiver: adapted from `weekdayjast/MiracastReceiver` (MIT, references `yukarikaname/openchromecast`); notice in `app/src/main/kotlin/io/github/jqssun/airplay/cast/LICENSE-weekdayjast.txt`
- Miracast receiver: adapted from `p3perLTU/wireless-display-receiver` (MIT); notice in `app/src/main/java/io/github/jqssun/airplay/miracast/LICENSE-p3perLTU.txt`
- FFmpeg: `38b88335f99e76ed89ff3c93f877fdefce736c13` (`n8.1.2`)
- libplist: `f41b1ea67045e0c09339974d83e389972d84f166`
- openssl-cmake: `4edd36a8dab5f85a8f92650b5bdf6e0cab13aab8`
- Source date epoch: derive from the release commit with `git log -1 --pretty=%ct`
- License: GPLv3. Preserve this source and license when distributing the APK.

## MirrorTV changes

- Unique application ID: `dev.airplaytv.receiver`
- App and default receiver name: `MirrorTV`
- Version 3.1.0: experimental Cast V2 media receiver (first free port from 8009 to 8020), Miracast (Wi-Fi Display) receiver screen, a Casting settings section, and upstream audit fixes (UxPlay patches 0010–0015 plus Kotlin DACP/HLS fixes; see `docs/UPSTREAM-ISSUES.md`)
- Version 3.0.1: fixed screen-mirroring audio delay and clicks after silent pauses. UxPlay keeps silent RTP frames in sequence, and the audio engine fills matching silence on the timeline in packet order
- Version 3.0.0: photo casting, Speaker mode, fixed AirPlay ports with automatic fallback, and more stable audio buffering defaults (larger adaptive cushion, 99th-percentile target, wider trim ceiling, larger low-latency output buffer)
- ARM64, ARMv7, and x86_64 native libraries (x86_64 for emulator use)
- Boot auto-start and background operation enabled by default
- Sticky service recovery when Android kills the process, only while **Run in background** is enabled
- JVM policy tests for service restart, opt-out, logging, theme, session lifetime, stale callbacks, and transient recovery
- Host-native regression harness: `JAVA_HOME=<jdk> bash app/src/test/native/run.sh`
- Media URLs are sanitized before logging; credentials, paths, queries, and fragments are removed
- Idle HTTP connection closure no longer owns the video lifetime; paused playback retains position and media-button routing
- Explicit stops stay final outside the narrow two-second receiver-local pause compatibility grace
- Native playback generations reject stale snapshots; `/play` no longer blocks its own HLS HTTP server
- Inherited from Shield AirPlay 2.0.1: negotiated AirPlay reverse connections receive real loading, playing, paused, and stopped state notifications; no fake playing state or broader stop suppression
- Inherited from Shield AirPlay 2.1.0: auto HDMI/seamless frame-rate matching (`DisplayModePolicy`), GLES Contrast-Adaptive Sharpening (`SharpnessMode`), 4K HEVC resolution handling (`ResolutionPolicy`), drift-guarded frame pacing (`FramePacingPolicy`), fast-start 4K Media3 buffering, live subtitle rendering and audio/subtitle track selection, live Stats HUD for AirPlay video and mirroring, reactive ViewModel state sync, debounced `Dispatchers.IO` log persistence, automatic mDNS discovery recovery, fullscreen music lounge, and OLED pixel shift
- Bounded recovery for transient source errors and expired live windows; retry work is canceled on stop
- TV-first navigation, larger typography, visible D-pad focus, safe edge margins, grouped settings and transport controls
- System, Light, and Dark app themes persist and update without restarting the receiver

## Features

- iPhone, iPad, and Mac screen mirroring
- Experimental Chromecast media receiver for permissive Cast senders such as VLC and pychromecast
- Miracast (Wi-Fi Display) receiver screen on TVs with Wi-Fi Direct and Wi-Fi Display
- Photo casting to the TV
- Speaker mode (audio-only AirPlay receiver)
- H.264 and H.265/HEVC hardware decoding
- AAC-ELD, AAC-LC, and ALAC audio
- AirPlay URL/HLS video playback and remote controls
- Music metadata, artwork, and transport controls
- Android TV remote navigation and Picture-in-Picture
- Optional four-digit PIN
- Resolution, frame-rate, overscan, latency, decoder, and debug controls
- Foreground service, multicast lock, wake lock, boot receiver, and automatic server start

## Important limits

- The sender and TV must normally be on the same LAN/subnet because discovery uses mDNS.
  Tailscale does not carry multicast DNS by default. It is useful for ADB installation, not automatic AirPlay discovery.
- DRM video, including protected Apple TV content, is not supported.
- AirPlay 2 multi-room audio is not implemented.
- Chromecast receiving is experimental and supports media URL casting from permissive senders only. Stock YouTube and Google Home reject the self-signed Cast certificate. Cast screen mirroring and DRM are not supported.
- Miracast requires TV firmware with Wi-Fi Direct and Wi-Fi Display. Google TV Streamer does not provide these, so the Miracast screen shows an unsupported message there.
- UxPlay uses a reverse-engineered FairPlay compatibility component. Its upstream project describes the legal status as unclear.

## Reproducible builder

The Dockerfile pins the base image by digest and installs these Android components:

- JDK 21
- Android SDK/API 36 and API-compatible Android Gradle Plugin 8.10.1
- Android Build Tools 35 and 36
- Android NDK `27.0.12077973`
- CMake `3.22.1`
- Gradle `8.11.1` from the checked-in wrapper

```bash
docker build --pull=false -t mirrortv-builder docker
```

Create a private signing keystore outside the repository and put its absolute path and credentials in ignored `local.properties` keys named `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.

The pure-Perl modules in `app/src/main/cpp/perl-modules/` come from the Perl 5 core distribution. They are copied into the OpenSSL source tree by `PatchOpenSSL.cmake` so that Windows build hosts with a minimal Perl can configure OpenSSL. They keep their own license notices.

Run tests, lint, and assembly as separate memory-limited Gradle processes. This avoids retaining the native compile, lint, and R8 graphs at the same time on an 8 GB build host.

```bash
export SOURCE_DATE_EPOCH=$(git log -1 --pretty=%ct)
docker run --rm --user "$(id -u):$(id -g)" \
  -e HOME=/tmp \
  -e GRADLE_USER_HOME=/gradle-cache \
  -e SOURCE_DATE_EPOCH \
  -v "$PWD:/workspace" \
  -v "$HOME/.cache/mirrortv-gradle:/gradle-cache" \
  -v "$HOME/.android-signing:/signing:ro" \
  -w /workspace \
  mirrortv-builder \
  ./gradlew clean testDebugUnitTest --no-daemon --max-workers=2 \
    '-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8'

docker run --rm --user "$(id -u):$(id -g)" \
  -e HOME=/tmp -e GRADLE_USER_HOME=/gradle-cache -e SOURCE_DATE_EPOCH \
  -v "$PWD:/workspace" \
  -v "$HOME/.cache/mirrortv-gradle:/gradle-cache" \
  -v "$HOME/.android-signing:/signing:ro" \
  -w /workspace mirrortv-builder \
  ./gradlew lintRelease --no-daemon --max-workers=2 \
    '-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8'

docker run --rm --user "$(id -u):$(id -g)" \
  -e HOME=/tmp -e GRADLE_USER_HOME=/gradle-cache -e SOURCE_DATE_EPOCH \
  -v "$PWD:/workspace" \
  -v "$HOME/.cache/mirrortv-gradle:/gradle-cache" \
  -v "$HOME/.android-signing:/signing:ro" \
  -w /workspace mirrortv-builder \
  ./gradlew assembleRelease --no-daemon --max-workers=2 \
    '-Dorg.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8'
```

The signed APK is written to `app/build/outputs/apk/release/app-release.apk`.
