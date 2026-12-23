#!/bin/bash
# Sets a one-minute limit on a real app, uses it up, and tries to get around it.
#
#   tools/check-limits.sh emulator-5556
#
# Same needs and warnings as check-lock.sh: it reinstalls OG Launcher. Takes about three minutes.
set -u
serial=${1:?usage: check-limits.sh <emulator serial>}
[[ $serial == emulator-* ]] || { echo "refusing: $serial is not an emulator"; exit 2; }
cd "$(dirname "$0")/.."
app=app.oglauncher.home
failed=0
source tools/common.sh
notices() { sh_ dumpsys notification --noredact | grep -c "android.title=.*($1)"; }

echo "== $serial, Android $(sh_ getprop ro.build.version.release)"
fresh_install; find_apps

echo "-- deleting the history"
sh_ am start -n $app/.settings.SettingsActivity > /dev/null; sleep 3
for _ in 1 2 3 4 5 6 7 8; do sh_ input swipe 500 1900 500 500 200; done; sleep 1
tap "delete my history"; tap "tap again to delete"; sleep 2
expect "it says it is done" "$(screen)" "Your history was deleted"
a exec-out screencap -p > "${TMPDIR:-/tmp}/og-history.png"
sh_ input keyevent HOME; sleep 1

echo "-- one minute for $first"
sh_ am start -n $app/.focus.FocusActivity --es limit_for "$first" > /dev/null; sleep 3
at=$(screen | center "Less time"); for _ in 1 2 3 4 5 6 7 8 9; do sh_ input tap $at; sleep 0.4; done
expect "the limit can be one minute" "$(screen)" 'text="1m"'
tap "block it"; tap "save"; sleep 2
sh_ input keyevent HOME; sleep 2; sh_ logcat -c

open "$first"; began=$SECONDS; warned=""; reached=""
while ((SECONDS - began < 85)); do
  [[ -z $warned ]] && sh_ dumpsys notification --noredact | grep -q "android.title=.*almost\|android.title=.*nearly\|android.title=.*close" && warned=$((SECONDS - began))
  [[ $(top) == *BlockActivity* ]] && { reached=$((SECONDS - began)); break; }
  sleep 0.5
done
if [[ -n $warned ]] && ((warned >= 38 && warned <= 58)); then ok "warned at 80% (after ${warned}s)"; else bad "warned at 80% (after ${warned:-never})"; fi
if [[ -n $reached ]] && ((reached >= 50 && reached <= 70)); then ok "blocked at one minute (after ${reached}s)"; else bad "blocked at one minute (after ${reached:-never})"; fi

echo "-- trying again"
sh_ input keyevent HOME; sleep 2
for _ in 1 2 3; do stopped "$first" "$first is stopped"; done
if [[ $second != "$first" ]]; then open "$second"; sleep 5; now=$(top); if [[ $now == *oglauncher* ]]; then bad "$second is free"; else ok "$second is free"; fi; sh_ input keyevent HOME; sleep 2; fi
sh_ kill -9 "$(sh_ pidof $app)"; sleep 6; sh_ input keyevent HOME; sleep 3
stopped "$first" "still stopped after the app was killed"

echo "-- ten more minutes"
open "$first"; wait_top BlockActivity 8; sleep 1; tap "10 more minutes .2 left today."; sleep 5; now=$(top)
if [[ $now == *"$first"* ]]; then ok "$first opens again"; else bad "$first opens again (got $now)"; fi
sleep 6; now=$(top); if [[ $now == *"$first"* ]]; then ok "and stays open"; else bad "and stays open (got $now)"; fi

echo "-- removing the limit"
sh_ am start -n $app/.focus.FocusActivity -f 0x10008000 --es limit_for "$first" > /dev/null; sleep 3
tap "remove limit"; sleep 3; sh_ input keyevent HOME; sleep 2
if [[ $(sh_ dumpsys activity services $app) == *GuardService* ]]; then bad "the guard has stopped"; else ok "the guard has stopped"; fi
finish
