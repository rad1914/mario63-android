#!/bin/sh
# W5 structural verification of the ruffle-web (WebView) APK.
# Usage: sh scripts/verify-webview-apk.sh [apk]
# No device required. Checks: zip integrity, manifest, dex, arsc, the SWF and the
# wasm engine inside assets/, the launchable activity, signature schemes, zipalign.
set -u
APK=${1:-artifacts/super-mario-63-ruffle-web.apk}
BT=env/android-sdk/build-tools/34.0.0
rc=0
ok()   { echo "  PASS  $1"; }
bad()  { echo "  FAIL  $1"; rc=1; }
chk()  { if [ "$2" = "$3" ]; then ok "$1 ($2)"; else bad "$1 (got '$2', want '$3')"; fi; }

echo "########## W5 VERIFY (ruffle-web build): $APK"
echo "--- 0. file facts"
ls -l "$APK"; sha256sum "$APK"; file "$APK"

echo "--- 1. zip integrity"
if unzip -t "$APK" | tail -2 | grep -q "No errors detected"; then ok "zip integrity"; else bad "zip integrity"; fi

echo "--- 2. required entries"
for f in AndroidManifest.xml classes.dex resources.arsc \
         assets/www/index.html assets/www/super-mario-63.swf \
         assets/www/ruffle/ruffle.js assets/www/ruffle/ruffle_web_bg.QDRSAAAZ.wasm \
         assets/www/ruffle/ruffle_web-wasm_mvp_bg.UMWKJ7EM.wasm; do
  if unzip -l "$APK" | grep -q " $f\$"; then ok "entry $f"; else bad "entry $f MISSING"; fi
done

echo "--- 3. SWF inside assets is byte-identical to the shipped original"
SWFSHA=$(sha256sum app-web/assets/www/super-mario-63.swf 2>/dev/null | cut -d' ' -f1)
APKSHA=$(unzip -p "$APK" assets/www/super-mario-63.swf | sha256sum | cut -d' ' -f1)
chk "assets SWF sha256" "$APKSHA" "$SWFSHA"

echo "--- 4. aapt2 badging"
"$BT/aapt2" dump badging "$APK" 2>&1 | grep -E "package:|launchable-activity|application-label:|sdkVersion|targetSdkVersion|application-icon" | sed 's/^/       /'
"$BT/aapt2" dump badging "$APK" 2>&1 | grep -q "launchable-activity: name='com.rad.supmario63.MainActivity'" \
  && ok "launchable activity com.rad.supmario63.MainActivity" || bad "launchable activity"

echo "--- 5. dex sanity (DEX v035, both classes present)"
unzip -p "$APK" classes.dex | head -c 8 | grep -q "dex" && ok "classes.dex magic" || bad "classes.dex magic"
for c in LocalHttpServer MainActivity; do
  "$BT/dexdump" -f "$APK" 2>/dev/null | grep -q "Lcom/rad/supmario63/$c;" && ok "dex class $c" || bad "dex class $c"
done

echo "--- 6. signature schemes + alignment"
"$BT/apksigner" verify --verbose "$APK" 2>&1 | grep -E "Verified using" | sed 's/^/       /'
"$BT/apksigner" verify "$APK" 2>&1 | grep -q "DOES NOT VERIFY" && bad "apksigner verify" || ok "apksigner verify"
"$BT/zipalign" -c -v 4 "$APK" 2>&1 | grep -q "Verification succesful\|Verification successful" \
  && ok "zipalign" || bad "zipalign"

echo "--- 7. payload size summary"
unzip -l "$APK" | awk '/www\/|classes.dex|AndroidManifest|resources.arsc/{printf "       %10s  %s\n", $1, $4}'

echo "--- adb install (expected to fail: no device attached)"
if command -v adb >/dev/null 2>&1; then
  if adb install -r "$APK" 2>&1 | tail -2 | sed 's/^/       /'; then :; fi
fi
echo "--- W5 done (exit $rc)"
exit $rc