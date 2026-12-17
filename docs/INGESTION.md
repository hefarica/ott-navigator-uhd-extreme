# App ingestion: Xtream / M3U / XMLTV and the base-URL switch

This document covers the `:core:net` ingestion layer and the app's **Live / EPG** tab. The
reference panel is the dependency-free PHP service in [`app/port/server`](../server/README.md)
with the synthetic fixtures from t24. A real panel is the same client with another base URL.

## 1. Endpoints and models

| Endpoint | Method | Model |
|---|---|---|
| `player_api.php?username&password` | `XtreamClient.login()` | `XtreamAccount(userInfo, serverInfo)` |
| `player_api.php?...&action=get_live_categories` | `liveCategories()` | `List<XtreamCategory>` |
| `player_api.php?...&action=get_live_streams[&category_id]` | `liveStreams(categoryId?)` | `List<XtreamLiveStream>` |
| `player_api.php?...&action=get_short_epg&stream_id[&limit]` | `shortEpg(streamId, limit)` | `EpgList` |
| `player_api.php?...&action=get_simple_data_table&stream_id[&limit]` | `simpleDataTable(streamId, limit)` | `EpgList` |
| `panel_api.php?username&password` | `panelApi()` | generic `JsonValue` (the real shape varies) |
| `get.php?...&type=m3u_plus&output=ts\|m3u8` | `playlist(type, output)` | `M3uPlaylist` |
| `xmltv.php?username&password` | `xmltv()` | `XmltvDocument` |
| `metadata.php?username&password` (optional, t53) | `MetadataClient.fetch()` | tolerant `MetadataDocument` (null on any failure) |
| `/live/u/p/id.ts\|m3u8` | `livePlaybackUrl(stream)` | URL string |
| `/streaming/timeshift.php?username&password&stream&start&duration` | `catchUpUrl(stream, listing)` | URL string |

Wire types are the Xtream ones, not convenient ones (mirrors `server/src/Contract.php`):

- `user_info`: `auth` is an **int**; `exp_date`, `max_connections`, `active_cons`, `created_at`
  are **strings** (also `is_trial`).
- `server_info`: `port`, `https_port`, `rtmp_port` are **strings**; `timestamp_now` is an int;
  `process` is a boolean.
- categories: `category_id` is a string, `parent_id` an **int** (0), names keep the `┃`
  separator unchanged.
- live streams: `stream_id`, `num`, `tv_archive`, `tv_archive_duration` are ints; `added` and
  `category_id` are strings.
- EPG listings: the panel returns the title/description **base64-encoded**; the client decodes
  them and keeps `start`/`end`/`start_timestamp`/`stop_timestamp` as raw strings.

Strictness: every model parser calls `requireExactKeys` and typed accessors. A missing field, an
extra field or a wrong type throws `IngestException` with a stable code
(`missing_field`, `extra_field`, `wrong_type`, `base64_invalid`, `json_invalid`, `xml_invalid`,
`playlist_invalid`, `auth_failed`, `http_status`, `transport`, `invalid_base_url`) and an inline
message the app renders. Silent defaults never happen.

## 2. Parsers and URL builders

- `Json` — small strict JSON parser (pure Kotlin; `org.json` is not usable in JVM tests and
  `java.util.Base64` needs API 26). Rejects duplicate keys, trailing commas/content and malformed
  numbers.
- `Base64Codec` — strict standard base64 (invalid characters, length or padding bits fail).
- `M3uParser` — requires `#EXTM3U`, a URL per `#EXTINF`, unescapes the PHP `PlaylistBuilder`
  entities; `tvg-id`/`tvg-name`/`tvg-logo`/`group-title` stay in `attributes`.
- `XmltvParser` — DTD/external entities disabled, root must be `<tv>`, at least one `<channel>`;
  start/stop are kept raw and parsed to epoch only when an explicit UTC offset is present.
- `XtreamUrls` — mirrors `Contract.php` with PHP `rawurlencode` semantics (`%20`, not `+`), and
  converts an EPG start (`2026-12-10 06:00:00`) to the documented timeshift form
  (`2026-12-10:06-00`).

## 3. Base-URL switch (no code change)

`XtreamCredentials(baseUrl, username, password)` is the only panel-specific value. The Live/EPG tab
lets the user edit **Base URL** (with presets) plus user/password and press **Save & connect**;
the same client then talks to the PHP fixture server or a real Xtream panel. Presets:

| Preset | URL | Use |
|---|---|---|
| PHP · adb reverse | `http://127.0.0.1:8080` | device over USB with `adb reverse tcp:8080 tcp:8080` |
| PHP · emulator | `http://10.0.2.2:8080` | Android emulator |
| PHP · LAN | `http://192.168.1.3:8080` | device on the same Wi-Fi as the harness PC (debug cleartext host) |

Start the panel with `php -S 0.0.0.0:8080 -t server/public` (or loopback + `adb reverse`).
Credentials are stored with `EncryptedSharedPreferences` on API 23+ (AES-256-GCM/SIV, Android
Keystore); API 21-22 falls back to a private file and the screen shows a visible **ENCRYPTION
UNAVAILABLE** flag. Credentials are only written after a successful login, never hardcoded, and
never logged: the HTTP layer logs no URL (the Xtream GET style carries the password in the query)
and error messages reduce failures to a status code/code.

## 4. App behaviour

- **Login/lists**: connect loads `user_info` + `server_info`, the live categories and all live
  streams in one worker pass; selecting a category reloads its streams.
- **EPG**: selecting a channel loads its `get_short_epg`; the EPG pane shows the decoded title,
  raw start/end and description.
- **Catch-up**: the Catch-up button appears only for a channel with `tv_archive=1` and
  `tv_archive_duration>0`; it builds the documented timeshift URL with the stream's own duration
  and plays it through the existing player: `IngestionPlayerEngine` is a `:core:player`
  `PlayerEngine` adapter over the single t7/t23 `PlaybackController` (Media3 + QoE), so no second
  engine or player is created. Its `prepare()` delegates to the existing `playUrl` path; attach,
  seek, shader-chain and release are documented no-ops because the PlayerView/service already own
  that state in this slice.
- **Errors/loading/empty**: inline text only, no dialogs. A failed login shows the code and
  message; an empty panel/category/filter shows an explicit empty state; every network call runs
  on a worker thread and republishes one immutable `IngestUiState`.
- **Disconnect / Forget saved**: disconnect clears the session but keeps the entry fields;
  Forget clears the encrypted store and the password field.
- **Optional metadata sidecar (t54)**: when the panel serves `metadata.php`, the Live/EPG screen
  additionally shows logo/category/NOW/NEXT and offers a *Hide duplicates* toggle. It is fetched
  on a separate worker after the panel connection succeeds; a missing/disabled/unauthorized/failed
  endpoint leaves the screen exactly as before. See §7.

## 5. Verification

Commands (the shared AgentTeams workspace must serialize Gradle; see
`scripts/gradle_locked.ps1`):

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":core:net:testDebugUnitTest"
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug"
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:testBaseDebugUnitTest"
```

`:core:net:testDebugUnitTest` runs 77 pure JVM tests, including `PhpServerIntegrationTest`, which
starts the real `php -S 127.0.0.1:<free port> -t public` with the synthetic fixtures (temporary
EPG cache, `XTREAM_PUBLIC_URL` pinned to the port) and asserts the parsed models:
3 categories with `┃` and `parent_id` 0, 4 live streams (filter 101 → 2), EPG listings with decoded
titles and `start_timestamp` values, the 9-entry `m3u_plus` playlist, the 3-channel /
4-programme XMLTV, and the timeshift URL (`start=2026-12-10%3A06-00`, `duration=7`).
`:app:testBaseDebugUnitTest` runs 103 tests (metadata presentation/state, 401 token refresh, live
404 recovery policy and the previous suites).

## 6. Real-panel equivalence — BLOCKED

The real-panel step is **BLOCKED**: no real Xtream credentials or redacted real-panel captures are
available in this environment. The committed `server/fixtures/panel.json` is synthetic
(`demo`/`demo`), and `server/fixtures/real/` is empty by design. When a real panel is supplied:

1. capture it with the t30 tool (env-only credentials, serial, redacted):
   `php server/tools/capture_fixtures.php` (see `server/README.md`);
2. replay the server against the capture with `server/tests/equivalence.php` (0-diff);
3. point the app's Base URL at that server and repeat the lists/EPG/catch-up flow; the client
   models must be identical, because only the base URL changed.

No real-panel value is committed or claimed here.

## 7. Optional metadata/EPG sidecar in the app (t54)

The t53 PHP sidecar (`metadata.php`, opt-in `XTREAM_METADATA_ENABLED=1`) is consumed **optionally**.
The strict Xtream contract (`Models.kt`, `player_api.php`, `get.php`, `xmltv.php`) is unchanged.

### Flow

1. `IngestController.connect()` logs in and loads categories/streams exactly as before; the screen
   is published without waiting for metadata.
2. A separate daemon thread (`uhd-ingest-metadata`) calls `MetadataClient.fetch()` with a **short
   2 s connect/read timeout** and no retries. It only runs after a successful panel connection.
3. On success, a tolerant `MetadataDocument` is published into `IngestUiState.metadata`; the
   generation guard discards results from a previous connection after Connect/Disconnect/Forget.
4. On **any** failure — endpoint 404, network/timeout, `{"error":"metadata_disabled"}`,
   `{"error":"unauthorized"}`, malformed JSON, non-2xx — the client returns `null`, the state keeps
   `MetadataDocument.EMPTY`, and no `error`/`status`/`loading` field changes. There is no dialog,
   no log of the URL/credentials, and no effect on login, lists, EPG or playback.

### Tolerant model

`MetadataDocument` / `MetadataChannel` / `MetadataProgram` / `MetadataStats` are deliberately
loose: every field is optional; unknown keys are ignored; a null or wrongly typed optional field
becomes null/0; non-numeric stream keys and non-object channels are skipped. Only a malformed JSON
document, a non-object root, or a root with `error` yields no document. `stats` is parsed but not
rendered in this slice.

### UI behaviour

| situation | Live/EPG screen |
|---|---|
| no metadata (endpoint off/absent/error) | **exactly the pre-t54 screen**: channel rows, badges and short EPG unchanged; no logo slot, no duplicate toggle |
| metadata available | channel row shows a 32 px logo slot (image when the URL loads, `LOGO` placeholder otherwise), `metadata.category` when present, and `NOW`/`NEXT` titles; the EPG pane shows the same metadata summary above the short EPG |
| metadata with `duplicate_group` | a **Hide duplicates** toggle appears; it hides all but the first stream of each group for presentation only. `IngestUiState.streams` is never filtered, so live/catch-up playback keeps resolving by `streamId` |

`MetadataPresentation.visibleStreams()` is the only filtering point; `hiddenCount()` feeds the
badge. There is no model-name clamp or quality ceiling: metadata is presentation only.

### Limits

- `metadata.php` must be explicitly enabled on the PHP server (`XTREAM_METADATA_ENABLED=1`); the
  default disabled response is treated as "no metadata".
- `current`/`next` start/end are shown as the sidecar's raw strings; the app does not invent a
  timezone. `stats` is not shown.
- Logo loading is best-effort (1.5 s connect / 2.5 s read, redirects, no cache); the synthetic
  fixture logo host is intentionally invalid, so the fixture shows the `LOGO` placeholder. No new
  image library or GMS dependency was added.
- Duplicate grouping quality depends on the server normalizer (accents/separators/quality tokens);
  the app merely obeys `duplicate_group`.
- **Visual validation on a device is INDETERMINATE** until the Xiaomi returns online. The offline
  proof is the unit/build matrix in §5 plus the PHP sidecar tests (t53).

## 8. External JWT/HLS playlist and 401/403/404 resilience (t55)

OTT Navigator was asked to load an external `playlist.m3u8` protected by a bearer token. The app
now supports that as an **opt-in external source**, separate from Xtream.

### Configuration (encrypted, runtime only)

The Live/EPG panel form has an **External playlist** block:

| field | meaning |
|---|---|
| Playlist URL | absolute `http(s)` HLS URL; no host is compiled in |
| Headers | `Name: value; Name2: value2`; `Authorization: Bearer ...` is accepted, as are Referer/Cookie/custom headers |
| Token endpoint | optional generator/refresher URL; `{user_id}` placeholder or an appended `user_id` query |
| Token user id | optional value for the endpoint |

`IngestSettingsStore` persists these fields in the existing `EncryptedSharedPreferences` (AES-GCM/
SIV, Keystore master key; API 21-22 private-file fallback). There is no BuildConfig value, no
hardcoded host/token, and `ExternalPlaylistConfig.toString()`/`redactedHeaders()` replace
Authorization/Cookie/secret/token/key headers with `<redacted>`. The headers field is not prefilled
with the saved secret (blank keeps the encrypted saved headers).

### Header and token wiring

`AppGraph.setExternalPlaylist()` builds an `ExternalPlaylistSession`. The HLS URL plays through the
same single `PlaybackController`/`MediaSource` path as Xtream; `ResilientHttpEngine` reads
`headersProvider()` **on every attempt**, so the playlist request and every HLS segment request get
the headers (there is exactly one connection slot because `SingleConnectionLimiter` is unchanged).
`TokenProvider` fetches `token`/`access_token`/`jwt` plus `expiry`/`expires_at`/`expiresAt`/
`expires_in`, caches until 30 s before expiry, and exposes `refresh()`. On **401 or 403** the
engine calls the injected `onForbidden` hook; the hook refreshes the token and returns the same URL,
then the engine retries once with the new header. Without a token provider the hook is null and the
failure is explicit (`UNAUTHORIZED`/`FORBIDDEN`), never a silent loop. Token/URL values never reach
logs or error messages.

### 404 / gap jumping / corrupt manifest

Media3 1.8.1 exposes no public gap-jump or seek-to-live-edge-after-missing-fragment API. The app
therefore implements the only safe approximation: after the normal retry budget
(`Mechanics.Buffering.retry_times`) is exhausted and the error carries HTTP **404** on an HLS
source, `LiveRecoveryPolicy` allows **one** extra manifest reload (the controller rebuilds the
`HlsMediaSource`; Media3 starts at the refreshed playlist's live edge). A second persistent 404 is
final. This is a reload/restart approximation, not gapless gap jumping; buffered content can be
lost. A corrupt manifest is retried/reloaded through the same error path without crashing, but
Media3 does not guarantee that already-buffered media survives a manifest parse failure. These are
explicit limitations, not PASS claims.

### M3U parser

`M3uParser` now accepts a base URL and resolves relative entry URLs; unknown directives
(`#EXTVLCOPT`, `#EXT-X-APE-*`, other `#...` tags) are ignored and never interpreted as HDR/LCEVC.
It has an explicit **32 MiB / 16.7 MB** limit and a 16.7 MB synthetic parse test. The app does not
call the channel-list parser on the UI thread; HLS manifests are parsed by Media3's loader on its
own loaders, so a large playlist does not block Compose. The parser remains a pure `:core:net`
function for future channel imports.

### Verification

- `:core:net:testDebugUnitTest`: **77/0** (11 new: config/redaction, token provider + expiry/cache,
  session headers/refresh, header parsing, relative URLs, unknown VLC/APE directives, 16.7 MB
  parse, limit).
- `:app:testBaseDebugUnitTest`: **103/0** (5 new: 401 refresh/headers/401-without-hook in the engine,
  live-404 recovery policy).
- `:app:assembleBaseDebug`: BUILD SUCCESSFUL.
- Real device visual/streaming validation remains **INDETERMINATE** (Xiaomi ADB offline); no PASS.

