#Requires -Version 5.1
<#
.SYNOPSIS
  Resolve (or list) the BASE debug APK the device harness will install.

.DESCRIPTION
  The t13 build has base/full flavors and per-ABI splits, so there is no single
  app-debug.apk. This script is the documented, testable front door to
  Resolve-HarnessApkPath:

    -ApkPath <file>   explicit override (must exist)
    -Abi <a,b>        use these ABI(s) instead of reading the device
    (no -Abi)         try the connected target and read ro.product.cpu.abilist
    -ListCandidates   print every base debug candidate and exit

  Resolution order (same as install.ps1 / gms-check.ps1):
    1. -ApkPath;
    2. a universal APK under app/build/outputs/apk/base/debug, if the build made one;
    3. the split matching the device ABI list, in device order
       (arm64-v8a / armeabi-v7a / x86_64 expected from t13's splits).
  On ambiguity or a missing split it exits 2 and lists the candidates; it never
  falls back to the removed pre-flavor app/build/outputs/apk/debug/app-debug.apk.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/resolve-apk.ps1 -ListCandidates

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/resolve-apk.ps1 -Abi arm64-v8a

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/resolve-apk.ps1 -Target firetv-aftka
#>
[CmdletBinding()]
param(
  [string]$ApkPath = '',
  [string]$Abi = '',
  [string]$Target = 'xiaomi-mitv-4k',
  [string]$Serial = '',
  [string]$Adb = '',
  [string]$MiTvAddress = '192.168.1.2:5555',
  [string]$FireTvAddress = '',
  [switch]$SkipConnect,
  [int]$ProbeTimeoutSeconds = 20,
  [string]$ApkRoot = '',
  [switch]$ListCandidates
)

$ErrorActionPreference = 'Stop'

try {
  . "$PSScriptRoot\common.ps1"

  $root = $ApkRoot
  if (-not $root) { $root = $script:DefaultApkRoot }

  Write-Output '== resolve-apk =='
  Write-Output ("apk root  : {0}" -f $root)
  Write-Output ("layout    : base\debug\app-base-<abi>-debug.apk (universal if the build makes one)")

  $candidates = @(Get-HarnessApkCandidates -ApkRoot $root -Flavor 'base' -BuildType 'debug')
  Write-Output ("candidates: {0}" -f $candidates.Count)
  foreach ($c in $candidates) {
    Write-Output ("  {0}  {1} MB  abi={2}  universal={3}" -f $c.Name, [math]::Round($c.Bytes / 1MB, 2), $c.Abi, $c.IsUniversal)
  }

  if ($ListCandidates.IsPresent) {
    if ($candidates.Count -eq 0) { Write-Output 'RESULT: NO CANDIDATES'; exit 2 }
    Write-Output 'RESULT: CANDIDATES LISTED'
    exit 0
  }

  $abiList = @()
  if ($Abi) {
    $abiList = @($Abi -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ })
    Write-Output ("abis      : {0} (from -Abi)" -f ($abiList -join ', '))
  }

  if (-not $ApkPath -and $abiList.Count -eq 0) {
    try {
      $adbPath = Resolve-AdbPath -Adb $Adb
      $device = Resolve-TargetDevice -AdbPath $adbPath -Target $Target -Serial $Serial `
        -SkipConnect:$SkipConnect -MiTvAddress $MiTvAddress -FireTvAddress $FireTvAddress `
        -ProbeTimeoutSeconds $ProbeTimeoutSeconds
      $abiList = @(Get-DeviceAbiList -Device $device)
      Write-Output ("device    : {0} ({1}) abis={2}" -f $device.Model, $device.Serial, ($abiList -join ', '))
    } catch {
      Write-Output ("device    : unavailable ({0})" -f ($_.Exception.Message -split "`r?`n")[0])
      Write-Output 'Pass -Abi <abi> or -ApkPath <file> to resolve without a device.'
      Write-Output 'RESULT: NO DEVICE AND NO ABI'
      exit 2
    }
  }

  $resolved = Resolve-HarnessApkPath -ApkPath $ApkPath -AbiList $abiList -ApkRoot $root
  $apk = Get-Item -LiteralPath $resolved
  Write-Output ("RESULT: RESOLVED {0}" -f $apk.FullName)
  Write-Output ("bytes     : {0} ({1} MB)" -f $apk.Length, [math]::Round($apk.Length / 1MB, 2))
  exit 0
} catch {
  Write-Output ("ERROR: " + $_.Exception.Message)
  exit 2
}
