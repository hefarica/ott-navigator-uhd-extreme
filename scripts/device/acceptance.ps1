#Requires -Version 5.1
<#
.SYNOPSIS
  One command per device-run task: the full acceptance sequence for one target.

.DESCRIPTION
  Runs, in order, with real output and stop-on-first-device-failure:

    1. preflight.ps1  (target must be ONLINE with the expected identity)
    2. fixtures.ps1 -Action start   (unless -SkipFixtures; stopped in `finally`)
    3. install.ps1
    4. probe.ps1
    5. soak.ps1 -Minutes N -TsUrl ...    (unless -SkipSoak)
    6. soak.ps1 -Minutes N -HlsUrl ...   (unless -SkipSoak)
    7. zap30.ps1
    8. crashcheck.ps1
    9. settings-integrity.ps1
   10. gms-check.ps1                    (fire-tv profile only; -SkipGms to omit)

  Every step's exit code, output tail and evidence directory are written to
  docs/devices/<target>/acceptance-<stamp>/summary.json. The command exits 0 only
  when every executed step passed; otherwise it exits 2.

  This is the exact command a future device run uses (see scripts/device/README.md):

    pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target xiaomi-mitv-4k `
      -Minutes 120 -Interval 60 `
      -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8

  No APK default lives here: install.ps1 resolves the base-debug APK for the target's
  ABI (universal if produced, else app-base-<abi>-debug.apk), and gms-check.ps1 resolves
  it again for the banner attribute. Pass -ApkPath to force one file into both steps.

.PARAMETER Profile
  mitv | firetv | generic. Defaults from -Target.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target firetv-aftka `
    -Minutes 120 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
#>
[CmdletBinding()]
param(
  [string]$Target = 'xiaomi-mitv-4k',
  [ValidateSet('mitv', 'firetv', 'generic')][string]$Profile = '',
  [string]$Serial = '',
  [string]$Adb = '',
  [string]$MiTvAddress = '192.168.1.2:5555',
  [string]$FireTvAddress = '',
  [switch]$SkipConnect,
  [int]$ProbeTimeoutSeconds = 20,
  [string]$ApkPath = '',
  [double]$Minutes = 120,
  [int]$Interval = 60,
  [string]$TsUrl = '',
  [string]$HlsUrl = '',
  [string]$Ffmpeg = '',
  [string]$Python = '',
  [string]$LanAddress = '192.168.1.3',
  [int]$FixturePort = 18080,
  [switch]$SkipFixtures,
  [switch]$SkipSoak,
  [switch]$SkipZap,
  [switch]$SkipGms,
  [string]$EvidenceRoot = ''
)

$ErrorActionPreference = 'Stop'

try {
  . "$PSScriptRoot\common.ps1"

  if (-not $Profile) {
    switch ($Target) {
      'xiaomi-mitv-4k' { $Profile = 'mitv' }
      'firetv-aftka' { $Profile = 'firetv' }
      default { $Profile = 'generic' }
    }
  }
  if (-not $SkipSoak.IsPresent -and (-not $TsUrl -and -not $HlsUrl)) {
    throw 'Soak was not skipped but no fixture URL was given: pass -TsUrl and/or -HlsUrl, or -SkipSoak for a non-soak sequence.'
  }

  Write-Output '== acceptance =='
  Write-Output ("timestamp : {0}" -f (Get-Date).ToString('o'))
  Write-Output ("target    : {0} (profile {1})" -f $Target, $Profile)

  $stamp = (Get-Date).ToString('yyyyMMddTHHmmss')
  $root = $EvidenceRoot
  if (-not $root) { $root = $script:DefaultEvidenceRoot }
  if (-not [System.IO.Path]::IsPathRooted($root)) { $root = Join-Path (Get-Location).Path $root }
  $evidenceDir = Join-Path (Join-Path $root $Target) ("acceptance-" + $stamp)
  if (-not (Test-Path -LiteralPath $evidenceDir)) { [void](New-Item -ItemType Directory -Path $evidenceDir -Force) }

  $scriptPath = $PSScriptRoot
  $steps = New-Object System.Collections.Generic.List[object]
  $fixtureStarted = $false
  $aborted = $null

  function Invoke-Step {
    param(
      [string]$Name,
      [string[]]$Arguments,
      [int]$TimeoutMs = 0
    )
    Write-Host ''
    Write-Host ("---- step: {0} ----" -f $Name)
    $full = @('-NoProfile', '-File') + $Arguments
    $run = Invoke-ExeRun -FilePath 'pwsh' -Arguments $full -TimeoutMs ($(if ($TimeoutMs -gt 0) { $TimeoutMs } else { 24 * 60 * 60 * 1000 }))
    $text = ($run.Output + $run.Error).TrimEnd()
    Write-Host $text
    $step = [ordered]@{
      name      = $Name
      command   = ('pwsh ' + ($full -join ' '))
      exitCode  = $run.ExitCode
      timedOut  = $run.TimedOut
      outputTail = (($text -split "`r?`n") | Select-Object -Last 25) -join "`n"
    }
    $steps.Add($step)
    if ($run.TimedOut) { throw "step '$Name' timed out" }
    return $step
  }

  try {
    # 1. preflight: the target must be online before anything else is attempted.
    $preArgs = @(
      (Join-Path $scriptPath 'preflight.ps1'),
      '-Require', $Target,
      '-MiTvAddress', $MiTvAddress,
      '-ProbeTimeoutSeconds', [string]$ProbeTimeoutSeconds,
      '-EvidenceDir', (Join-Path $root $Target)
    )
    if ($FireTvAddress) { $preArgs += @('-FireTvAddress', $FireTvAddress) }
    if ($SkipConnect.IsPresent) { $preArgs += '-SkipConnect' }
    $pre = Invoke-Step -Name 'preflight' -Arguments $preArgs -TimeoutMs 180000
    if ($pre.exitCode -ne 0) {
      $aborted = 'preflight failed: the target is not online with the expected identity; device steps were not run.'
      throw $aborted
    }

    # 2. fixtures (started here, stopped in finally)
    if (-not $SkipFixtures.IsPresent) {
      $fix = Invoke-Step -Name 'fixtures-start' -Arguments @(
        (Join-Path $scriptPath 'fixtures.ps1'),
        '-Action', 'start',
        '-LanAddress', $LanAddress,
        '-Port', [string]$FixturePort,
        '-Ffmpeg', $Ffmpeg,
        '-Python', $Python
      ) -TimeoutMs 300000
      if ($fix.exitCode -ne 0) { $aborted = 'fixture server failed to start'; throw $aborted }
      $fixtureStarted = $true
    }

    # 3. install
    $installArgs = @(
      (Join-Path $scriptPath 'install.ps1'),
      '-Target', $Target,
      '-MiTvAddress', $MiTvAddress,
      '-EvidenceRoot', $root
    )
    if ($ApkPath) { $installArgs += @('-ApkPath', $ApkPath) }
    if ($Serial) { $installArgs += @('-Serial', $Serial) }
    if ($SkipConnect.IsPresent) { $installArgs += '-SkipConnect' }
    $install = Invoke-Step -Name 'install' -Arguments $installArgs -TimeoutMs 600000
    if ($install.exitCode -ne 0) { $aborted = 'install failed'; throw $aborted }

    # 4. probe
    $probeArgs = @(
      (Join-Path $scriptPath 'probe.ps1'),
      '-Target', $Target,
      '-MiTvAddress', $MiTvAddress,
      '-EvidenceRoot', $root
    )
    if ($Serial) { $probeArgs += @('-Serial', $Serial) }
    if ($SkipConnect.IsPresent) { $probeArgs += '-SkipConnect' }
    $probe = Invoke-Step -Name 'probe' -Arguments $probeArgs -TimeoutMs 300000
    if ($probe.exitCode -ne 0) { $aborted = 'probe failed'; throw $aborted }

    # 5+6. soak TS then HLS (each up to -Minutes; plus sampling overhead)
    if (-not $SkipSoak.IsPresent) {
      if ($TsUrl) {
        $soakArgs = @(
          (Join-Path $scriptPath 'soak.ps1'), '-Target', $Target,
          '-Minutes', [string]$Minutes, '-Interval', [string]$Interval,
          '-TsUrl', $TsUrl, '-EvidenceRoot', $root
        )
        if ($Serial) { $soakArgs += @('-Serial', $Serial) }
        $soak = Invoke-Step -Name 'soak-ts' -Arguments $soakArgs -TimeoutMs ([int](($Minutes + 15) * 60 * 1000))
        if ($soak.exitCode -ne 0) { $aborted = 'soak TS failed'; throw $aborted }
      }
      if ($HlsUrl) {
        $soakArgs = @(
          (Join-Path $scriptPath 'soak.ps1'), '-Target', $Target,
          '-Minutes', [string]$Minutes, '-Interval', [string]$Interval,
          '-HlsUrl', $HlsUrl, '-EvidenceRoot', $root
        )
        if ($Serial) { $soakArgs += @('-Serial', $Serial) }
        $soak = Invoke-Step -Name 'soak-hls' -Arguments $soakArgs -TimeoutMs ([int](($Minutes + 15) * 60 * 1000))
        if ($soak.exitCode -ne 0) { $aborted = 'soak HLS failed'; throw $aborted }
      }
    }

    # 7. zap30
    if (-not $SkipZap.IsPresent) {
      $zapArgs = @(
        (Join-Path $scriptPath 'zap30.ps1'), '-Target', $Target,
        '-EvidenceRoot', $root
      )
      if ($Serial) { $zapArgs += @('-Serial', $Serial) }
      if ($SkipConnect.IsPresent) { $zapArgs += '-SkipConnect' }
      $zap = Invoke-Step -Name 'zap30' -Arguments $zapArgs -TimeoutMs 900000
      if ($zap.exitCode -ne 0) { $aborted = 'zap30 failed'; throw $aborted }
    }

    # 8. crashcheck
    $crashArgs = @(
      (Join-Path $scriptPath 'crashcheck.ps1'), '-Target', $Target, '-EvidenceRoot', $root
    )
    if ($Serial) { $crashArgs += @('-Serial', $Serial) }
    if ($SkipConnect.IsPresent) { $crashArgs += '-SkipConnect' }
    $crash = Invoke-Step -Name 'crashcheck' -Arguments $crashArgs -TimeoutMs 300000
    if ($crash.exitCode -ne 0) { $aborted = 'crashcheck failed'; throw $aborted }

    # 9. settings integrity
    $settingsArgs = @(
      (Join-Path $scriptPath 'settings-integrity.ps1'), '-Target', $Target, '-EvidenceRoot', $root
    )
    if ($Serial) { $settingsArgs += @('-Serial', $Serial) }
    if ($SkipConnect.IsPresent) { $settingsArgs += '-SkipConnect' }
    $settings = Invoke-Step -Name 'settings-integrity' -Arguments $settingsArgs -TimeoutMs 600000
    if ($settings.exitCode -ne 0) { $aborted = 'settings integrity failed'; throw $aborted }

    # 10. gms-check for the Fire TV profile
    if ($Profile -eq 'firetv' -and -not $SkipGms.IsPresent) {
      $gmsArgs = @(
        (Join-Path $scriptPath 'gms-check.ps1'), '-Target', $Target, '-EvidenceRoot', $root
      )
      if ($Serial) { $gmsArgs += @('-Serial', $Serial) }
      if ($FireTvAddress) { $gmsArgs += @('-FireTvAddress', $FireTvAddress) }
      if ($SkipConnect.IsPresent) { $gmsArgs += '-SkipConnect' }
      if ($ApkPath) { $gmsArgs += @('-ApkPath', $ApkPath) }
      $gms = Invoke-Step -Name 'gms-check' -Arguments $gmsArgs -TimeoutMs 300000
      if ($gms.exitCode -ne 0) { $aborted = 'gms-check failed'; throw $aborted }
    } else {
      $steps.Add([ordered]@{ name = 'gms-check'; command = '(not applicable)'; exitCode = $null; timedOut = $false; outputTail = 'skipped: profile is not fire-tv or -SkipGms' })
    }
  } catch {
    if (-not $aborted) { $aborted = ('unexpected failure: ' + $_.Exception.Message) }
  } finally {
    if ($fixtureStarted) {
      try {
        $stop = Invoke-ExeRun -FilePath 'pwsh' -Arguments @('-NoProfile', '-File', (Join-Path $scriptPath 'fixtures.ps1'), '-Action', 'stop', '-Port', [string]$FixturePort) -TimeoutMs 60000
        Write-Host $stop.Output
      } catch { Write-Host ('fixtures stop failed: ' + $_.Exception.Message) }
    }
  }

  $failed = @($steps | Where-Object { $_.exitCode -ne $null -and $_.exitCode -ne 0 })
  $verdict = 'PASS'
  if ($failed.Count -gt 0 -or $aborted) { $verdict = 'FAIL' }
  $summary = [ordered]@{
    kind        = 'acceptance'
    at          = (Get-Date).ToString('o')
    target      = $Target
    profile     = $Profile
    minutes     = $Minutes
    interval    = $Interval
    tsUrl       = $TsUrl
    hlsUrl      = $HlsUrl
    verdict     = $verdict
    aborted     = $aborted
    steps       = $steps.ToArray()
    evidenceDir = $evidenceDir
  }
  [void](Save-EvidenceJson -Path (Join-Path $evidenceDir 'summary.json') -Object $summary)

  Write-Output ''
  Write-Output ("RESULT: ACCEPTANCE {0}" -f $verdict)
  foreach ($s in $steps) { Write-Output ("  {0,-18} exit={1}" -f $s.name, $s.exitCode) }
  if ($aborted) { Write-Output ("  aborted: " + $aborted) }
  Write-Output ("evidence  : {0}" -f $evidenceDir)
  if ($verdict -eq 'PASS') { exit 0 }
  exit 2
} catch {
  Write-Output ("ERROR: " + $_.Exception.Message)
  exit 2
}


