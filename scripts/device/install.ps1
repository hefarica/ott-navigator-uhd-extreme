#Requires -Version 5.1
<#
.SYNOPSIS
  Install the debug APK on one of the three acceptance targets and verify it.

.DESCRIPTION
  Steps, all from real adb output:
    1. resolve the target device (identity: MiTV_AFMU1 / AFTKA / any non-stick),
    2. print connected model, manufacturer and sdk,
    3. `adb install -r -g <apk>` (unless -NoReplace / -NoGrant),
    4. verify the package with `adb shell pm list packages` (host-side filter on
       'uhdextreme') and `adb shell pm path <pkg>`,
    5. write raw output + a summary.json into docs/devices/<target>/install-<stamp>/.

  When no device is online it exits 2 and prints the raw `adb devices -l` output
  and the raw adb error. It never prints a model/sdk it did not read from a device.

.PARAMETER Target
  xiaomi-mitv-4k | firetv-aftka | generic (default xiaomi-mitv-4k).

.PARAMETER ApkPath
  Explicit APK override. Default: resolved from the t13 output layout for the
  target's ABI — universal APK if present, otherwise
  app/port/app/build/outputs/apk/base/debug/app-base-<abi>-debug.apk.
  Ambiguity or a missing split fails with the candidate list; it never falls
  back to the removed pre-flavor app-debug.apk.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/install.ps1 -Target xiaomi-mitv-4k
#>
[CmdletBinding()]
param(
  [string]$Target = 'xiaomi-mitv-4k',
  [string]$Serial = '',
  [string]$Adb = '',
  [string]$ApkPath = '',
  [string]$MiTvAddress = '192.168.1.2:5555',
  [string]$FireTvAddress = '',
  [switch]$SkipConnect,
  [int]$ProbeTimeoutSeconds = 20,
  [switch]$NoReplace,
  [switch]$NoGrant,
  [string]$EvidenceRoot = ''
)

$ErrorActionPreference = 'Stop'

try {
  . "$PSScriptRoot\common.ps1"

  Write-Output '== install =='
  Write-Output ("timestamp : {0}" -f (Get-Date).ToString('o'))
  $adbPath = Resolve-AdbPath -Adb $Adb
  Write-Output ("adb       : {0}" -f $adbPath)

  $device = Resolve-TargetDevice -AdbPath $adbPath -Target $Target -Serial $Serial `
    -SkipConnect:$SkipConnect -MiTvAddress $MiTvAddress -FireTvAddress $FireTvAddress `
    -ProbeTimeoutSeconds $ProbeTimeoutSeconds

  Write-Output ("target    : {0}" -f $Target)
  Write-Output ("serial    : {0}" -f $device.Serial)
  Write-Output ("model     : {0}" -f $device.Model)
  Write-Output ("manufacturer: {0}" -f $device.Manufacturer)
  Write-Output ("sdk       : {0}" -f $device.Sdk)

  # Resolve the BASE debug APK for this device: -ApkPath wins, else universal,
  # else the ABI split matching ro.product.cpu.abilist (t13 layout).
  $abiList = @(Get-DeviceAbiList -Device $device)
  Write-Output ("abis      : {0}" -f $(if ($abiList.Count -gt 0) { $abiList -join ', ' } else { '(none reported)' }))
  try {
    $ApkPath = Resolve-HarnessApkPath -ApkPath $ApkPath -AbiList $abiList
  } catch {
    throw ("Cannot resolve the base debug APK for this target.`n" + $_.Exception.Message)
  }
  if (-not (Test-Path -LiteralPath $ApkPath -PathType Leaf)) {
    throw "APK not found after resolution: $ApkPath"
  }
  $apk = Get-Item -LiteralPath $ApkPath
  Write-Output ("apk       : {0} ({1} MB)" -f $apk.FullName, [math]::Round($apk.Length / 1MB, 2))

  $installArgs = @('-s', $device.Serial, 'install')
  if (-not $NoReplace.IsPresent) { $installArgs += '-r' }
  if (-not $NoGrant.IsPresent) { $installArgs += '-g' }
  $installArgs += $apk.FullName

  $install = Invoke-AdbRun -AdbPath $adbPath -AdbArgs $installArgs -TimeoutMs 300000
  $installText = ($install.Output + $install.Error).TrimEnd()
  Show-ResultBlock -Title 'adb install -r -g' -Text $installText

  if ($install.TimedOut) { throw "adb install timed out after 300 s.`nraw output:`n$installText" }
  if ($install.ExitCode -ne 0 -or $installText -notmatch 'Success') {
    throw "adb install did not report Success (exit=$($install.ExitCode)).`nraw output:`n$installText"
  }

  # Verification 1: package list, host-side findstr equivalent.
  $pmList = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand 'pm list packages' -TimeoutMs 30000
  $pmRaw = $pmList.Output.TrimEnd()
  $matching = @($pmRaw -split "`r?`n" | Where-Object { $_ -match 'uhdextreme' })
  Show-ResultBlock -Title "pm list packages | findstr uhdextreme" -Text ($matching -join [Environment]::NewLine)
  if ($matching.Count -eq 0) {
    throw "Package not present after install: `adb shell pm list packages` has no line containing 'uhdextreme'."
  }

  # Verification 2: APK path on device.
  $pmPath = Invoke-AdbShell -AdbPath $adbPath -Serial $device.Serial -ShellCommand "pm path $($script:HarnessPackage)" -TimeoutMs 20000
  $pmPathText = ($pmPath.Output + $pmPath.Error).TrimEnd()
  Show-ResultBlock -Title "pm path $($script:HarnessPackage)" -Text $pmPathText
  if ($pmPathText -notmatch '^package:') {
    throw "pm path did not return a package path for $($script:HarnessPackage).`nraw output:`n$pmPathText"
  }

  $evidenceDir = New-EvidenceDir -Target $Target -Kind 'install' -EvidenceRoot $EvidenceRoot
  $report = New-Object System.Collections.Generic.List[string]
  $report.Add("install report $(Get-Date -Format o)")
  $report.Add("target=$Target serial=$($device.Serial) model=$($device.Model) manufacturer=$($device.Manufacturer) sdk=$($device.Sdk)")
  $report.Add("apk=$($apk.FullName) bytes=$($apk.Length)")
  $report.Add("")
  $report.Add("`$ adb install -r -g <apk>")
  $report.Add($installText)
  $report.Add("")
  $report.Add("`$ adb shell pm list packages | findstr uhdextreme")
  $report.Add(($matching -join [Environment]::NewLine))
  $report.Add("")
  $report.Add("`$ adb shell pm path $($script:HarnessPackage)")
  $report.Add($pmPathText)
  [void](Save-EvidenceText -Path (Join-Path $evidenceDir 'install.txt') -Text ($report -join [Environment]::NewLine))
  [void](Save-EvidenceJson -Path (Join-Path $evidenceDir 'summary.json') -Object ([ordered]@{
        kind         = 'install'
        at           = (Get-Date).ToString('o')
        target       = $Target
        serial       = $device.Serial
        model        = $device.Model
        manufacturer = $device.Manufacturer
        sdk          = $device.Sdk
        apk          = $apk.FullName
        apkBytes     = $apk.Length
        installExit  = $install.ExitCode
        replace      = (-not $NoReplace.IsPresent)
        grant        = (-not $NoGrant.IsPresent)
        pmMatch      = ($matching -join ';')
        pmPath       = $pmPathText
        ok           = $true
      }))

  Write-Output ("RESULT: INSTALLED on {0} ({1})" -f $device.Model, $device.Serial)
  Write-Output ("evidence  : {0}" -f $evidenceDir)
  exit 0
} catch {
  Write-Output ("ERROR: " + $_.Exception.Message)
  exit 2
}
