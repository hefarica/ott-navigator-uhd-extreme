#!/usr/bin/env python3
"""Build immutable local REA fixtures from existing synthetic assets, without decoding."""
from __future__ import annotations

import argparse
import copy
import datetime as dt
import functools
import hashlib
import http.server
import json
import mimetypes
import re
import socket
import sys
import threading
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from fractions import Fraction
from pathlib import Path

NS = "urn:mpeg:dash:schema:mpd:2011"
Q = lambda name: "{" + NS + "}" + name
OFFICIAL_FORMAT = "https://faq.ott-nav.com/formats/m3u"
ET.register_namespace("", NS)
ET.register_namespace("xsi", "http://www.w3.org/2001/XMLSchema-instance")


def hash_file(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for chunk in iter(lambda: stream.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def file_record(path):
    return {"bytes": path.stat().st_size, "sha256": hash_file(path)}


def write_new(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    payload = data.encode("utf-8") if isinstance(data, str) else data
    with path.open("xb") as stream:
        stream.write(payload)


def local_path(root, reference):
    parsed = urllib.parse.urlsplit(reference)
    if parsed.scheme or parsed.netloc or parsed.query or parsed.fragment or reference.startswith(("/", "\\")) or "\\" in reference:
        raise ValueError("Expected a plain relative local asset reference: " + reference)
    path = (root / urllib.parse.unquote(parsed.path)).resolve()
    if not path.is_relative_to(root.resolve()):
        raise ValueError("Reference escapes its asset directory: " + reference)
    return path


def hls_details(path):
    lines = path.read_text(encoding="utf-8-sig").splitlines()
    if not lines or lines[0] != "#EXTM3U" or "#EXT-X-ENDLIST" not in lines:
        raise ValueError("This generator requires the finite original HLS fixture")
    durations = [Fraction(line.split(":", 1)[1].split(",", 1)[0]) for line in lines if line.startswith("#EXTINF:")]
    references = [line.strip() for line in lines if line.strip() and not line.startswith("#")]
    references += [match.group(1) for line in lines for match in re.finditer(r'URI="([^"]+)"', line)]
    if not durations or len(durations) != sum(bool(line.strip()) and not line.startswith("#") for line in lines):
        raise ValueError("HLS duration/segment count mismatch")
    for reference in references:
        if not local_path(path.parent, reference).is_file():
            raise ValueError("Missing HLS asset: " + reference)
    return {"seconds": float(sum(durations)), "segments": len(durations), "endlist": True, "references": sorted(set(references))}


def period_assets(period, folder):
    records = []
    for adaptation in period.findall(Q("AdaptationSet")):
        for representation in adaptation.findall(Q("Representation")):
            template = representation.find(Q("SegmentTemplate"))
            if template is None:
                raise ValueError("Expected Representation/SegmentTemplate in the original fixture")
            scale = int(template.attrib["timescale"])
            timeline = template.find(Q("SegmentTimeline"))
            if timeline is None or scale <= 0:
                raise ValueError("Missing/invalid DASH SegmentTimeline")
            elapsed = 0
            count = 0
            for segment in timeline:
                start = int(segment.get("t", str(elapsed)))
                duration = int(segment.attrib["d"])
                repeats = int(segment.get("r", "0"))
                if start != elapsed or duration <= 0 or repeats < 0:
                    raise ValueError("Expected bounded, contiguous fixture timeline starting at zero")
                elapsed += duration * (repeats + 1)
                count += repeats + 1
            if Fraction(elapsed, scale) != 16:
                raise ValueError("Source representation is not exactly 16 seconds")
            rep_id = representation.attrib["id"]
            initialization = template.attrib["initialization"].replace("$RepresentationID$", rep_id)
            references = [initialization]
            start_number = int(template.get("startNumber", "1"))
            for number in range(start_number, start_number + count):
                references.append(template.attrib["media"].replace("$RepresentationID$", rep_id).replace("$Number$", str(number)))
            if any("$" in reference for reference in references):
                raise ValueError("Unsupported DASH template variable")
            for reference in references:
                if not local_path(folder, reference).is_file():
                    raise ValueError("Missing DASH asset: " + reference)
            records.append({"representation_id": rep_id, "seconds": 16, "segments": count, "references": references})
    if len(records) != 2:
        raise ValueError("Expected the original two audio/video representations")
    return records


def dash_two_periods(source_mpd):
    tree = ET.parse(source_mpd)
    root = tree.getroot()
    periods = root.findall(Q("Period"))
    if len(periods) != 1 or root.get("type") != "static":
        raise ValueError("Expected one source Period and a static MPD")
    representations = period_assets(periods[0], source_mpd.parent)
    root.remove(periods[0])
    root.set("mediaPresentationDuration", "PT32S")
    for index in range(2):
        period = copy.deepcopy(periods[0])
        period.attrib.update({"id": str(index), "start": "PT0S" if index == 0 else "PT16S", "duration": "PT16S"})
        for old in period.findall(Q("BaseURL")):
            period.remove(old)
        base = ET.Element(Q("BaseURL"))
        base.text = "media/"
        period.insert(0, base)
        root.append(period)
    ET.indent(root, space="  ")
    return ET.tostring(root, encoding="utf-8", xml_declaration=True) + b"\n", representations


def parse_entries(path):
    lines = path.read_text(encoding="utf-8").splitlines()
    if not lines or not lines[0].startswith("#EXTM3U"):
        raise ValueError("Missing M3U header")
    entries, current = [], None
    for line in lines[1:]:
        if line.startswith("#EXTINF:"):
            if current is not None:
                raise ValueError("M3U item lacks a URL")
            current = {"attributes": dict(re.findall(r'([A-Za-z0-9_-]+)="([^"]*)"', line)), "name": line.split(",", 1)[1], "options": []}
        elif line.startswith("#EXTVLCOPT:"):
            if current is None:
                raise ValueError("VLC option outside M3U item")
            current["options"].append(line.split(":", 1)[1])
        elif line and not line.startswith("#"):
            if current is None:
                raise ValueError("URL without M3U item")
            current["url"] = line
            entries.append(current)
            current = None
    if current is not None:
        raise ValueError("Unfinished M3U item")
    return dict(re.findall(r'([A-Za-z0-9_-]+)="([^"]*)"', lines[0])), entries


def validate_bundle(output, base_url, event_times):
    checked = set()
    def declared_local(url):
        if not url.startswith(base_url):
            raise ValueError("Nonlocal or wrong-prefix playlist reference: " + url)
        path = local_path(output, url[len(base_url):])
        if not path.is_file():
            raise ValueError("Missing local reference: " + str(path))
        checked.add(path.relative_to(output).as_posix())
        return path
    header, channels = parse_entries(output / "rea0-v2.m3u")
    checked.add("rea0-v2.m3u")
    if len(channels) != 4 or len({row["attributes"]["tvg-id"] for row in channels}) != 4:
        raise ValueError("Main playlist must contain exactly four distinct channels")
    if header.get("max-conn") != "1":
        raise ValueError("Missing max-conn=1 declaration")
    if any("radio" in row["attributes"] or row["options"] for row in channels):
        raise ValueError("Legacy radio boolean or VOD subtitle option in live channel list")
    if sum(row["attributes"].get("type") == "radio" for row in channels) != 1:
        raise ValueError("Expected exactly one type=radio")
    event = [row for row in channels if "event-start" in row["attributes"]]
    if len(event) != 1 or any("event-expires" in row["attributes"] for row in channels):
        raise ValueError("Expected event-start/event-end/expires, never event-expires")
    for name, value in event_times.items():
        if event[0]["attributes"].get(name) != value:
            raise ValueError("Event UTC metadata mismatch")
    dates = [dt.datetime.strptime(event[0]["attributes"][name], "%Y-%m-%dT%H:%M:%SZ") for name in ("event-start", "event-end", "expires")]
    if not dates[0] < dates[1] < dates[2]:
        raise ValueError("Event timestamps are not ordered")
    epg = ET.parse(declared_local(header["url-tvg"])).getroot()
    ids = {row["attributes"]["tvg-id"] for row in channels}
    if {channel.attrib["id"] for channel in epg.findall("channel")} != ids:
        raise ValueError("EPG channels do not match the four live entries")
    for program in epg.findall("programme"):
        if program.attrib["channel"] not in ids or not program.attrib["start"] < program.attrib["stop"]:
            raise ValueError("Invalid XMLTV programme")
    _vod_header, vod = parse_entries(declared_local(header["vod_library"]))
    if len(vod) != 1 or vod[0]["attributes"].get("type") != "movie":
        raise ValueError("Separate VOD library must contain exactly one type=movie")
    subtitles = [option.split("=", 1)[1] for option in vod[0]["options"] if option.startswith("sub-file=")]
    if len(subtitles) != 1:
        raise ValueError("VOD must declare exactly one sub-file")
    srt = declared_local(subtitles[0]).read_text(encoding="utf-8")
    if srt.count(" --> ") != 4:
        raise ValueError("Expected four original subtitle cues")
    if vod[0]["url"] != channels[0]["url"]:
        raise ValueError("VOD must reuse the exact HLS URL of the first channel")
    for row in channels + vod:
        path = declared_local(row["url"])
        if path.suffix == ".m3u8":
            info = hls_details(path)
            for reference in info["references"]:
                checked.add(local_path(path.parent, reference).relative_to(output).as_posix())
    mpd = ET.parse(output / "dash/manifest.mpd").getroot()
    periods = mpd.findall(Q("Period"))
    if mpd.get("mediaPresentationDuration") != "PT32S" or len(periods) != 2:
        raise ValueError("Expected a 32-second MPD with two Periods")
    for index, period in enumerate(periods):
        if period.get("start") != ("PT0S" if index == 0 else "PT16S") or period.get("duration") != "PT16S":
            raise ValueError("DASH Period boundary mismatch")
        base = period.find(Q("BaseURL"))
        if base is None or base.text != "media/":
            raise ValueError("Unexpected DASH BaseURL")
        for representation in period_assets(period, output / "dash/media"):
            for reference in representation["references"]:
                checked.add(local_path(output / "dash/media", reference).relative_to(output).as_posix())
    return {"channels": 4, "vod_items": 1, "epg_channels": len(ids), "epg_programmes": len(epg.findall("programme")),
            "subtitle_cues": 4, "dash_periods": [{"start_seconds": 0, "duration_seconds": 16}, {"start_seconds": 16, "duration_seconds": 16}],
            "dash_declared_seconds": 32, "local_references": sorted(checked), "references_all_local_and_present": True}


def loopback_check(output, relatives):
    class Handler(http.server.SimpleHTTPRequestHandler):
        extensions_map = {**http.server.SimpleHTTPRequestHandler.extensions_map, ".mpd": "application/dash+xml", ".m3u": "application/vnd.apple.mpegurl", ".m3u8": "application/vnd.apple.mpegurl", ".srt": "application/x-subrip"}
        def log_message(self, *_args):
            pass
    server = http.server.HTTPServer(("127.0.0.1", 0), functools.partial(Handler, directory=str(output)))
    thread = threading.Thread(target=server.serve_forever, kwargs={"poll_interval": .02}, daemon=True)
    thread.start()
    timer = threading.Timer(15, server.shutdown)
    timer.daemon = True
    timer.start()
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    checks = []
    started = time.monotonic()
    try:
        for relative in relatives:
            if time.monotonic() - started > 12:
                raise TimeoutError("Bounded loopback validation exceeded 12 seconds")
            url = "http://127.0.0.1:" + str(server.server_port) + "/" + urllib.parse.quote(relative, safe="/")
            with opener.open(url, timeout=2) as response:
                digest = hashlib.sha256()
                total = 0
                for chunk in iter(lambda: response.read(65536), b""):
                    digest.update(chunk)
                    total += len(chunk)
                if response.status != 200 or digest.hexdigest() != hash_file(output / relative):
                    raise ValueError("Loopback status/hash mismatch: " + relative)
                checks.append({"path": relative, "status": response.status, "bytes": total, "sha256": digest.hexdigest(), "content_type": response.headers.get("Content-Type")})
    finally:
        timer.cancel()
        server.shutdown()
        server.server_close()
        thread.join(timeout=2)
    if thread.is_alive():
        raise RuntimeError("Loopback server thread did not stop")
    port = server.server_port
    with socket.socket() as probe:
        probe.settimeout(.2)
        closed = probe.connect_ex(("127.0.0.1", port)) != 0
    if not closed:
        raise RuntimeError("Loopback port still accepts a connection")
    return {"bind": "127.0.0.1", "port": port, "ephemeral_port_requested": 0, "max_seconds": 15,
            "checks": checks, "closed_after_check": True, "persistent_service_started": False}


def build(source, output, base_url, reference_time, check_http):
    source, output = source.resolve(), output.resolve()
    if output.parent != source or output.exists():
        raise ValueError("Output must be a NEW direct child directory of the original fixture directory")
    parsed = urllib.parse.urlsplit(base_url)
    if parsed.scheme != "http" or parsed.hostname not in {"10.0.2.2", "127.0.0.1", "localhost"} or parsed.username or parsed.password or parsed.query or parsed.fragment or not base_url.endswith("/"):
        raise ValueError("Declare a credential-free local HTTP base URL ending with /")
    if parsed.path != "/" + output.name + "/":
        raise ValueError("Base URL path must equal the new bundle directory name")
    anchor = dt.datetime.strptime(reference_time, "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=dt.timezone.utc)
    iso = lambda value: value.strftime("%Y-%m-%dT%H:%M:%SZ")
    xmltv = lambda value: value.strftime("%Y%m%d%H%M%S +0000")
    original_paths = sorted(p for p in source.rglob("*") if p.is_file())
    before = {p.relative_to(source).as_posix(): file_record(p) for p in original_paths}
    original_receipt = json.loads((source / "receipt.json").read_text(encoding="utf-8"))
    for row in original_receipt["files"]:
        path = local_path(source, row["file"])
        if not path.is_file() or file_record(path) != {"bytes": row["bytes"], "sha256": row["sha256"]}:
            raise ValueError("Original receipt mismatch: " + row["file"])
    hls = hls_details(source / "hls_fmp4/index.m3u8")
    short = hls_details(source / "ll_short/index.m3u8")
    dash, representations = dash_two_periods(source / "dash/manifest.mpd")
    event_times = {"event-start": iso(anchor - dt.timedelta(minutes=30)), "event-end": iso(anchor + dt.timedelta(minutes=90)), "expires": iso(anchor + dt.timedelta(days=1))}
    output.mkdir()
    receipt = {"schema_version": 2, "status": "GENERATING", "source": str(source), "output": str(output), "reference_time_utc": reference_time,
               "base_url_declared_for_future_import": base_url, "official_format_reference": OFFICIAL_FORMAT,
               "generator_sha256": hash_file(Path(__file__)), "original_receipt_sha256": hash_file(source / "receipt.json"),
               "original_files_before": before, "original_receipt_entries_verified": len(original_receipt["files"]), "copied_media": [],
               "runtime_compatibility": "UNKNOWN", "original_app_decode": "NOT_EXECUTED", "device_operations": "NONE", "provider_connections": 0,
               "event_expiry_behavior": "NOT_EXECUTED", "hls": hls, "short_hls": short, "event_times_utc": event_times}
    def copy_asset(relative, destination):
        src = local_path(source, relative)
        dst = output / destination
        dst.parent.mkdir(parents=True, exist_ok=True)
        with src.open("rb") as reader, dst.open("xb") as writer:
            for chunk in iter(lambda: reader.read(65536), b""):
                writer.write(chunk)
        if file_record(dst) != before[relative]:
            raise ValueError("Copied asset differs: " + relative)
        receipt["copied_media"].append({"source": relative, "output": destination, **file_record(dst)})
    try:
        for folder, info in (("hls_fmp4", hls), ("ll_short", short)):
            copy_asset(folder + "/index.m3u8", folder + "/index.m3u8")
            for name in info["references"]:
                copy_asset(folder + "/" + name, folder + "/" + name)
        for name in sorted({name for rep in representations for name in rep["references"]}):
            copy_asset("dash/" + name, "dash/media/" + name)
        copy_asset("radio.mp3", "radio.mp3")
        write_new(output / "dash/manifest.mpd", dash)
        ids = ["rea-v2-hls", "rea-v2-dash", "rea-v2-event", "rea-v2-radio"]
        names = ["REA v2 HLS sintético (12 s)", "REA v2 DASH dos períodos (32 s)", "REA v2 Evento con HLS corto", "REA v2 Radio sintética"]
        lines = [f'#EXTM3U url-tvg="{base_url}epg.xml" vod_library="{base_url}vod.m3u" max-conn="1"',
                 f'#EXTINF:-1 tvg-id="{ids[0]}" group-title="REA local v2",{names[0]}', base_url + "hls_fmp4/index.m3u8",
                 f'#EXTINF:-1 tvg-id="{ids[1]}" group-title="REA local v2",{names[1]}', base_url + "dash/manifest.mpd",
                 f'#EXTINF:-1 tvg-id="{ids[2]}" group-title="REA eventos" event-start="{event_times["event-start"]}" event-end="{event_times["event-end"]}" expires="{event_times["expires"]}",{names[2]}', base_url + "ll_short/index.m3u8",
                 f'#EXTINF:-1 tvg-id="{ids[3]}" group-title="REA radio" type="radio",{names[3]}', base_url + "radio.mp3"]
        write_new(output / "rea0-v2.m3u", "\n".join(lines) + "\n")
        write_new(output / "vod.m3u", '#EXTM3U\n#EXTINF:-1 type="movie" group-title="REA VOD",REA subtítulo externo de prueba\n#EXTVLCOPT:sub-file=' + base_url + 'subs.srt\n' + base_url + 'hls_fmp4/index.m3u8\n')
        subtitles = ["REA v2 — subtítulo externo propio (1/4)", "HLS fMP4 sintético — referencia local", "Texto español: áéíóú ñ — prueba de acentos", "Fin del fixture; efecto en OTT UNKNOWN"]
        write_new(output / "subs.srt", "\n\n".join(f'{index+1}\n00:00:{index*3:02d},000 --> 00:00:{index*3+2:02d},500\n{text}' for index, text in enumerate(subtitles)) + "\n")
        guide = ET.Element("tv", {"generator-info-name": "REA v2 deterministic local fixture"})
        for channel_id, name in zip(ids, names):
            ET.SubElement(ET.SubElement(guide, "channel", id=channel_id), "display-name", lang="es").text = name
            periods = [(anchor - dt.timedelta(minutes=30), anchor + dt.timedelta(minutes=90))] if channel_id == ids[2] else [(anchor - dt.timedelta(hours=1) + dt.timedelta(minutes=30*index), anchor - dt.timedelta(hours=1) + dt.timedelta(minutes=30*(index+1))) for index in range(4)]
            for index, (start, stop) in enumerate(periods):
                programme = ET.SubElement(guide, "programme", {"channel": channel_id, "start": xmltv(start), "stop": xmltv(stop)})
                ET.SubElement(programme, "title", lang="es").text = "REA v2 — programación sintética " + str(index + 1)
                ET.SubElement(programme, "desc", lang="es").text = "Metadatos de laboratorio; el clip es finito y no cubre toda la ventana EPG. Sin proveedor real."
        ET.indent(guide, space="  ")
        write_new(output / "epg.xml", ET.tostring(guide, encoding="utf-8", xml_declaration=True) + b"\n")
        receipt["validation"] = validate_bundle(output, base_url, event_times)
        receipt["http_loopback"] = loopback_check(output, receipt["validation"]["local_references"]) if check_http else {"executed": False}
        after = {p.relative_to(source).as_posix(): file_record(p) for p in original_paths}
        receipt["original_files_after"] = after
        receipt["original_files_unchanged"] = before == after
        if before != after:
            raise ValueError("An original file changed during generation; no original was overwritten by this generator")
        receipt["generated_files"] = {p.relative_to(output).as_posix(): file_record(p) for p in sorted(output.rglob("*")) if p.is_file()}
        receipt["status"] = "STATIC_AND_LOCAL_HTTP_VALIDATED" if check_http else "STATIC_VALIDATED"
        receipt["exit_code"] = 0
    except Exception as error:
        receipt["status"] = "FAILED"
        receipt["exit_code"] = 1
        receipt["error"] = str(error)
        raise
    finally:
        receipt["execution_utc"] = dt.datetime.now(dt.timezone.utc).isoformat()
        receipt["command"] = [sys.executable, *sys.argv]
        write_new(output / "receipt-v2.json", json.dumps(receipt, ensure_ascii=False, indent=2) + "\n")
    readme = f'''# REA fixtures v2 — solo laboratorio local

Referencia temporal explícita: {reference_time}. Fuente de formato: {OFFICIAL_FORMAT}.

Entrada principal: rea0-v2.m3u. Contiene exactamente cuatro canales: HLS fMP4, DASH con dos Period, evento con HLS corto y radio marcada type="radio". El header vod_library es la URL de vod.m3u y max-conn="1" es una declaración, no una prueba de exclusividad de conexión.

Biblioteca separada: un type="movie" que reutiliza la misma URL HLS fMP4; #EXTVLCOPT:sub-file apunta a subs.srt, con cuatro subtítulos propios. Sub-file no se añade a los canales live. EPG nueva: cuatro canales y trece programas sintéticos.

El evento usa event-start, event-end y expires (SIN prefijo event- en expires), con UTC ISO8601. Inicio {event_times['event-start']}; fin {event_times['event-end']}; expiración {event_times['expires']}. Son metadatos; no se ha ejecutado ni probado expiración.

HLS fMP4: {hls['seconds']} s, {hls['segments']} segmentos y ENDLIST. HLS corto: {short['seconds']} s, {short['segments']} segmentos y ENDLIST. Son clips finitos, no sirven para soak ni demuestran LL-HLS. La ventana EPG/evento no amplía la duración del medio.

DASH: dos Period, [0,16) y [16,32), duración declarada total 32 s. Se repiten los mismos assets de 16 s; BaseURL=media/ relativo a dash/manifest.mpd. Los bytes de vídeo/audio no se transcodificaron. La estructura y referencias se comprobaron; decodificación/transición/reproducción en OTT original siguen UNKNOWN.

Los archivos y receipt originales se preservan. receipt-v2.json contiene sus hashes antes/después, las copias, las referencias validadas y el resultado HTTP local. La prueba HTTP, cuando está activada, enlaza exclusivamente 127.0.0.1 con puerto efímero, tiene límite de 15 s y cierra el socket. No se inició servicio permanente en 18761 ni se importó nada en la app.

La URL declarada {base_url} está preparada para una futura importación autorizada si se sirve la carpeta original local-fixtures como raíz; no se contactó esa dirección durante la generación. El generador exige nueva carpeta de salida y fecha explícita; repetir sobre la misma carpeta falla para evitar sobrescritura. La reserva del emulador y proveedor es independiente.

Reproducción del contenido: ejecutar make_fixtures_v2.py con los mismos assets, fecha y base-url en una ubicación nueva con el mismo nombre de bundle. El recibo de ejecución y el puerto efímero varían; los M3U, MPD, SRT y XMLTV dependen de entradas explícitas. No hay descargas, ffmpeg, ADB, nuevas sesiones del proveedor ni certificación runtime.
'''
    write_new(output / "README.md", readme)
    return receipt


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--base-url", required=True)
    parser.add_argument("--reference-time", required=True, help="Explicit UTC YYYY-MM-DDTHH:MM:SSZ; never defaults to now")
    parser.add_argument("--check-http", action="store_true")
    args = parser.parse_args()
    receipt = build(args.source, args.output, args.base_url, args.reference_time, args.check_http)
    print(json.dumps({"status": receipt["status"], "exit_code": receipt["exit_code"], "output": receipt["output"],
                      "original_files_preserved": len(receipt["original_files_before"]), "original_receipt_entries_verified": receipt["original_receipt_entries_verified"],
                      "channels": receipt["validation"]["channels"], "vod_items": receipt["validation"]["vod_items"],
                      "dash_seconds": receipt["validation"]["dash_declared_seconds"], "local_references": len(receipt["validation"]["local_references"]),
                      "http_checks": len(receipt["http_loopback"].get("checks", [])), "http_closed": receipt["http_loopback"].get("closed_after_check"),
                      "receipt_sha256": hash_file(args.output / "receipt-v2.json")}, ensure_ascii=True))


if __name__ == "__main__":
    main()
