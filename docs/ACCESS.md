# ACCESS — método de acceso al repositorio (G0)

Fecha: 2026-12-10 (America/Bogota). Alcance: **solo verificación de acceso y estado del repo**.
No se modifica código de producción.

## 1. Repositorio

| dato | valor |
|---|---|
| URL remota | `https://github.com/hefarica/ott-navigator-uhd-extreme.git` |
| remoto git | `origin` (fetch y push, HTTPS) |
| checkout local | `C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1\app\port` |
| rama base | `master` en `c201102aeb12dca461905f0478b30a0b0b69f954` |
| rama de trabajo | `fix/playback` (creada desde `master` en esta ronda) |

## 2. Método de acceso verificado

El acceso se comprobó con **GitHub CLI (`gh`) + credential helper de git**, sin escribir ni
imprimir ningún token.

| comprobación | comando | resultado |
|---|---|---|
| CLI disponible | `gh --version` | `gh version 2.92.0 (2026-04-28)`, ruta `C:\Program Files\GitHub CLI\gh.exe` |
| sesión | `gh auth status` | `Logged in to github.com account hefarica (keyring)`; token **enmascarado por gh** (`ghp_****…`); scopes incluyen `repo` |
| helper de git | `git config --get credential.helper` | `manager` (Git Credential Manager) |
| helper gh | `git config --get credential.https://github.com.helper` | `!'C:\Program Files\GitHub CLI\gh.exe' auth git-credential` |
| remoto (nombre) | `git ls-remote origin refs/heads/master` (timeout de ronda) | exit `0`, ~2.6 s, `c201102aeb12dca461905f0478b30a0b0b69f954 refs/heads/master` |
| remoto (URL directa) | `git ls-remote https://github.com/hefarica/ott-navigator-uhd-extreme.git refs/heads/master` | exit `0`, ~2.0 s, mismo hash |
| estado local | `git status -sb` | `## fix/playback` (árbol limpio; sin cambios pendientes) |
| último commit | `git log -1 --oneline --decorate` | `c201102 (HEAD -> fix/playback, origin/master, master) phase3-compat-modules-qoe-php-rea-acceptance` |

Conclusión: **acceso OK**. El push por HTTPS funciona con el credential helper de `gh`; no hizo
falta configurar PAT a mano ni tocar `git config` global. Los comandos de red son rápidos
(2–3 s), así que no se requirió un wrapper de timeout adicional.

## 3. Rama de trabajo

```
git -C app/port switch -c fix/playback        # exit 0, "Switched to a new branch 'fix/playback'"
```

- `master` y `origin/master` están en `c201102`; `fix/playback` parte exactamente de ahí.
- La rama no existía ni en local ni en remoto (`git ls-remote --heads origin fix/playback` devolvió
  vacío, exit `0`), así que se creó nueva; si en el futuro existe, se reutiliza sin borrar trabajo.
- No se ha borrado ninguna rama ni commit.

## 4. Push de la entrega G0

La entrega de esta ronda es un commit único de documentación (`docs/ACCESS.md` y `docs/AUDIT.md`)
sobre `fix/playback`, publicado con:

```
git -C app/port push -u origin fix/playback
```

El resultado exacto (hash del commit y salida del push) queda en el reporte de la tarea y en el
historial de la rama. El push usa la credencial del keyring de `gh`; no se escribe ninguna
credencial en el repositorio.

## 5. Reglas de seguridad aplicadas

- El token **no se imprime, no se copia y no se commitea**. `gh auth status` lo muestra enmascarado
  y esta documentación no lo reproduce.
- No se creó ningún `keystore.properties`, `.env` ni archivo con credenciales.
- `git config` no se modificó; se usó el helper ya configurado.
- Si el acceso caduca: `gh auth login` (cuenta `hefarica`) y repetir `git ls-remote origin`.
- Este documento no contiene secretos: solo nombres de host, cuentas y hashes de commit.
