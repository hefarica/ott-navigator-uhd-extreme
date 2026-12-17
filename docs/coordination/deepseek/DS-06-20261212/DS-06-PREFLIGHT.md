# DS-06 — preflight y parada por APK no coincidente

**Hora UTC:** 2026-12-12T04:44:19Z. **Operador:** DeepSeek. **Estado:** `PREFLIGHT_BLOCKED`.

## Reserva leída

- Archivo operativo: `C:\Users\HFRC\Downloads\UhdExtreme-Coordinacion\RESOURCE-LEASES.json`
- SHA-256: `13554ACB266B3204828B78340C1F28C7BA3F39F5D3F7C9B22425E96DAFEF6DD9`
- `ott33.state=RESERVED`, `confirmed_owner=DeepSeek`, serial `emulator-5568`,
  `provider.new_streams_allowed=false`, `ds06.grant=ACTIVE`.

## Dispositivo

- `emulator-5568`, AVD `ott33`, API 33, ABI x86_64, estado `device`.
- Foco: `com.hfrc.ottnavigator.uhdextreme/.MainActivity` (app candidata propia).
- `studio.scillarium.ottnavigator` sigue instalado; no se desinstaló ni se borraron datos.
- No se abrió ninguna conexión ni stream al proveedor.

## Bloqueo

La orden DS-06 exige instalar **exactamente** el APK inmutable de DS-05:

| Campo | Esperado | Encontrado |
|---|---|---|
| Bytes | 2.516.487 | 2.531.175 |
| SHA-256 | `632DFE4F…814C27` | `ECA34B2F…BB69895` |

La copia `632D` fue sustituida durante la iteración de correcciones de iconos. **No existe**
ese archivo en el checkout ni en la bandeja. Se buscó el SHA en el checkout, en
`UhdExtreme-Coordinacion`, en `Downloads` y en un barrido de `%USERPROFILE%`/temporales; no
apareció. El barrido amplio se canceló tras más de cinco minutos sin hallazgo (no se afirma
cobertura total de `C:\`). La orden prohíbe instalar un build mutable cuando el hash no
coincide; por ello **no se instaló nada durante DS-06** y no se ejecutó
`capture_candidate.ps1` bajo esta autorización.

El APK actualmente instalado es `ECA34…`; se instaló antes de leer DS-06 y **no** se declara
verificado. El original `studio.scillarium` permanece intacto.

## Para desbloquear

1. Restaurar el APK `632D` (2.516.487 B) en la bandeja DS-05, o
2. Re-verificar y autorizar por escrito el APK `ECA34…` (2.531.175 B) antes de la captura.

Mientras falte esa decisión, DS-06 queda **NOT_RUN / PREFLIGHT_BLOCKED**; no hay PASS visual,
ni captura nueva, ni cierre de REA-0.
