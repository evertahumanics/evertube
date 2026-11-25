#!/bin/bash
# Install the evertube debug APK on the TV over Tailscale, launch it, and capture
# a screenshot. Safe to re-run: it waits for the device instead of failing fast.
#
#   ./tools/install_over_tailnet.sh                # default TV address
#   ./tools/install_over_tailnet.sh 100.x.y.z:5555 # explicit target
set -u

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ADB="$ROOT/.android-sdk/platform-tools/adb"
APK="$ROOT/smarttubetv/build/outputs/apk/stfdroid/debug/evertube_fdroid_32.82_armeabi-v7a.apk"
PKG="app.smarttube.fdroid"
TARGET="${1:-100.85.233.98:5555}"
OUT="$ROOT/.preview"
mkdir -p "$OUT"

echo "== target $TARGET =="
ping -c 2 -W 2000 "${TARGET%%:*}" >/dev/null 2>&1 && echo "host reachable" \
    || { echo "host NOT reachable -- wake the TV and make sure Tailscale is running"; exit 1; }

$ADB disconnect "$TARGET" >/dev/null 2>&1

for attempt in 1 2 3 4 5; do
    $ADB connect "$TARGET" >/dev/null 2>&1
    for _ in $(seq 1 15); do
        state=$($ADB devices | grep "$TARGET" | awk '{print $2}')
        [ "$state" = "device" ] && break
        sleep 2
    done
    if [ "$state" = "device" ]; then
        echo "connected (attempt $attempt)"
        break
    fi
    echo "attempt $attempt: state=${state:-none}; retrying"
    $ADB disconnect "$TARGET" >/dev/null 2>&1
    sleep 3
done

[ "$state" = "device" ] || { echo "could not attach to $TARGET"; exit 1; }

echo "== device =="
$ADB -s "$TARGET" shell "getprop ro.product.model; getprop ro.build.version.release; getprop ro.product.cpu.abi" | tr -d '\r'

echo "== installing =="
$ADB -s "$TARGET" install -r -g "$APK" | tail -2

echo "== launching =="
$ADB -s "$TARGET" shell am force-stop "$PKG"
$ADB -s "$TARGET" shell monkey -p "$PKG" -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1
sleep 15

$ADB -s "$TARGET" exec-out screencap -p > "$OUT/tailnet-home.png"
echo "screenshot: $OUT/tailnet-home.png"
$ADB -s "$TARGET" shell dumpsys window | grep mCurrentFocus | head -1