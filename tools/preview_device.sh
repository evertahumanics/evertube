#!/bin/bash
# Boot the evertube preview emulator, install the debug APK and capture screenshots.
# Everything runs in one shot so the sandbox only has to be widened once.
set -u

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="$ROOT/.android-sdk"
ADB="$SDK/platform-tools/adb"
EMU="$SDK/emulator/emulator"
APK="$ROOT/smarttubetv/build/outputs/apk/stfdroid/debug/evertube_fdroid_32.82_arm64-v8a.apk"
OUT="$ROOT/.preview"
LOG="$OUT/emulator.log"

export ANDROID_AVD_HOME="$ROOT/.home/.android/avd"
export ANDROID_USER_HOME="$ROOT/.home/.android"
export ANDROID_SDK_ROOT="$SDK"

mkdir -p "$OUT"
rm -f "$OUT"/*.png

echo "== launching emulator =="
"$EMU" -avd evertube_tv -no-window -no-audio -no-boot-anim \
       -gpu swiftshader_indirect -no-snapshot -wipe-data >"$LOG" 2>&1 &
EMU_PID=$!
trap 'kill $EMU_PID 2>/dev/null' EXIT

"$ADB" wait-for-device

echo "== waiting for boot =="
for i in $(seq 1 180); do
    booted=$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')
    [ "$booted" = "1" ] && break
    sleep 2
done
echo "boot_completed=$booted"

# Leanback UI: no system window animations in screenshots.
"$ADB" shell settings put global window_animation_scale 0
"$ADB" shell settings put global transition_animation_scale 0
"$ADB" shell settings put global animator_duration_scale 0
sleep 3

echo "== installing =="
"$ADB" install -r -g "$APK" 2>&1 | tail -2

echo "== launching =="
"$ADB" shell monkey -p org.smarttube.fdroid -c android.intent.category.LEANBACK_LAUNCHER 1 2>&1 | tail -2
sleep 12
"$ADB" exec-out screencap -p > "$OUT/01-home.png"

# Nudge focus around the rail so a focused card/row is visible too.
"$ADB" shell input keyevent 22
sleep 1
"$ADB" shell input keyevent 20
sleep 2
"$ADB" exec-out screencap -p > "$OUT/02-home-focus.png"

echo "== captured =="
ls -la "$OUT"/*.png
"$ADB" shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" | head -3