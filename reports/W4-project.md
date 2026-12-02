# W4 Project + build — mario63-android (contract §4 Path B)

Date: 2026-12-01, orchestrator, unattended. Everything below is reproduced from this project's
own files; the SWF was **copied**, never modified (sha256 of app/, assets/ and source all equal
`ffce8a27cb0132f301a507304064e8e74fce9baae861dd8de0b70b1d7b90e743`).

## Files produced (all inside the project)

| Path | Bytes | Role |
|---|---|---|
| `app/super-mario-63-app.xml` | 1,071 | AIR application descriptor (450×300 stage, landscape, renderMode auto) |
| `app/super-mario-63.swf` | 15,228,689 | game SWF staged for packaging |
| `assets/super-mario-63.swf` | 15,228,689 | copy per contract §6.7 |
| `third_party/mario63-selfsigned.p12` | 2,542 | self-signed certificate (2048-RSA, CN=Rad) |
| `artifacts/super-mario-63-arm64-v8a.apk` | 24,539,773 | **deliverable** (arm64) |
| `artifacts/super-mario-63-armeabi-v7a.apk` | 23,603,922 | **deliverable** (32-bit ARM) |

## Exact build commands (re-runnable)

```sh
cd /root/Documents/deepseek-harness/default-workspace/mario63-android
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk   # Java 27 is NOT used
ADT=$PWD/third_party/airsdk-51.3.4.1/bin/adt
PW='REDACTED-keystore-password'

# 1) self-signed certificate (AIR51 accepts only 2048-RSA/4096-RSA, pfx-file BEFORE password)
adt -certificate -cn "Rad" 2048-RSA third_party/mario63-selfsigned.p12 "$PW"

# 2) package each ABI (-platformsdk must come AFTER the app descriptor)
adt -package -target apk-captive-runtime -arch armv8 \
    -storetype pkcs12 -keystore third_party/mario63-selfsigned.p12 -storepass "$PW" \
    artifacts/super-mario-63-arm64-v8a.apk \
    app/super-mario-63-app.xml -platformsdk env/android-sdk -C app .

adt -package -target apk-captive-runtime -arch armv7 \
    -storetype pkcs12 -keystore third_party/mario63-selfsigned.p12 -storepass "$PW" \
    artifacts/super-mario-63-armeabi-v7a.apk \
    app/super-mario-63-app.xml -platformsdk env/android-sdk -C app .
```

Both runs: `exit 0`, one warning each: `Warning: Application has not specified its permission
requirements in application.xml` (expected — the AIR-generated manifest supplies permissions
itself; we deliberately shipped no `<android>` block, see reports/W3-runtime.md).

## What packaging does on AIR SDK 51.3.4.1 (observed)

`adt -package` no longer builds the APK itself: it materialises an AGP/Gradle project in a
private temp dir (`/tmp/<uuid>/`, e.g. `…/app/build/outputs/apk/release/app-release.apk`) and
runs `GradleWrapperMain :app:assembleRelease` with the SDK-bundled **Gradle 8.0**
(`/root/.gradle/wrapper/dists/gradle-8.0-bin/…`). Timings measured: **~21 minutes arm64,
~13 minutes armeabi-v7a** (daemon reused, caches warm). The AIR runtime libs land at
`app/src/main/jniLibs/<abi>/libCore.so` inside that temp project. This is heavy but normal —
do not kill it at 5 minutes thinking it stalled; the gradle daemon stays at ~1 GB RSS while
`stripped_native_libs`/`package`/`signing` run.

Disk watchdog record (`df -k .`, contract §6.2):
- before cert: 4,841,668 KiB free → OK (>2 GiB)
- after arm64 APK: 4,341,716 KiB free → OK
- after v7a APK: 4,136,088 KiB free → OK (no cleaning was ever needed)
- Gradle dependency caches live in `/root/.gradle` (645 MB after the first build, grows ~200 MB
  more for the 2nd ABI). They are the only thing a future cleanup could remove — the APKs and
  `third_party/airsdk-51.3.4.1/` are all required.

## Descriptor (final, working)

`app/super-mario-63-app.xml`: namespace `http://ns.adobe.com/air/application/51.3`,
`id com.rad.supmario63`, `versionNumber 1.0.0`, `<filename>Super Mario 63</filename>`,
`<content>super-mario-63.swf</content>`, stage 450×300, `aspectRatio landscape`,
`autoOrients false`, `renderMode auto`, `systemChrome none`. No `<android>` block (rejected by
AIR 51's parser, error 103). Observed on the packaged APK: package id becomes
`air.com.rad.supmario63` (AIR prefixes the id with `air.`), sdkVersion 21, targetSdkVersion 36,
launchable activity `air.com.rad.supmario63.AIRAppEntry`.

## Licensing note (honest)

Harman AIR SDK's free tier adds an AIR splash screen at app start
(https://airsdk.dev/docs/features — "free tier … only an AIR splash screen will be displayed at
startup"). No paid license file was used. The Linux desktop *runtime* refused to run anything
without a commercial licence (reports/W3-runtime.md §4.4); the **Android captive runtime that
is embedded in the APK is the mobile artifact the free tier covers** — but see
reports/W5-verify.md: that is a documentation inference, gameplay was NOT observed on this host.