# Upstream issue audit (2026-12-28)

This audit compares the current MirrorTV fork with:

- `jqssun/android-airplay-server` issues and open pull requests
- `ebreen/shield-airplay` (fork base `9949f34`; no newer upstream commits)
- `FDH2/UxPlay` issues and commits after the pinned commit `46215339` (`2026-08-22`)

Status terms:

- **Fixed here:** code changed in this fork by this audit.
- **Already fixed:** the current fork already handles it, or the upstream item was closed as fixed.
- **Deferred:** valid problem, but the fix needs device testing or files outside this audit.
- **Out of scope:** desktop, OEM firmware, store, or a feature request.

## Fixes added by this audit

| Patch / file | Change | Issue |
| --- | --- | --- |
| `patches/UxPlay/0010-validate-scrub-rate.patch` | Reject malformed `/scrub` and `/rate` URLs, check `=` and non-finite values, and require the valid `?position=` / `?value=` form in the router. | #119 |
| `renderer/AirPlayVideoPlayer.kt` | Reject non-finite playback rates (`nan`/`inf`) before `PlaybackParameters`. | #119 |
| `patches/UxPlay/0011-bound-mirror-payload-and-nal-sizes.patch` | Bound client-controlled mirror `payload_size`, H.264 SPS/PPS sizes, and HEVC VPS/SPS/PPS sizes. | UxPlay security / client crash |
| `patches/UxPlay/0012-harden-pairing-and-auth.patch` | Bound pair-setup-pin proof and epk/authTag copies, validate the 32-byte digest nonce, reject a missing SRP user, retry short SRP salt/verifier generation. | UxPlay #119-era security; jqssun PR #121 |
| `patches/UxPlay/0013-guard-hls-playlists-and-languages.patch` | Replace HLS `assert(current_video)` paths with NULL checks (404/error), and bound HLS `LANGUAGE="..."` parsing. | UxPlay #550/#545; jqssun #106 / PR #120 |
| `patches/UxPlay/0014-keep-session-on-ble-discovery.patch` | A Bluetooth LE discovery probe no longer evicts the active session under `nohold`. | jqssun #54 |
| `patches/UxPlay/0015-handle-hls-master-query-and-relative-playlist.patch` | Accept `/master.m3u8?...` and copy the master playlist unchanged when the absolute URI prefix is absent. | jqssun #79 (query-string part) |
| `audio/DacpController.kt` | Pad DACP IDs to 16 hex digits; add one-shot mDNS SRV fallback when NSD is blocked or silent. | jqssun #118, PR #108 |
| `renderer/AirPlayVideoPlayer.kt` | Retry once as HLS when ExoPlayer rejects an extension-less playlist URL. | jqssun #111 |

All 15 UxPlay patches apply in order on a fresh archive of pinned `46215339` with `git apply --unidiff-zero` (validated in a temporary tree). On 2026-12-28 the combined tree passed `testDebugUnitTest` and `assembleRelease`, including the native UxPlay build. On a Google TV Streamer, a Cast V2 test client loaded and played an MP4 to `IDLE/FINISHED`, and the Miracast screen opened with a clear unsupported message because the device has no Wi-Fi Direct.

## jqssun/android-airplay-server issues

| # | State | Title | Status in MirrorTV |
| --- | --- | --- | --- |
| 119 | open | `/scrub` or `/rate` without a value stops the app | **Fixed here** — patch 0010 and finite-rate guard. |
| 118 | open | TV remote buttons fail when DACP ID loses its leading zero | **Fixed here** — `DacpController` pads ID to 16 digits; one-shot fallback from PR #108 added. |
| 117 | open | AirPlay server not working on Android TV after iOS updates | **Needs device** — no reproduction on Google TV Streamer with current iOS; needs logs and iOS version. |
| 116 | open | Wrong mirroring colors on Fire TV (MT8696 + PowerVR) | **Needs hardware** — device-specific Cb/Cr sampler workaround not applied; Streamer uses MT8696/PowerVR and has no reported color fault; risks regressions without a Fire TV. |
| 115 | open | YouTube buffers indefinitely on SberBox 1 / iPhone 11 | **Needs device/logs** — HLS player error details are now logged; needs a device capture. |
| 114 | open | In-app updater with idle auto-update | **Out of scope** — feature request; adds network/update surface. |
| 111 | open | HLS URL without `.m3u8` fails (`UnrecognizedInputFormatException`) | **Fixed here** — one-time HLS retry in `AirPlayVideoPlayer`. |
| 110 | open | App closes when board pen overlay opens during mirroring (Android 8, no PiP) | **Deferred** — needs `MainActivity`/PiP lifecycle work and Android 8 device. |
| 109 | closed | Using AirPlay server with created hotspot | **Out of scope** — closed upstream; network discovery limits remain in README. |
| 106 | open | FORTIFY `strncpy` crash in `master_playlist_process_language` | **Already fixed in pin + hardened** — pinned UxPlay already uses dynamic `list_languages`; patch 0013 bounds quote parsing. |
| 105 | open | Close on disconnect, nicer PIN, always ask PIN | **Feature request / partial** — PIN and disconnect policies exist; the rest is UI/feature work. |
| 101 | open | Android 14 NsdManager mDNS reply overflows with many IPv6 addresses | **Deferred** — workaround needs an app-owned IPv4-only mDNS responder; existing `NsdServiceManager` works on Streamer; requires multi-IPv6 device testing. |
| 100 | open | Advertise as speaker rather than Apple TV | **Already fixed** — Speaker mode/device type added in 3.0.0. |
| 99 | open | AirPlay 2 only | **Out of scope** — AirPlay 2 multi-room is not implemented. |
| 97 | open | TCL Android TV 11 frozen by TCL FreezeManager | **Out of scope / OEM firmware** — vendor service restriction; no app-side fix. |
| 93 | open | macOS caps mirroring at 8 Mbit/s H.264 | **Deferred** — macOS sender preference; requires upstream/sender-side investigation. |
| 92 | open | Wake Fire TV/Android TV when mirroring starts | **Deferred** — needs `MainActivity`/`AirPlayService` wake behavior; outside this audit. |
| 91 | open | App crashes on low-RAM Android TV 12 | **Needs logs/device** — no reproduction; needs crash logcat and device model. |
| 90 | open | Confirmation of new connections | **Feature request / partial** — `ALLOW_NEW_CONN` exists; confirmation dialog is not implemented. |
| 89 | open | Wrong colors on CTouch Riva D2 (Android 13) | **Needs hardware** — display/GPU color issue; no device. |
| 87 | open | Black mirroring on Realtek RTD6748 (`RTK_EGL` pitch=0/0) | **Needs hardware/vendor** — GLES/Vendor EGL issue; no device. |
| 84 | open | App shows "playing" for seconds after TV pause | **Deferred** — `AirPlayService.onProgress` forces `_playing=true`; file excluded from this audit. |
| 83 | open | 10-foot TV interface proposal | **Already addressed** — TV-first UI, D-pad focus, themes, and stats HUD are in this fork. |
| 82 | open | Mirroring A/V sync offset changes on reconnect (Mi Box S, macOS) | **Needs device/upstream** — not reproduced on Streamer; needs macOS + Mi Box trace. |
| 79 | open | HLS master URL query string / relative media URIs fail | **Partially fixed here** — patch 0015 handles `?query` and uninitialized playlist copy; relative URI resolution in FCUP/media table is still deferred. |
| 73 | open | TikTok handover while mirroring leaves grey video placeholder | **Needs device** — TikTok/YouTube sender flow; no `/play` request seen; no device capture available. |
| 72 | open | Intermittent A/V micro-stutters on Sony BRAVIA / Android 9 | **Needs device** — 3.0.1 audio timeline fixes may help; not verified on that device. |
| 65 | open | Publish to Google Play Store | **Out of scope** — store packaging/account. |
| 61 | open | Advertise Android screen color profile | **Out of scope / feature** — protocol enhancement. |
| 59 | closed | Support Android 6.0 (API 23) | **Out of scope** — minSdk is 24. |
| 54 | closed | Mac mirroring drops on BLE probes / 64 s without audio | **Fixed here** — patch 0014 ignores BLE probes under `nohold`; README/UI note for audio-off limit not changed (UI excluded). |
| 53 | closed | Volume locked to 100% | **Already fixed** — volume handling and patch 0006; closed upstream. |
| 52 | closed | "Open on connect" fails when PIN is required | **Already fixed/closed upstream** — fork has launch-on-connect; not re-tested on PIN devices. |
| 51 | closed | H.265 decoder not detected on MediaTek Hisense | **Partially addressed** — fork decoder policy has MTK whitelist/fallback; generic MTK devices still follow the whitelist. Needs that device to verify; forcing HEVC was not added to avoid regressions. |
| 50 | open | SELinux denies `/dev/ashmem` on old Android | **Needs device/OS** — old Android SELinux/allocator behavior; not reproduced on modern Android. |
| 49 | closed | AirPlay video fails on localhost `master.m3u8` | **Already fixed/closed** — HLS proxy and playlist patches; not re-tested on Mi Box S. |
| 44 | open | PipeWire AirPlay Sink gets 501 for ANNOUNCE | **Out of scope** — non-Android sender; UxPlay video ANNOUNCE support is separate. |
| 42 | open | Music Assistant / TuneBlade cannot connect | **Open / needs protocol capture** — third-party sender compatibility; strict pair-verify enforcement was intentionally not ported because it can worsen compatibility. |
| 41 | closed | Photo casting from Photos app | **Already fixed** — photo casting added in 3.0.0. |
| 39 | closed | Playback state not cleared after audio disconnect | **Already fixed/closed** — fork clears state on audio teardown; not re-tested on tablet. |
| 38 | closed | Fire TV sleeps during mirroring | **Already fixed** — keep-screen-on/wake-lock support exists in fork. |
| 36 | closed | Volume issues as audio receiver | **Already fixed** — volume range/volume patch stack; closed upstream. |
| 35 | closed | Remote UX bug | **Already fixed** — TV D-pad focus/control updates in fork. |
| 32 | closed | F-Droid reproducible build failed | **Out of scope** — F-Droid packaging; fork has pinned reproducible toolchain only. |
| 30 | closed | Black screen when decoder cannot handle client video | **Already addressed** — decoder selection/fallback and resolution policy in fork. |
| 29 | closed | Praise | **No action**. |
| 27 | closed | Audio delay | **Improved in 3.0.1** — silence-marker feed and packet-order barrier remove pause stalls; final device listening check remains. |
| 26 | open | Manual Dark Mode setting | **Already implemented** — System/Light/Dark theme setting exists. |
| 24 | closed | Server or receiver? | **No action**. |
| 23 | closed | H.265 on NVIDIA SHIELD | **Out of scope / old device** — fork decoder policy; closed upstream. |
| 14 | closed | Sender volume changes ignored | **Already fixed** — volume-while-paused patch 0006 and volume handling. |
| 12 | closed | Could not connect to "Android AirPlay" | **Already fixed** — naming/discovery updated in fork. |
| 9 | closed | Android TV screensaver during mirroring | **Already fixed** — keep-screen-on/wake lock. |
| 8 | closed | Bright splash screen | **Already fixed** — theme system. |
| 7 | closed | Unstable keyframe on legacy Google TV | **Already addressed** — decoder policy/frame pacing in fork; closed upstream. |
| 1 | closed | Android TV support | **Already fixed** — fork is Android TV first. |

## jqssun open pull requests reviewed (known fixes not yet merged there)

| PR | Status in MirrorTV |
| --- | --- |
| #121 stop refusing correct PINs at random (short SRP salt) | **Ported** in patch 0012 (retry salt/verifier generation). |
| #120 stop long HLS language codes crashing | **Already covered** by pinned UxPlay language rework + patch 0013 bounds. |
| #108 DACP one-shot mDNS fallback | **Ported** in `DacpController`. |
| #123 do not ask for frame rate decoder cannot handle | **Deferred** — needs `AirPlayService` call-site changes and device tests. |
| #122 enforce PIN on every connection | **Deferred** — large protocol/callback change; compatibility risk without device matrix. |
| #126 sync playback state via RTSP FLUSH / RTP activity | **Deferred** — audio state work; 3.0.1 already addresses silent RTP starvation. |
| #104 wake screen on sender connect | **Deferred** — `MainActivity`/`AirPlayService` files excluded. |
| #103 redact AirPlay Video URLs in logs | **Deferred** — `AirPlayService.log()` does not call `LogSanitizer`; file excluded. |
| #102 hold at end of AirPlay video | **Deferred** — `AirPlayService` file excluded. |
| #112 trust Let's Encrypt roots on Android <7.1.1 | **Out of scope** — network security/resource config; minSdk 24 devices affected would need separate TLS work. |
| #107, #113, #124, #98, #96, #95, #94, #88, #86, #80, #78, #77, #76, #75, #74, #70, #69, #68, #67, #66, #64, #63, #62, #60, #58, #57, #56, #55, #47, #46, #45, #43, #40, #37, #34, #33, #31, #28, #25, #22, #21, #20, #19, #18, #17, #16, #15, #13, #11, #10, #6, #5, #4, #3, #2 | Feature/UI/decoder-policy changes; some are already present in the fork (TV UI, stats HUD, photo casting, speaker mode, sanitize build, sharpness, remote controls). The rest are deferred because they are features or need device testing. |

## FDH2/UxPlay issues and newer commits

Relevant protocol/security items from UxPlay open issues and commits after pinned `46215339`:

| Item | Status in MirrorTV |
| --- | --- |
| #550/#545 HLS playback crashes when video ends/seeks/opens settings | **Hardened** — existing patches 0001–0003 plus NULL guards in patch 0013. |
| #539 audio dies after pause/resume of media | **Addressed on the Android engine side** — 3.0.1 silence feed + ordered timeline writes; upstream renderer issue remains desktop-specific. |
| #535 iOS 27 combined GetInfo / mirroring never opens data connection | **Needs device/upstream** — not reproduced on Streamer; no iOS 27 sender available. |
| #514 audio crackling / packet resends in older games | **Improved/unverified** — 3.0.1 audio timeline changes; needs a device with the affected game. |
| #652 HLS fMP4 switch, #642/#641/#640 GStreamer/GLib, #638 desktop reset, #611 desktop audio sink, #608 aspect, #606 MP4 recording, #582 tests, #529 desktop mDNS, #522 ALSA, #480 WSL, #465 vrtp, #462 sync flag, #450/#448 kmssink, #436 screensaver, #358/#331 Raspberry Pi | **Out of scope** — desktop/GStreamer renderer paths not built in the Android app. |
| #601/#596/#578/#594 HLS language/YouTube issues and vulnerability reporting | **Not applicable or coordination only**; YouTube-specific playlist filtering is outside the Android player path. |
| Commits `0555e0e3` (`/scrub` `/rate` parsing), `ab596330` (32-byte nonce check), `746ec0ea` (pairing/memcpy/strstr bounds), `a9195273` (mirror payload/NAL bounds), `f0dd27d1` (HLS NULL guard), `9c7af37f`/`28ed70a9`/PR #121 (SRP salt leading zero), `3c4fb2a0` (missing SRP user) | **Ported or adapted** in patches 0010–0013; `a9195273` was manually adapted to our pinned tree because the upstream hunk context differed. |
| Commits `9f8fa5c4`, `d9e4269a` (enforce pair-verify before SETUP) and `5f22d59d` (reject unexpected session headers) | **Not ported** — behavior changes can break third-party/older senders; requires a device compatibility matrix. |
| `6bcf38ee` and other GStreamer audio renderer fixes | **Out of scope** — desktop renderer. |

## Reference-repo limits for the new Cast and Miracast modules

- `yukarikaname/openchromecast` / weekdayjast `cast` (MIT): Cast V2 media receiver only, not Cast screen mirroring. Stock YouTube and Google Home reject self-signed receiver certificates; VLC/pychromecast work. Uses a local port; system Chromecast owns 8009 on Google TV Streamer, so a fallback port is required.
- `p3perLTU/wireless-display-receiver` (MIT): Miracast sink relies on the TV already advertising Wi-Fi Display/Wi-Fi Direct. Google TV Streamer reports no Wi-Fi Direct feature and `wifi_display_on=0`; it cannot be discovered as a Miracast sink without system support or root. No iPhone support. HDCP is not claimed.
