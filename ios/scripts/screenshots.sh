#!/bin/zsh
# Captures App Store screenshots on an iPhone simulator.
# Usage: scripts/screenshots.sh [size]   size: 6.3 (default), 6.9 or watch
#   6.3   -> iPhone 17         1206x2622  (App Store Connect "medium display", required)
#   6.9   -> iPhone 17 Pro Max 1320x2868
#   watch -> Apple Watch Series 12 46mm (required when the Watch app ships)
# Output: ../docs/screenshots/<size>/
# Uses the live API, so prices are the real ones at capture time.
set -euo pipefail
cd "${0:A:h}/.."
SIZE="${1:-6.3}"
case "$SIZE" in
  6.3) TYPE="com.apple.CoreSimulator.SimDeviceType.iPhone-17" ;;
  6.9) TYPE="com.apple.CoreSimulator.SimDeviceType.iPhone-17-Pro-Max" ;;
  watch) TYPE="com.apple.CoreSimulator.SimDeviceType.Apple-Watch-Series-12-46mm" ;;
  *) echo "Unknown size $SIZE (use 6.3, 6.9 or watch)" >&2; exit 1 ;;
esac
SCHEME=MyPBScreenshots BUNDLE=it.corradoignoti.mypb
[[ "$SIZE" == watch ]] && SCHEME=MyPBWatchScreenshots BUNDLE=it.corradoignoti.mypb.watchkitapp
OUT="${PWD:h}/docs/screenshots/$SIZE"
NAME="MyPB Screenshots $SIZE"
# Roma, Piazza Venezia
LAT=41.8961 LON=12.4823

UDID=$(xcrun simctl list devices available | grep "$NAME (" | head -1 | grep -oE '[0-9A-F-]{36}' || true)
[[ -n "$UDID" ]] || UDID=$(xcrun simctl create "$NAME" "$TYPE")
xcrun simctl boot "$UDID" 2>/dev/null || true
xcrun simctl bootstatus "$UDID" -b >/dev/null
[[ "$SIZE" == watch ]] && xcrun simctl status_bar "$UDID" override --time 9:41 || true
[[ "$SIZE" == watch ]] || xcrun simctl status_bar "$UDID" override --time 9:41 --dataNetwork wifi --wifiMode active \
  --wifiBars 3 --cellularMode active --cellularBars 4 --batteryState charged --batteryLevel 100
xcrun simctl location "$UDID" set "$LAT,$LON"
xcrun simctl uninstall "$UDID" "$BUNDLE" 2>/dev/null || true

xcodegen >/dev/null
mkdir -p "$OUT"
TEST_RUNNER_SCREENSHOT_DIR="$OUT" xcodebuild -scheme "$SCHEME" \
  -destination "id=$UDID" -quiet test
echo "Screenshots in $OUT"
