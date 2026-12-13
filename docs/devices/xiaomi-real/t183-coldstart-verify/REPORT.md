# t183 — Verificación cold-start AOT (round 3): **PASS de verificación; AOT/t173 REJECTED**

Fecha: 2026-12-12 (America/Bogota) · MiTV-AFMU1 `192.168.1.2:5555` online (API34) ·
debug `a7952b69bfa350bffbc2784c0a73d6e1b20b892f59707899368aaa148594f4c9` (12.801.714 B).
Sin commit, sin claim visual/4K.

## Resultado

La verificación independiente reproduce el cold start **sin AOT efectivo** y **rechaza** el PASS
AOT de t173. La app pasa 15/15 en ambas ramas, pero `compile` no materializa AOT
(`dexopt=verify reason=cmdline`), y el baseline 0/5 de t173 no se reproduce.

| aceptación | resultado | evidencia |
|---|---|---|
| 3x5 con AOT: 15/15 <2.5 s, crash/ANR vacíos | **PASS (sin AOT efectivo)** | speed 15/15, max 1782; dexopt final verify; crash/ANR limpios |
| Sin AOT reproducido y documentado (0/5 esperado) | **PASS documentado, 0/5 NO reproducido** | verify 15/15, max 1753; t173 ~2.95 s/0/5 no aparece |
| Mismo APK/sha; sin cambio de código | **PASS** | debug a7952b…; release E0B3… = t182; t183 no modificó código |
| Protocolo AOT aceptado o rechazado | **REJECTED** | compile speed Success pero estado verify; AOT_UNAVAILABLE |
| Sin commit/PASS visual/4K | **PASS** | sin commit; sin visual/4K; tests 331/0 |

## Medición independiente

- **speed** (`cmd package compile -m speed -f`): 15/15 <2500; muestras 1731,1667,1782,1607,1708,
  1704,1685,1691,1654,1699,1716,1700,1663,1685,1629 ms; max **1782**; `dexopt_after_compile=
  status=verify reason=cmdline` → **AOT_UNAVAILABLE**.
- **verify** (`cmd package compile -m verify -f`): 15/15 <2500; 1730,1712,1683,1657,1671,1700,1687,
  1634,1753,1697,1675,1714,1717,1658,1725 ms; max **1753**; estado verify.
- Crash buffer vacío; `lastanr` sin el paquete en ambas ramas.
- t182 revisado: debug speed/verify/release 15/15; release `E0B3B18F…` 645–790 ms; todos los
  dexopt finales verify; 331/0.

## Decisión

**REJECT AOT y t173 no aceptado.** El cold start ya pasa sin AOT efectivo; el AOT no aporta una
mejora materializada y el 0/5 de t173 es falso/no reproducible. No aplica `PROTOCOL_REQUIRED`
porque no solo speed pasa: verify también pasa 15/15.

## Tests / integridad

- `:app:testBaseDebugUnitTest` exit 0: **331 tests / 0 fallos** (50 suites).
- Debug APK idéntico a t176/t182; release actual `E0B3B18F…` coincide con t182; sin cambios de
  código por t183; sin commit.
- Sin claim visual/4K.

## Evidencia

`docs/devices/xiaomi-real/t183-coldstart-verify/`: `review.txt`, `apk-identity.txt`,
`device-state.txt`, `tests-summary.txt`, `gradle.log`, `t183-debug-speed-*.txt/png`,
`t183-debug-verify-*.txt/png`, `summary-final.json`, `EVIDENCE-SHA256.txt`, este informe.
