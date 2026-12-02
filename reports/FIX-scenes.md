# FIX — "all scenes render at the same time" (generation 3)

Date: 2026-12-02 (America/Mexico_City), generation-3 orchestrator, unattended.
Project: `/root/Documents/deepseek-harness/default-workspace/mario63-android`.

---

## 0. TL;DR

| Item | Answer |
|---|---|
| Root cause | **Adobe/Harman AIR's `mobileDevice` profile does not execute ActionScript 2.** The game is 100% AVM1/AS2 — 19 `DoAction` tags, 0 `DoABC` — and those 19 tags hold *all* of its logic (`stop()` on frames 6/7/8/15/16, every `_root.gotoAndStop("Title"/"Courseframe"/…)`, the `getBytesLoaded()/getBytesTotal()` preloader gate, scene attach/remove). With none of them running, the root timeline simply plays through its 24 **scene-labelled** frames at 32 fps and loops → the 24 scenes flash/stack one after another and nothing responds to input. |
| Fix | Replace the runtime: same byte-identical SWF, now played by **ruffle-web (Rust AVM1/AS2 engine compiled to wasm) inside an Android WebView**, with an on-screen keyboard pad because the SWF has no touch code. Contract Path C. |
| New artifact | `artifacts/super-mario-63-ruffle-web.apk` (25,613,344 B, sha256 `a282896f…abfb57`, md5 `76f7ee51…e57a4`, versionName **1.0.1**, package `com.rad.supmario63`) — **fresh gofile link <https://gofile.io/d/27PIGKOi>** |
| Old links (BUGGY, keep serving the broken build) | <https://gofile.io/d/TMlb2njA> (arm64 AIR), <https://gofile.io/d/WHxvhT5T> (v7a AIR) |
| Proof status | Root cause: **observed** (3 independent sources). SWF plays one scene at a time in an AVM1 runtime: **observed** (Ruffle desktop native + Ruffle wasm in Chromium). New APK structure: **observed PASS**. New APK *on a phone*: **NOT VERIFIED — no adb device attached**. |

---

## 1. What the user saw, and why

`evidence/gen3_ffdec/export/scripts/frame_*/DoAction.as` + `evidence/gen3_repro/root_frames.py`:

* The SWF's **root timeline is the game's scene list** — 24 frames, 15 of them `FrameLabel`-tagged:
  `Title`(f7) `File Select`(f8) `CourseSelect`(f11) `MiniCourseSelect`(f12) `Courseframe`(f13)
  `LevelDesigner`(f14) `GameOver`(f15) `Intro`(f17) `Intro2`(f18) `BowserBattle2`(f19)
  `KamekBattle2`(f20) `BowserBattle3`(f21) `Ending`(f22) `Credits`(f23) `SecretEnding`(f24).
* Each scene frame places its content at depth 1 and removes it on the way out
  (frames 1–6 place the loader tiles at depths 1…348/1480/5377/6659…6685 and remove them).
* Scene changes are **only** `_root.gotoAndStop("<label>")` *inside DoAction bytecode*
  (13 such calls on the root timeline alone, e.g. `frame_3/DoAction_3.as:441,456,496,…`,
  `frame_10/DoAction.as:2,7`, `frame_16/DoAction.as:19`).
* `stop()` appears in `frame_1`, `frame_6`, `frame_7`, `frame_8`, `frame_15`, `frame_16`.
* Header facts re-measured from the decompressed FWS: stage **450×300 px** (9000×6000 twips),
  framerate **32.0** (UI16 8.8 fixed = `0x2000`; generation 2's "stored frame rate 0" was a
  1-byte read error — corrected here), frame count 24.

So if the ActionScript never executes, the movie runs its whole scene list as a plain
24-frame loop: **all scenes, one after another, none of them stopping, no navigation, no input**.
That is exactly the report "all scenes render at the same time … the game does not load/play".

---

## 2. Reproduction and the comparison that located the bug

Ordered as the mission required, run on `Xvfb :99` (already running).

### 2a. JPEXS FFDec 26.6.0 — available for analysis, **not executable here**

Downloaded `ffdec_26.6.0.zip` (23,557,555 B, sha256 `91ca988d…f5c2615`) from
`github.com/jindrapetrik/jpexs-decompiler`, extracted to `third_party/ffdec/`, run on Java 17:

* `java -jar ffdec.jar --help` → no player subcommand; the player lives in the GUI
  (`com/jpexs/decompiler/flash/gui/player/PlayerControls.class`).
* GUI opened on `DISPLAY=:99` with the SWF → loaded, tree + "SWF preview (Internal viewer)"
  showing 24 frames / `{00:00.75}` (i.e. 24 frames ÷ 32 fps).
* Pressing **Run (F6)** — the mission's intended player path — produces
  **"Error: Flash Player projector not found. Please configure…"**
  (`evidence/gen3_repro/ffdec_seq1.png`, `ffdec_seq2.png`). FFDec's player is a *wrapper around the
  Adobe Flash Player standalone projector*, which is end-of-life since 2021 and is not installed
  and cannot be legitimately obtained. **The internal viewer only renders static frames** (it
  showed the preloader frame's coin `= 0`), so it cannot answer the "does it play" question.
* FFDec was still used, and used hard, for **static proof**: `-export script,symbolClass,text`
  → `evidence/gen3_ffdec/export/` (8,835 decompiled AS2 scripts, 1,223 script folders).

### 2b. Ruffle desktop 0.8.0 (x86_64-linux-gnu) — **an independent AVM1 interpreter**

`third_party/ruffle/ruffle-0.8.0-linux-x86_64.tar.gz` (sha256 `3b11e856…99bfb79`),
launched on `DISPLAY=:99` against an unmodified copy (`repro/work/super-mario-63.swf`,
sha256 `ffce8a27…90e743`):

```
INFO ruffle_core::context: Loaded SWF version 8, resolution 450x300 @ 32 FPS
```

Screenshots (`evidence/gen3_repro/`): `ruffle_shot_15s.png` (logo + sky level + START),
`ruffle_shot_45s.png` (vine level), `ruffle_shot_60s.png` (a **different** scene — the
title-screen attract demo changed, i.e. the game advanced scenes on its own).
The game's own `trace()` output streams in the log (`avm_trace: Position … Frame …`,
`Running off of an unwanted site... Originally obtained from Newgrounds.com`).

**Conclusion of 2b: a correct AVM1 runtime shows ONE scene at a time and the game runs.
The SWF/rip is sound. The defect is not in the file we ship.**

### 2c. Controlled experiment — the SWF with its scripts switched off

`repro/work/strip_doaction.py` builds `repro/work/super-mario-63-noas.swf`: the same tag stream
(12,322 tags, 24 ShowFrames, 128 PlaceObject, 126 RemoveObject, 15 FrameLabels — verified),
with each of the 19 `DoAction` bodies replaced by the AVM1 `End` action (`0x00`). Original file
untouched. Ruffle on it:

* 30 rapid screenshots, 90 ms apart → `evidence/gen3_repro/noas_montage.png`: the movie
  flip-books between the **"Loading Game"** screen (coin `= 0`, the same trace message) and
  **empty/other scene frames**, forever, never reaching the title.
* `noas_mean.png` is the mean of those 30 frames — literally "several scenes stacked on one screen".

That is the user's symptom, produced deterministically by removing nothing but the ActionScript.

### 2d. Second, independent AVM1 engine for the fixed payload

Ruffle **wasm** (the engine the fix ships) in Chromium on `DISPLAY=:99` against the exact
asset tree of the new APK — see §4.

---

## 3. Root cause — evidence chain (all observed, nothing inferred about the device)

1. **Adobe's own AIR documentation.** "Device profiles" capability table,
   <https://help.adobe.com/en_US/air/build/WS144092a96ffef7cc16ddeea2126bb46b82f-8000.html>
   (fetched 2026-12-02): row **ActionScript 2** → `desktop: Yes`, `extendedDesktop: Yes`,
   **`mobileDevice: No`**. `mobileDevice` is the profile an Android APK must be packaged under
   (same page: "if you do not include the mobileDevice profile, you cannot package your
   application as an Android APK").
2. **Adobe AIR 2.5 release notes**, quoted in the accepted StackOverflow answer
   (`api.stackexchange.com/2.3/answers/6729443?site=stackoverflow`, answer id 6729443, score 2,
   accepted): *"In AIR for Android, you can use the Loader class to load a SWF file and execute
   its code. **(However, ActionScript 2.0 is not supported.)**"* — so even an AS3 loader shim
   cannot run this SWF's code on the phone.
3. **Harman's own tracker**: github.com/airsdk/Adobe-Runtime-Support issue **#576**
   "[Question] Would the Android Air's runtime ever be able to run AS2 code?" (created
   2021-01-04, **closed**, no fix). The asker reports the same negative result and cites the
   same Adobe profile table.
4. **Local, on-this-machine proof inside the SDK we ship.** `strings` comparison of the runtimes
   in `third_party/airsdk-51.3.4.1/`:

   | AVM1-only API (method name) | android arm64 `libCore.so` | android x86 | **linux-x64 libCore.so** |
   |---|---|---|---|
   | `attachMovie` | 0 | 0 | **1** |
   | `createEmptyMovieClip` | 0 | 0 | **3** |
   | `swapDepths` | 0 | 0 | **3** |
   | `getBytesTotal` | 0 | 0 | **1** |
   | `getBytesLoaded` | 0 | 0 | **1** |
   | `loadVariables` | 0 | 0 | **1** |
   | `Selection` | 0 | 1 | **2** |
   | control: `MovieClip` | 1 | 1 | 3 |
   | control: `Stage3D` | 1 | 1 | 6 |

   (game code actually calls `attachMovie` — 6 script files — `createEmptyMovieClip`,
   `swapDepths`, `getBytesLoaded`, `getBytesTotal`.) The AVM1 method tables are **absent from
   both Android captive runtimes and present in the Linux desktop one**. The wrapper class
   `AVM1Movie`/`AVM1MovieClass` exists in all three builds, i.e. the Android runtime can *wrap*
   an AVM1 movie structurally but carries no interpreter for its bytecode.
   Caveat stated honestly: this is a string-table observation, not a disassembly of the
   interpreter; combined with 1–3 it is conclusive for practical purposes.

**Therefore:** the two APKs generation 2 uploaded could never have played this game. They are
architecturally, not incidentally, wrong for this asset. No descriptor/`adt` flag change could
have fixed it, which is also why the reported symptom is not a "tuning" symptom.

---

## 4. The fix

`app-web/` — a small, dependency-free Android app (no Gradle, no AndroidX, no NDK):

| File | Role |
|---|---|
| `src/com/rad/supmario63/MainActivity.java` | full-screen landscape WebView, immersive, hardware-keyboard pass-through |
| `src/com/rad/supmario63/LocalHttpServer.java` | read-only static server on `127.0.0.1` serving the app's assets (`/` → `www/index.html`) with `application/wasm`, `text/javascript`, `application/x-shockwave-flash` MIME types |
| `assets/www/index.html` | ruffle-web player page + on-screen keyboard pad |
| `assets/www/ruffle/*` | ruffle.js 0.8.0 + both wasm builds (`ruffle_web_bg`, `wasm_mvp_bg`) + licences, unmodified from the official release |
| `assets/www/super-mario-63.swf` | the **byte-identical** game (sha256 `ffce8a27…90e743`, same as `app/`, `assets/` and the read-only source) |
| `build.sh` | one-command build: aapt2 → javac(Java 8 / API 34) → d8 → zip → zipalign → apksigner |

Why a local HTTP server: `ruffle.js` fetches its wasm and uses
`WebAssembly.instantiateStreaming()`; neither works from `file:///android_asset` in a WebView
(the MIME type cannot be set and XHR/fetch on `file:` is blocked). Loopback only, nothing
leaves the phone.

On-screen pad (the SWF has no touch code, and its own on-screen "CONTROLS" text names WASD +
Space): the pad dispatches real `KeyboardEvent`s on the player element for the codes the game
actually polls (`evidence/gen3_ffdec/export/scripts`: 37/38/39/40 arrows, `C`=67 jump,
`X`=88 spin, `Z`=90 FLUDD, `P`=80 menu, `Shift`=16, PageUp/PageDown zoom):
◀ ▲ ▼ ▶ dpad, **A** jump, **B** spin, **C** FLUDD, ⏸ menu, +/− camera zoom, and a *pad* toggle.

### Host-side proof of the exact payload (this is the strongest evidence available here)

`repro/host_assets_server.py` serves `app-web/assets/` with the **same URL space** the Java
server uses, and Chromium (the same engine family as Android WebView) ran it on `DISPLAY=:99`:

* Console (`evidence/gen3_repro/chromium_webkit_test2.log`):
  * `Ruffle WASM module has been initialized`
  * `New Ruffle instance created (Version: 0.8.0 | WebAssembly extensions: ON | Used renderer: wgpu-webgl)`
  * `Loading SWF file super-mario-63.swf`
  * `[.WebGL…] GPU stall due to ReadPixels` → it is actively rendering through WebGL.
* Asset requests (`evidence/gen3_repro/host_assets_server.log`), in order:
  `/index.html`, `/ruffle/ruffle.js`, `/ruffle/ruffle_web_bg.QDRSAAAZ.wasm`,
  `/super-mario-63.swf`.
* Screenshots: `webview_chromium_30s.png` (title scene + dpad/A/B/C pad drawn),
  `webview_run2_35s/seq1/seq2/seq3.png` — three **different** frames a few seconds apart
  (the attract demo is playing, i.e. continuous execution, one scene at a time).
* **Input observed**: a real keypress (Enter, sent as a genuine X event) changed the title
  background from the sky level to the cave scene (`webview_chromium_after_enter.png`).
  Hardware keyboards/gamepads are wired through `dispatchKeyEvent`, so those work by the same path.
* The host test also caught a real bug before shipping: the SWF was initially outside the
  server's `www/` root and 404'd; it was moved to `assets/www/super-mario-63.swf`.

### Structural verification (no device needed)

`sh scripts/verify-webview-apk.sh artifacts/super-mario-63-ruffle-web.apk` → **exit 0, all PASS**:
zip integrity, manifest (2,832 B), `classes.dex` (DEX v035, contains `MainActivity` +
`LocalHttpServer`), `resources.arsc`, the SWF + both wasm engines present in `assets/`,
launchable activity `com.rad.supmario63.MainActivity`, launchable label "Super Mario 63",
APK signature verified under v1+v2+v3, `zipalign` verification successful,
assets SWF sha256 identical to the original. Output kept in
`evidence/gen3_repro/verify_webview_apk.txt`.

---

### Why there is one APK instead of two ABIs

The mission's step 5 assumed the AIR build (`-arch armv8|armv7`) would be rebuilt. The fix changes
runtime, and the new app contains **no native libraries at all** (`unzip -l` shows no `lib/`
entries): the AVM1/AS2 engine is wasm inside the WebView, and the only machine code is
`classes.dex`. A single `arm64+armv7+x86_64`-independent APK therefore covers every phone, so
there is nothing to build "per ABI". Rebuilding the two AIR APKs was deliberately **not** done —
it would only reproduce the broken build.

## 5. What is UNVERIFIED (honest)

| Claim | Status |
|---|---|
| Root cause (AIR mobile does not run AS2) | **Observed** — Adobe docs + AIR release notes + Harman issue #576 + SDK string comparison |
| The SWF plays, one scene at a time, in an AVM1 runtime | **Observed** — Ruffle desktop (native) and Ruffle wasm (Chromium), screenshots above |
| The new APK installs and the game plays **on the user's phone** | **NOT VERIFIED — no adb device is attached** (`adb: no devices/emulators found`, `evidence/gen3_repro/verify_webview_apk.txt`) |
| The on-screen touch pad fires the right keys on a phone | **NOT VERIFIED on device** — rendered in the host browser screenshot; input verified only through real key events, not through the pad's synthetic events |
| Ruffle's AVM1 completeness for the whole game | **NOT VERIFIED.** Ruffle logs `Unable to attach 'undefined'` / "Tried to instantiate a non-registered character '5-1Puddle'/'6-6Water'…" for some `attachMovie` calls (sprite-scoped `ExportAssets` linkage), so some level props may be missing; the title screen, attract level and scene navigation were all observed working. |
| Behaviour of the free Harman tier on this new path | **N/A** — no AIR runtime is involved any more; there is no splash-screen/licence question |
| Performance / memory on a low-end phone | **NOT VERIFIED** — 15 MB SWF + 30 MB wasm in a WebView is a real memory cost |

---

## 6. Files and commands

```
reproduce (no AS):  python3 repro/work/strip_doaction.py   # writes super-mario-63-noas.swf
reproduce (Ruffle): DISPLAY=:99 third_party/ruffle/ruffle --graphics gl --width 450 --height 300 repro/work/super-mario-63.swf
payload proof:      python3 repro/host_assets_server.py 8765 &   +   chromium http://127.0.0.1:8765/index.html
build the APK:      sh app-web/build.sh
verify:             sh scripts/verify-webview-apk.sh
upload:             curl -F 'file=@artifacts/super-mario-63-ruffle-web.apk' https://store-na-phx-5.gofile.io/contents/uploadfile
```

## 7. Handoff / next step

Install `artifacts/super-mario-63-ruffle-web.apk` on the phone (side-load, allow unknown apps),
open **Super Mario 63**, tap **A** on the pad (or plug in a keyboard and press C/Enter/arrow
keys). Expected: game's own loading screen → title screen with the attract demo → menu.
If it shows the loading screen forever, `adb logcat | grep -i sm63` / Chromium console will say
whether the wasm or the SWF failed; if it shows the title but a level lacks props, that is the
Ruffle AVM1 gap noted in §5 and would need a newer Ruffle build.