#!/usr/bin/env python3
"""Final W2 tag walk from canonical start (byte 13). Summarize tags, dump DoAction
bytecode, and check whether http://runouw.sheezyart.com is used with getURL/loadMovie."""
import struct, re, json, zlib

FWS = open("/root/Documents/deepseek-harness/default-workspace/mario63-android/evidence/super-mario-63.fws","rb").read()
TAGS = {0:"End",1:"ShowFrame",2:"DefineShape",4:"PlaceObject",5:"RemoveObject",6:"DefineBits",
    7:"DefineButton",8:"JPEGTables",9:"SetBackgroundColor",11:"DefineFont",12:"DoAction",
    13:"DefineFontInfo",14:"DefineSound",15:"StartSound",20:"DefineShape2",21:"DefineText2",
    22:"DefineButton2",23:"PlaceObject2",26:"ExportAssets",28:"SoundStreamHead",30:"DefineMorphShape",
    34:"DefineBinaryData",35:"DefineFontInfo2",38:"SetTabIndex",40:"FileAttributes",45:"DefineFontAlignZones",
    46:"CSMTextSettings",47:"DefineFont3",48:"SymbolClass",49:"Metadata",56:"DefineScalingGrid",
    58:"DoABC",59:"DefineShape4",70:"ProductInfo",86:"DefineBitsJPEG3",88:"DefineBitsLossless2",90:"DefineBitsJPEG2"}

ACTIONS = {0x00:"End",0x04:"NextFrame",0x05:"PrevFrame",0x06:"Play",0x07:"Stop",0x08:"ToggleQuality",
    0x09:"StopSounds",0x0D:"GetURL",0x0E:"WaitForFrame",0x0F:"SetTarget",0x10:"GotoLabel",
    0x11:"LoadMovie",0x12:"GotoFrame",0x13:"GotoFrame2",0x14:"GotoLabel"}

pos = 13
counts = {}; doactions = []; n=0
while pos + 2 <= len(FWS):
    tc = struct.unpack("<H", FWS[pos:pos+2])[0]
    code = tc >> 6; length = tc & 0x3F
    pos += 2
    if length == 0x3F:
        length = struct.unpack("<I", FWS[pos:pos+4])[0]; pos += 4
    data = FWS[pos:pos+length]; pos += length
    counts[code] = counts.get(code,0)+1
    if code == 12:
        doactions.append((n, data))
    if code == 0:
        break
    n += 1

print("total tags walked:", n, "final pos:", pos, "of", len(FWS))
print("top tag types:")
for k in sorted(counts, key=lambda c:-counts[c])[:18]:
    print("  %3s %-18s x%d" % (k, TAGS.get(k,'?'), counts[k]))

print("\n--- DoAction tags:", len(doactions))
target = b"runouw.sheezyart.com"
for i,(ti,data) in enumerate(doactions):
    idx = data.find(target)
    print("DoAction #%d len=%d url_present=%s" % (ti, len(data), idx>=0))
    if idx >= 0:
        lo=max(0,idx-32); hi=min(len(data), idx+len(target)+16)
        print("  context:", data[lo:hi].hex())
    # list action opcodes in first 200 bytes
    opcodes = []
    p = 0
    while p < min(len(data), 400):
        op = data[p]
        opcodes.append(op)
        p += 1
        if op == 0x00: break
    print("  first action opcodes:", [hex(o) for o in opcodes[:20]])

json.dump({"tag_counts":{str(k):v for k,v in sorted(counts.items())},"doactions":len(doactions)},
          open("/root/Documents/deepseek-harness/default-workspace/mario63-android/evidence/swf_tags.json","w"), indent=2)
