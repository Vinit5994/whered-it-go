#!/usr/bin/env bash
# Runs the unit tests and the Robolectric (simulated Android 14) flow tests.
# Needs: ./build.sh run first, and Robolectric 4.14.1 + JUnit jars in $ROBO_LIBS,
# plus android-all-instrumented-14-robolectric-10818077-i6.jar in $ROBO_JARS.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
ROBO_LIBS="${ROBO_LIBS:-/root/android-sdk/robo/libs}"
ROBO_JARS="${ROBO_JARS:-/root/android-sdk/robo/jars}"
ANDROID_JAR="${ANDROID_JAR:-$ROOT/tools/android-all-14.jar}"
OUT="$ROOT/build/test"
rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/res/com/android/tools" "$OUT/assets"
LIBS="$(ls "$ROBO_LIBS"/*.jar | tr '\n' ':')"
cat > "$OUT/res/com/android/tools/test_config.properties" <<CFG
android_merged_manifest=$ROOT/build/AndroidManifest.xml
android_merged_assets=$ROOT/app/src/main/assets
android_resource_apk=$ROOT/build/resources.apk
android_custom_package=com.selfcheck.pulse
CFG
javac -nowarn -encoding UTF-8 --release 8 -classpath "$ANDROID_JAR:$LIBS" -d "$OUT/classes" \
  $(find "$ROOT/app/src/main/java" "$ROOT/build/gen" "$ROOT/app/src/test/java" "$ROOT/app/src/test/stubs" -name '*.java') 2>&1 | grep -v -E 'JAVA_TOOL_OPTIONS|warning|^Note:' || true
java -Drobolectric.offline=true -Drobolectric.dependency.dir="$ROBO_JARS" -Drobolectric.logging=stderr \
  -cp "$OUT/classes:$OUT/res:$LIBS$ANDROID_JAR" org.junit.runner.JUnitCore com.selfcheck.pulse.ScheduleTest com.selfcheck.pulse.AppFlowTest com.selfcheck.pulse.ScrollCountTest
