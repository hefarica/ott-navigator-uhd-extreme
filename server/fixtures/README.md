# Fixtures — SYNTHETIC, not a real panel

Everything in this folder is **synthetic test data** for the Xtream-compatible
panel in `../public`. It exists so the contract tests and the Android client can
run with deterministic responses and **no network**.

- `panel.json` — the panel snapshot: one synthetic account (`demo` / `demo`),
  the server identity block, and the raw response bodies the endpoints serve
  (`actions.*`). The action arrays are already in the exact shape of Xtream
  responses, so the server can replay them with almost no transformation.
- `xmltv.xml` — a small, well-formed XMLTV document with three channels and four
  programmes. Times are fixed synthetic values, not a live schedule.

## Why this is safe to commit

- No real-panel host, account, password, token or subscriber data is present.
  The only credentials are `demo` / `demo`.
- Icons and covers use the reserved `.invalid` TLD (`icons.example.invalid`), so
  nothing here points at a real service.
- `tests/contract.php` scans the whole `server/` tree and fails if the real-panel
  account, password or host values from the project brief ever appear in a
  committed file. The scan needles are stored base64-encoded in the test file so
  the test itself does not carry them.

## Replacement by the real-panel capture task (t30)

`panel.json` is designed to be replaced by redacted captures from the real
panel, keeping the same schema:

| key | meaning |
| --- | --- |
| `schema` | `uhdextreme.xtream-fixture/1` — bump on incompatible change |
| `synthetic` | `true` for hand-authored data; `false` for a redacted real capture |
| `capture_source` | where the data came from |
| `redaction` | what was removed/renamed |
| `users` | synthetic/redacted accounts; password field may be a placeholder |
| `server` | server identity defaults (`url`, `port`, `https_port`, `rtmp_port`, `server_protocol`, `timezone`) |
| `actions.get_live_categories` | exact `get_live_categories` response array |
| `actions.get_live_streams` | exact `get_live_streams` response array |
| `actions.get_vod_categories` | exact `get_vod_categories` response array |
| `actions.get_vod_streams` | exact `get_vod_streams` response array |
| `actions.get_series_categories` | exact `get_series_categories` response array |
| `actions.get_series` | exact `get_series` response array |
| `actions.vod_info` | map `vod_id` → exact `get_vod_info` response object |
| `actions.series_info` | map `series_id` → exact `get_series_info` response object |
| `actions.short_epg` | map `stream_id` → exact `get_short_epg` response object |
| `actions.panel_api` | optional captured `panel_api.php` dump (replayed verbatim) |
| `xmltv` | file name of the XMLTV fixture, relative to this folder |

The server serves these bodies verbatim (after the credential gate and the
`category_id` / `vod_id` / `series_id` / `stream_id` selection). That is what
makes the 0-diff equivalence suite in t30 possible: capture the real response,
store it redacted, and the endpoint must return the same structure.

## Synthetic baseline vs real capture

The committed `fixtures/panel.json` and `fixtures/xmltv.xml` are the **synthetic
baseline** (`synthetic: true`, demo/demo). They are never overwritten.

Real-panel captures are produced by `tools/capture_fixtures.php` into
`fixtures/real/` with this same schema (`synthetic: false`), together with the
redacted bodies and `manifest.json`. That directory is git-ignored except its
README; it is local provider data. `tests/equivalence.php` replays the service
against it and refuses (`BLOCKED`, exit 3) if the file in `fixtures/real/` is
marked synthetic. See `fixtures/real/README.md` and `../docs/PHP.md` (project
docs at `app/port/docs/PHP.md`).

Keep `tests/contract.php` green after any fixture change; it re-derives the
contract (exact key sets, value types, XMLTV shape, M3U attributes) from the
served responses, so a capture that drops a field or changes a type fails.
