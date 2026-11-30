#!/bin/bash
# Runs inside the emulator job: first the upgrade test (previous release -> this APK), then a clean install of this APK.
# The app opens on the Doing screen: add a card there, start a 10 minute focus (answering Skip to the first-step question),
# check the header chip (hidden on the Doing screen, shown on the board view), stop the focus, split the card into two steps, then look at the board view.
# Pictures: smoke.png (the Doing screen at start, empty), smoke_doing.png (one card in Doing), smoke_choice.png (the 10 / 25 / 50 / stopwatch choice),
# smoke_timer.png (a focus running, the chip in the header), smoke_running.png (the Doing card while it runs), smoke_stopped.png (after Stop),
# smoke_split_editor.png (the split editor with two steps typed), smoke_split.png (the parent on the Doing screen after the split), smoke_board.png (the full board, with the two steps in Later),
# smoke_next_step.png (back on Doing: the parent shows "Next step: Write draft"), smoke_stats.png (menu, Statistics: the first row), smoke_step_started.png (Start on the parent started its first step, which moved into Doing above it).
# logcat.txt is the log.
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
# While a focus runs and its card is on the Doing screen, the header chip is hidden (the time shows once, in the card);
# the chip belongs to the board view, so it is looked for there (smoke_timer.png) and the app then goes back to Doing.
VIEWPOS="$((W * 71 / 100)) $((H * 7 / 100))" # the header icon (Doing <-> board) is at the same place in both views
S=$(find_text '(Start|Start focus on Smoke test card)')
if [ -n "$S" ]; then
  adb shell input tap $S; sleep 2
  K=$(find_text 'Skip')
  if [ -n "$K" ]; then adb shell input tap $K; sleep 2; else echo "No first-step question after Start"; FAIL=1; fi
  adb exec-out screencap -p > smoke_choice.png
  M=$(find_text '(10 min|Start focus 10 min)')
  if [ -n "$M" ]; then
    adb shell input tap $M; sleep 3
    adb exec-out screencap -p > smoke_running.png
    if [ -n "$(python3 tests/chip.py smoke_running.png)" ]; then echo "The header chip shows on the Doing screen while the card with the timer is on it"; FAIL=1; fi
    adb shell input tap $VIEWPOS; sleep 2 # the board view
    # The page's accessibility tree can lag behind it, so the chip is looked for in the screenshot (tests/chip.py).
    CH=""
    for i in 1 2 3 4 5; do
      adb exec-out screencap -p > smoke_timer.png
      CH=$(python3 tests/chip.py smoke_timer.png); [ -n "$CH" ] && break
      sleep 3
    done
    if [ -n "$CH" ]; then
      adb shell input tap $VIEWPOS; sleep 2 # back to Doing
      # Stop sits in the running Doing card: tried by name once, else by its place (about 70 % across and 30 % down now that the Today line is hidden at zero; the first card has one line and no first step).
      ST=$(find_once '(Stop|Stop focus and log the time)')
      [ -n "$ST" ] || ST="$((W * 70 / 100)) $((H * 30 / 100))"
      adb shell input tap $ST; sleep 2
      adb exec-out screencap -p > smoke_stopped.png
    else
      echo "The timer chip did not appear on the board view after starting a focus"; FAIL=1
      adb shell cat /sdcard/ui.xml > smoke_ui.xml
    fi
  else
    echo "No 10 min choice after Start"; FAIL=1
  fi
else
  echo "The Doing card has no Start button"; FAIL=1
fi

# Split the card into two steps: tap the card, More, Split into steps, type two steps (Enter moves to the next row, Enter in the last row closes the keyboard), Accept.
# Each step is looked for by name, else by its place on the 320 by 640 screen. smoke_split.png: the Doing screen with the parent (a stripe and a badge in the family colour, "0/2").
C=$(find_text '[^"]*Smoke test card[^"]*Open the card')
[ -n "$C" ] || C="$((W * 50 / 100)) $((H * 17 / 100))"
adb shell input tap $C; sleep 2
MO=$(find_text 'More actions'); [ -n "$MO" ] || MO="$((W * 81 / 100)) $((H * 83 / 100))"
adb shell input tap $MO; sleep 2
SP=$(find_text 'Split this card into smaller steps'); [ -n "$SP" ] || SP="$((W * 50 / 100)) $((H * 84 / 100))"
adb shell input tap $SP; sleep 2
S1=$(find_text 'Step 1'); [ -n "$S1" ] || S1="$((W * 41 / 100)) $((H * 31 / 100))"
adb shell input tap $S1; sleep 1
adb shell input text "Write%sdraft"; adb shell input keyevent 66; sleep 1
adb shell input text "Check%sdraft"; adb shell input keyevent 66; sleep 1
adb shell input keyevent 66; sleep 2
adb exec-out screencap -p > smoke_split_editor.png
AC=$(find_text 'Accept: make these steps'); [ -n "$AC" ] || AC="$((W * 27 / 100)) $((H * 67 / 100))"
adb shell input tap $AC; sleep 3
adb exec-out screencap -p > smoke_split.png
N=$(python3 tests/stripe.py smoke_split.png)
if [ "${N:-0}" -lt 600 ]; then echo "The split parent does not show its family stripe and badge (family-colour pixels: ${N:-0})"; FAIL=1; fi
if [ -z "$(find_once '[^"]*0 of 2 steps finished[^"]*')" ]; then echo "Note: the page text 0 of 2 steps finished was not found in the accessibility tree (it can lag; look at smoke_split.png)"; fi

# The header icon opens the full board; the parent card must be in Doing ("1 / 3").
adb shell input tap $VIEWPOS; sleep 2
adb exec-out screencap -p > smoke_board.png
# the board view shows the two steps in Later, each with the family stripe and badge, and no timer chip
N=$(python3 tests/stripe.py smoke_board.png)
if [ "${N:-0}" -lt 600 ]; then echo "The board does not show the steps with the family colour (family-colour pixels: ${N:-0})"; FAIL=1; fi
if [ -n "$(python3 tests/chip.py smoke_board.png)" ]; then echo "The timer chip is still there after Stop"; FAIL=1; fi
if [ -z "$(find_text '[^"]*1 / 3[^"]*')" ]; then echo "The board does not show 1 / 3 in Doing"; FAIL=1; fi

# Back on Doing: the parent shows its first unfinished step as the action ("Next step"), not a Start of its own.
adb shell input tap $VIEWPOS; sleep 2
adb exec-out screencap -p > smoke_next_step.png
if [ -z "$(find_text '[^"]*Next step: Write draft[^"]*')" ]; then echo "The parent in Doing does not show its next step (Write draft)"; FAIL=1; fi

# Menu, Statistics: the first row (Focus time, Finished, Doing now, Waiting now, Median cycle time) is on the screen.
MENUPOS="$((W * 89 / 100)) $((H * 7 / 100))" # the menu icon, last in the header
adb shell input tap $MENUPOS; sleep 2
SB=$(find_text 'Statistics')
if [ -n "$SB" ]; then adb shell input tap $SB; sleep 3; else echo "The menu has no Statistics entry"; FAIL=1; adb exec-out screencap -p > smoke_menu.png; fi
adb exec-out screencap -p > smoke_stats.png
if [ -z "$(find_text '[^"]*Focus time[^"]*')" ]; then echo "The statistics screen does not show Focus time"; FAIL=1; fi
if [ -z "$(find_once '[^"]*Median cycle time[^"]*')" ]; then echo "Note: Median cycle time was not found in the accessibility tree (look at smoke_stats.png)"; fi
# the sheet is taller than the screen, so its Close at the foot may be out of view: tap the dimmed area above it (the top Close is used when it is found)
CS=$(find_once 'Close statistics'); if [ -n "$CS" ]; then adb shell input tap $CS; else adb shell input tap $((W * 50 / 100)) $((H * 7 / 100)); fi; sleep 2

# Start on the parent acts on its first step: the step moves into Doing above the parent and the focus runs on it (no first-step question for a step).
GO=$(find_text '(Start|Start focus on the next step: Write draft)')
if [ -n "$GO" ]; then
  adb shell input tap $GO; sleep 2
  M2=$(find_text '(10 min|Start focus 10 min)')
  if [ -n "$M2" ]; then
    adb shell input tap $M2; sleep 3
    adb exec-out screencap -p > smoke_step_started.png
    if [ -z "$(find_text 'Write draft[^"]*Open the card')" ]; then echo "The first step did not move into Doing when it was started"; FAIL=1; fi
  else echo "No 10 min choice after Start on the parent"; FAIL=1; fi
else echo "The parent has no Start for its next step"; FAIL=1; fi
adb exec-out screencap -p > smoke_end.png
adb logcat -d > logcat.txt
if grep -q "kanban.*\(stats\|adviser\|timerState\) failed" logcat.txt; then echo "A bridge call failed (see logcat.txt)"; FAIL=1; fi
# only a crash of this app counts (uiautomator itself sometimes dies on the emulator)
if grep -A1 "FATAL EXCEPTION" logcat.txt | grep -q "Process: pl.littlekanban"; then echo "The app crashed"; FAIL=1; fi
[ $FAIL = 0 ] && echo "Smoke test passed"
exit $FAIL
