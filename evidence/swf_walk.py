#!/usr/bin/env python3
"""Find the correct tag-stream start byte: try starts 0..40, walk tags, report which
start consumes the whole file and ends with End tag."""
import struct

FWS = open("/root/Documents/deepseek-harness/default-workspace/mario63-android/evidence/super-mario-63.fws","rb").read()
TAGS = {0:"End",1:"ShowFrame",2:"DefineShape",4:"PlaceObject",5:"RemoveObject",6:"DefineBits",
    7:"DefineButton",8:"JPEGTables",9:"SetBackgroundColor",11:"DefineFont",12:"DoAction",
    13:"DefineFontInfo",14:"DefineSound",15:"StartSound",20:"DefineShape2",21:"DefineText2",
    22:"DefineButton2",23:"PlaceObject2",26:"ExportAssets",28:"SoundStreamHead",30:"DefineMorphShape",
    34:"DefineBinaryData",35:"DefineFontInfo2",38:"SetTabIndex",40:"FileAttributes",45:"DefineFontAlignZones",
    46:"CSMTextSettings",47:"DefineFont3",48:"SymbolClass",49:"Metadata",56:"DefineScalingGrid",
    58:"DoABC",59:"DefineShape4",70:"ProductInfo",86:"DefineBitsJPEG3",88:"DefineBitsLossless2",90:"DefineBitsJPEG2"}

def walk(start):
    pos = start
    counts = {}; ntags = 0; last = None
    while pos + 2 <= len(FWS):
        tc = struct.unpack("<H", FWS[pos:pos+2])[0]
        code = tc >> 6; length = tc & 0x3F
        hdr_end = pos + 2
        pos += 2
        if length == 0x3F:
            if pos + 4 > len(FWS): return counts, ntags, last, pos, "trunc-extlen"
            length = struct.unpack("<I", FWS[pos:pos+4])[0]; pos += 4
        if pos + length > len(FWS):
            return counts, ntags, last, pos, "trunc-data@%d need %d have %d" % (pos, length, len(FWS)-pos)
        pos += length
        counts[code] = counts.get(code,0)+1
        ntags += 1
        last = code
        if code == 0:
            return counts, ntags, last, pos, "End-tag"
    return counts, ntags, last, pos, "EOF"

for start in range(0, 41):
    counts, ntags, last, end, why = walk(start)
    if ntags > 5 or start < 6:
        print("start=%2d ntags=%5d end=%9d/%d last=%s %s" % (start, ntags, end, len(FWS), TAGS.get(last,'?') if last is not None else '-', why))
