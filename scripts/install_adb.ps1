#Requires -Version 5.1
<#
.SYNOPSIS
  Run scripts/install_adb.sh (G7-a ADB distribution helper) with Git Bash on Windows.

.DESCRIPTION
  The bash script itself is the contract; this wrapper only locates a suitable bash.
  `bash` on this host resolves to C:\Windows\system32\bash.exe (WSL), which cannot see the
  Windows checkout paths, so Git Bash is preferred explicitly:

    %ProgramFiles%\Git\bin\bash.exe
    %ProgramFiles(x86)%\Git\bin\bash.exe
    %LOCALAPPDATA%\Programs\Git\bin\bash.exe
    <git --exec-path>\..\..\bin\bash.exe

  All arguments are forwarded unchanged. Exit code is the bash script's exit code; when no
  Git Bash is found this wrapper exits 2.

.EXAMPLE
  pwsh -NoProfile -File app\port\scripts\install_adb.ps1 --target xiaomi-mitv-4k --dry-run

.EXAMPLE
  pwsh -NoProfile -File app\port\scripts\install_adb.ps1 --target firetv-aftka --connect 192.168.1.40:5555 --launch
#>
[CmdletBinding()]
param(
  [Parameter(ValueFromRemainingArguments = $true)]
  [string[]]$Arguments
)

$ErrorActionPreference = 'Stop'
$script = Join-Path $PSScriptRoot 'install_adb.sh'
if (-not (Test-Path -LiteralPath $script)) {
  Write-Host "ERROR: missing $script"
  exit 2
}

$candidates = @(
  (Join-Path $env:ProgramFiles 'Git\bin\bash.exe'),
  (Join-Path ${env:ProgramFiles(x86)} 'Git\bin\bash.exe'),
  (Join-Path $env:LOCALAPPDATA 'Programs\Git\bin\bash.exe')
)
$bash = $candidates | Where-Object { $_ -and (Test-Path -LiteralPath $_) } | Select-Object -First 1
if (-not $bash) {
  # Derive from git's own installation when git is available.
  $git = Get-Command git -ErrorAction SilentlyContinue
  if ($git) {
    $execPath = (& $git.Source --exec-path 2>$null | Select-Object -First 1)
    if ($execPath) {
      $derived = Join-Path (Split-Path -Parent (Split-Path -Parent $execPath)) 'bin\bash.exe'
      if (Test-Path -LiteralPath $derived) { $bash = $derived }
    }
  }
}
if (-not $bash) {
  Write-Host 'ERROR: Git Bash not found. Install Git for Windows, or run the bash script directly'
  Write-Host '       from Git Bash: bash app/port/scripts/install_adb.sh --help'
  Write-Host '       (WSL bash is not suitable: it cannot see the Windows checkout paths.)'
  exit 2
}

Write-Host "bash      : $bash"
# Git Bash expects POSIX-style paths; the Windows form with backslashes is not portable there.
$scriptPosix = $script -replace '\\', '/'
& $bash $scriptPosix @Arguments
exit $LASTEXITCODE
