"""Check the private, uncompressed F1 Perfetto stream. Only return aggregate counts.

This reader covers the wire types of the Android 14 recording made by capture-f1.
It expects ftrace in BOOTTIME and the app and layer history in MONOTONIC.
Independent app timestamps establish whether the mapping is valid for this trace.
"""
import hashlib


def varint(data, pos):
    value = 0
    for shift in range(0, 70, 7):
        if pos >= len(data):
            break
        byte = data[pos]
        pos += 1
        value |= (byte & 127) << shift
        if byte < 128:
            return value, pos
    raise ValueError("invalid varint")


def fields(data):
    pos = 0
    while pos < len(data):
        tag, pos = varint(data, pos)
        wire = tag & 7
        if not tag >> 3:
            raise ValueError("invalid field")
        if wire == 0:
            value, pos = varint(data, pos)
        else:
            if wire == 2:
                size, pos = varint(data, pos)
            elif wire in (1, 5):
                size = 8 if wire == 1 else 4
            else:
                raise ValueError("unsupported trace encoding")
            if pos + size > len(data):
                raise ValueError("truncated trace")
            value = data[pos:pos+size]
            pos += size
        yield tag >> 3, value


def verify_clock(data, report):
    if hashlib.sha256(data).hexdigest() != report["trace"]["sha256"]:
        raise ValueError("unexpected trace")
    offsets, events = [], []
    marker = b"Cristal.E1.VideoMetadata"
    for outer, packet in fields(data):
        if outer != 1:
            continue
        for tag, block in fields(packet):
            if tag == 6:  # TracePacket.clock_snapshot
                stamps = [dict(fields(c)) for k, c in fields(block) if k == 1]
                clocks = {c[1]: c[2] for c in stamps if 1 in c and 2 in c}
                if 6 in clocks and 3 in clocks:
                    offsets.append(clocks[6] - clocks[3])
            elif tag == 1 and marker in block:  # FtraceEventBundle
                for k, event in fields(block):
                    if k == 2 and marker in event:
                        e = dict(fields(event))
                        if marker in e.get(3, b""):  # print event
                            events.append(e[1])
    if not offsets or max(offsets) - min(offsets) > 1_000_000 or not events:
        raise ValueError("missing trace markers or inconsistent clocks")
    offset = min(offsets)
    stamps = sorted(t - offset for t in events)
    errors = [min(abs(t - s["metadataNs"]) for t in stamps) for s in report["samples"]]
    if not errors or max(errors) > 1_000_000:
        raise ValueError("unconfirmed metadata clock")
    counts = []
    for w in report["windows"]:
        start, end = w["startNs"], w["endNs"]
        hits = [t for t in stamps if start <= t < end]
        if not hits or start < stamps[0] or end > stamps[-1]:
            raise ValueError("trace does not cover every window")
        counts.append(dict(markers=len(hits), maxGapNs=max(b-a for a, b in
                          zip([start]+hits, hits+[end]))))
    return dict(windows=counts, spanNs=stamps[-1]-stamps[0],
                offsetVariationNs=max(offsets)-offset, maxAlignmentErrorNs=max(errors))
