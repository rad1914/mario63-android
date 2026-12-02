# FINAL — "Super Mario 63" offline on Android (mario63-android)

Date of this revision: **2026-12-02** (America/Mexico_City), generation-3 orchestrator, unattended.
This file supersedes the generation-2 final report; that report's body is kept at the bottom for
the record and is marked **WRONG in one conclusion** (see "What generation 2 got wrong").

Contract §1 deliverables: **1** and **3**. Item **2** (a `./gradlew assembleDebug` Gradle project)
is not the shipped path — the chosen runtime needs no Gradle; the one-command rebuild lives in
`app-web/README.md`.

---

## 1. The bug the user reported, and its root cause

> *"the game is bugged — all scenes render at the same time"*

**Root cause (one line): the game is 100% ActionScript 2, and Adobe/Harman AIR's `mobileDevice`
profile — the one an Android APK must use — does not execute ActionScript 2, so not a single
`DoAction` tag of the SWF ever ran on the phone.**

Consequence, chain by chain (all cited in `reports/FIX-scenes.md`):

1. The SWF's root timeline *is* the scene list: 24 frames, 15 `FrameLabel`s (`Title` f7,
   `File Select` f8, `CourseSelect` f11, `Courseframe` f13, `LevelDesigner` f14, `GameOver` f15,
   `Intro` f17, `Ending` f22, `Credits` f23, `SecretEnding` f24 …), one scene clip per frame at
   depth 1. (`evidence/gen3_repro/root_frames.py`)
2. Scene changes exist **only** as `_root.gotoAndStop("<label>")` inside DoAction bytecode;
   `stop()` lives in frames 1/6/7/8/15/16; the loader gate is
   `percentloaded = _root.getBytesLoaded()/_root.getBytesTotal()*100`.
   (`evidence/gen3_ffdec/export/scripts/frame_*/DoAction.as`)
3. With AS2 dead, the movie plays its whole scene list as a plain 32 fps loop — reproduced
   deterministically by re-emitting the SWF with each DoAction body replaced by the AVM1 `End`
   action (`repro/work/super-mario-63-noas.swf`, montage `evidence/gen3_repro/noas_montage.png`).
   → "all scenes at once", no navigation, no input.

Evidence for the AS2 limitation (4 independent, observed sources):

* Adobe's official **"Device profiles"** capability table: ActionScript 2 → desktop Yes,
  extendedDesktop Yes, **mobileDevice No**
  (<https://help.adobe.com/en_US/air/build/WS144092a96ffef7cc16ddeea2126bb46b82f-8000.html>).
* **AIR 2.5 release notes** (accepted SO answer 6729443): "In AIR for Android … (However,
  ActionScript 2.0 is not supported.)" — so even an AS3 loader shim would not run it.
* **Harman tracker**: `airsdk/Adobe-Runtime-Support#576` "Would the Android Air's runtime ever be
  able to run AS2 code?" — closed, no fix.
* **Local check of the SDK we ship**: AVM1 method names (`attachMovie`, `createEmptyMovieClip`,
  `swapDepths`, `getBytesTotal`, `getBytesLoaded`, `loadVariables`) are present in
  `runtimes/air/linux-x64/…/libCore.so` and **absent** from both Android captive runtimes
  (`runtimes/air/android/device/{arm8,x86_64,x86}/Runtime.apk`), while AS3-era names are in all.

## 2. The fix and the shipping artifact

Runtime switched to **Path C**: ruffle-web 0.8.0 (Rust AVM1/AS2 engine → wasm) inside an Android
WebView, with an on-screen keyboard pad. The **game SWF is byte-identical** (never modified).

| Artifact | size | sha256 | md5 | status |
|---|---|---|---|---|
| `artifacts/super-mario-63-ruffle-web.apk` | 25,613,344 | `a282896fcdce030ff2c8051f03971b1ac8a4efe5cdd221b7f2a6370512abfb57` | `76f7ee518282919573c1c10a9f4e57a4` | **FIXED — new link <https://gofile.io/d/27PIGKOi>** (1.0.1, `com.rad.supmario63`) |
| `artifacts/super-mario-63-arm64-v8a.apk` (AIR) | 24,539,773 | `12298d17…` | — | **BUGGY, superseded, kept for the record** — old link <https://gofile.io/d/TMlb2njA> |
| `artifacts/super-mario-63-armeabi-v7a.apk` (AIR) | 23,603,922 | `593debe3…` | — | **BUGGY, superseded, kept for the record** — old link <https://gofile.io/d/WHxvhT5T> |

Old links keep serving the two broken AIR builds — say so when handing them out.
(`artifacts/super-mario-63-ruffle-web.apk.idsig` is apksigner's v4 signature sidecar, harmless.)

## 3. Proof status — exact honesty table

| Claim | Status | Evidence |
|---|---|---|
| The SWF is AVM1/AS2, v8, 450×300, 32 fps | **OBSERVED** (two official tools) | `evidence/swfdump_full.txt`; `evidence/gen3_repro/root_frames.py` (fps UI16 8.8 = `0x2000` → 32.0; gen-2's "0 fps" was a 1-byte read error, corrected) |
| AIR Android does not execute AS2 | **OBSERVED** | Adobe docs + AIR release notes + Harman #576 + `libCore.so` method-name comparison (§1) |
| The SWF plays one scene at a time in an AVM1 runtime | **OBSERVED** | Ruffle desktop `evidence/gen3_repro/ruffle_shot_{15s,45s,60s}.png` (3 different scenes over time) |
| The same SWF **with scripts disabled** reproduces the user's symptom | **OBSERVED** | `evidence/gen3_repro/noas_montage.png`, `noas_mean.png` |
| The shipped payload (index.html + ruffle.js + wasm + SWF) plays in a browser engine | **OBSERVED** | `evidence/gen3_repro/chromium_webkit_test2.log` ("Ruffle WASM module has been initialized", "Used renderer: wgpu-webgl", "Loading SWF file super-mario-63.swf"); `webview_run2_seq{1,2,3}.png` (3 distinct frames) |
| Keyboard input reaches the game | **OBSERVED** (host, real key event) | `webview_chromium_after_enter.png` — scene changed |
| New APK structure/signing | **OBSERVED PASS** | `sh scripts/verify-webview-apk.sh` → exit 0; `evidence/gen3_repro/verify_webview_apk.txt` |
| The new APK works **on a phone** | **NOT VERIFIED — no adb device attached** | `adb: no devices/emulators found` |
| The on-screen pad's synthetic key events work on a phone | **NOT VERIFIED on device** (pad is drawn in the host screenshot; only real key events were tested) |
| Full gameplay fidelity in Ruffle (every `attachMovie` symbol) | **NOT VERIFIED** — Ruffle logs `Tried to instantiate a non-registered character '5-1Puddle'/'6-6Water'…` for sprite-scoped linkage; title/attract/navigation observed OK | `evidence/gen3_repro/ruffle_run1.log` |

## 4. What generation 2 got wrong

The generation-2 final report said the runtime "cannot be verified" here and implied only an
empirical gap. In fact the AIR route was **architecturally impossible** for this asset, and it
could have been ruled out from Adobe's own documentation before spending a 30-minute double
build on it. The one thing gen-2 got right and that still stands: the SWF analysis (AVM1, no
external game loaders, offline-safe) and the toolchain staging.

## 5. Disk / watchdog summary (generation 3)

* Start: 3,687,064 KiB free (~3.5 GiB) → never below the 1.5 GiB watchdog; **no cleanup needed**.
  Nothing was deleted; `/root/.gradle` (645 MB) was left in place.
* Added: `third_party/ruffle/` (~14 MB + 30 MB selfhosted), `third_party/ffdec/` (~24 MB +
  100 MB extracted), `evidence/gen3_*` (~120 MB of screenshots/exports), `app-web/` (44 MB of
  assets), the new APK (25 MB). End of run: 3.53 GB free.

## 6. Reports map

`reports/FIX-scenes.md` (**this bug: reproduction, comparison, root cause, fix, proof, unknowns**) ·
`DECISIONS.md` (path decisions + evidence, gen-2) · `reports/W2-analysis.md` (asset) ·
`reports/W3-runtime.md`, `reports/W4-project.md`, `reports/W5-verify.md` (gen-2, AIR route) ·
`app-web/README.md` (**the fixed build**) · `app/README.md` (**bug warning + fixed-build pointer**) ·
`scripts/verify-webview-apk.sh`, `scripts/verify-apk.sh` · `evidence/gen3_repro/` (all gen-3
evidence) · `STATUS.md` (chronological log).

## 7. User's next commands

```sh
cd /root/Documents/deepseek-harness/default-workspace/mario63-android
adb install -r artifacts/super-mario-63-ruffle-web.apk      # attach the phone first
```
**Delete the old AIR app first** (same game name) unless its package differs — it does
(`air.com.rad.supmario63` vs `com.rad.supmario63`), so both can be installed side by side.
Open **Super Mario 63**, plug in a keyboard/gamepad or use the on-screen pad, and confirm:
loading screen → title screen → menus. If anything fails: `adb logcat | grep -i sm63` and, in a
desktop browser, `http://127.0.0.1:<port>` console output (see `reports/FIX-scenes.md` §6).

---

<details>
<summary>Generation-2 final report (2026-12-01, kept for the record — see §4)</summary>

Deliverables were the two AIR APKs; runtime chosen was Path B (AIR 51.3.4.1 captive runtime,
staged from archive.org because airsdk.harman.com is DNS-unreachable from this network).
Path A (NDK + ruffle_core) was rejected on disk/RAM grounds (4.88 GiB free, ~1.78 GiB RAM).
Gameplay was reported as **NOT VERIFIED** (the Linux `adl` refuses to launch without a commercial
licence; no phone attached) — which was honest about the *evidence* but missed that the route
itself was impossible for AS2 content. Structural checks passed: zip OK,
`AndroidManifest.xml` 5,728 B, `classes.dex` 530,064 B, `resources.arsc` 59,208 B,
`lib/<abi>/libCore.so`, `assets/super-mario-63.swf` (byte-identical), launchable
`air.com.rad.supmario63.AIRAppEntry`. `adb install` attempted → no device. Host-side adl proof:
negative (commercial-licence banner, 0 X windows). Disk: 4,841,668 → 4,136,088 KiB free, no
cleanup needed.

</details>