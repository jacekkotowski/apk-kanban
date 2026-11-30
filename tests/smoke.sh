#!/bin/bash
# Runs inside the emulator job: installs the APK, starts it, adds a card, looks at the result.
# Pictures: smoke.png (the board at start), smoke_added.png (after adding a card), smoke_sheet.png (its sheet), smoke_moved.png (after next column). logcat.txt is the log.
cd "$(dirname "$0")/.."
adb install -r LittleKanban.apk || exit 1
adb logcat -c
adb shell am start -n pl.littlekanban/.MainActivity
sleep 15
adb exec-out screencap -p > smoke.png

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

FAIL=0
for c in "Backlog" "Do Now"; do
  if [ -z "$(find_text "$c")" ]; then echo "Missing column: $c"; FAIL=1; fi
done
SIZE=$(adb shell wm size | grep -o "[0-9]*x[0-9]*" | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
P=$(find_text "Add a card( to Backlog)?"); [ -n "$P" ] || P="$((W * 30 / 100)) $((H * 93 / 100))" # the field of the first column, bottom left
if [ -n "$P" ]; then
  adb shell input tap $P; sleep 1
  adb shell input text "Smoke%stest%scard"; adb shell input keyevent 66; sleep 2
  if [ -z "$(find_text '[^"]*Smoke test card[^"]*')" ]; then echo "The added card is not on the board"; FAIL=1; fi
else
  echo "No Add a card field"; FAIL=1
fi
adb exec-out screencap -p > smoke_added.png

# Phase 2: open the new card's sheet, press "next column", the card must now be in Do Now ("1 / 3").
Q=$(find_text '[^"]*Smoke test card[^"]*')
if [ -n "$Q" ]; then
  adb shell input tap $Q; sleep 2
  adb exec-out screencap -p > smoke_sheet.png
  N=$(find_text '(Move to next column|Next column.*)')
  if [ -n "$N" ]; then
    adb shell input tap $N; sleep 2
    if [ -z "$(find_text '[^"]*1 / 3[^"]*')" ]; then echo "Do Now does not show 1 / 3 after the move"; FAIL=1; fi
  else
    echo "The card sheet has no next-column button"; FAIL=1
  fi
else
  echo "Cannot find the card to open its sheet"; FAIL=1
fi
adb exec-out screencap -p > smoke_moved.png
adb logcat -d > logcat.txt
# only a crash of this app counts (uiautomator itself sometimes dies on the emulator)
if grep -A1 "FATAL EXCEPTION" logcat.txt | grep -q "Process: pl.littlekanban"; then echo "The app crashed"; FAIL=1; fi
[ $FAIL = 0 ] && echo "Smoke test passed"
exit $FAIL
