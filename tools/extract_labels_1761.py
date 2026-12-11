#!/usr/bin/env python3
"""Extract default/es string resources directly from an APK's resources.arsc.
No AAPT output encoding round trip; no runtime/inferred control counts.
"""
import argparse, csv, datetime, hashlib, json, pathlib, struct, zipfile


def u16(b, p): return struct.unpack_from('<H', b, p)[0]
def u32(b, p): return struct.unpack_from('<I', b, p)[0]


def chunks(b, start, end):
    p = start
    while p < end:
        kind, header, size = struct.unpack_from('<HHI', b, p)
        if size < header or header < 8 or p + size > end:
            raise ValueError(f'Invalid resource chunk at {p}')
        yield p, kind, header, size
        p += size
    if p != end:
        raise ValueError('Chunk boundary mismatch')


def string_pool(b, p):
    count = u32(b, p + 8)
    flags = u32(b, p + 16)
    start = p + u32(b, p + 20)
    header = u16(b, p + 2)
    strings = []
    for i in range(count):
        q = start + u32(b, p + header + i * 4)
        if flags & 0x100:
            def length8(q):
                n = b[q]; q += 1
                if n & 0x80:
                    n = ((n & 0x7f) << 8) | b[q]; q += 1
                return n, q
            _, q = length8(q)
            n, q = length8(q)
            strings.append(b[q:q+n].decode('utf-8', 'strict'))
        else:
            n = u16(b, q); q += 2
            if n & 0x8000:
                n = ((n & 0x7fff) << 16) | u16(b, q); q += 2
            strings.append(b[q:q+n*2].decode('utf-16-le', 'strict'))
    return strings


def locale(config):
    # Exact default and exact es. Other region/script/density/SDK qualifiers
    # remain outside this comparison, rather than being silently conflated.
    stripped = bytearray(config)
    stripped[:4] = b'\0' * 4
    lang = bytes(stripped[8:10])
    stripped[8:10] = b'\0' * 2
    if any(stripped): return None
    return {b'\0\0':'default', b'es':'es'}.get(lang)


def extract(apk):
    with zipfile.ZipFile(apk) as z:
        b = z.read('resources.arsc')
    if u16(b, 0) != 2: raise ValueError('Not a resource table')
    global_strings = None
    records = {}
    for p, kind, header, size in chunks(b, u16(b, 2), u32(b, 4)):
        if kind == 1:
            global_strings = string_pool(b, p)
        elif kind == 0x200:
            package = u32(b, p + 8)
            types = string_pool(b, p + u32(b, p + 268))
            keys = string_pool(b, p + u32(b, p + 276))
            type_offset = u32(b, p + 284) if header >= 288 else 0
            for q, k, h, s in chunks(b, p + header, p + size):
                if k != 0x201: continue
                type_id, flags = b[q+8:q+10]
                if types[type_id-1] != 'string': continue
                config_len = u32(b, q + 20)
                loc = locale(b[q+20:q+20+config_len])
                if loc is None: continue
                count = u32(b, q + 12)
                start = q + u32(b, q + 16)
                if flags & 1:
                    offsets = [(u16(b, q+h+4*i), u16(b, q+h+4*i+2)*4) for i in range(count)]
                elif flags & 2:
                    offsets = [(i, u16(b, q+h+2*i)*4) for i in range(count) if u16(b, q+h+2*i) != 0xffff]
                else:
                    offsets = [(i, u32(b, q+h+4*i)) for i in range(count) if u32(b, q+h+4*i) != 0xffffffff]
                for idx, off in offsets:
                    e = start + off
                    entry_size, entry_flags, key = struct.unpack_from('<HHI', b, e)
                    if entry_flags & 1: continue
                    v = e + entry_size
                    data_type = b[v+3]
                    if data_type != 3: continue
                    rid = (package << 24) | ((type_id+type_offset) << 16) | idx
                    row = records.setdefault(rid, {'resource_id': f'0x{rid:08x}', 'resource_name': keys[key], 'default_text': '', 'es_text': '', 'origin': 'RECURSO', '_default_present': False, '_es_present': False})
                    col = 'default_text' if loc == 'default' else 'es_text'
                    row[col] = global_strings[u32(b, v+4)]
                    row['_'+loc+'_present'] = True
    return [records[k] for k in sorted(records)]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('apk', type=pathlib.Path)
    ap.add_argument('--output', required=True, type=pathlib.Path)
    ap.add_argument('--receipt', required=True, type=pathlib.Path)
    a = ap.parse_args()
    rows = extract(a.apk)
    a.output.parent.mkdir(parents=True, exist_ok=True)
    with a.output.open('w', encoding='utf-8', newline='') as f:
        writer = csv.DictWriter(f, fieldnames=['resource_id','resource_name','default_text','es_text','origin'], delimiter='\t', lineterminator='\n', extrasaction='ignore')
        writer.writeheader(); writer.writerows(rows)
    receipt = {'created_at_utc': datetime.datetime.now(datetime.timezone.utc).isoformat(), 'script_sha256':hashlib.sha256(pathlib.Path(__file__).read_bytes()).hexdigest(), 'apk_sha256': hashlib.sha256(a.apk.read_bytes()).hexdigest(), 'method':'Direct resources.arsc string pool and ResTable_type decode; exact default/es configs; UTF-8 output', 'records':len(rows), 'both':sum(r['_default_present'] and r['_es_present'] for r in rows), 'default_only':sum(r['_default_present'] and not r['_es_present'] for r in rows), 'es_only':sum(r['_es_present'] and not r['_default_present'] for r in rows), 'both_equal':sum(r['_default_present'] and r['_es_present'] and r['default_text']==r['es_text'] for r in rows), 'both_different':sum(r['_default_present'] and r['_es_present'] and r['default_text']!=r['es_text'] for r in rows), 'different':sum(r['default_text'] != r['es_text'] for r in rows), 'output_sha256':hashlib.sha256(a.output.read_bytes()).hexdigest(), 'visible_controls':None}
    a.receipt.parent.mkdir(parents=True, exist_ok=True)
    a.receipt.write_text(json.dumps(receipt, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
    print(json.dumps(receipt, ensure_ascii=False))


if __name__ == '__main__': main()
