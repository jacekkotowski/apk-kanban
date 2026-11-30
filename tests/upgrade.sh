#!/bin/bash
# Upgrade test (schema 2 -> 3): install the previous release (prev.apk, alpha3, opens on the board), add a card, install the new APK over it
# (adb install -r keeps the data; it needs the same signing key), and check the card is still there and the old default column names have the new words.
# The new app opens on Doing, which is empty, so the card shows as one of the top Later cards to pull; the footer says "Later 1".
# Pictures: smoke_upgrade_before.png, smoke_upgrade_after.png. logcat_upgrade.txt is the log.
cd "$(dirname "$0")/.."
. tests/lib.sh
[ -f prev.apk ] || { echo "prev.apk is missing (download of the previous release failed)"; exit 1; }
FAIL=0
adb uninstall pl.littlekanban > /dev/null 2>&1
adb install -r prev.apk || exit 1
adb logcat -c
adb shell am start -n pl.littlekanban/.MainActivity
sleep 15
add_card "Upgrade%scard"
adb exec-out screencap -p > smoke_upgrade_before.png
if [ -z "$(find_text '[^"]*Upgrade card[^"]*')" ]; then echo "Upgrade test: the card was not added to the previous release"; FAIL=1; fi
adb shell am force-stop pl.littlekanban
if ! adb install -r LittleKanban.apk; then echo "Upgrade test: the new APK does not install over the previous release"; exit 1; fi
adb shell am start -n pl.littlekanban/.MainActivity
sleep 15
if [ -z "$(wait_text '[^"]*Upgrade card[^"]*')" ]; then echo "Upgrade test: the card is gone after the upgrade"; FAIL=1; fi
if [ -z "$(find_text '(Later 1|Later: 1 cards. Open the board)')" ]; then echo "Upgrade test: the old column Backlog was not renamed Later (or the card is not in it)"; FAIL=1; fi
adb exec-out screencap -p > smoke_upgrade_after.png
adb logcat -d > logcat_upgrade.txt
if grep -A1 "FATAL EXCEPTION" logcat_upgrade.txt | grep -q "Process: pl.littlekanban"; then echo "Upgrade test: the app crashed"; FAIL=1; fi
adb shell am force-stop pl.littlekanban
adb uninstall pl.littlekanban > /dev/null 2>&1 # the smoke test starts from a clean install
[ $FAIL = 0 ] && echo "Upgrade test passed (card kept from schema 2 to 3, Backlog became Later)"
exit $FAIL
