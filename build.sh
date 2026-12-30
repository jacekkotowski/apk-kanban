#!/bin/bash
# Builds LittleKanban.apk. Needs ANDROID_SDK_ROOT and signing.env (see README.md).
set -e
cd "$(dirname "$0")"
S=${ANDROID_SDK_ROOT:?Set ANDROID_SDK_ROOT to your Android SDK}
[ -f signing.env ] || { echo "signing.env is missing, see README.md"; exit 1; }
. ./signing.env
BT=$S/build-tools/36.0.0; J=$S/platforms/android-36/android.jar; O=out; rm -rf $O; mkdir -p $O/classes $O/res
# DRED for voice notes (PLAN.md 15): Opus 1.6.1 with its JNI file, built as FlatRaster builds it, for 64-bit ARM phones and the x86_64 emulator
# (32-bit phones get no voice notes: Voice.available() is false there). The NDK from ANDROID_NDK_ROOT, else the newest in the SDK.
NDK=${ANDROID_NDK_ROOT:-${ANDROID_NDK_LATEST_HOME:-$(ls -d $S/ndk/* 2>/dev/null | sort -V | tail -1)}}
TC=$(echo $NDK/toolchains/llvm/prebuilt/*/bin); [ -x "$TC/clang" ] || { echo "No Android NDK found (set ANDROID_NDK_ROOT)"; exit 1; }
. ./opusflags.sh
. ./asrflags.sh
asr_models
for pair in "arm64-v8a aarch64-linux-android26" "x86_64 x86_64-linux-android26"; do set -- $pair; mkdir -p $O/lib/$1
 ( $TC/clang --target=$2 $OPUSFLAGS -DNDEBUG -fPIC -shared -fvisibility=hidden -Wl,-z,max-page-size=16384 -Wl,--no-undefined -o $O/lib/$1/libdred.so jni/dredjni.c $OPUSSRCS -lm -llog 2>&1 | grep -E "error|undefined" | head -8
   $TC/llvm-strip --strip-unneeded $O/lib/$1/libdred.so
   asr_lib $O $1 $2 ) > $O/lib-$1.log 2>&1 &
done
wait; cat $O/lib-*.log
for a in arm64-v8a x86_64; do for l in dred asr; do [ -f $O/lib/$a/lib$l.so ] || { echo "lib$l.so for $a did not build"; exit 1; }; done; done
# The page, plus TinyASR's models (asrflags.sh) in assets/asr/.
cp -r app/assets $O/assets; mkdir -p $O/assets/asr; cp $ASRM/*.gz $O/assets/asr/
$BT/aapt2 compile --dir app/res -o $O/res/res.zip
$BT/aapt2 link -o $O/base.apk -I $J --manifest app/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 36 -A $O/assets $O/res/res.zip
javac -nowarn --release 11 -encoding UTF-8 -classpath $J -d $O/classes app/src/pl/littlekanban/*.java 2>&1 | grep -v "^Picked up\|^Note" || true
[ -n "$(find $O/classes -name 'MainActivity.class')" ] || { echo "Java compile failed"; exit 1; }
$BT/d8 --release --lib $J --min-api 26 --output $O $(find $O/classes -name '*.class') 2>&1 | grep -v "^Picked up" || true
cp $O/base.apk $O/u.apk; (cd $O && zip -q u.apk classes.dex && zip -q -r u.apk lib)
$BT/zipalign -f -p 4 $O/u.apk $O/a.apk
$BT/apksigner sign --ks "$KS_FILE" --ks-pass "pass:$KS_PASS" --out LittleKanban.apk $O/a.apk 2>&1 | grep -v "^Picked up" || true
$BT/apksigner verify LittleKanban.apk 2>&1 | grep -v "^Picked up\|WARNING" || true
ls -la LittleKanban.apk; unzip -l LittleKanban.apk | grep "lib/.*\.so"
