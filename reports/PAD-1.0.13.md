# Stick down disabled — v1.0.13 (2026-12-05)

User request, verbatim: *"let disable circle control down function"*.

In the user's own vocabulary from v1.0.12 ("jump same action as circular control up"),
the **circle/circular control** is the floating analog stick, and its "down function"
is the `ArrowDown` it sends when pushed down.

## Change (one line of behaviour, nothing else)

`app-web/assets/www/index.html`, `stickUpdate()`:

```js
if (ny < -AXIS) want.up = true;   // else-if down removed in v1.0.13: no ArrowDown
```

The knob still follows the thumb and the ring still shows the push (verified:
knob moves to 100,256 for a full-down push), so the stick *feels* identical —
only the key that reaches the game changed: pushing down now sends **nothing**.
Up/left/right, diagonals, dead zone and the release path are untouched.

## Why this is safe to do blind

The action buttons are untouched: A still sends `C+Space+ArrowUp` (the v1.0.12
open risk is unchanged and still documented, not reintroduced by this change).
The only behavioural delta is `want.down`, which can no longer become true.

## Verification (host, no device attached)

* **Regression** `host-test/site/www/test-stuck.html` against the SHIPPED page through
  the SHIPPED `LocalHttpServer`, in real Chromium (`--dump-dom`): **48/48 lines**,
  including the new/changed cases — S3 diagonal → right only, **S8 full down →
  (none) with the knob still at 100,256 (visual ok)**, S8b up-after-down →
  `ArrowUp` (axis still alive), S9/S10 release + no-opposites. All K1–K7 button
  cases and T1–T7dbl toggle cases unchanged and passing.
  Evidence: `evidence/pad_v113/regression_v113.txt`.
* **Layout**: screenshots at 800×400 and 640×360 — `evidence/pad_v113/pad_800x400.png`,
  `pad_640x360.png`. The game renders behind the pad (Ruffle's "unwanted site"
  screen, "loaded – press A / tap START"), which also proves ruffle-web boots in
  this Chromium. The pad looks identical to v1.0.12 — only key behaviour changed.
* **APK**: `artifacts/super-mario-63-ruffle-web.apk` v1.0.13 (versionCode 113,
  25,564,248 B, sha256 `2eff1bf2ccceff44fa6ef90f1af4208232fac5fe0b3aaf72bcddfe6fba44c248`,
  md5 `d17be51d47d09275525d2834a581e5b2`). `scripts/verify-webview-apk.sh` exit 0:
  manifest 113/1.0.13, zip OK, apksigner v1+v2+v3 OK, zipalign OK, `assets/www/`
  holds exactly the 8 shipped entries (no test page), SWF sha256 `ffce8a27…`
  identical to the original, `assets/www/index.html` 24,331 B byte-identical to
  the source.

## Known risks, stated plainly

* The honest on-device test is still outstanding (no phone attached): the host
  proof is the page- and server-level regression above plus the APK structure.
* v1.0.12's open risk stands unchanged: A sends `ArrowUp`, which in the game's
  menus also moves the selection up.
* gofile: the upload API answered `noServer` at publish time; the APK is on GitLab
  and the upload is retried separately.