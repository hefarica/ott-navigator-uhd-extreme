"""Check app-specific Kotlin ABI across every DEX in the exact APK being delivered."""
import argparse
from pathlib import Path
import re
from struct import unpack_from
import zipfile

PREFIX = b"Lcom/hfrc/ottnavigator/uhdextreme/"
READER = PREFIX + b"playback/net/ResilientHttpConnection;"
SIGNATURE = (READER, b"availableBytes$app_baseDebug", (), b"I")


def report(apk):
    refs = set()
    records = {}
    parents = {}
    def parse(data):
        def u32(at):
            return unpack_from("<I",data,at)[0]
        def table(at,size):
            return range(u32(at+4),u32(at+4)+size*u32(at),size)
        def var(at):
            out = 0
            for i in range(5):
                b = data[at+i]
                out |= (b & 127) << (i*7)
                if b < 128:
                    return out,at+i+1
            raise ValueError("DEX ULEB128")
        def string(p):
            _,offset = var(u32(p))
            return data[offset:data.index(b"\x00",offset)]
        strings=[string(p) for p in table(56,4)]
        names=[strings[u32(p)] for p in table(64,4)]
        def types(p):
            return () if not p else tuple(names[i] for i in unpack_from("<%dH"%u32(p),data,p+4))
        protos=[(types(u32(p+8)),names[u32(p+4)]) for p in table(72,12)]
        methods=[(names[c],strings[n],*protos[t]) for c,t,n in
                 (unpack_from("<HHI",data,p) for p in table(88,8))]
        refs.update(r for r in methods if r[0].startswith(PREFIX) and b"$app_" in r[1])
        for p in table(96,32):
            owner=names[u32(p)]
            if not owner.startswith(PREFIX):
                continue
            parent=u32(p+8)
            parents[owner]=types(u32(p+12))+(() if parent==0xffffffff else (names[parent],))
            offset=u32(p+24)
            if not offset:
                continue
            counts=[]
            for _ in range(4):
                count,offset=var(offset)
                counts.append(count)
            for _ in range(2*(counts[0]+counts[1])):
                _,offset=var(offset)
            for count in counts[2:]:
                idx=0
                for _ in range(count):
                    diff,offset=var(offset)
                    idx+=diff
                    access,offset=var(offset)
                    code,offset=var(offset)
                    method=methods[idx]
                    records[method]=(access,code)
    with zipfile.ZipFile(apk) as z:
        for path in z.namelist():
            if re.fullmatch("classes[0-9]*[.]dex",path):
                parse(z.read(path))
    def resolves(sig,seen):
        if sig in records:
            return True
        if sig[0] in seen:
            return False
        return any(resolves((base,*sig[1:]),seen|{sig[0]}) for base in parents.get(sig[0],()))
    unresolved=sorted(r for r in refs if not resolves(r,set()))
    return records,refs,unresolved


def verify_transport(apk):
    records,refs,unresolved=report(apk)
    if unresolved:
        raise ValueError("Unresolved app method(s): "+str(unresolved[:10]))
    access,body=records.get(SIGNATURE,(0,0))
    if SIGNATURE not in refs or not body or access & (1|8|1024) != 1:
        raise ValueError("Missing public instance HTTP reader for signed Cristal")
    print("APK reader ABI verified, %d module methods"%len(refs))


if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("apk",type=Path)
    verify_transport(parser.parse_args().apk)
