#!/bin/zsh
# Google Play phone screenshots from the emulator, against the live API,
# into docs/screenshots/android/phone/. Play wants 2-8 per form factor, with
# the long side at most twice the short one: the emulator's 20:9 screen is
# switched to 1080x1920 (9:16) while shooting, then restored.
#
# Usage: android/scripts/screenshots.sh
# Needs: a running emulator (or the AVD below, started headless), JAVA_HOME
# for Gradle (Android Studio's JBR is used when unset).
set -euo pipefail

root=${0:A:h:h:h}
out="$root/docs/screenshots/android/phone"
sdk=${ANDROID_HOME:-$HOME/Library/Android/sdk}
adb="$sdk/platform-tools/adb"
avd=${AVD:-Medium_Phone_API_37.0}
pkg=it.corradoignoti.mypb
# Roma, near Termini: plenty of stations within the default 2 km
lat=41.9028 lon=12.4964
export JAVA_HOME=${JAVA_HOME:-"/Applications/Android Studio.app/Contents/jbr/Contents/Home"}

if ! $adb get-state >/dev/null 2>&1; then
  print "Starting emulator $avd…"
  nohup "$sdk/emulator/emulator" -avd "$avd" -no-window -no-audio -no-snapshot-save >/dev/null 2>&1 &
  $adb wait-for-device
fi
until [[ "$($adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; do sleep 2; done

print "Building and installing…"
(cd "$root/android" && ./gradlew -q :app:assembleDebug)
$adb install -r "$root/android/app/build/outputs/apk/debug/app-debug.apk" >/dev/null

restore() {
  $adb shell wm size reset
  $adb shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null
}
trap restore EXIT

# 9:16 screen, light mode, clean status bar (9:41, full signal and battery)
$adb shell wm size 1080x1920
$adb shell cmd uimode night no >/dev/null
$adb shell settings put global sysui_demo_allowed 1
demo() { $adb shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
demo enter
demo clock -e hhmm 0941
demo battery -e level 100 -e plugged false
demo network -e wifi show -e level 4 -e fully true
demo network -e mobile hide
demo notifications -e visible false

# fresh app state: defaults, presentation already seen, location granted
$adb shell pm clear $pkg >/dev/null
$adb shell "run-as $pkg sh -c 'mkdir -p shared_prefs && echo \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?><map><int name=\\\"onboardingSeenVersion\\\" value=\\\"1\\\" /><int name=\\\"whatsNewSeenVersion\\\" value=\\\"99\\\" /></map>\" > shared_prefs/mypb.xml'"
$adb shell pm grant $pkg android.permission.ACCESS_FINE_LOCATION
$adb shell pm grant $pkg android.permission.ACCESS_COARSE_LOCATION

# centre "x y" of the first view whose text (or description) is exactly $1
find_text() {
  $adb shell uiautomator dump /sdcard/mypb-ui.xml >/dev/null 2>&1 || return 1
  $adb shell cat /sdcard/mypb-ui.xml | python3 -c '
import re, sys
xml, want = sys.stdin.read(), sys.argv[1]
for node in re.findall(r"<node [^>]*>", xml):
    attrs = dict(re.findall(r"(\w[\w-]*)=\"([^\"]*)\"", node))
    if want in (attrs.get("text"), attrs.get("content-desc")):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", attrs["bounds"]))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
' "$1"
}

# waits for a text to appear (feeding the emulator GPS meanwhile), prints its centre
wait_text() {
  local at
  for _ in {1..30}; do
    $adb emu geo fix $lon $lat >/dev/null
    at=$(find_text "$1") && [[ -n "$at" ]] && { print -- "$at"; return 0; }
    sleep 1
  done
  print -u2 "Timed out waiting for \"$1\""; return 1
}

tap_text() { $adb shell input tap $(wait_text "$1") }

# scrolls down (one swipe at a time) until a text is on screen
scroll_to() {
  local at
  for _ in {1..10}; do
    at=$(find_text "$1") && [[ -n "$at" ]] && return 0
    $adb shell input swipe 200 1500 200 900 600
    sleep 1
  done
  print -u2 "Not found scrolling: \"$1\""; return 1
}

shot() {
  sleep ${2:-2}
  $adb exec-out screencap -p > "$out/$1.png"
  print "$out/$1.png"
}

mkdir -p "$out"
rm -f "$out"/*.png(N)

$adb shell am start -n $pkg/.MainActivity >/dev/null
wait_text "Il più economico in zona" >/dev/null
shot 01-mappa 4

tap_text "Il più economico in zona"
wait_text "Dettagli e prezzi" >/dev/null
shot 02-selezionato

tap_text "Chiudi" 2>/dev/null || $adb shell input keyevent KEYCODE_BACK
tap_text "Elenco"
wait_text "Il più economico in zona" >/dev/null
shot 03-elenco

tap_text "Il più economico in zona"
wait_text "Prezzi" >/dev/null
shot 04-dettaglio 4

# price history of the same station, last month
scroll_to "Mese"
tap_text "Mese"
sleep 3
$adb shell input swipe 200 1500 200 700 800 # period chips at the top, chart below
shot 05-andamento

$adb shell input keyevent KEYCODE_BACK
tap_text "Mappa"
tap_text "Filtri"
wait_text "Ripristina predefiniti" >/dev/null
shot 06-filtri

$adb shell input keyevent KEYCODE_BACK
tap_text "Cerca un indirizzo"
sleep 1
$adb shell input text "piazza%sdel%sduomo%smilano"
wait_text "Duomo di Milano" >/dev/null
$adb shell input keyevent KEYCODE_BACK # keyboard down
shot 07-ricerca

# the presentation, as on first launch
$adb shell am force-stop $pkg
$adb shell "run-as $pkg rm -f shared_prefs/mypb.xml"
$adb shell am start -n $pkg/.MainActivity >/dev/null
wait_text "Benvenuto in MyPB" >/dev/null
shot 08-benvenuto

print "Done."
