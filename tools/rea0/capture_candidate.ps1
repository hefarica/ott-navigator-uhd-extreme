#requires -Version 5.1
<#
.SYNOPSIS
  Captura el Home candidato en un dispositivo/emulador autorizado y ejecuta el verificador.
.DESCRIPTION
  No se ejecuta por sí solo: exige UHD_UI_AUTHORIZED=1 y un serial explícito. No abre streams,
  no toca el proveedor, no cambia la resolución del dispositivo y no modifica el APK.
  Uso (solo con reserva de UI concedida):
    $env:UHD_UI_AUTHORIZED="1"
    pwsh -NoProfile -File tools/rea0/capture_candidate.ps1 -Serial emulator-5568 `
      -Apk app/build/outputs/apk/base/release/app-base-x86_64-release.apk
#>
param(
    [Parameter(Mandatory = $true)][string]$Serial,
    [Parameter(Mandatory = $true)][string]$Apk,
    [string]$OutDir = "docs/devices/emulator-ott33/t60-retry",
    [string]$Contract = "",
    [string]$Verifier = ""
)

$ErrorActionPreference = "Stop"
# t69: the verifier and the Visual SSOT contract now live in the repo; no Downloads dependency.
if ([string]::IsNullOrWhiteSpace($Contract)) {
    $Contract = Join-Path $PSScriptRoot "..\HOME-LAYOUT-CONTRACT.json"
}
if ([string]::IsNullOrWhiteSpace($Verifier)) {
    $Verifier = Join-Path $PSScriptRoot "..\verify-home-layout.py"
}
if ($env:UHD_UI_AUTHORIZED -ne "1") {
    throw "UI_NOT_AUTHORIZED: exporta UHD_UI_AUTHORIZED=1 solo con una reserva de UI concedida."
}
foreach ($f in @($Apk, $Contract, $Verifier)) {
    if (-not (Test-Path $f)) { throw "missing required file: $f" }
}
$adb = Get-Command adb -ErrorAction SilentlyContinue
if (-not $adb) { throw "adb not found on PATH" }
$state = & adb -s $Serial get-state 2>&1
if ($state -notmatch "^device$") { throw "device $Serial is not ready: $state" }

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$pkg = "com.hfrc.ottnavigator.uhdextreme"
$activity = "$pkg/.MainActivity"

Write-Host "== install $Apk =="
& adb -s $Serial install -r $Apk
if ($LASTEXITCODE -ne 0) { throw "adb install failed" }

Write-Host "== launch Home =="
& adb -s $Serial shell am force-stop $pkg
& adb -s $Serial shell am start -W -n $activity
if ($LASTEXITCODE -ne 0) { throw "activity launch failed" }
Start-Sleep -Seconds 4

$wm = & adb -s $Serial shell wm size
$density = & adb -s $Serial shell wm density
$wm | Set-Content "$OutDir/wm-size.txt"
$density | Set-Content "$OutDir/wm-density.txt"
if ($wm -notmatch "1280x900") {
    Write-Warning "raster is not 1280x900; candidate verifier requires an equivalent aspect. Recorded: $wm"
}

Write-Host "== dump UI =="
& adb -s $Serial shell uiautomator dump /sdcard/uhd-home.xml
if ($LASTEXITCODE -ne 0) { throw "uiautomator dump failed" }
& adb -s $Serial pull /sdcard/uhd-home.xml "$OutDir/uhd-home.xml"
if ($LASTEXITCODE -ne 0) { throw "adb pull failed" }

Write-Host "== screenshot =="
& adb -s $Serial shell screencap -p /sdcard/uhd-home.png
if ($LASTEXITCODE -ne 0) { throw "screencap failed" }
& adb -s $Serial pull /sdcard/uhd-home.png "$OutDir/uhd-home.png"
if ($LASTEXITCODE -ne 0) { throw "adb pull png failed" }

Write-Host "== verify candidate =="
python $Verifier --mode candidate --contract $Contract --xml "$OutDir/uhd-home.xml" |
    Tee-Object -FilePath "$OutDir/verify-candidate.json"
$verifyExit = $LASTEXITCODE

$manifest = [ordered]@{
    serial = $Serial
    apk_sha256 = (Get-FileHash $Apk -Algorithm SHA256).Hash
    contract_sha256 = (Get-FileHash $Contract -Algorithm SHA256).Hash
    verifier_sha256 = (Get-FileHash $Verifier -Algorithm SHA256).Hash
    xml_sha256 = (Get-FileHash "$OutDir/uhd-home.xml" -Algorithm SHA256).Hash
    png_sha256 = (Get-FileHash "$OutDir/uhd-home.png" -Algorithm SHA256).Hash
    wm_size = "$wm"
    wm_density = "$density"
    verify_exit = $verifyExit
    rea0_gate = "OPEN"
    scope = "Home geometry/semantics only; no DPAD, effects, provider or device certification"
}
$manifest | ConvertTo-Json | Set-Content "$OutDir/manifest.json"
Write-Host "captured=$OutDir verify_exit=$verifyExit"
exit $verifyExit
