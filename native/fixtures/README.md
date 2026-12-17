# VVC fixtures (hash-pinned)

One short VVC bitstream and two fragmented-MP4 wrappers of it, so a later on-device run can
prove the VVC decode path end to end. **No device has decoded these yet** — device evidence
for this project is BLOCKED (Mi TV Stick 4K has ADB 5555 closed, the Fire TV Stick 4K is not on
the LAN). Everything below is host-side, machine-checkable evidence only.

| What | File | Bytes | SHA-256 |
|---|---|---|---|
| source archive | `bitstreams/8b400_A_Bytedance_2.zip` | 44,770 | `ECF113475B8281559DB461F276A8F599C053C3EE908E2DA0F468CF59FCF571B6` |
| VVC bitstream (Annex B) | `bitstreams/8b400_A_Bytedance_2.bit` | 42,256 | `268C753C0EC123C6F11B19B5C56FDB5FC3F545CC60CCA60F6EAEB0B179C53E78` |
| fMP4, `vvc1` sample entry | `fmp4/vvc-8b400-vvc1.mp4` | 43,757 | `B9C0E0C510244CAD6866B3C324C8BDB909CC0619C8E4C94BAE5B6F134AF59A38` |
| fMP4, `vvi1` sample entry | `fmp4/vvc-8b400-vvi1.mp4` | 43,757 | `26CCF77C7C406AC7A11B8D993F51DF4F76AF9587D3E7DA2B16AA52A7065D7C1C` |

Machine-readable copy: `FIXTURE_MANIFEST.json` (written by `make_vvc_fixture.ps1`).

## Where the bitstream comes from

JVET/VVC conformance bitstream exchange (FDIS set), which is also where vvdec's own
`cmake/modules/define_bitstream_files.cmake` points its `VVC_ENABLE_BITSTREAM_DOWNLOAD`:

```
https://www.itu.int/wftp3/av-arch/jvet-site/bitstream_exchange/VVC/FDIS/8b400_A_Bytedance_2.zip
```

The `.zip` ships its own `.md5` file, and the extracted `.bit` **matches that upstream MD5**
(`59574C6B710BF9FD6A4C51A2636E8EB2`) — a checksum we did not invent — and a pinned SHA-256.
Per the `.txt` in the archive the content is: *8-bit 4:0:0, Main10 profile / Main tier /
Level 3.1, 832x480, 50 fps, 49 frames, encoded with VTM-10.0*, intra period 48. That is why
the fMP4 has exactly **2 fragments / 49 samples**: the muxer starts a new fragment at each
keyframe.

## How the fMP4s are generated

```
powershell -ExecutionPolicy Bypass -File app/port/native/fixtures/make_vvc_fixture.ps1
```

The script (a) re-verifies the zip SHA-256 and the bitstream MD5+SHA-256, (b) muxes with the
host FFmpeg's own mov muxer, (c) runs the independent verifier, (d) writes the manifest.

```
ffmpeg -fflags +genpts -r 50 -i 8b400_A_Bytedance_2.bit \
       -c copy -tag:v vvc1|vvi1 \
       -movflags +frag_keyframe+empty_moov+default_base_moof -f mp4 <out>.mp4
```

Generator recorded in the manifest: **ffmpeg 8.0.1-full_build-www.gyan.dev** (host tool used
only to mux; nothing from it is shipped or linked). FFmpeg 7.1.6 also contains the same
`vvcC` writer (`libavformat/vvc.c` + `movenc.c`), which is what the verifier's field layout
was checked against.

## How the fixtures are verified (independent of the muxer)

```
python app/port/native/fixtures/verify_vvc_fixture.py     # exit 0 = PASS
```

It walks the ISO-BMFF box tree itself and asserts, per file:

- `ftyp` present (`iso5`, compatible `iso5/iso6/mp41`), `moov` → `trak` → `mdia`(`vide`) →
  `minf` → `stbl` → `stsd`;
- sample entry is **`vvc1`** or **`vvi1`**, width 832 × height 480;
- a **`vvcC`** box exists and its head parses: FullBox version 0, `lengthSizeMinusOne=3`,
  `ptl_present_flag=1`, PTL `profile_idc=1` (Main 10), `tier=0`, `level_idc=51`,
  `chroma_format_idc=0` (4:0:0), `bit_depth_minus8=0`, `num_sublayers=5`;
- the `vvcC` NAL-unit arrays carry VVC parameter sets — `type 15` (SPS) and `type 16` (PPS),
  `array_completeness=1` for `vvc1` and `0` for `vvi1` (the actual spec difference between the
  two sample entries: out-of-band vs in-band parameter sets);
- fragmented layout: `mvex` present, 2 × (`moof` + `mdat`), **49 samples**, and the sum of the
  `trun` sample sizes **equals the `mdat` payload bytes exactly** (42,310 = 42,310);
- `hdlr` is `vide`.

Two gotchas worth keeping: `vvcC` is a **FullBox** (1 byte version + 3 bytes flags before the
record) unlike `avcC`/`hvcC`, and the optional `trun` per-sample fields are **interleaved per
sample** (duration, size, flags, composition offset) — reading them grouped by field yields
wrong sizes but an identical box length, so only the size-vs-`mdat` equality check catches it.

## Not verified here (stated, not hidden)

- **No decode was executed.** Neither fixture has been decoded by anything: host FFmpeg 8.0.1
  demuxes them (`ffprobe` reports `codec_name=vvc`, `codec_tag_string=vvc1|vvi1`, 832x480,
  50/1 fps), but decoding is the on-device task's job (BLOCKED).
- The `vvcC` field layout is checked against FFmpeg's writer, not against a certified
  ISO/IEC 14496-15 test suite.
- These files are **not** part of the APK. `:app` has no reference to them yet.

## Re-verifying on another machine

```
powershell -ExecutionPolicy Bypass -File app/port/native/fixtures/make_vvc_fixture.ps1
```

is idempotent: it keeps existing outputs unless `-Force` is passed, and re-verifies the pinned
hashes every run. A hash mismatch anywhere stops it before it writes anything.
