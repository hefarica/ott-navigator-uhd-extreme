#Requires -Version 5.1
<#
.SYNOPSIS
    Android native toolchain gate for this Windows host (NDK / CMake / Ninja / MSYS2 / Python).

.DESCRIPTION
    Prints the resolved path and the REAL version of every tool the native build
    (FFmpeg / mpv, t19) depends on, plus the SDK/NDK roots and free disk space.
    Exits non-zero if any REQUIRED tool is missing or cannot report a version.

    Every version shown comes from executing the tool itself - nothing is read
    from a catalog file or assumed from a folder name.

    REQUIRED  : NDK clang, llvm-readelf, llvm-nm, llvm-strip, ld.lld, cmake,
                ninja, MSYS2 bash, python
    OPTIONAL  : make, pkg-config, nasm, yasm, perl, git, MSYS2 mingw64 gcc
                (reported, does not fail the gate unless -Strict is passed)

.PARAMETER Json
    Also write a machine-readable report to this path (created if absent).

.PARAMETER Strict
    Treat OPTIONAL tools as required too.

.PARAMETER Quiet
    Suppress the human-readable table; useful with -Json.

.OUTPUTS
    Exit code 0 = every required tool present and versioned; 1 = something is missing.

.EXAMPLE
    powershell -NoProfile -ExecutionPolicy Bypass -File app/port/tools/native/check_env.ps1

.EXAMPLE
    powershell -NoProfile -ExecutionPolicy Bypass -File app/port/tools/native/check_env.ps1 -Json app/port/native/logs/check_env.json
#>
[CmdletBinding()]
param(
    [string] $Json,
    [switch] $Strict,
    [switch] $Quiet
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Continue'

# --------------------------------------------------------------------------- helpers
function Get-FreeGB {
    try {
        $d = Get-PSDrive -Name C -ErrorAction Stop
        return [math]::Round($d.Free / 1GB, 2)
    }
    catch { return $null }
}

function Invoke-ToolVersion {
    <# Runs the tool with its version argument and returns the first non-empty line. #>
    param([string] $Exe, [string[]] $VersionArgs)
    try {
        $global:LASTEXITCODE = 0
        $out = & $Exe @VersionArgs 2>&1
        $code = $global:LASTEXITCODE
        if ($code -ne 0 -and -not $out) { return $null }
        $line = ($out | Where-Object { "$_".Trim() } | Select-Object -First 1)
        if (-not $line) { return $null }
        return ("$line").Trim()
    }
    catch { return $null }
}

function Find-FirstExisting {
    param([string[]] $Candidates)
    foreach ($c in $Candidates) {
        if ($c -and (Test-Path -LiteralPath $c -PathType Leaf)) { return (Resolve-Path -LiteralPath $c).Path }
    }
    return $null
}

function Find-OnPath {
    param([string] $Name)
    $c = Get-Command $Name -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($c) { return $c.Source }
    return $null
}

function Add-Tool {
    param(
        [string] $Name,
        [bool]   $Required,
        [string] $Path,
        [string] $Version,
        [string] $Note
    )
    $ok = [bool]$Path -and [bool]$Version
    if ($Path -and -not $Version) { $ok = $false }
    $script:rows += [pscustomobject]@{
        Tool     = $Name
        Required = $Required
        Status   = $(if ($ok) { 'OK' } elseif ($Path) { 'NO-VERSION' } else { 'MISSING' })
        Version  = $(if ($Version) { $Version } else { '-' })
        Path     = $(if ($Path) { $Path } else { '-' })
        Note     = $(if ($Note) { $Note } else { '' })
        Ok       = $ok
    }
}

# --------------------------------------------------------------------------- roots
$SdkRoot = $null
foreach ($cand in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, (Join-Path $env:LOCALAPPDATA 'Android\Sdk'))) {
    if ($cand -and (Test-Path -LiteralPath $cand -PathType Container)) { $SdkRoot = (Resolve-Path -LiteralPath $cand).Path; break }
}

$NdkRoot = $null
$NdkVersion = $null
if ($SdkRoot) {
    $ndkParent = Join-Path $SdkRoot 'ndk'
    if (Test-Path -LiteralPath $ndkParent) {
        $versions = @(Get-ChildItem -LiteralPath $ndkParent -Directory | Select-Object -ExpandProperty Name)
        if ($versions.Count -gt 0) {
            # Prefer the pinned r27 line, then the newest numeric version.
            # @() around every pipeline result: indexing a scalar string with [0]
            # would return its first CHARACTER ('2' from '27.3.13750724').
            $sortKey = { try { [version]($_ -replace '[^0-9.].*$', '') } catch { [version]'0.0' } }
            $r27 = @($versions | Where-Object { $_ -like '27.*' } | Sort-Object -Property $sortKey -Descending)
            $pick = if ($r27.Count -gt 0) { $r27[0] }
                    else { @($versions | Sort-Object -Property $sortKey -Descending)[0] }
            $NdkVersion = $pick
            $NdkRoot = Join-Path $ndkParent $pick
        }
    }
}

$NdkBin = $null
if ($NdkRoot) { $NdkBin = Join-Path $NdkRoot 'toolchains\llvm\prebuilt\windows-x86_64\bin' }

$Msys2Root = $null
foreach ($cand in @($env:MSYS2_ROOT, 'C:\msys64', 'C:\msys32')) {
    if ($cand -and (Test-Path -LiteralPath (Join-Path $cand 'usr\bin\bash.exe') -PathType Leaf)) {
        $Msys2Root = (Resolve-Path -LiteralPath $cand).Path
        break
    }
}

# --------------------------------------------------------------------------- rows
$rows = @()

# --- NDK clang & friends (REQUIRED) -----------------------------------------
$clangPath = Find-FirstExisting @(
    (Join-Path $NdkBin 'clang.exe'),
    (Join-Path $NdkBin 'clang')
)
$clangVer = if ($clangPath) { Invoke-ToolVersion $clangPath @('--version') } else { $null }
Add-Tool 'clang (NDK)' $true $clangPath $clangVer $(if ($NdkVersion) { "NDK $NdkVersion" } else { 'no NDK folder found' })

foreach ($llvmTool in @('llvm-readelf', 'llvm-nm', 'llvm-strip')) {
    $p = Find-FirstExisting @(
        (Join-Path $NdkBin "$llvmTool.exe"),
        (Join-Path $NdkBin $llvmTool)
    )
    $v = if ($p) { Invoke-ToolVersion $p @('--version') } else { $null }
    Add-Tool $llvmTool $true $p $v ''
}

$lldPath = Find-FirstExisting @(
    (Join-Path $NdkBin 'ld.lld.exe'),
    (Join-Path $NdkBin 'ld.lld')
)
$lldVer = if ($lldPath) { Invoke-ToolVersion $lldPath @('--version') } else { $null }
Add-Tool 'ld.lld (NDK)' $true $lldPath $lldVer ''

# --- CMake (REQUIRED) -------------------------------------------------------
$sdkCmake = $null
if ($SdkRoot) {
    $cmakeParent = Join-Path $SdkRoot 'cmake'
    if (Test-Path -LiteralPath $cmakeParent) {
        $cv = @(Get-ChildItem -LiteralPath $cmakeParent -Directory | Select-Object -ExpandProperty Name)
        $pref = @($cv | Where-Object { $_ -like '3.31.*' })
        $chosen = if ($pref.Count -gt 0) { @($pref | Sort-Object -Descending)[0] }
                  elseif ($cv.Count -gt 0) { @($cv | Sort-Object -Descending)[0] }
                  else { $null }
        if ($chosen) { $sdkCmake = Join-Path $cmakeParent "$chosen\bin\cmake.exe" }
    }
}
$cmakePath = Find-FirstExisting @($sdkCmake, (Find-OnPath 'cmake.exe'), (Find-OnPath 'cmake'))
$cmakeVer = if ($cmakePath) { Invoke-ToolVersion $cmakePath @('--version') } else { $null }
Add-Tool 'cmake' $true $cmakePath $cmakeVer $(if ($sdkCmake -and $cmakePath -eq $sdkCmake) { 'SDK cmake package' } else { '' })

# --- Ninja (REQUIRED) -------------------------------------------------------
# PATH first (winget Ninja 1.13.x), then the ninja bundled with the SDK cmake package.
$ninjaPath = Find-OnPath 'ninja.exe'
$ninjaNote = 'from PATH'
if (-not $ninjaPath -and $sdkCmake) {
    $bundled = Join-Path (Split-Path -Parent $sdkCmake) 'ninja.exe'
    if (Test-Path -LiteralPath $bundled -PathType Leaf) { $ninjaPath = $bundled; $ninjaNote = 'bundled with SDK cmake' }
}
$ninjaVer = if ($ninjaPath) { Invoke-ToolVersion $ninjaPath @('--version') } else { $null }
Add-Tool 'ninja' $true $ninjaPath $ninjaVer $ninjaNote

# --- MSYS2 bash (REQUIRED) --------------------------------------------------
# Deliberately NOT C:\Windows\System32\bash.exe, which is the WSL launcher and
# cannot see Android NDK paths, cannot run the FFmpeg configure script shell and
# is a different (Linux) filesystem view.
$bashPath = $null
if ($Msys2Root) { $bashPath = Join-Path $Msys2Root 'usr\bin\bash.exe' }
$bashVer = if ($bashPath) { Invoke-ToolVersion $bashPath @('--version') } else { $null }
Add-Tool 'bash (MSYS2)' $true $bashPath $bashVer $(if ($Msys2Root) { "MSYS2 at $Msys2Root" } else { 'MSYS2 not found (C:\msys64)' })

# --- MSYS2 -> NDK bridge (REQUIRED) ----------------------------------------
# Having bash and clang is not enough: MSYS2 must be able to hand POSIX paths to
# a native Windows clang.exe. app/port/native/build-helloworld.sh exercises that
# exact path (source + -o + llvm-readelf) so this row is the real gate for the
# shell FFmpeg's configure will run in.
$bridgeRepoRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)   # app/port
$bridgeScript = Join-Path $bridgeRepoRoot 'native\build-helloworld.sh'
$bridgeOk = $false
$bridgeVer = $null
$bridgeNote = ''
if ($bashPath -and $clangPath -and (Test-Path -LiteralPath $bridgeScript -PathType Leaf)) {
    try {
        $prevEap = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        $bridgeOut = & $bashPath -lc "bash '$(($bridgeScript -replace '\\', '/'))' arm64-v8a 21" 2>&1
        $ErrorActionPreference = $prevEap
        $bridgeText = ($bridgeOut | ForEach-Object { "$_" }) -join "`n"
        $machineLine = ($bridgeOut | Where-Object { "$_" -match '^machine:\s*(.+)$' } | Select-Object -First 1)
        if ("$machineLine" -match '^machine:\s*(.+)$') { $bridgeVer = "aarch64 -> $($Matches[1])" }
        $bridgeOk = ($bridgeText -match 'OK: msys2->ndk bridge built and verified')
        if (-not $bridgeOk) { $bridgeNote = 'build-helloworld.sh did not confirm the bridge' }
    }
    catch {
        $bridgeNote = "threw: $($_.Exception.Message)"
        $bridgeOk = $false
    }
}
else {
    $bridgeNote = 'skipped: bash, NDK clang or build-helloworld.sh unavailable'
}
$script:rows += [pscustomobject]@{
    Tool     = 'msys2->ndk bridge'
    Required = $true
    Status   = $(if ($bridgeOk) { 'OK' } else { 'FAIL' })
    Version  = $(if ($bridgeVer) { $bridgeVer } else { '-' })
    Path     = $(if (Test-Path -LiteralPath $bridgeScript) { $bridgeScript } else { '-' })
    Note     = $bridgeNote
    Ok       = $bridgeOk
}

# --- Python (REQUIRED) ------------------------------------------------------
$pyPath = Find-OnPath 'python.exe'
if (-not $pyPath) { $pyPath = Find-OnPath 'python' }
$pyVer = if ($pyPath) { Invoke-ToolVersion $pyPath @('--version') } else { $null }
$pyNote = ''
if ($pyPath -and ($pyPath -like '*WindowsApps*')) { $pyNote = 'WARNING: Microsoft Store shim'; $pyVer = $null }
if (-not $pyVer -and $pyPath) { $pyVer = Invoke-ToolVersion $pyPath @('-V') }
Add-Tool 'python' $true $pyPath $pyVer $pyNote

# --- OPTIONAL tools used by FFmpeg/mpv (t19) -------------------------------
# nasm/yasm are installed by `pacman -S nasm yasm` into <MSYS2>\usr\bin, which is
# NOT on the Windows PATH, so they must be looked up there as well as on PATH.
foreach ($opt in @(
        @{ Name = 'make';       Args = @('--version'); Paths = @((Join-Path $Msys2Root 'usr\bin\make.exe'), (Find-OnPath 'make.exe')) },
        @{ Name = 'pkg-config'; Args = @('--version'); Paths = @((Join-Path $Msys2Root 'usr\bin\pkg-config.exe'), (Find-OnPath 'pkg-config.exe')) },
        @{ Name = 'nasm';       Args = @('-v');        Paths = @((Join-Path $Msys2Root 'usr\bin\nasm.exe'), (Find-OnPath 'nasm.exe'), (Find-OnPath 'nasm')) },
        @{ Name = 'yasm';       Args = @('--version'); Paths = @((Join-Path $Msys2Root 'usr\bin\yasm.exe'), (Find-OnPath 'yasm.exe'), (Find-OnPath 'yasm')) },
        @{ Name = 'perl';       Args = @('--version'); Paths = @((Join-Path $Msys2Root 'usr\bin\perl.exe'), (Find-OnPath 'perl.exe')) },
        @{ Name = 'git';        Args = @('--version'); Paths = @((Find-OnPath 'git.exe'), (Find-OnPath 'git')) }
    )) {
    $p = Find-FirstExisting $opt.Paths
    $v = if ($p) { Invoke-ToolVersion $p $opt.Args } else { $null }
    Add-Tool $opt.Name ([bool]$Strict) $p $v $(if ($Strict) { 'required by -Strict' } else { 'optional' })
}

# --------------------------------------------------------------------------- report
$missing = @($rows | Where-Object { -not $_.Ok -and $_.Required })
$freeGB = Get-FreeGB
$utf8 = New-Object System.Text.UTF8Encoding($false)

if (-not $Quiet) {
    Write-Host ''
    Write-Host '=============================================================================='
    Write-Host ' ANDROID NATIVE TOOLCHAIN - check_env.ps1'
    Write-Host '=============================================================================='
    Write-Host (" Host        : {0}" -f $env:COMPUTERNAME)
    Write-Host (" Date        : {0}" -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss zzz'))
    Write-Host (" SDK root    : {0}" -f $(if ($SdkRoot) { $SdkRoot } else { '<not found>' }))
    Write-Host (" NDK version : {0}" -f $(if ($NdkVersion) { $NdkVersion } else { '<none installed>' }))
    Write-Host (" NDK root    : {0}" -f $(if ($NdkRoot) { $NdkRoot } else { '-' }))
    Write-Host (" MSYS2 root  : {0}" -f $(if ($Msys2Root) { $Msys2Root } else { '<not found>' }))
    Write-Host (" Disk C: free: {0} GB" -f $(if ($null -ne $freeGB) { $freeGB } else { '?' }))
    Write-Host ''
    $rows | Format-Table @{n = 'Tool'; e = { $_.Tool } },
                         @{n = 'Req'; e = { if ($_.Required) { 'yes' } else { 'opt' } } },
                         @{n = 'Status'; e = { $_.Status } },
                         @{n = 'Version'; e = { $_.Version } },
                         @{n = 'Path'; e = { $_.Path } },
                         @{n = 'Note'; e = { $_.Note } } -AutoSize |
        Out-String -Width 400 | Write-Host
    Write-Host '------------------------------------------------------------------------------'
    if ($missing.Count -eq 0) {
        Write-Host (" RESULT: OK - all {0} required tool(s) present and versioned." -f @($rows | Where-Object Required).Count)
    }
    else {
        Write-Host (" RESULT: FAIL - {0} required tool(s) missing:" -f $missing.Count)
        $missing | ForEach-Object { Write-Host ("   - {0} ({1})" -f $_.Tool, $_.Status) }
    }
    Write-Host '=============================================================================='
    Write-Host ''
}

if ($Json) {
    $dir = Split-Path -Parent $Json
    if ($dir -and -not (Test-Path -LiteralPath $dir)) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }
    $report = [ordered]@{
        generatedAt = (Get-Date).ToString('o')
        host        = $env:COMPUTERNAME
        sdkRoot     = $SdkRoot
        ndkVersion  = $NdkVersion
        ndkRoot     = $NdkRoot
        msys2Root   = $Msys2Root
        diskFreeGB  = $freeGB
        ok          = ($missing.Count -eq 0)
        tools       = $rows
        missing     = ($missing | ForEach-Object { $_.Tool })
    }
    [System.IO.File]::WriteAllText($Json, ($report | ConvertTo-Json -Depth 6), $utf8)
    if (-not $Quiet) { Write-Host (" JSON report : {0}" -f $Json) }
}

if ($missing.Count -gt 0) { exit 1 }
exit 0
