"""Pruebas sintéticas. Bloquean conexiones de red y no requieren credenciales."""
from contextlib import closing, redirect_stdout, redirect_stderr
from datetime import datetime, timezone
import gzip
import io
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest
from unittest.mock import patch, Mock
import urllib.error
import epg_adapter as app

NOW = int(datetime(2026, 12, 16, 14, 0, tzinfo=timezone.utc).timestamp())
PRIVATE = "NO_EXPORTAR_ESTE_VALOR"
TEST_URL = "https://example.invalid/xmltv.php?password=" + PRIVATE
DOC = """<?xml version="1.0" encoding="ISO-8859-1"?>
<!DOCTYPE tv SYSTEM "xmltv.dtd">
<tv>
 <channel id="alpha"><display-name>Noticias</display-name><icon src="https://example.invalid/NO_EXPORTAR_ESTE_VALOR"/></channel>
 <channel id="beta"><display-name>Canal F&uacute;tbol HD</display-name></channel>
 <channel id="gamma"><display-name>Tercero</display-name></channel>
 <programme channel="alpha" start="2026121608:59:00 -05:00" stop="20261216140001 Z">
 <title>Edici&oacute;n &amp; opini&oacute;n</title><desc>€ https://example.invalid/NO_EXPORTAR_ESTE_VALOR</desc></programme>
 <programme channel="beta" start="202612161500 +0000" stop="20261216T16:00:00 UTC"><title>Torneo</title></programme>
 <programme channel="gamma" start="20261216130000" stop="20261216140000"><title>Fin</title></programme>
 <programme channel="gamma" start="20261217020000" stop="20261217030000"><title>Fuera</title></programme>
 <programme channel="gamma" start="20260231080100 Z" stop="20261216180000 Z"><title>Fecha inválida</title></programme>
 <programme channel="gamma" start="20261216150000 Z" stop="20261216150000 Z"><title>Duración inválida</title></programme>
 <programme channel="gamma" start="20261213010000" stop="20261213140000"><title>Purgado</title></programme>
</tv>""".encode("cp1252")
M3U = """#EXTM3U url-tvg="https://example.invalid/NO_EXPORTAR_ESTE_VALOR"
#EXTINF:-1 tvg-id="ALPHA",NO_EXPORTAR_ESTE_VALOR
https://example.invalid/live/test/test/1.ts
#EXTINF:-1 tvg-id="alpha",Entrada duplicada
https://example.invalid/live/test/test/1.m3u8
#EXTINF:-1 tvg-id="" group-title="TV, general",Futbol 4K
https://example.invalid/live/test/test/2.ts
#EXTINF:-1 tvg-id="gamma",Tercero
https://example.invalid/live/test/test/3.ts
#EXTINF:-1 tvg-id="none",NO_EXPORTAR_ESTE_VALOR
https://example.invalid/live/test/test/4.ts
#EXTINF:-1 epg_channel_id="alpha" tvg-id="gamma",Quinto
https://example.invalid/live/test/test/5.ts
#EXTINF:3800 tvg-id="gamma",Película
https://example.invalid/movie/test/test/6.mp4
"""


class Response(io.BytesIO):
    headers = {}

    def getcode(self):
        return 200


class AdapterTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        folder = Path(temp.name)
        self.xml = folder / "fixture.gz"
        self.xml.write_bytes(gzip.compress(DOC))
        self.m3u = folder / "fixture.m3u"
        self.m3u.write_text(M3U, encoding="utf-8-sig")
        self.db = folder / "fresh.db"
        self.cmd = ["--db", str(self.db), "--m3u", str(self.m3u)]
        for p in [patch.object(app.time,"time",return_value=NOW),
                  patch("socket.create_connection",side_effect=AssertionError("offline"))]:
            p.start()
            self.addCleanup(p.stop)

    def cli(self, args, success=True):
        out, err = io.StringIO(), io.StringIO()
        with redirect_stdout(out), redirect_stderr(err):
            result = app.main(args)
        self.assertEqual(err.getvalue(), "")
        raw = out.getvalue()
        self.assertEqual(result, int(not success), raw)
        for token in (PRIVATE, "example.invalid", "fixture.m3u", "fresh.db", "alpha", "beta", "Torneo"):
            self.assertNotIn(token, raw)
        return json.loads(raw)

    def check_report(self, result):
        self.assertEqual(result["channels"], 3)
        self.assertEqual(result["programmes"], 4)
        self.assertEqual(result["programmes_bad_time"],2)
        self.assertEqual(result["purged"],1)
        self.assertEqual(result["by_epg_channel_id"],1)
        self.assertEqual(result["by_tvg_id"],2)
        self.assertEqual(result["by_name"],1)
        self.assertEqual((result["mapped"], result["unmapped"], result["total"]), (4,1,5))
        self.assertEqual((result["covered_12h"], result["coverage_pct"], result["meets_80_pct"]), (3,60.0,False))

    def test_analyze_gzip_bom_cp1252_doctype_entities_overlap(self):
        self.check_report(self.cli(["analyze",str(self.xml)]+self.cmd))
        with closing(sqlite3.connect(self.db)) as con:
            self.assertEqual(con.execute("PRAGMA journal_mode").fetchone()[0],"wal")
            self.assertEqual(con.execute("SELECT title,descr FROM programmes WHERE channel='alpha'").fetchone(),
                             ("Edición & opinión","€"))
        self.assertNotIn(PRIVATE.encode(), self.db.read_bytes())
        self.assertEqual(self.cli(["now",str(self.db),"--channel","alpha"])["programmes_12h"],1)

    def test_fetch_positional_and_hidden_with_mock_transport(self):
        opener = Mock()
        opener.open.side_effect = [Response(DOC),Response(gzip.compress(DOC))]
        with patch.object(app.urllib.request,"build_opener",return_value=opener):
            self.check_report(self.cli(["fetch",TEST_URL]+self.cmd))
            with patch.object(app.getpass,"getpass",return_value=TEST_URL) as hidden:
                self.check_report(self.cli(["fetch","--ask-url"]+self.cmd))
                self.assertEqual(hidden.call_count,1)
        self.assertEqual(opener.open.call_count,2)

    def test_no_terminal_must_not_echo(self):
        with patch.object(app.getpass,"getpass",side_effect=app.getpass.GetPassWarning(PRIVATE)):
            self.assertEqual(self.cli(["fetch","--ask-url"],False)["error"], "private_terminal_required")

    def test_http_401_no_credentials_in_errors(self):
        opener = Mock()
        opener.open.side_effect = urllib.error.HTTPError(TEST_URL,401,PRIVATE,{},None)
        with patch.object(app.urllib.request,"build_opener",return_value=opener):
            self.assertEqual(self.cli(["fetch",TEST_URL]+self.cmd,False)["error"],"http_401")
        self.assertEqual(opener.open.call_count,1)

    def test_timeout_retries_twice(self):
        opener = Mock()
        opener.open.side_effect = TimeoutError(TEST_URL)
        with patch.object(app.urllib.request,"build_opener",return_value=opener), patch.object(app.time,"sleep"):
            self.assertEqual(self.cli(["fetch",TEST_URL]+self.cmd,False)["error"],"timeout")
        self.assertEqual(opener.open.call_count,3)

    def test_bad_args_and_path_redacted(self):
        self.assertEqual(self.cli(["fetch",TEST_URL,"--oops",TEST_URL],False)["error"],"invalid_arguments")
        self.assertEqual(self.cli(["analyze",PRIVATE],False)["error"],"input_error")
        self.assertEqual(self.cli(["fetch","not-a-url"+PRIVATE],False)["error"],"invalid_url")
        self.assertEqual(self.cli(["fetch","file:///"+PRIVATE],False)["error"],"invalid_url")
        self.assertEqual(self.cli(["fetch","https://user:"+PRIVATE+"@invalid"],False)["error"],"invalid_url")

    def test_rollback_and_invalid_documents(self):
        self.cli(["analyze",str(self.xml)] + self.cmd)
        for xml, code in [(b"<html/>","root_not_tv"),(b"<tv/>","no_channels"),
                          (b"<tv><channel id='x'/>","not_xml"),
                          (b"<tv><channel id='x'/></tv>","no_programmes"),
                          (b'<!DOCTYPE tv [<!ENTITY x SYSTEM "file:///nowhere">]><tv><channel id="z"/></tv>', "not_xml")]:
            self.xml.write_bytes(xml)
            self.assertEqual(self.cli(["analyze",str(self.xml)] + self.cmd,False)["error"],code)
            with closing(sqlite3.connect(self.db)) as con:
                self.assertEqual(con.execute("SELECT COUNT(*) FROM programmes").fetchone()[0],4)

    def test_limit_compressed_and_decompressed(self):
        with patch.object(app,"MAX_BYTES",100):
            self.assertEqual(self.cli(["analyze",str(self.xml)]+self.cmd,False)["error"],"too_large")
        with patch.object(app,"MAX_BYTES",len(self.xml.read_bytes()) + 100):
            self.assertEqual(self.cli(["analyze",str(self.xml)]+self.cmd,False)["error"],"too_large")

    def test_no_catalogue_no_invented_coverage(self):
        result = self.cli(["analyze",str(self.xml)])
        self.assertIsNone(result["coverage_pct"])
        self.assertIsNone(result["meets_80_pct"])
        self.assertIsNone(result["total"])

    def test_ambiguous_normalized_name(self):
        self.xml.write_bytes(DOC.replace(b"</tv>", b'<channel id="other"><display-name>Futbol</display-name></channel></tv>'))
        result = self.cli(["analyze",str(self.xml)] + self.cmd)
        self.assertEqual(result["by_name"],0)
        self.assertEqual(result["unmapped"],2)

    def test_coverage_threshold_and_duplicates(self):
        self.m3u.write_text(M3U.replace('tvg-id="none"','tvg-id="alpha"'),encoding="utf-8")
        result = self.cli(["analyze",str(self.xml)] + self.cmd)
        self.assertEqual((result["covered_12h"], result["total"], result["meets_80_pct"]), (4,5,True))

    def test_split_entity_and_cdata(self):
        xml = b'\xef\xbb\xbf<tv><channel id="f"><display-name>Uno</display-name></channel>'
        event = b'<programme channel="f" start="202612161500" stop="202612161800"><title>'
        xml += b' ' * (65534-len(xml)-len(event)) + event + b'&eacute;</title><desc><![CDATA[&oacute;]]></desc></programme></tv>'
        # The title entity spans the 64 KiB boundary. CDATA must retain its literal text.
        self.xml.write_bytes(xml)
        result = self.cli(["analyze",str(self.xml)] + self.cmd)
        self.assertEqual(result["programmes"],1)
        with closing(sqlite3.connect(self.db)) as con:
            self.assertEqual(con.execute("SELECT title,descr FROM programmes").fetchone(), ("é","&oacute;"))

    def test_redirect_is_not_followed(self):
        with self.assertRaisesRegex(app.Failure, "redirect_refused"):
            app.NoRedirect().redirect_request(None,None,302,None,None,TEST_URL)

    def test_empty_catalogue_no_coverage(self):
        self.m3u.write_text("#EXTM3U",encoding="utf-8")
        report = self.cli(["analyze",str(self.xml)]+self.cmd)
        self.assertEqual(report["total"],0)
        self.assertIsNone(report["coverage_pct"])
        self.assertIsNone(report["meets_80_pct"])

    def test_timezone_and_invalid_dates(self):
        for value in ("202612161400Z","202612161500 +0100","20261216 09:00:00 -05:00","20261216140000 UTC"):
            self.assertEqual(app.parse_time(value),NOW)
        for value in ("202602310300", "202612161400 +2561", "202612161400 +0060", "", None):
            self.assertIsNone(app.parse_time(value))


if __name__ == "__main__":
    unittest.main(verbosity=2)
