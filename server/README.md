# Xtream-compatible panel (PHP 8.4, stdlib only)

A small, dependency-free PHP service that implements the Xtream Codes surface the
Android port needs — `player_api.php`, `panel_api.php`, `get.php` and
`xmltv.php` — backed by **synthetic fixtures**. It is the local reference panel
for contract tests and for the Android client.

The t30 layer adds a real-panel **capture** tool and a **0-diff equivalence**
suite: capture the real panel once (serially, redacted, from environment
credentials), replay this service against the capture, and require zero
structural/type differences. The committed synthetic fixtures stay the baseline;
real captures live in the git-ignored `fixtures/real/` directory.

- The status contract is `always HTTP 200`: a failed login is a JSON body, not a
  401. Unknown actions and bad parameters are empty bodies, not 404/400. Xtream
  clients branch on the body, so the status must stay 200 on every path.
- **No Composer, no Docker, no framework.** Plain PHP 8.4 with JSON, SimpleXML
  and libxml (already verified by `app/port/tools/php/check_env.ps1`).
- **Network only when explicitly configured.** With `XTREAM_EPG_URL` unset the
  EPG path serves the synthetic XMLTV fixture and caches it on disk; set it to
  proxy the real panel's XMLTV through the t31 TTL cache + per-user
  `max_connections=1` lock. Only the capture tool and the opt-in metadata sidecar
  use the panel/EPG paths. See `app/port/docs/PHP.md`.
- **Optional metadata sidecar (t53).** `metadata.php` is off by default
  (`XTREAM_METADATA_ENABLED=1`), uses the same username/password auth and returns
  `{generated_at, channels, stats}` without changing any Xtream response.
- **No secrets.** The only committed account is the synthetic `demo` / `demo` from
  `fixtures/panel.json`. The capture tool redacts credentials, host and tokens
  before writing and fail-closes (deletes output) if a raw value survives; the
  contract and equivalence suites fail if a real-panel value appears under
  `server/`.

## Runtime

Installed and verified on this host (see `app/port/tools/php/check_env.ps1`):

| item | value |
| --- | --- |
| PHP | `8.4.28` CLI, x64, ZTS, Visual C++ 2022 |
| `php -v` | `PHP 8.4.28 (cli) (built: Nov 18 2026 00:57:03) (ZTS Visual C++ 2022 x64)` |
| php.exe | `C:\Users\HFRC\AppData\Local\Microsoft\WinGet\Packages\PHP.PHP.8.4_Microsoft.Winget.Source_8wekyb3d8bbwe\php.exe` (host-specific; `check_env.ps1` locates it) |
| Extensions needed | `json`, `simplexml`, `libxml`, `dom` (tests) — plus `curl`, `mbstring`, `openssl` already required by the toolchain check |
| Not needed | Composer, Docker, nginx/Apache |

## Layout

```
server/
  public/player_api.php      account/server dump + action dispatch
  public/panel_api.php       V2 dump replay (capture-only; [] for synthetic)
  public/get.php             M3U playlist (m3u / m3u_plus, ts / m3u8)
  public/xmltv.php           XMLTV EPG
  public/metadata.php        opt-in metadata/EPG sidecar (same auth; off by default)
  src/bootstrap.php          error policy + tiny XtreamCompat autoloader
  src/Router.php             endpoint handlers, always-200 guard rails
  src/PlayerApi.php          user_info/server_info/actions response builder
  src/PlaylistBuilder.php    M3U with complete #EXTINF attributes
  src/EpgProxy.php           EPG source modes: fixture or remote XMLTV + cache
  src/EpgDocument.php        EPG body + cache/error state + response headers
  src/HttpCache.php          TTL disk cache (hashed keys, atomic writes)
  src/UserLock.php           per-user flock honouring max_connections=1
  src/MetadataIndex.php      metadata/EPG index, normalization and dedupe
  src/Cache.php              legacy string cache for fixture mode
  src/Fixtures.php           fixture snapshot access + credential check
  src/Contract.php           exact field lists and playback URL templates
  src/Config.php             environment-backed configuration
  src/Response.php           JSON/XML/M3U responses pinned to HTTP 200
  cache/                     EPG XMLTV cache + locks (runtime, git-ignored)
  fixtures/panel.json        SYNTHETIC panel snapshot (committed baseline)
  fixtures/xmltv.xml         SYNTHETIC XMLTV document
  fixtures/README.md         fixture schema + real-capture replacement rules
  fixtures/real/README.md    real-capture drop zone (only the README is tracked)
  tools/capture_fixtures.php serial, env-only, redacted real-panel capture
  tools/test.ps1             orchestration: contract + normalizer + metadata + capture/equivalence
  tests/contract.php         standalone contract runner (no Composer/Docker)
  tests/epg_proxy.php        EPG proxy tests (local fixture upstream, no external network)
  tests/metadata.php         optional metadata sidecar tests
  tests/equivalence.php      real-panel 0-diff replay suite + normalizer self-test
  scripts/test.ps1           Windows wrapper for the contract runner
  .env.example               documented environment variables (no secrets)
```

## Run it

From `app/port/server`:

```
php -S 127.0.0.1:8080 -t public
```

The built-in server handles one request at a time; that is enough for contract
tests and local client development, and it is not a production server. Bind
`127.0.0.1` only: the panel is local test code, not a public service.

When the port or host differ, set the base URL so `server_info` and every URL in
the responses point where the client actually calls:

```
XTREAM_PUBLIC_URL=http://127.0.0.1:8080 php -S 127.0.0.1:8080 -t public
```

On a device (once ADB is physically available) `adb reverse tcp:8080 tcp:8080`
keeps the listener on loopback and lets the device use
`http://127.0.0.1:8080`.

### Environment variables

`.env.example` documents every variable. The server does not parse `.env`; export
the values in the shell. Summary:

| variable | default | meaning |
| --- | --- | --- |
| `XTREAM_PUBLIC_URL` | `http://127.0.0.1:8080` | base used in `server_info` and all URLs |
| `XTREAM_FIXTURES` | `fixtures/panel.json` | synthetic panel snapshot |
| `XTREAM_XMLTV_FIXTURE` | `fixtures/xmltv.xml` | XMLTV fixture (explicit override honoured) |
| `XTREAM_EPG_URL` | unset | remote XMLTV URL for the EPG proxy; unset = fixture mode |
| `XTREAM_METADATA_ENABLED` | `0` | opt-in `metadata.php` metadata/EPG sidecar |
| `XTREAM_CACHE_DIR` | `var/cache` | EPG cache directory (git-ignored) |
| `XTREAM_EPG_CACHE_TTL` | `300` | EPG cache seconds; `0` disables |
| `XTREAM_HTTPS_PORT` | `25463` | `server_info.https_port` |
| `XTREAM_RTMP_PORT` | `25462` | `server_info.rtmp_port` |
| `XTREAM_TIMEZONE` | `Europe/Amsterdam` | `server_info.timezone` / `time_now` |

## Endpoints

All endpoints accept credentials as query parameters or form fields and **always
answer HTTP 200**.

### `player_api.php`

| request | response |
| --- | --- |
| `?username=demo&password=demo` | `{"user_info":{...},"server_info":{...}}` |
| `?username=demo&password=wrong` | `{"user_info":{"auth":0}}` (exactly, no server_info) |
| `&action=get_live_categories` | array of `{category_id, category_name, parent_id}` |
| `&action=get_live_streams[&category_id=]` | array of live streams (12 fields) |
| `&action=get_vod_categories` | array of VOD categories |
| `&action=get_vod_streams[&category_id=]` | array of movies |
| `&action=get_vod_info&vod_id=2001` | `{info, movie_data}` |
| `&action=get_series_categories` | array of series categories |
| `&action=get_series[&category_id=]` | array of series |
| `&action=get_series_info&series_id=3001` | `{seasons, info, episodes}` |
| `&action=get_short_epg&stream_id=1001[&limit=]` | `{"epg_listings":[...]}`, base64 titles/descriptions |
| `&action=get_simple_data_table&stream_id=1001` | `{"epg_listings":[...]}` |
| unknown action | `[]` |

### `get.php`

| request | response |
| --- | --- |
| `?username=demo&password=demo&type=m3u_plus&output=ts` | M3U with full `#EXTINF` attributes, live URLs `.ts` |
| `...&type=m3u_plus&output=m3u8` | same with live URLs `.m3u8` |
| `...&type=m3u` | plain `#EXTINF:-1,Name` entries |
| bad credentials | HTTP 200 with an empty `#EXTM3U` playlist |

### `xmltv.php`

`?username=demo&password=demo` returns a well-formed XMLTV document (three
synthetic channels, four programmes). Bad credentials return HTTP 200 with a
well-formed empty `<tv/>`.

### `panel_api.php`

V2 single-dump endpoint, replayed from a real-panel capture: with a capture
installed (`fixtures/real/`) it returns the captured `actions.panel_api` body
after authentication; with the committed synthetic fixture it returns `[]`
(HTTP 200). The t30 capture records the real dump and the equivalence suite
compares it against this endpoint.

### `metadata.php`

Opt-in metadata/EPG sidecar (t53), **disabled by default**
(`XTREAM_METADATA_ENABLED=1` to enable). Same `username`/`password`
authentication; it does not modify any Xtream endpoint or response.

`?username=demo&password=demo` returns
`{generated_at, channels:{stream_id:{epg_id,logo,category,current,next,duplicate_group}}, stats}`.
`channels` covers live streams only; `current`/`next` are
`{title,start,end,description}` from XMLTV or `null`. XMLTV is the only source
now; TMDB/TVDB/Gracenote are documented future extensions requiring a key and are
not implemented. Off → `{"error":"metadata_disabled"}`; bad credentials →
`{"error":"unauthorized"}`; missing/invalid XMLTV →
`{"error":"epg_unavailable","epg_error":"..."}`. Full schema, normalization and
dedupe rules are in `app/port/docs/PHP.md` §5.

## Exact contract notes

- `user_info` field set: `username`, `password`, `message`, `auth`, `status`,
  `exp_date`, `is_trial`, `active_cons`, `created_at`, `max_connections`,
  `allowed_output_formats`. `auth` is an int; **`exp_date`, `max_connections`,
  `active_cons` and `created_at` are strings**, exactly as Xtream panels emit them.
- `server_info` field set: `url`, `port`, `https_port`, `rtmp_port`,
  `server_protocol`, `timezone`, `timestamp_now`, `time_now`, `process`.
  Port fields are strings, `timestamp_now` is an int, `process` is `true`.
- Categories: exactly `{category_id, category_name, parent_id}` with
  `parent_id` **int 0**; `category_id` and `category_name` are strings; the `┃`
  separator (U+2503) is preserved in names and in the raw JSON body.
- Live streams: exactly `{num, name, stream_type, stream_id, stream_icon,
  epg_channel_id, added, category_id, custom_sid, tv_archive, direct_source,
  tv_archive_duration}`; `num`, `stream_id`, `tv_archive` and
  `tv_archive_duration` are ints; `added` and `category_id` are strings.
- Playback URL templates:
  - live `/live/{user}/{pass}/{id}.ts` or `.m3u8`
  - movie `/movie/{user}/{pass}/{id}.{container_extension}`
  - series `/series/{user}/{pass}/{id}.{container_extension}`
  - catch-up `/streaming/timeshift.php?username=&password=&stream=&start=&duration=`
- M3U `#EXTINF` attributes for `m3u_plus`: `tvg-id`, `tvg-name`, `tvg-logo`,
  `group-title`, duration `-1`, then `,Name`.
- XMLTV: XML declaration, `<tv>` root, `<channel id>` + `<display-name>`,
  `<programme start="YYYYMMDDHHMMSS +ZZZZ" stop="..." channel="...">` with a title.

## Test it

### Synthetic contract suite (always runnable)

```
php app/port/server/tests/contract.php
```

or, on Windows:

```
pwsh app/port/server/scripts/test.ps1
```

The runner starts the PHP built-in server on a free loopback port with the
synthetic fixtures and asserts, over real HTTP: status 200 on every path; the
exact `{"user_info":{"auth":0}}` body for bad credentials; exact key sets and
string/int types for `user_info`, `server_info`, categories and live streams; the
`┃` separator; playback URL templates including `streaming/timeshift.php`;
XMLTV well-formedness; complete M3U `#EXTINF` attributes and URL counts;
cache semantics; the synthetic fixture marker; and that no real-panel value is
committed. It exits 0 only when every assertion passes.

### Optional metadata sidecar tests

```
php app/port/server/tests/metadata.php
```

12 offline tests: mapping by `epg_channel_id` and by normalized name with XMLTV
icon fallback, current/next, dedupe by normalized name, normalization,
invalid/empty/missing XMLTV, flag off, enabled schema, unauthorized, and
`player_api` still working with an invalid/missing XMLTV fixture.

### Real-panel capture (environment credentials only, serial)

The capture tool reads `OTT_XTREAM_URL`, `OTT_XTREAM_USER` and `OTT_XTREAM_PASS`
from the environment, captures serially (`max_connections=1`) and writes only
redacted bodies under `fixtures/real/` (git-ignored):

```powershell
$env:OTT_XTREAM_URL='http://<panel-host>:<port>'
$env:OTT_XTREAM_USER='<panel-user>'
$env:OTT_XTREAM_PASS='<panel-pass>'
php app/port/server/tools/capture_fixtures.php
```

Captured endpoints: `player_api.php` login; `get_live_categories`,
`get_live_streams` (with and without `category_id`), `get_vod_categories`,
`get_vod_streams` (with and without `category_id`), `get_series` (with and
without `category_id`), `get_series_categories`, one `get_series_info` per series
needed for the playlist, `get_vod_info`, `get_short_epg`, `get_simple_data_table`,
`panel_api.php`, `get.php` (`ts` and `m3u8`) and `xmltv.php`.

Redaction before writing: username/password → `demo`/`demo`, panel host →
`127.0.0.1`, token-like query values → `<REDACTED>`; a fail-safe scan deletes the
whole output if any raw value survived. The tool records capture timestamp,
endpoint, status, bytes and SHA-256 per response in `fixtures/real/manifest.json`;
it never prints a credential or a response body.
`php app/port/server/tools/capture_fixtures.php --self-test` runs the redaction
self-test with no network and no credentials (7 checks).

### Real-panel equivalence (0 structural/type differences)

```powershell
php app/port/server/tests/equivalence.php
```

The suite replays this service against the capture and normalizes key order,
numeric-vs-string types, float formatting, URL origins/credential segments and
the dynamic `server_info` timestamp/port fields. Missing/extra keys,
array-vs-object shape changes and value/type changes fail. It exits 0 only with
zero differences; no capture present is an explicit **BLOCKED** (exit 3) that
names the missing `OTT_XTREAM_*` variables and the exact capture command above.
`php app/port/server/tests/equivalence.php --self-test` runs the normalizer
self-tests without a capture.

### Orchestration

```
pwsh app/port/server/tools/test.ps1
```

Runs the contract suite, the normalizer self-test, the metadata sidecar tests, the
capture redaction self-test, the capture (when `OTT_XTREAM_*` is set and
`-SkipCapture` is not) and the equivalence suite. With no credentials/capture it
ends BLOCKED (exit 3), never a fabricated pass.

## Fixtures: synthetic vs real

`fixtures/panel.json` and `fixtures/xmltv.xml` are hand-authored **synthetic**
data (account `demo` / `demo`, icons under the reserved `.invalid` TLD) and are
the committed baseline. Real-panel captures are written to `fixtures/real/`
(git-ignored except its README), marked `synthetic: false`, and are local-only
provider data; the equivalence suite refuses to treat synthetic data in that
directory as real evidence. See `fixtures/README.md` and
`fixtures/real/README.md`.

## License / provenance

Original code written for this project; no third-party PHP libraries are bundled.
