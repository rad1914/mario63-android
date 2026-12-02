#!/usr/bin/env python3
data = open("/root/Documents/deepseek-harness/default-workspace/mario63-android/evidence/super-mario-63.fws","rb").read()
print("bytes 96-260:")
for i in range(96, 260, 16):
    chunk = data[i:i+16]
    asc = "".join(chr(b) if 32 <= b < 127 else "." for b in chunk)
    print("%5d: %-48s  %s" % (i, chunk.hex(), asc))
print()
idx = data.find(b"runouw.sheezyart.com")
print("URL at offset:", idx)
print("context hex:", data[idx-60:idx+60].hex())
