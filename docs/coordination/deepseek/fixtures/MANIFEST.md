# Fixtures DS-03 — REA-0

Generados offline el 2026-12-11/12. **No ejecutados**; no hay servidor local levantado y no se
usa el panel real. Sirven como entradas reproducibles para los casos DS-03/DELTA; una fixture no
demuestra efecto.

| Archivo | Bytes | SHA-256 | Uso |
|---|---:|---|---|
| `radio.m3u` | 131 | `E6C5B20B092CB81F170525BE6D8B2F356F8E41FB75B5965F55A3B486BDEB9875` | DELTA-01: M3U con `type="radio"` |
| `events.m3u` | 362 | `AF9ED561A74A49EFBC7BF447B9B7B0AD0E17E5DC092208DBD76F95F437F7B59C` | DELTA-04: `event-start/end/expires` |
| `epg-sports.xml` | 440 | `89A4B490CF09309DCE8B14E1CD7632BEAC31A920D55A6D9FA699428F8F56A895` | DELTA-02: XMLTV de deporte |
| `subtitles.srt` | 126 | `DBD54F45608984F2993DC59DA158E4FB264FCF9BFAE9F768E228885AF7591848` | DELTA-05: subtítulo externo |

## Reglas

- Las URLs `127.0.0.1:18080` apuntan a un servidor local que **debe** levantarse aparte; no se
  incluye ni se inicia en esta entrega.
- `events.m3u` usa fechas fijas UTC; el ensayo debe controlar el reloj o ajustar las fechas.
- `epg-sports.xml` es XMLTV mínimo; no acredita que el original lo acepte.
- `subtitles.srt` no está asociado a un VOD real; el ensayo debe crear el contenedor/lista.
- Cualquier hash alterado invalida el caso; registrar el hash observado en el recibo.
- No se incluyen credenciales, tokens ni flujos del proveedor real.
