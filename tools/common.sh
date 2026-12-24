# Helpers for the check scripts. Expects $serial and $app.
a() { adb -s "$serial" "$@" < /dev/null; }
sh_() { a shell "$@" 2>/dev/null | tr -d '\r'; }
top() { sh_ dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity|ResumedActivity:' | grep -oE '[a-zA-Z0-9_.]+/[a-zA-Z0-9_.$]+' | head -1; }
ok() { printf '  ok    %s\n' "$1"; }
bad() { printf '  FAIL  %s\n' "$1"; failed=$((failed + 1)); a exec-out screencap -p > "${TMPDIR:-/tmp}/og-lock-$serial-$failed.png"; }
expect() { if [[ $2 == *"$3"* ]]; then ok "$1"; else bad "$1 (wanted $3, not found)"; fi; }
screen() { sh_ uiautomator dump /sdcard/og.xml > /dev/null; sh_ cat /sdcard/og.xml; }
center() { grep -oE "<node[^>]*(text|content-desc)=\"$1\"[^>]*bounds=\"[^\"]*\"" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' | awk 'NF==4 {print int(($1+$3)/2), int(($2+$4)/2)}'; }
tap() { local at; for _ in 1 2 3 4 5; do at=$(screen | center "$1"); [[ -n $at ]] && { sh_ input tap $at; return 0; }; sleep 1; done; bad "find \"$1\""; return 1; }
launchable() { sh_ cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$1" | tail -1 | grep /; }
open() { sh_ am start -n "$(launchable "$1")" > /dev/null; }
wait_top() { local start=$SECONDS; while ((SECONDS - start < ${2:-8})); do [[ $(top) == *"$1"* ]] && return 0; sleep 0.2; done; return 1; }
booted() { a wait-for-device; for _ in $(seq 60); do [[ $(sh_ getprop sys.boot_completed) == 1 ]] && break; sleep 2; done; sleep 8; sh_ wm dismiss-keyguard; sh_ input keyevent HOME; }
stopped() { open "$1"; if wait_top focus.BlockActivity 8; then ok "$2"; else bad "$2 (on screen: $(top))"; fi; sh_ input keyevent HOME; sleep 2; }
fresh_install() {
  a root > /dev/null; sleep 2; a wait-for-device
  # A sleeping computer leaves the emulator's clock behind, and a restart would then jump hours ahead.
  sh_ "date @$(date +%s)" > /dev/null
  a uninstall $app > /dev/null
  a install -g app/build/outputs/apk/debug/app-debug.apk > /dev/null || { echo "install failed"; exit 2; }
  sh_ appops set $app GET_USAGE_STATS allow
  sh_ cmd role add-role-holder android.app.role.HOME $app
  sh_ svc power stayon true; sh_ settings put system screen_off_timeout 1800000
  sleep 3; sh_ input keyevent HOME; sleep 4
}
find_apps() {
  blocked=""; for p in com.android.chrome com.google.android.apps.photos com.google.android.calendar com.android.camera2 org.chromium.webview_shell com.google.android.apps.maps; do [[ -n $(launchable $p) ]] && blocked="$blocked $p"; done
  set -- $blocked; first=${1:?no app to block on this image}; second=${2:-$first}
}
finish() { echo "== $serial: $([[ $failed == 0 ]] && echo "all passed" || echo "$failed failed, screenshots in ${TMPDIR:-/tmp}")"; exit $((failed > 0)); }
# After a home app crashes, Android asks which one to use.
home() {
  sh_ input keyevent HOME; sleep 4
  local now; now=$(screen)
  if grep -q "Select a Home app" <<< "$now"; then tap "OG Launcher"; sleep 1; screen | grep -q 'text="Always"' && tap "Always"; sleep 4
  elif grep -q "Use OG Launcher as Home" <<< "$now"; then tap "(ALWAYS|Always)"; sleep 4; fi
}
