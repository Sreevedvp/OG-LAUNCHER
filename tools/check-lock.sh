#!/bin/bash
# Uses lock mode on a real emulator the way a person would, and tries to get around it.
#
#   tools/check-lock.sh emulator-5556
#
# Build first: ./gradlew :app:assembleDebug
# Needs an emulator without the Play Store, because it changes the clock and kills the app as root.
# It reinstalls OG Launcher and changes settings, so never run it on a phone or emulator you care about.
set -u
serial=${1:?usage: check-lock.sh <emulator serial>}
[[ $serial == emulator-* ]] || { echo "refusing: $serial is not an emulator"; exit 2; }
cd "$(dirname "$0")/.."
app=app.oglauncher.home
failed=0

a() { adb -s "$serial" "$@" < /dev/null; }
sh_() { a shell "$@" 2>/dev/null | tr -d '\r'; }
top() { sh_ dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity|ResumedActivity:' | grep -oE '[a-zA-Z0-9_.]+/[a-zA-Z0-9_.$]+' | head -1; }
ok() { printf '  ok    %s\n' "$1"; }
bad() { printf '  FAIL  %s\n' "$1"; failed=$((failed + 1)); a exec-out screencap -p > "${TMPDIR:-/tmp}/og-lock-$serial-$failed.png"; }
expect() { if [[ $2 == *"$3"* ]]; then ok "$1"; else bad "$1 (wanted $3, got ${2:-nothing})"; fi; }
screen() { sh_ uiautomator dump /sdcard/og.xml > /dev/null; sh_ cat /sdcard/og.xml; }
center() { grep -oE "<node[^>]*(text|content-desc)=\"$1\"[^>]*bounds=\"[^\"]*\"" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk 'NF==4 {print int(($1+$3)/2), int(($2+$4)/2)}'; }
tap() { local at; for _ in 1 2 3 4 5; do at=$(screen | center "$1"); [[ -n $at ]] && { sh_ input tap $at; return 0; }; sleep 1; done; bad "find \"$1\""; return 1; }
launchable() { sh_ cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$1" | tail -1 | grep /; }
open() { sh_ am start -n "$(launchable "$1")" > /dev/null; }
wait_top() { local start=$SECONDS; while ((SECONDS - start < ${2:-8})); do [[ $(top) == *"$1"* ]] && return 0; sleep 0.2; done; return 1; }
booted() { a wait-for-device; for _ in $(seq 60); do [[ $(sh_ getprop sys.boot_completed) == 1 ]] && break; sleep 2; done; sleep 8; sh_ wm dismiss-keyguard; sh_ input keyevent HOME; }
stopped() { open "$1"; if wait_top focus.BlockActivity 8; then ok "$2"; else bad "$2 (on screen: $(top))"; fi; sh_ input keyevent HOME; sleep 2; }

echo "== $serial, Android $(sh_ getprop ro.build.version.release)"
a root > /dev/null; sleep 2; a wait-for-device
a uninstall $app > /dev/null
a install -g app/build/outputs/apk/debug/app-debug.apk > /dev/null || { echo "install failed"; exit 2; }
sh_ appops set $app GET_USAGE_STATS allow
sh_ cmd role add-role-holder android.app.role.HOME $app
sh_ svc power stayon true; sh_ settings put system screen_off_timeout 1800000
sleep 3; sh_ input keyevent HOME; sleep 4

blocked=""; for p in com.android.chrome com.google.android.apps.photos com.google.android.calendar com.android.camera2 org.chromium.webview_shell com.google.android.apps.maps; do [[ -n $(launchable $p) ]] && blocked="$blocked $p"; done
set -- $blocked; first=${1:?no app to block on this image}; second=${2:-$first}
dialer=$(sh_ telecom get-default-dialer | tail -1); clock=$(sh_ cmd package resolve-activity --brief -a android.intent.action.SHOW_ALARMS | tail -1 | cut -d/ -f1)

echo "-- starting"
sh_ am start -n $app/.focus.FocusActivity > /dev/null; sleep 3
tap "start lock"; sleep 3
expect "Start shows the lock" "$(screen)" "emergency call"

echo "-- opening apps"
for _ in 1 2 3 4 5; do stopped "$first" "$first is stopped"; done
stopped "$second" "$second is stopped"
for p in "$dialer" com.android.settings "$clock"; do
  [[ -n $p && -n $(launchable "$p") ]] || { echo "  skip  no launcher entry for '$p'"; continue; }
  open "$p"; sleep 4; now=$(top); if [[ $now == *oglauncher* ]]; then bad "$p stays open (got $now)"; else ok "$p stays open"; fi
done
sh_ input keyevent HOME; sleep 2; tap "emergency call"; sleep 3; now=$(top); if [[ $now == *oglauncher* ]]; then bad "emergency call opens the phone app"; else ok "emergency call opens the phone app ($now)"; fi

echo "-- a call comes in"
sh_ input keyevent HOME; sleep 1; a emu gsm call 5551234 > /dev/null; sleep 5
open "$first"; sleep 4; now=$(top); if [[ $now == *BlockActivity* ]]; then bad "nothing is blocked while the phone rings"; else ok "nothing is blocked while the phone rings"; fi
a emu gsm cancel 5551234 > /dev/null; sleep 4; sh_ input keyevent HOME; sleep 2
stopped "$first" "blocking resumes after the call"

echo "-- changing the clock"
minutes() { screen | grep -oE 'text="[0-9]+m"' | head -1 | tr -dc 0-9; }
sh_ settings put global auto_time 0; before=$(minutes); sh_ "date @$(( $(sh_ date +%s) + 86400 ))" > /dev/null; sleep 4
after=$(minutes); if [[ -n $before && -n $after ]] && ((before - after <= 1 && after <= before)); then ok "a day forward changes nothing ($before, then $after minutes)"; else bad "a day forward changes nothing (${before:-?}, then ${after:-?})"; fi
stopped "$first" "still blocking"
sh_ "date @$(( $(sh_ date +%s) - 172800 ))" > /dev/null; sleep 4; now=$(minutes)
if [[ -n $now ]] && ((after - now <= 1 && now <= after)); then ok "two days back changes nothing ($now minutes)"; else bad "two days back changes nothing (${after:-?}, then ${now:-?})"; fi
stopped "$first" "still blocking"
sh_ "date @$(( $(sh_ date +%s) + 86400 ))" > /dev/null; sleep 2

echo "-- the system kills the app"
sh_ kill -9 "$(sh_ pidof $app)"; sleep 6; sh_ input keyevent HOME; sleep 3
stopped "$first" "blocking comes back"

echo "-- restart"
sleep 32; a reboot; sleep 5; booted; a root > /dev/null; sleep 2; a wait-for-device
expect "Start shows the lock again" "$(screen)" "emergency call"
now=$(minutes); if [[ -n $now ]] && ((now <= after && now >= after - 6)); then ok "time went on during the restart ($now minutes left)"; else bad "time went on during the restart (${after:-?}, then ${now:-?})"; fi
stopped "$first" "blocking continues"

echo "-- ending early"
at=$(screen | center "hold 10 seconds to end early"); sh_ input swipe $at $at 3000; sleep 1
if screen | grep -q "stay focused"; then bad "a short press is not enough"; else ok "a short press is not enough"; fi
sh_ input swipe $at $at 10800; sleep 2
expect "ten seconds starts the wait" "$(screen)" "you can end in"
tap "you can end in[^\"]*" ; sleep 2; expect "it cannot be ended during the wait" "$(screen)" "emergency call"
sleep 60; tap "end lock now"; sleep 3
if screen | grep -q "emergency call"; then bad "the lock ends"; else ok "the lock ends"; fi
open "$first"; sleep 6; now=$(top); if [[ $now == *oglauncher* ]]; then bad "$first opens again (got $now)"; else ok "$first opens again"; fi
sh_ input keyevent HOME
if [[ $(sh_ dumpsys activity services $app) == *GuardService* ]]; then bad "the guard has stopped"; else ok "the guard has stopped"; fi

echo "== $serial: $([[ $failed == 0 ]] && echo "all passed" || echo "$failed failed, screenshots in ${TMPDIR:-/tmp}")"
exit $((failed > 0))
