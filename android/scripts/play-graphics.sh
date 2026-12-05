#!/bin/zsh
# Google Play store graphics, rendered from SVG with headless Chrome:
#   docs/play/Icon512.png        512x512 app icon (from docs/AppIcon.svg)
#   docs/play/FeatureGraphic.png 1024x500 feature graphic (docs/play/FeatureGraphic.svg)
# Usage: android/scripts/play-graphics.sh
set -euo pipefail

root=${0:A:h:h:h}
chrome="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

render() { # svg width height png
  print -r -- "<!doctype html><meta charset=utf-8><style>html,body{margin:0;overflow:hidden}img{display:block}</style><img src=\"file://$1\" width=$2 height=$3>" > "$work/page.html"
  "$chrome" --headless=new --disable-gpu --hide-scrollbars --user-data-dir="$work/profile" \
    --allow-file-access-from-files --force-device-scale-factor=1 --window-size="$2,$3" \
    --screenshot="$4" "file://$work/page.html" >/dev/null 2>&1
  print "$4: $(sips -g pixelWidth -g pixelHeight "$4" | awk '/pixel/ {printf "%s ", $2}')"
}

mkdir -p "$root/docs/play"
render "$root/docs/AppIcon.svg" 512 512 "$root/docs/play/Icon512.png"
render "$root/docs/play/FeatureGraphic.svg" 1024 500 "$root/docs/play/FeatureGraphic.png"
