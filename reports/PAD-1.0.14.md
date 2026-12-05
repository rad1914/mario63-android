# DOWN button + comfortable grid — v1.0.14 (2026-12-05)

User request, verbatim: *"let set button for down key let rearrange buttons comfortable"*.

Two things: since the floating stick stopped sending `ArrowDown` in v1.0.13, the
player needs **a button for the down key**, and the action cluster should be
**re-arranged comfortably**.

## What the game does with DOWN (verified in its own AS2)

* `_root.KeyDOWN()` is `Key.isDown(40)` — `evidence/gen3_ffdec/export/scripts/frame_2/DoAction_2.as:118-133`.
* The view scroll reads the same key: `frame_5/DoAction.as:235` (`isDown(40) && !isDown(38)` → scroll down).

So the new **▼ DOWN** button (`#bDown`, `data-key="ArrowDown"`, code `ArrowDown`,
violet tint) restores exactly the input the stick no longer sends.

## The comfortable grid (same right thumb, less travel)

The old v1.0.12 arc was a long diagonal the thumb had to travel along. v1.0.14
keeps the same corner but groups the buttons by how often they are used, in a
compact two-column grid the thumb fans out of:

```
  ⇧ NOZZLE   USE Z        ← cold (occasional)
  ▼ DOWN     B SPIN       ← warm
  FLUDD      A JUMP       ← hot, A in the corner, biggest (unchanged)
```

Geometry was checked numerically for both layouts (base and the ≤620px media
query): no new overlaps — and the grid incidentally **fixes the 2px JUMP/SPIN
box overlap v1.0.12 had** on small phones. All buttons stay clear of the
stick zone (leftmost button starts at x=458 of 620 vs the zone's 46% = 285).
MENU/zoom (top-right) and the HIDE chip (top-left) are untouched.

## Verification (host, no device attached)

* **Regression** `host-test/site/www/test-stuck.html` against the SHIPPED page
  through the SHIPPED `LocalHttpServer`, in real Chromium (`--dump-dom`):
  **51/51 expectation lines green** — new cases **K8** (DOWN held → `ArrowDown`,
  released → none) and **K8b** (stick-up + DOWN held together →
  `ArrowDown+ArrowUp`, no cross-talk; release → none), plus every previous case
  (K1–K7 buttons, S1–S10 stick incl. down-still-disabled, T1–T7dbl toggle).
  Evidence: `evidence/pad_v114/regression_v114.txt`.
* **Layout**: screenshots at 800×400 and 640×360 — `evidence/pad_v114/pad_800x400.png`,
  `pad_640x360.png` (the game renders behind the pad, which also proves
  ruffle-web boots in this Chromium).
* **APK**: `artifacts/super-mario-63-ruffle-web.apk` v1.0.14 (versionCode 114,
  25,564,248 B, sha256 `e29025935e51bc612f9dc53c55e2be72fb092d38739d0f6002cdcb52941d9a41`,
  md5 `e3b44893dc717d3c66e7a9acbda53cc3`). `scripts/verify-webview-apk.sh` exit 0:
  manifest 114/1.0.14, signatures v1+v2+v3, zipalign, `assets/www/` exactly the
  8 shipped entries (no test page), SWF sha256 `ffce8a27…` identical,
  `assets/www/index.html` byte-identical to the source.

## Known risks, stated plainly

* The honest on-device test is still outstanding (no phone attached).
* v1.0.12's open risk stands unchanged: A sends `ArrowUp`, which in the game's
  menus also moves the selection up.
* gofile: guest upload API keeps answering `noServer`; the APK lives on GitLab
  and the upload is retried separately.
* On ≤620px phones the JUMP/FLUDD circles keep a 2px **box** overlap inherited
  from v1.0.12 — invisible (circles don't fill their boxes), left as is.