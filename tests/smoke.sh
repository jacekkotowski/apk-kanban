#!/bin/bash
# Runs inside the emulator job: first the upgrade test (previous release -> this APK), then a clean install of this APK.
# The app opens on an empty Doing: To-do writes a card, a tap brings it to Doing, one tap on "Start 20 min" starts (no question). While it runs only
# that card is on the screen; its alarm must be exact; the board shows the chip; the phone's Back goes from the board to Doing. After more than a minute: Stop,
# "What did you do?" with "smoke memo", which must be in the card's Log. Then swipe, Waiting, the split into two steps, the board, sharing, a deadline,
# voice notes, statistics, the large font, help, the review, the dark theme, Back out of the app, and a note in Markdown.
# BELL=true (a manual run with "bell" ticked) also waits for the end of a 5 minute break with the phone asleep and prints how late it rang.
# Pictures, in this order: smoke.png (empty Doing), smoke_doing.png (one card), smoke_running.png (the focus), smoke_timer.png (the board with the chip),
# smoke_stopped.png (the end of the focus), smoke_memo.png (the card with its Log open), smoke_swiped.png, smoke_undone.png, smoke_waiting_note.png,
# smoke_split_editor.png, smoke_split.png (Doing with the parent), smoke_board.png (the two steps in Later), smoke_next_step.png, smoke_share.png,
# smoke_quick_add.png, smoke_due.png (due tomorrow, on Doing), smoke_long.png (the widget microphone, a long note), smoke_voice.png (a card with two voice notes), smoke_stats.png,
# smoke_step_started.png (the focus on the first step), smoke_font.png (the same at font size 1.5), smoke_help.png, smoke_review1.png to smoke_review4.png,
# smoke_dark_focus.png, smoke_dark_doing.png, smoke_dark_stats.png, smoke_light_again.png, smoke_note.png (a folded heading), smoke_note_open.png.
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

# The two header buttons keep their places in every view; the first is found by its name once.
VIEWPOS=$(find_text 'Show the full board'); [ -n "$VIEWPOS" ] || VIEWPOS="$((W * 64 / 100)) $((H * 7 / 100))"
MENUPOS="$((W * 89 / 100)) $((H * 7 / 100))"

# To-do at the bottom of Doing opens its sheet with the field focused (the label is tapped too in case the key events miss it); Enter saves to the top of Later.
todo() {
  AP=$(find_text 'To-do: add to Later'); [ -n "$AP" ] || { echo "Doing has no To-do button"; FAIL=1; show_ui "Doing"; return; }
  adb shell input tap $AP; sleep 2
  CT=$(find_once 'What is there to do.'); [ -n "$CT" ] && adb shell input tap $CT && sleep 1
  adb shell input text "$1"; adb shell input keyevent 66; sleep 3
}

# The app opens on Doing, which is empty on a clean install: a to-do goes to Later, and Doing offers it.
if [ -z "$(find_text 'Pick one thing to do')" ]; then echo "The app does not open on the empty Doing screen"; FAIL=1; fi
todo "Smoke%stest%scard"
PK=$(find_text 'Do this now: Smoke test card')
if [ -n "$PK" ]; then adb shell input tap $PK; sleep 2; else echo "The first to-do is not offered on the empty Doing screen"; FAIL=1; show_ui "Doing after the first to-do"; fi
Q=$(find_text '[^"]*Smoke test card[^"]*Open the card')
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

# Only when asked for (BELL=true): the end of a 5 minute break with the phone asleep. The screen is off and Doze is forced, so an alarm that is not
# exact would wait. The focus timer sets its alarm with the same call (TimerAlarm.set).
bell() {
  adb shell input tap $1; B0=$(adb shell date +%s | tr -d '\r'); sleep 2
  adb exec-out screencap -p > smoke_break.png
  adb shell dumpsys battery unplug; adb shell input keyevent 223; sleep 2
  adb shell dumpsys deviceidle enable all; adb shell dumpsys deviceidle force-idle deep # the emulator's Android has deep sleep (Doze) switched off
  D0=$(adb shell dumpsys deviceidle get deep | tr -d '\r')
  RANG=""; LEFT=600
  while [ -z "$RANG" ] && [ $LEFT -gt 0 ]; do
    if adb shell dumpsys notification --noredact | grep -q "Break over"; then RANG=1; else sleep 2; fi
    NOW=$(adb shell date +%s | tr -d '\r'); LEFT=$((B0 + 600 - NOW))
  done
  D1=$(adb shell dumpsys deviceidle get deep | tr -d '\r')
  if [ -n "$RANG" ]; then echo "BELL: the break's end was announced $((NOW - B0 - 300)) s after its time (looked every 2 to 3 s), screen off, deep sleep: $D0 at the start, $D1 at the end"; else echo "BELL: no announcement 5 minutes after the end of the break"; FAIL=1; fi
  adb shell dumpsys deviceidle unforce > /dev/null; adb shell dumpsys deviceidle disable all > /dev/null; adb shell dumpsys battery reset; adb shell input keyevent 224; sleep 1; adb shell wm dismiss-keyguard; sleep 3
}

# Start: one tap on "Start 20 min" starts at once, and only this card stays on the screen, without the header chip (the chip belongs to the board view).
S=$(find_text '(Start 20 min|Start focus 20 min on Smoke test card)')
if [ -n "$S" ]; then
  adb shell input tap $S; T0=$(date +%s); sleep 3
  adb exec-out screencap -p > smoke_running.png
  if [ -z "$(find_text 'Stop focus and log the time')" ]; then echo "The focus does not show its card with Stop"; FAIL=1; show_ui "a running focus"; fi
  if [ -n "$(python3 tests/chip.py smoke_running.png)" ]; then echo "The header chip shows on the Doing screen while the focus is on it"; FAIL=1; fi
  # The bell of the 20 minutes: an exact alarm has no window to be late in.
  AL=$(adb shell dumpsys alarm | tr -d '\r' | grep -A2 'tag=.*pl.littlekanban/.TimerAlarm' | grep 'window=')
  if echo "$AL" | grep -q 'window=0 '; then echo "The timer's alarm is exact:$AL"; else echo "The timer's alarm is not exact, it may ring late:$AL"; FAIL=1; adb shell dumpsys alarm | grep -A3 "littlekanban" | head -20; fi
  adb shell input tap $VIEWPOS; sleep 2 # the board view
  # The page's accessibility tree can lag behind it, so the chip is looked for in the screenshot (tests/chip.py).
  CH=""
  for i in 1 2 3 4 5; do
    adb exec-out screencap -p > smoke_timer.png
    CH=$(python3 tests/chip.py smoke_timer.png); [ -n "$CH" ] && break
    sleep 3
  done
  if [ -z "$CH" ]; then echo "The timer chip did not appear on the board view after starting a focus"; FAIL=1; adb shell cat /sdcard/ui.xml > smoke_ui.xml; fi
  adb shell input keyevent 4; sleep 2 # the phone's Back: from the board to Doing, the app stays
  if [ -z "$(find_text 'Stop focus and log the time')" ]; then echo "Back on the board did not bring Doing back"; FAIL=1; show_ui "after Back on the board"; adb shell am start -n pl.littlekanban/.MainActivity > /dev/null; sleep 4; fi
  while [ $(($(date +%s) - T0)) -lt 70 ]; do sleep 3; done # a focus of a minute or more is asked about; a shorter one was a slip
  ST=$(find_text 'Stop focus and log the time'); [ -n "$ST" ] || ST="$((W * 73 / 100)) $((H * 69 / 100))"
  adb shell input tap $ST; sleep 2
  adb exec-out screencap -p > smoke_stopped.png
  # The end of the focus on the same card: "What did you do?" is one optional field; Enter keeps the words. The Log of the card then shows them.
  MI=$(find_text 'What did you do\?') # the question is the label of the field: tapping it puts the cursor there
  if [ -n "$MI" ]; then
    adb shell input tap $MI; sleep 1
    adb shell input text "smoke%smemo"; adb shell input keyevent 66; sleep 2
    BK=$(find_text 'Break 5 min')
    if [ "$BELL" = true ] && [ -n "$BK" ]; then bell "$BK"
    else
      BD=$(find_text 'Back to Doing'); if [ -n "$BD" ]; then adb shell input tap $BD; sleep 2; else echo "The end of the focus has no Back to Doing"; FAIL=1; show_ui "the end of the focus"; fi
    fi
    MC=$(find_text '[^"]*Smoke test card[^"]*Open the card'); [ -n "$MC" ] || MC="$((W * 50 / 100)) $((H * 17 / 100))"
    adb shell input tap $MC; sleep 2
    LG=$(find_text 'Log · [^"]*'); [ -n "$LG" ] || LG="$((W * 30 / 100)) $((H * 94 / 100))"
    adb shell input tap $LG; sleep 2 # the log is one folded line
    adb exec-out screencap -p > smoke_memo.png
    if [ -z "$(find_text '[^"]*smoke memo[^"]*')" ]; then echo "The words typed at the end of the focus are not in the Log of the card (see smoke_memo.png)"; FAIL=1; show_ui "the card after the memo"; fi
    adb shell input keyevent 4; sleep 2 # the phone's Back closes the card, and the app stays
    if [ -z "$(find_text 'Show the full board')" ]; then echo "Back did not close the card, or it left the app"; FAIL=1; show_ui "after Back on a card"; adb shell am start -n pl.littlekanban/.MainActivity > /dev/null; sleep 4; fi
  else echo "No What did you do? after a focus of more than a minute"; FAIL=1; show_ui "after Stop"; fi
else
  echo "The Doing card has no Start 20 min button"; FAIL=1
fi

# Swipe: a fast swipe right (120 ms) on the Doing card finishes it (the bar says "Finished", the card has left Doing); Undo brings it back.
# One screen dump after the swipe answers both questions, because the bar lasts only 8 s; Undo is then tapped at once (its place from the dump, else by position).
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
# Each button is looked for by name, else by its place on the 320 by 640 screen. smoke_split.png: the Doing screen with the parent (a stripe and a badge in the family colour, "0/2").
C=$(find_text '[^"]*Smoke test card[^"]*Open the card')
[ -n "$C" ] || C="$((W * 50 / 100)) $((H * 17 / 100))"
adb shell input tap $C; sleep 2
MO=$(find_text 'More actions'); [ -n "$MO" ] || MO="$((W * 81 / 100)) $((H * 83 / 100))"
adb shell input tap $MO; sleep 2
adb shell input swipe $((W * 50 / 100)) $((H * 85 / 100)) $((W * 50 / 100)) $((H * 40 / 100)) 300; sleep 1 # scroll the card so that the buttons of More are on screen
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

# Board in the header opens the full board; the parent card must be in Doing ("1 / 3").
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

# "by tomorrow" in the words of a to-do is its deadline: the card is in Later and, from the day before, also on Doing (smoke_due.png).
todo "Pay%sthe%sgas%sbill%sby%stomorrow"
adb shell input tap $VIEWPOS; sleep 2 # the board view
adb exec-out screencap -p > smoke_quick_add.png
if [ -z "$(find_text '[^"]*Pay the gas bill[^"]*')" ]; then echo "The to-do is not in Later (see smoke_quick_add.png)"; FAIL=1; show_ui "board after the to-do"; fi
adb shell input tap $VIEWPOS; sleep 2 # back to Doing
adb exec-out screencap -p > smoke_due.png
if [ -n "$(find_text 'Pay the gas bill by tomorrow, due tomorrow. Open the card')" ]; then echo "The day in the words is the deadline: due tomorrow, and on Doing"; else echo "The deadline is not on Doing (see smoke_due.png)"; FAIL=1; show_ui "Doing with a deadline"; fi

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
    # it may stop by itself between the look and the tap; the tap then opened the card behind the question
    if [ -n "$(find_once 'Close the card')" ]; then echo "Note: the voice note stopped by itself during the tap"; adb shell input keyevent 111; sleep 2; fi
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
      # sharing (PLAN.md 21): the card's words, then a recording as a file, each opens Android's share sheet; Back returns to the card
      for what in 'Share this card with another app' 'Share the recording of [^"]*'; do
        SP=$(find_text "$what")
        if [ -n "$SP" ]; then
          adb shell input tap $SP; sleep 5
          if adb shell dumpsys activity activities | grep -E 'ResumedActivity' | grep -qi 'chooser'; then echo "Share opens the share sheet: $what"; else echo "No share sheet after: $what"; FAIL=1; show_ui "share"; adb shell dumpsys activity activities | grep -E 'ResumedActivity'; fi
          adb exec-out screencap -p > smoke_share.png
          adb shell input keyevent 4; sleep 2
        else echo "The card has no: $what"; FAIL=1; show_ui "voice note card"; fi
      done
      adb shell input keyevent 111; sleep 2 # closes the card
    else echo "The voice note did not become a card in Later"; FAIL=1; show_ui "board after the voice note"; fi
    adb shell input tap $VIEWPOS; sleep 2 # back to Doing
else echo "Doing has no Say it (is libdred.so in the APK for x86_64?)"; FAIL=1; show_ui "Doing"; fi
# The widget's 🎤 (VoiceActivity) and its Long note (PLAN.md 19). It is not exported, so only root can open it here, as the widget's own tap would.
adb root > /dev/null 2>&1; sleep 3; adb wait-for-device
if [ "$(adb shell id -u | tr -d '\r')" = 0 ]; then
  # the shared recording: a whole .m4a (its index, the moov box, is written last)
  adb shell 'cat /data/data/pl.littlekanban/cache/share/*.m4a' > shared.m4a 2>/dev/null
  if grep -qa ftyp shared.m4a && grep -qa moov shared.m4a && grep -qa mp4a shared.m4a; then echo "The shared recording is an .m4a of $(wc -c < shared.m4a) bytes"; else echo "The shared recording is not a whole .m4a ($(wc -c < shared.m4a) bytes)"; FAIL=1; fi
  command -v ffprobe > /dev/null && ffprobe -v error -show_entries stream=codec_name,sample_rate,channels,duration -of compact shared.m4a
  # silence closes the window after 8 s, and a slow emulator may need longer to look at it: up to three tries
  for try in 1 2 3; do
    adb shell am start -n pl.littlekanban/.VoiceActivity --el part 8000 --es say 'Hello_from_the_meeting' > /dev/null 2>&1; sleep 1
    LB=$(find_once 'Long note: keep listening when I pause'); [ -n "$LB" ] && break
    echo "Note: the microphone window was not seen (try $try)"; sleep 8
  done
  if [ -n "$LB" ]; then
    adb shell input tap $LB; sleep 1
    if [ -n "$(find_text 'Long note. You can lock[^"]*')" ]; then echo "The widget's microphone has a long note"; else echo "Long note did not start"; FAIL=1; show_ui "long note"; fi
    adb exec-out screencap -p > smoke_long.png
    # locked for half a minute (a short note ends by itself after 8 s of silence); a part every 8 s is saved meanwhile
    # (each holds only the sound kept: the emulator's microphone is silent and a long note leaves silences out, PLAN.md 24)
    adb shell input keyevent 223; sleep 30
    if adb shell dumpsys activity services pl.littlekanban | grep -q 'isForeground=true'; then echo "The long note goes on with the phone locked"; else echo "The long note's service is not in the foreground"; FAIL=1; adb shell dumpsys activity services pl.littlekanban | head -30; fi
    if adb shell dumpsys notification --noredact | grep -q 'Recording a long note'; then echo "Its notification is shown"; else echo "The long note has no notification"; FAIL=1; fi
    adb shell input keyevent 224; adb shell wm dismiss-keyguard; sleep 2
    adb shell am start -n pl.littlekanban/.VoiceActivity > /dev/null 2>&1; sleep 2
    adb exec-out screencap -p > smoke_long_again.png
    LS=$(find_once 'Stop and save to Later')
    if [ -n "$LS" ]; then echo "Its window opens again with Stop"; adb shell input tap $LS; sleep 5; else echo "The long note ended by itself in silence"; FAIL=1; show_ui "long note after the lock"; fi
    adb pull /data/data/pl.littlekanban/databases ./smokedb > /dev/null 2>&1
    PARTS=$(python3 -c "
import sqlite3,glob,sys
f=[x for x in glob.glob('smokedb/**/*',recursive=True) if x.endswith('.db')][0]
n=[r[0] for r in sqlite3.connect(f).execute(\"select note from cards where title like 'Long note %'\")]
print('note:',repr(n[:1]),file=sys.stderr)
print(max([r[0] for r in sqlite3.connect(f).execute('select count(*) from voice_notes where ms>=1000 group by card_id')]+[0]))"); rm -rf smokedb
    MD=$(adb shell "cat /sdcard/Documents/Little\ Kanban/*.md" 2>/dev/null)
    if echo "$MD" | grep -q "^# Long note" && echo "$MD" | grep -q "^## [0-9][0-9]:[0-9][0-9]" && echo "$MD" | grep -q Hello_from; then echo "The words are in an .md file in Documents/Little Kanban"; else echo "No .md file with the words: $MD"; FAIL=1; fi
    if [ "${PARTS:-0}" -ge 2 ]; then echo "The long note was saved in $PARTS parts"; else echo "The long note has ${PARTS:-no} parts"; FAIL=1; fi
    if [ -n "$(find_once 'Stop and save to Later')" ]; then echo "The long note's window did not close after Stop"; FAIL=1; fi
    adb shell am start -n pl.littlekanban/.MainActivity > /dev/null 2>&1; sleep 2
    adb shell input tap $VIEWPOS; sleep 2
    NV=$(adb shell uiautomator dump /sdcard/ui3.xml > /dev/null 2>&1; adb shell cat /sdcard/ui3.xml | grep -oE '"[^"]*(Voice|Long) note [^"]*[0-9][0-9]:[0-9][0-9][^"]*Open the card"' | wc -l)
    if [ "$NV" -ge 2 ]; then echo "The long note is a card in Later"; else echo "The long note did not become a card ($NV voice cards)"; FAIL=1; show_ui "board after the long note"; fi
    adb shell input tap $VIEWPOS; sleep 2
  else echo "The widget's microphone window has no Long note"; FAIL=1; show_ui "VoiceActivity"; fi
else echo "Note: no root on this emulator, so the widget's microphone was not opened"; fi
adb logcat -d > logcat_voice.txt
if grep -A3 "FATAL EXCEPTION" logcat_voice.txt | grep -q "pl.littlekanban"; then echo "The voice note crashed the app (see logcat_voice.txt)"; FAIL=1; grep -A12 "FATAL EXCEPTION" logcat_voice.txt | head -30; fi
grep -E "kanban.*voice|libdred|UnsatisfiedLink" logcat_voice.txt | head -10

# Menu, Statistics: the first row (Focus time, Finished, Doing now, Waiting now, Typical time to finish) is on the screen.
adb shell input tap $MENUPOS; sleep 2
SB=$(find_text 'Statistics')
if [ -n "$SB" ]; then adb shell input tap $SB; sleep 3; else echo "The menu has no Statistics entry"; FAIL=1; adb exec-out screencap -p > smoke_menu.png; fi
adb exec-out screencap -p > smoke_stats.png
if [ -z "$(find_text '[^"]*Focus time[^"]*')" ]; then echo "The statistics screen does not show Focus time"; FAIL=1; fi
if [ -z "$(find_once '[^"]*Typical time to finish[^"]*')" ]; then echo "Note: Typical time to finish was not found in the accessibility tree (look at smoke_stats.png)"; fi
# the sheet is taller than the screen, so its Close at the foot may be out of view: tap the dimmed area above it (the top Close is used when it is found)
CS=$(find_once 'Close statistics'); if [ -n "$CS" ]; then adb shell input tap $CS; else adb shell input tap $((W * 50 / 100)) $((H * 7 / 100)); fi; sleep 2

# Start on the parent acts on its first step: one tap starts it, the step moves into Doing above the parent and only the step is on the screen.
GO=$(find_text '(Start 20 min|Start focus 20 min on the next step: Write draft)')
if [ -n "$GO" ]; then
  adb shell input tap $GO; sleep 3
  adb exec-out screencap -p > smoke_step_started.png
  if [ -z "$(find_text 'Write draft[^"]*Open the card')" ]; then echo "The focus is not on the first step"; FAIL=1; show_ui "a focus on a step"; fi
else echo "The parent has no Start for its next step"; FAIL=1; fi
adb exec-out screencap -p > smoke_end.png

# The phone's font size: the text zoom is the pinch density times the font scale (smoke_font.png, 1.5 times; look at it: the text is larger, the clock still fits and nothing is cut off).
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

# Dark theme: the focus on the step, then Doing and Statistics (smoke_dark_focus.png, smoke_dark_doing.png, smoke_dark_stats.png). The page background must be
# the dark one and the family stripe the dark colour.
adb shell cmd uimode night yes; sleep 5
adb exec-out screencap -p > smoke_dark_focus.png
N=$(python3 tests/stripe.py smoke_dark_focus.png)
if [ "${N:-0}" -lt 400 ]; then echo "The dark focus screen does not show the family stripe and badge (family-colour pixels: ${N:-0})"; FAIL=1; fi
ST=$(find_text 'Stop focus and log the time'); if [ -n "$ST" ]; then adb shell input tap $ST; sleep 2; else echo "The focus on the step has no Stop in the dark theme"; FAIL=1; show_ui "the focus in the dark theme"; fi
BD=$(find_text 'Back to Doing'); if [ -n "$BD" ]; then adb shell input tap $BD; sleep 2; fi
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

# The phone's Back with nothing open leaves the app; opened again it is on Doing as before.
adb shell input keyevent 4; sleep 2
if adb shell dumpsys activity activities | grep -m1 "ResumedActivity" | grep -q "pl.littlekanban"; then echo "Back on Doing does not leave the app"; FAIL=1; fi
adb shell am start -n pl.littlekanban/.MainActivity > /dev/null; sleep 5

# The card note in Markdown (PLAN.md 13): type a heading and a line into the note of Smoke test card, close the panel, open it again.
# The heading is a folded section (smoke_note.png: its name shows, the line under it does not); a tap unfolds it (smoke_note_open.png).
# The parent is matched by its own label ("#2, Smoke test card, in Doing"): its steps carry the family name "Smoke test card" too.
# An empty field is not in the screen dump, so the note is reached from the keyboard: the panel takes the focus when it opens,
# and Tab goes to the title, Share, Close, the first step, Deadline, then the note (the panel's order).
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
  for i in 1 2 3 4 5 6; do adb shell input keyevent 61; done; sleep 1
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

# Save and clear (PLAN.md 25): a to-do is finished from its card, then the foot of Finished saves the finished cards to an .md file and clears them; Undo brings them back.
todo "Clear%sthis%scard"
down() { adb shell input swipe $((W / 2)) $((H * 70 / 100)) $((W / 2)) $((H * 25 / 100)) 400; sleep 2; } # the links at the foot of Doing
down; LT=$(find_text 'Later: [0-9]* cards. Open the board'); [ -n "$LT" ] && adb shell input tap $LT; sleep 3
CC=$(find_text 'Clear this card, in [^"]*Open the card'); [ -n "$CC" ] && adb shell input tap $CC; sleep 3
FC=$(find_text 'Finish this card'); [ -n "$FC" ] && adb shell input tap $FC; sleep 3
adb shell input tap $VIEWPOS; sleep 2; down
FT=$(find_text 'Finished today: [^"]*'); [ -n "$FT" ] && adb shell input tap $FT; sleep 3
adb exec-out screencap -p > smoke_finished.png
SC=$(find_text 'Save the finished cards to a file[^"]*')
if [ -n "$SC" ]; then
  adb shell input tap $SC; sleep 2; adb exec-out screencap -p > smoke_clear.png
  AL=$(find_text 'All · [0-9]* cards*'); if [ -n "$AL" ]; then adb shell input tap $AL; sleep 2; else echo "Save and clear does not offer All"; FAIL=1; show_ui "Save and clear"; fi
  UN=$(find_once 'Undo the last change')
  MD=$(adb shell "cat /sdcard/Documents/Little\ Kanban/*Finished\ cards*.md" 2>/dev/null)
  if echo "$MD" | grep -q "^# Finished cards" && echo "$MD" | grep -q "^1. Clear this card"; then echo "The finished card is in an .md file in Documents/Little Kanban"; else echo "No .md file with the finished card"; FAIL=1; echo "$MD" | head -20; fi
  if [ -n "$(find_once 'Clear this card, in [^"]*')" ]; then echo "The finished card was not cleared"; FAIL=1; show_ui "Finished after Save and clear"; else echo "The finished card left the board"; fi
  if [ -n "$UN" ]; then adb shell input tap $UN; sleep 2
    if [ -n "$(find_text 'Clear this card, in [^"]*')" ]; then echo "Undo brings it back"; else echo "Note: the card was not seen after Undo (the bar lasts 8 s and a slow emulator can miss it)"; fi
  else echo "Note: the Undo bar was not seen after Save and clear"; fi
else echo "Finished has no Save and clear"; FAIL=1; show_ui "Finished"; fi

adb logcat -d > logcat.txt
# the page's own errors: the WebView writes console messages to logcat as CONSOLE; an uncaught error or an error message there is a fault
if grep "CONSOLE" logcat.txt | grep -qi "uncaught\|error"; then echo "The page wrote an error to the console (see logcat.txt)"; grep "CONSOLE" logcat.txt | grep -i "uncaught\|error" | head -5; FAIL=1; fi
if grep -q "kanban.*\(stats\|adviser\|timerState\|reviewData\) failed" logcat.txt; then echo "A bridge call failed (see logcat.txt)"; FAIL=1; fi
# only a crash of this app counts (uiautomator itself sometimes dies on the emulator)
if grep -A1 "FATAL EXCEPTION" logcat.txt | grep -q "Process: pl.littlekanban"; then echo "The app crashed"; FAIL=1; fi
[ $FAIL = 0 ] && echo "Smoke test passed"
exit $FAIL
