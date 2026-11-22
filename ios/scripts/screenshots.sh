#!/bin/zsh
# Captures App Store screenshots on a 6.9" iPhone simulator (1320x2868).
# Usage: scripts/screenshots.sh [output dir]   (default: ../docs/screenshots)
# Uses the live API, so prices are the real ones at capture time.
set -euo pipefail
cd "${0:A:h}/.."
OUT="${1:-${PWD:h}/docs/screenshots}"
OUT="${OUT:A}"
NAME="MyPB Screenshots 6.9"
TYPE="com.apple.CoreSimulator.SimDeviceType.iPhone-17-Pro-Max"
# Roma, Piazza Venezia
LAT=41.8961 LON=12.4823

UDID=$(xcrun simctl list devices available | grep "$NAME (" | head -1 | grep -oE '[0-9A-F-]{36}' || true)
[[ -n "$UDID" ]] || UDID=$(xcrun simctl create "$NAME" "$TYPE")
xcrun simctl boot "$UDID" 2>/dev/null || true
xcrun simctl bootstatus "$UDID" -b >/dev/null
xcrun simctl status_bar "$UDID" override --time 9:41 --dataNetwork wifi --wifiMode active \
  --wifiBars 3 --cellularMode active --cellularBars 4 --batteryState charged --batteryLevel 100
xcrun simctl location "$UDID" set "$LAT,$LON"
xcrun simctl uninstall "$UDID" it.corradoignoti.mypb 2>/dev/null || true

xcodegen >/dev/null
mkdir -p "$OUT"
TEST_RUNNER_SCREENSHOT_DIR="$OUT" xcodebuild -scheme MyPBScreenshots \
  -destination "id=$UDID" -quiet test
echo "Screenshots in $OUT"
