import zipfile, shutil, os

def patch_class(data):
    old_dec = b"java/net/URLDecoder"
    old_enc = b"java/net/URLEncoder"
    new_cls = b"com/axeci/smoothplayer/BackportUrlCodec"
    old_col = b"java/util/stream/Collectors"
    new_col = b"com/axeci/smoothplayer/BackportCollectors"
    if old_dec not in data and old_enc not in data and old_col not in data:
        return data
    if len(data) < 10 or data[:4] != b"\xca\xfe\xba\xbe":
        return data
    cp_count = int.from_bytes(data[8:10], "big")
    pos = 10
    entries = [None]
    i = 1
    while i < cp_count:
        tag = data[pos]
        if tag == 1:
            ln = int.from_bytes(data[pos+1:pos+3], "big")
            entries.append((tag, data[pos+3:pos+3+ln]))
            pos += 3 + ln
        elif tag in (7, 8, 16, 19, 20):
            entries.append((tag, data[pos+1:pos+3]))
            pos += 3
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            entries.append((tag, data[pos+1:pos+5]))
            pos += 5
        elif tag in (5, 6):
            entries.append((tag, data[pos+1:pos+9]))
            entries.append(None)
            pos += 9
            i += 1
        elif tag == 15:
            entries.append((tag, data[pos+1:pos+4]))
            pos += 4
        else:
            return data
        i += 1
    rest = data[pos:]
    changed = False
    for idx in range(1, len(entries)):
        ent = entries[idx]
        if ent and ent[0] == 1 and ent[1] in (old_dec, old_enc):
            entries[idx] = (1, new_cls)
            changed = True
        elif ent and ent[0] == 1 and ent[1] == old_col:
            entries[idx] = (1, new_col)
            changed = True
    if not changed:
        return data
    out = bytearray(data[:10])
    for idx in range(1, len(entries)):
        ent = entries[idx]
        if ent is None:
            continue
        tag, payload = ent
        out.append(tag)
        if tag == 1:
            out += len(payload).to_bytes(2, "big") + payload
        else:
            out += payload
    out += rest
    return bytes(out)

os.makedirs("build/patched_libs", exist_ok=True)
with zipfile.ZipFile("libs/newpipe.jar", "r") as zin, zipfile.ZipFile("build/patched_libs/newpipe.jar", "w") as zout:
    for item in zin.infolist():
        b = zin.read(item.filename)
        if item.filename.endswith(".class"):
            b = patch_class(b)
        zout.writestr(item, b)
shutil.move("build/patched_libs/newpipe.jar", "libs/newpipe.jar")
print("newpipe.jar parchado OK")
