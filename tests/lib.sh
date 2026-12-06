#!/bin/bash
# Helpers shared by smoke.sh and upgrade.sh (sourced, not run).

# Centre of the on-screen element whose text or hint is this, as "x y"; empty when not visible.
# The WebView's accessibility tree is sometimes not ready, so the dump is tried three times.
find_once() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb shell cat /sdcard/ui.xml | sed 's/></>\n</g' | grep -E "(text|hint|content-desc)=\"$1\"" | head -1 \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
    | awk '{ printf "%d %d", ($1+$3)/2, ($2+$4)/2 }'
}
find_text() {
  for i in 1 2 3; do P1=$(find_once "$1"); [ -n "$P1" ] && { echo "$P1"; return; }; sleep 2; done
}

# Adds a card to the first column of the BOARD view (the previous release, alpha3, opens on the board): taps its field
# (by text, else by position), types the title (spaces as %s), presses Enter.
add_card() {
  SIZE=$(adb shell wm size | grep -o "[0-9]*x[0-9]*" | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
  P=$(find_text "Add a card( to (Backlog|Later))?"); [ -n "$P" ] || P="$((W * 30 / 100)) $((H * 93 / 100))" # the field of the first column, bottom left
  adb shell input tap $P; sleep 1
  adb shell input text "$1"; adb shell input keyevent 66; sleep 2
}

# Adds a card on the empty Doing screen (this release opens on it): the field is under "Pick one thing to do".
# The second argument "alpha4" is for the previous release, whose Doing screen still shows the Today line (so its field is lower: 28 %, not 20 %).
add_doing() {
  SIZE=$(adb shell wm size | grep -o "[0-9]*x[0-9]*" | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
  Y=20; [ "$2" = "alpha4" ] && Y=28
  P=$(find_text "Add something( to Doing)?"); [ -n "$P" ] || P="$((W * 35 / 100)) $((H * Y / 100))"
  adb shell input tap $P; sleep 1
  adb shell input text "$1"; adb shell input keyevent 66; sleep 2
}

# Like find_text but patient: tries for about a minute (a freshly booted emulator sometimes draws the app late).
wait_text() {
  for j in 1 2 3 4 5 6 7 8; do P2=$(find_text "$1"); [ -n "$P2" ] && { echo "$P2"; return; }; sleep 3; done
}

# Prints what is on the screen as text and content descriptions (one line each, at most 70), so a failed search can be read in the job log.
show_ui() {
  echo "--- on screen: $1"
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb shell cat /sdcard/ui.xml | sed 's/></>\n</g' | grep -o '\(text\|content-desc\|hint\)="[^"]\+"' | head -70
  echo "---"
}
