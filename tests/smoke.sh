#!/bin/bash
# Runs inside the emulator job: first the upgrade test (previous release -> this APK), then a clean install of this APK.
# The app opens on the Doing screen: add a card there, start a 10 minute focus (answering Skip to the first-step question),
# check the timer chip, stop it, then look at the board view.
# Pictures: smoke.png (the Doing screen at start, empty), smoke_doing.png (one card in Doing), smoke_choice.png (the 10 / 25 / 50 / stopwatch choice),
# smoke_timer.png (a focus running, the chip in the header), smoke_running.png (the Doing card while it runs), smoke_stopped.png (after Stop),
# smoke_board.png (the full board). logcat.txt is the log.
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
SIZE=$(adb shell wm size | grep -o "[0-9]*x[0-9]*" | tail -1); W=${SIZE%x*}; H=${SIZE#*x}

# The app opens on Doing, which is empty on a clean install.
if [ -z "$(find_text 'Pick one thing to do')" ]; then echo "The app does not open on the empty Doing screen"; FAIL=1; fi
add_doing "Smoke%stest%scard"
Q=$(find_text '[^"]*Smoke test card[^"]*')
if [ -z "$Q" ]; then echo "The added card is not on the Doing screen"; FAIL=1; fi
adb exec-out screencap -p > smoke_doing.png

# Start: a card with no first step asks once (Skip), then the choice 10 / 25 / 50 / stopwatch with 10 first.
S=$(find_text '(Start|Start focus on Smoke test card)')
if [ -n "$S" ]; then
  adb shell input tap $S; sleep 2
  K=$(find_text 'Skip')
  if [ -n "$K" ]; then adb shell input tap $K; sleep 2; else echo "No first-step question after Start"; FAIL=1; fi
  adb exec-out screencap -p > smoke_choice.png
  M=$(find_text '(10 min|Start focus 10 min)')
  if [ -n "$M" ]; then
    adb shell input tap $M; sleep 3
    # The page's accessibility tree can lag behind it, so the chip is looked for in the screenshot (tests/chip.py).
    CH=""
    for i in 1 2 3 4 5; do
      adb exec-out screencap -p > smoke_timer.png
      CH=$(python3 tests/chip.py smoke_timer.png); [ -n "$CH" ] && break
      sleep 3
    done
    if [ -n "$CH" ]; then
      adb exec-out screencap -p > smoke_running.png
      # Stop sits in the running Doing card: tried by name once, else by its place (about 70 % across; the first card has one line and no first step).
      ST=$(find_once '(Stop|Stop focus and log the time)')
      [ -n "$ST" ] || ST="$((W * 70 / 100)) $((H * 27 / 100))"
      adb shell input tap $ST; sleep 2
      adb exec-out screencap -p > smoke_stopped.png
      if [ -n "$(python3 tests/chip.py smoke_stopped.png)" ]; then echo "The timer chip is still there after Stop"; FAIL=1; fi
    else
      echo "The timer chip did not appear after starting a focus"; FAIL=1
      adb shell cat /sdcard/ui.xml > smoke_ui.xml
    fi
  else
    echo "No 10 min choice after Start"; FAIL=1
  fi
else
  echo "The Doing card has no Start button"; FAIL=1
fi

# The header icon opens the full board; the card must be in Doing ("1 / 3").
V=$(find_text '(Show the full board)')
[ -n "$V" ] || V="$((W * 80 / 100)) $((H * 6 / 100))"
adb shell input tap $V; sleep 2
adb exec-out screencap -p > smoke_board.png
if [ -z "$(find_text '[^"]*1 / 3[^"]*')" ]; then echo "The board does not show 1 / 3 in Doing"; FAIL=1; fi
adb exec-out screencap -p > smoke_end.png
adb logcat -d > logcat.txt
# only a crash of this app counts (uiautomator itself sometimes dies on the emulator)
if grep -A1 "FATAL EXCEPTION" logcat.txt | grep -q "Process: pl.littlekanban"; then echo "The app crashed"; FAIL=1; fi
[ $FAIL = 0 ] && echo "Smoke test passed"
exit $FAIL
