#!/usr/bin/env bash
# Draws every screen to build/shots/*.png on a simulated phone. Needs the jars from run-tests.sh plus
# org.robolectric:nativeruntime-dist-compat (the native graphics library) at $NATIVE_JAR.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
ROBO_LIBS="${ROBO_LIBS:-/root/android-sdk/robo/libs}"
ROBO_JARS="${ROBO_JARS:-/root/android-sdk/robo/jars}"
ANDROID_JAR="${ANDROID_JAR:-$ROOT/tools/android-all-14.jar}"
NATIVE_JAR="${NATIVE_JAR:?set NATIVE_JAR to nativeruntime-dist-compat-1.0.12.jar (matches Robolectric 4.13)}"
OUT="$ROOT/build/test"
LIBS="$(ls "$ROBO_LIBS"/*.jar | tr '\n' ':')"
javac -nowarn -encoding UTF-8 --release 8 -classpath "$ANDROID_JAR:$LIBS:$OUT/classes" -d "$OUT/classes" \
  $(find "$ROOT/app/src/shots/java" -name '*.java') 2>&1 | grep -v -E 'JAVA_TOOL_OPTIONS|warning|^Note:' || true
cd "$ROOT"
java -Drobolectric.offline=true -Drobolectric.dependency.dir="$ROBO_JARS" -Drobolectric.logging=stderr \
  -cp "$OUT/classes:$OUT/res:$LIBS$NATIVE_JAR:$ANDROID_JAR" org.junit.runner.JUnitCore ${SHOT_CLASSES:-com.selfcheck.pulse.Shots}
