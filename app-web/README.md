# Super Mario 63 — fixed offline Android build (ruffle-web in a WebView)

Version **1.0.1**, package `com.rad.supmario63`, produced by generation 3 of this job.
Built because the AIR build in `../app/` **cannot play this game**: the SWF is 100%
ActionScript 2 and AIR's Android (`mobileDevice`) profile does not execute AS2, so none of the
game's scripts ran — hence the reported bug "all scenes render at the same time".
Full analysis, reproduction and evidence: **`../reports/FIX-scenes.md`**.

## What it is

An ordinary Android app with a `WebView`; the very same, **byte-identical** game SWF
(sha256 `ffce8a27cb0132f301a507304064e8e74fce9baae861dd8de0b70b1d7b90e743`) is played by
**ruffle-web 0.8.0** — the Rust AVM1/AS2 engine compiled to WebAssembly — the interpreter AIR
Android lacks. No NDK, no Gradle, no AndroidX: `build.sh` uses only the SDK already on this
machine (`aapt2`, `javac`, `d8`, `zipalign`, `apksigner`).

| File | Role |
|---|---|
| `src/com/rad/supmario63/MainActivity.java` | full-screen landscape WebView, immersive mode, hardware-keyboard pass-through |
| `src/com/rad/supmario63/LocalHttpServer.java` | loopback static server (`127.0.0.1`) that serves the assets with correct MIME types (`application/wasm`, `text/javascript`, `application/x-shockwave-flash`) — `file:///android_asset` cannot do wasm streaming |
| `assets/www/index.html` | ruffle player page + on-screen keyboard pad |
| `assets/www/ruffle/*` | ruffle.js + both official wasm builds + licences (unmodified) |
| `assets/www/super-mario-63.swf` | the game, byte-identical to `../app/super-mario-63.swf` |
| `build.sh` | one-command build |

## Install

```sh
adb install -r ../artifacts/super-mario-63-ruffle-web.apk
```
or side-load the APK (fresh link: <https://gofile.io/d/27PIGKOi>, md5 `76f7ee518282919573c1c10a9f4e57a4`).
Then open **Super Mario 63**. Expect: the game's own loading screen → title screen with the
attract demo → menus.

## Controls

The SWF has no touch code, so the page draws a pad (◀ ▲ ▼ ▶, **A** jump, **B** spin, **C** FLUDD,
⏸ menu, +/− camera zoom, *pad* button to hide it) that dispatches real `KeyboardEvent`s for the
virtual key codes the game actually polls (arrows 37/38/39/40, C=67, X=88, Z=90, P=80).
A hardware keyboard or gamepad works too and is the most faithful option.

## Rebuild

```sh
cd ..                                   # project root
JAVA_HOME=/usr/lib/jvm/java-17-openjdk sh app-web/build.sh
# -> artifacts/super-mario-63-ruffle-web.apk
sh scripts/verify-webview-apk.sh       # structural verification, no device needed
```

Requirements: `env/android-sdk` (platforms/android-34, build-tools/34.0.0) and
`/usr/lib/jvm/java-17-openjdk` (Java 27 is not usable). Everything else is in this folder.
Signing: first run creates `third_party/mario63-keystore.p12` (CN=Rad, 2048-RSA, storepass
`mario63-release`, alias `supmario63`); side-loading only.

## Known limits (see `../reports/FIX-scenes.md` §5)

* Not yet verified on a physical phone (no device attached to this machine).
* Ruffle's AVM1 support is good but not perfect: some sprite-scoped `attachMovie` linkage
  names (`5-1Puddle`, `6-6Water`…) log "non-registered character" in Ruffle, so some level
  props may be missing; the title screen, the attract level and scene navigation were all
  observed running on this host.
* 15 MB SWF + 30 MB wasm in a WebView is a real memory cost on low-end phones.