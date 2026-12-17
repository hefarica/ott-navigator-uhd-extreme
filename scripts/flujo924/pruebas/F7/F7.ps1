param([string] $Repo = (Get-Location).Path)
$ErrorActionPreference = "Stop"
$base = Join-Path $Repo "app/src/main/java/com/hfrc/ottnavigator/lab/Cadence924.java"
$test = Join-Path $PSScriptRoot "Cadence924Test.java"
$build = Join-Path $Repo "build/pruebas924/afr"
New-Item -ItemType Directory -Force -Path $build | Out-Null
& javac -encoding UTF-8 --release 17 -d $build $base $test
if ($LASTEXITCODE -ne 0) { throw "F7 javac $LASTEXITCODE" }
& java -cp $build com.hfrc.ottnavigator.lab.Cadence924Test
if ($LASTEXITCODE -ne 0) { throw "F7 cadence test $LASTEXITCODE" }
