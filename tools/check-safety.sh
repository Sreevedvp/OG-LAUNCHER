#!/bin/bash
# Breaks OG Launcher's files and crashes it on purpose, and checks that the home screen comes back.
#
#   tools/check-safety.sh emulator-5556
#
# Same needs and warnings as check-lock.sh: it reinstalls OG Launcher.
set -u
serial=${1:?usage: check-safety.sh <emulator serial>}
[[ $serial == emulator-* ]] || { echo "refusing: $serial is not an emulator"; exit 2; }
cd "$(dirname "$0")/.."
app=app.oglauncher.home
failed=0
source tools/common.sh
home=/data/data/$app
alive() { [[ -n $(sh_ pidof $app) && $(top) == *oglauncher* ]]; }

echo "== $serial, Android $(sh_ getprop ro.build.version.release)"
fresh_install; find_apps
expect "Start has tiles" "$(screen)" 'text="Phone"'

echo "-- the database is garbage"
sh_ am force-stop $app
sh_ "for f in $home/databases/og.db $home/databases/og.db-wal; do dd if=/dev/urandom of=\$f bs=4096 count=40 conv=notrunc; done"
home; home; home
if alive; then ok "the home screen is back"; else bad "the home screen is back (on screen: $(top))"; fi
expect "with its tiles" "$(screen)" 'text="Phone"'
expect "the damaged file was kept" "$(sh_ ls $home/databases)" "og.db.damaged"

echo "-- the settings file is garbage"
sh_ am force-stop $app
sh_ "dd if=/dev/urandom of=$home/files/datastore/settings.preferences_pb bs=300 count=1"
home; home
expect "the home screen is back" "$(screen)" 'text="Phone"'

echo "-- it keeps crashing"
sh_ pm clear $app > /dev/null; home
for _ in 1 2 3; do sh_ am crash $app; sleep 3; home; done
expect "safe mode appears" "$(screen)" 'text="safe mode"'
for _ in 1 2 3; do sh_ input swipe 500 1600 500 700 200; sleep 1; screen | grep -q 'text="Settings"' && break; done
tap "Settings"; sleep 3; now=$(top); if [[ $now == *settings* ]]; then ok "apps open from safe mode"; else bad "apps open from safe mode (got $now)"; fi
sh_ input keyevent HOME; sleep 2; for _ in 1 2 3 4; do sh_ input swipe 500 700 500 1700 200; done; sleep 1
tap "try again"; sleep 3; home
expect "Start returns" "$(screen)" 'text="Phone"'

echo "-- the crash log"
sh_ am start -n $app/.settings.SettingsActivity > /dev/null; sleep 3; for _ in 1 2 3 4 5 6 7 8 9; do sh_ input swipe 500 1700 500 500 200; done; sleep 1
tap "open the crash log"; sleep 3; now=$(screen); a exec-out screencap -p > "${TMPDIR:-/tmp}/og-crashlog.png"
expect "the three crashes are in it" "$now" "3 times"; expect "with a cause" "$now" "A mistake in the app"
tap "A mistake in the app"; sleep 2; expect "and the details" "$(screen)" "Exception"
sh_ input keyevent HOME; sleep 2

echo "-- the phone stops a lock"
sh_ appops set $app GET_USAGE_STATS allow; sh_ pm grant $app android.permission.POST_NOTIFICATIONS
sh_ am start -n $app/.focus.FocusActivity > /dev/null; sleep 3; tap "start lock"; sleep 4
sh_ kill -9 "$(sh_ pidof $app)"; sleep 8; sh_ input keyevent HOME; sleep 4
expect "it says so" "$(sh_ dumpsys notification --noredact)" "Lock mode was interrupted"
stopped "$first" "and blocks again"
finish
