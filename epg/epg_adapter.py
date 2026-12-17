#!/usr/bin/env python3
"""Herramienta local derivada de epg_adapter (1).py. Solo devuelve cifras agregadas.

    python3 epg/epg_adapter.py fetch --ask-url --db x.db --m3u lista.m3u
    python3 epg/epg_adapter.py analyze muestra.xml.gz --m3u lista.m3u
    python3 epg/epg_adapter.py now x.db --channel ID

Se conserva la URL posicional por compatibilidad. --ask-url evita exponerla en el
historial de la consola y en la lista de procesos. Compartir únicamente la salida JSON.
"""
import argparse
import codecs
import getpass
import gzip
import hashlib
import html
import io
import json
import os
import re
import socket
import sqlite3
import sys
import tempfile
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
import warnings
import zlib
from contextlib import closing, contextmanager
from datetime import datetime, timezone, timedelta
from pathlib import Path
from xml.parsers import expat

MAX_BYTES = 256 * 1024 * 1024
M3U_LIMIT = 32 * 1024 * 1024
WINDOW = 12 * 3600
TZ = re.compile(r"^\s*(\d{4})(\d{2})(\d{2})[T ]?(\d{2}):?(\d{2})(?::?(\d{2}))?\s*(?:([+-])(\d{2}):?(\d{2})|UTC|Z)?\s*$", re.I)
Q = re.compile(r"\b(4k|uhd|8k|fhd|fullhd|full hd|hd|sd|hevc|h265|h264|avc|raw|hdr|hdr10|sdr|multi|50fps|60fps|25fps|fps|1080p|720p|1080i|2160p)\b")
ENTITY = re.compile(r"&([A-Za-z][A-Za-z0-9]{0,31});")
URL = re.compile(r"(?i)(?:https?|rtsp|rtmp|ftp)://[^\s]+")
SENSITIVE = re.compile(r"(?i)\b(?:username|password|token|api_key|authorization)\s*[:=]\s*\S+")
ENC = re.compile(rb"""encoding\s*=\s*['"]([A-Za-z0-9_-]+)""", re.I)
ATTR = re.compile(r"""(?i)(?<![\w-])(tvg-id|tvg-name|epg_channel_id)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s,]+))""")
LIVE_ID = re.compile(r"(?:^|/)(\d+)(?:\.(?:ts|m3u8|m4s|mpd))?$", re.I)


class Failure(Exception):
    """Exception containing a stable public code only."""
    def __init__(self, code):
        super().__init__(code if re.fullmatch(r'[a-z0-9_]{1,40}', code) else 'failed')


def parse_time(value):
    match = TZ.fullmatch(value or "")
    if not match:
        return None
    y, mo, d, h, mi, se, sign, hh, mm = match.groups()
    try:
        if sign and (int(hh) > 23 or int(mm) > 59):
            return None
        minutes = (int(hh) * 60 + int(mm)) * (1 if sign == "+" else -1) if sign else 0
        dt = datetime(int(y), int(mo), int(d), int(h), int(mi), int(se or 0),
                      tzinfo=timezone(timedelta(minutes=minutes)))
        return int(dt.timestamp())
    except (ValueError, OverflowError, OSError):
        return None


def clean(value):
    return SENSITIVE.sub("", URL.sub("", value or "")).strip()


def norm(name):
    n = unicodedata.normalize("NFKD", html.unescape(name or ""))
    n = "".join(c for c in n if not unicodedata.combining(c)).lower()
    n = re.sub(r"[\[\]\(\)\|:;,.!·•┃|_/\\-]+", " ", n)
    n = re.sub(r"\b(es|hd|fhd|uhd|4k|8k|tv|canal|camera|live|en vivo|en directo)\b", " ", n)
    return " ".join(Q.sub(" ", n).split())


def fix_entities(text):
    def replacement(match):
        key = match[1]
        if key in {"amp", "lt", "gt", "quot", "apos"}:
            return match[0]
        found = html.entities.html5.get(key + ";")
        if found is None:
            return "&amp;" + key + ";"
        return "".join(f"&#{ord(c)};" for c in found)
    return ENTITY.sub(replacement, text)


class Bound(io.RawIOBase):
    def __init__(self, source, limit):
        self.source = source
        self.limit = limit
        self.count = 0

    def readable(self):
        return True

    def readinto(self, buffer):
        part = self.source.read(min(len(buffer), self.limit - self.count + 1))
        self.count += len(part)
        if self.count > self.limit:
            raise Failure("too_large")
        buffer[:len(part)] = part
        return len(part)


def fallback_bytes(error):
    return error.object[error.start:error.end].decode("cp1252", "replace"), error.end


codecs.register_error("cristal_epg924", fallback_bytes)


def encoding(head):
    if head.startswith(codecs.BOM_UTF8):
        return "utf-8-sig"
    declaration = ENC.search(head[:512])
    declared = declaration[1].decode("ascii").lower() if declaration else ""
    if declared in {"cp1252", "windows-1252", "iso-8859-1", "iso8859-1", "latin1"}:
        return "cp1252"
    return "utf-8-sig"


def chunks(stream):
    decoder = None
    carry = ""
    end_literal = None
    while True:
        raw = stream.read(65536)
        if decoder is None:
            decoder = codecs.getincrementaldecoder(encoding(raw))(errors="cristal_epg924")
        data = carry + decoder.decode(raw, final=not raw)
        if not raw:
            if data:
                yield data if end_literal else fix_entities(data)
            return
        # Do not reinterpret entity-like text inside CDATA or comments.
        while data:
            if end_literal:
                pos = data.find(end_literal)
                if pos < 0:
                    keep = len(end_literal) - 1
                    if len(data) > keep:
                        yield data[:-keep]
                    data = data[-keep:]
                    break
                yield data[:pos+len(end_literal)]
                data = data[pos+len(end_literal):]
                end_literal = None
            else:
                match = re.search(r'<!\[CDATA\[|<!--', data)
                if match:
                    yield fix_entities(data[:match.end()])
                    end_literal = ']]>' if match[0].startswith('<![') else '-->'
                    data = data[match.end():]
                else:
                    # Preserve a partial XML token or a split HTML entity for the next chunk.
                    cut = len(data)
                    for marker, length in (('&', 34), ('<', 9)):
                        pos = data.rfind(marker, max(0, len(data)-length))
                        if pos >= 0:
                            cut = min(cut, pos)
                    if cut:
                        yield fix_entities(data[:cut])
                    data = data[cut:]
                    break
        carry = data


class Rows:
    def __init__(self, con, now):
        self.db = con
        self.cutoff = now - 3 * 86400
        self.stack = []
        self.seen_tv = False
        self.record = None
        self.field = None
        self.fields = {}
        self.bad_times = self.duplicates = self.purged = 0
        self.channel_ids = set()

    def begin(self, tag, attrs):
        tag = tag.split("}")[-1]
        self.stack.append(tag)
        depth = len(self.stack)
        if depth > 48:
            raise Failure("not_xml")
        if depth == 1:
            if tag != "tv":
                raise Failure("root_not_tv")
            self.seen_tv = True
        elif depth == 2 and tag in ("channel", "programme"):
            self.record, self.fields = attrs, {}
        elif depth == 3 and self.record is not None and tag in ("display-name", "title", "desc", "category", "episode-num"):
            self.field = tag
            self.text = io.StringIO()

    def chars(self, value):
        if self.field and self.text.tell() < 8192:
            self.text.write(value[:8192 - self.text.tell()])

    def finish(self, tag):
        current = self.stack.pop()
        if len(self.stack) == 2 and self.field is not None:
            value = clean(self.text.getvalue())
            values = self.fields.setdefault(self.field, [])
            if value and len(values) < 24:
                values.append(value)
            self.field = None
        if len(self.stack) != 1 or self.record is None:
            return
        row = self.record
        self.record = None
        key = row.get("id" if current == "channel" else "channel", "").strip()
        if not key or len(key) > 512 or key != clean(key):
            return
        if current == "channel":
            self.duplicates += int(key in self.channel_ids)
            self.channel_ids.add(key)
            names = "|".join(self.fields.get("display-name", []))
            self.db.execute("INSERT OR REPLACE INTO channels VALUES(?,?,NULL)", (key, names))
        if current == "programme":
            start, stop = parse_time(row.get("start")), parse_time(row.get("stop"))
            if start is None or stop is None or start >= stop:
                self.bad_times += 1
                return
            if stop <= self.cutoff:
                self.purged += 1
                return
            def field(name):
                return next(iter(self.fields.get(name, [])), "")
            self.db.execute("INSERT OR REPLACE INTO programmes VALUES(?,?,?,?,?,?,?,NULL)",
                            (key, start, stop, field("title"), field("desc"),
                             ";".join(self.fields.get("category", [])), field("episode-num")))


def load_xml(source, con, now):
    raw = Bound(source, MAX_BYTES)
    stream = io.BufferedReader(raw)
    packed = stream.peek(2)[:2] == b"\x1f\x8b"
    body = Bound(gzip.GzipFile(fileobj=stream) if packed else stream, MAX_BYTES)
    rows = Rows(con, now)
    parser = expat.ParserCreate(encoding="UTF-8", namespace_separator="}")
    parser.StartElementHandler = rows.begin
    parser.EndElementHandler = rows.finish
    parser.CharacterDataHandler = rows.chars
    # No DTD fetch or arbitrary declared entity expansions, including parameter entities.
    parser.SetParamEntityParsing(expat.XML_PARAM_ENTITY_PARSING_NEVER)
    parser.ExternalEntityRefHandler = lambda *_: 1
    def reject(*_):
        raise Failure("not_xml")
    parser.EntityDeclHandler = reject
    with io.BufferedReader(body) as decoded:
        for part in chunks(decoded):
            parser.Parse(part.encode("utf-8"), False)
        parser.Parse(b"", True)
    if not rows.seen_tv:
        raise Failure("not_xml")
    if not rows.channel_ids:
        raise Failure("no_channels")
    programmes = con.execute("SELECT COUNT(*) FROM programmes").fetchone()[0]
    return dict(bytes=body.count, wire_bytes=raw.count, channels=len(rows.channel_ids),
                programmes=programmes, programmes_bad_time=rows.bad_times, dup_channel=rows.duplicates,
                purged=rows.purged, gzip=packed)


def split_extinf(line):
    quote = None
    for pos, ch in enumerate(line):
        if quote:
            if ch == quote:
                quote = None
        elif ch in "\"'":
            quote = ch
        elif ch == ",":
            return line[:pos], line[pos+1:].strip()
    return line, ""


def load_m3u(path):
    """Yield unique live streams. Playback and guide URLs are never persisted."""
    seen = set()
    pending = None
    with open(path, "rb") as source, io.BufferedReader(Bound(source, M3U_LIMIT)) as stream:
        for raw in stream:
            line = raw.decode("utf-8-sig", "cristal_epg924").strip()
            if line.lower().startswith("#extinf:"):
                prefix, name = split_extinf(line)
                attrs = {key.lower(): (d or s or bare).strip() for key, d, s, bare in ATTR.findall(prefix)}
                pending = (attrs.get("epg_channel_id", ""), attrs.get("tvg-id", ""), name or attrs.get("tvg-name", ""))
            elif pending and line and not line.startswith("#"):
                record = pending
                pending = None
                try:
                    url = urllib.parse.urlsplit(line.split("|", 1)[0])
                except ValueError:
                    raise Failure("m3u_invalid") from None
                if re.search(r"/(?:movie|series)/", url.path, re.I):
                    continue
                match = LIVE_ID.search(url.path)
                if match and ("/live/" in url.path.lower() or len(url.path.strip("/").split("/")) == 3):
                    key = ("stream", url.netloc.lower(), int(match[1]))
                else:
                    key = ("entry", hashlib.sha256(line.encode()).digest())
                if key not in seen:
                    seen.add(key)
                    yield record


def mapping(con, playlist, now):
    def add(index, key, cid):
        if key and index.setdefault(key, cid) != cid:
            index[key] = None
    exact, folded, names, active = set(), {}, {}, set()
    for cid, labels, covered in con.execute("""
        SELECT id,names,EXISTS (SELECT 1 FROM programmes p
            WHERE p.channel=c.id AND p.start<? AND p.stop>?)
        FROM channels c""", (now + WINDOW, now)):
        exact.add(cid)
        add(folded, cid.casefold(), cid)
        if covered:
            active.add(cid)
        for name in labels.split("|"):
            add(names, norm(name), cid)

    def resolve(value):
        return value if value in exact else folded.get(value.casefold())

    result = dict(total=0, by_epg_channel_id=0, by_tvg_id=0, by_name=0,
                  mapped=0, unmapped=0, covered_12h=0, coverage_pct=None, meets_80_pct=None)
    for panel, tvg, label in load_m3u(playlist):
        result["total"] += 1
        cid = resolve(panel)
        if cid:
            result["by_epg_channel_id"] += 1
        else:
            cid = resolve(tvg)
            if cid:
                result["by_tvg_id"] += 1
            else:
                cid = names.get(norm(label))
                if cid:
                    result["by_name"] += 1
        if cid:
            result["mapped"] += 1
            result["covered_12h"] += int(cid in active)
        else:
            result["unmapped"] += 1
    if result["total"]:
        result["coverage_pct"] = result["covered_12h"] * 100 / result["total"]
        result["meets_80_pct"] = 5 * result["covered_12h"] >= 4 * result["total"]
    return result


def import_guide(source, db, playlist=None, now=None):
    now = int(time.time()) if now is None else now
    with closing(sqlite3.connect(db, timeout=5)) as con:
        con.execute("PRAGMA trusted_schema=OFF")
        existing = {row[0] for row in con.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")}
        if existing and existing != {"channels", "programmes"}:
            raise Failure("database_incompatible")
        con.execute("PRAGMA journal_mode=WAL")
        with con:
            con.execute("BEGIN IMMEDIATE")
            con.execute("CREATE TABLE IF NOT EXISTS channels(id TEXT PRIMARY KEY,names TEXT,icon TEXT)")
            con.execute("""CREATE TABLE IF NOT EXISTS programmes(
                channel TEXT,start INTEGER,stop INTEGER,title TEXT,descr TEXT,cat TEXT,epi TEXT,icon TEXT)""")
            prior = con.execute("SELECT EXISTS (SELECT 1 FROM programmes)").fetchone()[0]
            con.execute("DELETE FROM programmes")
            con.execute("DELETE FROM channels")
            con.execute("CREATE UNIQUE INDEX IF NOT EXISTS epg_channel_start ON programmes(channel,start)")
            stats = load_xml(source, con, now)
            if prior and not stats["programmes"]:
                raise Failure("no_programmes")
            stats.update(window_start_utc_s=now, window_end_utc_s=now + WINDOW)
            if playlist:
                stats.update(mapping(con, playlist, now))
            else:
                stats.update(total=None, mapped=None, unmapped=None, covered_12h=None,
                             coverage_pct=None, meets_80_pct=None)
        return stats


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        raise Failure("redirect_refused")


@contextmanager
def fetch(url, timeout=120):
    try:
        if any(ord(c) < 32 or c == "\\" for c in url):
            raise ValueError()
        parsed = urllib.parse.urlsplit(url)
        if (parsed.scheme not in {"https", "http"} or not parsed.hostname or parsed.username is not None
                or parsed.password is not None or parsed.fragment or parsed.port == 0):
            raise ValueError()
        req = urllib.request.Request(url, headers={"User-Agent": "Cristal-EPG/924", "Accept-Encoding": "gzip"})
    except (ValueError, TypeError):
        raise Failure("invalid_url") from None
    client = urllib.request.build_opener(NoRedirect())
    with client.open(req, timeout=timeout) as response:
        if response.getcode() != 200:
            raise Failure("http_status")
        size = response.headers.get("Content-Length", "")
        if size.isdecimal() and int(size) > MAX_BYTES:
            raise Failure("too_large")
        yield response


def error_code(exc):
    if isinstance(exc, Failure):
        return str(exc)
    if isinstance(exc, urllib.error.HTTPError):
        return "http_" + str(exc.code) if isinstance(exc.code, int) and 100 <= exc.code <= 599 else "http_status"
    if isinstance(exc, urllib.error.URLError):
        return "timeout" if isinstance(exc.reason, (socket.timeout, TimeoutError)) else "network"
    if isinstance(exc, (socket.timeout, TimeoutError)):
        return "timeout"
    if isinstance(exc, (expat.ExpatError, UnicodeError, gzip.BadGzipFile, zlib.error, EOFError)):
        return "not_xml"
    if isinstance(exc, sqlite3.Error):
        return "database_error"
    if isinstance(exc, (OSError, ValueError)):
        return "input_error"
    if isinstance(exc, (KeyboardInterrupt, getpass.GetPassWarning)):
        return "cancelled"
    return "failed"


def hidden_url():
    with warnings.catch_warnings():
        warnings.simplefilter("error", getpass.GetPassWarning)
        try:
            return getpass.getpass("URL XMLTV (entrada oculta): ").strip()
        except (getpass.GetPassWarning, EOFError):
            raise Failure("private_terminal_required") from None


class SafeParser(argparse.ArgumentParser):
    def error(self, message):
        # argparse normally echoes unknown command-line arguments, including mistyped secrets.
        raise Failure("invalid_arguments")


def run(argv):
    parser = SafeParser(description="Diagnóstico agregado XMLTV de Cristal 924", allow_abbrev=False)
    parser.add_argument("cmd", choices=["analyze", "fetch", "now"])
    parser.add_argument("arg", nargs="?", help="Archivo local o URL heredada")
    parser.add_argument("--ask-url", action="store_true", help="Solicitar la URL de forma privada")
    parser.add_argument("--db")
    parser.add_argument("--m3u")
    parser.add_argument("--channel")
    args = parser.parse_args(argv)
    if args.cmd == "now":
        if not args.arg or not args.channel or args.ask_url:
            raise Failure("invalid_arguments")
        uri = Path(args.arg).resolve().as_uri() + "?mode=ro"
        with closing(sqlite3.connect(uri, uri=True)) as con:
            now = int(time.time())
            rows = con.execute("SELECT count(*) FROM programmes WHERE channel=? AND start<? AND stop>?",
                               (args.channel, now + WINDOW, now)).fetchone()[0]
        return dict(ok=True, programmes_12h=rows)
    if args.cmd == "analyze":
        if not args.arg or args.ask_url:
            raise Failure("invalid_arguments")
        with tempfile.TemporaryDirectory() as folder, open(args.arg, "rb") as data:
            stats = import_guide(data, args.db or os.path.join(folder, "preview.db"), args.m3u)
        return dict(ok=True, source="file", **stats)
    if args.arg and args.ask_url:
        raise Failure("invalid_arguments")
    address = hidden_url() if args.ask_url or not args.arg else args.arg
    if not address:
        raise Failure("invalid_url")
    begin = time.monotonic()
    for attempt in range(3):
        try:
            with fetch(address) as stream:
                stats = import_guide(stream, args.db or "epg.db", args.m3u)
            return dict(ok=True, source="xmltv", attempts=attempt+1,
                        fetch_ms=int((time.monotonic() - begin)*1000), **stats)
        except Exception as exc:
            code = error_code(exc)
            if isinstance(exc, urllib.error.HTTPError):
                retry_after = bool(exc.headers and exc.headers.get("Retry-After"))
                exc.close()
                if retry_after:
                    raise Failure(code) from None
            if code not in {"timeout", "network", "http_408", "http_500", "http_502", "http_503", "http_504"} or attempt == 2:
                raise Failure(code) from None
            time.sleep(0.3 * (2 ** attempt))


def main(argv=None):
    previous = os.umask(0o077)
    try:
        answer = run(argv)
        print(json.dumps(answer, ensure_ascii=False, allow_nan=False))
        return 0
    except (Exception, KeyboardInterrupt) as exc:
        print(json.dumps(dict(ok=False, error=error_code(exc))))
        return 1
    finally:
        os.umask(previous)


if __name__ == "__main__":
    sys.exit(main())
