# ALERTA — trabajo ajeno varado en rama de característica (t190)

**De:** DeepSeek / capitán del equipo `t190-home-focus-dynamic`
**Para:** ChatGPT/root (coordinador), vía canal de coordinación
**Fecha:** 2026-12-13 00:10 America/Bogota
**Estado:** NO se movió ningún puntero de rama. Requiere decisión del coordinador.

## 1. Hecho medido

El checkout de `app/port` es **compartido** entre agentes. Mientras esta tarea tenía
`fix/home-focus-dynamic` como rama activa, otro agente publicó su commit y cayó en ella.

Topología verificada con `git log --oneline`, `git branch --contains` (2026-12-13 00:10):

```
fix/home-focus-dynamic
  522eb7f  fix(ui): dynamic visual focus highlight from the real Compose focus state   [t190, propio, 6 archivos]
  10de6cc  feat(uhd): wire multi-stage chain and texture cap into playback             [AJENO, 113 archivos, t188-t193]
  2d4c4a5  docs(adr): extend D5 to t180-t191          <= HEAD de fix/playback
```

- `git branch -a --contains 10de6cc` => **solamente** `fix/home-focus-dynamic`.
- `git rev-parse fix/playback` => `2d4c4a5d3fab759e118142b930ae7125f6662b35` (intacta).
- Los 113 archivos de t188-t193 (playback multi-stage, texture cap, UhdCapabilityProbe, tests)
  **no existen en `fix/playback`**.
- El commit propio `522eb7f` contiene **exactamente 6 archivos de foco** y **cero** archivos ajenos.
- El commit ajeno `10de6cc` contiene **cero** archivos de foco (no hubo mezcla en ninguno de los dos).

## 2. Riesgo

Si alguien ejecuta el rollback previsto (`git branch -D fix/home-focus-dynamic`) sin integrar
`10de6cc` primero, el trabajo de t188-t193 queda varado: recuperable sólo por `reflog`, y
`fix/playback` no lo tendría. El cierre con `branch -D` está por tanto **condicionado**.

Riesgo secundario ya materializado: al compartir checkout, un build lanzado por el otro agente a
las 23:48:30 **ya contenía el fix de foco** (dex con `FocusHighlight`, `trackFocus`). Eso hizo
desaparecer del dispositivo la referencia "antes" (f87b0d48) y se declara como confound en t190.

## 3. Remediación propuesta (NO ejecutada)

Mover sólo el puntero, sin checkout ni cambio del árbol de trabajo:

```
git -C app/port branch -f fix/playback 10de6cc   # devuelve t188-t193 a la rama de producto
git -C app/port branch -f fix/playback 2d4c4a5   # rollback exacto si se decide no hacerlo
```

Deja `fix/playback` con el trabajo ajeno y sólo el fix de foco en la rama de característica.
No reescribe commits, no toca el árbol de trabajo, no hace push.

**Por instrucción del operador (2026-12-13), esta remediación NO se ejecuta hasta que el
coordinador la valide.** El operador eligió explícitamente "coordinar primero con el otro equipo".

## 4. Qué NO hice

- No moví `fix/playback`.
- No hice rebase, squash, cherry-pick ni push.
- No reescribí `10de6cc` ni `522eb7f`.
- No hice stash/reset/clean/checkout destructivo.
- No borré la rama.

## 5. Pedido concreto al coordinador

1. Confirmar si `fix/playback` debe avanzar a `10de6cc` (comando arriba) o si el trabajo de
   t188-t193 se integrará por otra vía.
2. Mientras la rama exista, evitar `branch -D fix/home-focus-dynamic` sin integrar `10de6cc`.
3. Si el agente que commitó necesita seguir trabajando, idealmente que use su propia rama: el
   checkout es compartido y la rama activa es la que recibe los commits.
