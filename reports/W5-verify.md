# W5 Verification — mario63-android APKs (contract §4, §1)

Date: 2026-12-01, unattended, no physical device. Raw outputs:
`evidence/w5_verify_arm64.txt`, `evidence/w5_verify_v7a.txt`, `evidence/w5_apk_hashes.txt`,
`evidence/adb_devices.txt`, `evidence/adb_install_attempt.txt`,
`evidence/swfdump_full.txt` (+ a swfdump census on it below), `scripts/verify-apk.sh`.

## 1. Structural checks — BOTH PASS (`unzip -t`, aapt2 dump badging)

| Check | arm64-v8a | armeabi-v7a |
|---|---|---|
| file size | 24,539,773 | 23,603,922 |
| sha256 | `12298d171d69b583221ec1371f1e864cfa729d060e645fa08cfb911a1f4aef19` | `593debe3f639dc5c9b0ab0dec0d9ad2d88f9306b346e3b689bc5112d9f481023` |
| zip integrity (`unzip -t`) | No errors detected | No errors detected |
| `AndroidManifest.xml` (binary) | 5,728 B ✔ | 5,728 B ✔ |
| `classes*.dex` | classes.dex 530,064 B ✔ (1 dex) | classes.dex 530,064 B ✔ (1 dex) |
| `resources.arsc` + `res/` | 59,208 B ✔ | 59,208 B ✔ |
| `lib/<abi>/*.so` (AIR runtime) | `lib/arm64-v8a/libCore.so` 21,854,960 B ✔ | `lib/armeabi-v7a/libCore.so` 15,370,116 B ✔ |
| SWF in `assets/` | `assets/super-mario-63.swf` 15,228,689 B ✔ (== source size) | same ✔ |
| launchable activity (aapt2) | `air.com.rad.supmario63.AIRAppEntry` ✔ | same ✔ |
| label / versions | "Super Mario 63", 1.0.0 (code 1000000), minSdk 21, targetSdk 36, compileSdk 34 | same |

Both APKs are signed (v1 scheme: `META-INF/CERT.RSA` + `MANIFEST.MF`, `unzip -t` clean) with
the self-signed `CN=Rad` certificate — side-load friendly, not Play-Store upload-signing ready.

## 2. `adb install` attempt — NO DEVICE (observed)

```
$ adb devices
List of devices attached                      # (empty)

$ adb install -r artifacts/super-mario-63-arm64-v8a.apk
adb: no devices/emulators found
```

Nothing is installed anywhere; `adb install` could not be exercised beyond this.

## 3. Host-side "does the SWF play" proof — ATTEMPTED, NOT ACHIEVED

- **ADL (AIR desktop simulator):** libraries staged first (`third_party/air-host-libs/`:
  libxml2.so.2 2.9.14 + ICU 67 + ICU 72 lifted from this host's container image layers).
  Result observed, twice, on private Xvfb displays :100/:101:
  `Adobe AIR - Linux runtime is limited to use by commercially licensed developers`,
  then exit code 0 after ~45-50 s with **zero X windows ever created**
  (`xwininfo -root -tree` children=0 at t=5…30s; screenshots stay pure black —
  `evidence/adl_proof_50s.png`, `evidence/adl_proof2.log`).
  Harman's free AIR tier does not license the **Linux desktop** runtime, so the game cannot be
  executed on this host through the official toolchain at all. Ruffle-desktop (Path A/C family)
  is not present on this host and no display GPU stack was set up for it either.
- **Static second opinion (Adobe's own `swfdump` 3.2.3, from the AIR SDK):** 959,261 lines of
  tag dump (`evidence/swfdump_full.txt`) confirm, independently of W2's parser:
  `version="8"`, `framerate="32.0"`, `size="9000x6000"` (450×300 px), `compressed="true"`,
  `<!-- framecount=24 -->`, and decisively `actionScript3="false"` → **AVM1/AS2 confirmed by a
  second, official tool**. Root-timeline 24 frames; ~69,630 `ShowFrame` occurrences include
  nested sprite timelines (2,269 `DefineSprite`), which is normal for a game movie.
  W2's "19 DoAction tags" is from its own parser (this swfdump build does not dump AVM1 action
  bodies, so it neither confirms nor contradicts the count); zero `DoABC` in both sources.
- **External references refined:** the URL strings are not loaders. Adobe's dump shows them
  inside **static text fields** (`DefineEditText` CDATA): `http://runouw.sheezyart.com/` in the
  credits panel and `http://runouw.freeforums.org` ×4 in help/link panels. They are displayed
  HTML text (and clickable links in those text fields), not `loadMovie`/`URLLoader` targets —
  W2's "not a showstopper for offline" verdict holds, with the mechanism now precisely observed.

**Honest statement for the contract §4.4: the game was NOT observed running anywhere.** The
APK is proven structurally and the runtime family is proven to be the right one (AVM1 confirmed,
SDK verified, packages embed AIR's `libCore.so` for the right ABIs), but "it boots and plays
Super Mario 63" is **UNVERIFIED** until a phone or tablet runs it. Nothing here claims otherwise.

## 4. What the user must check on-device (exact steps)

```sh
adb install -r artifacts/super-mario-63-arm64-v8a.apk     # or the armeabi-v7a build
# ...or copy the APK to the phone and open it (enable "install unknown apps" for the
# file manager if Android asks).
```
Then: open **Super Mario 63** from the launcher → expect the (Harman free-tier) splash screen →
the game's own preloader/title screen → press Start. Expected behaviour and gotchas:

- **Controls:** this SWF is a keyboard/mouse game (AVM1 AS2). AIR on Android maps a *hardware*
  keyboard or a Bluetooth/USB gamepad to the stage key events. A phone **touchscreen alone will
  not drive Mario** — the game never implements touch controls itself. Connect a keyboard
  (USB-OTG/BT) or pad, or use an OS-level key-remapper. (This is a limitation of the asset, not
  of the packaging; contract asked for touch controls on Path C, which is the documented unused
  fallback.)
- **Orientation:** descriptor locks landscape with the 450×300 stage letterboxed/scaled to the
  screen (`renderMode auto`).
- **Audio:** music references are static text; the embedded sounds (2,269 `SoundStreamHead2` +
  normal audio tags) are in the SWF and play offline. Any live link would fail silently offline.
- If the app crashes instantly on a *very* new Android (targetSdk 36): that is an AIR-vs-new-OS
  issue, report back with `adb logcat | grep -i air` lines.

## 5. Verdict

Structurally deliverable APKs exist and validate. The one thing contract §4.4 asked to prove
(actual gameplay) is explicitly **not proven**; the blocker is the Harman free tier barring the
Linux runtime, plus no phone being attached. Everything needed to finish the proof is in
`artifacts/` + `app/README.md`'s commands.