#Requires -Version 5.1
<#
.SYNOPSIS
  Device readiness preflight for the OTT Navigator UHD Extreme port.

.DESCRIPTION
  Probes the three acceptance targets, prints one ONLINE/OFFLINE line per target,
  and dumps identity props only from devices that actually answer adb. It never
  prints a property value it did not read from a device, and it never treats a
  model name as a capability ceiling: the model is recorded as identity evidence,
  nothing more.

  Targets
    xiaomi-mitv-4k  Xiaomi Mi TV Stick 4K, real unit identity:
                    model MiTV-AFMU1 (normalized MiTV-AFMU1/MiTV_AFMU1),
                    Android 14 / API 34, SoC AMLS905X5M, armeabi-v7a,
                    address 192.168.1.2:5555.
                    Historical note: the old brief said MiTV_AFMU1 / API 30 / S905Y4;
                    that identity is obsolete for this unit and is kept only as history.
    firetv-aftka    Amazon Fire TV Stick 4K, expected model AFTKA
                    (address can be given, or found with -ScanLan)
    generic         any other adb device: a phone/tablet/box, or the API 34 AVD
                    created by scripts/device/README-emulator steps

  A target is ONLINE only when adb reports state `device` AND the model matches
  the normalized expected identity (separator/case variants are the same unit).

  Exit codes
    0  every target listed in -Require is ONLINE
    2  at least one required target is not ONLINE (OFFLINE/MISMATCH/UNAUTHORIZED)
    1  the preflight itself could not run (no adb, bad arguments)

.PARAMETER Adb
  Path to adb.exe. Default: $env:ADB, then C:\Android\platform-tools\adb.exe,
  then $env:ANDROID_HOME\platform-tools\adb.exe, then adb on PATH.

.PARAMETER MiTvAddress
  host:port of the Mi TV Stick 4K. Default 192.168.1.2:5555.

.PARAMETER FireTvAddress
  host:port of the Fire TV Stick 4K. Default empty: only devices already known
  to adb are considered, unless -ScanLan is used.

.PARAMETER GenericSerial
  Exact serial for the generic target. Default empty: any adb device that is not
  the Mi TV or the Fire TV counts as generic.

.PARAMETER Require
  Target ids that must be ONLINE for exit code 0.
  Default: xiaomi-mitv-4k,firetv-aftka,generic. Pass -Require @() to require none.

.PARAMETER SkipConnect
  Do not run `adb connect` against -MiTvAddress / -FireTvAddress. Only inspect the
  devices adb already knows.

.PARAMETER ProbeTimeoutSeconds
  Upper bound for one `adb connect` and for one `adb shell` call. Default 20.

.PARAMETER ScanLan
  Sweep -LanPrefix.1-254 for TCP 5555 and try `adb connect` on open hosts.
  Off by default because it is a network sweep.

.PARAMETER LanPrefix
  First three octets for -ScanLan. Default 192.168.1.

.PARAMETER EvidenceDir
  Directory for a JSON evidence record. Written only when supplied.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/preflight.ps1

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 `
    -Require xiaomi-mitv-4k,firetv-aftka -ScanLan `
    -EvidenceDir app/port/docs/devices/evidence
#>
[CmdletBinding()]
param(
  [string]$Adb = '',
  [string]$MiTvAddress = '192.168.1.2:5555',
  [string]$FireTvAddress = '',
  [string]$GenericSerial = '',
  [string[]]$Require = @('xiaomi-mitv-4k', 'firetv-aftka', 'generic'),
  [switch]$SkipConnect,
  [int]$ProbeTimeoutSeconds = 20,
  [switch]$ScanLan,
  [string]$LanPrefix = '192.168.1',
  [string]$EvidenceDir = ''
)

$ErrorActionPreference = 'Stop'
$script:InvokedAt = (Get-Date)
$script:AdbPath = $null
$script:AdbVersion = ''
$script:AdbDevicesRaw = ''
$script:LanScanOpen = @()

# ---------------------------------------------------------------- housekeeping

function Write-Line([string]$Text) {
  Write-Output $Text
}

function Resolve-AdbPath {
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
  return $null
}

function Invoke-Bounded {
  param(
    [Parameter(Mandatory = $true)][string]$FilePath,
    [string[]]$Arguments = @(),
    [int]$TimeoutMs = 20000
  )
  $tag = [guid]::NewGuid().ToString('N')
  $outFile = Join-Path $env:TEMP "preflight-$tag.out"
  $errFile = Join-Path $env:TEMP "preflight-$tag.err"
  $result = [pscustomobject]@{
    Output   = ''
    Error    = ''
    ExitCode = $null
    TimedOut = $false
  }
  try {
    $proc = Start-Process -FilePath $FilePath -ArgumentList $Arguments -NoNewWindow -PassThru `
      -RedirectStandardOutput $outFile -RedirectStandardError $errFile
    $finished = $proc.WaitForExit($TimeoutMs)
    if (-not $finished) {
      $result.TimedOut = $true
      try { $proc.Kill() } catch { }
      try { [void]$proc.WaitForExit(5000) } catch { }
    } else {
      $result.ExitCode = $proc.ExitCode
    }
    if (Test-Path -LiteralPath $outFile) { $result.Output = (Get-Content -LiteralPath $outFile -Raw -ErrorAction SilentlyContinue) }
    if (Test-Path -LiteralPath $errFile) { $result.Error = (Get-Content -LiteralPath $errFile -Raw -ErrorAction SilentlyContinue) }
    if ($null -eq $result.Output) { $result.Output = '' }
    if ($null -eq $result.Error) { $result.Error = '' }
  } finally {
    Remove-Item -LiteralPath $outFile, $errFile -Force -ErrorAction SilentlyContinue
  }
  return $result
}

function Invoke-Adb {
  param([string[]]$Arguments = @(), [int]$TimeoutMs = 20000)
  return (Invoke-Bounded -FilePath $script:AdbPath -Arguments $Arguments -TimeoutMs $TimeoutMs)
}

# ------------------------------------------------------------------- adb layer

function Get-AdbDeviceList {
  # Returns objects: Serial, State, Rest, Props(hashtable), Model
  $list = @()
  $run = Invoke-Adb -Arguments @('devices', '-l')
  if ($run.TimedOut) {
    Write-Warning "adb devices -l timed out after $ProbeTimeoutSeconds s"
    return $list
  }
  $script:AdbDevicesRaw = $run.Output.TrimEnd()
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
    $list += [pscustomobject]@{
      Serial = $m.Groups['serial'].Value
      State  = $m.Groups['state'].Value
      Props  = $props
      Model  = $model
    }
  }
  return $list
}

function Connect-AdbAddress([string]$Address) {
  if ([string]::IsNullOrWhiteSpace($Address)) { return }
  $ms = [Math]::Max(1000, $ProbeTimeoutSeconds * 1000)
  $run = Invoke-Adb -Arguments @('connect', $Address) -TimeoutMs $ms
  if ($run.TimedOut) {
    Write-Output ("  adb connect {0} -> TIMED OUT after {1}s, client killed" -f $Address, $ProbeTimeoutSeconds)
  } else {
    $text = ($run.Output + $run.Error).Trim()
    if (-not $text) { $text = "(no output, exit=$($run.ExitCode))" }
    Write-Output ("  adb connect {0} -> {1}" -f $Address, $text)
  }
}

function Get-DeviceProps([string]$Serial) {
  # Single `getprop` dump, parsed. Nothing is invented: a missing key stays absent.
  $ms = [Math]::Max(1000, $ProbeTimeoutSeconds * 1000)
  $run = Invoke-Adb -Arguments @('-s', $Serial, 'shell', 'getprop') -TimeoutMs $ms
  $props = @{}
  $failed = $false
  if ($run.TimedOut -or $run.ExitCode -ne 0) { $failed = $true }
  foreach ($line in ($run.Output -split "`r?`n")) {
    $m = [regex]::Match($line, '^\[(?<k>[^\]]+)\]: \[(?<v>.*)\]$')
    if ($m.Success) { $props[$m.Groups['k'].Value] = $m.Groups['v'].Value }
  }
  if ($props.Count -eq 0) { $failed = $true }
  return [pscustomobject]@{ Props = $props; Failed = $failed; Raw = $run.Output.TrimEnd(); Error = $run.Error.TrimEnd() }
}

function Test-TcpPortFast([string]$HostName, [int]$Port, [int]$TimeoutMs) {
  $client = New-Object System.Net.Sockets.TcpClient
  try {
    $ar = $client.BeginConnect($HostName, $Port, $null, $null)
    if ($ar.AsyncWaitHandle.WaitOne($TimeoutMs, $false)) {
      try { $client.EndConnect($ar); return $true } catch { return $false }
    }
    return $false
  } catch {
    return $false
  } finally {
    try { $client.Close() } catch { }
  }
}

function Scan-LanForAdb([string]$Prefix, [int]$Port = 5555) {
  # 254 simultaneous non-blocking connects; one short global deadline.
  $open = @()
  $clients = @()
  $handles = @()
  $addresses = @()
  for ($i = 1; $i -le 254; $i++) {
    $ip = "$Prefix.$i"
    $c = New-Object System.Net.Sockets.TcpClient
    try {
      $ar = $c.BeginConnect($ip, $Port, $null, $null)
      $clients += $c
      $handles += $ar.AsyncWaitHandle
      $addresses += $ip
    } catch {
      try { $c.Close() } catch { }
    }
  }
  $deadline = 6000
  $started = Get-Date
  while (((Get-Date) - $started).TotalMilliseconds -lt $deadline) {
    Start-Sleep -Milliseconds 150
    $allDone = $true
    foreach ($h in $handles) { if (-not $h.WaitOne(0)) { $allDone = $false; break } }
    if ($allDone) { break }
  }
  for ($k = 0; $k -lt $clients.Count; $k++) {
    if ($clients[$k].Connected) { $open += $addresses[$k] }
    try { $clients[$k].Close() } catch { }
  }
  return $open
}

# ------------------------------------------------------------------- reporting

function Format-Prop($Props, [string]$Key) {
  if ($Props -and $Props.ContainsKey($Key) -and $Props[$Key]) { return $Props[$Key] }
  return ''
}

function Format-PropOrAbsent($Props, [string]$Key) {
  $v = Format-Prop $Props $Key
  if ($v) { return $v }
  return '<absent>'
}

function New-TargetResult([string]$Id, [string]$Status, [string]$Address, [string]$Serial, $Props, [string]$Reason) {
  $model = '-'
  if ($Props) { $model = Format-PropOrAbsent $Props 'ro.product.model' }
  return [pscustomobject]@{
    id        = $Id
    status    = $Status
    address   = $Address
    serial    = $Serial
    model     = $model
    props     = $Props
    reason    = $Reason
  }
}

function Write-TargetLine($T) {
  $addr = $T.address
  if (-not $addr) { $addr = '-' }
  $model = $T.model
  $line = "[{0,-9}] {1,-16} {2,-24} model={3}" -f $T.status, $T.id, $addr, $model
  Write-Output $line
  if ($T.reason) { Write-Output ("            reason: " + $T.reason) }
  if ($T.props) {
    foreach ($k in @('ro.product.manufacturer', 'ro.build.version.name', 'ro.build.version.release',
                     'ro.build.version.sdk', 'ro.product.cpu.abi', 'ro.product.cpu.abilist',
                     'ro.product.device', 'ro.build.fingerprint')) {
      Write-Output ("            {0} = {1}" -f $k, (Format-PropOrAbsent $T.props $k))
    }
  }
}

# ------------------------------------------------------------------------ main

$exitCode = 0
try {
  Write-Output '== OTT Navigator UHD Extreme device preflight =='
  Write-Output ("timestamp : {0}" -f $script:InvokedAt.ToString('o'))

  $script:AdbPath = Resolve-AdbPath
  if (-not $script:AdbPath) {
    Write-Output 'ERROR: adb not found. Pass -Adb <path> or install platform-tools.'
    exit 1
  }
  $ver = Invoke-Bounded -FilePath $script:AdbPath -Arguments @('version') -TimeoutMs 15000
  $verLine = (($ver.Output -split "`r?`n") | Where-Object { $_ -match '^Version ' } | Select-Object -First 1)
  if (-not $verLine) { $verLine = (($ver.Output -split "`r?`n") | Select-Object -First 1) }
  $script:AdbVersion = $verLine
  Write-Output ("adb       : {0} ({1})" -f $script:AdbPath, $script:AdbVersion)

  $hostIp = ''
  try {
    $hostIp = (Get-NetIPAddress -AddressFamily IPv4 -ErrorAction Stop |
      Where-Object { $_.IPAddress -like "$LanPrefix.*" } |
      Select-Object -First 1 -ExpandProperty IPAddress)
  } catch { }
  if ($hostIp) { Write-Output ("host      : {0} (prefix {1})" -f $hostIp, $LanPrefix) } else { Write-Output ("host      : prefix {0}" -f $LanPrefix) }
  $requireDisplay = @($Require | ForEach-Object { ([string]$_ -split ',') } | ForEach-Object { $_.Trim() } | Where-Object { $_ })
  Write-Output ("required  : {0}" -f ($requireDisplay -join ', '))

  $devices = Get-AdbDeviceList

  if (-not $SkipConnect.IsPresent) {
    Write-Output '-- connect attempts --'
    $known = @($devices | ForEach-Object { $_.Serial })
    if ($MiTvAddress -and ($known -notcontains $MiTvAddress)) { Connect-AdbAddress $MiTvAddress }
    if ($FireTvAddress -and ($known -notcontains $FireTvAddress)) { Connect-AdbAddress $FireTvAddress }
    $devices = Get-AdbDeviceList
  }

  if ($ScanLan.IsPresent) {
    Write-Output ("-- LAN scan {0}.1-254:5555 --" -f $LanPrefix)
    $script:LanScanOpen = @(Scan-LanForAdb -Prefix $LanPrefix -Port 5555)
    if ($script:LanScanOpen.Count -eq 0) {
      Write-Output '  open 5555: NONE'
    } else {
      Write-Output ("  open 5555: " + ($script:LanScanOpen -join ', '))
      foreach ($ip in $script:LanScanOpen) {
        $known = @($devices | ForEach-Object { $_.Serial })
        if ($known -notcontains "${ip}:5555") {
          Connect-AdbAddress "${ip}:5555"
          $devices = Get-AdbDeviceList
        }
      }
    }
  }

  Write-Output '-- adb devices -l --'
  if (-not $script:AdbDevicesRaw) { Write-Output '  (empty output)' }
  else { Write-Output $script:AdbDevicesRaw }
  Write-Output ''

  # --- classify each adb device by identity, then assign to targets -----------
  $online = @{}
  foreach ($d in $devices) {
    if ($d.State -ne 'device') { continue }
    $info = Get-DeviceProps -Serial $d.Serial
    if ($info.Failed) {
      # do not classify on props we could not read
      continue
    }
    $online[$d.Serial] = [pscustomobject]@{ Device = $d; Props = $info.Props }
  }

  $miResult = $null
  $fireResult = $null
  $genericResult = $null
  $claimed = New-Object System.Collections.Generic.List[string]

  # Mi TV
  $miSerial = $null
  $miInfo = $null
  if ($online.ContainsKey($MiTvAddress)) { $miSerial = $MiTvAddress; $miInfo = $online[$MiTvAddress] }
  if (-not $miSerial) {
    foreach ($k in $online.Keys) {
      $mdl = Format-Prop $online[$k].Props 'ro.product.model'
      if (($mdl -replace '[^A-Za-z0-9]', '') -ieq 'MiTVAFMU1') { $miSerial = $k; $miInfo = $online[$k]; break }
    }
  }
  if ($miSerial) {
    $claimed.Add($miSerial)
    $mdl = Format-Prop $miInfo.Props 'ro.product.model'
    if (($mdl -replace '[^A-Za-z0-9]', '') -ieq 'MiTVAFMU1') {
      $miResult = New-TargetResult 'xiaomi-mitv-4k' 'ONLINE' $miSerial $miSerial $miInfo.Props ''
    } else {
      $miResult = New-TargetResult 'xiaomi-mitv-4k' 'MISMATCH' $miSerial $miSerial $miInfo.Props ("model {0} != expected MiTV-AFMU1/MiTV_AFMU1" -f $mdl)
    }
  } else {
    $state = ($devices | Where-Object { $_.Serial -eq $MiTvAddress } | Select-Object -First 1)
    if ($state -and $state.State -ne 'device') {
      $miResult = New-TargetResult 'xiaomi-mitv-4k' 'UNAUTHORIZED' $MiTvAddress $MiTvAddress $null ("adb state is '{0}', not 'device'" -f $state.State)
    } else {
      $reason = "no adb 'device' entry for $MiTvAddress"
      if ($SkipConnect.IsPresent) { $reason = $reason + ' (-SkipConnect)' }
      $miResult = New-TargetResult 'xiaomi-mitv-4k' 'OFFLINE' $MiTvAddress '' $null $reason
    }
  }

  # Fire TV
  $fireSerial = $null
  $fireInfo = $null
  if ($FireTvAddress -and $online.ContainsKey($FireTvAddress)) { $fireSerial = $FireTvAddress; $fireInfo = $online[$FireTvAddress] }
  if (-not $fireSerial) {
    foreach ($k in $online.Keys) {
      $mdl = Format-Prop $online[$k].Props 'ro.product.model'
      if ($mdl -match '^AFT') { $fireSerial = $k; $fireInfo = $online[$k]; break }
    }
  }
  if (-not $fireSerial) {
    foreach ($k in $online.Keys) {
      $mfr = Format-Prop $online[$k].Props 'ro.product.manufacturer'
      if ($mfr -match 'Amazon') { $fireSerial = $k; $fireInfo = $online[$k]; break }
    }
  }
  if ($fireSerial) {
    $claimed.Add($fireSerial)
    $mdl = Format-Prop $fireInfo.Props 'ro.product.model'
    if ($mdl -ieq 'AFTKA') {
      $fireResult = New-TargetResult 'firetv-aftka' 'ONLINE' $fireSerial $fireSerial $fireInfo.Props ''
    } elseif ($mdl -match '^AFT') {
      $fireResult = New-TargetResult 'firetv-aftka' 'MISMATCH' $fireSerial $fireSerial $fireInfo.Props ("model {0} is a Fire TV, but target is AFTKA" -f $mdl)
    } else {
      $fireResult = New-TargetResult 'firetv-aftka' 'MISMATCH' $fireSerial $fireSerial $fireInfo.Props ("manufacturer looks like Amazon but model {0} != AFTKA" -f $mdl)
    }
  } else {
    $state = $null
    if ($FireTvAddress) { $state = ($devices | Where-Object { $_.Serial -eq $FireTvAddress } | Select-Object -First 1) }
    if ($state -and $state.State -ne 'device') {
      $fireResult = New-TargetResult 'firetv-aftka' 'UNAUTHORIZED' $FireTvAddress $FireTvAddress $null ("adb state is '{0}', not 'device'" -f $state.State)
    } else {
      $addr = $FireTvAddress
      if (-not $addr) { $addr = 'not discovered' }
      $fireResult = New-TargetResult 'firetv-aftka' 'OFFLINE' $addr '' $null 'no adb device answers with model AFTKA (or another AFT* model)'
    }
  }

  # Generic: anything left over
  $genericSerialFound = $null
  $genericInfo = $null
  if ($GenericSerial) {
    if ($online.ContainsKey($GenericSerial)) { $genericSerialFound = $GenericSerial; $genericInfo = $online[$GenericSerial] }
  } else {
    foreach ($k in ($online.Keys | Sort-Object)) {
      if ($claimed -contains $k) { continue }
      $genericSerialFound = $k
      $genericInfo = $online[$k]
      break
    }
  }
  if ($genericSerialFound) {
    $genericResult = New-TargetResult 'generic' 'ONLINE' $genericSerialFound $genericSerialFound $genericInfo.Props ''
  } else {
    $reason = 'no adb device other than the two sticks is attached'
    if ($GenericSerial) { $reason = "no adb 'device' entry with serial $GenericSerial" }
    $genericResult = New-TargetResult 'generic' 'OFFLINE' 'no adb device' '' $null $reason
  }

  $results = @($miResult, $fireResult, $genericResult)
  Write-Output '-- targets --'
  foreach ($r in $results) { Write-TargetLine $r }
  Write-Output ''

  # --- required gate ---------------------------------------------------------
  # Accept both `-Require a,b` (PowerShell array) and `-Require "a,b"` (one string).
  $requireList = New-Object System.Collections.Generic.List[string]
  foreach ($r in $Require) {
    foreach ($piece in ([string]$r -split ',')) {
      $trimmed = $piece.Trim()
      if ($trimmed) { $requireList.Add($trimmed) }
    }
  }
  $missing = @()
  foreach ($reqId in $requireList) {
    if (-not $reqId) { continue }
    $hit = $results | Where-Object { $_.id -eq $reqId } | Select-Object -First 1
    if (-not $hit) { $missing += "$reqId (unknown target id)"; continue }
    if ($hit.status -ne 'ONLINE') { $missing += ("{0} is {1}" -f $reqId, $hit.status) }
  }
  if ($missing.Count -gt 0) {
    $exitCode = 2
    Write-Output 'RESULT: NOT READY'
    foreach ($m in $missing) { Write-Output ("  required target not online: " + $m) }
  } else {
    Write-Output 'RESULT: READY (every required target is ONLINE)'
  }
  Write-Output ("exit code will be {0}" -f $exitCode)

  # --- optional evidence record ---------------------------------------------
  if ($EvidenceDir) {
    $dir = $EvidenceDir
    if (-not [System.IO.Path]::IsPathRooted($dir)) {
      $dir = Join-Path (Get-Location).Path $dir
    }
    if (-not (Test-Path -LiteralPath $dir)) { [void](New-Item -ItemType Directory -Path $dir -Force) }
    $targetsJson = @{}
    foreach ($r in $results) {
      $targetsJson[$r.id] = [ordered]@{
        status  = $r.status
        address = $r.address
        serial  = $r.serial
        model   = $r.model
        reason  = $r.reason
        props   = $r.props
      }
    }
    $record = [ordered]@{
      schema       = 'uhdextreme.device.preflight/1'
      invokedAt    = $script:InvokedAt.ToString('o')
      hostIp       = $hostIp
      lanPrefix    = $LanPrefix
      adb          = [ordered]@{ path = $script:AdbPath; version = $script:AdbVersion }
      adbDevicesRaw = $script:AdbDevicesRaw
      lanScanOpen  = $script:LanScanOpen
      require      = $Require
      targets      = $targetsJson
      result       = if ($exitCode -eq 0) { 'READY' } else { 'NOT_READY' }
      exitCode     = $exitCode
    }
    $name = 'preflight-{0}.json' -f $script:InvokedAt.ToString('yyyyMMddTHHmmss')
    $path = Join-Path $dir $name
    ($record | ConvertTo-Json -Depth 8) | Set-Content -LiteralPath $path -Encoding UTF8
    Write-Output ("evidence  : {0}" -f $path)
  }
} catch {
  Write-Output ("ERROR: preflight failed: {0}" -f $_.Exception.Message)
  Write-Output $_.ScriptStackTrace
  exit 1
}

exit $exitCode


