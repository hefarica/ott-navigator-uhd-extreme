#Requires -Version 5.1
<#
.SYNOPSIS
  Run the Xtream-compatible panel contract tests with the local PHP 8.4 CLI.

.DESCRIPTION
  Locates php.exe (explicit -PhpPath, $env:PHP_EXE, PATH, the winget PHP.PHP.8.4
  package, then %LOCALAPPDATA%\php84) and runs tests/contract.php. The runner
  starts its own PHP built-in server on a free loopback port, exercises the real
  endpoints against the synthetic fixtures and exits non-zero on any mismatch.

  No Composer and no Docker are involved.

.PARAMETER PhpPath
  Explicit path to php.exe or to the PHP directory that contains php.exe.

.EXAMPLE
  pwsh -NoProfile -File app/port/server/scripts/test.ps1

.EXAMPLE
  powershell -NoProfile -ExecutionPolicy Bypass -File app/port/server/scripts/test.ps1 -PhpPath C:\php84
#>
[CmdletBinding()]
param(
  [string]$PhpPath = ''
)

$ErrorActionPreference = 'Stop'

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

$php = Resolve-PhpExe $PhpPath
if (-not $php) {
  Write-Output 'ERROR: php.exe not found.'
  Write-Output '  install: winget install --id PHP.PHP.8.4 -e'
  Write-Output '  or pass -PhpPath <php.exe or PHP directory>'
  exit 2
}

$contractTests = Join-Path $PSScriptRoot '..\tests\contract.php'
if (-not (Test-Path -LiteralPath $contractTests -PathType Leaf)) {
  Write-Output ("ERROR: contract test runner not found: " + $contractTests)
  exit 2
}

Write-Output ("php      : " + $php)
Write-Output ("runner   : " + (Resolve-Path -LiteralPath $contractTests).Path)
Write-Output ''

& $php (Resolve-Path -LiteralPath $contractTests).Path
exit $LASTEXITCODE
