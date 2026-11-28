# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

kuTube (app label "evertube") — a fork of [SmartTube](https://github.com/yuliskov/SmartTube), an open-source media client for Android TVs and TV boxes (not phones/tablets). Remotes: `origin` = the fork (evertahumanics/evertube), `upstream` = yuliskov/SmartTube whose default branch is `master`. This fork's work happens on `kutube/*` branches; the current line of work is the "Liquid Glass" UI redesign.

Commits follow Conventional Commits (`feat(ui): …`, `fix(playback): …`, `perf(ui): …`).

## Build

Requirements: JDK 17 (CI uses Temurin 17) and initialized submodules — `SharedModules/` and `MediaServiceCore/` are git submodules, so run `git submodule update --init` after a fresh clone or an upstream merge. `local.properties` points `sdk.dir` at the vendored `.android-sdk/` inside the repo, so no global Android SDK setup is needed.

```bash
./gradlew assembleStfdroidDebug     # build debug APK
./gradlew installStfdroidDebug      # build + install on a connected adb device
./gradlew assembleStbetaRelease     # release build (what CI builds)
./gradlew lintStbetaRelease         # lint (CI gate)
./gradlew :common:testDebugUnitTest --tests "com.liskovsoft.smartyoutubetv2.common.misc.ScreensaverManagerTest"  # single test
```

Task names follow `<assemble|install|lint><Stbeta|Ststable|Stfdroid><Debug|Release>`.

- Flavors: `stbeta` (`org.smarttube.beta`), `ststable` (`org.smarttube.stable`), `stfdroid` (`com.everta.evertube`, minSdk 21). Flavor source sets are resources only (`smarttubetv/src/st*/res`).
- APK output: `smarttubetv/build/outputs/apk/<flavor>/<buildType>/evertube_<flavor>_<version>_<arch>.apk`.
- Signing: `smarttubetv/build.gradle` reads an optional `keystore.properties` at the repo root and applies it to both debug and release. The local-only init script `.keystore/signing.init.gradle` redirects debug signing to `.keystore/debug.keystore` (the sandbox can't write `~/.android/debug.keystore`); apply it with `./gradlew -I .keystore/signing.init.gradle …`.

## Architecture

MVP with a hard split between UI and logic:

- **`smarttubetv`** — the TV app module (`com.liskovsoft.smartyoutubetv2.tv`). Leanback UI only: `tv/ui/{browse,playback,search,channel,signin,dialogs,…}` (activities/fragments implementing the view interfaces), `tv/presenter` + `tv/adapter` (leanback row/card presenters), `tv/launchers`.
- **`common`** — all app logic, UI-independent. `common/app/views/` holds the view interfaces (`BrowseView`, `PlaybackView`, …); `common/app/presenters/` the state-driving presenters (`BrowsePresenter`, `PlaybackPresenter`, …); `common/app/models/playback/controllers/` the per-feature playback controllers; `common/prefs/` the settings layer (`AppPrefs` plus per-domain holders like `PlayerData`, `MainUIData`); `common/exoplayer/` the player services.
- **`MediaServiceCore`** (submodule) — `mediaserviceinterfaces`: the source-agnostic API (`ServiceManager.getMediaService()`, `ContentService`, `SignInService`, `LiveChatService`, …). Implementations live in `SharedModules` (incl. `youtubeapi`).
- **`SharedModules`** (submodule) — shared libs (`sharedutils`, `appupdatechecker2`, `j2v8`, `commons-io-2.8.0`) and `constants.gradle`, which defines **all** dependency/SDK versions as `project.ext` and is included from the root `build.gradle`.
- **`exoplayer-amzn-2.10.6/`** — in-tree fork of Amazon's ExoPlayer 2.10.6 (builds as the `exoplayer-*` modules).
- **Modded androidx libs** — `leanback-1.0.0` and `fragment-1.1.0` locally replace `androidx.leanback:leanback` and `androidx.fragment:fragment`, which are excluded globally in the root `build.gradle`. Focus/shadow/card behavior tweaks live there.
- Small UI modules: `chatkit` (live chat), `leanbackassistant` (voice search), `doubletapplayerview`, `slidableactivity`, `filepicker-lib`.

Data flow: leanback screens in `smarttubetv` implement the `common` view interfaces; presenters in `common` drive them and pull content through the `MediaServiceCore` interfaces; playback runs on the ExoPlayer fork via `common/exoplayer` and the playback controllers.

## Liquid Glass design system

The Premium 3D Reflective Liquid Glass look (cards, tiles, chips, guided actions) has its own skill: **`.claude/skills/evertube-glass-ui/SKILL.md`** — read it before styling or tuning any glass surface. Rules in short: rest is clean, hover carries the shared border-less sheet (`glass_card_hover.xml`); thumbnails wear a rest film (`glass_thumbnail_film.xml`); never borders, elevation shadows, or runtime blur — static layer-list drawables only (the TV GPU measured 150ms/frame on animated backdrops).

## Version pinning — do not bump casually

- Every version lives in `SharedModules/constants.gradle`; the root `build.gradle` additionally force-pins okhttp 3.12.x, kotlin-stdlib, cronet, etc. for Android 4/5 compatibility.
- `minSdkVersion = 17` (21 for stfdroid), `targetSdkVersion = 27`, `compileSdkVersion = 34`. The old targetSdk is deliberate — comments in `constants.gradle` enumerate the bugs higher values reintroduce (orientation crash on Android 8, PlayProtect warnings, scroll-speed regressions). Don't raise them without reading that history.
- `gradle.properties` sets `-Xmx3000m`; AGP 7.4.2 / Gradle 7.5 / Kotlin 1.8.10.

## Device testing & UI verification

Local helper scripts in `tools/` (tracked):

- `tools/preview_device.sh` — boots the headless emulator AVD `evertube_tv` (SDK and AVD home live in-repo under `.android-sdk/` and `.home/.android/`), installs the stfdroid debug APK, saves screenshots to `.preview/`.
- `tools/install_over_tailnet.sh [addr:port]` — installs the debug APK over adb/Tailscale to a real TV (package `com.everta.evertube`) and captures a screenshot.
- Objective UI checks (Pillow + numpy): `check_glass.py <dump.xml> <screenshot.png>` verifies the Liquid Glass layers are actually visible on screen; `check_motion.py <before.png> <after.png>` verifies the ambient backdrop is animating; `check_motion_sequence.py` for multi-frame checks; `parse_ui.py <dump.xml>` reports layout geometry from a uiautomator dump. Use these after UI changes — visual claims should be backed by their output.
- `tools/gen_brand_assets.py` — regenerates the evertube brand/launcher assets into `smarttubetv/src/main/res/mipmap-nodpi`.

## Local state — gitignored, never commit

`.android-sdk/`, `.gradle-home/`, `.home/`, `.keystore/`, `.preview/`, `dist/`.
