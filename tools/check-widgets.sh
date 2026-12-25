#!/bin/bash
# Adds a real Android widget to Start, resizes and removes it, and updates the app while music plays.
#
#   tools/check-widgets.sh emulator-5556 [folder for screenshots]
#
# Same needs and warnings as check-lock.sh: it reinstalls OG Launcher.
set -u
serial=${1:?usage: check-widgets.sh <emulator serial> [folder]}
[[ $serial == emulator-* ]] || { echo "refusing: $serial is not an emulator"; exit 2; }
shots=${2:-${TMPDIR:-/tmp}}
cd "$(dirname "$0")/.."
app=app.oglauncher.home
failed=0
source tools/common.sh
shot() { a exec-out screencap -p > "$shots/w_$1.png"; }
bound() { sh_ dumpsys appwidget | grep -c "hostId=7301\|HostId{user:0, app:[0-9]*, hostId:7301"; }

echo "== $serial, Android $(sh_ getprop ro.build.version.release)"
fresh_install
sh_ logcat -b crash -c
if screen | grep -q "add a widget"; then bad "adding stays hidden until a tile is held"; else ok "adding stays hidden until a tile is held"; fi
at=$(screen | grep -oE '<node[^>]*content-desc="Contacts"[^>]*>' | center Contacts); sh_ input swipe $at $at 900; sleep 2; shot hold
tap "[+] add a widget"; sleep 3; shot picker
expect "the picker lists widgets" "$(screen)" "Calendar month view"
name=$(screen | grep -oE 'text="(Digital|Digital clock|Analog|Analog clock)"' | head -1 | cut -d'"' -f2)
for _ in 1 2 3 4 5 6; do [[ -n $name ]] && break; sh_ input swipe 540 1900 540 1100 300; sleep 1; name=$(screen | grep -oE 'text="(Digital|Digital clock|Analog|Analog clock)"' | head -1 | cut -d'"' -f2); done
echo "  (using \"$name\")"; tap "$name"; sleep 3; shot ask
screen | grep -qi 'text="Create"' && { tap "(Create|CREATE)"; sleep 3; }
for _ in 1 2; do now=$(top); [[ $now == *oglauncher* ]] && break; shot configure; tap "Numeral"; sleep 3; done
sh_ input keyevent HOME; sleep 2; for _ in 1 2 3; do sh_ input swipe 540 1700 540 500 200; done; sleep 2; shot added
view=$(screen | grep -oE '<node[^>]*package="com.google.android.deskclock"[^>]*>' | head -1); [[ -z $view ]] && view=$(screen | grep -oE '<node[^>]*class="android.appwidget[^>]*>' | head -1)
if [[ -n $view ]]; then ok "the widget is on Start"; else bad "the widget is on Start"; fi
[[ -n $view ]] || finish; set -- $(grep -oE 'bounds="[^"]*"' <<< "$view" | tr -cs '0-9' ' '); x=$((($1 + $3) / 2)); y=$((($2 + $4) / 2))
sh_ input swipe $x $y $x $y 1000; sleep 1; shot editing; expect "holding it edits it" "$(screen)" 'content-desc="Resize"'
tap "Resize"; sleep 2; sh_ input keyevent BACK; sleep 1; shot resized
sh_ am force-stop $app; home; for _ in 1 2 3; do sh_ input swipe 540 1700 540 500 200; done; sleep 2; shot restarted
view=$(screen | grep -oE '<node[^>]*package="com.google.android.deskclock"[^>]*>' | head -1); if [[ -n $view ]]; then ok "it is there after a restart"; else bad "it is there after a restart"; fi
[[ -n $view ]] || finish; set -- $(grep -oE 'bounds="[^"]*"' <<< "$view" | tr -cs '0-9' ' '); x=$((($1 + $3) / 2)); y=$((($2 + $4) / 2))
sh_ input swipe $x $y $x $y 1000; sleep 1; tap "Unpin from Start"; sleep 2; sh_ input keyevent BACK; sleep 1
if screen | grep -q 'package="com.google.android.deskclock"'; then bad "it can be removed"; else ok "it can be removed"; fi

echo "-- music"
sh_ input keyevent HOME; sleep 2; sh_ input keyevent HOME; sleep 2; tap "lock mode"; sleep 2; tap "MP3 mode"; sleep 1
expect "it says what is missing" "$(screen)" "For MP3 mode: allow notification access"
tap "start lock"; sleep 3; expect "also while locked" "$(screen)" "allow notification access"; shot nomusic
sh_ cmd notification allow_listener $app/$app.live.OgNotificationListener; sleep 2; sh_ am start -n $app/.probe.ProbeMusic > /dev/null; sleep 2; sh_ input keyevent HOME; sleep 3
expect "then the song appears" "$(screen)" 'text="Song 1"'
a install -r app/build/outputs/apk/debug/app-debug.apk > /dev/null; sleep 4; sh_ am start -n $app/.probe.ProbeMusic > /dev/null; sleep 2; home; sleep 3
expect "also after an update" "$(screen)" 'text="Song 1"'; shot song
if [[ -n $(sh_ logcat -d -b crash | grep oglauncher) ]]; then bad "no crashes"; else ok "no crashes"; fi
finish
