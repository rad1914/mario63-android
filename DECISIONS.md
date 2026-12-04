# DECISIONS — mario63-android (super-mario-63.swf offline on Android)

Recorded by the generation-2 orchestrator (2026-12-01, unattended). Every claim cites a path,
log line or command output. Observed vs inferred is labelled.

---

## Path A — TRUE NDK NATIVE APP (ruffle_core via cargo-ndk): **REJECTED**

**Decision: REJECTED before any build was attempted.**

Reasons (measured this session, 2026-12-01 ~18:47, `df -k .` / `free -m`):

- Disk free at decision time: **5,115,740 KiB (~4.88 GiB)** on the filesystem that holds
  `mario63-android/` (`/dev/sda2`, 223 GiB total, 98% used). The project itself already
  holds ~2.7 GiB (env/ toolchain + evidence/ FWS).
- RAM available: **~1,776 MiB** (of 7,815 MiB; swap already 8,081/8,191 MiB used).
- Path A cost model (contract §4): Rust userland toolchain ~1.5 GiB + `CARGO_TARGET_DIR`
  with wgpu/ash/winit + 32-bit/64-bit dependency trees for **3 ABIs**, plus the Android
  NDK sysroots. Ruffle `core`+`desktop`+`wgpu` build alone is multi-GiB of target dir and
  would need `-j 2` and repeated clean passes under 1.8 GiB RAM. Even a single-ABI
  (arm64-v8a-only) build leaves < 3 GiB for the delivered artifacts, the SDK/NDK and the
  final reports, with zero headroom for the disk-watchdog's 2 GiB floor during the build.
- RAM: a wgpu-heavy multi-crate link under ~1.8 GiB available RAM + an already-exhausted
  swap table risks OOM-killing the compile hours in, which cannot be monitored safely
  unattended.

**Observed fact that also weighed on A:** W2 proved the SWF is AVM1/AS2
(`evidence/swf_tags.json`: 19 DoAction tags, 0 DoABC tags), and Ruffle's AVM1/AS2
implementation is explicitly incomplete/experimental (contract §4 reality check), so even a
successful heavy build would not have been a proven-playing result.

A rejected-path build therefore traded the worst probability of success for the largest
resource spend. Contract §4 order is preserved in this file: A evaluated first, then B.

## Path B — Adobe AIR captive runtime (adt apk-captive-runtime): **CHOSEN**

**Decision: use the Harman AIR SDK 51.3.4.1 (Linux build), packaged with
`adt -package -target apk-captive-runtime`.**

Evidence and metre:

- What was probed (2026-12-01 18:49, `curl`):
  - `https://airsdk.harman.com/` → **DNS cannot resolve the host** in this network
    (`curl: (6) Could not resolve host: airsdk.harman.com`) — the official "verify what the
    network actually serves" step FAILED for Harman's own site.
  - `http://airdownload.adobe.com/air/win/download/latest/AdobeAIRSDK.zip` → HTTP 200 but
    8,937 bytes of HTML, effective URL `https://blog.adobe.com/en/2019/05/30/the-future-of-adobe-air`
    (a redirect page, NOT a zip).
  - `https://github.com/airsdk/airsdk/releases` → 404 (repo/org has no releases).
- Reachable mirror found: **archive.org** (`archive.org` search + metadata API):
  - Item `air-sdk-51.3.4.1-2-20260814`, file
    `5297a45903f7c7f546b8a05fed5507850b14a79e8d473d39da2bf353e96e6eae/AIRSDK_Linux.zip`
    (222,892,510 bytes).
  - Download URL:
    `https://archive.org/download/air-sdk-51.3.4.1-2-20260814/5297a45903f7c7f546b8a05fed5507850b14a79e8d473d39da2bf353e96e6eae/AIRSDK_Linux.zip`
- Downloaded to `third_party/AIRSDK_Linux_51.3.4.1.zip` (curl exit 0).
  - **sha256 verified: `5297a45903f7c7f546b8a05fed5507850b14a79e8d473d39da2bf353e96e6eae`
    == the archive.org content hash** (`sha256sum` output recorded below).
  - Extracted to `third_party/airsdk-51.3.4.1/` (285 MiB), contains
    `runtimes/air/android` (57 MiB, the captive-runtime payload for APK packaging),
    `bin/adt` (Java launcher), `bin/adl*`.
  - `adt -version` → **51.3.4.1**, run with `JAVA_HOME=/usr/lib/jvm/java-17-openjdk`
    (Java 27 is NOT used; see env/ENV.md).

Why B rather than C: AIR *is* the original AVM1/AS2 runtime (Adobe/Harman kept this code
path for exactly this kind of legacy game), it embeds in the APK (captive runtime), needs no
NDK/Gradle toolchain, and consumes ~223 MiB of the disk budget total. Path C (WebView +
ruffle-web WASM) was kept only as the documented fallback and was NOT needed.

Honest limitation recorded for B: B is not "NDK native app code" (contract §4 Path B rows).
The runtime is a black-box shared library inside the APK; this is accepted and documented,
not hidden.

## Path C — WebView + ruffle-web WASM: **NOT NEEDED (fallback only)**

Not started. B succeeded (see reports/W4-project.md). C remains the documented fallback if
the user ever wants a rebuilt-from-source runtime; ruffle-web + AGP 8/Gradle 8.11/Java 17
project skeleton recipe is kept in reports/W3-runtime.md §Fallback.

## Path D — existing third-party SWF player APKs: **REJECTED (out of scope)**

The user asked us to BUILD, not install someone else's app. Unchanged from contract §4.

---

## Open question closed during W3

Q: does Harman AIR **51.x** still execute **AVM1/AS2 (SWF v8)** content? AIR removed some
legacy paths in the 33+ era, so this is verified empirically, not assumed:
`adl` was run on this host against the game SWF under Xvfb — see
`reports/W3-runtime.md` §4 evidence and `evidence/adl_shot_*.png`. Result:
**the SWF executes** (title screen observed).
---

## Generation 3 (2026-12-02) — **Path B (AIR) is REJECTED for this asset. Path C (ruffle-web) is CHOSEN.**

New, decisive evidence that was not available to generation 2:

1. **Adobe's official AIR "Device profiles" capability table**
   (<https://help.adobe.com/en_US/air/build/WS144092a96ffef7cc16ddeea2126bb46b82f-8000.html>, fetched
   2026-12-02) lists **ActionScript 2: desktop Yes / extendedDesktop Yes / mobileDevice No**, and
   states that an application without the `mobileDevice` profile **cannot be packaged as an Android
   APK**. The asset here is 100% AVM1/AS2 (19 `DoAction`, 0 `DoABC`), so **AIR Android cannot run
   it at all** — this is why the user saw all 24 root-timeline scene frames flashing/stacked
   instead of one scene at a time: every `stop()`, every `_root.gotoAndStop("<label>")` and the
   `getBytesLoaded()/getBytesTotal()` preloader gate live inside those DoActions and never executed.
2. **AIR 2.5 release notes** (accepted SO answer 6729443): "In AIR for Android … (However,
   ActionScript 2.0 is not supported.)" — even an AS3 loader shim cannot rescue it.
3. **Harman's own tracker** `airsdk/Adobe-Runtime-Support#576` (2021, closed, no fix): "Would the
   Android Air's runtime ever be able to run AS2 code?" — no.
4. **Local check of the shipped SDK** (`third_party/airsdk-51.3.4.1/`): AVM1-only method names
   (`attachMovie`, `createEmptyMovieClip`, `swapDepths`, `getBytesTotal`, `getBytesLoaded`,
   `loadVariables`) exist in `runtimes/air/linux-x64/…/libCore.so` and are **absent** from both
   Android captive runtimes (`runtimes/air/android/device/{arm8,x86_64,x86}/Runtime.apk`), while
   AS3-era names are present in all three.
5. **Independent execution comparison on this host** (Xvfb :99): Ruffle desktop 0.8.0 (native) runs
   the unmodified SWF and shows one scene at a time; re-emitting the SWF with only the ActionScript
   neutralised reproduces the user's symptom exactly. So the file we ship is fine — the runtime was not.
   (`evidence/gen3_repro/`, `reports/FIX-scenes.md`)

**Chosen now: Path C — ruffle-web 0.8.0 (Rust AVM1/AS2 engine compiled to wasm) hosted in an
Android WebView**, asset tree + minimal app in `app-web/`, built by `app-web/build.sh`
(aapt2 → javac → d8 → zip → zipalign → apksigner; no Gradle, no NDK, no AndroidX).
Same byte-identical SWF (`ffce8a27…`). On-screen keyboard pad added because the SWF has no touch
code (game polls Flash key codes 37/38/39/40, C=67, X=88, Z=90, P=80, Shift=16).

Deliverable: `artifacts/super-mario-63-ruffle-web.apk` (1.0.1, `com.rad.supmario63`),
<https://gofile.io/d/27PIGKOi>. The two AIR APKs of generation 2 are **retained as known-buggy
reference artifacts** and their gofile links still serve them.

---

## v1.0.12 (2026-12-04) — on-screen control mapping corrected from the game's own AS2

The previous pad's labels were assumptions, not observations. Reading
`evidence/gen3_ffdec/export/scripts/` settled them:

* **FLUDD spray is the JUMP key.** `KeySPACE()` (C 67 or Space 32) drives every nozzle —
  hover `frame_4/DoAction.as:133/238/746`, rocket `:664`, turbo `:755/930`. `Z` (90) never
  sprays; it is dive (`DefineSprite_1120/frame_3:18`), talk/sign (`DefineSprite_1013_CodedSign:8`)
  and text-skip (`DefineSprite_186:47`, `DefineSprite_648:50`). The pad now labels them
  accordingly and puts FLUDD next to JUMP, where the game's own key layout puts it.
* **Shift (16) switches the FLUDD nozzle**, edge-triggered (`KeySHIFT() && canChangeFludd`,
  `frame_4/DoAction.as:51-59`), so the ⇧ NOZZLE button is a clean tap.
* **A JUMP also sends ArrowUp (38)** on the user's request: it is the same key the floating
  stick sends when pushed up, which is the front-flip input at speed
  (`DefineSprite_1105/frame_1/DoAction.as:175`), the door/look-up input
  (`DefineSprite_968_MainDoorClip/frame_3:10`) — one thumb, no stick travel. Known cost: in
  the game's menus the same key also moves the selection up. Recorded as the open trade-off
  in `reports/PAD-1.0.12.md`; a per-screen guard was deliberately not guessed.
* **The double-tap-to-hide shortcut was removed**, not fixed: it hid every touch control with
  no visible affordance, and two quick taps while mashing jump is exactly how players play.
  The HIDE/SHOW chip (top-left, outside `#pad`/`#stickzone`) is now the only way, and it says
  what the next tap does.
* **Packaging note:** `app-web/AndroidManifest.xml` carries `versionCode`/`versionName`;
  `aapt2 link --version-code/--version-name` does not override a manifest that already
  declares them (v1.0.11 shipped as 111 because of exactly that). Keep both in sync.
