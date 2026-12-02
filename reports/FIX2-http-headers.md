# FIX2 — "Webpage not available" on the phone: malformed HTTP responses from the shipped asset server

Date: 2026-12-02 (America/Mexico_City), lead session, unattended follow-up to generation 3.

## Symptom (user screenshot on a real device)

App opens, WebView requests `http://127.0.0.1:<port>/index.html` and shows
"Webpage not available … net::ERR_HTTP_RESPONSE_CODE_FAILURE"
(`evidence/user_screenshot` reference: attached image, sha256 15781ec9c3f985aa0cdc412e7a159ffea5c29fa6ea35ef0593c60081efc87f7d).

## Root cause (one line, proven on the wire)

`LocalHttpServer.writeHeaders()` built the response header block **without the terminating blank
line** — it ended with `Connection: close\r\n` and then the body started immediately. A header
block must end with CRLF CRLF. Every response this server sent (200, 404, 403) was therefore a
malformed HTTP message; Chromium (the engine family of Android WebView) fails the main frame with
`net::ERR_HTTP_RESPONSE_CODE_FAILURE` and renders the generic error page.

Evidence, all produced by running the **real shipped Java class** off-device (host-test/ compiles
`app-web/src/com/rad/supmario63/LocalHttpServer.java` against tiny stubs for `android.util.Log`
and `android.content.res.AssetManager`, serving the real `app-web/assets` tree):

- Before the fix, the raw stream was exactly:
  `HTTP/1.0 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 8525\r\n…\r\nConnection: close\r\n<!doctype html>…`
  — no `\r\n\r\n` anywhere before the body; curl could not even deliver the body file.
- After the fix the header block ends `…Connection: close\r\n\r\n` and the body follows intact.
- The HEAD branch of the old code wrote the header block **twice** (a second
  `Content-Length: …\r\n\r\n` after the body-less headers) — corrected in the same edit.

Why it shipped: generation 3's browser proof (`evidence/gen3_repro/host_assets_server.log`,
`chromium_webkit_test2.log`) served the page with **Python's `http.server`**
(log line format `[assets] "GET /index.html HTTP/1.1" 200 -`), which terminates headers correctly.
The shipped Java server was never exercised by a real HTTP client before the APK was packaged.
The verification script checks structure (zip/dex/assets/signatures), not HTTP behaviour — that gap
is what let this through, and it is now closed by `host-test/`.

## Fix (smallest correct change, `app-web/src/com/rad/supmario63/LocalHttpServer.java`)

1. `writeHeaders()` now appends the header-terminating blank line (`"Connection: close\r\n\r\n"`),
   documented with a comment so it is never "cleaned up" again.
2. HEAD responses use the same single, well-formed header block (no duplicated block).

No other behaviour changed: same asset mapping (`/` → `www/index.html`), same MIME map, same
traversal rejection (`..` → 403), same `HTTP/1.0` + `Connection: close` model.

## Proof of the fix (observed)

Wire-level tests against the compiled real server (`host-test/`, evidence in this file's commands):

| test | result |
|---|---|
| `GET /index.html` | `200`, `text/html; charset=utf-8`, `Content-Length: 8525`, body received in full, header block properly terminated |
| `HEAD /index.html` | `200`, headers only, correctly terminated |
| `GET /ruffle/ruffle.js` | `200`, `text/javascript; charset=utf-8`, 683,062 B |
| `GET /super-mario-63.swf` | `200`, `application/x-shockwave-flash`, 15,228,689 B, **sha256 `ffce8a27…` identical to `app-web/assets/www/super-mario-63.swf`** |
| `GET /nope.js` | `404` |
| `GET /../LocalHttpServer.java` (`--path-as-is`) | `403` |

Device-like proof (**Chromium — the same engine family as Android WebView — under Xvfb :99,
loading the FIXED SHIPPED SERVER, not a Python stand-in**):
`chromium --headless=new --screenshot … --virtual-time-budget=30000 http://127.0.0.1:<port>/index.html`
→ screenshot `evidence/fix2/chromium_fixed_server_loading_game.png` shows the game's own
**"Loading Game"** screen: Mario sprite, level tiles, "Loading pieces: 1/K?" progress, the text
"Running off of an unwanted site... Originally obtained from Newgrounds.com", and the on-screen
pad (A jump / RIGHT / pad buttons). WebGL/Ruffle was active during capture (Chromium logged
`.WebGL` ReadPixels messages).

## Delivered

- `artifacts/super-mario-63-ruffle-web.apk` **v1.0.2 (versionCode 102)**, sha256
  `0e0508d048c95a4fb50a95b30029bfc85f73553eca58594e90c6b3c852d1989c`, md5 `ef1ac0e8104d85001a2bd72d69107456`.
- Public link: **https://gofile.io/d/Ikq0Z74P** (md5 uploaded == md5 local; size 25,613,344 B).
- Still buggy, kept for reference: v1.0.1 on https://gofile.io/d/27PIGKOi (its only defect is
  the header framing; the engine/SWF stack itself is unchanged and was proven before).
- Rebuild: `cd app-web && sh build.sh` · re-verify: `sh scripts/verify-webview-apk.sh` ·
  off-device HTTP regression: compile+run `host-test/` (see §commands in the lead session log).

## Still unverified (honest)

- No Android device is attached to this machine, so on-device behaviour is still untested; the
  Chromium-under-Xvfb capture is the closest available proxy, not a device test.
- The on-screen pad's synthetic key events remain untested on a device.
- Ruffle's AVM1 completeness gap (`attachMovie` linkage warnings, e.g. `5-1Puddle`, `6-6Water`)
  is unchanged and still may hide some level props.
- The v1.0.1 APKs (AIR) remain the buggy AS2 baseline and must not be installed.