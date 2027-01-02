<div align="center">

# PurePlay

**Your videos. Your music.**

A native Android video & music client (`com.pureplay.app`) built with Kotlin, Jetpack Compose, and Media3 — paired with a Next.js download & signed-update web portal.

[![Live Website](https://img.shields.io/badge/Live%20Site-GitHub%20Pages-12efac?style=for-the-badge&logo=githubpages&logoColor=white)](https://md-aminul-islam-asif.github.io/pureplay/)
[![Download APK](https://img.shields.io/badge/Download%20APK-v1.5.0%20Universal-0ea5e9?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/download/v1.5.0/PurePlay-v1.5.0-universal.apk)
[![GitHub Release](https://img.shields.io/github/v/release/Md-Aminul-Islam-Asif/pureplay?style=for-the-badge&color=12efac)](https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/latest)
[![Build & Verify](https://img.shields.io/github/actions/workflow/status/Md-Aminul-Islam-Asif/pureplay/release.yml?branch=main&style=for-the-badge&label=CI)](https://github.com/Md-Aminul-Islam-Asif/pureplay/actions/workflows/release.yml)

[Live Website](https://md-aminul-islam-asif.github.io/pureplay/) · [Vercel Mirror](https://pureplay-navy.vercel.app) · [GitHub Releases](https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/tag/v1.5.0) · [Download Universal APK](https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/download/v1.5.0/PurePlay-v1.5.0-universal.apk) · [Download ARM64 APK](https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/download/v1.5.0/PurePlay-v1.5.0-arm64-v8a.apk) · [Update Feed (`version.json`)](https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/latest/download/version.json) · [Release Setup](SETUP.md)

<br />

<img src="docs/screenshots/hero-video.png" alt="PurePlay Hero — Video & Music Android App Preview" width="100%" />

</div>

---

## App Overview

**PurePlay** combines YouTube browsing, Shorts, and your personal on-device music & video library into a single private Android app — with **no ads or analytics SDK added by PurePlay**.

- **One-Tap Mode Switching** — Tap the PurePlay wordmark to move seamlessly between **Video**, **Music**, and **Shorts**.
- **Personal Media & Offline Playback** — Powered by AndroidX Media3 (ExoPlayer) with support for progressive, DASH, and HLS streams, background audio, lock-screen controls, queue management, picture-in-picture, artwork-driven dynamic colors, and synced `.lrc` lyrics.
- **Guest-First, Optional Google Sync** — Browse public feeds and open pasted YouTube/Shorts/Music links immediately without signing in, or connect an optional read-only Google grant (`youtube.readonly`) for subscriptions, likes, and playlists.
- **Verified In-App Updates** — Checks a signed HTTPS `/version.json` manifest and verifies package ID, newer version code, SHA-256 checksum, and APK signing certificate before handing updates to Android.
- **High-Refresh Display Support** — Requests the fastest display mode at the current resolution on resume (subject to Android refresh scheduling).
- **Companion Next.js Site** — Interactive device previews, scannable QR code downloads, release changelog archive, SHA-256 verification, and a live `/version.json` endpoint deployed on Vercel.

---

## Screenshots

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/preview-music.png" alt="PurePlay Music Mode Preview" width="100%" />
      <br />
      <sub><strong>Music Mode</strong> — Local audio library, artwork colors, queue, and synced LRC lyrics</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/preview-shorts.png" alt="PurePlay Shorts Mode Preview" width="100%" />
      <br />
      <sub><strong>Shorts Mode</strong> — Vertical short-form feed alongside Video & Music modes</sub>
    </td>
  </tr>
  <tr>
    <td align="center" colspan="2">
      <img src="docs/screenshots/install-releases.png" alt="PurePlay Install Guide and Release Archive" width="100%" />
      <br />
      <sub><strong>Live Download Portal</strong> — 3-step install guide, Universal & ARM64 APKs, and one-click SHA-256 verification</sub>
    </td>
  </tr>
</table>

---

## Download

| Target | Version | Size | Primary (GitHub Releases) | Mirror (Vercel) | SHA-256 |
| --- | --- | --- | --- | --- | --- |
| **Universal APK** *(Android 8.0+)* | `v1.5.0` | `13.4 MB` | [Download Universal APK](https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/download/v1.5.0/PurePlay-v1.5.0-universal.apk) | [Vercel Mirror](https://pureplay-navy.vercel.app/dist/PurePlay-v1.5.0-universal.apk) | `657a0985868dd01eed3418a8468629d292fc623feb961f879f9e92bcd1cb9c3d` |
| **ARM64-v8a APK** *(64-bit ARM)* | `v1.5.0` | `13.3 MB` | [Download ARM64 APK](https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/download/v1.5.0/PurePlay-v1.5.0-arm64-v8a.apk) | [Vercel Mirror](https://pureplay-navy.vercel.app/dist/PurePlay-v1.5.0-arm64-v8a.apk) | `4428b67c5b37c088d8831d9a27a90a79c21190444724f8b9e637d813524a3789` |
| **Update Manifest** | `v1.5.0` | JSON | [GitHub `version.json`](https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/latest/download/version.json) | [Vercel `/version.json`](https://pureplay-navy.vercel.app/version.json) | Verified in-app |
| **Live Web Portal** | `v1.5.0` | — | [md-aminul-islam-asif.github.io/pureplay](https://md-aminul-islam-asif.github.io/pureplay/) | [pureplay-navy.vercel.app](https://pureplay-navy.vercel.app) | — |

### Quick Install on Android

1. Download the **Universal APK** (or **ARM64 APK** for 64-bit devices) directly from [GitHub Releases](https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/tag/v1.5.0), or scan the QR code at [md-aminul-islam-asif.github.io/pureplay](https://md-aminul-islam-asif.github.io/pureplay/).
2. Open the APK file and enable **"Allow from this source"** for your browser or file manager if Android prompts. You can disable this permission afterward.
3. Launch as a guest or configure Google sign-in, tap the **PurePlay** wordmark to switch modes, and choose **You → Add media** or **Library → Add media** to import local audio/video files and timestamped `.lrc` lyrics.
4. For future in-app updates, open **Settings** and enter `https://github.com/Md-Aminul-Islam-Asif/pureplay/releases/latest/download/version.json` (or `https://pureplay-navy.vercel.app/version.json`), then tap **Save & check for updates**.

---

## Playback & Account Boundaries

| Capability | YouTube | Personal Media |
| --- | --- | --- |
| **Video** | Media3 for supported public streams, including separate video and audio tracks. The embedded player handles other videos. | Media3 progressive, DASH, and HLS playback (subject to source, bandwidth, codec, and device) |
| **Background & Offline** | Native playback supports background audio, lock-screen controls and a mini player. Embedded playback pauses in the background. | Lock screen, notification, queue, and picture-in-picture for supported personal videos; progressive HTTPS files can be downloaded |
| **Quality** | Based on available formats and player support | Video height limit up to 2160p, Opus preference, max 60 fps; supply labeled direct file URLs per line for offline qualities |
| **Discovery** | Native Home, Shorts, public search, playlist links, Music listings, and optional YouTube Data API v3 | On-device files, albums, artists, and saved copies |
| **Account** | Optional [Google authorization](https://developer.android.com/identity/authorization) with `youtube.readonly` for subscriptions, liked videos and playlists | Signing out clears history and YouTube bookmarks. Device reactions and channel follows remain local. |
| **Watch** | Tap the title for details and chapters, the channel for uploads, or the comment preview for more public comments. | Like, Dislike and Subscribe only update this installation. Find local likes in You → Liked and followed channels in Subscriptions. Comment on YouTube opens the video in ReVanced or YouTube for posting. |
| **Music** | Public YouTube Music shelves, search, and automatic queue playback for supported streams | Imported audio metadata, artwork colors, shuffle, repeat, synced `.lrc` lyrics, and related artist/album tracks |

Guest searches send your query to YouTube and read video listings from its public search page. Results can change with the site layout. Scrolling near the end of a feed automatically loads the next available page. Recommendations use local history and saved videos. Music mode includes public YouTube Music listings, charts, releases, artist pages, albums and playlists. Saved Music items stay on this device. Failed native playback retries up to twice before offering manual recovery. With **Block ads in PurePlay** enabled, the app uses [NewPipe Extractor v0.27.0](https://github.com/TeamNewPipe/NewPipeExtractor/tree/v0.27.0) (GPL-3.0-or-later) and public watch-page metadata to find available direct streams, filters known ad requests in the embedded fallback and activates available Skip buttons. YouTube video ads may still appear. For Premium, enable **Settings → YouTube playback → Open in YouTube app** and sign in there. See the [YouTube player and API developer policies](https://developers.google.com/youtube/terms/developer-policies). Google Play services retains the account grant; PurePlay keeps only the short-lived bearer token in memory and sends it exclusively to the Google API.

---

## Architecture & Project Layout

| Path | Responsibility |
| --- | --- |
| [`app`](app) | Jetpack Compose UI, navigation, preferences, local media library, SAF file grants, download coordination, themes, and splash |
| [`core/engine`](core/engine) | Catalog contracts, public feeds, YouTube Data API v3 client, chapter parsing, optional SponsorBlock & Return YouTube Dislike |
| [`core/auth`](core/auth) | Google Play services authorization and consent result handling |
| [`core/player`](core/player) | Media3 ExoPlayer, `MediaSessionService`, gesture controls, visible YouTube embed, and `.lrc` lyrics parser |
| [`core/updater`](core/updater) | HTTPS update manifest fetching, APK download, SHA-256 & signing certificate verification, and installer handoff |
| [`web`](web) | Next.js 16 App Router, Tailwind CSS v4, interactive phone mockups, QR code modal, release archive, and `/version.json` API |
| [`scripts`](scripts) | Semantic version-code mapping, local Windows PKCS12 signing helper, APK packaging, checksums, and site verification |

---

## Build & Test Locally

**Prerequisites:** JDK 21, Android SDK 36, Build Tools 35.0.0, Node.js 24, and PowerShell 7 on Windows (or Bash on Linux/macOS). Set `ANDROID_HOME` or create an ignored `local.properties` with `sdk.dir` using forward slashes.

```powershell
# Android debug tests & build
.\gradlew.bat testDebugUnitTest :app:assembleDebug

# Local signed release build (creates & reuses .signing/family.p12)
pwsh -NoProfile -File .\scripts\release.ps1 -Tag v1.5.0

# Companion Next.js site
Set-Location web
npm.cmd ci
npm.cmd test
npm.cmd run build
npm.cmd run start -- -H 127.0.0.1 -p 3310
```

On Linux/macOS, use `bash gradlew` for Gradle and `npm` for web commands. Supply `SIGNING_FILE`, `SIGNING_PASSWORD`, `SIGNING_ALIAS`, matching `PUREPLAY_VERSION` and `PUREPLAY_CODE`, verify APKs with Android SDK `apksigner`, and package with `GITHUB_REF_NAME=v1.5.0 node scripts/package.mjs`.

See [SETUP.md](SETUP.md) for signing key backup, Google Cloud OAuth / Data API setup, automated GitHub Actions releases, and the physical device verification checklist.

---

## Privacy & Network Use

- **No PurePlay backend or analytics SDK.** Google, YouTube, thumbnail hosts, and your configured update host receive ordinary HTTP requests required for browsing, playback, and update checks.
- **SponsorBlock & Return YouTube Dislike are off by default.** When enabled, they receive only the active video ID without Google authorization.
- **Private on-device storage.** Preferences, imported file grants, local history, and bookmarks live in app-private storage with Android cloud backup disabled. Use *Pause local history* or *Clear history* anytime.
- **Generated binaries and signing material are excluded from source control.**

Original preview artwork and generation prompt are documented in [artwork.md](artwork.md). See [RELEASE.md](RELEASE.md) for current release notes.
