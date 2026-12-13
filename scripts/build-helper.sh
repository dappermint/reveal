#!/usr/bin/env bash
# Compiles the shared renderer core into a standalone dex for the ADB transport.
#
# Only needed for the "push a dex" flow kept for development. The normal ADB path runs the same
# classes straight out of the installed APK (see ADB_COMMAND in the app), so nothing is pushed.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
if [ -n "${REVEAL_API_JAR:-}" ]; then
  API_JAR="$REVEAL_API_JAR"
else
  API_JAR="$(find "$SDK/platforms" -maxdepth 2 -path '*/android-37*/android.jar' -print \
    | sort -V | tail -1)"
fi
BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
JAVAC="${JAVAC:-$(command -v javac || echo "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/javac")}"

[ -n "$API_JAR" ] && [ -f "$API_JAR" ] \
  || { echo "missing an Android 17 / API 37 android.jar"; exit 1; }
case "$API_JAR" in
  */platforms/android-37*/android.jar) ;;
  *) [ -n "${REVEAL_API_JAR:-}" ] \
       || { echo "selected platform is not Android 37: $API_JAR"; exit 1; } ;;
esac
echo "using $API_JAR"

OUT="$ROOT/helper/build"
rm -rf "$OUT" && mkdir -p "$OUT/classes"

"$JAVAC" --release 17 -nowarn -classpath "$API_JAR" -d "$OUT/classes" \
  "$ROOT"/core/src/com/hilight/core/*.java \
  "$ROOT"/sdk/src/main/java/io/github/dappermint/reveal/sdk/{Effect,Frame}.java

# Build Tools 36 and 37 support DEX generation up to min API 36. Runtime still needs API 37.
"$BT/d8" --lib "$API_JAR" --output "$OUT" --min-api 36 \
  "$OUT"/classes/com/hilight/core/*.class "$OUT"/classes/io/github/dappermint/reveal/sdk/*.class

mv "$OUT/classes.dex" "$OUT/reveal-helper.dex"
echo "built $OUT/reveal-helper.dex"
