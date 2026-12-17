param(
    [Parameter(Mandatory=$true)][string] $JsonJar,
    [string] $Repo = (Get-Location).Path
)
$ErrorActionPreference = "Stop"
$javaDir = Join-Path $Repo "app/src/main/java/com/hfrc/ottnavigator/lab"
$manifest = Join-Path $Repo "scripts/flujo924/lab/lab-4.json"
$build = Join-Path $Repo "build/pruebas924/av"
New-Item -Force -ItemType Directory -Path $build | Out-Null
$classpath = "$JsonJar;$build"
$files = @("AvSyncGuard","HeadPairs","AudioSync","OutputClocks","SlewPcm","AvTrace","Presentation924") |
    ForEach-Object { Join-Path $javaDir "$_.java" }
$platform=Join-Path $PSScriptRoot "Platform.java"
if (-not (Test-Path $platform)) { $platform=Join-Path $PSScriptRoot "../fixtures/Platform.java" }
$files += $platform,(Join-Path $PSScriptRoot "PruebaAv.java"),(Join-Path $PSScriptRoot "AvSync924Test.java")
& javac -encoding UTF-8 --release 17 -classpath $JsonJar -d $build @files
if ($LASTEXITCODE -ne 0) { throw "F2 javac error $LASTEXITCODE" }
& java "-Djava.io.tmpdir=$build" -cp $classpath com.hfrc.ottnavigator.lab.PruebaAv
if ($LASTEXITCODE -ne 0) { throw "PruebaAv error $LASTEXITCODE" }
& java "-Djava.io.tmpdir=$build" -cp $classpath com.hfrc.ottnavigator.lab.AvSync924Test $manifest
if ($LASTEXITCODE -ne 0) { throw "AvSync924Test error $LASTEXITCODE" }
