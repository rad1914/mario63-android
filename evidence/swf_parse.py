#!/usr/bin/env python3
"""W2 analysis: parse super-mario-63.swf.
Decompresses CWS -> FWS, parses SWF header (version, frame size, frame rate, frame count),
walks tags, reports AVM1 (DoAction) vs AVM2 (DoABC) presence, and extracts printable strings
(esp. URLs / loadMovie targets) from tag bodies to detect external file references.
"""
import sys, zlib, re, json, struct

SWF_PATH = "/root/Documents/deepseek-harness/default-workspace/craft-anything-targets/super-mario-63.swf"
OUT = "/root/Documents/deepseek-harness/default-workspace/mario63-android/evidence/swf_report.json"

TAGS = {
    0:"End",1:"ShowFrame",2:"DefineShape",4:"PlaceObject",5:"RemoveObject",6:"DefineBits",
    7:"DefineButton",8:"JPEGTables",9:"SetBackgroundColor",11:"DefineFont",12:"DoAction",
    13:"DefineFontInfo",14:"DefineSound",15:"StartSound",17:"DefineButtonSound",20:"DefineShape2",
    21:"DefineText2",22:"DefineButton2",23:"PlaceObject2",26:"ExportAssets",28:"SoundStreamHead",
    30:"DefineMorphShape",32:"DefineSceneAndFrameLabelData",34:"DefineBinaryData",35:"DefineFontInfo2",
    36:"DebugID",37:"EnableDebugger2",38:"ScriptLimits",39:"SetTabIndex",40:"FileAttributes",
    41:"PlaceObject3",42:"ImportAssets2",43:"EnableDebugger",45:"DefineFontAlignZones",
    46:"CSMTextSettings",47:"DefineFont3",48:"SymbolClass",49:"Metadata",56:"DefineScalingGrid",
    58:"DoABC",59:"DefineShape4",60:"DefineMorphShape2",61:"DefineSceneAndFrameLabelData",62:"DefineFontName",
    70:"ProductInfo",86:"DefineBitsJPEG3",88:"DefineBitsLossless2",90:"DefineBitsJPEG2",
}

def read_bits(buf, pos, nbits):
    """Read nbits bits from buf starting at bit position pos. Returns (value, new_pos)."""
    val = 0
    for i in range(nbits):
        byte_pos = (pos + i) // 8
        bit_pos = 7 - ((pos + i) % 8)
        val = (val << 1) | ((buf[byte_pos] >> bit_pos) & 1)
    return val, pos + nbits

def parse_rect(buf, pos):
    nbits, pos = read_bits(buf, pos, 5)
    xmin, pos = read_bits(buf, pos, nbits)
    xmax, pos = read_bits(buf, pos, nbits)
    ymin, pos = read_bits(buf, pos, nbits)
    ymax, pos = read_bits(buf, pos, nbits)
    return (xmin, xmax, ymin, ymax), pos

def printable_strings(data, min_len=4):
    strings = []
    for m in re.finditer(rb'[\x20-\x7E]{%d,}' % min_len, data):
        strings.append(m.group().decode('ascii', 'replace'))
    return strings

def main():
    raw = open(SWF_PATH, "rb").read()
    sig = raw[:3]
    version = raw[3]
    file_len = struct.unpack("<I", raw[4:8])[0]
    print("signature:", sig, "version:", version, "header file_len:", file_len, "actual size:", len(raw))

    if sig == b"CWS":
        body = zlib.decompress(raw[8:])
        out_path = "/root/Documents/deepseek-harness/default-workspace/mario63-android/evidence/super-mario-63.fws"
        open(out_path, "wb").write(body)
        print("decompressed CWS->FWS, wrote", out_path, "fws size:", len(body))
        buf = body
    elif sig == b"FWS":
        buf = raw[8:]
    else:
        print("UNKNOWN SWF signature", sig); sys.exit(1)

    rect, pos = parse_rect(buf, 0)
    frame_rate_raw, pos = read_bits(buf, pos, 16)
    frame_rate = frame_rate_raw / 256.0
    frame_count = struct.unpack("<H", buf[pos:pos+2])[0]; pos += 2
    print("frame rect twips (xmin,xmax,ymin,ymax):", rect, "=> size px:", (rect[1]-rect[0])/20, "x", (rect[3]-rect[2])/20)
    print("frame rate:", frame_rate, "fps")
    print("frame count:", frame_count)

    # walk tags
    tag_counts = {}
    doaction_present = False
    doabc_present = False
    all_strings = []
    tag_list = []
    while pos < len(buf):
        if pos + 2 > len(buf):
            break
        tc = struct.unpack("<H", buf[pos:pos+2])[0]
        pos += 2
        tag_code = tc >> 6
        length = tc & 0x3F
        if length == 0x3F:
            if pos + 4 > len(buf): break
            length = struct.unpack("<I", buf[pos:pos+4])[0]
            pos += 4
        tag_data = buf[pos:pos+length]
        pos += length
        tag_counts[tag_code] = tag_counts.get(tag_code, 0) + 1
        tag_list.append((tag_code, length))
        name = TAGS.get(tag_code, f"tag{tag_code}")
        if tag_code == 12:
            doaction_present = True
        if tag_code == 82:
            doabc_present = True
        if tag_code in (12, 82, 58):
            all_strings.extend(printable_strings(tag_data))

    print("\n--- tag summary (code: count) ---")
    for code in sorted(tag_counts):
        print(f"  {code:3d} {TAGS.get(code,'?'):32s} x{tag_counts[code]}")
    print("\nDoAction (AVM1 bytecode) present:", doaction_present)
    print("DoABC (AVM2 bytecode) present:", doabc_present)

    urls = [s for s in all_strings if re.search(r'(https?://|\.swf|\.xml|\.txt|\.json|/|loadMovie|getURL|URLLoader|NetStream)', s, re.I)]
    print("\n--- interesting strings in script tags ---")
    for s in urls[:80]:
        print("  ", s)

    report = {
        "source": SWF_PATH,
        "source_size": len(raw),
        "signature": sig.decode(),
        "version": version,
        "fws_written": out_path if sig == b"CWS" else None,
        "fws_size": len(body),
        "frame_size_px": [round((rect[1]-rect[0])/20, 2), round((rect[3]-rect[2])/20, 2)],
        "frame_rate_fps": frame_rate,
        "frame_count": frame_count,
        "doaction_avm1": doaction_present,
        "doabc_avm2": doabc_present,
        "tag_counts": {str(k): v for k, v in sorted(tag_counts.items())},
        "interesting_strings": urls[:80],
    }
    json.dump(report, open(OUT, "w"), indent=2)
    print("\nwrote", OUT)

if __name__ == "__main__":
    main()
