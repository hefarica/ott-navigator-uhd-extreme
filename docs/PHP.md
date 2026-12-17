# PHP Xtream reference server — contract, capture, equivalence and EPG proxy

This document is the operating contract for the PHP side of the port:

- **t24** — the stdlib-only Xtream-compatible reference server
  (`app/port/server/`), backed by synthetic fixtures.
- **t30** — the real-panel capture tool and the 0-diff equivalence suite layered
  on top of it.
- **t31** — the XMLTV EPG proxy: remote fetch, TTL disk cache, per-user
  `max_connections=1` guard and explicit failure/stale semantics.

Runtime: PHP `8.4.28` CLI (x64, ZTS, Visual C++ 2022) from the project toolchain;
verified extensions `json`, `simplexml`, `libxml`, `curl`, `mbstring`, `openssl`,
`dom`. No Composer, no Docker, no PHP framework. The server runs with
`php -S 127.0.0.1:8080 -t public` from `app/port/server`.

## 1. Reference service (t24)

Endpoints: `public/player_api.php`, `public/panel_api.php`, `public/get.php`,
`public/xmltv.php`, plus `src/` (Router, Contract, PlayerApi, PlaylistBuilder,
EpgProxy, EpgDocument, HttpCache, UserLock, Cache, Fixtures, Config, Response,
bootstrap).

Contract highlights (full list in `app/port/server/README.md` and
`tests/contract.php`):

- every endpoint answers **HTTP 200**; bad credentials return exactly
  `{"user_info":{"auth":0}}`, not 401;
- `user_info` has the 11 Xtream fields with `exp_date`, `max_connections`,
  `active_cons`, `created_at` as **strings**;
- `server_info` has the 9 fields, port fields as strings, `timestamp_now` int,
  `time_now` `Y-m-d H:i:s`, `process` true;
- categories are `{category_id, category_name, parent_id}` with `parent_id`
  int 0 and the `┃` separator preserved;
- live streams carry the full 12-field set with the Xtream wire types;
- playback URL templates: `/live/{u}/{p}/{id}.ts|m3u8`,
  `/movie/{u}/{p}/{id}.{ext}`, `/series/{u}/{p}/{id}.{ext}`,
  `streaming/timeshift.php` (username/password/stream/start/duration);
- `get.php?type=m3u_plus&output=ts|m3u8` emits complete `#EXTINF` attributes;
- `xmltv.php` returns well-formed XMLTV (fixture mode) or proxies a remote
  XMLTV document through the t31 EPG cache; upstream failures are explicit error
  documents, never a valid-looking empty EPG;
- `panel_api.php` replays a captured V2 dump (`[]` for the synthetic fixture).

The committed synthetic fixtures are `app/port/server/fixtures/panel.json` and
`xmltv.xml` (account `demo`/`demo`, `.invalid` icon hosts). The contract suite is
`php app/port/server/tests/contract.php` (25 assertions, exit 0 only when green).

## 2. Capture contract (t30)

Tool: `app/port/server/tools/capture_fixtures.php`.

### Credentials

Read **only** from the environment:

| variable | meaning |
| --- | --- |
| `OTT_XTREAM_URL` | panel base URL, `http(s)://host[:port]` |
| `OTT_XTREAM_USER` | panel username |
| `OTT_XTREAM_PASS` | panel password |

The tool never prints a credential, a raw request URL or a response body. With
any of the three absent it prints an explicit BLOCKED message naming the missing
variables and the exact capture command, then exits `2`.
`php app/port/server/tools/capture_fixtures.php --self-test` runs the redaction
self-test with no network and no credentials (7 checks: credential/host/token
replacement, no raw value left, count, fail-safe needles, public base).

### Serial capture

Requests are made one at a time (no parallel requests; the panel advertises
`max_connections=1`). Default delay between requests: `250 ms`
(`XTREAM_CAPTURE_DELAY_MS` / `--delay-ms`). Per-request timeout: `30 s`
(`XTREAM_CAPTURE_TIMEOUT` / `--timeout`). Per-response byte cap: `32 MiB`
(`XTREAM_CAPTURE_MAX_BYTES` / `--max-bytes`); raise it together with
`php -d memory_limit=512M` for very large playlists or XMLTV documents.

Captured endpoints:

1. `player_api.php` login (no action)
2. `get_live_categories`
3. `get_live_streams`
4. `get_live_streams&category_id=<first live category>`
5. `get_vod_categories`
6. `get_vod_streams`
7. `get_vod_streams&category_id=<first VOD category>`
8. `get_series_categories`
9. `get_series`
10. `get_series&category_id=<first series category>`
11. `get_series_info&series_id=<each series>` — one request per series, needed
    so the playlist builder can reproduce the real `get.php` series episodes
12. `get_vod_info&vod_id=<first movie>`
13. `get_short_epg&stream_id=<first live>&limit=10`
14. `get_simple_data_table&stream_id=<first live>`
15. `panel_api.php` (optional; skipped on HTTP 404)
16. `get.php?type=m3u_plus&output=ts`
17. `get.php?type=m3u_plus&output=m3u8`
18. `xmltv.php`

A failed login aborts the capture (exit 3). Non-200 optional endpoints are
recorded as skipped in the manifest and are not compared later.

### Output (under `app/port/server/fixtures/real/`)

```
panel.json          capture-derived fixture, same schema as the synthetic one
                    (synthetic: false, capture_source, redaction, captured_at)
xmltv.xml           redacted XMLTV body (when captured)
manifest.json       capture metadata + per-endpoint records
captures/*.json     redacted JSON response bodies
captures/*.m3u      redacted playlist bodies
```

`manifest.json` records, per endpoint: id, endpoint, action, parameters,
redacted request URL, HTTP status, content type, captured timestamp, byte count
and SHA-256 of the stored body, redaction count and skip reason. Top-level
fields: schema (`uhdextreme.xtream-capture/1`), `captured_at`, panel public base
(redacted), serial settings, redaction policy and summary counts.

### Redaction (before any write)

- username and password → `demo` / `demo` (raw and URL-encoded variants);
- panel host → `127.0.0.1` (origin keeps scheme and port);
- token-like query values (`token`, `access_token`, `api_key`, `apikey`, `auth`,
  `key`) → `<REDACTED>`;
- fail-safe: after writing, every output file is scanned for the raw username,
  password, host and origin. If any survived, the whole output directory is
  removed and the tool exits `4`. No value is printed.

`fixtures/real/` is git-ignored except its README; real captures are local
provider data and are never committed.

## 3. Equivalence contract (t30)

Suite: `app/port/server/tests/equivalence.php`.

- Input: a capture produced by `capture_fixtures.php` (`fixtures/real/` by
  default, or `--fixtures=DIR`).
- It starts the reference service on a free loopback port with the captured
  `panel.json`/`xmltv.xml`, `XTREAM_PUBLIC_URL` set to the capture's redacted
  public base, and replay TTL 0.
- It requests each captured endpoint with the same action/parameters and the
  captured fixture credentials, then compares the captured body with the replayed
  body.
- Normalization:
  - JSON: object key order irrelevant; numeric strings and numbers compare equal
    (`"1"` == `1`); float formatting canonical (`4.10` == `4.1`); `null`/bool/
    string types distinct; array vs object shape distinct; missing/extra key is a
    failure.
  - Dynamic fields: `server_info.timestamp_now`, `time_now` and `port` are
    origin/time artifacts and compare as presence-only markers (the t24 contract
    suite pins the served port to `XTREAM_PUBLIC_URL`).
  - M3U: structured comparison of header attributes, `#EXTINF` duration/
    attributes/name, and URLs with origin and credential segments normalized;
    query maps are order-independent; extra tags/entries/attributes fail.
  - XMLTV: canonical element tree (element name, sorted attributes, trimmed text,
    ordered children); malformed XML fails.
  - URL-valued M3U attributes (`url-tvg`, logo URLs) are compared by path/query,
    not by origin.
- Exit codes: `0` zero differences; `1` differences; `2` infrastructure/usage;
  `3` BLOCKED — no capture present, or `fixtures/real/panel.json` is marked
  synthetic (the suite refuses to treat synthetic data as real evidence).
- `--self-test` runs the normalizer cases (JSON key order/type/float/dynamic
  fields, missing/extra keys, bool vs int, array vs object, M3U attribute/origin
  normalization, XMLTV normalization) without any capture; exit 0 only when all
  self-test cases behave as expected.

The BLOCKED message names the missing `OTT_XTREAM_*` variables and the exact
capture command; it is never a fabricated pass.

## 4. EPG proxy (t31)

Implementation: `src/EpgProxy.php` (source modes, fetch, validation, stale
marking), `src/HttpCache.php` (TTL disk cache), `src/UserLock.php` (per-user
flock), `src/EpgDocument.php` (body + cache/error state + headers), wired into
`public/xmltv.php` through `src/Router.php`.

### Source modes

- `XTREAM_EPG_URL` **unset** — the local XMLTV fixture is served through the
  legacy string cache exactly as in t24. `XTREAM_XMLTV_FIXTURE` is honoured when
  set (including a deliberately invalid/missing test fixture); otherwise the
  XMLTV file next to the active panel fixture is used. This is the mode used by
  the offline contract and equivalence suites.
- `XTREAM_EPG_URL` **set** — `xmltv.php` fetches the remote document through curl
  with a bounded timeout, validates it, stores it in the TTL disk cache and serves
  fresh cache without contacting the upstream again.

### Cache

- Directory: `app/port/server/cache/`, git-ignored by its own
  `app/port/server/cache/.gitignore` (`*` plus `!.gitignore`, so only that file
  is tracked). Overrides: `XTREAM_EPG_CACHE_DIR`, then the legacy
  `XTREAM_CACHE_DIR`.
- Files: `xmltv-<40 hex>.xml` (body) and `xmltv-<40 hex>.meta.json` (metadata:
  schema, key, fetched_at, expires_at, bytes, sha256, http_status, content_type).
- Cache key = SHA-256 of the upstream URL + username. **No username, password,
  URL or upstream host appears in a file name or in the metadata.**
- Freshness is computed from `fetched_at` and the *current*
  `XTREAM_EPG_CACHE_TTL` (default 300 s). `0` means "always refetch"; the previous
  body remains available as a stale candidate.
- Writes are atomic (body first, metadata last); a reader only sees an entry when
  the metadata exists and the byte count matches. TTL/format changes simply cause
  a miss.

### Per-user concurrency (max_connections=1)

- A per-user `flock` file (`epg-user-<64 hex>.lock`, hashed scope) is acquired
  before any upstream request and held across the cache recheck, the fetch and the
  cache store.
- A simultaneous second request waits at most `XTREAM_EPG_LOCK_WAIT_MS`
  (default 1500 ms). If it gets the lock, it rechecks the cache and serves the
  freshly stored document (`HIT`) without a second upstream request. If the lock
  is still held, it returns an explicit `busy` error.
- The upstream is therefore never asked for two EPG connections at once for the
  same user.

### Stale policy

- `XTREAM_EPG_STALE_MODE=off` (default): an upstream failure is an error.
- `XTREAM_EPG_STALE_MODE=on-error`: if a cached document exists and its age is at
  most `XTREAM_EPG_STALE_MAX_AGE` (default 604800 s = 7 days), it is served with
  `X-EPG-Cache: STALE`, `X-EPG-Stale: 1`, `X-EPG-Stale-Reason: <code>` and an XML
  comment `epg-proxy: stale cache served` inserted after the XML declaration.
- A stale document is never silently presented as fresh.

### Failures are explicit (HTTP stays 200)

The t24 "always HTTP 200" rule is preserved. On an upstream failure the body is an
explicit error document whose root is **`<epg-proxy-error>`** (never `<tv>`), with
`X-EPG-Cache: ERROR` and `X-EPG-Error: <code>`:

| code | meaning |
| --- | --- |
| `upstream_timeout` | curl timeout / timed out |
| `upstream_http_4xx` / `upstream_http_5xx` | upstream HTTP error |
| `upstream_http_3xx` | redirect left after the redirect limit |
| `upstream_unreachable` | connect/DNS failure |
| `upstream_transport_error` | other curl failure |
| `upstream_too_large` | response exceeded `XTREAM_EPG_MAX_BYTES` |
| `malformed_xml` | body is not well-formed XML |
| `unexpected_root` | well-formed XML but root is not `<tv>` |
| `empty_response` | empty body or `<tv>` with no `<channel>` (the silent-empty trap) |
| `busy` | per-user lock not acquired within the bounded wait |
| `bad_config` | `XTREAM_EPG_URL` is not an http(s) URL |
| `cache_error` | cache/lock directory not readable/writable |
| `internal_error` | unexpected exception (Router fallback) |

Authentication failure keeps the t24 behaviour: HTTP 200 with the empty `<tv/>`
body and `X-EPG-Cache: AUTH_FAILURE` (no upstream request).

`get_short_epg` and `get_simple_data_table` remain fixture-backed for now; they are
not proxied and are documented as such (no upstream connection is opened for them).

### Configuration

| variable | default | meaning |
| --- | --- | --- |
| `XTREAM_EPG_URL` | unset | remote XMLTV URL; unset = fixture mode |
| `XTREAM_EPG_CACHE_DIR` | `server/cache` | EPG cache directory (git-ignored) |
| `XTREAM_EPG_CACHE_TTL` | `300` | freshness TTL seconds; `0` = always refetch |
| `XTREAM_EPG_STALE_MODE` | `off` | `off` or `on-error` |
| `XTREAM_EPG_STALE_MAX_AGE` | `604800` | max age of a stale document that may be served |
| `XTREAM_EPG_LOCK_WAIT_MS` | `1500` | bounded wait before `busy` |
| `XTREAM_EPG_TIMEOUT` | `20` | upstream timeout seconds (fractions allowed) |
| `XTREAM_EPG_MAX_BYTES` | `33554432` | per-response byte cap |
| `XTREAM_EPG_INSECURE` | `0` | `1` disables TLS verification (self-signed panel only) |
| `XTREAM_EPG_USER_AGENT` | `UHDXtreme-epg-proxy/1` | upstream User-Agent |

### Tests

`php app/port/server/tests/epg_proxy.php` — 15 local, offline tests. It spawns a
PHP built-in upstream whose behaviour is file-controlled (ok/500/404/malformed/
empty, delay, hit counter) and covers: fixture mode unchanged; remote MISS→HIT
without refetch; TTL expiry; 404/500; timeout; malformed XML; empty `<tv/>`;
oversized response; stale off/on-error with mark; cache names/metadata free of
credentials/URL/host; per-user concurrency (busy + serialization with a slow
upstream, upstream hit exactly once); and `xmltv.php` wiring (MISS/HIT headers,
explicit error document, t24 auth-failure body). No external network dependency.

## 5. Optional metadata/EPG sidecar (t53)

New opt-in endpoint: `public/metadata.php`. It uses the **same** fixture
authentication as the panel (`username`/`password`) and is **off by default**
(`XTREAM_METADATA_ENABLED=1` to enable). It does not modify `player_api.php`,
`get.php`, `xmltv.php`, `panel_api.php` or any Xtream response shape.

Source: the XMLTV document already resolved by `EpgProxy` (`XTREAM_EPG_URL`
remote mode or the local fixture). TMDB/TVDB/Gracenote are documented as a future
extension that would need a key and a new client; they are **not implemented**
here and no key is read.

### JSON schema

```json
{
  "generated_at": "2026-12-10T06:30:00+00:00",
  "channels": {
    "1001": {
      "epg_id": "npo1.nl",
      "logo": "https://icons.example.invalid/live/npo1.png",
      "category": "NL┃ NEDERLAND 4K ULTRA",
      "current": {"title": "Synthetic Morning News", "start": "2026-12-10T06:00:00+00:00", "end": "2026-12-10T07:00:00+00:00", "description": "Synthetic breakfast bulletin for contract tests."},
      "next": {"title": "Synthetic Sports Block", "start": "2026-12-10T18:00:00+00:00", "end": "2026-12-10T20:00:00+00:00", "description": "Synthetic sports roundup for contract tests."},
      "duplicate_group": null
    }
  },
  "stats": {"streams": 4, "mapped_epg": 4, "with_current": 1, "with_next": 3, "duplicate_groups": 0, "duplicate_streams": 0, "xmltv_channels": 3, "xmltv_programmes": 4}
}
```

- `channels` is keyed by the live `stream_id` (string); only live streams are
  indexed.
- `epg_id`: XMLTV channel id when the stream's `epg_channel_id` matches it, or a
  unique normalized-name match; otherwise the stream's declared
  `epg_channel_id`; otherwise `null`.
- `logo`: `stream_icon` first, XMLTV `<icon src>` as fallback, else `null`.
- `category`: category name from `get_live_categories`, else `null`.
- `current` / `next`: XMLTV programmes around `generated_at` with
  `title`, `start`/`end` (ISO 8601 UTC) and `description`; `null` when there is
  no matching channel/programme.
- `duplicate_group`: `dup-<12 hex>` shared by streams whose normalized core name
  is equal when the group has at least two members; `null` for unique names.
  The group id is stable for the same name.
- `stats`: exact counters (`streams`, `mapped_epg`, `with_current`, `with_next`,
  `duplicate_groups`, `duplicate_streams`, `xmltv_channels`,
  `xmltv_programmes`).

### Name normalization (matching/dedupe only, no model ceilings)

- Unicode lowercase; common Latin accents transliterated; any non-alphanumeric
  run (including `┃`, `|`, `-`, `.`, `_`, `/`) becomes a space.
- `coreName()` additionally drops quality/format tokens (`HD`, `SD`, `FHD`,
  `UHD`, `4K`, `8K`, `1080p`, `2160p`, `720p`, `480p`, `HEVC`, `H265`, `H264`,
  `AVC`) so e.g. "Canal Pérdido HD" and "CANAL PERDIDO 4K" share a duplicate
  group.
- XMLTV matching tries: exact normalized name, exact core name, then a unique
  suffix match of 2–4 core tokens (this tolerates country prefixes such as
  "NL┃ NPO 1 4K ULTRA" vs "NPO 1 4K ULTRA"). Ambiguous matches stay unmatched.
- This is content-name normalization only. No device model, resolution ceiling or
  codec ceiling is inferred here.

### Endpoint behaviour (HTTP stays 200, JSON errors)

| condition | response |
| --- | --- |
| flag off (default) | `{"error":"metadata_disabled"}` |
| bad/missing credentials | `{"error":"unauthorized"}` |
| XMLTV missing/invalid/EPG error | `{"error":"epg_unavailable","epg_error":"<code>"}` |
| unexpected internal error | `{"error":"metadata_failed"}` |
| success | schema above |

Same authentication as the panel; no new auth mechanism, no credentials in logs
or in the response, and `player_api.php` keeps working when the XMLTV fixture is
invalid (covered by tests).

### Tests

`php app/port/server/tests/metadata.php` — 12 offline tests: mapping by
`epg_channel_id`; mapping by normalized name with country prefix and XMLTV icon
fallback; current/next at a deterministic time; dedupe; normalization;
invalid/empty/missing XMLTV; flag off; flag on schema; unauthorized; invalid or
missing fixture does not break `player_api`. Added to `tools/test.ps1`.

## 6. Orchestration

`app/port/server/tools/test.ps1` runs:

1. `tests/contract.php` (synthetic contract suite)
2. `tests/equivalence.php --self-test` (normalizer)
3. `tools/capture_fixtures.php --self-test` (redaction)
4. `tests/metadata.php` (optional metadata sidecar)
5. `tools/capture_fixtures.php` when `OTT_XTREAM_*` is set and the capture is
   absent or `-Recapture` was passed
6. `tests/equivalence.php` (real-panel equivalence)

Exit codes: `0` green; `1` contract/normalizer/metadata/equivalence failure; `2`
tooling; `3` BLOCKED (no real capture). It never prints credentials.

## 7. Current status (this checkout)

- Contract suite: **PASS** — `php app/port/server/tests/contract.php` →
  TAP `1..25`, 25/25, exit 0 (fixture mode, unchanged by t31/t53).
- EPG proxy suite: **PASS** — `php app/port/server/tests/epg_proxy.php` →
  TAP `1..15`, 15/15, exit 0 (local fixture HTTP server only; no external network).
- Metadata sidecar suite: **PASS** — `php app/port/server/tests/metadata.php` →
  TAP `1..12`, 12/12, exit 0. The endpoint is opt-in
  (`XTREAM_METADATA_ENABLED=1`) and disabled by default; it does not alter any
  Xtream response.
- Normalizer self-test: **PASS** — 12/12, exit 0.
- Capture redaction self-test: **PASS** — 7/7, exit 0.
- Real-panel EPG upstream: **NOT RUN** — `XTREAM_EPG_URL` is not set in this
  environment, so the remote EPG path was exercised only against the local fixture
  HTTP server. The proxy is available and tested; pointing it at the real panel
  remains a real-panel task (no credential claim is made here).
- Real-panel capture: **NOT RUN** — `OTT_XTREAM_URL`, `OTT_XTREAM_USER` and
  `OTT_XTREAM_PASS` are not set in this environment and no capture exists under
  `fixtures/real/` (only its README). `tools/capture_fixtures.php` correctly exits
  `2` with the BLOCKED message.
- Real-panel equivalence: **BLOCKED** — `php app/port/server/tests/equivalence.php`
  exits `3` with the exact capture command.
- Tool plumbing was exercised end-to-end against the *synthetic* contract server
  (capture → fixture → equivalence): 19/19 endpoints, 0 differences, exit 0. That
  validates the capture/normalizer/runner mechanics only; it is **not**
  real-panel evidence and is not reported as such. The t30 0-diff result is
  unchanged by the metadata sidecar (the sidecar is a separate endpoint).
- The EPG cache directory `server/cache/` is created on demand, is git-ignored and
  contains only hashed file names (verified by the cache no-secrets test).
- No real-panel credentials, host or token are committed; the capture redaction
  contract and the secret-scan test in the contract suite enforce this.

Exact command to unblock:

```powershell
$env:OTT_XTREAM_URL='http://<panel-host>:<port>'
$env:OTT_XTREAM_USER='<panel-user>'
$env:OTT_XTREAM_PASS='<panel-pass>'
php app/port/server/tools/capture_fixtures.php
php app/port/server/tests/equivalence.php
```

## 8. Known limits

- The real-panel run has not happened here; a real capture can surface genuine
  diffs (for example a panel-specific M3U tag or an extra attribute). The suite
  fails on those by design; fixing them is a follow-up, not a normalization
  exemption.
- `panel_api.php` is a captured-dump replay, not a live V2 composer.
- The EPG proxy's remote mode was tested against a local fixture HTTP server, not
  against the real panel; a real `XTREAM_EPG_URL` run is still pending credentials.
- `get_short_epg` / `get_simple_data_table` are not proxied (fixture-backed); only
  `xmltv.php` uses the remote EPG path and its per-user lock.
- The metadata sidecar indexes **live streams only** and uses **XMLTV only**;
  TMDB/TVDB/Gracenote are a documented future extension requiring a key, not
  implemented, and no key is read. Name matching is heuristic: ambiguous
  normalized names stay unmatched. It is recomputed per request and, when
  `XTREAM_EPG_URL` is remote, may trigger the same EPG fetch/cache path as
  `xmltv.php` (no separate metadata cache).
- Capturing one `get_series_info` per series is required for playlist
  equivalence and can take a while on panels with many series.
- Large XMLTV/playlist bodies need a raised `--max-bytes` / `XTREAM_EPG_MAX_BYTES`
  and PHP memory limit.
- PHP's built-in server is single-request and is only used by tests/local
  development, never as a production server.
