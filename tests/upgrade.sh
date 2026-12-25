#!/bin/bash
# Upgrade test (release 0.3.0, schema 4 -> this APK, schema 6): install the old release (prev.apk, opens on the empty Doing screen),
# add a card to Doing, run a focus on it (one tap on Start 20 min) and stop it after a few seconds, so the card has one session
# (it must really be stopped: this APK shows a running focus alone, without the list and its links),
# install the new APK over it (adb install -r keeps the data; it needs the same signing key),
# and check the card is still on the Doing screen, that its label now says "1 session" (the session survived the upgrade), and that the footer still says "Later 0".
# Pictures: smoke_upgrade_before.png, smoke_upgrade_after.png. logcat_upgrade.txt is the log.
cd "$(dirname "$0")/.."
. tests/lib.sh
[ -f prev.apk ] || { echo "prev.apk is missing (download of the previous release failed)"; exit 1; }
FAIL=0
SIZE=$(adb shell wm size | grep -o "[0-9]*x[0-9]*" | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
adb uninstall pl.littlekanban > /dev/null 2>&1
adb install -r prev.apk || exit 1
adb shell pm grant pl.littlekanban android.permission.POST_NOTIFICATIONS # or Android asks for it at Start, over the Stop button
adb logcat -c
adb shell am start -n pl.littlekanban/.MainActivity
sleep 15
add_doing "Upgrade%scard"
adb exec-out screencap -p > smoke_upgrade_before.png
if [ -z "$(find_text '[^"]*Upgrade card[^"]*')" ]; then echo "Upgrade test: the card was not added to the previous release"; FAIL=1; fi
# a session in the old release: Start 20 min (one tap, no question) -> Stop
G=$(find_text '(Start 20 min|Start focus 20 min on Upgrade card)')
if [ -n "$G" ]; then
  adb shell input tap $G; sleep 3
  ST=$(find_text '(Stop|Stop focus and log the time)'); [ -n "$ST" ] || ST="$((W * 71 / 100)) $((H * 43 / 100))"
  adb shell input tap $ST; sleep 2
  if [ -z "$(find_text '(Start 20 min|Start focus 20 min on Upgrade card)')" ]; then echo "Upgrade test: the focus of the previous release could not be stopped"; FAIL=1; show_ui "the previous release after Stop"; fi
else echo "Upgrade test: the previous release has no Start 20 min on its card"; FAIL=1; fi
adb exec-out screencap -p > smoke_upgrade_session.png
adb shell am force-stop pl.littlekanban
if ! adb install -r LittleKanban.apk; then echo "Upgrade test: the new APK does not install over the previous release"; exit 1; fi
adb shell am start -n pl.littlekanban/.MainActivity
sleep 15
if [ -z "$(wait_text '[^"]*Upgrade card[^"]*')" ]; then echo "Upgrade test: the card is gone after the upgrade"; FAIL=1; fi
if [ -z "$(find_text '[^"]*Upgrade card[^"]*1 session[^"]*')" ]; then echo "Upgrade test: the focus session of the previous release is not on the card after the upgrade (no '1 session' in its label)"; FAIL=1; show_ui "after the upgrade"; fi
if [ -z "$(find_text '(Later 0|Later: 0 cards. Open the board)')" ]; then echo "Upgrade test: the Doing screen after the upgrade does not show its footer"; FAIL=1; fi
adb exec-out screencap -p > smoke_upgrade_after.png
adb logcat -d > logcat_upgrade.txt
if grep -A1 "FATAL EXCEPTION" logcat_upgrade.txt | grep -q "Process: pl.littlekanban"; then echo "Upgrade test: the app crashed"; FAIL=1; fi
adb shell am force-stop pl.littlekanban
adb uninstall pl.littlekanban > /dev/null 2>&1 # the smoke test starts from a clean install
[ $FAIL = 0 ] && echo "Upgrade test passed (card and its session kept from 0.3.0)"
exit $FAIL
