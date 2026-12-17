# fixtures/real — real-panel capture (LOCAL ONLY)

This directory is where `tools/capture_fixtures.php` writes a redacted capture of
the real Xtream panel. Everything here except this README is **git-ignored**: the
capture is derived from a live provider and stays on the machine that captured it.

- `panel.json` — capture-derived fixture in the same schema as the committed
  synthetic `fixtures/panel.json` (but `synthetic: false`). The reference server
  replays it when `XTREAM_FIXTURES` points here.
- `xmltv.xml` — redacted XMLTV body captured from the panel.
- `manifest.json` — endpoint list with capture timestamp, HTTP status, content
  type, byte count, SHA-256 and the redacted request URL.
- `captures/` — the redacted response bodies (`*.json`, `*.m3u`).

## Capture (credentials from the environment only)

```powershell
$env:OTT_XTREAM_URL='http://<panel-host>:<port>'
$env:OTT_XTREAM_USER='<panel-user>'
$env:OTT_XTREAM_PASS='<panel-pass>'
php app/port/server/tools/capture_fixtures.php
```

The tool runs requests **serially** (`max_connections=1`), never prints a
credential or response body, replaces the username/password with `demo`/`demo`,
the panel host with `127.0.0.1` and token-like query values with `<REDACTED>`
before writing anything, and runs a fail-safe scan that deletes the output if a
raw value survived.

## Equivalence

```powershell
php app/port/server/tests/equivalence.php
```

It replays the reference service against this capture and requires zero
structural/type differences. With no capture present the suite prints an explicit
BLOCKED message (exit 3) naming the environment variables and the exact capture
command above; it never treats the synthetic fixtures as real evidence.

## Current status in this checkout

No real-panel capture is present and `OTT_XTREAM_URL` / `OTT_XTREAM_USER` /
`OTT_XTREAM_PASS` are not set in this environment, so the equivalence suite is
**BLOCKED** (exit 3) until the capture above is run on a host with the panel
credentials. The committed synthetic fixtures and their contract suite are
unaffected.
