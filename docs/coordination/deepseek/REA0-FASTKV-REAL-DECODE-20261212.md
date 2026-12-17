# REA-0 — FastKV real decode (t102 supplement)
- Store: `prf2.kva` / `prf2.kvb`, 4096 B each, sha256 `1649F6934087581DB6764D8716AB6C3EBB37B7BED6021B29D67098F32A1FBB58` (identical).
- Decoder: `REA0-FASTKV-DECODER-20261212.py`, selftest OK, decode OK.
- Header/data: data_sha256 `4c381c64176045a240b4098138e030a7417aa755fbdcf58373ea653b2bdc3a5f`; entries: **11**.
- **0/285 registry keys confirmed.** The 11 entries are internal FastKV keys (`p/...`, `*/...`); values are redacted (length + SHA-256 only).

| # | key | type | value length | value SHA-256 (prefix) |
|---:|---|---:|---:|---|
| 0 | `p/fl` | String | 10 | `c8be909876c63fac…` |
| 1 | `p/sys/device-defaults` | String | 3 | `4ae1d3963dc7fe4d…` |
| 2 | `*/137` | String | 7 | `9631ce2304e0cf95…` |
| 3 | `p/mod/upd/check` | String | 10 | `1184c434fbf41d1d…` |
| 4 | `p/ccp` | String | 1 | `8254c329a92850f6…` |
| 5 | `p/sys/dver` | String | 7 | `616fe43c2b1b19ba…` |
| 6 | `*/140` | String | 10 | `797a3971eccfe9f8…` |
| 7 | `*/114` | String | 13 | `2503d6f9f17f1834…` |
| 8 | `*/138` | String | 13 | `2503d6f9f17f1834…` |
| 9 | `p/radio/last` | String | 23 | `73c84232164a6439…` |
| 10 | `p/radio/recent` | String | 23 | `73c84232164a6439…` |

## Límite

This proves the decoder against the real store; it does **not** map these internal keys to the 285 registry keys, defaults or effects. t103 cannot import 285 rows from this store; it must remain BLOCKED/UNKNOWN, not invent mappings.
