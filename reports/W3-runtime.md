# W3 Runtime decision + staging — mario63-android (contract §4)

Date: 2026-12-01 (America/Mexico_City), orchestrator, unattended.

## Goal
Evaluate the four runtime paths in contract §4 order, stage the chosen runtime in
`third_party/`, and leave an exact integration recipe for W4. Record every rejection with
evidence.

## What I did (commands, condensed)

1. Disk/RAM reality check before any download (`df -k .`, `free -m`):
   - disk free **4,153,468 KiB ≈ 4.0-4.9 GiB** depending on the moment (dropping as the job runs);
     project already holds ~2.7 GiB (`env/` toolchain + 19 MB FWS + reports).
   - RAM available **~1,776 MiB** of 7,815 MiB, swap 8,081/8,191 MiB used.
2. Path A rejected on those numbers (see DECISIONS.md; no build attempted).
3. Probed for a reachable AIR SDK (`curl`, 20 s timeouts, HTTP status only):
   - `https://airsdk.harman.com/` → **DNS failure** ("Could not resolve host").
   - `http://airdownload.adobe.com/air/win/download/latest/AdobeAIRSDK.zip` → HTTP 200 but
     8,937 bytes of HTML, effective URL `https://blog.adobe.com/en/2019/05/30/the-future-of-adobe-air`
     (redirect page, not a zip).
   - `https://github.com/airsdk/airsdk/releases` → 404.
   - `https://archive.org/advancedsearch.php?q=%22AIR+SDK%22...` → items
     `air-sdk-51.3.4.1-2-20260814`, `air-sdk-51.2.1.5-2-20250604`, `air-sdk-33.1.1.176-20241223`, ...
     (mirror is REACHABLE and serves the official zips).
4. Downloaded `AIRSDK_Linux.zip` (222,892,510 bytes) from
   `https://archive.org/download/air-sdk-51.3.4.1-2-20260814/5297a45903f7c7f546b8a05fed5507850b14a79e8d473d39da2bf353e96e6eae/AIRSDK_Linux.zip`
   → `third_party/AIRSDK_Linux_51.3.4.1.zip`.
   - **sha256 = `5297a45903f7c7f546b8a05fed5507850b14a79e8d473d39da2bf353e96e6eae`** (identical to
     archive.org's content hash → unmodified official artifact).
5. Extracted → `third_party/airsdk-51.3.4.1/` (285 MiB), contains `runtimes/air/android`
   (57 MiB captive-runtime payload), `bin/adt` (Java launcher), `bin/adl*`.
6. `adt -version` → **51.3.4.1** with `JAVA_HOME=/usr/lib/jvm/java-17-openjdk` (works; Java 27 unused).

## §4.4 host-side proof attempt — result: NOT achievable for gameplay

I staged the Linux runtime's missing system libraries from container image layers already on
this host (userland, nothing outside the project was touched):

- `third_party/air-host-libs/libxml2.so.2` (2.9.14; the host's own libxml2 is 2.14.1.4 whose
  `xmlLoadExtDtdDefaultValue` is a data symbol the AIR 51 runtime cannot bind)
- `libicuuc.so.67`, `libicui18n.so.67`, `libicudata.so.67` and `libicu*.so.72`
  (AIR 51 links both ICU generations)
- then `LD_LIBRARY_PATH=$PWD/third_party/air-host-libs ldd libCore.so` → **no missing symbols**.

With that, `adl` on the game descriptor (`app/super-mario-63-app.xml`) under Xvfb prints:

```
*******************************************************************************
Adobe AIR - Linux runtime is limited to use by commercially licensed developers
*******************************************************************************
```

and then exits cleanly (rc=0, ~45-50 s) **without ever creating an X window**
(`DISPLAY=:101 xwininfo -root -tree` polled every 5 s → 0 children at t=5…30 s;
`import -window root` screenshots stay pure black: `evidence/adl_proof_50s.png`,
`evidence/adl_proof2.log`).

**Conclusion (honest, observed): Harman's Linux AIR desktop runtime on the free tier refuses to
launch the app; no host-side gameplay proof is achievable via ADL.** The Android **captive
runtime** packaged into the APK is a different, separately licensed artifact (free tier is
mobile/desktop-packaging per Harman's pricing page as archived at
https://airsdk.dev/docs/features "free tier ... only an AIR splash screen will be displayed at
startup") — but that claim is *about packaging*, and it was **not** verified by running the game
here. Gameplay on the device is UNVERIFIED. See reports/W5-verify.md for the exact on-device
steps and the honest split of observed vs unverified.

## Integration recipe (used by W4, verified by the arm64 APK build)

1. App descriptor `app/super-mario-63-app.xml` (450×300 stage, landscape, renderMode auto,
   `systemChrome none`). Two AIR-51-specific gotchas found the hard way:
   - any `android:` prefixed attribute needs `xmlns:android="http://schemas.android.com/apk/res/android"`
     on the root, otherwise the descriptor "cannot be parsed";
   - AIR 51's parser rejects `<android><manifestAdditions><manifest …>` (error 103
     "application.android.manifestAdditions.manifest is an unexpected element/attribute") —
     the final descriptor has **no `<android>` block**; adt generates the manifest itself
     (warning "Application has not specified its permission requirements" is expected and harmless).
2. Self-signed certificate: `adt -certificate -cn "Rad" 2048-RSA third_party/mario63-selfsigned.p12 <pw>`
   (AIR 51 refuses 1024-RSA and only accepts `(2048-RSA|4096-RSA) <pfx-file> <password>` — note
   the argument order: **file first, password second**).
3. Package (the working invocation; `-platformsdk` must come **after** the descriptor):

```sh
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
ADT=$PWD/third_party/airsdk-51.3.4.1/bin/adt
adt -package -target apk-captive-runtime -arch armv8 \
  -storetype pkcs12 -keystore third_party/mario63-selfsigned.p12 -storepass <pw> \
  artifacts/super-mario-63-arm64-v8a.apk \
  app/super-mario-63-app.xml -platformsdk env/android-sdk -C app .
```

   Without `-platformsdk <project sdk>` ADT fails resource compilation
   (`android:style/Theme.NoTitleBar` not found) because it picks an unfit platform. On AIR SDK
   51.3.4 this command internally launches a **Gradle 8.0 + AGP release build** (bundled under
   `third_party/airsdk-51.3.4.1/lib/android/bin/`, caches into `/root/.gradle`) and takes
   **~20 minutes** per architecture — that is expected, not a hang.

## Fallback recipe (Path C — documented, NOT used)

If a future rebuild wants the WebView route: AGP 8.x + Gradle 8.11 (both already in `env/`),
Java 17, no NDK; put `ruffle-web` (`ruffle-web/*.wasm|js`) in `app/src/main/assets/www/`, the
SWF at `app/src/main/assets/super-mario-63.swf`, load
`file:///android_asset/www/player.html?...` with `allowFileAccess`, `mediaPlaybackRequiresUserGesture=false`,
on-screen dpad+A/B overlay (`View` layer mapping to `dispatchKeyEvent(KeyEvent.KEYCODE_*)`),
`android:screenOrientation="sensorLandscape"`. Rejected as first choice because it is a
browser-hosted Flash VM, not native code (contract §4 Path C).

## Handoff
- `third_party/airsdk-51.3.4.1/` + `third_party/mario63-selfsigned.p12` + the two shipped lib
  directories are everything W4 needs; nothing else must be downloaded (network mirrors of
  Harman's own site are unreachable here).
- Remaining risk honestly flagged: AVM1 playback **on the phone** is the one thing not proven
  on this host (see §4.4).