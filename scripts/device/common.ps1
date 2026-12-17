#Requires -Version 5.1
<#
.SYNOPSIS
  Shared helpers for the OTT Navigator UHD Extreme device harness.

.DESCRIPTION
  Dot-source this file from every device script:

      . "$PSScriptRoot\common.ps1"

  It never invents device data. Every helper either returns bytes/text that adb
  actually produced, or throws a DeviceFailure whose message contains the raw
  `adb devices -l` output and the raw adb client error. Callers catch that and
  exit non-zero.

  Constants here are protocol identifiers (package, activity, log tag), not
  fixture paths or LAN addresses: those are script parameters.
#>

$script:HarnessPackage = 'com.hfrc.ottnavigator.uhdextreme'
$script:HarnessActivity = 'com.hfrc.ottnavigator.uhdextreme/.MainActivity'
$script:HarnessStatsTag = 'UHDSTATS'
$script:HarnessTestUrlExtra = 'uhdextreme.test.url'
$script:HarnessTestChannelsExtra = 'uhdextreme.test.channels'
$script:HarnessSnapshotAction = 'com.hfrc.ottnavigator.uhdextreme.TEST_SNAPSHOT'

# app/port/scripts/device/common.ps1 -> app/port
$script:PortRoot = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
# Since t13 :app has base/full flavors and per-ABI splits; there is no single
# app-debug.apk. Resolve-HarnessApkPath picks the base debug APK for the device.
$script:DefaultApkRoot = Join-Path $script:PortRoot 'app\build\outputs\apk'
$script:DefaultEvidenceRoot = Join-Path $script:PortRoot 'docs\devices'

# --------------------------------------------------------------------- errors

function New-DeviceFailure {
  param(
    [Parameter(Mandatory = $true)][string]$Context,
    [string]$AdbPath = '',
    [string]$Serial = ''
  )
  $lines = New-Object System.Collections.Generic.List[string]
  $lines.Add("No usable ADB device: $Context")
  if ($AdbPath) {
    $devices = Invoke-AdbRun -AdbPath $AdbPath -AdbArgs @('devices', '-l') -TimeoutMs 15000
    $lines.Add('')
    $lines.Add('raw `adb devices -l`:')
    $raw = $devices.Output.TrimEnd()
    if (-not $raw) { $raw = '(empty output)' }
    foreach ($line in ($raw -split "`r?`n")) { $lines.Add("  $line") }
    if ($devices.Error.Trim()) {
      $lines.Add('raw adb stderr:')
      foreach ($line in ($devices.Error.TrimEnd() -split "`r?`n")) { $lines.Add("  $line") }
    }
    if ($Serial) {
      $state = Invoke-AdbRun -AdbPath $AdbPath -AdbArgs @('-s', $Serial, 'get-state') -TimeoutMs 15000
      $lines.Add('')
      $lines.Add("raw ``adb -s $Serial get-state``:")
      $stateText = ($state.Output + $state.Error).Trim()
      if (-not $stateText) { $stateText = "(empty output, exit=$($state.ExitCode))" }
      foreach ($line in ($stateText -split "`r?`n")) { $lines.Add("  $line") }
    }
  }
  return ($lines -join [Environment]::NewLine)
}

function Resolve-AdbPath {
  param([string]$Adb = '')
  $candidates = New-Object System.Collections.Generic.List[string]
  if ($Adb) { $candidates.Add($Adb) }
  if ($env:ADB) { $candidates.Add($env:ADB) }
  $candidates.Add('C:\Android\platform-tools\adb.exe')
  if ($env:ANDROID_HOME) { $candidates.Add((Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe')) }
  if ($env:ANDROID_SDK_ROOT) { $candidates.Add((Join-Path $env:ANDROID_SDK_ROOT 'platform-tools\adb.exe')) }
  foreach ($c in $candidates) {
    if ($c -and (Test-Path -LiteralPath $c -PathType Leaf)) { return (Resolve-Path -LiteralPath $c).Path }
  }
  $cmd = Get-Command adb -ErrorAction SilentlyContinue
  if ($cmd) { return $cmd.Source }
  throw 'adb not found. Pass -Adb <path to adb.exe> or install platform-tools.'
}

function Resolve-FfmpegPath {
  param([string]$Ffmpeg = '')
  $candidates = New-Object System.Collections.Generic.List[string]
  if ($Ffmpeg) { $candidates.Add($Ffmpeg) }
  if ($env:FFMPEG) { $candidates.Add($env:FFMPEG) }
  $cmd = Get-Command ffmpeg -ErrorAction SilentlyContinue
  if ($cmd) { return $cmd.Source }
  $winget = 'C:\Users\HFRC\AppData\Local\Microsoft\WinGet\Packages'
  if (Test-Path -LiteralPath $winget) {
    $found = Get-ChildItem -LiteralPath $winget -Recurse -Filter 'ffmpeg.exe' -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($found) { return $found.FullName }
  }
  foreach ($c in $candidates) {
    if ($c -and (Test-Path -LiteralPath $c -PathType Leaf)) { return $c }
  }
  throw 'ffmpeg not found. Pass -Ffmpeg <path to ffmpeg.exe> or put ffmpeg on PATH.'
}

function Resolve-PythonPath {
  param([string]$Python = '')
  $candidates = New-Object System.Collections.Generic.List[string]
  if ($Python) { $candidates.Add($Python) }
  if ($env:PYTHON) { $candidates.Add($env:PYTHON) }
  foreach ($c in $candidates) {
    if ($c -and (Test-Path -LiteralPath $c -PathType Leaf)) { return (Resolve-Path -LiteralPath $c).Path }
  }
  $cmd = Get-Command python -ErrorAction SilentlyContinue
  if ($cmd) { return $cmd.Source }
  $cmd = Get-Command py -ErrorAction SilentlyContinue
  if ($cmd) { return $cmd.Source }
  throw 'python not found. Pass -Python <path to python.exe> or put python on PATH.'
}

# --------------------------------------------------------------- APK resolver
# t13 output layout: app/port/app/build/outputs/apk/<flavor>/<buildType>/app-<flavor>-<abi>-<buildType>.apk
# No universal APK is produced (splits.abi universalApk=false). The resolver is the
# only default APK source: no script may carry a hardcoded stale APK path.

function Get-DeviceAbiList {
  param($Device)
  $list = New-Object System.Collections.Generic.List[string]
  if ($Device -and $Device.Props) {
    $abilist = [string](Get-PropValue $Device.Props 'ro.product.cpu.abilist')
    if ($abilist) {
      foreach ($piece in ($abilist -split ',')) {
        $trimmed = $piece.Trim().ToLowerInvariant()
        if ($trimmed) { $list.Add($trimmed) }
      }
    }
    if ($list.Count -eq 0) {
      $abi = [string](Get-PropValue $Device.Props 'ro.product.cpu.abi')
      if ($abi) { $list.Add($abi.Trim().ToLowerInvariant()) }
    }
  }
  return $list.ToArray()
}

function Get-HarnessApkCandidates {
  param(
    [string]$ApkRoot = '',
    [string]$Flavor = 'base',
    [string]$BuildType = 'debug'
  )
  if (-not $ApkRoot) { $ApkRoot = $script:DefaultApkRoot }
  $dir = Join-Path (Join-Path $ApkRoot $Flavor) $BuildType
  $result = @()
  if (-not (Test-Path -LiteralPath $dir -PathType Container)) { return $result }
  foreach ($file in (Get-ChildItem -LiteralPath $dir -File -Filter '*.apk' -ErrorAction SilentlyContinue | Sort-Object Name)) {
    $name = $file.Name
    if ($name -notmatch ('^app-' + [regex]::Escape($Flavor) + '-')) { continue }
    $isUniversal = $name -match '(?i)universal'
    $abi = ''
    $m = [regex]::Match($name, '^app-[^-]+-(?<mid>.+)-(?<type>debug|release)(?:-[^.]+)?\.apk$')
    if ($m.Success -and $m.Groups['type'].Value -eq $BuildType) {
      if (-not $isUniversal) { $abi = $m.Groups['mid'].Value.ToLowerInvariant() }
    } elseif (-not $isUniversal) {
      continue
    }
    $result += [pscustomobject]@{
      Path        = $file.FullName
      Name        = $name
      Abi         = $abi
      IsUniversal = [bool]$isUniversal
      Bytes       = $file.Length
    }
  }
  return $result
}

function Format-ApkCandidates {
  param($Candidates)
  if (-not $Candidates -or $Candidates.Count -eq 0) { return '  (none)' }
  $lines = New-Object System.Collections.Generic.List[string]
  foreach ($c in $Candidates) {
    $lines.Add(("  {0}  ({1} MB, abi={2}, universal={3})" -f $c.Path, [math]::Round($c.Bytes / 1MB, 2), $c.Abi, $c.IsUniversal))
  }
  return ($lines -join [Environment]::NewLine)
}

function Resolve-HarnessApkPath {
  <#
    Resolves the BASE debug APK to install, in this order:
      1. -ApkPath (explicit override; must exist),
      2. a universal APK under <ApkRoot>\base\debug if the build produced one,
      3. the split matching the device's ABI list (first supported ABI wins),
         e.g. arm64-v8a -> app-base-arm64-v8a-debug.apk.
    Throws with the candidate list on an empty/ambiguous directory or an ABI with no split.
  #>
  param(
    [string]$ApkPath = '',
    [string[]]$AbiList = @(),
    [string]$ApkRoot = '',
    [string]$Flavor = 'base',
    [string]$BuildType = 'debug'
  )
  if ($ApkPath) {
    if (-not (Test-Path -LiteralPath $ApkPath -PathType Leaf)) {
      throw ("APK not found: {0}`nPass an existing -ApkPath, or omit it to resolve the {1} {2} APK from {3}." -f $ApkPath, $Flavor, $BuildType, $script:DefaultApkRoot)
    }
    return (Resolve-Path -LiteralPath $ApkPath).Path
  }
  if (-not $ApkRoot) { $ApkRoot = $script:DefaultApkRoot }
  $candidates = @(Get-HarnessApkCandidates -ApkRoot $ApkRoot -Flavor $Flavor -BuildType $BuildType)
  $candidateText = Format-ApkCandidates -Candidates $candidates
  if ($candidates.Count -eq 0) {
    throw ("No {0} {1} APK found under {2}.`nExpected one of: app-{0}-<abi>-{1}.apk or a universal APK.`nBuild it first: .\app\port\gradlew.bat -p app\port :app:assembleBaseDebug`n(or pass -ApkPath explicitly).`nCandidates:`n{3}" -f $Flavor, $BuildType, (Join-Path (Join-Path $ApkRoot $Flavor) $BuildType), $candidateText)
  }
  $universal = @($candidates | Where-Object { $_.IsUniversal })
  if ($universal.Count -eq 1) { return $universal[0].Path }
  if ($universal.Count -gt 1) {
    throw ("Ambiguous universal APKs under {0}. Pass -ApkPath explicitly.`nCandidates:`n{1}" -f (Join-Path (Join-Path $ApkRoot $Flavor) $BuildType), $candidateText)
  }
  if (-not $AbiList -or $AbiList.Count -eq 0) {
    throw ("Device ABI list is unavailable, so the {0} {1} split cannot be chosen.`nRe-run with a connected device, pass -Abi <abi>, or pass -ApkPath explicitly.`nCandidates:`n{2}" -f $Flavor, $BuildType, $candidateText)
  }
  $abiMap = @{
    'arm64-v8a'   = 'arm64-v8a'
    'armeabi-v7a' = 'armeabi-v7a'
    'armeabi'     = 'armeabi-v7a'
    'arm'         = 'armeabi-v7a'
    'x86_64'      = 'x86_64'
    'x86'         = 'x86'
  }
  foreach ($deviceAbi in $AbiList) {
    $key = ([string]$deviceAbi).Trim().ToLowerInvariant()
    $wanted = ''
    if ($abiMap.ContainsKey($key)) { $wanted = $abiMap[$key] } else { $wanted = $key }
    $match = @($candidates | Where-Object { -not $_.IsUniversal -and $_.Abi -eq $wanted })
    if ($match.Count -eq 1) { return $match[0].Path }
    if ($match.Count -gt 1) {
      throw ("Ambiguous {0} {1} APKs for ABI '{2}'. Pass -ApkPath explicitly.`nCandidates:`n{3}" -f $Flavor, $BuildType, $wanted, $candidateText)
    }
  }
  throw ("No {0} {1} split matches the device ABI list [{2}].`nPass -ApkPath explicitly, or build the matching split.`nCandidates:`n{3}" -f $Flavor, $BuildType, ($AbiList -join ', '), $candidateText)
}

# ------------------------------------------------------------- process runner

function ConvertTo-ProcessArgument {
  param([string]$Value)
  # Start-Process joins its -ArgumentList with spaces and does not quote, so any
  # argument with whitespace must arrive pre-quoted (paths with spaces, ffmpeg
  # filter expressions, ...). A value already wrapped in quotes is left alone:
  # Invoke-AdbShell owns the quoting of its single shell-command argument.
  if ($null -eq $Value) { return '""' }
  if ($Value -eq '') { return '""' }
  $alreadyQuoted = $Value.StartsWith('"') -and $Value.EndsWith('"')
  if (-not $alreadyQuoted -and $Value -match '\s') {
    $escaped = $Value -replace '(\\*)"', '$1$1\"'
    return '"' + $escaped + '"'
  }
  return $Value
}

function Invoke-ExeRun {
  param(
    [Parameter(Mandatory = $true)][string]$FilePath,
    [string[]]$Arguments = @(),
    [int]$TimeoutMs = 30000
  )
  $tag = [guid]::NewGuid().ToString('N')
  $outFile = Join-Path $env:TEMP "uhd-harness-$tag.out"
  $errFile = Join-Path $env:TEMP "uhd-harness-$tag.err"
  $output = ''
  $errorText = ''
  $exitCode = $null
  $timedOut = $false
  $processArgs = @($Arguments | ForEach-Object { ConvertTo-ProcessArgument ([string]$_) })
  try {
    $proc = Start-Process -FilePath $FilePath -ArgumentList $processArgs -NoNewWindow -PassThru `
      -RedirectStandardOutput $outFile -RedirectStandardError $errFile
    $finished = $proc.WaitForExit($TimeoutMs)
    if (-not $finished) {
      $timedOut = $true
      try { $proc.Kill() } catch { }
      try { [void]$proc.WaitForExit(5000) } catch { }
    } else {
      $exitCode = $proc.ExitCode
    }
    if (Test-Path -LiteralPath $outFile) { $output = (Get-Content -LiteralPath $outFile -Raw -ErrorAction SilentlyContinue) }
    if (Test-Path -LiteralPath $errFile) { $errorText = (Get-Content -LiteralPath $errFile -Raw -ErrorAction SilentlyContinue) }
    if ($null -eq $output) { $output = '' }
    if ($null -eq $errorText) { $errorText = '' }
  } finally {
    Remove-Item -LiteralPath $outFile, $errFile -Force -ErrorAction SilentlyContinue
  }
  return [pscustomobject]@{
    Output   = [string]$output
    Error    = [string]$errorText
    ExitCode = $exitCode
    TimedOut = $timedOut
    Command  = ($FilePath + ' ' + ($Arguments -join ' '))
  }
}

function Invoke-AdbRun {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [string[]]$AdbArgs = @(),
    [int]$TimeoutMs = 30000
  )
  return Invoke-ExeRun -FilePath $AdbPath -Arguments $AdbArgs -TimeoutMs $TimeoutMs
}

function Invoke-AdbShell {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Serial,
    [Parameter(Mandatory = $true)][string]$ShellCommand,
    [int]$TimeoutMs = 30000
  )
  # One argv element for the shell command so adb sends it to the device shell as
  # a whole command line (pipes/redirections stay on the device).
  $quoted = '"' + ($ShellCommand -replace '"', '\"') + '"'
  return Invoke-AdbRun -AdbPath $AdbPath -AdbArgs @('-s', $Serial, 'shell', $quoted) -TimeoutMs $TimeoutMs
}

function Invoke-AdbConnect {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Address,
    [int]$TimeoutMs = 20000
  )
  $run = Invoke-AdbRun -AdbPath $AdbPath -AdbArgs @('connect', $Address) -TimeoutMs $TimeoutMs
  return $run
}

# ------------------------------------------------------------- device listing

function Get-AdbDevices {
  param([Parameter(Mandatory = $true)][string]$AdbPath)
  $list = @()
  $run = Invoke-AdbRun -AdbPath $AdbPath -AdbArgs @('devices', '-l') -TimeoutMs 15000
  if ($run.TimedOut) {
    throw "adb devices -l timed out after 15 s.`nraw stderr:`n$($run.Error)"
  }
  $raw = $run.Output.TrimEnd()
  foreach ($line in ($run.Output -split "`r?`n")) {
    if (-not $line) { continue }
    if ($line -match '^List of devices attached') { continue }
    if ($line -match '^\*') { continue }
    if ($line.Trim() -eq '') { continue }
    $m = [regex]::Match($line, '^(?<serial>\S+)\s+(?<state>\S+)(?:\s+(?<rest>.*))?$')
    if (-not $m.Success) { continue }
    $props = @{}
    if ($m.Groups['rest'].Success) {
      foreach ($pm in [regex]::Matches($m.Groups['rest'].Value, '(?<k>[A-Za-z_]+):(?<v>\S+)')) {
        $props[$pm.Groups['k'].Value] = $pm.Groups['v'].Value
      }
    }
    $model = ''
    if ($props.ContainsKey('model')) { $model = $props['model'] }
    $list += [pscustomobject]@{ Serial = $m.Groups['serial'].Value; State = $m.Groups['state'].Value; Model = $model; Props = $props }
  }
  return [pscustomobject]@{ Devices = $list; Raw = $raw }
}

function Get-DevicePropsAll {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Serial,
    [int]$TimeoutMs = 20000
  )
  $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand 'getprop' -TimeoutMs $TimeoutMs
  if ($run.TimedOut) {
    throw "`adb -s $Serial shell getprop` timed out after $([math]::Round($TimeoutMs/1000)) s.`nraw stderr:`n$($run.Error)"
  }
  $props = @{}
  foreach ($line in ($run.Output -split "`r?`n")) {
    $m = [regex]::Match($line, '^\[(?<k>[^\]]+)\]: \[(?<v>.*)\]$')
    if ($m.Success) { $props[$m.Groups['k'].Value] = $m.Groups['v'].Value }
  }
  return [pscustomobject]@{ Props = $props; Raw = $run.Output; Stderr = $run.Error; ExitCode = $run.ExitCode }
}

function Get-PropValue {
  param($Props, [string]$Key)
  if ($Props -and $Props.ContainsKey($Key)) { return [string]$Props[$Key] }
  return ''
}

# ----------------------------------------------------------- target selection

function Connect-TargetAddress {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [string]$Address = '',
    [int]$ProbeTimeoutSeconds = 20
  )
  if (-not $Address) { return }
  $run = Invoke-AdbConnect -AdbPath $AdbPath -Address $Address -TimeoutMs ([Math]::Max(1000, $ProbeTimeoutSeconds * 1000))
  if ($run.TimedOut) {
    Write-Output ("  adb connect {0} -> TIMED OUT after {1}s, client killed" -f $Address, $ProbeTimeoutSeconds)
  } else {
    $text = ($run.Output + $run.Error).Trim()
    if (-not $text) { $text = "(no output, exit=$($run.ExitCode))" }
    Write-Output ("  adb connect {0} -> {1}" -f $Address, $text)
  }
}

function Resolve-TargetDevice {
  <#
    Returns an object: Serial, State, Model, Manufacturer, Sdk, Brand, Props (hashtable).
    Throws a DeviceFailure (with raw adb output) when the requested target is not online.
    Selection is by identity (getprop model/manufacturer), never by a model-name ceiling:
    the model is only used to say "this is the target I was asked for".
  #>
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [string]$Target = 'xiaomi-mitv-4k',
    [string]$Serial = '',
    [switch]$SkipConnect,
    [string]$MiTvAddress = '',
    [string]$FireTvAddress = '',
    [int]$ProbeTimeoutSeconds = 20
  )

  if (-not $SkipConnect.IsPresent) {
    if ($Target -eq 'xiaomi-mitv-4k' -and $MiTvAddress) { Connect-TargetAddress -AdbPath $AdbPath -Address $MiTvAddress -ProbeTimeoutSeconds $ProbeTimeoutSeconds }
    if ($Target -eq 'firetv-aftka' -and $FireTvAddress) { Connect-TargetAddress -AdbPath $AdbPath -Address $FireTvAddress -ProbeTimeoutSeconds $ProbeTimeoutSeconds }
  }

  $listing = Get-AdbDevices -AdbPath $AdbPath
  $candidates = @($listing.Devices | Where-Object { $_.State -eq 'device' })

  if ($Serial) {
    $exact = @($candidates | Where-Object { $_.Serial -eq $Serial })
    if ($exact.Count -eq 0) {
      throw (New-DeviceFailure -Context "requested serial '$Serial' is not in state 'device' for target '$Target'" -AdbPath $AdbPath -Serial $Serial)
    }
    $chosen = $exact[0]
  } elseif ($Target -eq 'xiaomi-mitv-4k') {
    # Real unit evidence 2026-12-10: ro.product.model=MiTV-AFMU1 (Xiaomi spells it with a
    # hyphen), Android 14 / API 34, SoC AMLS905X5M, armeabi-v7a. The old brief identity
    # (MiTV_AFMU1 / API 30 / S905Y4) is historical and must not block this unit. Model is
    # identity only, never a capability ceiling; separator/case variants are the same target.
    $chosen = $null
    foreach ($d in $candidates) {
      $props = Get-DevicePropsAll -AdbPath $AdbPath -Serial $d.Serial
      $model = Get-PropValue $props.Props 'ro.product.model'
      if (($model -replace '[^A-Za-z0-9]', '') -ieq 'MiTVAFMU1') { $chosen = $d; break }
    }
    if (-not $chosen -and $MiTvAddress) {
      $byAddress = @($candidates | Where-Object { $_.Serial -eq $MiTvAddress })
      if ($byAddress.Count -gt 0) { $chosen = $byAddress[0] }
    }
    if (-not $chosen) {
      $hint = ''
      if ($MiTvAddress) { $hint = $MiTvAddress }
      throw (New-DeviceFailure -Context "no online device reports ro.product.model=MiTV-AFMU1/MiTV_AFMU1 (expected address '$hint')" -AdbPath $AdbPath -Serial $hint)
    }
  } elseif ($Target -eq 'firetv-aftka') {
    $chosen = $null
    foreach ($d in $candidates) {
      $props = Get-DevicePropsAll -AdbPath $AdbPath -Serial $d.Serial
      $model = Get-PropValue $props.Props 'ro.product.model'
      $manufacturer = Get-PropValue $props.Props 'ro.product.manufacturer'
      if ($model -ieq 'AFTKA') { $chosen = $d; break }
      if ($model -match '^AFT' -and -not $chosen) { $chosen = $d }
      if ($manufacturer -match 'Amazon' -and -not $chosen) { $chosen = $d }
    }
    if (-not $chosen) {
      throw (New-DeviceFailure -Context "no online device reports a Fire TV identity (model AFTKA / AFT* / manufacturer Amazon)" -AdbPath $AdbPath -Serial $FireTvAddress)
    }
  } elseif ($Target -eq 'generic') {
    # Any online device that is not one of the two sticks.
    $chosen = $null
    foreach ($d in $candidates) {
      $props = Get-DevicePropsAll -AdbPath $AdbPath -Serial $d.Serial
      $model = Get-PropValue $props.Props 'ro.product.model'
      if (($model -replace '[^A-Za-z0-9]', '') -ieq 'MiTVAFMU1') { continue }
      if ($model -match '^AFT' -or (Get-PropValue $props.Props 'ro.product.manufacturer') -match 'Amazon') { continue }
      $chosen = $d
      break
    }
    if (-not $chosen) {
      throw (New-DeviceFailure -Context "no online non-stick device for target 'generic'" -AdbPath $AdbPath)
    }
  } else {
    throw "Unknown -Target '$Target'. Valid: xiaomi-mitv-4k, firetv-aftka, generic."
  }

  $all = Get-DevicePropsAll -AdbPath $AdbPath -Serial $chosen.Serial
  if ($all.Props.Count -eq 0) {
    throw (New-DeviceFailure -Context "device '$($chosen.Serial)' answered adb but returned no getprop output" -AdbPath $AdbPath -Serial $chosen.Serial)
  }
  return [pscustomobject]@{
    Serial       = $chosen.Serial
    State        = $chosen.State
    Model        = (Get-PropValue $all.Props 'ro.product.model')
    Manufacturer = (Get-PropValue $all.Props 'ro.product.manufacturer')
    Sdk          = (Get-PropValue $all.Props 'ro.build.version.sdk')
    Brand        = (Get-PropValue $all.Props 'ro.product.brand')
    Props        = $all.Props
    RawGetprop   = $all.Raw
    AdbDevices   = $listing.Raw
  }
}

function Assert-PackageInstalled {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Serial,
    [string]$Package = $script:HarnessPackage
  )
  $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "pm list packages $Package" -TimeoutMs 20000
  $text = ($run.Output + $run.Error).Trim()
  if ($run.TimedOut -or $text -notmatch ('package:' + [regex]::Escape($Package))) {
    throw "Package '$Package' is not installed on $Serial.`nraw ``adb shell pm list packages $Package``:`n$text"
  }
  return $text
}

# ------------------------------------------------------------------ evidence

function New-EvidenceDir {
  param(
    [string]$Target = 'generic',
    [string]$Kind = 'run',
    [string]$EvidenceRoot = ''
  )
  if (-not $EvidenceRoot) { $EvidenceRoot = $script:DefaultEvidenceRoot }
  if (-not [System.IO.Path]::IsPathRooted($EvidenceRoot)) {
    $EvidenceRoot = Join-Path (Get-Location).Path $EvidenceRoot
  }
  $stamp = (Get-Date).ToString('yyyyMMddTHHmmss')
  $dir = Join-Path (Join-Path $EvidenceRoot $Target) ("{0}-{1}" -f $Kind, $stamp)
  if (-not (Test-Path -LiteralPath $dir)) { [void](New-Item -ItemType Directory -Path $dir -Force) }
  return $dir
}

function Save-EvidenceText {
  param(
    [Parameter(Mandatory = $true)][string]$Path,
    [string]$Text = ''
  )
  Set-Content -LiteralPath $Path -Value $Text -Encoding UTF8
  return $Path
}

function Save-EvidenceJson {
  param(
    [Parameter(Mandatory = $true)][string]$Path,
    $Object
  )
  ($Object | ConvertTo-Json -Depth 12) | Set-Content -LiteralPath $Path -Encoding UTF8
  return $Path
}

function Show-ResultBlock {
  param(
    [Parameter(Mandatory = $true)][string]$Title,
    [string]$Text = ''
  )
  Write-Output ("-- {0} --" -f $Title)
  if (-not $Text) { Write-Output '  (empty output)' } else {
    foreach ($line in ($Text.TrimEnd() -split "`r?`n")) { Write-Output ("  " + $line) }
  }
}

# --------------------------------------------------------------- parsers used
# by soak.ps1 / probe.ps1

function Get-MeminfoTotals {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Serial,
    [Parameter(Mandatory = $true)][string]$Package,
    [int]$TimeoutMs = 30000
  )
  $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "dumpsys meminfo $Package" -TimeoutMs $TimeoutMs
  $text = $run.Output
  $pss = $null
  $rss = $null
  foreach ($line in ($text -split "`r?`n")) {
    if ($line -match 'TOTAL PSS:\s+(\d+)') { $pss = [int]$Matches[1] }
    if ($line -match 'TOTAL RSS:\s+(\d+)') { $rss = [int]$Matches[1] }
  }
  $pssMb = $null
  $rssMb = $null
  if ($pss -ne $null) { $pssMb = $pss / 1024.0 }
  if ($rss -ne $null) { $rssMb = $rss / 1024.0 }
  return [pscustomobject]@{
    Raw      = $text
    PssKb    = $pss
    RssKb    = $rss
    PssMb    = $pssMb
    RssMb    = $rssMb
    Available = [bool]($pss -ne $null)
    TimedOut = $run.TimedOut
    Error    = $run.Error
  }
}

function Get-LastStatsLine {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Serial,
    [string]$Tag = $script:HarnessStatsTag,
    [int]$MaxLines = 200,
    [int]$TimeoutMs = 30000
  )
  # -b main -d keeps it bounded; -s TAG:I limits to the app's stats tag. `-t` is not
  # available on every old Android release, so a failed -t falls back to the ring buffer.
  $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "logcat -d -b main -v brief -t $MaxLines -s $Tag" -TimeoutMs $TimeoutMs
  $lines = @($run.Output -split "`r?`n" | Where-Object { $_ -match [regex]::Escape($Tag) })
  if ($lines.Count -eq 0) {
    $fallback = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "logcat -d -b main -v brief -s $Tag" -TimeoutMs $TimeoutMs
    $lines = @($fallback.Output -split "`r?`n" | Where-Object { $_ -match [regex]::Escape($Tag) })
    if ($lines.Count -eq 0) {
      return [pscustomobject]@{ Line = ''; Json = $null; Raw = $run.Output; Error = ($run.Error + $fallback.Error) }
    }
  }
  $last = $lines[$lines.Count - 1].Trim()
  $json = $null
  $m = [regex]::Match($last, '\{.*\}')
  if ($m.Success) {
    try { $json = ($m.Value | ConvertFrom-Json) } catch { $json = $null }
  }
  return [pscustomobject]@{ Line = $last; Json = $json; Raw = $run.Output; Error = $run.Error }
}

function Get-ThermalSample {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Serial,
    [int]$TimeoutMs = 30000
  )
  $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand 'dumpsys thermalservice' -TimeoutMs $TimeoutMs
  $text = $run.Output
  $status = ''
  foreach ($line in ($text -split "`r?`n")) {
    if ($line -match 'Thermal Status:\s*(\S+)') { $status = $Matches[1]; break }
    if ($line -match 'Current thermal status:\s*(\S+)') { $status = $Matches[1]; break }
    if ($line -match 'status\s*=\s*(\d+)') { $status = $Matches[1]; break }
  }
  return [pscustomobject]@{ Raw = $text; Status = $status; TimedOut = $run.TimedOut; Error = $run.Error }
}

function Get-LastAnrDump {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Serial,
    [int]$TimeoutMs = 30000
  )
  $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand 'dumpsys activity lastanr' -TimeoutMs $TimeoutMs
  return [pscustomobject]@{ Raw = $run.Output; TimedOut = $run.TimedOut; Error = $run.Error }
}

function Test-AppProcessAlive {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Serial,
    [string]$Package = $script:HarnessPackage
  )
  $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "pidof $Package" -TimeoutMs 15000
  $pidText = $run.Output.Trim()
  return [pscustomobject]@{ Alive = [bool]($pidText -match '^\d+'); Pid = $pidText; Raw = $run.Output; Error = $run.Error; TimedOut = $run.TimedOut }
}

function Start-AppCold {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Serial,
    [string]$Activity = $script:HarnessActivity,
    [string[]]$ExtraKeys = @(),
    [string[]]$ExtraValues = @(),
    [int]$TimeoutMs = 60000
  )
  $startArgs = @('-s', $Serial, 'shell', 'am force-stop ' + ($Activity.Split('/')[0]))
  [void](Invoke-AdbRun -AdbPath $AdbPath -AdbArgs $startArgs -TimeoutMs 20000)
  Start-Sleep -Milliseconds 800
  $cmd = "am start -W -n $Activity"
  for ($i = 0; $i -lt $ExtraKeys.Count; $i++) {
    $cmd += " -e " + $ExtraKeys[$i] + " '" + ($ExtraValues[$i] -replace "'", "'\''") + "'"
  }
  $run = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand $cmd -TimeoutMs $TimeoutMs
  return $run
}

function Get-Screenshot {
  param(
    [Parameter(Mandatory = $true)][string]$AdbPath,
    [Parameter(Mandatory = $true)][string]$Serial,
    [Parameter(Mandatory = $true)][string]$LocalPath,
    [int]$TimeoutMs = 60000
  )
  $devicePath = '/sdcard/uhd-harness-shot.png'
  $cap = Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "screencap -p $devicePath" -TimeoutMs $TimeoutMs
  if ($cap.TimedOut -or $cap.ExitCode -ne 0) {
    throw "adb screencap failed on $Serial.`nraw stderr:`n$($cap.Error)"
  }
  $pull = Invoke-AdbRun -AdbPath $AdbPath -AdbArgs @('-s', $Serial, 'pull', $devicePath, $LocalPath) -TimeoutMs $TimeoutMs
  [void](Invoke-AdbShell -AdbPath $AdbPath -Serial $Serial -ShellCommand "rm -f $devicePath" -TimeoutMs 15000)
  if ($pull.TimedOut -or $pull.ExitCode -ne 0 -or -not (Test-Path -LiteralPath $LocalPath)) {
    throw "adb pull of the screenshot failed on $Serial.`nraw stderr:`n$($pull.Error)"
  }
  return $LocalPath
}

function Get-ScreenshotLuma {
  param(
    [Parameter(Mandatory = $true)][string]$FfmpegPath,
    [Parameter(Mandatory = $true)][string]$ImagePath
  )
  # ffmpeg signalstats prints lavfi.signalstats.YAVG (0..255) for the first frame.
  $run = Invoke-ExeRun -FilePath $FfmpegPath -Arguments @(
    '-hide_banner', '-nostats', '-i', $ImagePath,
    '-vf', 'signalstats,metadata=print:file=-',
    '-frames:v', '1', '-f', 'null', '-'
  ) -TimeoutMs 60000
  $text = $run.Output + $run.Error
  $m = [regex]::Match($text, 'lavfi\.signalstats\.YAVG=([0-9.]+)')
  $luma = $null
  if ($m.Success) { $luma = [double]$m.Groups[1].Value }
  return [pscustomobject]@{
    Luma     = $luma
    Raw      = $text
    ExitCode = $run.ExitCode
    TimedOut = $run.TimedOut
  }
}

