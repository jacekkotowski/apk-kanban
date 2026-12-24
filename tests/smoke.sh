#!/bin/bash
# Runs inside the emulator job: first the upgrade test (previous release -> this APK), then a clean install of this APK.
# The app opens on the Doing screen: add a card there, start a focus with one tap on "Start 20 min" (no question, no choice),
# check the header chip (hidden on the Doing screen, shown on the board view), stop the focus, answer the quiet "What did you do?" note with "smoke memo"
# and look for it in the Log of the card panel, split the card into two steps, then look at the board view.
# Pictures: smoke.png (the Doing screen at start, empty), smoke_doing.png (one card in Doing),
# smoke_timer.png (a focus running, the chip in the header), smoke_running.png (the Doing card while it runs), smoke_stopped.png (after Stop, with the note),
# smoke_memo.png (the card panel with the Log line and the memo),
# smoke_split_editor.png (the split editor with two steps typed), smoke_split.png (the parent on the Doing screen after the split), smoke_board.png (the full board, with the two steps in Later),
# smoke_next_step.png (back on Doing: the parent shows "Next step: Write draft"), smoke_stats.png (menu, Statistics: the first row), smoke_step_started.png (Start on the parent started its first step, which moved into Doing above it).
# logcat.txt is the log.
# smoke_share.png (the board after sharing "Buy stamps"), smoke_font.png (font size 1.5), smoke_help.png (How it works), smoke_review1.png to smoke_review4.png (the four pages of the weekly review), smoke_dark_doing.png and smoke_dark_stats.png (night mode on), smoke_light_again.png (back to day mode),
# smoke_note.png (the card panel with a note whose heading is folded), smoke_note_open.png (the section unfolded), smoke_quick_add.png (the board after + in the Doing header), smoke_voice.png (a card with two voice notes).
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

# The home-screen widget: placing it needs a launcher and is not automated. Here the provider gets the system's update broadcast (it must not crash the app)
# and, where the image lists providers, it must be among them.
adb logcat -c
adb shell am broadcast -a android.appwidget.action.APPWIDGET_UPDATE -n pl.littlekanban/.NextWidget > /dev/null 2>&1; sleep 3
adb logcat -d > logcat_widget.txt
if grep -E "FATAL EXCEPTION|AndroidRuntime" logcat_widget.txt | grep -qi "littlekanban" || grep -A3 "FATAL EXCEPTION" logcat_widget.txt | grep -q "pl.littlekanban"; then echo "The widget update broadcast crashed the app (see logcat_widget.txt)"; FAIL=1; fi
if grep -q "kanban.*widget .* failed" logcat_widget.txt; then echo "The widget failed to paint (see logcat_widget.txt)"; FAIL=1; fi
WD=$(adb shell dumpsys appwidget 2>/dev/null)
if [ -n "$WD" ]; then
  if echo "$WD" | grep -q "pl.littlekanban/.*NextWidget"; then echo "Widget provider is listed by dumpsys appwidget"; else echo "Note: pl.littlekanban/.NextWidget is not in dumpsys appwidget (the image may list providers differently)"; fi
else echo "Note: dumpsys appwidget gave nothing on this image"; fi

# Start: one tap on "Start 20 min" starts at once (no first-step question, no choice of lengths).
# While a focus runs and its card is on the Doing screen, the header chip is hidden (the time shows once, in the card);
# the chip belongs to the board view, so it is looked for there (smoke_timer.png) and the app then goes back to Doing.
VIEWPOS="$((W * 71 / 100)) $((H * 7 / 100))" # the header icon (Doing <-> board) is at the same place in both views
S=$(find_text '(Start 20 min|Start focus 20 min on Smoke test card)')
if [ -n "$S" ]; then
  adb shell input tap $S; sleep 3
  if [ -n "$(find_once '[^"]*first 10-minute step[^"]*')" ]; then echo "Start still asks for a first step"; FAIL=1; fi
  if true; then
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
      # The quiet note after the focus: "What did you do?" with one optional field. Type a memo, Enter saves it; the Log of the card panel then shows it.
      MI=$(find_text '([^"]* done\. )?What did you do\?') # the question is the label of the field: tapping it puts the cursor there
      if [ -n "$MI" ]; then
        adb shell input tap $MI; sleep 1
        adb shell input text "smoke%smemo"; sleep 1
        show_ui "the note with the memo typed"
        MS=$(find_text '(Save|Save what you did)')
        if [ -n "$MS" ]; then adb shell input tap $MS; else echo "The after-focus note has no Save button on screen"; FAIL=1; adb shell input keyevent 66; fi
        sleep 2
        MC=$(find_text '[^"]*Smoke test card[^"]*Open the card'); [ -n "$MC" ] || MC="$((W * 50 / 100)) $((H * 17 / 100))"
        adb shell input tap $MC; sleep 2
        adb exec-out screencap -p > smoke_memo.png
        if [ -z "$(find_text '[^"]*smoke memo[^"]*')" ]; then echo "The memo typed in the after-focus note is not in the Log of the card panel (see smoke_memo.png)"; FAIL=1; show_ui "card panel after the memo"; fi
        CC=$(find_once 'Close the card'); if [ -n "$CC" ]; then adb shell input tap $CC; else adb shell input tap $((W * 50 / 100)) $((H * 7 / 100)); fi; sleep 2
      else echo "No What did you do? note after Stop"; FAIL=1; fi
    else
      echo "The timer chip did not appear on the board view after starting a focus"; FAIL=1
      adb shell cat /sdcard/ui.xml > smoke_ui.xml
    fi
  fi
else
  echo "The Doing card has no Start 20 min button"; FAIL=1
fi

# Swipe: a fast swipe right (120 ms) on the Doing card finishes it (the bar says "Finished", the card has left Doing); Undo brings it back.
# One screen dump after the swipe answers both questions, because the bar lasts only 4 s; Undo is then tapped at once (its place from the dump, else by position).
C=$(find_text '[^"]*Smoke test card[^"]*Open the card'); [ -n "$C" ] || C="$((W * 50 / 100)) $((H * 17 / 100))"
CY=${C#* }
adb shell input swipe $((W * 15 / 100)) $CY $((W * 85 / 100)) $CY 120; sleep 1
adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
UI=$(adb shell cat /sdcard/ui.xml | sed 's/></>\n</g')
UN=$(echo "$UI" | grep -E '(text|content-desc)="Undo the last change"' | head -1 | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | awk '{ printf "%d %d", ($1+$3)/2, ($2+$4)/2 }')
[ -n "$UN" ] || UN="$((W * 88 / 100)) $((H * 83 / 100))" # above To-do and Say it
adb shell input tap $UN
adb exec-out screencap -p > smoke_swiped.png
if echo "$UI" | grep -q 'Smoke test card[^"]*Open the card'; then echo "A fast swipe right on the Doing card did not finish it (see smoke_swiped.png)"; FAIL=1; fi
if ! echo "$UI" | grep -q '[="]Finished"'; then echo "Note: the bar text Finished was not found after the swipe (the accessibility tree can lag; see smoke_swiped.png)"; fi
sleep 2
if [ -z "$(find_text '[^"]*Smoke test card[^"]*Open the card')" ]; then echo "Undo after the swipe did not bring the card back"; FAIL=1; fi
adb exec-out screencap -p > smoke_undone.png

# A move into Waiting asks "What is it waiting on?" and offers Split into steps (this card has no steps yet). One dump holds the note and the Undo bar; Undo brings the card back to Doing.
C=$(find_text '[^"]*Smoke test card[^"]*Open the card'); [ -n "$C" ] || C="$((W * 50 / 100)) $((H * 17 / 100))"
adb shell input tap $C; sleep 2
MO=$(find_text 'More actions'); [ -n "$MO" ] || MO="$((W * 81 / 100)) $((H * 83 / 100))"
adb shell input tap $MO; sleep 2
adb shell input swipe $((W * 50 / 100)) $((H * 85 / 100)) $((W * 50 / 100)) $((H * 40 / 100)) 300; sleep 1 # the buttons of More are below the fold
WT=$(find_text 'Move to Waiting'); [ -n "$WT" ] || WT="$((W * 75 / 100)) $((H * 66 / 100))"
adb shell input tap $WT; sleep 1
adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
UI=$(adb shell cat /sdcard/ui.xml | sed 's/></>\n</g')
adb exec-out screencap -p > smoke_waiting_note.png
if ! echo "$UI" | grep -q 'Split into steps'; then echo "The Waiting note has no Split into steps (see smoke_waiting_note.png)"; FAIL=1; show_ui "Waiting note"; fi
UN=$(echo "$UI" | grep -E '(text|content-desc)="Undo the last change"' | head -1 | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | awk '{ printf "%d %d", ($1+$3)/2, ($2+$4)/2 }')
[ -n "$UN" ] || UN="$((W * 88 / 100)) $((H * 83 / 100))" # above To-do and Say it
adb shell input tap $UN; sleep 2
NN=$(find_once 'Not now: do not ask about this card again'); [ -z "$NN" ] || adb shell input tap $NN
sleep 1
if [ -z "$(find_text '[^"]*Smoke test card[^"]*Open the card')" ]; then echo "Undo after the move to Waiting did not bring the card back to Doing"; FAIL=1; fi

show_ui "before the split"
# Split the card into two steps: tap the card, More, Split into steps, type two steps (Enter moves to the next row, Enter in the last row closes the keyboard), Accept.
# Each step is looked for by name, else by its place on the 320 by 640 screen. smoke_split.png: the Doing screen with the parent (a stripe and a badge in the family colour, "0/2").
C=$(find_text '[^"]*Smoke test card[^"]*Open the card')
[ -n "$C" ] || C="$((W * 50 / 100)) $((H * 17 / 100))"
adb shell input tap $C; sleep 2
MO=$(find_text 'More actions'); [ -n "$MO" ] || MO="$((W * 81 / 100)) $((H * 83 / 100))"
adb shell input tap $MO; sleep 2
adb shell input swipe $((W * 50 / 100)) $((H * 85 / 100)) $((W * 50 / 100)) $((H * 40 / 100)) 300; sleep 1 # the card panel has grown (Log, Other length): scroll it so that the buttons of More are on screen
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

# Share to Little Kanban: plain text from another app becomes a card at the top of Later (ShareActivity shows no screen). The board view must show it.
adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '"Buy stamps"' -n pl.littlekanban/.ShareActivity > /dev/null 2>&1
sleep 4
adb shell input tap $VIEWPOS; sleep 2 # the board view
adb exec-out screencap -p > smoke_share.png
if [ -z "$(find_text '[^"]*Buy stamps[^"]*')" ]; then echo "The shared text did not become a card in Later (see smoke_share.png)"; FAIL=1; fi
adb shell input tap $VIEWPOS; sleep 2 # back to Doing

# The to-do with no fuss (PLAN.md 15, 17): "To-do" at the bottom of Doing opens a sheet with its field focused; Enter saves to the top of Later.
# "by tomorrow" in the words is its deadline: the card is then also in the rows at the top of Doing (smoke_due.png).
AP=$(find_text 'To-do: add to Later')
if [ -n "$AP" ]; then
  adb shell input tap $AP; sleep 2
  CT=$(find_once 'What is there to do.'); [ -n "$CT" ] && adb shell input tap $CT && sleep 1 # the sheet focuses its field itself; the label is tapped too in case the key events miss it
  adb shell input text "Pay%sthe%sgas%sbill%sby%stomorrow"; adb shell input keyevent 66; sleep 3
  adb shell input tap $VIEWPOS; sleep 2 # the board view
  adb exec-out screencap -p > smoke_quick_add.png
  if [ -z "$(find_text '[^"]*Pay the gas bill[^"]*')" ]; then echo "The to-do from + in the Doing header is not in Later (see smoke_quick_add.png)"; FAIL=1; show_ui "board after the quick add"; fi
  adb shell input tap $VIEWPOS; sleep 2 # back to Doing
  adb exec-out screencap -p > smoke_due.png
  if [ -n "$(find_text 'Pay the gas bill by tomorrow, due tomorrow. Open the card')" ]; then echo "The spoken day is the deadline: due tomorrow, at the top of Doing"; else echo "The deadline is not at the top of Doing (see smoke_due.png)"; FAIL=1; show_ui "Doing with a deadline"; fi
else echo "Doing has no To-do button"; FAIL=1; show_ui "Doing"; fi

# A voice note (PLAN.md 15, 17): one tap on 🎤 Say it, 3 s from the emulator's microphone (silence), Stop. The emulator has no speech
# recognizer, so the card is "Voice note HH:MM" in Later; its panel plays the DRED sound back. Checks: no crash, the card, Play (smoke_voice.png).
adb shell pm grant pl.littlekanban android.permission.RECORD_AUDIO
adb logcat -c
MB=$(find_text 'Say it: record a voice note')
if [ -n "$MB" ]; then
    adb shell input tap $MB; sleep 2
    # Stop if it is still recording; the emulator runs with -noaudio and its silent microphone may already have ended the note by the
    # "nothing said in 8 s" rule (its reads need not keep real time), which saves it too. Either way the card must be in Later.
    SB2=$(find_once 'Stop and save the voice note'); if [ -n "$SB2" ]; then adb shell input tap $SB2; else echo "Note: the voice note had stopped by itself before Stop"; fi
    sleep 6
    adb shell input tap $VIEWPOS; sleep 2 # the board view
    VN=$(find_text '[^"]*Voice note [0-9][0-9]:[0-9][0-9][^"]*Open the card')
    if [ -n "$VN" ]; then
      adb shell input tap $VN; sleep 2
      PB=$(find_text 'Play voice note[^"]*')
      if [ -n "$PB" ]; then adb shell input tap $PB; sleep 4; else echo "The voice note card has no Play"; FAIL=1; show_ui "voice note card"; fi
      # a second voice note, on this card (🎤 beside its note, PLAN.md 16): the card then has two recordings
      MC=$(find_text 'Record a voice note on this card')
      if [ -n "$MC" ]; then
        adb shell input tap $MC; sleep 2
        SB3=$(find_once 'Stop and save the voice note'); [ -n "$SB3" ] && adb shell input tap $SB3
        sleep 6
        adb shell uiautomator dump /sdcard/ui2.xml >/dev/null 2>&1; NP=$(adb shell cat /sdcard/ui2.xml | grep -oE '"(Play|Stop the) voice note[^"]*"' | wc -l)
        if [ "$NP" -ge 2 ]; then echo "A second voice note on the card: $NP recordings"; else echo "The voice note on the card was not kept ($NP recordings)"; FAIL=1; show_ui "after a voice note on the card"; fi
      else echo "The card has no Record a voice note on this card"; FAIL=1; show_ui "voice note card"; fi
      adb exec-out screencap -p > smoke_voice.png
      adb shell input keyevent 111; sleep 2 # closes the card
    else echo "The voice note did not become a card in Later"; FAIL=1; show_ui "board after the voice note"; fi
    adb shell input tap $VIEWPOS; sleep 2 # back to Doing
else echo "Doing has no Say it (is libdred.so in the APK for x86_64?)"; FAIL=1; show_ui "Doing"; fi
adb logcat -d > logcat_voice.txt
if grep -A3 "FATAL EXCEPTION" logcat_voice.txt | grep -q "pl.littlekanban"; then echo "The voice note crashed the app (see logcat_voice.txt)"; FAIL=1; grep -A12 "FATAL EXCEPTION" logcat_voice.txt | head -30; fi
grep -E "kanban.*voice|libdred|UnsatisfiedLink" logcat_voice.txt | head -10

# Menu, Statistics: the first row (Focus time, Finished, Doing now, Waiting now, Typical time to finish) is on the screen.
MENUPOS="$((W * 89 / 100)) $((H * 7 / 100))" # the menu icon, last in the header
adb shell input tap $MENUPOS; sleep 2
SB=$(find_text 'Statistics')
if [ -n "$SB" ]; then adb shell input tap $SB; sleep 3; else echo "The menu has no Statistics entry"; FAIL=1; adb exec-out screencap -p > smoke_menu.png; fi
adb exec-out screencap -p > smoke_stats.png
if [ -z "$(find_text '[^"]*Focus time[^"]*')" ]; then echo "The statistics screen does not show Focus time"; FAIL=1; fi
if [ -z "$(find_once '[^"]*Typical time to finish[^"]*')" ]; then echo "Note: Typical time to finish was not found in the accessibility tree (look at smoke_stats.png)"; fi
# the sheet is taller than the screen, so its Close at the foot may be out of view: tap the dimmed area above it (the top Close is used when it is found)
CS=$(find_once 'Close statistics'); if [ -n "$CS" ]; then adb shell input tap $CS; else adb shell input tap $((W * 50 / 100)) $((H * 7 / 100)); fi; sleep 2

# Start on the parent acts on its first step: one tap starts it, the step moves into Doing above the parent and the focus runs on it.
GO=$(find_text '(Start 20 min|Start focus 20 min on the next step: Write draft)')
if [ -n "$GO" ]; then
  adb shell input tap $GO; sleep 3
  adb exec-out screencap -p > smoke_step_started.png
  if [ -z "$(find_text '[^"]*Write draft[^"]*Open the card')" ]; then echo "The first step did not move into Doing when it was started"; FAIL=1; fi
else echo "The parent has no Start for its next step"; FAIL=1; fi
adb exec-out screencap -p > smoke_end.png

# The phone's font size: the text zoom is the pinch density times the font scale (smoke_font.png, 1.5 times; look at it: the text is larger and nothing is cut off).
adb shell settings put system font_scale 1.5; sleep 4
adb exec-out screencap -p > smoke_font.png
adb shell settings put system font_scale 1.0; sleep 3

# Menu, How it works: one short screen (smoke_help.png), closed again.
adb shell input tap $MENUPOS; sleep 2
HB=$(find_text 'How it works')
if [ -n "$HB" ]; then
  adb shell input tap $HB; sleep 3
  adb exec-out screencap -p > smoke_help.png
  if [ -z "$(find_once '[^"]*Nothing leaves the phone[^"]*')" ]; then echo "Note: the How it works text was not found in the accessibility tree (look at smoke_help.png)"; fi
  CH2=$(find_once 'Close How it works'); if [ -n "$CH2" ]; then adb shell input tap $CH2; else adb shell input tap $((W * 50 / 100)) $((H * 7 / 100)); fi; sleep 2
else echo "The menu has no How it works entry"; FAIL=1; adb exec-out screencap -p > smoke_menu.png; fi

# Menu, Weekly review: the four pages (smoke_review1.png to smoke_review4.png), closed again. Look at them: nothing cut off, readable.
adb shell input tap $MENUPOS; sleep 2
RB=$(find_text 'Weekly review')
if [ -n "$RB" ]; then
  adb shell input tap $RB; sleep 3
  for N in 1 2 3 4; do
    adb exec-out screencap -p > smoke_review$N.png
    if [ $N = 1 ] && [ -z "$(find_once '[^"]*1 of 4[^"]*')" ]; then echo "Note: the review page count was not found in the accessibility tree (look at smoke_review1.png)"; fi
    if [ $N -lt 4 ]; then
      NX=$(find_once 'Next page'); if [ -n "$NX" ]; then adb shell input tap $NX; else echo "The weekly review has no Next button on page $N"; FAIL=1; break; fi; sleep 2
    fi
  done
  CR=$(find_once 'Close the weekly review'); if [ -n "$CR" ]; then adb shell input tap $CR; else adb shell input tap $((W * 50 / 100)) $((H * 7 / 100)); fi; sleep 2
else echo "The menu has no Weekly review entry"; FAIL=1; adb exec-out screencap -p > smoke_menu_review.png; fi

# Dark theme: the Doing screen and Statistics (smoke_dark_doing.png, smoke_dark_stats.png). The page background must be the dark one and the family stripe the dark colour.
adb shell cmd uimode night yes; sleep 5
adb exec-out screencap -p > smoke_dark_doing.png
D=$(python3 tests/dark.py smoke_dark_doing.png dark)
if [ "${D:-0}" -lt 25 ]; then echo "The Doing screen is not dark after switching the phone to night mode (dark background share: ${D:-0} %)"; FAIL=1; fi
N=$(python3 tests/stripe.py smoke_dark_doing.png)
if [ "${N:-0}" -lt 400 ]; then echo "The dark Doing screen does not show the family stripe and badge (family-colour pixels: ${N:-0})"; FAIL=1; fi
adb shell input tap $MENUPOS; sleep 2
SB2=$(find_text 'Statistics')
if [ -n "$SB2" ]; then adb shell input tap $SB2; sleep 3; else echo "The menu has no Statistics entry in the dark theme"; FAIL=1; fi
adb exec-out screencap -p > smoke_dark_stats.png
D2=$(python3 tests/dark.py smoke_dark_stats.png dark)
if [ "${D2:-0}" -lt 25 ]; then echo "The statistics screen is not dark in night mode (dark background share: ${D2:-0} %)"; FAIL=1; fi
CS2=$(find_once 'Close statistics'); if [ -n "$CS2" ]; then adb shell input tap $CS2; else adb shell input tap $((W * 50 / 100)) $((H * 7 / 100)); fi; sleep 2
adb shell cmd uimode night no; sleep 4
adb exec-out screencap -p > smoke_light_again.png
L=$(python3 tests/dark.py smoke_light_again.png light)
if [ "${L:-0}" -lt 25 ]; then echo "The Doing screen is not light again after leaving night mode (light background share: ${L:-0} %)"; FAIL=1; fi

# The card note in Markdown (PLAN.md 13): type a heading and a line into the note of Smoke test card, close the panel, open it again.
# The heading is a folded section (smoke_note.png: its name shows, the line under it does not); a tap unfolds it (smoke_note_open.png).
# The parent is matched by its own label ("#2, Smoke test card, in Doing"): its steps carry the family name "Smoke test card" too.
# An empty field is not in the screen dump, so the note is reached from the keyboard: the panel takes the focus when it opens,
# and Tab goes to the title, Close, the first step, Deadline, then the note (the panel's order).
PARENT='#[0-9]*, Smoke test card, in [^"]*Open the card'
# Closing with the keyboard open: its Close button is then behind the keyboard and a tap at the top can land in the tall panel,
# so Escape closes it (the page's own key for the top sheet; the panel saves on close); Close or the top tap only if it is still open.
close_card() {
  adb shell input keyevent 111; sleep 2
  if [ -n "$(find_once 'Close the card')" ]; then
    CC=$(find_once 'Close the card'); if [ -n "$CC" ]; then adb shell input tap $CC; else adb shell input tap $((W * 50 / 100)) $((H * 7 / 100)); fi; sleep 2
  fi
}
NC=$(find_text "$PARENT")
if [ -n "$NC" ]; then
  adb shell input tap $NC; sleep 2
  for i in 1 2 3 4 5; do adb shell input keyevent 61; done; sleep 1
  adb shell input text "'#%sSmoke%snotes'"; adb shell input keyevent 66; adb shell input text "folded%sline"; sleep 1
  close_card
  if [ -n "$(find_once 'Close the card')" ]; then echo "The card panel did not close after typing the note"; FAIL=1; show_ui "card panel after typing the note"; fi
  NC=$(find_text "$PARENT"); [ -n "$NC" ] && adb shell input tap $NC; sleep 2
  adb exec-out screencap -p > smoke_note.png
  NS=$(find_text '[^"]*Smoke notes[^"]*')
  if [ -z "$NS" ]; then echo "The note's heading is not shown after reopening the card (see smoke_note.png)"; FAIL=1; show_ui "card panel with the note"
  else
    if [ -n "$(find_once '[^"]*folded line[^"]*')" ]; then echo "The line under the note's heading shows although its section should start folded (see smoke_note.png)"; FAIL=1; fi
    if [ -z "$(find_once 'Edit note')" ]; then echo "The formatted note has no Edit note button"; FAIL=1; show_ui "card panel with the note"; fi
    adb shell input tap $NS; sleep 2
    adb exec-out screencap -p > smoke_note_open.png
    if [ -z "$(find_text '[^"]*folded line[^"]*')" ]; then echo "A tap on the note's heading did not unfold its section (see smoke_note_open.png)"; FAIL=1; fi
  fi
  close_card
else echo "Smoke test card is not on the Doing screen for the note step"; FAIL=1; show_ui "Doing before the note step"; fi

adb logcat -d > logcat.txt
# the page's own errors: the WebView writes console messages to logcat as CONSOLE; an uncaught error or an error message there is a fault
if grep "CONSOLE" logcat.txt | grep -qi "uncaught\|error"; then echo "The page wrote an error to the console (see logcat.txt)"; grep "CONSOLE" logcat.txt | grep -i "uncaught\|error" | head -5; FAIL=1; fi
if grep -q "kanban.*\(stats\|adviser\|timerState\|reviewData\) failed" logcat.txt; then echo "A bridge call failed (see logcat.txt)"; FAIL=1; fi
# only a crash of this app counts (uiautomator itself sometimes dies on the emulator)
if grep -A1 "FATAL EXCEPTION" logcat.txt | grep -q "Process: pl.littlekanban"; then echo "The app crashed"; FAIL=1; fi
[ $FAIL = 0 ] && echo "Smoke test passed"
exit $FAIL
