# Pad revamp — v1.0.12 (2026-12-04)

User request, verbatim: *"let jump button same action as circular control up fluid button
next to jump let revamp add shift control disable double tap hide"*, clarified in-session as:

1. **"jump button same action as circular control up"** → A (JUMP) must also send
   `ArrowUp` (38), the very key the floating stick sends when pushed up.
2. **"fluid button next to jump"** → the FLUDD button belongs next to JUMP.
3. **"revamp / overhaul"** → re-lay the whole cluster.
4. **"add shift control"** → a Shift button.
5. **"disable double tap hide"** → the double-tap that hid the pad must go.

## What the game actually does (verified in its own AS2)

`evidence/gen3_ffdec/export/scripts/` was re-read key by key. Two of the old pad's labels
were **wrong**:

| Key | What the pad claimed | What the game really does | Evidence |
|---|---|---|---|
| `Z` (90) | "FLUDD" | **dive / talk / read signs / skip text** | `DefineSprite_1120/frame_3/DoAction.as:18`, `DefineSprite_1013_CodedSign:8`, `DefineSprite_186:47`, `DefineSprite_648:50` |
| `C`/`Space` | "jump" | jump **AND** every FLUDD nozzle (H hover, R rocket, T turbo) | `frame_4/DoAction.as:133,664,755,930` |
| `Shift` (16) | — | switch FLUDD nozzle, edge-triggered | `frame_4/DoAction.as:51-59` |
| `X` (88) | spin | spin ✓ | `frame_4/DoAction.as:648` |
| arrows | move | move ✓ (+ front-flip/look-up/doors on Up) | `DefineSprite_1105/frame_1/DoAction.as:175`, `DefineSprite_968_MainDoorClip/frame_3:10` |

So the FLUDD spray was reachable only through the jump key all along, and the button
labelled "C · FLUDD · Z" was really the talk/dive key.

## New pad (v1.0.12)

Bottom-right arc for the right thumb: **A JUMP** (92 px, in the corner) sends
`C + Space + ArrowUp`; **FLUDD** (`C + Space`, the real spray key) sits immediately left of
it so the thumb rolls A ↤ FLUDD without leaving the cluster; **B SPIN** above A; **⇧ NOZZLE**
above FLUDD; **USE (Z)** above that. MENU/zoom stay top-right, and the **HIDE/SHOW** chip
moved to the top-left (the old bottom-right spot collided with the new arc). The chip says
what the next tap does.

Removed: `stage.addEventListener("dblclick", …)` — two quick taps on the game used to hide
every control with no visible affordance. Double-tap *zoom* was already dead (viewport meta,
`setSupportZoom(false)`, `touch-action:none`), so nothing else changed.

## Verification (host, no device attached)

* **Regression** `host-test/site/www/test-stuck.html` against the SHIPPED page through the
  SHIPPED `LocalHttpServer`, in real Chromium (`--dump-dom`): **47/47 lines**, new cases
  K1–K7 (per-button keys + codes, multi-touch), S1–S10 (stick), T1–T7 (toggle, chip label,
  dblclick inert). Hard assertions 8/8 — see `evidence/pad_v112/regression_v112.txt`.
* **Layout**: screenshots at 800×400 and 640×360 — `evidence/pad_v112/pad_800x400.png`,
  `pad_640x360.png`. The game itself renders behind the pad ("loaded – press A / tap START"),
  which also proves ruffle-web boots in this Chromium.
* **Game runs**: `third_party/ruffle/ruffle` (desktop 0.8.0) under Xvfb :99 loads the same
  SWF, passes its "unwanted site" screen after key input and reaches the title screen
  (`evidence/pad_v112/game_0*.png`, `ruffle_desktop.log`). Host visual proof of *gameplay*
  stays **inconclusive** (the title screen is an attract loop, so scene changes cannot be
  attributed to a key press) — the honest on-device test remains outstanding.
* **APK**: `artifacts/super-mario-63-ruffle-web.apk` v1.0.12 (versionCode 112, 25,564,248 B,
  sha256 `0b3bbfb1971442a451c4468e6f0a91e68d8b516d13a5d31159dfd177cb317571`,
  md5 `506e25003f7b82bc449f0c40aba2f8c2`). `scripts/verify-webview-apk.sh` exit 0: manifest
  112/1.0.12, zip OK, apksigner v1+v2+v3 OK, `assets/www/index.html` 24,043 B byte-identical,
  SWF sha256 `ffce8a27…` identical. NOTE: `app-web/AndroidManifest.xml` now carries the
  version — aapt2 link's `--version-code/--version-name` does **not** override a manifest
  that already declares them (v1.0.11 shipped 111 because of exactly that).

## Known risk, stated plainly

A now sends `ArrowUp` as well. In-game that is the wanted front-flip/door/look-up input;
**in the game's menus it also moves the selection up**, because the game reads the same key
there. If that annoys, the fix is one attribute (`data-key3` off) — or a "menus only"
guard, which needs the game's menu state and is deliberately not guessed.
