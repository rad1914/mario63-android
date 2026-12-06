# Super Mario 63 — fixed offline Android build (ruffle-web in a WebView)

Version **1.0.12** (package `com.rad.supmario63`) — the current build; the first was
1.0.1, produced by generation 3 of this job.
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
or side-load the APK (v1.0.12 link: <https://gofile.io/d/edVBi487>, md5 `506e25003f7b82bc449f0c40aba2f8c2`,
sha256 `0b3bbfb1971442a451c4468e6f0a91e68d8b516d13a5d31159dfd177cb317571`).
Then open **Super Mario 63**. Expect: the game's own loading screen → title screen with the
attract demo → menus.

## Controls

The SWF has no touch code, so the page draws an action cluster that dispatches real
`KeyboardEvent`s for the virtual key codes the game polls. Since **v1.0.12** every mapping
is verified against the game's own AS2 (`evidence/gen3_ffdec/export/scripts/`):

| Control | Keys sent | What the game does with it | Source |
|---|---|---|---|
| **A JUMP** | `C`(67) + `Space`(32) + **`ArrowUp`(38)** | jump — and `ArrowUp` is the **same key the floating stick sends when pushed up**: front-flip at speed, doors, look-up | `frame_2/DoAction_2.as:214`, `DefineSprite_1105/frame_1/DoAction.as:175`, `DefineSprite_968_MainDoorClip/frame_3:10` |
| **FLUDD** | `C`(67) + `Space`(32) | spray — **every nozzle (H hover / R rocket / T turbo) lives on the jump key**, so the spray button sits right next to JUMP | `frame_4/DoAction.as:133/664/755` |
| **B SPIN** | `X`(88) | spin attack | `frame_4/DoAction.as:648` |
| **⇧ NOZZLE** | `Shift`(16) | switch FLUDD nozzle (edge-triggered in the game) | `frame_4/DoAction.as:55` |
| **USE** | `Z`(90) | talk / read signs / skip text | `DefineSprite_1013_CodedSign:8`, `DefineSprite_186:47`, `DefineSprite_648:50` |
| **MENU** | `P`(80) | pause | `frame_2/DoAction_2.as:246` |
| **+ / −** | `=`(187) / `-`(189) | camera zoom (the game also accepts PgUp/PgDn 33/34) | `frame_2/DoAction_2.as:222/230` |

Left thumb: the **floating analog stick** (8-way digital arrows 37/38/39/40 — it appears
wherever you touch the left half of the screen). The **HIDE** chip (top-left) is the only way
to hide every touch control — since v1.0.12 the old double-tap-on-the-game shortcut is gone,
because two quick taps while mashing jump silently took the controls away.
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
Signing: first run creates `third_party/mario63-keystore.p12` (CN=Rad, 2048-RSA, alias
`supmario63`, storepass read from the gitignored `third_party/mario63-keystore.pass`);
side-loading only.

## Known limits (see `../reports/FIX-scenes.md` §5)

* Not yet verified on a physical phone (no device attached to this machine).
* Ruffle's AVM1 support is good but not perfect: some sprite-scoped `attachMovie` linkage
  names (`5-1Puddle`, `6-6Water`…) log "non-registered character" in Ruffle, so some level
  props may be missing; the title screen, the attract level and scene navigation were all
  observed running on this host.
* 15 MB SWF + 30 MB wasm in a WebView is a real memory cost on low-end phones.