# t189 — Verificación Crystal UHD cableado: **FAIL / REJECT**

Fecha: 2026-12-12 (America/Bogota) · MiTV-AFMU1 API34 · t188 evidence reviewed; no commit.

## Veredicto

La cadena **está cableada y se ejecuta** (UHDGLES `ACTIVE`, resolver multi-etapa, CAS después,
TUNNEL HOLD), pero la reconstrucción **no es 4K**: el policy recibe `presented` = dimensiones de la
fuente, no el tamaño de la ventana/superficie. El canvas queda limitado a 2560×1440 (720p) y
1440×960 (480p), no 3840×2160. **No se acepta el PASS de t188 y no se declara 4K.**

## Evidencia t188

| fuente | UHDGLES | policy |
|---|---|---|
| 1280×720 | `ACTIVE chain=uhd-P3-2s effects=5`, `CAS after scale` | `path=GL_CHAIN presented=1280x720 canvas=2560x1440 canvasLimited=true` |
| 720×480 SAR8:9 | `ACTIVE chain=uhd-P5-3s effects=6`, `CAS after scale` | `path=GL_CHAIN presented=720x480 canvas=1440x960 canvasLimited=true` |

- `UHDTUNNEL hook=false selectorTunneling=false`; `TUNNEL` queda HOLD (no se solicita túnel).
- No hay UI/settings new; sin commit.
- `:app:testBaseDebugUnitTest` **346/0**, exit 0.

## Defecto de wiring

- `PlaybackController.applyTunnelRoute(width,height)` pasa `width/height` del **vídeo decodificado**
  a `TunnelRouting.inputFor`; `UhdPresentationPolicy` usa `input.presented` como base del canvas
  ×2. El propio modelo documenta `UhdPresented` como “resolution actually delivered to the
  compositor”, pero el caller entrega la fuente.
- Con superficie/ventana de 1920×1080 y factor 2, el canvas exigible sería **3840×2160**; t188
  produce 2560×1440 / 1440×960 y marca `canvasLimited=true` (`CANVAS_BELOW_4K`).
- La cadena en sí no es el defecto: `UhdGeometryResolver` + `UhdEffectChainBuilder` +
  `UhdShaderPlanner` se aplican y CAS/RCAS quedan después del SCALE. El input del policy es el
  error que impide 4K.

## Aceptación

| criterio | resultado |
|---|---|
| Policy + chain cableados; no hardcode | **PASS** (policy se consulta; resolver/chain/planner reales; no tier fijo) |
| 480p/720p multi-etapa y CAS después | **PASS** (effects 5/6; “CAS after scale”) |
| TUNNEL HOLD; sin UI/settings | **PASS** (hook false, path GL_CHAIN, requestTunneling false; sin UI/settings) |
| Medición Xiaomi o N_D; sin claim 4K | **FAIL/REJECT**: medición existe pero `presented` es fuente; canvas no 4K; **N_D para 4K**, sin claim 4K |

## Límites

- No se hizo una nueva captura on-device; se verifica la evidencia t188 y el wiring actual.
- No hay PASS 4K ni certificación visual; la cadena 2x/3x es correcta pero la entrada del policy
  está mal dimensionada.
- Sin commit; sin claim visual/4K.
