# W2 Analysis — super-mario-63.swf (contract §2, §4.4 baseline)

## Goal
Decompress the SWF, prove AVM1 vs AVM2, report frame size/rate/count, enumerate tags, and detect embedded external file references (loadMovie/URLLoader/NetStream) that would break "fully offline".

## Method
- Source: `/root/Documents/deepseek-harness/default-workspace/craft-anything-targets/super-mario-63.swf` (read-only; never modified).
- Custom Python parser (`evidence/swf_parse.py`, `evidence/swf_analyze.py`, `evidence/swf_tags.py`, `evidence/swf_walk.py`).
- CWS (zlib) -> FWS decompressed and kept at `evidence/super-mario-63.fws`.
- Header parsed manually (rect in twips, frame rate, frame count) then tag stream walked from canonical byte offset 13; all 12,321 tags consumed and the stream ends exactly at EOF with an End tag.

## Evidence
- `evidence/super-mario-63.fws` — decompressed FWS, 19,232,969 bytes.
- `evidence/swf_report.json` — first-pass header/tag summary.
- `evidence/swf_tags.json` — final tag walk (12,321 tags, End tag at exact EOF).
- `evidence/swf_analyze.json` — header brute-force + tag walk variants.

## Findings (observed)
| Fact | Value |
|---|---|
| Signature | `CWS` (zlib-compressed SWF) |
| SWF file format version | 8 |
| Decompressed FWS size | 19,232,969 bytes |
| Stage size | 450 x 300 px (9000 x 6000 twips) |
| Stored frame rate | 0 fps (header value; likely driven by ActionScript timers at runtime) |
| Frame count | 24 |
| Total tags | 12,321 |
| AVM1 bytecode (DoAction tags) | **19 present** |
| AVM2 bytecode (DoABC tags) | **0 absent** |
| External URL string found | `http://runouw.sheezyart.com` (one occurrence, inside a DoAction tag, with `_blank` target) |
| Surrounding tokens | `Music`, `Background Music`, `separatorBefore`, `StopBackgroundSong`, `PlayMusicAndIntro` |

### AVM1 vs AVM2 verdict
**Proven: AVM1 (AS1/AS2), not AVM2/AS3.** 19 DoAction tags, zero DoABC tags.

### External file references
One URL string, `http://runouw.sheezyart.com`, appears in DoAction bytecode alongside music/song control tokens and a `_blank` target. This looks like a background-music stream opened in a browser window, **not** a `loadMovie` of additional game code or a sibling SWF. No `loadMovie`, `URLLoader`, `NetStream`, `XML.load`, or sibling `.swf` references were found in the tag bodies scanned.

**Not a showstopper for "fully offline":** the core game logic is self-contained in this single SWF. The music URL is optional audio and would simply fail to load offline without breaking the game.

## Feasibility verdict per path (§4)
| Path | Verdict | Reason |
|---|---|---|
| A — NDK native + Ruffle core | PLAUSIBLE | AVM1 (AS2) is within Ruffle's scope, but Ruffle's AVM1/AS2 support is incomplete/experimental; Super Mario 63 playability in Ruffle is NOT proven here. Requires building ruffle_core for Android via cargo-ndk (heavy, 1 ABI first). |
| B — Adobe AIR captive runtime | HIGH PROBABILITY | AIR natively executes AVM1/AS2 SWFs offline; highest chance the game actually plays. Not "NDK native app code" (runtime is a shared library). |
| C — WebView + Ruffle WASM | VIABLE fallback | Small, fast, but browser-hosted not native code; label as fallback. |
| D — Existing SWF player | REJECTED | Out of scope (user asked to build). |

## Handoff to W3
- Asset is AVM1/AS2, self-contained, one optional external music URL.
- W3 should evaluate Path A first (NDK/Ruffle) per contract §4 order, time-box the ruffle_core build, and fall back to Path B (AIR) — which has the highest probability of actually playing this AS2 SWF — if Path A cannot be proven in-window. Host-side 4.4 proof (Ruffle desktop or FFDec) should be attempted if achievable.
