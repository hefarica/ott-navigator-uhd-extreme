# SIGNING — release firma, keystore y distribución (G7-a)

Fecha: **2026-12-10 (America/Bogota)**. Rama `fix/playback`. Este documento describe la firma de
release y el instalador ADB; **no reclama G7 completo** ni ningún PASS de dispositivo. G7-a cubre
material de firma, `signingConfig`, APK firmados verificados y script de instalación; CI, QA_REPORT
y la ejecución en dispositivo siguen pendientes.

## 1. Estado

| elemento | estado | evidencia |
|---|---|---|
| `signingConfigs.release` en `:app` | **HECHO** | `app/build.gradle.kts` (lee `keystore.properties`, fallback unsigned) |
| keystore de release fuera del repo | **HECHO** | `%USERPROFILE%\.uhd\release.keystore` (PKCS12, RSA 4096) |
| APK release firmados (base/full × 3 ABI) | **HECHO (host)** | `apksigner verify --print-certs` exit 0 en los 6; `dist/` |
| instalador ADB por ABI (3 targets) | **HECHO (script)** | `scripts/install_adb.sh` + `scripts/install_adb.ps1` |
| instalación real en dispositivo | **NO EJECUTADA** | sin PASS; el runtime Xiaomi real es de G2-bis/G4 |
| CI, QA_REPORT, publicación | **PENDIENTE** | fuera de G7-a |

## 2. Material de firma (fuera del repositorio)

| dato | valor |
|---|---|
| ruta del keystore | `%USERPROFILE%\.uhd\release.keystore` (absoluta, fuera del checkout) |
| tipo | PKCS12 (`-storetype PKCS12`) |
| clave | RSA 4096, `SHA256withRSA`, alias `uhdextreme`, validez 10.000 días |
| contraseña | aleatoria de 32 bytes (base64url), generada con `RandomNumberGenerator`; **no se imprime ni se commitea** |
| certificado (DN) | `CN=OTT Navigator UHD Extreme, OU=Release, O=HFRC, L=Bogota, ST=Cundinamarca, C=CO` |
| certificado SHA-256 | `E1:88:5E:A2:3D:AD:50:0F:A0:FC:09:60:D7:E4:3D:16:A3:8A:B7:76:D2:EF:F2:8E:39:0E:C2:3B:FC:9D:40:29` |
| certificado SHA-1 | `DF:A8:92:69:F7:70:7D:55:DB:68:97:28:8C:4A:2D:39:59:51:A6:33` |

Generación (se ejecutó una vez; `keytool` de JDK 17, contraseña por **archivo temporal**, nunca por
argumento visible):

```bash
keytool -genkeypair \
  -keystore "$USERPROFILE/.uhd/release.keystore" -storetype PKCS12 \
  -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 10000 \
  -alias uhdextreme -dname "CN=OTT Navigator UHD Extreme, OU=Release, O=HFRC, L=Bogota, ST=Cundinamarca, C=CO" \
  -storepass:file <archivo-temporal-borrado-al-terminar>
```

Notas de seguridad aplicadas en esta preparación:

- El material se rotó dos veces **antes de firmar ningún artefacto**; la contraseña final no se ha
  impreso en ningún log ni documento, y el archivo temporal de contraseña se borra en `finally`.
- **Copia de seguridad obligatoria (escrow):** el keystore y su contraseña deben guardarse fuera del
  repo (gestor de secretos / medio cifrado). Perderlos impide publicar actualizaciones firmadas con
  la misma identidad; rotar la clave exige un plan de `lineage` (APK Signature Scheme v3) o una
  reinstalación limpia en los dispositivos.
- No se guarda ningún `.jks`, `.keystore`, `keystore.properties` ni contraseña en el repositorio.

## 3. `keystore.properties` (git-ignored)

`app/port/keystore.properties` contiene las claves `storeFile` (ruta absoluta con `/`), `storePassword`,
`keyAlias`, `keyPassword`. **El archivo no se versiona**: `.gitignore` lo excluye y se comprobó con

```
git check-ignore -v keystore.properties
-> .gitignore:13:keystore.properties	keystore.properties
git check-ignore -v dist/app-base-arm64-v8a-release-signed.apk
-> .gitignore:8:dist/	dist/app-base-arm64-v8a-release-signed.apk
```

Sin ese archivo el build sigue funcionando exactamente como antes: release **unsigned**
(`AGP` nombra el APK `*-release-unsigned.apk`), útil para CI sin secretos.

## 4. Configuración Gradle

En `app/build.gradle.kts`:

- `import java.util.Properties` y lectura de `rootProject.file("keystore.properties")` solo si existe
  (el `import` es necesario: dentro del script Kotlin DSL `java` resuelve al *Java extension* y
  `java.util.Properties()` da `Unresolved reference: util`; trampa reproducible y ya corregida).
- `signingConfigs { if (fichero) create("release") { ... } }` con `storeFile`, `storePassword`,
  `keyAlias`, `keyPassword` leídos del properties.
- `buildTypes.release { signingConfig = signingConfigs.findByName("release") }`: con fichero firma;
  sin fichero queda `null` (unsigned).
- **Ninguna credencial llega a `BuildConfig`** ni a un log: solo se pasan a AGP en configuración.

Construcción usada para la evidencia (árbol aislado, sin mezclar el trabajo G4 concurrente):

```
# checkout principal: app/port (rama fix/playback)
# worktree detached en el commit base eef9e3b + este cambio de firma
<worktree>/gradlew.bat -p <worktree> :app:assembleBaseRelease :app:assembleFullRelease --console=plain
-> exit 0, BUILD SUCCESSFUL in 10m 48s (649,6 s), 406 tareas
log: docs/devices/evidence/logs/g7a-signed-release-build-20261210T142824.log
```

## 5. Verificación de los APK firmados

`apksigner` de build-tools 36.0.0 sobre los 6 APK release (`base|full × arm64-v8a|armeabi-v7a|x86_64`):

```
apksigner verify --print-certs <apk>        -> exit 0 en los 6, 1 firmante
apksigner verify -v --print-certs <apk>     -> Verifies
                                               Verified using v1 scheme (JAR signing): true
                                               Verified using v2 scheme (APK Signature Scheme v2): true
                                               Verified using v3 scheme (APK Signature Scheme v3): false
```

| flavor | ABI | bytes | sha256 |
|---|---|---|---|
| base | arm64-v8a / armeabi-v7a / x86_64 | 2.105.307 | `B083FEF9DB5544D27F26C33F1F3060B2C81262B7193424370376F01DC353D446` |
| full | arm64-v8a / armeabi-v7a / x86_64 | 2.105.310 | `E3FF1452FED7A305C6E3EAEF21D19471B9D84EA04A84DE6B455E2F6EC6793572` |

- Las tres ABI de un flavor son byte-idénticas **hoy** (el APK aún no empaqueta `.so`).
- aapt2 sobre `app-base-arm64-v8a-release.apk`: package `com.hfrc.ottnavigator.uhdextreme`,
  `minSdkVersion 21`, `targetSdkVersion 36`, `launchable-activity` + `leanback-launchable-activity`.
- `v3 = false` es el resultado real del firmante actual (v1+v2 bastan para instalar en API 21-36).
  Si en el futuro se quiere rotación de clave con `lineage`, hay que habilitar v3 explícitamente.
- Evidencia: `docs/devices/evidence/logs/g7a-signed-apk-verify-20261210T143924.txt` y
  `g7a-apksigner-schemes-20261210T143958.txt`.
- **Los hashes son válidos solo para estos artefactos exactos**: el ZIP no es reproducible bit a bit
  entre ejecuciones (timestamps), así que un hash lock debe fijarse por APK, no por fuente.

## 6. `dist/` (git-ignored)

Copia de los APK firmados con nombre determinista para el instalador:

```
app/port/dist/app-base-<abi>-release-signed.apk   (3 ABI, 2.105.307 B)
app/port/dist/app-full-<abi>-release-signed.apk   (3 ABI, 2.105.310 B)
```

`dist/` está en `.gitignore` (verificado arriba): **no se commitean binarios**. Para distribuir hay
que copiar los APK desde `dist/` (o reconstruirlos con el keystore) y entregarlos por el canal que
corresponda.

## 7. Instalación por ADB (`scripts/install_adb.sh`)

```
scripts/install_adb.sh --help
```

Selecciona el **split por ABI del propio dispositivo** (`adb shell getprop ro.product.cpu.abilist`,
fallback `ro.product.cpu.abi`; `resolve-apk.ps1` solo como fallback si el shell no responde), instala
con `adb install -r -g` y verifica `pm list packages | grep uhdextreme` y `pm path`. No lee ni
imprime credenciales.

Los tres destinos:

| target | dispositivo esperado | conexión por defecto |
|---|---|---|
| `xiaomi-mitv-4k` | Mi TV Stick 4K (arm64-v8a esperado; el runtime real de G2-bis reporta su propia ABI) | `--connect 192.168.1.2:5555` (o `MI_TV_ADDRESS`) |
| `firetv-aftka` | Fire TV Stick 4K (Fire OS 7, userspace 32-bit → armeabi-v7a esperado) | `--connect <ip>:5555` o `FIRE_TV_ADDRESS` (no hay IP fija) |
| `generic` | phone/tablet/AVD (x86_64 para el AVD API-34) | USB/emulador, sin `--connect` |

Ejemplos:

```bash
# Mi TV: release firmada (dist/), dry-run primero
bash app/port/scripts/install_adb.sh --target xiaomi-mitv-4k --dry-run
bash app/port/scripts/install_adb.sh --target xiaomi-mitv-4k --launch

# Fire TV con su IP
bash app/port/scripts/install_adb.sh --target firetv-aftka --connect 192.168.1.40:5555

# Emulador genérico con debug (build output)
bash app/port/scripts/install_adb.sh --target generic --variant debug --launch

# Windows: wrapper que localiza Git Bash (WSL bash no sirve para rutas Windows)
pwsh -NoProfile -File app/port/scripts/install_adb.ps1 --target xiaomi-mitv-4k --dry-run
```

Códigos de salida: `0` instalado y verificado; `2` uso/target; `3` adb/dispositivo; `4` ABI no
resuelta; `5` APK no encontrado; `6` `adb install` sin `Success`; `7` paquete no verificado.

Validación ejecutada en host (sin dispositivo): `bash -n` exit 0; `--help` exit 0; argumento inválido
exit 2; `firetv-aftka` sin dirección exit 2. **No se ha instalado en ningún dispositivo en G7-a**:
el runtime Xiaomi está en uso por G2-bis/G4 y cualquier PASS corresponde a esas tareas.

## 8. Reglas de seguridad

1. Nunca commitear el keystore ni `keystore.properties`; ambos están fuera del índice por
   `.gitignore` (comprobado con `git check-ignore -v`).
2. Las contraseñas no se imprimen en logs, ni se pasan por la línea de comandos visible: `keytool`
   usa `-storepass:file` con un temporal borrado al terminar.
3. `dist/` no se versiona.
4. En CI, inyectar el keystore como secreto del runner y generar `keystore.properties` en tiempo de
   build (nunca en el repo). Sin secreto, el build debe seguir produciendo release unsigned.
5. El certificado actual (`e1885ea2…c9d4029`) es la identidad de actualizaciones: cualquier APK
   futuro instalado como update debe firmarse con esta misma clave.

## 9. Pendiente para cerrar G7 (no reclamado)

- CI que genere y verifique la release firmada sin exponer secretos.
- `docs/QA_REPORT.md` con la matriz estática y la procedencia de artefactos.
- Instalación/arranque/verificación **en dispositivo** de los APK firmados (G7-a solo verificó en
  host): sin ADB no hay PASS.
- Política de `versionCode`/`versionName` para actualizaciones y retención de `mapping.txt`.
- Publicación (Play Store u otro canal) si el proyecto la requiere; hoy es side-load.
