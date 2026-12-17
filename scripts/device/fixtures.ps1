#Requires -Version 5.1
<#
.SYNOPSIS
  Start / stop / inspect / verify the LAN fixture server (endless TS + rolling HLS).

.DESCRIPTION
  The fixture server is fixtures/server.py (Python standard library only). It serves:

    http://<lan>:<port>/live.ts     endless MPEG-TS (base.ts looped at source bitrate)
    http://<lan>:<port>/live.m3u8   rolling live HLS playlist (window=4)
    http://<lan>:<port>/seg/<n>.ts  HLS segments
    http://<lan>:<port>/health      JSON health
    http://<lan>:<port>/stats       JSON counters

  Actions:
    start   generate media if missing, start the server, wait for /health, print URLs
    stop    stop the process recorded in -StateDir, verify the port is closed
    status  exit 0 if /health answers, 2 if not
    verify  start-if-needed, then assert: health, TS stream bytes + 0x47 sync byte,
            HLS playlist that advances, segment fetch, ffprobe of TS and HLS.
            Stops a server it started itself.

  The host/port/media paths are parameters: nothing about the LAN is baked into
  the scripts beyond the defaults shown in -help. The device-facing URLs are
  printed by `start` and documented in scripts/device/README.md.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/fixtures.ps1 -Action verify
.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/fixtures.ps1 -Action start -LanAddress 192.168.1.3
#>
[CmdletBinding()]
param(
  [ValidateSet('start', 'stop', 'status', 'verify')][string]$Action = 'status',
  [string]$BindHost = '0.0.0.0',
  [int]$Port = 18080,
  [string]$LanAddress = '192.168.1.3',
  [string]$MediaDir = '',
  [string]$Python = '',
  [string]$Ffmpeg = '',
  [string]$StateDir = '',
  [int]$Window = 4,
  [double]$Rate = 1.0,
  [int]$StartTimeoutSeconds = 20
)

$ErrorActionPreference = 'Stop'

$script:FixturesDir = Join-Path $PSScriptRoot 'fixtures'
$script:ServerPy = Join-Path $script:FixturesDir 'server.py'
if (-not $MediaDir) { $MediaDir = Join-Path $script:FixturesDir 'media' }
if (-not $StateDir) { $StateDir = Join-Path $script:FixturesDir '.state' }
if (-not [System.IO.Path]::IsPathRooted($MediaDir)) { $MediaDir = Join-Path (Get-Location).Path $MediaDir }
if (-not [System.IO.Path]::IsPathRooted($StateDir)) { $StateDir = Join-Path (Get-Location).Path $StateDir }
$script:StateFile = Join-Path $StateDir 'server.json'
$script:OutLog = Join-Path $StateDir 'server.out.log'
$script:ErrLog = Join-Path $StateDir 'server.err.log'
$script:LocalBase = "http://127.0.0.1:$Port"
$script:LanBase = "http://${LanAddress}:$Port"

function Get-FixtureHealth {
  param([string]$BaseUrl = $script:LocalBase, [int]$TimeoutSeconds = 3)
  try {
    $resp = Invoke-WebRequest -Uri "$BaseUrl/health" -UseBasicParsing -TimeoutSec $TimeoutSeconds
    if ($resp.StatusCode -eq 200) {
      return [pscustomobject]@{ Ok = $true; Json = ($resp.Content | ConvertFrom-Json); Raw = $resp.Content; Error = '' }
    }
    return [pscustomobject]@{ Ok = $false; Json = $null; Raw = $resp.Content; Error = "status $($resp.StatusCode)" }
  } catch {
    return [pscustomobject]@{ Ok = $false; Json = $null; Raw = ''; Error = $_.Exception.Message }
  }
}

function Test-PortInUse {
  param([int]$Port, [int]$TimeoutMs = 800)
  $client = New-Object System.Net.Sockets.TcpClient
  try {
    $ar = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
    if ($ar.AsyncWaitHandle.WaitOne($TimeoutMs, $false)) {
      try { $client.EndConnect($ar); return $true } catch { return $false }
    }
    return $false
  } catch { return $false } finally { try { $client.Close() } catch { } }
}

function Save-FixtureState {
  param($State)
  if (-not (Test-Path -LiteralPath $StateDir)) { [void](New-Item -ItemType Directory -Path $StateDir -Force) }
  ($State | ConvertTo-Json -Depth 6) | Set-Content -LiteralPath $script:StateFile -Encoding UTF8
}

function Read-FixtureState {
  if (Test-Path -LiteralPath $script:StateFile) {
    try { return (Get-Content -LiteralPath $script:StateFile -Raw | ConvertFrom-Json) } catch { return $null }
  }
  return $null
}

function Get-WebText {
  param($Response)
  if ($null -eq $Response) { return '' }
  if ($Response.Content -is [string]) { return [string]$Response.Content }
  if ($Response.Content -is [byte[]]) { return [System.Text.Encoding]::UTF8.GetString([byte[]]$Response.Content) }
  return [string]$Response.Content
}

function Add-FixtureCheck {
  param($Checks, [string]$Name, [bool]$Ok, [string]$Detail)
  $Checks.Add([pscustomobject]@{ check = $Name; ok = $Ok; detail = $Detail })
  $tag = 'FAIL'
  if ($Ok) { $tag = 'PASS' }
  Write-Host ("  [{0}] {1}: {2}" -f $tag, $Name, $Detail)
}

function Start-Fixture {
  $health = Get-FixtureHealth
  if ($health.Ok) {
    Write-Host ("fixture already running on {0} (uptime {1}s)" -f $script:LocalBase, $health.Json.uptimeSeconds)
    return [pscustomobject]@{ Started = $false; Health = $health }
  }
  if (Test-PortInUse -Port $Port) {
    throw "Port $Port is in use by a process that does not answer /health. Stop it or pass -Port."
  }

  $baseTs = Join-Path $MediaDir 'base.ts'
  if (-not (Test-Path -LiteralPath $baseTs)) {
    Write-Host 'media missing; generating fixtures...'
    $genArgs = @('-NoProfile', '-File', (Join-Path $script:FixturesDir 'generate-media.ps1'), '-OutDir', $MediaDir)
    if ($Ffmpeg) { $genArgs += @('-Ffmpeg', $Ffmpeg) }
    $gen = Invoke-ExeRun -FilePath 'pwsh' -Arguments $genArgs -TimeoutMs 600000
    Write-Host ($gen.Output.TrimEnd())
    if ($gen.ExitCode -ne 0) { throw "generate-media.ps1 failed (exit=$($gen.ExitCode)).`n$($gen.Output)`n$($gen.Error)" }
  }

  $pythonPath = Resolve-PythonPath -Python $Python
  if (-not (Test-Path -LiteralPath $script:ServerPy)) { throw "server.py not found: $($script:ServerPy)" }
  if (-not (Test-Path -LiteralPath $StateDir)) { [void](New-Item -ItemType Directory -Path $StateDir -Force) }

  $serverArgs = @(
    $script:ServerPy,
    '--host', $BindHost,
    '--port', [string]$Port,
    '--media-dir', $MediaDir,
    '--window', [string]$Window,
    '--rate', [string]$Rate
  )
  Write-Host ("python    : {0}" -f $pythonPath)
  $processArgs = @($serverArgs | ForEach-Object { ConvertTo-ProcessArgument ([string]$_) })
  $proc = Start-Process -FilePath $pythonPath -ArgumentList $processArgs -NoNewWindow -PassThru -WorkingDirectory $PSScriptRoot `
    -RedirectStandardOutput $script:OutLog -RedirectStandardError $script:ErrLog
  $state = [ordered]@{
    pid         = $proc.Id
    port        = $Port
    bindHost    = $BindHost
    lanAddress  = $LanAddress
    mediaDir    = $MediaDir
    startedAt   = (Get-Date).ToString('o')
    outLog      = $script:OutLog
    errLog      = $script:ErrLog
    python      = $pythonPath
    urls        = [ordered]@{
      ts       = "$script:LanBase/live.ts"
      hls      = "$script:LanBase/live.m3u8"
      health   = "$script:LanBase/health"
    }
  }
  Save-FixtureState -State $state

  $deadline = (Get-Date).AddSeconds($StartTimeoutSeconds)
  $health = $null
  while ((Get-Date) -lt $deadline) {
    Start-Sleep -Milliseconds 400
    $health = Get-FixtureHealth
    if ($health.Ok) { break }
  }
  if (-not $health -or -not $health.Ok) {
    try { if (-not $proc.HasExited) { $proc.Kill() } } catch { }
    $errTail = ''
    foreach ($f in @($script:ErrLog, $script:OutLog)) { if (Test-Path -LiteralPath $f) { $errTail += "`n--- $f ---`n" + (Get-Content -LiteralPath $f -Tail 30 -ErrorAction SilentlyContinue) } }
    throw "Fixture server did not become healthy within $StartTimeoutSeconds s.$errTail"
  }

  # LAN reachability from this host (the devices use this exact URL).
  $lanHealth = Get-FixtureHealth -BaseUrl $script:LanBase -TimeoutSeconds 3
  $state.lanReachable = $lanHealth.Ok
  Save-FixtureState -State $state

  Write-Host ("fixtures  : RUNNING pid={0} port={1} window={2} rate={3}" -f $proc.Id, $Port, $Window, $Rate)
  Write-Host ("media     : {0}" -f $MediaDir)
  Write-Host ("local     : {0}/live.ts   {0}/live.m3u8" -f $script:LocalBase)
  Write-Host ("LAN       : {0}/live.ts   {0}/live.m3u8" -f $script:LanBase)
  if ($lanHealth.Ok) {
    Write-Host ("LAN check : OK ({0}/health)" -f $script:LanBase)
  } else {
    Write-Host ("LAN check : FAILED from this host ({0})" -f $lanHealth.Error)
    Write-Host '            Windows Firewall may be blocking inbound TCP. On the operator account, allow it with:'
    Write-Host ('            netsh advfirewall firewall add rule name="UHD fixture 18080" dir=in action=allow protocol=TCP localport=' + $Port)
  }
  Write-Host ("logs      : {0}  {1}" -f $script:OutLog, $script:ErrLog)
  Write-Host 'device commands:'
  Write-Host ("  pwsh -NoProfile -File app/port/scripts/device/soak.ps1 -Target <target> -Minutes 120 -Interval 60 -TsUrl {0}/live.ts" -f $script:LanBase)
  Write-Host ("  pwsh -NoProfile -File app/port/scripts/device/soak.ps1 -Target <target> -Minutes 120 -Interval 60 -HlsUrl {0}/live.m3u8" -f $script:LanBase)
  return [pscustomobject]@{ Started = $true; Health = $health; Pid = $proc.Id }
}

function Stop-Fixture {
  $state = Read-FixtureState
  if (-not $state) {
    $health = Get-FixtureHealth
    if ($health.Ok) {
      throw "A fixture server answers on $($script:LocalBase) but no state file exists; stop it manually (netstat -ano | findstr :$Port)."
    }
    Write-Host 'fixture not running (no state file)'
    return $false
  }
  $stopped = $false
  try {
    $proc = Get-Process -Id $state.pid -ErrorAction Stop
    Stop-Process -Id $state.pid -Force -ErrorAction Stop
    [void]$proc.WaitForExit(5000)
    $stopped = $true
    Write-Host ("stopped fixture pid={0}" -f $state.pid)
  } catch {
    Write-Host ("process {0} was not running: {1}" -f $state.pid, $_.Exception.Message)
  }
  Remove-Item -LiteralPath $script:StateFile -Force -ErrorAction SilentlyContinue
  # A previous start can leave an orphan when its parent shell was killed; on Windows
  # two processes may bind the same port with SO_REUSEADDR, which makes requests hit
  # an instance with a different start time. Kill any leftover server for this port.
  $orphans = Get-CimInstance Win32_Process -ErrorAction SilentlyContinue | Where-Object {
    $_.Name -match 'python' -and $_.CommandLine -match 'fixtures[\\/]server\.py' -and $_.CommandLine -match ('--port ' + $Port)
  }
  foreach ($orphan in $orphans) {
    try { Stop-Process -Id $orphan.ProcessId -Force -ErrorAction Stop; Write-Host ("stopped orphan fixture pid={0}" -f $orphan.ProcessId) } catch { }
  }
  Start-Sleep -Milliseconds 500
  $still = Test-PortInUse -Port $Port
  if ($still) {
    throw "Port $Port still accepts connections after stop; another process may own it."
  }
  return $stopped
}

function Invoke-FixtureVerify {
  $owned = $false
  $health = Get-FixtureHealth
  if (-not $health.Ok) {
    Write-Host 'fixture not running; starting a temporary instance for verification'
    $started = Start-Fixture
    if ($started.Started) { $owned = $true }
    $health = Get-FixtureHealth
  }

  $checks = New-Object System.Collections.Generic.List[object]

  Add-FixtureCheck -Checks $checks -Name 'health' -Ok ([bool]$health.Ok) -Detail ("status=" + $health.Json.status + " segments=" + $health.Json.segments)

  $ffmpegPath = $null
  try { $ffmpegPath = Resolve-FfmpegPath -Ffmpeg $Ffmpeg } catch { }

  # --- endless TS: read real bytes and check the TS sync byte -----------------
  $tsOk = $false
  $tsDetail = ''
  $tsBytes = 0
  $httpClient = $null
  try {
    $httpClient = New-Object System.Net.Http.HttpClient
    $httpClient.Timeout = [TimeSpan]::FromSeconds(20)
    $resp = $httpClient.GetAsync("$script:LocalBase/live.ts", [System.Net.Http.HttpCompletionOption]::ResponseHeadersRead).GetAwaiter().GetResult()
    $status = [int]$resp.StatusCode
    $contentType = ''
    if ($resp.Content.Headers.ContentType) { $contentType = $resp.Content.Headers.ContentType.ToString() }
    $stream = $resp.Content.ReadAsStreamAsync().GetAwaiter().GetResult()
    $buffer = New-Object byte[] (65536)
    $first = -1
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    while ($sw.Elapsed.TotalSeconds -lt 5 -and $tsBytes -lt 1048576) {
      $read = $stream.Read($buffer, 0, $buffer.Length)
      if ($read -le 0) { break }
      if ($first -lt 0) { $first = [int]$buffer[0] }
      $tsBytes += $read
    }
    $sw.Stop()
    $stream.Dispose()
    $resp.Dispose()
    $tsOk = ($status -eq 200) -and ($tsBytes -ge 524288) -and ($contentType -match 'video/mp2t') -and ($first -eq 0x47)
    $tsDetail = ("status={0} type={1} bytes={2} firstByte=0x{3:X2} in {4:n1}s" -f $status, $contentType, $tsBytes, $first, $sw.Elapsed.TotalSeconds)
  } catch {
    $tsDetail = 'request failed: ' + $_.Exception.Message
  } finally {
    if ($httpClient) { $httpClient.Dispose() }
  }
  Add-FixtureCheck -Checks $checks -Name 'live.ts endless stream (>=512 KiB, 0x47 sync, video/mp2t)' -Ok $tsOk -Detail $tsDetail

  # --- rolling HLS: playlist advances, segment is real TS --------------------
  $hlsOk = $false
  $hlsDetail = ''
  try {
    $p1 = Invoke-WebRequest -Uri "$script:LocalBase/live.m3u8" -UseBasicParsing -TimeoutSec 10
    $p1Text = Get-WebText -Response $p1
    $seq1 = -1
    $m = [regex]::Match($p1Text, '#EXT-X-MEDIA-SEQUENCE:(\d+)')
    if ($m.Success) { $seq1 = [int]$m.Groups[1].Value }
    Start-Sleep -Milliseconds 2300
    $p2 = Invoke-WebRequest -Uri "$script:LocalBase/live.m3u8" -UseBasicParsing -TimeoutSec 10
    $p2Text = Get-WebText -Response $p2
    $seq2 = -1
    $m = [regex]::Match($p2Text, '#EXT-X-MEDIA-SEQUENCE:(\d+)')
    if ($m.Success) { $seq2 = [int]$m.Groups[1].Value }
    $entries1 = ([regex]::Matches($p1Text, '#EXTINF:')).Count
    $entries2 = ([regex]::Matches($p2Text, '#EXTINF:')).Count
    $last1 = $seq1 + $entries1 - 1
    $last2 = $seq2 + $entries2 - 1
    $segMatch = [regex]::Match($p2Text, '(?m)^(/seg/\d+\.ts)$')
    $segOk = $false
    $segDetail = 'no segment URI in playlist'
    if ($segMatch.Success) {
      $segClient = New-Object System.Net.Http.HttpClient
      $segClient.Timeout = [TimeSpan]::FromSeconds(10)
      $segBytes = $segClient.GetByteArrayAsync($script:LocalBase + $segMatch.Groups[1].Value).GetAwaiter().GetResult()
      $segClient.Dispose()
      $firstSeg = -1
      if ($segBytes.Length -gt 0) { $firstSeg = [int]$segBytes[0] }
      $segOk = ($segBytes.Length -gt 188) -and ($firstSeg -eq 0x47)
      $segDetail = ("segment {0} bytes={1} firstByte=0x{2:X2}" -f $segMatch.Groups[1].Value, $segBytes.Length, $firstSeg)
    }
    $playlistOk = ($p1.StatusCode -eq 200) -and ($p2.StatusCode -eq 200) -and ($p2Text -match '#EXT-X-TARGETDURATION') -and ($last2 -gt $last1)
    $hlsOk = $playlistOk -and $segOk
    $hlsDetail = ("window first-seq {0} -> {1}; last-seq {2} -> {3}; {4}" -f $seq1, $seq2, $last1, $last2, $segDetail)
    $p1Text | Set-Content -LiteralPath (Join-Path $StateDir 'verify-live.m3u8') -Encoding UTF8
  } catch {
    $hlsDetail = 'request failed: ' + $_.Exception.Message
  }
  Add-FixtureCheck -Checks $checks -Name 'live.m3u8 advances and segments are TS' -Ok $hlsOk -Detail $hlsDetail

  # --- ffprobe the TS stream -------------------------------------------------
  $probeTsOk = $false
  $probeTsDetail = ''
  if ($ffmpegPath) {
    $ffprobe = Join-Path (Split-Path $ffmpegPath -Parent) 'ffprobe.exe'
    if (Test-Path -LiteralPath $ffprobe) {
      $run = Invoke-ExeRun -FilePath $ffprobe -Arguments @('-v', 'error', '-read_intervals', '0%+3', '-show_entries', 'stream=codec_name,width,height', '-of', 'json', "$script:LocalBase/live.ts") -TimeoutMs 30000
      $text = $run.Output + $run.Error
      $probeTsOk = ($run.ExitCode -eq 0) -and ($text -match 'h264') -and ($text -match '"width"')
      $probeTsDetail = ($text -replace "`r?`n", ' ').Trim()
      if ($probeTsDetail.Length -gt 300) { $probeTsDetail = $probeTsDetail.Substring(0, 300) + '...' }
    } else {
      $probeTsDetail = "ffprobe not found next to $ffmpegPath"
    }
  } else {
    $probeTsDetail = 'ffmpeg not found'
  }
  Add-FixtureCheck -Checks $checks -Name 'ffprobe live.ts (h264 video + width)' -Ok $probeTsOk -Detail $probeTsDetail

  # --- ffprobe the HLS playlist ---------------------------------------------
  $probeHlsOk = $false
  $probeHlsDetail = ''
  if ($ffmpegPath) {
    $ffprobe = Join-Path (Split-Path $ffmpegPath -Parent) 'ffprobe.exe'
    if (Test-Path -LiteralPath $ffprobe) {
      $run = Invoke-ExeRun -FilePath $ffprobe -Arguments @('-v', 'error', '-show_entries', 'format=format_name', '-of', 'default=nw=1', "$script:LocalBase/live.m3u8") -TimeoutMs 40000
      $text = ($run.Output + $run.Error).Trim()
      $probeHlsOk = ($run.ExitCode -eq 0) -and ($text -match 'hls')
      $probeHlsDetail = $text
    } else {
      $probeHlsDetail = 'ffprobe not found'
    }
  } else {
    $probeHlsDetail = 'ffmpeg not found'
  }
  Add-FixtureCheck -Checks $checks -Name 'ffprobe live.m3u8 (format contains hls)' -Ok $probeHlsOk -Detail $probeHlsDetail

  $failed = @($checks | Where-Object { -not $_.ok })
  $verdict = 'PASS'
  if ($failed.Count -gt 0) { $verdict = 'FAIL' }
  $summary = [ordered]@{
    kind        = 'fixtures-verify'
    at          = (Get-Date).ToString('o')
    port        = $Port
    lanAddress  = $LanAddress
    mediaDir    = $MediaDir
    checks      = $checks.ToArray()
    verdict     = $verdict
  }
  if (-not (Test-Path -LiteralPath $StateDir)) { [void](New-Item -ItemType Directory -Path $StateDir -Force) }
  $verifyPath = Join-Path $StateDir ('verify-' + (Get-Date).ToString('yyyyMMddTHHmmss') + '.json')
  ($summary | ConvertTo-Json -Depth 8) | Set-Content -LiteralPath $verifyPath -Encoding UTF8
  Write-Host ("verify    : {0}" -f $verifyPath)

  if ($owned) { [void](Stop-Fixture) }

  if ($failed.Count -gt 0) {
    Write-Host 'RESULT: FIXTURES VERIFY FAIL'
    return 2
  }
  Write-Host 'RESULT: FIXTURES VERIFY PASS'
  return 0
}

try {
  . "$PSScriptRoot\common.ps1"
  switch ($Action) {
    'start' { [void](Start-Fixture); exit 0 }
    'stop' { [void](Stop-Fixture); exit 0 }
    'status' {
      $state = Read-FixtureState
      $health = Get-FixtureHealth
      if ($health.Ok) {
        Write-Host ("fixture RUNNING on {0}/live.ts  {0}/live.m3u8" -f $script:LanBase)
        Write-Host ("health    : {0}" -f ($health.Raw.Trim()))
        if ($state) { Write-Host ("pid={0} media={1} startedAt={2}" -f $state.pid, $state.mediaDir, $state.startedAt) }
        exit 0
      }
      Write-Host ("fixture NOT RUNNING (no health on {0}/health)" -f $script:LocalBase)
      if ($state) { Write-Host ("stale state: pid={0} startedAt={1}; run -Action stop" -f $state.pid, $state.startedAt) }
      exit 2
    }
    'verify' { exit (Invoke-FixtureVerify) }
  }
} catch {
  Write-Host ("ERROR: " + $_.Exception.Message)
  if ($_.ScriptStackTrace) { Write-Host ("stack: " + $_.ScriptStackTrace) }
  exit 2
}







