#Requires -Version 5.1
<#
.SYNOPSIS
  PHP CLI environment check for the OTT Navigator UHD Extreme LAN/HLS probe server.

.DESCRIPTION
  Locates the PHP 8.4 x64 CLI on this host, prints its real version, binary path,
  loaded php.ini, extension_dir and the full `php -m` module list, then verifies
  that every extension the future Xtream/HLS endpoints need is actually loaded:
  openssl, json, simplexml, mbstring, curl, dom.

  The check is read-only. It does not install PHP, does not write php.ini, does
  not use the network, and does not touch Docker or Composer.

  Extension state is decided by two independent signals: the `php -m` listing and
  `extension_loaded()` inside the PHP process. A required extension counts as OK
  only when both agree.

  Exit codes
    0  PHP found and every required extension is loaded
    2  PHP CLI not found
    3  PHP found, but at least one required extension is missing
    1  the check itself could not run (php -v failed or returned nothing)

.PARAMETER PhpPath
  Explicit path to php.exe, or to the PHP directory that contains php.exe.
  Default: $env:PHP_EXE, then `php` on PATH, then the winget package directory
  PHP.PHP.8.4_*, then %LOCALAPPDATA%\php84\php.exe (portable-zip fallback).

.PARAMETER RequiredExtension
  Extensions that must be loaded. Default:
  openssl, json, simplexml, mbstring, curl, dom.

.EXAMPLE
  pwsh -NoProfile -File app/port/tools/php/check_env.ps1

.EXAMPLE
  powershell -NoProfile -ExecutionPolicy Bypass -File app/port/tools/php/check_env.ps1 -PhpPath C:\php84
#>
[CmdletBinding()]
param(
  [string]$PhpPath = '',
  [string[]]$RequiredExtension = @('openssl', 'json', 'simplexml', 'mbstring', 'curl', 'dom')
)

function Write-Line([string]$Text) {
  Write-Output $Text
}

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

function Invoke-Php([string]$Exe, [string[]]$Arguments) {
  $output = @()
  $exitCode = $null
  try {
    $output = @(& $Exe @Arguments 2>&1 | ForEach-Object { [string]$_ })
    $exitCode = $LASTEXITCODE
  } catch {
    return [pscustomobject]@{
      Output   = @()
      ExitCode = $null
      Error    = $_.Exception.Message
    }
  }
  return [pscustomobject]@{
    Output   = $output
    ExitCode = $exitCode
    Error    = ''
  }
}

function Get-ListedModules([string[]]$Output) {
  # Module names live between the "[PHP Modules]" and "[Zend Modules]" markers.
  # Names are stored lower-cased: php -m prints "SimpleXML", the requirement is
  # "simplexml", and extension names are case-insensitive everywhere that counts.
  $set = New-Object 'System.Collections.Generic.HashSet[string]'
  $inside = $false
  foreach ($line in $Output) {
    $text = ([string]$line).Trim()
    if ($text -eq '[PHP Modules]') { $inside = $true; continue }
    if ($text -eq '[Zend Modules]') { $inside = $false; continue }
    if (-not $inside) { continue }
    if (-not $text) { continue }
    if ($text.StartsWith('[')) { continue }
    [void]$set.Add($text.ToLowerInvariant())
  }
  return $set
}

function Get-ExtensionLoadMap([string]$Exe, [string[]]$Extensions) {
  # Authoritative per-extension probe executed inside PHP itself.
  $literals = New-Object System.Collections.Generic.List[string]
  foreach ($extension in $Extensions) {
    $name = ($extension -replace '[^A-Za-z0-9_]', '')
    if (-not $name) { continue }
    $literals.Add("'" + $name + "'")
  }
  $map = New-Object 'System.Collections.Generic.Dictionary[string,string]'
  if ($literals.Count -eq 0) { return $map }
  $code = '$exts = array(' + ($literals -join ',') + '); ' +
          'foreach ($exts as $ext) { echo $ext, ''='', extension_loaded($ext) ? ''1'' : ''0'', PHP_EOL; }'
  $run = Invoke-Php $Exe @('-r', $code)
  foreach ($line in $run.Output) {
    $m = [regex]::Match(([string]$line).Trim(), '^(?<name>[A-Za-z0-9_]+)=(?<state>[01])$')
    if ($m.Success) {
      $map[$m.Groups['name'].Value.ToLowerInvariant()] = $m.Groups['state'].Value
    }
  }
  return $map
}

$exitCode = 0
try {
  Write-Line '== OTT Navigator UHD Extreme PHP environment check =='
  Write-Line ("timestamp : {0}" -f (Get-Date).ToString('o'))
  Write-Line ("host      : {0}" -f $env:COMPUTERNAME)

  $php = Resolve-PhpExe $PhpPath
  if (-not $php) {
    Write-Line 'ERROR: php.exe not found.'
    Write-Line '  install : winget install --id PHP.PHP.8.4 -e'
    Write-Line '  or pass : -PhpPath <path to php.exe or to the PHP directory>'
    exit 2
  }
  Write-Line ("php.exe   : {0}" -f $php)

  # ---- version -------------------------------------------------------------
  $version = Invoke-Php $php @('-v')
  if ($version.ExitCode -ne 0 -or $version.Output.Count -eq 0) {
    Write-Line ("ERROR: '{0} -v' failed (exit={1})." -f $php, $version.ExitCode)
    if ($version.Error) { Write-Line ("  " + $version.Error) }
    exit 1
  }
  Write-Line '-- php -v --'
  foreach ($line in $version.Output) { Write-Line ("  " + $line) }
  $versionText = (($version.Output | Where-Object { $_ -match '^PHP\s' } | Select-Object -First 1) -join '')
  $versionMatch = [regex]::Match($versionText, '^PHP\s+(?<version>\d+\.\d+\.\d+)')
  $phpVersion = ''
  if ($versionMatch.Success) { $phpVersion = $versionMatch.Groups['version'].Value }
  if ($phpVersion) { Write-Line ("version   : {0}" -f $phpVersion) }

  # ---- configuration -------------------------------------------------------
  $ini = Invoke-Php $php @('--ini')
  Write-Line '-- php --ini --'
  if ($ini.Output.Count -eq 0) { Write-Line '  (no output)' }
  foreach ($line in $ini.Output) { Write-Line ("  " + $line) }

  $factsCode = 'echo PHP_VERSION, ''|'', PHP_INT_SIZE, ''|'', PHP_SAPI, ''|'', ' +
               '(ZEND_THREAD_SAFE ? ''zts'' : ''nts''), ''|'', extension_loaded(''json'') ? ''json=1'' : ''json=0'', PHP_EOL;'
  $facts = Invoke-Php $php @('-r', $factsCode)
  $factsLine = (($facts.Output | Where-Object { $_ -match '\|' } | Select-Object -First 1) -join '')
  Write-Line '-- runtime facts --'
  if ($factsLine) {
    $parts = $factsLine -split '\|'
    if ($parts.Count -ge 5) {
      $extra = ($parts[4..($parts.Count - 1)] -join '|')
      Write-Line ("  php_version={0} int_size={1} sapi={2} thread_safety={3} {4}" -f $parts[0], $parts[1], $parts[2], $parts[3], $extra)
      if ($parts[1] -ne '8') { Write-Line '  [WARN] PHP_INT_SIZE is not 8: this is not an x64 build.' }
      if ($parts[2] -ne 'cli') { Write-Line ("  [WARN] SAPI is '{0}', not 'cli'." -f $parts[2]) }
    } else {
      Write-Line ("  " + $factsLine)
    }
  } else {
    Write-Line '  (unavailable)'
  }
  if ($phpVersion -and $phpVersion -notmatch '^8\.4\.') {
    Write-Line ("  [WARN] expected PHP 8.4.x, found {0}." -f $phpVersion)
  }

  # ---- loaded modules ------------------------------------------------------
  $modules = Invoke-Php $php @('-m')
  Write-Line '-- php -m --'
  if ($modules.Output.Count -eq 0) { Write-Line '  (no output)' }
  foreach ($line in $modules.Output) { Write-Line ("  " + $line) }
  $listed = Get-ListedModules $modules.Output

  # ---- required extensions -------------------------------------------------
  $requested = @()
  foreach ($extension in $RequiredExtension) {
    if (-not $extension) { continue }
    # `pwsh -File script.ps1 -RequiredExtension a,b` delivers "a,b" as one
    # string, so accept both 1..n array elements and comma-separated values.
    foreach ($part in ($extension -split ',')) {
      $name = $part.Trim()
      if ($name) { $requested += $name }
    }
  }
  Write-Line '-- required extensions --'
  $loadMap = Get-ExtensionLoadMap $php $requested
  $missing = New-Object System.Collections.Generic.List[string]
  foreach ($extension in $requested) {
    $key = $extension.ToLowerInvariant()
    $listedState = $listed.Contains($key)
    $loadedState = $false
    if ($loadMap.ContainsKey($key)) { $loadedState = ($loadMap[$key] -eq '1') }
    $ok = $listedState -and $loadedState
    $state = 'MISSING'
    if ($ok) { $state = 'OK' }
    if (-not $ok) { $missing.Add($extension) }
    Write-Line ("  [{0,-7}] {1}  (php -m: {2}, extension_loaded: {3})" -f `
      $state, $extension, `
      $(if ($listedState) { 'yes' } else { 'no' }), `
      $(if ($loadedState) { 'yes' } else { 'no' }))
  }

  Write-Line ''
  if ($missing.Count -gt 0) {
    $exitCode = 3
    Write-Line ('RESULT: FAIL - missing extension(s): ' + ($missing -join ', '))
    Write-Line '  fix: in php.ini set extension_dir to the PHP ext\ folder and enable'
    Write-Line '       extension=<name> (which loads php_<name>.dll); dom/json/simplexml'
    Write-Line '       are built in on PHP 8.4, curl/mbstring/openssl are not.'
  } else {
    Write-Line ('RESULT: OK - PHP {0} CLI and all required extensions ({1}) are available' -f $phpVersion, ($requested -join ', '))
  }
  Write-Line ("exit code will be {0}" -f $exitCode)
} catch {
  Write-Line ("ERROR: environment check failed: {0}" -f $_.Exception.Message)
  Write-Line $_.ScriptStackTrace
  exit 1
}

exit $exitCode
