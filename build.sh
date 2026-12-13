#!/usr/bin/env bash
# Builds WheredItGo.apk ("Where'd It Go?") without Gradle, using the classic Android build tools:
#   aapt, javac, dx (dalvik-exchange), zipalign, apksigner.
# On Ubuntu/Debian:  sudo apt install aapt dalvik-exchange zipalign apksigner default-jdk
# The app targets Android 16 (API 36); it compiles against an Android 14 (API 34) framework jar, which has every API it uses. By default it uses tools/android-all-14.jar
# (org.robolectric:android-all:14-robolectric-10818077 from Maven Central); an SDK platforms/android-34/android.jar works too.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
SRC="$ROOT/app/src/main"
OUT="$ROOT/build"
ANDROID_JAR="${ANDROID_JAR:-$ROOT/tools/android-all-14.jar}"
PKG=com.selfcheck.pulse
VERSION_CODE=7
VERSION_NAME=3.1
DX="$(command -v dalvik-exchange || command -v dx)"
if [ ! -f "$ANDROID_JAR" ]; then
  mkdir -p "$(dirname "$ANDROID_JAR")"
  echo "Downloading the Android 14 framework jar (about 140 MB) from Maven Central..."
  curl -fL -o "$ANDROID_JAR" https://repo1.maven.org/maven2/org/robolectric/android-all/14-robolectric-10818077/android-all-14-robolectric-10818077.jar
fi

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

# 1. Manifest: add the package name (Gradle normally injects it from build.gradle's namespace).
sed "s#<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\">#<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\"$PKG\">#" \
    "$SRC/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"

# 2. Resources -> R.java + resources-only APK
aapt package -f -m -J "$OUT/gen" -M "$OUT/AndroidManifest.xml" -S "$SRC/res" -A "$SRC/assets" -I "$ANDROID_JAR" \
    --min-sdk-version 26 --target-sdk-version 36 --version-code $VERSION_CODE --version-name $VERSION_NAME \
    -F "$OUT/resources.apk"

# 3. Java -> class files (Java 8 bytecode, no lambdas, so dx can convert it)
javac -nowarn -encoding UTF-8 --release 8 -classpath "$ANDROID_JAR" -d "$OUT/classes" \
    $(find "$SRC/java" "$OUT/gen" -name '*.java') 2>&1 | grep -v -E '^Picked up JAVA_TOOL_OPTIONS|^warning: \[options\]|^1 warning' || true
test -f "$OUT/classes/com/selfcheck/pulse/MainActivity.class"

# 4. Class files -> classes.dex
"$DX" --dex --min-sdk-version=26 --output="$OUT/dex/classes.dex" "$OUT/classes"

# 5. Package, align, sign. A debug key is made on first build if there isn't one (it is not kept in git).
KS="$ROOT/keystore/debug.keystore"
if [ ! -f "$KS" ]; then
  mkdir -p "$ROOT/keystore"
  keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias androiddebugkey \
      -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
fi
cp "$OUT/resources.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes.dex)
zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
apksigner sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
    --ks-key-alias androiddebugkey --min-sdk-version 26 --out "$OUT/WheredItGo.apk" "$OUT/aligned.apk"
apksigner verify "$OUT/WheredItGo.apk"
echo "Built $OUT/WheredItGo.apk"
