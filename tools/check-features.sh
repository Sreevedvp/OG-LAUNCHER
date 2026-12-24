#!/bin/bash
# Walks through folders, backups, Tally, share cards and MP3 mode with 30 days of made-up use.
#
#   tools/check-features.sh emulator-5556 [folder for screenshots]
#
# Same needs and warnings as check-lock.sh: it reinstalls OG Launcher.
set -u
serial=${1:?usage: check-features.sh <emulator serial> [folder]}
[[ $serial == emulator-* ]] || { echo "refusing: $serial is not an emulator"; exit 2; }
shots=${2:-${TMPDIR:-/tmp}}
cd "$(dirname "$0")/.."
app=app.oglauncher.home
failed=0
source tools/common.sh
shot() { a exec-out screencap -p > "$shots/f_$1.png"; }
down() { sh_ input swipe 500 1800 500 "$1" 400; sleep 1; }

echo "== $serial, Android $(sh_ getprop ro.build.version.release)"
fresh_install; find_apps
tools/sample-backup.sh > "$shots/sample.json"; a push "$shots/sample.json" /sdcard/Download/og-sample.json > /dev/null 2>&1

echo "-- folders"
at=$(screen | grep -oE "<node[^>]*content-desc=\"Phone\"[^>]*>" | center Phone); sh_ input swipe $at $at 900; sleep 1; shot edit; tap "Put in a folder"; sleep 2; tap "new folder"; sleep 2
expect "a tile becomes a folder" "$(screen)" 'content-desc="folder"'
tap "folder"; sleep 2; tap "add apps"; sleep 2; tap "Chrome"; sleep 1; tap "done"; sleep 1
expect "an app goes in" "$(screen)" 'content-desc="Chrome"'
tap "edit"; sleep 1; tap "Folder name"; sh_ input text "Stuff"; sleep 1; sh_ input keyevent BACK; sleep 1; shot folder; tap "done"; sleep 1; sh_ input keyevent HOME; sleep 2; shot start
expect "it can be renamed" "$(screen)" 'Stuff'

echo "-- the big tile"
face() { local now; now=$(screen); if grep -q "in 7 days" <<< "$now"; then echo lock; elif grep -q "today" <<< "$now"; then echo tally; fi; }
until_face() { for _ in 1 2 3 4 5 6 7 8 9 10; do [[ $(face) == "$1" ]] && return 0; sh_ input tap 60 2050; sleep 0.7; done; return 1; }
sh_ input keyevent HOME; sleep 2; sh_ input keyevent HOME; sleep 2
if until_face lock && until_face tally && until_face lock; then ok "it changes by itself, both ways"; else bad "it changes by itself, both ways"; fi
shot lockface; moved=0; stayed=0
for _ in 1 2 3 4 5 6 7 8 9 10; do was=$(face); sh_ input swipe 850 400 250 400 150; sleep 1; now=$(face); [[ -n $now && $now != "$was" ]] && moved=$((moved + 1)); [[ -n $now ]] && stayed=$((stayed + 1)); done
# The tile may also have changed by itself in between, so not every try counts.
if ((moved >= 5 && stayed == 10)); then ok "a swipe changes it, and Start stays ($moved of 10)"; else bad "a swipe changes it, and Start stays ($moved changed, $stayed stayed)"; fi
held=0; for n in 1 2 3 4 5; do sh_ input keyevent HOME; sleep 1.$n; sh_ input swipe 540 450 540 450 1000; sleep 0.7; screen | grep -q 'content-desc="Resize' && held=$((held + 1)); sh_ input keyevent BACK; sleep 1; done
if [[ $held == 5 ]]; then ok "holding it edits it"; else bad "holding it edits it ($held of 5)"; fi
until_face lock; sh_ input tap 540 450; sleep 3; if screen | grep -q "past locks"; then ok "a tap on lock time opens the lock page"; else bad "a tap on lock time opens the lock page"; fi
sh_ input keyevent HOME; sleep 2

echo "-- backup"
sh_ am start -n $app/.settings.SettingsActivity > /dev/null; sleep 3
for _ in 1 2 3 4 5 6 7 8 9; do sh_ input swipe 500 1900 500 500 200; done; sleep 1; shot settings
tap "save a backup"; sleep 3; tap "(SAVE|Save)"; sleep 4; expect "a backup is saved" "$(screen)" "Saved."
tap "restore a backup"; sleep 3
screen | grep -q 'og-sample.json' || { tap "Show roots"; sleep 1; tap "Downloads"; sleep 2; }
tap "og-sample.json"; sleep 3; tap "replace with the backup"; sleep 4
expect "another one is restored" "$(screen)" "Restored."
sh_ input keyevent HOME; sleep 4; expect "its folder is on Start" "$(screen)" 'content-desc="Tools"'

echo "-- Tally"
sh_ am start -n $app/.stats.StatsActivity > /dev/null; sleep 4; shot today; tap "month"; sleep 2; shot month; expect "the month" "$(screen)" "average over 29 days"
tap "week"; sleep 2; down 1100; shot week; expect "a weekly alert" "$(screen)" "taking more of your time"
down 600; down 600; tap "YouTube"; sleep 3; shot app; expect "one app" "$(screen)" "time of day"
sh_ input keyevent BACK; sleep 1; tap "share"; sleep 4; tap "Show app names"; sleep 1; shot share
down 600; tap "save to photos"; sleep 3; f=$(a shell 'ls /sdcard/Pictures/OG\ Launcher/*.png' 2>/dev/null | tail -1 | tr -d '\r')
if [[ -n $f ]]; then ok "a card is saved"; a exec-out "cat '$f'" > "$shots/f_card.png"; else bad "a card is saved"; fi
tap "share picture"; sleep 4; now=$(top); if [[ $now == *oglauncher* ]]; then bad "the share menu opens (got $now)"; else ok "the share menu opens"; fi; sh_ input keyevent BACK; sleep 1

echo "-- weekly review"
sh_ am start -n $app/.probe.ProbeWeekly > /dev/null; sleep 3; expect "the notification is sent" "$(sh_ dumpsys notification --noredact)" "Your week: "
sh_ cmd statusbar expand-notifications; sleep 2; shot weekly; sh_ cmd statusbar collapse; sleep 1

echo "-- the music tile"
sh_ cmd notification allow_listener $app/$app.live.OgNotificationListener; sleep 1
if [[ -n $(launchable com.google.android.apps.youtube.music) ]]; then
  sh_ am start -n $app/.probe.ProbeMusic > /dev/null; sleep 2; sh_ input keyevent HOME; sleep 2; sh_ input keyevent HOME; sleep 1
  if ! screen | grep -q "content-desc=\"YT Music"; then sh_ input swipe 900 1700 150 1700 200; sleep 1; for _ in 1 2 3 4 5; do screen | grep -q "text=\"YT Music" && break; sh_ input swipe 400 1900 400 900 300; sleep 1; done; at=$(screen | center "YT Music"); sh_ input swipe $at $at 900; sleep 1; tap "pin to start"; sleep 3; fi
  sees() { for _ in 1 2 3 4 5 6 7 8; do screen | grep -q "$1" && return 0; sh_ input tap 60 2050; sleep 1; done; return 1; }
  if sees "The Probes"; then ok "it shows the song"; else bad "it shows the song"; fi; shot music
  sh_ am start -n $app/.probe.ProbeMusic --es stop 1 > /dev/null; sleep 2; sh_ input keyevent HOME; sleep 2
  if sees "last played"; then ok "and the last one after it stops"; else bad "and the last one after it stops"; fi; shot musiclast
  sh_ am force-stop $app; home; if sees "last played"; then ok "also after a restart"; else bad "also after a restart"; fi
else echo "  skip  YouTube Music is not installed"; fi

echo "-- MP3 mode"
sh_ cmd notification allow_listener $app/$app.live.OgNotificationListener
sh_ am start -n $app/.probe.ProbeMusic > /dev/null; sleep 2; sh_ input keyevent HOME; sleep 2; sh_ input keyevent HOME; sleep 2; tap "lock mode"; sleep 2; tap "MP3 mode"; sleep 1; shot sheet; tap "start lock"; sleep 4; shot mp3
expect "the locked phone shows the song" "$(screen)" 'text="Song 1"'
tap "Next song"; sleep 2; expect "next" "$(screen)" 'text="Song 2"'
tap "Pause"; sleep 2; expect "pause" "$(screen)" 'content-desc="Play"'
tap "Play"; sleep 2; expect "play" "$(screen)" 'content-desc="Pause"'
tap "Previous song"; sleep 2; expect "previous" "$(screen)" 'text="Song 1"'
before=$(sh_ dumpsys audio | grep -A8 'STREAM_MUSIC:' | grep -m1 streamVolume); tap "Louder"; sleep 1; after=$(sh_ dumpsys audio | grep -A8 'STREAM_MUSIC:' | grep -m1 streamVolume)
if [[ $before != "$after" ]]; then ok "louder ($after)"; else bad "louder (${before:-?}, then ${after:-?})"; fi
stopped "$first" "$first is still stopped"
finish
