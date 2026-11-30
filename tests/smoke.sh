#!/bin/bash
# Runs inside the emulator job: first the upgrade test (previous release -> this APK), then a clean install of this APK,
# start, add a card, move it, start a focus, check the timer chip, stop.
# Pictures: smoke.png (the board at start), smoke_added.png (after adding a card), smoke_sheet.png (its sheet), smoke_moved.png (after next column),
# smoke_timer.png (a focus running, the chip in the header), smoke_stopped.png (after Stop). logcat.txt is the log.
cd "$(dirname "$0")/.."
. tests/lib.sh
FAIL=0
bash tests/upgrade.sh || { echo "The upgrade test failed"; FAIL=1; }
adb install -r LittleKanban.apk || exit 1
# From Android 13 the first focus start would ask for the notification permission and cover the screen; grant it up front (the dialog itself is not tested here).
adb shell pm grant pl.littlekanban android.permission.POST_NOTIFICATIONS > /dev/null 2>&1
adb logcat -c
adb shell am start -n pl.littlekanban/.MainActivity
sleep 15
adb exec-out screencap -p > smoke.png

for c in "Backlog" "Do Now"; do
  if [ -z "$(find_text "$c")" ]; then echo "Missing column: $c"; FAIL=1; fi
done
add_card "Smoke%stest%scard"
if [ -z "$(find_text '[^"]*Smoke test card[^"]*')" ]; then echo "The added card is not on the board"; FAIL=1; fi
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

# Phase 3: start a 25 minute focus on that card, the header chip must appear; then stop it, the chip must go.
Q=$(find_text '[^"]*Smoke test card[^"]*')
if [ -n "$Q" ]; then
  adb shell input tap $Q; sleep 2
  F=$(find_text '(Start focus)')
  if [ -n "$F" ]; then
    adb shell input tap $F; sleep 1
    M=$(find_text '(25 min|Start focus 25 min)')
    if [ -n "$M" ]; then
      adb shell input tap $M; sleep 3   # starting a focus closes the card sheet
      # The page's accessibility tree can lag behind it, so the chip is looked for in the screenshot (tests/chip.py).
      CH=""
      for i in 1 2 3 4 5; do
        adb exec-out screencap -p > smoke_timer.png
        CH=$(python3 tests/chip.py smoke_timer.png); [ -n "$CH" ] && break
        sleep 3
      done
      if [ -n "$CH" ]; then
        adb shell input tap $CH; sleep 2
        # The tree of this page lags behind it, so Stop is tried by name once and else by its place: the sheet is as tall as it may be
        # while a focus runs (top at 8 % of the screen), and the Stop button sits at about 72 % across and 86 % down on the test emulator.
        ST=$(find_once '(Stop|Stop focus and log the time)')
        [ -n "$ST" ] || ST="$((W * 72 / 100)) $((H * 86 / 100))"
        adb shell input tap $ST; sleep 2
        adb exec-out screencap -p > smoke_stopped.png
        adb shell input tap $((W * 20 / 100)) $((H * 7 / 100)); sleep 2   # the dimmed header closes the sheet
        adb exec-out screencap -p > smoke_after_stop.png
        if [ -n "$(python3 tests/chip.py smoke_after_stop.png)" ]; then echo "The timer chip is still there after Stop"; FAIL=1; fi
      else
        echo "The timer chip did not appear after starting a focus"; FAIL=1
        adb shell cat /sdcard/ui.xml > smoke_ui.xml
      fi
    else
      echo "No 25 min choice after Start focus"; FAIL=1
    fi
  else
    echo "The card sheet has no Start focus button"; FAIL=1
  fi
else
  echo "Cannot find the card to start a focus"; FAIL=1
fi
adb exec-out screencap -p > smoke_end.png
adb logcat -d > logcat.txt
# only a crash of this app counts (uiautomator itself sometimes dies on the emulator)
if grep -A1 "FATAL EXCEPTION" logcat.txt | grep -q "Process: pl.littlekanban"; then echo "The app crashed"; FAIL=1; fi
[ $FAIL = 0 ] && echo "Smoke test passed"
exit $FAIL
