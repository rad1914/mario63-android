#!/bin/sh
# Build artifacts/super-mario-63-ruffle-web.apk from app-web/ with NO Gradle and NO
# AndroidX: aapt2 -> javac -> d8 -> aapt2 add -> zipalign -> apksigner.
#
# Everything it needs is already on this machine:
#   env/android-sdk/platforms/android-34/android.jar
#   env/android-sdk/build-tools/34.0.0/{aapt2,d8,zipalign,apksigner}
#   /usr/lib/jvm/java-17-openjdk (Java 27 is NOT usable)
#
# Usage:  sh app-web/build.sh [output.apk]
set -eu

PROJ=$(cd "$(dirname "$0")/.." && pwd)
APP=$PROJ/app-web
SDK=$PROJ/env/android-sdk
BT=$SDK/build-tools/34.0.0
JAR=$SDK/platforms/android-34/android.jar
JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk}
export JAVA_HOME
OUT=${1:-$PROJ/artifacts/super-mario-63-ruffle-web.apk}
BUILD=$APP/build
KEYSTORE=$PROJ/third_party/mario63-keystore.p12
# The keystore password lives ONLY in a gitignored file (never in the repo, never
# in history): third_party/mario63-keystore.pass (chmod 600). Create it once:
#   printf '%s' 'tu-password' > third_party/mario63-keystore.pass && chmod 600 third_party/mario63-keystore.pass
PASSFILE=$PROJ/third_party/mario63-keystore.pass
if [ ! -f "$PASSFILE" ]; then
  echo "ERROR: $PASSFILE missing — it holds the keystore password and is gitignored on purpose." >&2
  exit 1
fi
STOREPASS=$(cat "$PASSFILE")
KEYALIAS=supmario63

echo "== 0. clean build dir"
rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/compiled"

echo "== 1. self-signed signing key (only once)"
if [ ! -f "$KEYSTORE" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -v -keystore "$KEYSTORE" -storetype PKCS12 \
    -alias "$KEYALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$STOREPASS" -keypass "$STOREPASS" \
    -dname "CN=Rad, OU=mario63-android, O=Rad, L=Sayula, ST=Jalisco, C=MX" >/dev/null 2>&1
fi

echo "== 2. aapt2 compile resources"
"$BT/aapt2" compile --dir "$APP/res" -o "$BUILD/compiled/res.zip"

echo "== 3. aapt2 link (manifest + resources + ASSETS -> base.apk)"
# -A adds the asset directory the canonical way (assets are stored uncompressed and
# aligned, as the platform's own build system does). The previous builds bolted the
# assets on with Info-ZIP afterwards; a real device then reported
# getAssets().list("www") = 0 entries, so ship the supported packaging path.
"$BT/aapt2" link -o "$BUILD/base.apk" \
  --manifest "$APP/AndroidManifest.xml" \
  -I "$JAR" \
  --java "$BUILD/gen" \
  --min-sdk-version 21 --target-sdk-version 34 \
  --version-code 112 --version-name 1.0.12 \
  -A "$APP/assets" \
  "$BUILD/compiled/res.zip"

echo "== 4. javac (Java 8 bytecode, Android 34 API)"
"$JAVA_HOME/bin/javac" -nowarn -encoding UTF-8 \
  -source 8 -target 8 \
  -classpath "$JAR" \
  -d "$BUILD/classes" \
  "$APP/src/com/rad/supmario63/MainActivity.java" \
  "$APP/src/com/rad/supmario63/LocalHttpServer.java"

echo "== 5. d8 -> classes.dex"
find "$BUILD/classes" -name '*.class' -print0 | xargs -0 "$BT/d8" --lib "$JAR" --min-api 21 --output "$BUILD"

echo "== 6. add classes.dex (STORED, page-aligned) via the APK-append path"
mkdir -p "$BUILD/staging"
cp "$BUILD/classes.dex" "$BUILD/staging/classes.dex"
( cd "$BUILD/staging" && zip -q -X -0 "$BUILD/base.apk" classes.dex )
rm -f "$BUILD/staging/classes.dex"

echo "== 7. zipalign"
rm -f "$BUILD/aligned.apk"
"$BT/zipalign" -p -f 4 "$BUILD/base.apk" "$BUILD/aligned.apk"

echo "== 8. apksigner (v1+v2+v3)"
rm -f "$OUT"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-type PKCS12 \
  --ks-pass "pass:$STOREPASS" --key-pass "pass:$STOREPASS" \
  --out "$OUT" "$BUILD/aligned.apk"

echo "== built:"
ls -l "$OUT"
"$BT/apksigner" verify --print-certs "$OUT" | head -8