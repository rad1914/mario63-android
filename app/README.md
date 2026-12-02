# Super Mario 63 — offline Android build

> ## ⚠️ READ THIS FIRST — the AIR APKs built from *this* folder are BROKEN
>
> **Bug reported on a real device: "all scenes render at the same time"** — the 24 scene
> frames of the SWF flash/stack on screen instead of one scene at a time, and nothing responds.
>
> **Root cause (proven, generation 3, `reports/FIX-scenes.md`):** this game is **100% ActionScript 2**
> (19 `DoAction` tags, 0 `DoABC`) and **Adobe/Harman AIR's `mobileDevice` profile — the profile an
> Android APK must be packaged under — does not execute ActionScript 2** (Adobe's own "Device
> profiles" capability table: ActionScript 2 → desktop Yes, extendedDesktop Yes, **mobileDevice No**;
> plus AIR 2.5 release notes and Harman issue airsdk/Adobe-Runtime-Support#576). Every `stop()`,
> every `_root.gotoAndStop("Title")` and the whole preloader gate therefore never runs on the phone,
> so the root timeline just loops through its 24 scene-labelled frames.
> No descriptor or `adt` flag can fix this — the interpreter simply is not in the Android runtime
> (verified locally: AVM1 method names such as `attachMovie`, `createEmptyMovieClip`, `swapDepths`,
> `getBytesTotal`, `getBytesLoaded` are **absent** from both Android captive `libCore.so` files in
> `third_party/airsdk-51.3.4.1/runtimes/air/android/…`, and **present** in the Linux desktop one).
>
> **Fixed build → use `../app-web/` instead:** the identical, byte-for-byte SWF is now played by
> **ruffle-web (a real AVM1/AS2 engine, Rust→wasm) inside an Android WebView**, with an on-screen
> keyboard pad. Install it from:
>
> ```sh
> adb install -r ../artifacts/super-mario-63-ruffle-web.apk    # ← the fixed build (1.0.1)
> ```
>
> or grab the fresh link **<https://gofile.io/d/27PIGKOi>** (md5 `76f7ee518282919573c1c10a9f4e57a4`).
>
> The two APKs built from *this* folder are kept for the record and keep being served by the
> old links — **do not install them, they cannot play the game**:
>
> | Old (buggy) build | gofile link | sha256 |
> |---|---|---|
> | `../artifacts/super-mario-63-arm64-v8a.apk` (AIR) | <https://gofile.io/d/TMlb2njA> | `12298d17…` |
> | `../artifacts/super-mario-63-armeabi-v7a.apk` (AIR) | <https://gofile.io/d/WHxvhT5T> | `593debe3…` |

---

# (Below) the AIR build as generation 2 shipped it — documented, superseded

This folder is what generation 2 used to produce the two AIR APKs in `../artifacts/`. The game
SWF (`super-mario-63.swf`, sha256 `ffce8a27…`, 15,228,689 B) is an unmodified copy of the
original (`craft-anything-targets/super-mario-63.swf`); it was never edited — the very same bytes
are shipped by the fixed build in `../app-web/`.

## What is in here

| File | Purpose |
|---|---|
| `super-mario-63-app.xml` | AIR application descriptor (450×300 stage, landscape, id `com.rad.supmario63`) |
| `super-mario-63.swf` | the game, packaged into the AIR APK's `assets/` |

## Install on a phone (user steps)

```sh
adb install -r ../artifacts/super-mario-63-ruffle-web.apk    # fixed build — use this one
```
or copy the APK to the device and open it (allow "unknown apps" installs if prompted).
**Controls:** the game is a keyboard game — plug in a USB-OTG/Bluetooth keyboard or a gamepad
(arrow keys to move, **C** or Space to jump, **X** spin, **Z** FLUDD, **P** pause, PageUp/PageDown
camera zoom), or use the on-screen pad the fixed build draws on the phone.
Signing: self-signed (CN=Rad, 2048-RSA) — fine for side-loading, not for Play Store upload.

## Rebuild from scratch

The **fixed** build is `../app-web/` (`sh app-web/build.sh`, no Gradle, no NDK — see
`../app-web/README.md`).

Rebuilding the *AIR* build (kept only for the record; do not ship it) needs the AIR SDK staged in
`../third_party/airsdk-51.3.4.1/` and Java 17:

```sh
cd ..                              # project root: mario63-android/
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk        # NOT java 27
ADT=$PWD/third_party/airsdk-51.3.4.1/bin/adt
PW='REDACTED-keystore-password'

# 1) self-signed certificate (AIR51 wants 2048-RSA; pfx file BEFORE password)
adt -certificate -cn "Rad" 2048-RSA third_party/mario63-selfsigned.p12 "$PW"

# 2) package (note: -platformsdk goes AFTER the app descriptor)
adt -package -target apk-captive-runtime -arch armv8 \
    -storetype pkcs12 -keystore third_party/mario63-selfsigned.p12 -storepass "$PW" \
    artifacts/super-mario-63-arm64-v8a.apk \
    app/super-mario-63-app.xml -platformsdk env/android-sdk -C app .

adt -package -target apk-captive-runtime -arch armv7 \
    -storetype pkcs12 -keystore third_party/mario63-selfsigned.p12 -storepass "$PW" \
    artifacts/super-mario-63-armeabi-v7a.apk \
    app/super-mario-63-app.xml -platformsdk env/android-sdk -C app .
```

Expected warning: `Application has not specified its permission requirements in
application.xml` (harmless — AIR generates the manifest itself; see
`../reports/W3-runtime.md` for why the descriptor intentionally has no `<android>` block).

## Verify what you built (no device needed)

```sh
sh ../scripts/verify-webview-apk.sh ../artifacts/super-mario-63-ruffle-web.apk   # fixed build
sh ../scripts/verify-apk.sh ../artifacts/super-mario-63-arm64-v8a.apk            # old AIR build
```

## Host-side caveat

The Linux **desktop** AIR runtime (`adl`) refuses to launch apps without a paid Harman licence
on this host, so the game was **never executed here** through AIR — only statically verified. The
game *was* executed on this host through Ruffle (native desktop build and the wasm build the fix
ships), which is what exposed the AS2 limitation: `reports/FIX-scenes.md`, `evidence/gen3_repro/`.