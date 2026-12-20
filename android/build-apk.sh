#!/usr/bin/env bash
# Builds downloads/PratiStock.apk without Gradle.
#
# Needs:
#   - JDK 17 or newer (JAVA_HOME)
#   - Android SDK with platform android-35 and build-tools 35.0.0
#
# Example:
#   ANDROID_SDK=/path/to/android-sdk JAVA_HOME=/path/to/jdk ./android/build-apk.sh
#
# The default paths below match this project's build machine.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ANDROID_DIR="$ROOT/android"
SDK="${ANDROID_SDK:-/tmp/android-build/sdk}"
JAVA_HOME="${JAVA_HOME:-/tmp/android-build/jdk}"
BUILD_TOOLS="${BUILD_TOOLS:-$SDK/build-tools/35.0.0}"
PLATFORM_JAR="${PLATFORM_JAR:-$SDK/platforms/android-35/android.jar}"

export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"

BUILD="$ANDROID_DIR/build"
OUT_DIR="$ROOT/downloads"
OUT="$OUT_DIR/PratiStock.apk"
KEYSTORE="$ANDROID_DIR/keystore/stock-sathi.jks"
KEY_ALIAS="stocksathi"
KEY_PASS="stocksathi"

for tool in "$BUILD_TOOLS/aapt2" "$BUILD_TOOLS/d8" "$BUILD_TOOLS/zipalign" "$BUILD_TOOLS/apksigner"; do
  if [ ! -x "$tool" ]; then
    echo "Missing Android build tool: $tool" >&2
    exit 1
  fi
done
if [ ! -x "$JAVA_HOME/bin/javac" ]; then
  echo "Missing JDK at $JAVA_HOME" >&2
  exit 1
fi
if [ ! -f "$PLATFORM_JAR" ]; then
  echo "Missing Android platform jar: $PLATFORM_JAR" >&2
  exit 1
fi

echo "1/7 Copying the data engine into Android assets…"
rm -rf "$BUILD"
mkdir -p "$BUILD/assets/www/lib" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$OUT_DIR"
# aapt2 puts the CONTENTS of -A on assets/. Keep a www/ folder so the app can
# load assets from assets/www/ through appassets.androidplatform.net.
cp "$ROOT/public/engine.html" "$ROOT/public/native-engine.js" "$BUILD/assets/www/"
cp "$ROOT/lib/universe.js" "$ROOT/lib/market.js" "$ROOT/lib/analyze.js" "$ROOT/lib/news.js" "$BUILD/assets/www/lib/"

echo "2/7 Compiling Android resources…"
"$BUILD_TOOLS/aapt2" compile --dir "$ANDROID_DIR/res" -o "$BUILD/res.zip"
"$BUILD_TOOLS/aapt2" link \
  -o "$BUILD/base.apk" \
  -I "$PLATFORM_JAR" \
  --manifest "$ANDROID_DIR/AndroidManifest.xml" \
  -A "$BUILD/assets" \
  --java "$BUILD/gen" \
  "$BUILD/res.zip" \
  --auto-add-overlay

echo "3/7 Compiling Java…"
find "$BUILD/gen" -name '*.java' > "$BUILD/r-files.txt"
JAVA_SOURCES=($(find "$ANDROID_DIR" -maxdepth 1 -name '*.java' | sort))
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 11 -target 11 -Xlint:-options \
  -classpath "$PLATFORM_JAR" \
  -d "$BUILD/classes" \
  @"$BUILD/r-files.txt" \
  "${JAVA_SOURCES[@]}"

echo "4/7 Converting bytecode to DEX…"
"$BUILD_TOOLS/d8" --lib "$PLATFORM_JAR" --min-api 26 --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name '*.class')

echo "5/7 Packing and aligning the APK…"
cp "$BUILD/base.apk" "$BUILD/unsigned.apk"
(cd "$BUILD/dex" && zip -q -j "$BUILD/unsigned.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "6/7 Signing the APK…"
if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  "$JAVA_HOME/bin/keytool" -genkeypair -noprompt \
    -keystore "$KEYSTORE" -storetype PKCS12 \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KEY_PASS" -keypass "$KEY_PASS" \
    -dname "CN=PratiStock, OU=Personal, O=PratiStock, L=Pune, ST=Maharashtra, C=IN" >/dev/null 2>&1
fi
"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KEY_PASS" --key-pass "pass:$KEY_PASS" \
  --out "$OUT" "$BUILD/aligned.apk"

echo "7/7 Checking the APK…"
"$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$OUT" | sed -n '1,10p'
"$BUILD_TOOLS/aapt2" dump badging "$OUT" | grep -E '^(package:|sdkVersion:|targetSdkVersion:|application-label:|launchable-activity:)' || true
ls -lh "$OUT"
echo "Built $OUT"
