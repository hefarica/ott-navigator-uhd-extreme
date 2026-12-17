# Cristal 924AP · Procedimiento de comprobación y reversión

## Prueba completa sin proveedor

En PowerShell, desde la misma PC, la siguiente secuencia reconstruye la APK en `app\build\outputs\cristal924`. Conserva la copia entregada en Descargas. El proceso usa las bibliotecas locales y no abre sesiones de televisión. No ejecutar en paralelo con otra compilación de este proyecto.

```powershell
$repo = Join-Path $env:USERPROFILE 'Documents\Craft Anything\Cristal-924'
Set-Location -LiteralPath $repo
$src = Join-Path $env:USERPROFILE 'Downloads\Cristal-923-Lab\Cristal-923-APE-90523-Lab.apk'
$bak = Join-Path $env:USERPROFILE 'Downloads\Cristal-923-Respaldo\Cristal-923-APE-90523-Lab.apk'
$json = Join-Path $env:USERPROFILE 'Documents\Craft Anything\Cristal-audio-921-20261216\.git\sky\orgjson923.jar'
$env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$bt = Join-Path $env:ANDROID_HOME 'build-tools\36.0.0'
$apk = 'app\build\outputs\cristal924\Cristal-924-APE-90524-Lab.apk'
git status -sb
Get-FileHash $src,$bak,$json
powershell.exe -NoProfile -File .\scripts\flujo924\validar.ps1 -JsonJar $json
if ($LASTEXITCODE -ne 0) { throw 'Revisar el primer control fallido' }
```

El entorno requiere JDK 17, Gradle del repositorio, SDK y Build Tools 36, NDK 27.3.13750724, dexlib2 del SDK y Python 3. La verificación comprueba el archivo de entrada y el certificado antes de utilizar la firma del PC. Las pruebas no generan claves de sustitución.

## Aislar una fase

Usar las variables anteriores y la raíz del proyecto. La comprobación estática F0 conserva el listado de llamadas originales en `evidence/F0_grep.txt`. El lector `enlaces.py` está configurado para exigir las 35 conexiones de 924. Si se le da como entrada la 923, se espera que indique referencias ausentes.

```powershell
# F0
Get-FileHash $src
& "$bt\aapt2.exe" dump badging $src
& "$bt\apksigner.bat" verify --verbose --print-certs $src

# F1 y compilación compartida
python -I scripts/flujo924/migrar.py --check
powershell.exe -NoProfile -File .\scripts\gradle_locked.ps1 -Tasks ':app:testBaseDebugUnitTest :core:net:testDebugUnitTest :app:classpath924' -ExtraArguments '--init-script scripts/flujo924/dependencias.gradle --offline --max-workers=3 --console=plain'
python -I scripts/flujo924/empaquetar.py
python -I scripts/flujo924/probar.py $json

# F2
powershell.exe -NoProfile -File .\scripts\flujo924\pruebas\F2\F2.ps1 -JsonJar $json

# F3 y renovación automática
python -I -B scripts/flujo924/pruebas/F3/run.py
python -B epg/test_epg_adapter.py
python -I -B epg/comprobar.py --prueba

# F4, F5, F6 y subtítulos de F7, con la suite completa
powershell.exe -NoProfile -File .\scripts\gradle_locked.ps1 -Tasks ':app:testBaseDebugUnitTest' -ExtraArguments '--offline --max-workers=3 --console=plain'

# F7 y F8
powershell.exe -NoProfile -File .\scripts\flujo924\pruebas\F7\F7.ps1
powershell.exe -NoProfile -File .\scripts\flujo924\pruebas\F8\F8.ps1
python -I -B scripts/flujo924/test_medir_f8.py

# F9
python -I scripts/flujo924/enlaces.py $apk
& "$bt\aapt2.exe" dump badging $apk
& "$bt\zipalign.exe" -c -P 16 4 $apk
& "$bt\apksigner.bat" verify --verbose --print-certs $apk
Get-FileHash $apk
```

`ChannelNavigatorTest` y `GuideLogicTest` comprueban navegación y guía. `Ajustes924Test`, `Plazo924Test` y `CaptionTiming924Test` cubren controles, espera cancelable y subtítulos. Los informes JUnit quedan en `app/build/test-results/testBaseDebugUnitTest` y `core/net/build/test-results/testDebugUnitTest`. Ejecutar el procedimiento completo después de una prueba aislada.

## Validación en televisión

Con el equipo autorizado y el proveedor disponible, instalar únicamente el paquete nuevo ya verificado. Antes de reproducir una señal real, confirmar que no haya una sesión de reproducción concurrente. Usar la cuenta habitual en la app, esperar la carga y abrir **Probar EPG**. Registrar el numerador y el total de canales en 12 h, la fuente, la fecha de la copia y el próximo intento. Probar el retorno de suspensión y la recuperación de un fallo de actualización. Conservar la programación disponible al simular el fallo.

La matriz A/B y los comandos individuales de captura sin cambios de pantalla están en `scripts/flujo924/F8-Guia.md`. El archivo `F8-Informe-vacio.md` contiene los campos de aceptación. No sustituir las marcas de presentación por los tiempos de la interfaz. El instrumento valora cada sesión por separado.

## Reversión

- Para volver al uso anterior, salir de Cristal924-AP y abrir la 923 instalada. No hay que limpiar datos.
- Para comparar fuentes sin afectar el trabajo actual, crear otra carpeta con `git worktree add --detach ..\Cristal-923-Comparacion 278a63e` si esa carpeta está libre. El commit de base 923AP es `afcc795`.
- Para revisar cada cambio, consultar `evidence/924/Cambios-924.tsv` y `git show COMMIT -- RUTA` usando la revisión y la ruta de la fila. En caso de discrepancia, conservar la evidencia y no instalar el candidato.
