#!/bin/bash
# DRED on the PC (PLAN.md section 15): builds jni/dredjni.c with third_party/opus-1.6.1 and the app's flags (opusflags.sh) for this
# computer, then runs tests/DT.java through it: a voice clip through the voice chain, coded, kept as a note, read back and played.
# Needs gcc and a JDK. Takes about a minute the first time (158 C files); later runs reuse tests/dred_obj.
set -e
cd "$(dirname "$0")/.."
. ./opusflags.sh
OB=tests/dred_obj; O=out_dred; mkdir -p $OB; rm -rf $O; mkdir -p $O
objs=""
for f in $OPUSSRCS; do o=$OB/$(echo ${f#$OPUS/} | tr / _).o; objs="$objs $o"; [ "$o" -nt "$f" ] || gcc $OPUSFLAGS -fPIC -c -o "$o" "$f" 2>/dev/null & done; wait
JH=$(dirname $(dirname $(readlink -f $(which javac))))
gcc $OPUSFLAGS -fPIC -shared -I$JH/include -I$JH/include/linux -Wl,--no-undefined -o $O/libdred.so jni/dredjni.c $objs -lm
S=app/src/pl/littlekanban
javac -nowarn --release 11 -encoding UTF-8 -d $O $S/DredLib.java $S/VoiceNote.java $S/VoiceClip.java $S/VoiceChain.java $S/Denoiser.java $S/Vad.java $S/Limiter.java $S/Compressor.java tests/DT.java 2>&1 | grep -v "^Picked up" || true
java -Xss8m -Djava.library.path=$O -cp $O pl.littlekanban.DT 2>&1 | grep -v "^Picked up"; [ "${PIPESTATUS[0]}" = 0 ]
