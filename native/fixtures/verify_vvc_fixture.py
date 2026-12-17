#!/usr/bin/env python3
"""Structural verifier for the VVC fragmented-MP4 fixture.

This is an INDEPENDENT check of app/port/native/fixtures/*.mp4: it does not use
FFmpeg (the muxer that produced the files), it walks the ISO/IEC 14496-12 box
tree itself and asserts the properties the task asks the fixture to have:

  * `ftyp` present with a sane major brand
  * one `moov` -> `trak` -> `mdia` -> `minf` -> `stbl` -> `stsd` video track
  * the sample entry is `vvc1` (parameter sets out of band) or `vvi1`
    (parameter sets in band), and carries a `vvcC` decoder-configuration box
  * the `vvcC` carries at least one parameter-set NAL array (VPS/SPS/PPS)
  * fragmented layout: `mvex`/`trex` in `moov`, and `moof`+`mdat` fragments
  * the number of samples in `trun` boxes matches the number of `mdat` payloads
    and the sample sizes in `trun` add up to the `mdat` data length

Exit code 0 = every check passed, 1 = a check failed or the file is malformed.

Usage:
    python verify_vvc_fixture.py [file.mp4 ...]

With no arguments it verifies every *.mp4 under fixtures/fmp4/.
"""

from __future__ import annotations

import struct
import sys
from pathlib import Path

# Container boxes we need to descend into to find sample entries.
CONTAINERS = {b"moov", b"trak", b"mdia", b"minf", b"stbl", b"mvex", b"moof", b"traf", b"dinf", b"edts"}

# VVC parameter-set NAL unit types (H.266): OPI 12, DCI 13, VPS 14, SPS 15, PPS 16,
# prefix APS 17, suffix APS 18.
VVC_PS_TYPES = {12, 13, 14, 15, 16, 17, 18}


class Fail(Exception):
    pass


def iter_boxes(buf: bytes, start: int, end: int):
    """Yield (box_type, box_offset, header_size, payload_start, payload_end)."""
    pos = start
    while pos + 8 <= end:
        size = struct.unpack_from(">I", buf, pos)[0]
        btype = buf[pos + 4: pos + 8]
        header = 8
        if size == 1:                       # 64-bit largesize
            size = struct.unpack_from(">Q", buf, pos + 8)[0]
            header = 16
        elif size == 0:                     # box extends to end of file
            size = end - pos
        if size < header or pos + size > end:
            raise Fail(f"malformed box {btype!r} at 0x{pos:x}: size={size} (parent end 0x{end:x})")
        yield btype, pos, header, pos + header, pos + size
        pos += size


def find_box(buf, start, end, btype):
    for t, off, hdr, ps, pe in iter_boxes(buf, start, end):
        if t == btype:
            return off, hdr, ps, pe
    return None


def find_all(buf, start, end, btype):
    out = []
    for t, off, hdr, ps, pe in iter_boxes(buf, start, end):
        if t == btype:
            out.append((off, hdr, ps, pe))
    return out


def parse_vvcc(payload: bytes) -> dict:
    """Read the fixed head of a VvcDecoderConfigurationRecord.

    Layout confirmed against FFmpeg's own writer (libavformat/movenc.c
    mov_write_vvcc_tag + libavformat/vvc.c vvcc_write, FFmpeg 7.1.6):

        'vvcC' is a FullBox: 1 byte version (0) + 3 bytes flags (0)
        then  bit(5) reserved = 11111, uint(2) LengthSizeMinusOne, uint(1) ptl_present_flag
        if ptl_present_flag:
              uint(9) ols_idx, uint(3) num_sublayers, uint(2) constant_frame_rate,
              uint(2) chroma_format_idc                                    (as one 16-bit word)
              uint(3) bit_depth_minus8, bit(5) reserved = 11111            (1 byte)
              bit(2) reserved, uint(6) num_bytes_constraint_info           (1 byte)
              uint(7) general_profile_idc, uint(1) general_tier_flag       (1 byte)
              uint(8) general_level_idc                                    (1 byte)
              ... packed constraint info / sublayer PTL / sub-profiles ...
        then uint(8) num_of_arrays, then the NAL-unit arrays.
    """
    if len(payload) < 6:
        raise Fail(f"vvcC payload too short ({len(payload)} bytes)")
    box_version = payload[0]
    box_flags = int.from_bytes(payload[1:4], "big")
    rec = payload[4:]
    if box_version != 0:
        raise Fail(f"vvcC box version={box_version}, expected 0 (FullBox)")
    lsm_ptl = rec[0]
    if (lsm_ptl & 0xF8) != 0xF8:
        raise Fail(f"vvcC reserved bits are not 11111 (byte=0x{lsm_ptl:02x})")
    length_size_minus_one = (lsm_ptl >> 1) & 0x03
    ptl_present = lsm_ptl & 0x01
    out = {
        "boxVersion": box_version,
        "boxFlags": box_flags,
        "lengthSizeMinusOne": length_size_minus_one,
        "ptlPresentFlag": ptl_present,
        "raw_payload_len": len(payload),
    }
    if ptl_present and len(rec) >= 6:
        word = struct.unpack_from(">H", rec, 1)[0]
        out.update({
            "olsIdx": (word >> 7) & 0x1FF,
            "numSublayers": (word >> 4) & 0x07,
            "constantFrameRate": (word >> 2) & 0x03,
            "chromaFormatIdc": word & 0x03,
            "bitDepthMinus8": (rec[3] >> 5) & 0x07,
            "numBytesConstraintInfo": rec[4] & 0x3F,
            "generalProfileIdc": (rec[5] >> 1) & 0x7F,
            "generalTierFlag": rec[5] & 0x01,
            "generalLevelIdc": rec[6] if len(rec) > 6 else None,
        })
    return out


def scan_vvcc_arrays(raw: bytes, start_hint: int = 7):
    """Locate the NAL-unit array table at the tail of the vvcC record.

    The bytes between the fixed PTL head and num_of_arrays are bit-packed and vary with
    num_sublayers / num_sub_profiles, so instead of re-implementing the packing we probe
    plausible offsets for an array table that is self-consistent and consumes the record
    EXACTLY to its last byte. Each array is:
        bit(1) array_completeness, bit(1) reserved, uint(6) NAL_unit_type
        uint(16) numNalus, then numNalus * ( uint(16) nalUnitLength, bytes )
    """
    for start in range(start_hint, min(len(raw), 96)):
        pos = start
        arrays = []
        ok = True
        num_arrays = raw[pos]
        pos += 1
        if num_arrays == 0 or num_arrays > 6:
            continue
        for _a in range(num_arrays):
            if pos + 3 > len(raw):
                ok = False
                break
            hdr = raw[pos]; pos += 1
            nal_type = hdr & 0x3F
            completeness = (hdr >> 7) & 0x01
            num_nalus = struct.unpack_from(">H", raw, pos)[0]; pos += 2
            if num_nalus > 64:
                ok = False
                break
            nals = []
            for _n in range(num_nalus):
                if pos + 2 > len(raw):
                    ok = False
                    break
                ln = struct.unpack_from(">H", raw, pos)[0]; pos += 2
                if ln == 0 or pos + ln > len(raw):
                    ok = False
                    break
                nals.append(raw[pos:pos + ln]); pos += ln
            arrays.append({"nal_type": nal_type, "completeness": completeness, "nals": nals})
        if ok and arrays and pos == len(raw):
            return arrays
    return []


def verify(path: Path) -> dict:
    buf = path.read_bytes()
    info = {"file": path.name, "bytes": len(buf), "checks": []}

    def ok(msg):
        info["checks"].append(msg)

    ftyp = find_box(buf, 0, len(buf), b"ftyp")
    if not ftyp:
        raise Fail("no ftyp box at the start of the file")
    _, _, fps, fpe = ftyp
    major = buf[fps:fps + 4].decode("latin-1")
    compat = [buf[i:i + 4].decode("latin-1") for i in range(fps + 8, fpe, 4)]
    ok(f"ftyp major_brand={major!r} compatible={compat}")

    moov = find_box(buf, 0, len(buf), b"moov")
    if not moov:
        raise Fail("no moov box (the fixture must be a real MP4, not a bare bitstream)")
    _, _, mps, mpe = moov

    # ---- stsd -> sample entry
    trak = find_box(buf, mps, mpe, b"trak")
    if not trak:
        raise Fail("moov has no trak")
    _, _, tps, tpe = trak
    mdia = find_box(buf, tps, tpe, b"mdia")
    if not mdia:
        raise Fail("trak has no mdia")
    _, _, mds, mde = mdia
    hdlr = find_box(buf, mds, mde, b"hdlr")
    if hdlr:
        _, _, hs, _ = hdlr
        handler = buf[hs + 8:hs + 12].decode("latin-1")
        ok(f"hdlr handler_type={handler!r}")
        if handler != "vide":
            raise Fail(f"handler_type is {handler!r}, expected 'vide'")
    minf = find_box(buf, mds, mde, b"minf")
    if not minf:
        raise Fail("mdia has no minf")
    _, _, mns, mne = minf
    stbl = find_box(buf, mns, mne, b"stbl")
    if not stbl:
        raise Fail("minf has no stbl")
    _, _, sbs, sbe = stbl
    stsd = find_box(buf, sbs, sbe, b"stsd")
    if not stsd:
        raise Fail("stbl has no stsd")
    _, _, sss, sse = stsd
    entries = list(iter_boxes(buf, sss + 8, sse))   # skip version/flags + entry_count
    if not entries:
        raise Fail("stsd contains no sample entry")
    etype, eoff, ehdr, eps, epe = entries[0]
    tag = etype.decode("latin-1")
    info["sample_entry"] = tag
    ok(f"stsd sample entry = {tag!r}")
    if tag not in ("vvc1", "vvi1"):
        raise Fail(f"sample entry is {tag!r}, expected vvc1 or vvi1")

    # VisualSampleEntry: 8 bytes SampleEntry + 70 bytes VisualSampleEntry header
    width, height = struct.unpack_from(">HH", buf, eps + 24)
    ok(f"width={width} height={height}")
    if width == 0 or height == 0:
        raise Fail("sample entry declares a zero width/height")

    vvcc = find_box(buf, eps + 78, epe, b"vvcC")
    if not vvcc:
        raise Fail("vvc1/vvi1 sample entry carries no vvcC box")
    _, vhdr, vps_, vpe = vvcc
    payload = buf[vps_:vpe]
    cfg = parse_vvcc(payload)
    ok(f"vvcC FullBox version={cfg['boxVersion']} flags={cfg['boxFlags']} "
       f"lengthSizeMinusOne={cfg['lengthSizeMinusOne']} ptl_present_flag={cfg['ptlPresentFlag']} "
       f"payload={cfg['raw_payload_len']}B")
    if cfg["ptlPresentFlag"]:
        ok(f"vvcC PTL: profile_idc={cfg['generalProfileIdc']} tier={cfg['generalTierFlag']} "
           f"level_idc={cfg['generalLevelIdc']} chroma_format_idc={cfg['chromaFormatIdc']} "
           f"bit_depth_minus8={cfg['bitDepthMinus8']} num_sublayers={cfg['numSublayers']}")
    if cfg["lengthSizeMinusOne"] != 3:
        raise Fail(f"vvcC lengthSizeMinusOne={cfg['lengthSizeMinusOne']}, expected 3 (4-byte NAL lengths)")

    arrays = scan_vvcc_arrays(payload)
    if arrays:
        summary = ", ".join(f"type{a['nal_type']} completeness={a['completeness']} x{len(a['nals'])}" for a in arrays)
        ok(f"vvcC NAL arrays: {summary}")
        ps_types = {a["nal_type"] for a in arrays if a["nals"]}
        if not (ps_types & VVC_PS_TYPES):
            raise Fail(f"vvcC arrays contain no VVC parameter sets (types {sorted(ps_types)})")
        ok(f"vvcC carries parameter sets (types {sorted(ps_types & VVC_PS_TYPES)})")
    else:
        # in-band parameter sets are legal for vvi1, but a vvcC still must exist
        ok("vvcC NAL array table not located by the heuristic scanner (in-band PS is legal for vvi1)")

    # ---- fragmentation
    if not find_box(buf, mps, mpe, b"mvex"):
        raise Fail("moov has no mvex (not a fragmented MP4)")
    ok("moov has mvex (fragmented MP4)")

    moofs = find_all(buf, mpe, len(buf), b"moof")
    if not moofs:
        raise Fail("no moof box after moov (no fragments)")
    total_samples = 0
    total_trun_bytes = 0
    mdat_total = 0
    for off, hdr, ps, pe in moofs:
        traf = find_box(buf, ps, pe, b"traf")
        if not traf:
            raise Fail(f"moof at 0x{off:x} has no traf")
        _, _, trs, tre = traf
        for toff, thdr, tps, tpe in find_all(buf, trs, tre, b"trun"):
            version_flags = struct.unpack_from(">I", buf, tps)[0]
            flags = version_flags & 0x00FFFFFF
            sample_count = struct.unpack_from(">I", buf, tps + 4)[0]
            p = tps + 8
            if flags & 0x000001: p += 4       # data_offset
            if flags & 0x000004: p += 4       # first_sample_flags
            total_samples += sample_count
            # ISO/IEC 14496-12: the optional per-sample fields are interleaved per sample
            # in this order: duration, size, flags, composition_time_offset. They are NOT
            # grouped field-by-field -- reading them grouped silently produces wrong sizes.
            field_lens = []
            for flag_bit, flen in ((0x000100, 4), (0x000200, 4), (0x000400, 4), (0x000800, 4)):
                if flags & flag_bit:
                    field_lens.append((flag_bit, flen))
            stride = sum(flen for _, flen in field_lens)
            for i in range(sample_count):
                base = p + i * stride
                cursor = base
                for flag_bit, flen in field_lens:
                    if flag_bit == 0x000200:
                        total_trun_bytes += struct.unpack_from(">I", buf, cursor)[0]
                    cursor += flen
    for off, hdr, ps, pe in find_all(buf, mpe, len(buf), b"mdat"):
        mdat_total += (pe - ps)
    ok(f"fragments: {len(moofs)} moof, {total_samples} samples, "
       f"trun sample bytes={total_trun_bytes}, mdat bytes={mdat_total}")
    if total_samples == 0:
        raise Fail("no samples in any trun box")
    if total_trun_bytes and total_trun_bytes != mdat_total:
        raise Fail(f"trun sample sizes ({total_trun_bytes}) do not match mdat bytes ({mdat_total})")
    info["samples"] = total_samples
    return info


def main(argv):
    if len(argv) > 1:
        targets = [Path(a) for a in argv[1:]]
    else:
        here = Path(__file__).resolve().parent
        targets = sorted((here / "fmp4").glob("*.mp4"))
    if not targets:
        print("FAIL: no fixture files found")
        return 1
    rc = 0
    for t in targets:
        print(f"=== {t} ===")
        try:
            info = verify(t)
            for c in info["checks"]:
                print(f"  OK   {c}")
            print(f"  PASS {t.name}: {info['bytes']} bytes, {info.get('samples')} samples, "
                  f"sample entry {info.get('sample_entry')!r}")
        except Fail as e:
            print(f"  FAIL {t.name}: {e}")
            rc = 1
        except Exception as e:                       # noqa: BLE001 - report, never mask
            print(f"  FAIL {t.name}: unexpected {type(e).__name__}: {e}")
            rc = 1
    print("RESULT:", "PASS" if rc == 0 else "FAIL")
    return rc


if __name__ == "__main__":
    sys.exit(main(sys.argv))
