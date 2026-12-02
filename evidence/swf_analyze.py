#!/usr/bin/env python3
"""W2 deep analysis: find correct SWF header (brute force nbits), walk tags in sync,
inspect DoAction bytecode for getURL/loadMovie usage of external URL."""
import struct, re, json, zlib

RAW = open("/root/Documents/deepseek-harness/default-workspace/craft-anything-targets/super-mario-63.swf","rb").read()
FWS = zlib.decompress(RAW[8:])   # CWS -> FWS, verified complete (unused_data empty)

def bits(buf, pos, n):
    v = 0
    for i in range(n):
        v = (v << 1) | ((buf[(pos+i)//8] >> (7 - ((pos+i) % 8))) & 1)
    return v, pos + n

def try_header(pos):
    """Try parsing rect starting at bit pos. Return dict if sane."""
    nbits, p = bits(FWS, pos, 5)
    if nbits < 1 or nbits > 20:
        return None
    xmin, p = bits(FWS, p, nbits); xmax, p = bits(FWS, p, nbits)
    ymin, p = bits(FWS, p, nbits); ymax, p = bits(FWS, p, nbits)
    fr_raw, p = bits(FWS, p, 16)
    # option A: frame count immediately (bit aligned)
    fc_a = struct.unpack("<H", FWS[p//8:(p//8)+2])[0] if p % 8 == 0 else None
    # option B: align to byte after frame rate
    p2 = (p + 7) // 8 * 8
    fc_b = struct.unpack("<H", FWS[p2//8:(p2//8)+2])[0]
    fr = fr_raw / 256.0
    sane = (2000 <= xmax-xmin <= 40000) and (2000 <= ymax-ymin <= 40000) and (1 <= fr <= 120) and (1 <= fc_b <= 200000)
    return dict(nbits=nbits, rect=(xmin,xmax,ymin,ymax), fr_raw=fr_raw, fr=fr, fc_b=fc_b, fc_a=fc_a, sane=sane, end_bit=p)

# search: rect can start at bit 0 of FWS (standard) — try also small offsets
for start in range(0, 3):
    h = try_header(start)
    if h:
        print(f"start bit {start}: nbits={h['nbits']} rect twips={h['rect']} "
              f"px={((h['rect'][1]-h['rect'][0])/20):.1f}x{((h['rect'][3]-h['rect'][2])/20):.1f} "
              f"fps={h['fr']:.2f} frameCount={h['fc_b']} sane={h['sane']}")

h = try_header(0)
print("chosen header:", h)

# ---- walk tags from end of header (byte aligned after frame count) ----
pos = (h['end_bit'] + 7) // 8 * 8   # byte align after frame rate+count region
# simpler: frame count is UI16 at p2 byte aligned; tags start right after those 2 bytes
p2 = ( (h['end_bit'] - 16) + 7 ) // 8 * 8   # not precise; recompute cleanly below

TAGS = {0:"End",1:"ShowFrame",2:"DefineShape",4:"PlaceObject",5:"RemoveObject",6:"DefineBits",
    7:"DefineButton",8:"JPEGTables",9:"SetBackgroundColor",11:"DefineFont",12:"DoAction",
    13:"DefineFontInfo",14:"DefineSound",15:"StartSound",20:"DefineShape2",21:"DefineText2",
    22:"DefineButton2",23:"PlaceObject2",26:"ExportAssets",28:"SoundStreamHead",30:"DefineMorphShape",
    34:"DefineBinaryData",35:"DefineFontInfo2",38:"SetTabIndex",40:"FileAttributes",45:"DefineFontAlignZones",
    46:"CSMTextSettings",47:"DefineFont3",48:"SymbolClass",49:"Metadata",56:"DefineScalingGrid",
    58:"DoABC",59:"DefineShape4",70:"ProductInfo",86:"DefineBitsJPEG3",88:"DefineBitsLossless2",90:"DefineBitsJPEG2"}

def walk(start_byte):
    pos = start_byte
    counts = {}; doactions = []; doabcs = []
    while pos + 2 <= len(FWS):
        tc = struct.unpack("<H", FWS[pos:pos+2])[0]
        code = tc >> 6; length = tc & 0x3F
        pos += 2
        if length == 0x3F:
            length = struct.unpack("<I", FWS[pos:pos+4])[0]; pos += 4
        data = FWS[pos:pos+length]; pos += length
        counts[code] = counts.get(code,0)+1
        if code == 12: doactions.append((pos-length, data))
        if code == 82: doabcs.append(data)
        if code == 0:
            break
    return counts, doactions, doabcs, pos

# The frame count position: bits after frame rate. Compute byte pos of frame count:
# rect bits end at h['end_bit']; frame rate 16 bits after that; frame count 16 bits after; then tags
cnt_bit = h['end_bit'] + 16
# try both aligned and unaligned starts for tags
results = {}
for label, start in [("byte-aligned-after-count", (cnt_bit+16+7)//8*8),
                     ("byte-aligned-after-rate", (h['end_bit']+16+7)//8*8),
                     ("immediate-bit-as-byte", h['end_bit']//8)]:
    if start + 2 <= len(FWS):
        counts, da, dab, endp = walk(start)
        # sanity: does walk end with End tag near EOF?
        results[label] = (counts, len(da), len(dab), endp, len(FWS))
        print(f"\nwalk from {label}: start={start} end={endp} filelen={len(FWS)}")
        print("  tags:", {TAGS.get(k,'?'):v for k,v in sorted(counts.items()) if v})
        print("  DoAction tags:", len(da), "DoABC tags:", len(dab))

# Use byte-aligned-after-count for DoAction inspection
counts, da, dab, endp = walk((cnt_bit+16+7)//8*8)
print("\n--- inspect DoAction tags for URL usage ---")
target = b"runouw.sheezyart.com"
for i,(off,data) in enumerate(da):
    idx = data.find(target)
    print(f"DoAction[{i}] at file_off={off} len={len(data)} contains_url={idx>=0}")
    if idx >= 0:
        lo = max(0, idx-40); hi = min(len(data), idx+len(target)+40)
        print("  context hex:", data[lo:hi].hex())
        print("  context ascii:", ''.join(chr(b) if 32<=b<127 else '.' for b in data[lo:hi]))

json.dump({
  "header": h, "tag_counts": {str(k):v for k,v in sorted(counts.items())},
  "doaction_count": len(da), "doabc_count": len(dab),
}, open("/root/Documents/deepseek-harness/default-workspace/mario63-android/evidence/swf_analyze.json","w"), indent=2)
