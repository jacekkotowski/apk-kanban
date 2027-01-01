#!/bin/bash
# Compiles the Android-free classes (listed in tests/core.txt) with the tests and runs them on the PC.
set -e
cd "$(dirname "$0")/.."
S=app/src/pl/littlekanban; O=out_test; rm -rf $O; mkdir -p $O
CORE=$(sed "s#^#$S/#" tests/core.txt)
javac -nowarn --release 11 -encoding UTF-8 -d $O $CORE tests/T.java tests/T5.java tests/T6.java tests/T7.java tests/T8.java tests/T9.java tests/T10.java tests/T11.java tests/T12.java tests/T13.java 2>&1 | grep -v "^Picked up" || true
[ -f $O/pl/littlekanban/T.class ] || { echo "Test compile failed"; exit 1; }
java -cp $O pl.littlekanban.T 2>&1 | grep -v "^Picked up"; [ "${PIPESTATUS[0]}" = 0 ]
if command -v node >/dev/null 2>&1; then for f in tests/*.js; do [ -f "$f" ] || continue; node "$f"; done; else echo "node not found: JS tests skipped"; fi
