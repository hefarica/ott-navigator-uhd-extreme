#Requires -Version 5.1
<#
.SYNOPSIS
  Orchestrate the Xtream reference-server checks: contract, normalizer self-test,
  optional real-panel capture, and real-panel equivalence.

.DESCRIPTION
  Steps, in order:
    1. tests/contract.php            synthetic contract suite (always)
    2. tests/equivalence.php --self-test   normalizer self-tests (always)
    3. tools/capture_fixtures.php    only when OTT_XTREAM_URL/USER/PASS are set
    4. tests/equivalence.php         real-panel capture vs replayed service

  With no real capture and no credentials this script ends BLOCKED (exit 3) and
  prints the exact capture command; it never treats synthetic fixtures as real
  evidence. Credentials are read from the environment only and are never printed.

  Exit codes:
    0  contract + self-test green and real-panel equivalence has 0 differences
    1  a contract/normalizer check failed or the equivalence suite found diffs
    2  tooling/usage failure (PHP not found, script missing)
    3  BLOCKED: no real capture available (or capture was not possible)

.PARAMETER PhpPath
  Explicit path to php.exe or to the PHP directory that contains php.exe.

.PARAMETER Fixtures
  Capture directory for the equivalence suite (default server/fixtures/real).

.PARAMETER Recapture
  Re-run the capture even when a previous capture exists (requires OTT_XTREAM_*).
  Capture always overwrites the target directory when run from this script.

.PARAMETER SkipCapture
  Never run the capture; only replay an existing capture.

.PARAMETER SkipContract
  Skip the synthetic contract suite (equivalence still runs).

.EXAMPLE
  pwsh -NoProfile -File app/port/server/tools/test.ps1

.EXAMPLE
  $env:OTT_XTREAM_URL='http://panel.example:8080'
  $env:OTT_XTREAM_USER='<user>'
  $env:OTT_XTREAM_PASS='<pass>'
  pwsh -NoProfile -File app/port/server/tools/test.ps1 -Recapture
#>
[CmdletBinding()]
param(
  [string]$PhpPath = '',
  [string]$Fixtures = '',
  [switch]$Recapture,
  [switch]$SkipCapture,
  [switch]$SkipContract
)

$ErrorActionPreference = 'Stop'
$serverRoot = Split-Path -Parent $PSScriptRoot

function Resolve-PhpExe([string]$Explicit) {
  $candidates = New-Object System.Collections.Generic.List[string]
  if ($Explicit) {
    if (Test-Path -LiteralPath $Explicit -PathType Container) {
      $candidates.Add((Join-Path $Explicit 'php.exe'))
    } else {
      $candidates.Add($Explicit)
    }
  }
  if ($env:PHP_EXE) { $candidates.Add($env:PHP_EXE) }
  $cmd = Get-Command php -ErrorAction SilentlyContinue
  if ($cmd -and $cmd.Source) { $candidates.Add($cmd.Source) }
  if ($env:LOCALAPPDATA) {
    $wingetRoot = Join-Path $env:LOCALAPPDATA 'Microsoft\WinGet\Packages'
    if (Test-Path -LiteralPath $wingetRoot -PathType Container) {
      Get-ChildItem -LiteralPath $wingetRoot -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -like 'PHP.PHP.8.4_*' } |
        ForEach-Object { $candidates.Add((Join-Path $_.FullName 'php.exe')) }
    }
    $candidates.Add((Join-Path $env:LOCALAPPDATA 'php84\php.exe'))
  }
  foreach ($candidate in $candidates) {
    if (-not $candidate) { continue }
    if (Test-Path -LiteralPath $candidate -PathType Leaf) {
      return (Resolve-Path -LiteralPath $candidate).Path
    }
  }
  return $null
}

function Get-StepStatus([int]$Code) {
  switch ($Code) {
    0 { return 'PASS' }
    1 { return 'FAIL' }
    2 { return 'ERROR' }
    3 { return 'BLOCKED' }
    default { return "EXIT $Code" }
  }
}

function Invoke-PhpStep([string]$ScriptPath, [string[]]$Arguments = @()) {
  Write-Host ''
  Write-Host ('-- ' + (Split-Path -Leaf $ScriptPath) + ' --')
  & $script:Php $ScriptPath @Arguments | Out-Host
  return $LASTEXITCODE
}

$php = Resolve-PhpExe $PhpPath
if (-not $php) {
  Write-Output 'ERROR: php.exe not found.'
  Write-Output '  install: winget install --id PHP.PHP.8.4 -e'
  Write-Output '  or pass -PhpPath <php.exe or PHP directory>'
  exit 2
}
$script:Php = $php

$contract = Join-Path $serverRoot 'tests\contract.php'
$equivalence = Join-Path $serverRoot 'tests\equivalence.php'
$metadata = Join-Path $serverRoot 'tests\metadata.php'
$capture = Join-Path $serverRoot 'tools\capture_fixtures.php'
foreach ($required in @($contract, $equivalence, $metadata, $capture)) {
  if (-not (Test-Path -LiteralPath $required -PathType Leaf)) {
    Write-Output ('ERROR: missing script: ' + $required)
    exit 2
  }
}

$fixturesDir = if ($Fixtures) { $Fixtures } else { Join-Path $serverRoot 'fixtures\real' }
$captureExists = Test-Path -LiteralPath (Join-Path $fixturesDir 'manifest.json')

$credentialNames = @('OTT_XTREAM_URL', 'OTT_XTREAM_USER', 'OTT_XTREAM_PASS')
$missing = @()
foreach ($name in $credentialNames) {
  $value = [Environment]::GetEnvironmentVariable($name)
  if ([string]::IsNullOrEmpty($value)) { $missing += $name }
}
$credentialsPresent = ($missing.Count -eq 0)

Write-Output '== Xtream reference server checks =='
Write-Output ('php      : ' + $php)
Write-Output ('server   : ' + $serverRoot)
Write-Output ('fixtures : ' + $fixturesDir)
Write-Output ('capture  : ' + $(if ($captureExists) { 'present' } else { 'absent' }))
Write-Output ('env      : ' + $(if ($credentialsPresent) { 'OTT_XTREAM_* present (values hidden)' } else { 'missing ' + ($missing -join ', ') }))

$exitCode = 0
$contractCode = 0
$selfTestCode = 0
$metadataCode = 0
$captureCode = $null
$equivalenceCode = 3

if (-not $SkipContract) {
  $contractCode = Invoke-PhpStep $contract
  if ($contractCode -ne 0) { $exitCode = 1 }
}

$selfTestCode = Invoke-PhpStep $equivalence @('--self-test')
if ($selfTestCode -ne 0) { $exitCode = 1 }

$captureSelfTestCode = Invoke-PhpStep $capture @('--self-test')
if ($captureSelfTestCode -ne 0) { $exitCode = 1 }

$metadataCode = Invoke-PhpStep $metadata
if ($metadataCode -ne 0) { $exitCode = 1 }

if (-not $SkipCapture -and $credentialsPresent) {
  if ($captureExists -and -not $Recapture) {
    Write-Output ''
    Write-Output '-- capture --'
    Write-Output ('existing capture found; keeping it (use -Recapture to refresh): ' + $fixturesDir)
    $captureCode = 0
  } else {
    $captureArguments = @(('--out=' + $fixturesDir), '--force')
    $captureCode = Invoke-PhpStep $capture $captureArguments
  }
} elseif (-not $SkipCapture -and -not $credentialsPresent) {
  Write-Output ''
  Write-Output '-- capture --'
  Write-Output 'skipped: OTT_XTREAM_URL / OTT_XTREAM_USER / OTT_XTREAM_PASS are not set'
}

# The equivalence suite always runs: with no capture it reports BLOCKED (exit 3)
# and never a fabricated pass.
$equivalenceArgs = @()
if ($Fixtures) { $equivalenceArgs += ('--fixtures=' + $Fixtures) }
$equivalenceCode = Invoke-PhpStep $equivalence $equivalenceArgs

$hardFailure = ($contractCode -ne 0) -or ($selfTestCode -ne 0) -or ($metadataCode -ne 0) -or ($captureSelfTestCode -ne 0) -or ($null -ne $captureCode -and $captureCode -ne 0)
if ($hardFailure) {
  $exitCode = 1
} elseif ($equivalenceCode -eq 3) {
  $exitCode = 3
} elseif ($equivalenceCode -ne 0) {
  $exitCode = 1
} else {
  $exitCode = 0
}

Write-Output ''
Write-Output '== summary =='
if (-not $SkipContract) {
  Write-Output ('contract          : ' + (Get-StepStatus $contractCode) + ' (exit ' + $contractCode + ')')
}
Write-Output ('normalizer        : ' + (Get-StepStatus $selfTestCode) + ' (exit ' + $selfTestCode + ')')
Write-Output ('metadata sidecar  : ' + (Get-StepStatus $metadataCode) + ' (exit ' + $metadataCode + ')')
Write-Output ('capture redaction : ' + (Get-StepStatus $captureSelfTestCode) + ' (exit ' + $captureSelfTestCode + ')')
if ($null -ne $captureCode) {
  Write-Output ('capture           : ' + (Get-StepStatus $captureCode) + ' (exit ' + $captureCode + ')')
} else {
  Write-Output 'capture           : not run'
}
Write-Output ('real-panel equiv  : ' + (Get-StepStatus $equivalenceCode) + ' (exit ' + $equivalenceCode + ')')

if ($exitCode -eq 3) {
  Write-Output 'RESULT: BLOCKED - real-panel fixtures are absent; capture command:'
  Write-Output '  $env:OTT_XTREAM_URL=''http://<panel-host>:<port>'''
  Write-Output '  $env:OTT_XTREAM_USER=''<panel-user>'''
  Write-Output '  $env:OTT_XTREAM_PASS=''<panel-pass>'''
  Write-Output '  php app/port/server/tools/capture_fixtures.php'
} elseif ($exitCode -eq 0) {
  Write-Output 'RESULT: PASS - contract + normalizer + metadata sidecar + real-panel equivalence are green.'
} else {
  Write-Output 'RESULT: FAIL - see the step output above.'
}

exit $exitCode
