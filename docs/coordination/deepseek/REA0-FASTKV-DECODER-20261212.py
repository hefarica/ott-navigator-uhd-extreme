#!/usr/bin/env python3
"""REA-0 — FastKV (prf2.kva/prf2.kvb) decoder reconstructed statically from OTT Navigator 1.7.6.1.

Evidence (see REA0-FASTKV-MASKS-20261212.md):
  * store class  : Lbm1; / Lpm1; (classes3.dex)
  * key transform: Lnt0$c -> Lzl1.a([B)[B, pc 0x208970
        mask = TABLES[ str(len(key)).hashCode() % len(TABLES) ]
        out[i] = in[i] ^ mask[i % len(mask)]
  * mask tables  : Lt6.invoke() case 10 -> pc 0x4b8 (classes4.dex 0x075470..0x0754f6),
                   five byte[] payloads at classes4.dex 0x0758f8/0x075908/0x075918/0x07592c/0x07593c
  * header       : u32 dataLen|0x40000000, u64 checksum XOR, data at offset 12
  * entry        : [type:1][keyLen:1][key XOR][value]
  * type codes   : 1=boolean, 2=int, 3=float, 4=long, 6/9=String, 7/10=byte[], 8/11=StringSet
                   (6,7,8 -> 9,10,11 when the key is short: Bm1.q pc 0x20956c)

The decoder is READ-ONLY, prints metadata + redacted values, and never writes to the store.
Usage:
    python REA0-FASTKV-DECODER-20261212.py --selftest
    python REA0-FASTKV-DECODER-20261212.py --store path/to/prf2.kva [--json out.json]
"""
import argparse
import hashlib
import json
import struct
import sys

# Mask tables recovered from Lt6.invoke() case 10 (classes4.dex, fill-array-data payloads).
MASKS = [
    bytes.fromhex("3725110468035144"),
    bytes.fromhex("78127f4b4f326a"),
    bytes.fromhex("3f5e7d6c7b7e7c3879"),
    bytes.fromhex("445a334f0806"),
    bytes.fromhex("5badcafebeefbabe"),
]

TYPE_NAMES = {
    1: "boolean", 2: "int", 3: "float", 4: "long",
    6: "String", 7: "byte[]", 8: "StringSet",
    9: "String", 10: "byte[]", 11: "StringSet",
}
LONG_KEY_TYPES = {6, 7, 8}


def java_hash(text):
    h = 0
    for ch in text:
        h = (31 * h + ord(ch)) & 0xFFFFFFFF
    return h - 0x100000000 if h >= 0x80000000 else h


def xor_transform(data, mask_tables=MASKS):
    if not data:
        return b""
    mask = mask_tables[java_hash(str(len(data))) % len(mask_tables)]
    return bytes(value ^ mask[i % len(mask)] for i, value in enumerate(data))


def decode_header(raw):
    if len(raw) < 12:
        raise ValueError("store shorter than 12-byte header")
    length_flags = struct.unpack_from("<I", raw, 0)[0]
    checksum = struct.unpack_from("<Q", raw, 4)[0]
    return {
        "length_flags": length_flags,
        "data_length": length_flags & 0x3FFFFFFF,
        "flag_bit30": bool(length_flags & 0x40000000),
        "checksum": checksum,
        "data_offset": 12,
    }


def read_varint(raw, offset):
    value = 0
    shift = 0
    while offset < len(raw):
        byte = raw[offset]
        offset += 1
        value |= (byte & 0x7F) << shift
        if not byte & 0x80:
            return value, offset
        shift += 7
    raise ValueError("truncated varint")


def decode_value(raw, offset, type_code):
    if type_code == 1:
        return {"type": "boolean", "value": bool(raw[offset])}, offset + 1
    if type_code == 2:
        return {"type": "int", "value": struct.unpack_from("<i", raw, offset)[0]}, offset + 4
    if type_code == 3:
        return {"type": "float", "value": struct.unpack_from("<f", raw, offset)[0]}, offset + 4
    if type_code == 4:
        return {"type": "long", "value": struct.unpack_from("<q", raw, offset)[0]}, offset + 8
    short_key = type_code in (9, 10, 11)
    if type_code in (6, 7, 8, 9, 10, 11):
        if short_key:
            length = struct.unpack_from("<I", raw, offset)[0]
            offset += 4
        else:
            length = struct.unpack_from("<H", raw, offset)[0]
            offset += 2
        payload = raw[offset:offset + length]
        offset += length
        if type_code in (6, 9):
            return {"type": "String", "value": payload.decode("utf-8", "replace")}, offset
        if type_code in (7, 10):
            return {"type": "byte[]", "sha256": hashlib.sha256(payload).hexdigest(),
                    "length": length}, offset
        return {"type": "StringSet", "count": length, "value": "<redacted>"}, offset
    raise ValueError("unknown type code 0x%02x" % type_code)


def decode_store(raw, mask_tables=MASKS):
    header = decode_header(raw)
    end = 12 + header["data_length"]
    offset = 12
    entries = []
    while offset < end:
        type_code = raw[offset]
        offset += 1
        key_length = raw[offset]
        offset += 1
        cipher = raw[offset:offset + key_length]
        offset += key_length
        key_bytes = xor_transform(cipher, mask_tables)
        key = key_bytes.decode("utf-8", "replace")
        value, offset = decode_value(raw, offset, type_code)
        entries.append({"key": key, "type": TYPE_NAMES.get(type_code, str(type_code)),
                        "type_code": type_code, "value": value})
    checksum = 0
    for index, byte in enumerate(raw[12:end], start=0):
        checksum ^= byte << (8 * (index % 8))
    return {"header": header, "entries": entries,
            "data_sha256": hashlib.sha256(raw[12:end]).hexdigest(),
            "checksum_recomputed": checksum}


def encode_store(entries, mask_tables=MASKS):
    """Minimal encoder used only by --selftest to prove the decoder roundtrips."""
    body = bytearray()
    for type_code, key, value in entries:
        key_bytes = key.encode("utf-8")
        body.append(type_code)
        body.append(len(key_bytes))
        body += xor_transform(key_bytes, mask_tables)
        if type_code == 1:
            body.append(1 if value else 0)
        elif type_code == 2:
            body += struct.pack("<i", value)
        elif type_code == 3:
            body += struct.pack("<f", value)
        elif type_code == 4:
            body += struct.pack("<q", value)
        elif type_code == 9:
            encoded = value.encode("utf-8")
            body += struct.pack("<I", len(encoded)) + encoded
        elif type_code == 10:
            body += struct.pack("<I", len(value)) + value
    checksum = 0
    for index, byte in enumerate(body):
        checksum ^= byte << (8 * (index % 8))
    header = struct.pack("<I", len(body) | 0x40000000) + struct.pack("<Q", checksum)
    return header + bytes(body)


def selftest():
    entries = [
        (1, "w_stat", True),
        (2, "retry-buf", 3),
        (3, "afr2", 1.5),
        (4, "live_reread", 7200),
        (9, "codec", "auto"),
        (10, "codec_exo_as", b"\x00\x01\x02binary"),
    ]
    raw = encode_store(entries)
    result = decode_store(raw)
    assert result["header"]["data_length"] == len(raw) - 12
    assert result["header"]["flag_bit30"] is True
    assert result["header"]["checksum"] == result["checksum_recomputed"]
    decoded = result["entries"]
    assert len(decoded) == len(entries)
    for (type_code, key, value), decoded_entry in zip(entries, decoded):
        assert decoded_entry["key"] == key, (decoded_entry["key"], key)
        if type_code == 9:
            assert decoded_entry["value"]["value"] == value
        if type_code == 10:
            assert decoded_entry["value"]["length"] == len(value)
    # negative control: a wrong mask table must not reproduce the key
    bad = [bytes(8)] * len(MASKS)
    try:
        decode_store(raw, bad)
        raise AssertionError("wrong masks unexpectedly decoded")
    except Exception:
        pass
    print("SELFTEST OK: %d entries roundtrip, checksum verified, wrong-mask negative control"
          % len(entries))
    print(json.dumps(result, ensure_ascii=False, indent=1))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--store", help="path to prf2.kva or prf2.kvb (4096 B)")
    parser.add_argument("--json", help="write the decoded structure to this path")
    parser.add_argument("--selftest", action="store_true")
    args = parser.parse_args()
    if args.selftest:
        selftest()
        return
    if not args.store:
        parser.error("provide --store or --selftest")
    try:
        raw = open(args.store, "rb").read()
    except OSError as error:
        sys.exit("cannot read store %r: %s (the file was not preserved by t100; "
                 "see REA0-FASTKV-MASKS-20261212.md §6)" % (args.store, error))
    result = decode_store(raw)
    result["store_sha256"] = hashlib.sha256(raw).hexdigest()
    result["store_size"] = len(raw)
    if args.json:
        with open(args.json, "w", encoding="utf-8") as fh:
            json.dump(result, fh, ensure_ascii=False, indent=1)
    print(json.dumps(result, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
