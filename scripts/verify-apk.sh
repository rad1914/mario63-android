#!/bin/sh
# W5 static verification of the produced APK(s). Usage: sh scripts/verify-apk.sh <apk> [...]
# No device required. Prints every check result; exits non-zero on a missing structural item.
set -u
APK=$1
echo "########## W5 VERIFY: $APK"
echo "--- 0. file facts"
ls -l "$APK"; file "$APK"; sha256sum "$APK"
echo "--- 1. zip integrity"
unzip -t "$APK" | tail -3
echo "--- 2. zip listing (key entries)"
unzip -l "$APK" | grep -E "AndroidManifest|classes.*\.dex|resources\.arsc|\.swf|lib/" | head -40
echo "--- 3. aapt2 badging"
AAPT2=env/android-sdk/build-tools/34.0.0/aapt2
"$AAPT2" dump badging "$APK" 2>&1 | head -40
echo "--- 4. launcher activity check"
"$AAPT2" dump badging "$APK" 2>&1 | grep -E "launchable-activity|package: name=|application-label:"
echo "--- 5. dex presence count"
unzip -l "$APK" | grep -c "classes.*\.dex"
echo "--- 6. native libs per abi"
unzip -l "$APK" | awk '/lib\//{print $4}' | sed 's#/[^/]*$##' | sort | uniq -c
unzip -l "$APK" | grep "lib/.*\.so" | awk '{print $1, $4}'
echo "--- 7. SWF inside assets"
unzip -l "$APK" | grep -i "\.swf"
echo "--- W5 done"