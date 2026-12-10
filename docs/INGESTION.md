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

## 5. Verification

Commands (the shared AgentTeams workspace must serialize Gradle; see
`scripts/gradle_locked.ps1`):

```
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":core:net:testDebugUnitTest"
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:assembleBaseDebug"
pwsh -NoProfile -File app/port/scripts/gradle_locked.ps1 -Tasks ":app:testBaseDebugUnitTest"
```

`:core:net:testDebugUnitTest` runs 44 pure JVM tests, including `PhpServerIntegrationTest`, which
starts the real `php -S 127.0.0.1:<free port> -t public` with the synthetic fixtures (temporary
EPG cache, `XTREAM_PUBLIC_URL` pinned to the port) and asserts the parsed models:
3 categories with `┃` and `parent_id` 0, 4 live streams (filter 101 → 2), EPG listings with decoded
titles and `start_timestamp` values, the 9-entry `m3u_plus` playlist, the 3-channel /
4-programme XMLTV, and the timeshift URL (`start=2026-12-10%3A06-00`, `duration=7`).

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
