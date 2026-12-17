# REA-0 — Inventario READ-ONLY de persistencia del original (t99)

Fecha: 2026-12-12 05:05 America/Bogota · `emulator-5568` (AVD ott33, shell **uid=0 root**) ·
`studio.scillarium.ottnavigator` **1.7.6.1** (versionCode 26110708). **REA-0 sigue ABIERTO.**

Alcance: inventario **solo lectura** de `shared_prefs`, SQLite y archivos de configuración.
No se lanzó la app, no se cambiaron ajustes, no se borraron datos y no se abrió proveedor,
panel, stream ni credenciales. **Valores redactados:** no se publican valores de proveedor,
credenciales, cookies, tokens ni identificadores; solo nombres de clave, tipos, tamaños y hashes.

## Shared preferences

Directorio: `/data/data/studio.scillarium.ottnavigator/shared_prefs/` (3 archivos XML, 7 claves).

| archivo | bytes | sha256 | clave | tipo | valor | mapa 285 |
|---|---:|---|---|---|---|---|
| `studio.scillarium.ottnavigator_preferences.xml` | 390 | `b11b5c330c542de74e8cdbf60ec2c917574d2bda6d3480e51eb3e33d5eb3b1e9` | `vod_look` | string | `<REDACTED>` | **EXACT** (`vod_look`, STRING, map_state UNKNOWN) |
| mismo | 390 | mismo | `inst_id` | string | `<REDACTED>` | **EXACT** (`inst_id`, NO_DECLARADO, map_state UNKNOWN) |
| mismo | 390 | mismo | `providers` | string | `<REDACTED>` | NO_EXACT — agregado de proveedor; puede contener credenciales; **no se infiere efecto** |
| `HiAdConsent_spnull.xml` | 158 | `8c807c52ab1ee4d4585798b3df6f3756f5caae0d8c85654a59fb3afe19784c94` | `consent_test_device_id` | string | `<REDACTED>` | NO_EXACT |
| `app_set_id_storage.xml` | 281 | `58fbeeb4b0c47799c68bd82184aca81a4a1cbbd1c8c2a1d88398b29a91b477bc` | `app_set_id_creation_time` | long | `<REDACTED>` | NO_EXACT |
| mismo | 281 | mismo | `app_set_id_last_used_time` | long | `<REDACTED>` | NO_EXACT |
| mismo | 281 | mismo | `app_set_id` | string | `<REDACTED>` | NO_EXACT |

No se publican longitudes ni fragmentos de valores. `providers` es la única clave con riesgo
explícito de material de proveedor; su valor permanece redactado.

## SQLite

- **No existe** `/data/data/studio.scillarium.ottnavigator/databases/` con bases de la app.
- Se encontró una SQLite de **WorkManager** (androidx.work) en
  `no_backup/androidx.work.workdb` — **4.096 B**, sha256
  `b9a8194b71a046e8c0eb30995827b582b4bea834f630a5df2483b778a7d7d8a4`; WAL 115.392 B sha256
  `22186c1638ed7de2d92411007aa0c763d43b8adc10d8be5e519723d4dd908d2f`; SHM 32.768 B sha256
  `0d3fabf513134e6e35f75da026f1866478d1ea2110dde5fb8624bdae6b2384a4`.
- Esquema leído con `sqlite3 -readonly`; **no se leyó ninguna fila** (solo `PRAGMA table_info`
  y `COUNT(*)`).

| tabla | columnas | filas |
|---|---|---:|
| `Dependency` | `work_spec_id:TEXT, prerequisite_id:TEXT` | 0 |
| `WorkName` | `name:TEXT, work_spec_id:TEXT` | 0 |
| `WorkTag` | `tag:TEXT, work_spec_id:TEXT` | 0 |
| `Preference` | `key:TEXT, long_value:INTEGER` | 0 |
| `WorkProgress` | `work_spec_id:TEXT, progress:BLOB` | 0 |
| `android_metadata` | `locale:TEXT` | 1 |
| `SystemIdInfo` | `work_spec_id:TEXT, system_id:INTEGER` | 0 |
| `WorkSpec` | `id, state, worker_class_name, input_merger_class_name, input, output, initial_delay, interval_duration, flex_duration, run_attempt_count, backoff_policy, backoff_delay_duration, period_start_time, minimum_retention_duration, schedule_requested_at, run_in_foreground, out_of_quota_policy, required_network_type, requires_charging, requires_device_idle, requires_battery_not_low, requires_storage_not_low, trigger_content_update_delay, trigger_max_content_delay, content_uri_triggers` | 0 |
| `room_master_table` | `id:INTEGER, identity_hash:TEXT` | 1 |

`android_metadata`/`room_master_table` contienen 1 fila cada una; **no se leyó su contenido**.
No se encontraron otros `.db/.sqlite/.sqlite3` bajo el árbol de datos de la app.

## Archivos de configuración relevantes (hash/size; contenido no publicado)

| archivo | bytes | sha256 |
|---|---:|---|
| `no_backup/androidx.work.workdb` | 4.096 | `b9a8194b71a046e8c0eb30995827b582b4bea834f630a5df2483b778a7d7d8a4` |
| `no_backup/androidx.work.workdb-wal` | 115.392 | `22186c1638ed7de2d92411007aa0c763d43b8adc10d8be5e519723d4dd908d2f` |
| `no_backup/androidx.work.workdb-shm` | 32.768 | `0d3fabf513134e6e35f75da026f1866478d1ea2110dde5fb8624bdae6b2384a4` |
| `no_backup/vod_sidecar/1qxplah4ig5ap.vsc` | 24 | `33e9db895287784431bb7ad972327000a32a0fb90d84586c6caa1e6cb8e27a1e` |
| `files/tracer/device_id.txt` | 36 | `68e85088b2189d353f7378a4b17863fb7bc334175a781e60cc45e77be2132c1c` |
| `files/prf2/prf2.kva` | 4.096 | `1649f6934087581db6764d8716ab6c3ebb37b7bed6021b29d67098f32a1fbb58` |
| `files/prf2/prf2.kvb` | 4.096 | `1649f6934087581db6764d8716ab6c3ebb37b7bed6021b29d67098f32a1fbb58` |
| `files/blob2/ttl2.bl` | 0 | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `files/blob2/486.1` | 27 | `9b60a41b540150318bfd4e0082ac076a8783ea683b4ccd61cad575e75d3a2986` |
| `files/blob2/id.bl` | 621 | `da55aad3b3be0309bc5c669eadae028cd5f74d651ac25c4fb98eab55231e2f51` |
| `files/blob2/286.1` | 68 | `d9f41e4e7a7b29da2e41169f044d4ef0f9031b774e6b370687db1098062c3e2e` |
| `files/blob2/232.1` | 717 | `2e8a5a925f985c29ede96ae163b929d0a9a8ea0872cd2e567d0392e4d8dfd16a` |
| `files/blob2/430.1` | 31 | `e0e768a95d1c3bef516752a069484e438c298d9f97b97ce7e6029ddfd7c25486` |
| `files/blob2/123.1` | 201 | `f4406423415346e9e49e016b6ac81a08817de73723259f8f7045826661c0946f` |
| `files/blob2/459.1` | 207 | `fe3318521989ee7160ec3ec2105295b3e6dde9c73a2a79c0b39f66f7912ce1df` |
| `files/blob2/354.1` | 193 | `a5dd8aefe0fb2e15499c2a6a4aea7ad0b6660c18aa749bd6e5d25a521f0cda0e` |
| `files/blob2/324.1` | 182 | `998809c02741793a6c13ac028a154446957d32c185ad6878143ea9f3f38521b9` |
| `files/blob2/009.1` | 191 | `7c7c47778e104766158171f7df2f8d5809d56719c6236feb8e94346f777e412a` |
| `files/blob2/452.1` | 100 | `41157a919879e9605584c02cc336386c3923d915a0579f61add0a5626412e323` |
| `files/blob2/478.1` | 73 | `965496bb58f5764fa0040a83899ea28bb2d048a2860bfd4c579fabda05450414` |
| `files/blob2/060.1` | 37 | `2ad7ebecf943254e26c39fd8589410e8fd0aa34c83657da526162f144c0c6439` |
| `files/blob2/107.1` | 88 | `2f30fe08dfe68d06965dd864153a4c44b3439a1a3336df9eb88fa435158d27b5` |
| `files/profileinstaller_profileWrittenFor_lastUpdateTime.dat` | 8 | `173d5d76cd04897974845dd6dff3b041afaacf25b51ffcf64db173d086c6fac9` |
| `files/profileInstalled` | 24 | `08360e8917f43397c8c3ce5f2c25d11d822f700984133d62940071a2e7b96ccb` |

No se extrajo el contenido de `prf2`, `blob2`, `tracer`, sidecar ni DB; solo tamaño/hash.

## Mapa contra las 285 claves REA-0

- **285** claves en `REA0-KEY-MAP-20261212.tsv`; TSV de t99 incluye una fila por clave.
- **2/285 con coincidencia exacta de nombre persistido:** `inst_id`, `vod_look`. Sus
  `map_state` ya era **UNKNOWN**; la persistencia demuestra existencia/tipo, **no** efecto ni
  default.
- **283/285 sin coincidencia exacta** de clave persistida → `PERSISTENCE_UNKNOWN`.
- 7 claves persistidas: 2 EXACT, 5 NO_EXACT (`providers`, `consent_test_device_id`,
  `app_set_id_creation_time`, `app_set_id_last_used_time`, `app_set_id`).
- **0/285** con efecto o default observado. `observed_default`/efecto permanecen **UNKNOWN**;
  no se infiere ningún valor a partir de la persistencia.

## Seguridad y límites

- Valores de shared_prefs **nunca** se imprimieron ni se copiaron al repositorio; se usó una
  copia temporal solo para leer nombres/tipos y se eliminó. `providers` queda redactado.
- No se lanzó `studio.scillarium.ottnavigator`; no se modificó ningún archivo, ajuste ni dato.
- El inventario prueba existencia/tipo/hash/esquema/recuentos, **no** semántica de efectos,
  defaults ni equivalencia con el port. **REA-0 no se cierra.**

## Entregables

- `REA0-PERSISTENCE-READONLY-20261212.tsv` (325 filas: 7 claves de prefs, 9 tablas SQLite,
  24 archivos, 285 claves REA-0).
- `REA0-PERSISTENCE-READONLY-20261212.md` (este informe).
- `REA0-PERSISTENCE-HASHES-20261212.json` (hashes de artefactos y entregables).
