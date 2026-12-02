#!/usr/bin/env python3
"""Root-timeline frame inspector (gen3): groups the tag stream of the decompressed
FWS body (evidence/super-mario-63.fws == FWS[8:] uncompressed) by ShowFrame."""
import struct, collections, sys
d=open('evidence/super-mario-63.fws','rb').read()
# body starts with the frame-size RECT (no 8-byte FWS header)
def read_rect(d, off):
    nb=d[off]; nbits=(nb>>3)&0x1f; return off+((5+nbits*4+7)//8)
off=read_rect(d,0)
fps_raw=struct.unpack('<H', d[off:off+2])[0]; off+=2
fps=fps_raw/256.0
framecount=struct.unpack('<H', d[off:off+2])[0]; off+=2
sys.stderr.write("body: fps=%d framecount=%d tags_start=%d total_bytes=%d\n"%(fps,framecount,off,len(d)))
frames=[]; cur=collections.Counter(); labels=[]; placed=[]; removed=[]
counts=collections.Counter(); i=off
while i < len(d):
    if i+2 > len(d): break
    cl=struct.unpack('<H', d[i:i+2])[0]; i+=2
    code=cl>>6; ln=cl&0x3f
    if ln==0x3f:
        ln=struct.unpack('<I', d[i:i+4])[0]; i+=4
    body=d[i:i+ln]; i+=ln
    if code==0:
        frames.append((cur,labels,placed,removed)); counts[0]+=1; break
    if code==1:
        frames.append((cur,labels,placed,removed)); cur=collections.Counter(); labels=[]; placed=[]; removed=[]; counts[1]+=1; continue
    if code==43:
        labels.append(body.decode('utf-8','replace')); counts[43]+=1; continue
    if code in (26,70):
        depth=struct.unpack('<H', body[1:3])[0]; placed.append(depth)
        if code==26: counts[26]+=1
        else: counts[70]+=1
        continue
    if code==28:
        removed.append(struct.unpack('<H', body[0:2])[0]); counts[28]+=1; continue
    if code==12:
        cur['DoAction']+=1; counts[12]+=1; continue
    if code==24: counts['Protect']+=1; continue
    if code==9:  counts['SetBGColor']+=1; continue
    if code==69: counts['FileAttributes']+=1; continue
    cur['T%d'%code]+=1; counts['T%d'%code]+=1
print("ShowFrames terminated:", counts[1])
for idx,(c,lab,pl,rm) in enumerate(frames,1):
    print("frame %2d | labels=%-28s | place@%-30s | remove@%-24s | %s"%(idx,','.join(lab) if lab else '-', ','.join(map(str,pl)) or '-', ','.join(map(str,rm)) or '-', dict(c) or '{}'))
print("TOTAL TAGS:", sum(v for k,v in counts.items() if k!=1), dict(counts))
