# CONTRACT — Native "Super Mario 63" SWF on Android (NDK)

Status: ACTIVE. This file is the single source of truth for every agent working on this job.
Read it fully before touching anything. Append your output paths to STATUS.md. Never edit another
agent's section. All work happens inside this folder only:

  PROJECT ROOT: /root/Documents/deepseek-harness/default-workspace/mario63-android

Date opened: 2026-11-30 (America/Mexico_City).

---

## 1. Goal (definition of done)

Build, locally and unattended, an **installable Android APK** that runs `super-mario-63.swf`
(the fan game "Super Mario 63"; an ActionScript program inside a SWF container) **fully offline** on an Android
phone, using a **native Android app built with the Android NDK** wherever the Flash/SWF runtime
needs native code.

Accepted deliverables, in priority order:

1. `artifacts/super-mario-63-<tag>.apk` — builds locally from source in this repo; installs
   (`adb install -r` must be *possible*, even though no device is attached here); loads the bundled
   SWF from its own assets with no network access and no file picker needed.
2. The Gradle/NDK project that produced it (`app/`), plus a one-command rebuild:
   `./gradlew assembleDebug` (and release signing instructions in README).
3. `reports/FINAL.md`: what was built, which runtime was chosen and why (with evidence ids/paths),
   what was verified, what could not be verified, and the exact device-test steps for the user.

Verification without a physical device is acceptable ONLY if honestly stated. Structural checks that
MUST pass: APK is a valid zip with `AndroidManifest.xml` (binary), `classes*.dex`,
`resources.arsc`/`res/`, native `lib/<abi>/*.so` when path is NDK-based, the SWF present in
`assets/`, and `aapt2 dump badging` (or apkanalyzer) shows a launchable activity. A host-side
"does the SWF actually play" proof (see §4.4) is strongly preferred when achievable.

## 2. The asset

  SOURCE: /root/Documents/deepseek-harness/default-workspace/craft-anything-targets/super-mario-63.swf
  SIZE:   15,228,689 bytes on disk (uncompressed length ~24,512,849 bytes; zlib-compressed)
  HEADER: `43 57 53 08 d1 78 25 01 78 9c ...` => signature `CWS` (zlib-compressed), SWF **file format version 8**.

IMPORTANT: version 8 is in the Flash Player 8/9 generation. That usually means **AVM1 (AS1/AS2)**
rather than AVM2/AS3, but this is NOT yet proven. First task of the analysis worker is to prove it:
decompress the CWS to FWS, check for DoABC/DoAction tags, report frame count, frame rate, SWF
version, AVM1 vs AVM2, and all embedded external references (loadMovie/URLLoader/NetStream targets,
XML/JSON files, sibling .swf files). If the game loads external files at runtime, that is a
showstopper for "fully offline" and MUST be reported immediately.

## 3. Host environment facts (measured 2026-11-30)

- OS: Linux (writable filesystem, root user, DSH file policy danger-full-access).
- WORKSPACE ROOT: /root/Documents/deepseek-harness/default-workspace  (NOT a git repo — no undo,
  verify before deleting anything).
- CPUs: 8. RAM: ~3.9 GiB available of 7.6 GiB. **Disk free: only ~9.1 GiB. Treat disk as the
  scarcest resource. A disk watchdog is mandatory (see §6).**
- Installed: `java` 27 (NOT usable for Gradle/AGP), and **OpenJDK 17 at
  /usr/lib/jvm/java-17-openjdk — USE THIS ONE** (`export JAVA_HOME=/usr/lib/jvm/java-17-openjdk`),
  `adb` at /usr/bin/adb, `cmake` at /usr/bin/cmake, python3, curl/wget, git.
  Verified: `java -version` -> "openjdk 27.0.1.0.3" and /usr/lib/jvm has java-17-openjdk.
- Missing: Android SDK (cmdline-tools, platform-tools, platforms, build-tools), Android NDK,
  Gradle, kotlinc. No adb device is attached (verification is offline/static unless the user
  attaches one later).
- Network: OUTBOUND WORKS. Verified HTTP 200 for dl.google.com (commandlinetools,
  android/repository), services.gradle.org, github.com, and raw.githubusercontent.com is expected
  to work. Assume TLS+CA certs are fine (curl HEAD worked).
- Do NOT use `apt` (package lists are empty in this container). Everything installs by downloading
  official archives into the project folder (userland, no root packages).
- Gradle must run with Java 17 (JAVA_HOME). AGP 8.x needs Gradle 8.x + JDK 17: compatible pairing.
  Use Gradle distributions under `env/gradle/` or rely on the wrapper once the project exists.
- Prefer `cmdline-tools` latest + `platforms;android-34` + `build-tools;34.0.0` +
  `ndk;26.x` (check what r28+ breaks). Disk: SDK+NDK+Gradle caches must fit within the disk budget.

## 4. Technical strategy (choose by evidence, then justify)

Four candidate paths. The runtime/project workers must evaluate them in this order and stop at the
first one that provably works end-to-end, recording each rejection with its reason in DECISIONS.md.

### Path A — TRUE NDK NATIVE APP (preferred, "native ... ndk" as the user asked)
Android Gradle project with an **externalNativeBuild/CMake** native library (arm64-v8a + armeabi-v7a
+ x86_64), embedding **Ruffle's core** (Rust Flash VM) via `cargo-ndk` → `libruffle_core.so`, and a
thin Java/Kotlin UI (`NativeActivity` or a `SurfaceView` + JNI bridge) that loads the local SWF and
feeds touch/key events. Ruffle is the only credible open-source AVM1+AVM2 engine.
  Requirements: Rust toolchain (rustup, userland, ~1.5 GiB), Android NDK, cargo-ndk, cmake, and a
  JNI shim compiled by CMake that calls into the cdylib. Ruffle's Android/desktop code is the
  reference for how to host the core (see ruffle repo `android/` and `desktop/` directories and the
  `ruffle_core` crate API: `Player`, `PlayerBuilder`, `Movie`/`RenderBackend`).
  Reality check: full ruffle_core compile for 3 ABIs is long (tens of minutes) and ~2-4 GiB of
  toolchain+target dirs. Feasible on 9 GiB only if you build ONE ABI first (arm64-v8a), keep
  `CARGO_TARGET_DIR` inside the project, and delete the Rust toolchain target cache after copying
  the .so out. If disk or time makes multi-ABI impossible, ship arm64-v8a only and SAY SO.

### Path B — Adobe AIR captive runtime (the classic real-Flash route)
Harman's free **AIR SDK** + `adt -package -target apk-captive-runtime -arch armv8 <your>.apk
your-app.xml <swf> -C assets .`. Produces a genuine Flash-runtime APK that runs AVM1/AS2 AND
AVM2/AS3 SWFs offline with hardware GPU staging. Needs only the AIR SDK + Java (+ a signing
password; self-signed is fine). This is the highest-probability "it actually plays the game" path
and uses no SWF re-implementation. Cons: not "NDK native app code" (the runtime is a black box
shared library), AIR uses Android APIs that may warn on modern Android (fine for a side-loaded APK).
AIR SDK download (Harman, free account-less direct mirrors exist on github releases of
`services.adobe.com` or `https://github.com/airsdk/airsdk` releases / Harman download page — verify
what is reachable in this network).

### Path C — WebView + Ruffle WASM (safety net, quick, small)
Standard Android app (Java or Kotlin) whose WebView loads a locally packaged **ruffle-web**
(`.wasm` + `.js` under assets/www), opening `file:///android_asset/...` with `allowFileAccess`
and no network. Ruffle web builds are published as release assets and can be embedded as-is. Small
APK (~8-15 MB), fast to build, uses no NDK. It is a browser-hosted Flash VM, not native code —
acceptable ONLY as a fallback, and must be labeled as such.

### Path D — Existing Android SWF players (NOT a build, reject unless asked)
Installing a third-party SWF player APK is out of scope: the user asked us to BUILD native.

### 4.4 Host-side functional proof of the SWF (do this if at all possible)
Install a HOST build of the same runtime family and prove the SWF itself is playable:
- Path A/C family: Ruffle **desktop x86_64-linux** build (ruffle releases ship `ruffle-x86_64-
  unknown-linux-gnu`) under `xvfb-run` (install xvfb? apt is broken — check if a static/AppImage
  alternative exists; otherwise skip). Minimum proof: the Ruffle player process opens the SWF,
  parses it, starts executing frames without a parse/tag error for N seconds, and reports a frame
  rate. Headless exit code + log lines are sufficient evidence; a screenshot is better.
- Path B family: AIR for Linux (`adt` cannot run SWFs, but AIR SDK + `adl` can: build a tiny
  descriptor and run the SWF under `xvfb`/`vulkan` headless — if no display, skip and rely on
  static validation).
- Any path: JPEXS **FFDec** (Java 17 compatible) for static proof: it decompiles and reports
  scripts, tags, external URLs. This is cheap and should ALWAYS be done as the analysis baseline.
If no proof of runtime playback is achievable on this host, say exactly that in `reports/FINAL.md`
and give the user the exact on-device test steps instead. NEVER claim the game runs when it was
not observed running.

## 5. The subagent tree (unattended)

The orchestrator (the agent that read this contract) spawns a small tree of worker subagents.
Suggested split (merge or reorder by evidence, keep counts low, max ~5 workers):

  W1 `toolchain`  — userland install of JDK link (already OK), Android cmdline-tools + SDK
                    platform/build-tools, NDK (minimal edition if offered), Gradle 8.x into
                    `env/`, plus Rust toolchain into `env/rust` IF Path A is chosen. Writes
                    `env/ENV.md` with every export the next steps need, `env/versions.txt`.
  W2 `analysis`   — decompress the SWF to FWS (keep a copy), prove AVM1 vs AVM2, frame rate/size,
                    external file references, and produce a feasibility verdict per path with
                    evidence in `evidence/`. Run FFDec on it. Output `reports/W2-analysis.md`.
  W3 `runtime`    — evaluate §4 in order; download and stage the chosen runtime family in
                    `third_party/`; produce `reports/W3-runtime.md` with the decision and the
                    precise integration recipe (JNI API for Path A, or adt command for Path B,
                    or asset layout for Path C), including the host-side 4.4 proof if attempted.
  W4 `project`    — scaffold `app/` and produce `artifacts/*.apk`. Follow W3's recipe exactly,
                    use W1's env. Implement touch controls (dpad + A/B, landscape), keep the SWF in
                    `app/src/main/assets/` (gitignore-free: no .git here, just keep it).
  W5 `verify`     — aapt2/apkanalyzer badging, dex, abi, asset presence, zip integrity, size
                    report; attempt `adb install` (expected: no device — record it); write
                    `reports/W5-verify.md` and the user's on-device test steps.

Rules for the tree:
- Every worker writes a report in `reports/` and appends one line per milestone to `STATUS.md`
  (`date time milestone path/detail`). STATUS.md is append-only via `>>`-style file writes; never
  rewrite other lines.
- Two agents must never build the same artifact at the same time — gate heavy steps by checking
  `STATUS.md` for a "BUILD-START/<artifact>" line and writing "BUILD-DONE/<artifact>" when
  finished. When in doubt, the orchestrator serializes W4 after W3.
- Workers inherit the orchestrator's model unless the orchestrator explicitly passes
  `provider: "nvidia"` AND `model: "<id>"` together (required pair). Suggested models:
  coordinator/reasoning-heavy work -> `nvidia/nemotron-3.5-super-vl-120b-a12b`; routine steps ->
  `nvidia/nemotron-3.5-lightning-30b-a3b`. NEVER select `nvidia/llama-3.1-nemotron-70b-instruct`,
  `nvidia/llama-3.1-nemotron-ultra-253b-v1` (HTTP 410 dead) or `poolside/laguna-s-2.1` (404).
- Each worker must be self-contained in its prompt: give it this contract path, its mandate, the
  environment facts from §3, and the output it must produce. Tell every worker: "do not ask the
  user questions; decide and document your choice; you are running unattended".
- The orchestrator waits for all workers, reconciles their reports against the artifacts on disk,
  runs the final verification itself, and then sends one final message to the lead (via
  send_message to the parent) summarizing: artifact paths, what was proven, what was not, and the
  commit/release-style notes. Do not report success that is not backed by a file on disk.

## 6. Guardrails

1. WRITE-SCOPE: only `mario63-android/`. `craft-anything-targets/` is READ-ONLY for this job.
2. DISK WATCHDOG: before every download > 200 MB and before each build, check `df -k .`; if free
   space < 2 GiB, stop, clean caches you created (cargo target dir, gradle caches you don't need,
   /tmp downloads), and log the action. If still < 2 GiB, report blocker and stop.
3. RAM: never run more than one heavy compile (cargo/ndk-build/gradle daemon) at a time; prefer
   `--no-daemon`, `org.gradle.jvmargs=-Xmx1536m`, `cargo build -j 2` if OOM observed. Free memory
   is ~3.9 GiB.
4. Time-awareness: every worker should complete within ~30-45 minutes of wall time. If a path is
   not working in that window, mark it REJECTED with evidence and move to the next path.
5. No destructive commands outside `mario63-android/`. No `rm -rf` on anything you did not
   create. No sudo.
6. Honesty: every claim in reports must cite a path, log line, or command output. Distinguish
   observed vs inferred. No fabricated success.
7. Rebuild the SWF asset ONLY into `mario63-android/assets/` (copy, never modify the source).

## 7. Log & report formats

STATUS.md line format:  `YYYY-MM-DD HH:MM CST | <worker> | <milestone> | <path or detail>`
Reports: Markdown, start with `# <report title>`, sections: Goal / What I did (commands) /
Evidence (paths + key output lines) / Decision / Handoff (what the next worker needs).

---

Orchestrator: start by appending the opening line to STATUS.md, verifying §3 facts still hold
(JAVA_HOME path, disk, network), spawning W1+W2 in parallel (they are independent), then W3, then
W4, then W5. Good luck.