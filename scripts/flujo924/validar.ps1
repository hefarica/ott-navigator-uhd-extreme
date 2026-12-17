param(
    [Parameter(Mandatory=$true)][string]$JsonJar,
    [string]$Base923=(Join-Path $env:USERPROFILE 'Downloads\Cristal-923-Lab\Cristal-923-APE-90523-Lab.apk')
)
# Run from the project root. Never issues ADB commands to a real device.
$ErrorActionPreference='Stop'
if(!(Test-Path '.\scripts\gradle_locked.ps1')){ throw 'Ejecutar en la raiz del repositorio.' }
if(!$env:ANDROID_HOME){$env:ANDROID_HOME=Join-Path $env:LOCALAPPDATA 'Android\Sdk'}
if((Get-FileHash $JsonJar).Hash -ne '3CF6CD6892E32E2B4C1C39E0F52F5248A2F5B37646FDFBB79A66B46B618414ED'){throw 'org.json inesperado'}
if((Get-FileHash $Base923).Hash -ne '576536624109eadbe2cfd42ab1afa3cedc49a8c2505b077d9c48c686b7cd60cd'){throw 'La entrada debe ser la 923AP original.'}
function Assert-CristalPassed([string] $Name) {
    if($LASTEXITCODE -ne 0){ throw "Fallo $Name con codigo $LASTEXITCODE" }
}
python -I scripts/flujo924/migrar.py --base $Base923 --check
Assert-CristalPassed 'migracion'
& powershell.exe -NoProfile -File .\scripts\gradle_locked.ps1 -Tasks ':app:testBaseDebugUnitTest :core:net:testDebugUnitTest :app:classpath924' -ExtraArguments '--init-script scripts/flujo924/dependencias.gradle --offline --max-workers=3 --console=plain'
Assert-CristalPassed 'Gradle'
$pruebas=Join-Path $PSScriptRoot 'pruebas'
& powershell.exe -NoProfile -File "$pruebas\F2\F2.ps1" -JsonJar $JsonJar
Assert-CristalPassed 'Audio'
python -I -B "$pruebas\F3\run.py"
Assert-CristalPassed 'Guia'
python -B epg/test_epg_adapter.py
Assert-CristalPassed 'Adaptador'
python -I -B epg/comprobar.py --prueba
Assert-CristalPassed 'Enlace SQL JVM'
$cat=Join-Path (Get-Location) 'build\pruebas924\catalogo'
New-Item -ItemType Directory -Force -Path $cat | Out-Null
javac -encoding UTF-8 --release 17 -d $cat app/src/main/java/cristal/metadata/CristalMetadata.java app/src/main/java/cristal/metadata/CatalogStore.java "$pruebas\Catalogo\PruebaCatalogo924.java"
Assert-CristalPassed 'Compilacion catalogo'
java -cp $cat cristal.metadata.PruebaCatalogo924 $Base923 scripts/flujo924/lab
Assert-CristalPassed 'Catalogo'
foreach($suite in 'F7','F8'){
    & powershell.exe -NoProfile -File "$pruebas\$suite\$suite.ps1"
    Assert-CristalPassed $suite
}
python -I -B scripts/flujo924/test_medir_f8.py
Assert-CristalPassed 'ADB simulado'
python -I scripts/flujo924/empaquetar.py
Assert-CristalPassed 'Firma y alineacion'
python -I scripts/flujo924/probar.py $JsonJar
Assert-CristalPassed 'Arranque e integridad'
$apk='app\build\outputs\cristal924\Cristal-924-APE-90524-Lab.apk'
python -I scripts/flujo924/enlaces.py $apk
Assert-CristalPassed 'DEX'
& "$env:ANDROID_HOME\build-tools\36.0.0\aapt2.exe" dump badging $apk | Select-String "^package:|^sdkVersion:|^targetSdkVersion:|^application-label:"
Assert-CristalPassed 'Manifiesto'
Get-FileHash $apk

