<p align="center">
  <img src="tools/brand/evertube_icon_source.png" width="120" alt="evertube">
</p>

<h1 align="center">evertube</h1>

<p align="center">
  A free, open-source media client for <b>Android TVs and TV boxes</b> —<br>
  a fork of <a href="https://github.com/yuliskov/SmartTube">SmartTube</a>, redesigned with a premium <b>Liquid Glass</b> interface.
</p>

---

## Highlights

- **Liquid Glass redesign** — frosted video cards, glass buttons and orbs, section titles as glass chips, and an ambient aurora backdrop across every screen
- **Self-updating** — the app checks this repo's releases and offers a one-click update right on the TV (no PC needed)
- **Glass loading screen** — while a stream opens, the video's own thumbnail is shown with a soft frosted blur and a liquid-glass spinner
- **Everything from SmartTube** — SponsorBlock, adjustable playback speed, 8K / 60fps / HDR support, live chat, no Google services required

## Installation

Requires an Android TV or TV box running **Android 5.0+** (phones and tablets are not supported).

1. Download the APK for your device from [**Releases**](https://github.com/evertahumanics/evertube/releases):
   - `arm64-v8a` — most modern TV boxes and sticks
   - `armeabi-v7a` — older 32-bit devices
   - `universal` — unsure? use this one
2. Sideload it ([Downloader by AFTVnews](https://www.aftvnews.com/downloader/), *Send Files to TV*, or `adb install`)
3. Open evertube — done. The app offers future updates by itself; you only confirm the install.

> **Note:** the package id is `com.everta.evertube`. It installs alongside — and should replace your usage of — any original SmartTube installation.

## Build

Requirements: JDK 17 and git submodules.

```bash
git clone --recurse-submodules https://github.com/evertahumanics/evertube.git
cd evertube
./gradlew assembleStfdroidDebug
```

- Output: `smarttubetv/build/outputs/apk/stfdroid/debug/`
- Flavors: `stfdroid` = evertube (`com.everta.evertube`) · `stbeta` / `ststable` = upstream-compatible builds
- A vendored Android SDK path and signing helpers are described in [CLAUDE.md](CLAUDE.md)

## Updating releases

The updater reads its manifest from GitHub Pages (this repo's `/docs` folder, published automatically on every push to `master`):

```
https://evertahumanics.github.io/evertube/evertube_fdroid.json
```

To ship a new version:

1. Bump `versionCode` / `versionName` in `smarttubetv/build.gradle`
2. Build the release APKs (`./gradlew assembleStfdroidRelease`)
3. Attach them to the release tagged `latest` (edit it — don't delete it)
4. Update `docs/evertube_fdroid.json` with the new version block, commit, push

Every installed app picks it up the next time it opens — the popup appears by itself.

```json
{
  "32.83": {
    "versionCode": 2473,
    "downloadUrlList_arm64-v8a":   ["<apk url>"],
    "downloadUrlList_armeabi-v7a": ["<apk url>"],
    "downloadUrlList":             ["<universal apk url>"]
  }
}
```

`versionCode` must be higher than the installed one (`2472` = v32.82).

## Credits & license

Based on [SmartTube](https://github.com/yuliskov/SmartTube) by yuliskov and its community — thank you. The upstream README (installation FAQ, troubleshooting, codec guide) lives in [README_UPSTREAM.md](README_UPSTREAM.md).

Licensed under the [MIT License](LICENSE).
