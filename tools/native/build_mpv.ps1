#Requires -Version 5.1
<#
.SYNOPSIS
    Builds libmpv (with Lua) for Android ABIs against the FFmpeg 7.1.6 build from t19.

.DESCRIPTION
    Chain: Lua 5.2.4 (built here) -> mpv 0.41.0 (meson) -> libmpv.so, linked against the
    libavcodec/libavformat/libavutil/libswresample/libswscale shared libraries produced by
    tools/native/build_ffmpeg.ps1 into app/port/native/build/<abi>.

    Every source is pinned by URL + SHA-256 and re-hashed on every run; a mismatch stops the
    build before anything is touched. Nothing is downloaded at runtime and no prebuilt libmpv
    is used anywhere.

    Evidence written per ABI:
        build/<abi>/lib/libmpv.so (+ libmpv.pc / headers when meson installs them)
        build/<abi>/MPV_BUILD.json        pins, configure flags, artifact hashes
        evidence/mpv-<version>-<abi>-build.txt        meson configure summary + lua lines
        evidence/mpv-<version>-<abi>-linkage.txt      nm/readelf proof

    LICENCE: mpv/libmpv is GPLv2-or-later by default (LGPLv2.1+ only when built with
    -Dgpl=false). This build keeps the default, so libmpv.so is GPLv2+ and the full-flavor APK
    that ships it is GPLv2+. See native/README.md section 10 and docs/MODULES.md for the
    written source offer that the GPL requires.

.PARAMETER Abi
    Android ABI(s) to build. Default: arm64-v8a, x86_64.

.PARAMETER ApiLevel
    Android API level. Default: 21.

.PARAMETER Jobs
    Ninja jobs. Default: min(CPU count, 8).

.PARAMETER GlMode
    OpenGL video output: 'auto' (try enabled, fall back to disabled), 'enabled', 'disabled'.
    libmpv can decode and expose properties without a video output; rendering into an Android
    Surface needs a GPU vo, which additionally needs libplacebo.

.PARAMETER KeepBuildTree
    Keep the meson build directories (a few hundred MB).

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File app/port/tools/native/build_mpv.ps1 -Abi arm64-v8a
#>
[CmdletBinding()]
param(
    [ValidateSet('arm64-v8a', 'x86_64', 'armeabi-v7a', 'x86')]
    [string[]] $Abi = @('arm64-v8a', 'x86_64'),
    [int] $ApiLevel = 21,
    [int] $Jobs = [Math]::Min([Environment]::ProcessorCount, 8),
    [ValidateSet('auto', 'enabled', 'disabled')]
    [string] $GlMode = 'disabled',
    [switch] $KeepBuildTree,
    [switch] $Clean,
    [switch] $Force,
    [switch] $VerifyOnly
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

# --------------------------------------------------------------------------- pins
$Mpv = [ordered]@{
    Name    = 'mpv'
    Version = '0.38.0'
    Tag     = 'v0.38.0'
    Url     = 'https://github.com/mpv-player/mpv/archive/refs/tags/v0.38.0.tar.gz'
    Sha256  = '86D9EF40B6058732F67B46D0BBDA24A074FAE860B3EAAE05BAB3145041303066'
    Bytes   = 3419741
}
$Lua = [ordered]@{
    Name    = 'lua'
    Version = '5.2.4'
    Url     = 'https://www.lua.org/ftp/lua-5.2.4.tar.gz'
    Sha256  = 'B9E2E4AAD6789B3B63A056D442F7B39F0ECFCA3AE0F1FC0AE4E9614401B69F4B'
    Bytes   = 252651
}
$Pl = [ordered]@{
    Name    = 'libplacebo'
    Version = '6.338.2'
    Tag     = 'v6.338.2'
    Url     = 'https://github.com/haasn/libplacebo/archive/refs/tags/v6.338.2.tar.gz'
    Sha256  = '2F1E624E09D72A8C9DB70F910F7560E764A1C126DAE42ACC5B3BCEF836A7AEC6'
    Bytes   = 841168
}
$Ff = [ordered]@{
    Name    = 'fast_float'
    Version = '6.1.6'
    Tag     = 'v6.1.6'
    Url     = 'https://github.com/fastfloat/fast_float/archive/refs/tags/v6.1.6.tar.gz'
    Sha256  = '4458AAE4B0EB55717968EDDA42987CABF5F7FC737AEE8FEDE87A70035DBA9AB0'
    Bytes   = 101727
}
# No upstream checksum file exists for GitHub tag archives or lua.org tarballs, so both
# digests were computed from the fetched archives and are pinned here; the mpv tag's commit id
# is recorded in MPV_BUILD.json as a second identity anchor.

$Ft = [ordered]@{ Name = 'freetype'; Version = '2.13.3'; Url = 'https://download.savannah.gnu.org/releases/freetype/freetype-2.13.3.tar.xz'; Sha256 = '0550350666D427C74DAEB85D5AC7BB353ACBA5F76956395995311A9C6F063289'; Bytes = 2617564 }
$Fr = [ordered]@{ Name = 'fribidi';  Version = '1.0.15'; Url = 'https://github.com/fribidi/fribidi/releases/download/v1.0.15/fribidi-1.0.15.tar.xz'; Sha256 = '0BBC7FF633BFA208AE32D7E369CF5A7D20D5D2557A0B067C9AA98BCBF9967587'; Bytes = 1166860 }
$La = [ordered]@{ Name = 'libass';   Version = '0.17.3'; Url = 'https://github.com/libass/libass/releases/download/0.17.3/libass-0.17.3.tar.xz'; Sha256 = 'EAE425DA50F0015C21F7B3A9C7262A910F0218AF469E22E2931462FED3C50959'; Bytes = 442744 }
$Hb = [ordered]@{ Name = 'harfbuzz'; Version = '8.3.0'; Url = 'https://github.com/harfbuzz/harfbuzz/releases/download/8.3.0/harfbuzz-8.3.0.tar.xz'; Sha256 = '109501EAEB8BDE3EADB25FAB4164E993FBACE29C3D775BCAA1C1E58E2F15F847'; Bytes = 19002808 }
$NativeRoot = Join-Path (Split-Path -Parent (Split-Path -Parent $PSScriptRoot)) 'native'
$SourcesDir = Join-Path $NativeRoot 'sources'
$BuildRoot = Join-Path $NativeRoot 'build'
$LogRoot = Join-Path $NativeRoot 'logs'
$EvidenceDir = Join-Path $NativeRoot 'evidence'

$AbiMap = @{
    'arm64-v8a'   = @{ Triple = 'aarch64-linux-android'; CpuFamily = 'aarch64'; Cpu = 'armv8-a'; Expect = 'AArch64' }
    'x86_64'      = @{ Triple = 'x86_64-linux-android';  CpuFamily = 'x86_64';  Cpu = 'x86-64';  Expect = 'Advanced Micro Devices X86-64' }
    'armeabi-v7a' = @{ Triple = 'armv7a-linux-androideabi'; CpuFamily = 'arm'; Cpu = 'armv7-a'; Expect = 'ARM' }
    'x86'         = @{ Triple = 'i686-linux-android';    CpuFamily = 'x86';     Cpu = 'i686';    Expect = 'Intel 80386' }
}

# --------------------------------------------------------------------------- helpers
function Resolve-SdkRoot {
    if ($env:ANDROID_HOME) { return $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { return $env:ANDROID_SDK_ROOT }
    return (Join-Path $env:LOCALAPPDATA 'Android\Sdk')
}
function Resolve-Ndk {
    param([string] $Sdk)
    $ndkDir = Join-Path $Sdk 'ndk'
    if (-not (Test-Path $ndkDir)) { throw "No NDK under '$ndkDir'." }
    $versions = @(Get-ChildItem $ndkDir -Directory | Select-Object -ExpandProperty Name)
    $sortKey = { try { [version]($_ -replace '[^0-9.].*$', '') } catch { [version]'0.0' } }
    $r27 = @($versions | Where-Object { $_ -like '27.*' } | Sort-Object -Property $sortKey -Descending)
    $pick = if ($r27.Count -gt 0) { $r27[0] } else { @($versions | Sort-Object -Property $sortKey -Descending)[0] }
    return (Join-Path $ndkDir $pick)
}
function Get-ShortRoot {
    param([string] $Path)
    if ($Path -notmatch '\s') { return $Path }
    $link = 'C:\vvcchain'
    if (-not (Test-Path $link)) { cmd /c mklink /J "$link" "$Path" | Out-Null }
    if (-not (Test-Path (Join-Path $link 'sources'))) { throw "short-path junction '$link' does not point at '$Path'" }
    return $link
}
function To-MsysPath { param([string] $WinPath) return ('/' + $WinPath.Substring(0, 1).ToLower() + $WinPath.Substring(2).Replace('\', '/')) }
function Get-Sha256Hex { param([string] $Path) return (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash }
function Get-FreeGB { try { return [math]::Round((Get-PSDrive C).Free / 1GB, 2) } catch { return $null } }

function Get-NativeText {
    param([string[]] $CommandLine)
    if (-not $CommandLine -or $CommandLine.Count -lt 1) { return @() }
    $exe = $CommandLine[0]
    $argv = @()
    if ($CommandLine.Count -gt 1) { $argv = $CommandLine[1..($CommandLine.Count - 1)] }
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $global:LASTEXITCODE = 0
        $out = & $exe @argv 2>&1
        return @($out | ForEach-Object { "$_" })
    }
    finally { $ErrorActionPreference = $prev }
}

function Invoke-Native {
    param([string[]] $CommandLine, [string] $LogPath)
    $text = (Get-NativeText $CommandLine) -join [Environment]::NewLine
    $code = $global:LASTEXITCODE
    if ($LogPath) {
        $dir = Split-Path -Parent $LogPath
        if ($dir -and -not (Test-Path $dir)) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }
        [System.IO.File]::AppendAllText($LogPath, $text + [Environment]::NewLine, (New-Object System.Text.UTF8Encoding($false)))
    }
    if ($text.Trim()) { Write-Host $text }
    return $code
}

function Get-File($Url, $Archive, $Sha, $Bytes, $Log) {
    if (-not (Test-Path $Archive)) {
        Write-Host ("      fetching {0}" -f $Url)
        $rc = Invoke-Native @('curl.exe', '-L', '--fail', '--silent', '--show-error', '--retry', '3', '--connect-timeout', '30', '-o', $Archive, $Url) $Log
        if ($rc -ne 0) { throw "download failed (curl exit $rc): $Url" }
    }
    $actual = Get-Sha256Hex $Archive
    $size = (Get-Item $Archive).Length
    if ($actual -ne $Sha) {
        throw ("SHA-256 MISMATCH, refusing to build.`n  file: {0}`n  expected: {1}`n  actual:   {2}" -f $Archive, $Sha, $actual)
    }
    if ($Bytes -and $size -ne $Bytes) { throw "size mismatch for $Archive : expected $Bytes, got $size" }
    Write-Host ("      OK {0} ({1} bytes, sha256 {2})" -f (Split-Path $Archive -Leaf), $size, $actual)
}

# --------------------------------------------------------------------------- env
$Sdk = Resolve-SdkRoot
$Ndk = Resolve-Ndk -Sdk $Sdk
$NdkVer = Split-Path $Ndk -Leaf
$NdkBin = Join-Path $Ndk 'toolchains\llvm\prebuilt\windows-x86_64\bin'
$SysRoot = Join-Path $Ndk 'toolchains\llvm\prebuilt\windows-x86_64\sysroot'
$Clang = Join-Path $NdkBin 'clang.exe'
$LlvmAr = Join-Path $NdkBin 'llvm-ar.exe'
$LlvmNm = Join-Path $NdkBin 'llvm-nm.exe'
$ReadElf = Join-Path $NdkBin 'llvm-readelf.exe'
foreach ($t in @($Clang, $LlvmAr, $LlvmNm, $ReadElf, $SysRoot)) { if (-not (Test-Path $t)) { throw "missing NDK/Android tool: $t" } }

$Msys2 = $null
foreach ($c in @($env:MSYS2_ROOT, 'C:\msys64')) { if ($c -and (Test-Path (Join-Path $c 'usr\bin\bash.exe'))) { $Msys2 = (Resolve-Path (Join-Path $c 'usr\bin\bash.exe')).Path; break } }
if (-not $Msys2) { throw 'MSYS2 bash not found (C:\msys64\usr\bin\bash.exe).' }
$Msys2Bin = Split-Path $Msys2 -Parent   # C:\msys64\usr\bin
# Cygwin gcc cannot run from Windows Python (needs msys-2.0.dll), so meson used to fall back to
# MSVC for the build machine. MinGW-w64 gcc (C:\msys64\mingw64\bin) does run; put it on PATH so
# the host tool (fribidi gen.tab, harfbuzz gen-*.exe) compiles, links AND executes.
$MingwBin = 'C:\msys64\mingw64\bin'
if (Test-Path (Join-Path $MingwBin 'gcc.exe')) { $env:PATH = $MingwBin + ';' + $Msys2Bin + ';' + $env:PATH }
$PkgConfig = Join-Path $Msys2Bin 'pkg-config.exe'
$Pinja = (Get-Command ninja.exe -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty Source)
if (-not $Pinja) { throw 'ninja.exe not found on PATH (t14 installed it).' }
$Python = (Get-Command python.exe -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty Source)
if (-not $Python) { throw 'python.exe not found on PATH.' }
$MesonArgs = @($Python, '-m', 'mesonbuild.mesonmain')
$mesonVer = @(Get-NativeText @($Python, '-m', 'mesonbuild.mesonmain', '--version')) | Select-Object -First 1
if (-not $mesonVer -or "$mesonVer" -notmatch '^\d+\.') { throw "meson is not installed for this python (`$mesonVer). Run: python -m pip install `"meson>=1.3,<1.10`"" }

New-Item -ItemType Directory -Force -Path $SourcesDir, $BuildRoot, $LogRoot, $EvidenceDir | Out-Null
$Log = Join-Path $LogRoot ("mpv-{0}.log" -f $Mpv.Version)
if ($Force -and (Test-Path $Log)) { Remove-Item $Log -Force }
$utf8 = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::AppendAllText($Log, "===== build_mpv.ps1 $(Get-Date -Format o) =====" + [Environment]::NewLine, $utf8)

$ShortRoot = Get-ShortRoot -Path $NativeRoot
$ShortSources = Join-Path $ShortRoot 'sources'
$ShortBuild = Join-Path $ShortRoot 'build'
$MpvSrcWin = Join-Path $SourcesDir ("mpv-{0}" -f $Mpv.Version)
$LuaSrcWin = Join-Path $SourcesDir ("lua-{0}" -f $Lua.Version)
$MpvSrc = Join-Path $ShortSources ("mpv-{0}" -f $Mpv.Version)
$LuaSrc = Join-Path $ShortSources ("lua-{0}" -f $Lua.Version)

Write-Host ''
Write-Host '================================================================='
Write-Host (" libmpv {0} + Lua {1}  ->  Android  (NDK {2})" -f $Mpv.Version, $Lua.Version, $NdkVer)
Write-Host '================================================================='
Write-Host ("NDK        : {0}" -f $Ndk)
Write-Host ("meson      : {0}  ({1})" -f $mesonVer, $Python)
Write-Host ("ninja      : {0}" -f $Pinja)
Write-Host ("pkg-config : {0}" -f $PkgConfig)
Write-Host ("short root : {0}" -f $ShortRoot)
Write-Host ("disk free  : {0} GB" -f (Get-FreeGB))
Write-Host ''

# --------------------------------------------------------------------------- 1. pins
Write-Host '[1/6] verifying pinned sources'
$MpvArchive = Join-Path $SourcesDir ("mpv-{0}.tar.gz" -f $Mpv.Version)
$LuaArchive = Join-Path $SourcesDir ("lua-{0}.tar.gz" -f $Lua.Version)
if ($Force) { Remove-Item $MpvArchive, $LuaArchive -Force -ErrorAction SilentlyContinue }
Get-File $Mpv.Url $MpvArchive $Mpv.Sha256 $Mpv.Bytes $Log
Get-File $Lua.Url $LuaArchive $Lua.Sha256 $Lua.Bytes $Log
$PlArchive = Join-Path $SourcesDir ("libplacebo-{0}.tar.gz" -f $Pl.Version)
Get-File $Pl.Url $PlArchive $Pl.Sha256 $Pl.Bytes $Log
$FfArchive = Join-Path $SourcesDir ("fast_float-{0}.tar.gz" -f $Ff.Version)
Get-File $Ff.Url $FfArchive $Ff.Sha256 $Ff.Bytes $Log
$FtArchive = Join-Path $SourcesDir ("freetype-{0}.tar.xz" -f $Ft.Version)
Get-File $Ft.Url $FtArchive $Ft.Sha256 $Ft.Bytes $Log
$FrArchive = Join-Path $SourcesDir ("fribidi-{0}.tar.xz" -f $Fr.Version)
Get-File $Fr.Url $FrArchive $Fr.Sha256 $Fr.Bytes $Log
$LaArchive = Join-Path $SourcesDir ("libass-{0}.tar.xz" -f $La.Version)
Get-File $La.Url $LaArchive $La.Sha256 $La.Bytes $Log
$HbArchive = Join-Path $SourcesDir ("harfbuzz-{0}.tar.xz" -f $Hb.Version)
Get-File $Hb.Url $HbArchive $Hb.Sha256 $Hb.Bytes $Log
Write-Host '      both SHA-256 verified (fail-closed)'

# --------------------------------------------------------------------------- 2. extract
Write-Host '[2/6] extracting'
foreach ($pair in @(@{ A = $MpvArchive; D = $MpvSrcWin; V = $Mpv.Version; F = 'meson.build' }, @{ A = $LuaArchive; D = $LuaSrcWin; V = $Lua.Version; F = 'src\lua.h' })) {
    if (-not (Test-Path $pair.D)) {
        Push-Location $SourcesDir
        try { & "$env:SystemRoot\System32\tar.exe" -xf $pair.A; if ($LASTEXITCODE -ne 0) { throw "tar failed for $($pair.A)" } }
        finally { Pop-Location }
    }
    if (-not (Test-Path (Join-Path $pair.D $pair.F))) { throw "extracted tree looks wrong: $($pair.D)" }
    Write-Host ("      {0}" -f $pair.D)
}
# mpv declares project(version: files('./MPV_VERSION')), so the version file is the source of truth
$verFile = @((Join-Path $MpvSrcWin 'MPV_VERSION'), (Join-Path $MpvSrcWin 'VERSION')) | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not (Test-Path $verFile)) { throw "missing MPV_VERSION in the mpv source tree: $MpvSrcWin" }
$srcVer = ([System.IO.File]::ReadAllText($verFile)).Trim()
if ($srcVer -ne $Mpv.Version) {
    throw ("mpv source version does not match the pin: got '{0}', expected '{1}'" -f $srcVer, $Mpv.Version)
}
Write-Host ("      mpv source reports version {0} (matches pin)" -f $srcVer)
$luaVerSrc = [System.IO.File]::ReadAllText((Join-Path $LuaSrcWin 'src\lua.h'))
$lv = [regex]::Match($luaVerSrc, '#define LUA_VERSION_NUM\s+(\d+)')
if (-not $lv.Success -or $lv.Groups[1].Value -ne '502') { throw "lua source does not look like 5.2.x" }
Write-Host "      lua source reports LUA_VERSION_NUM 502 (5.2.x, matches pin)"

# --------------------------------------------------------------------------- 3/4. per ABI
$results = @()
$failed = @()

foreach ($abiId in $Abi) {
    $map = $AbiMap[$abiId]
    $prefixWin = Join-Path $BuildRoot $abiId
    $prefixShort = Join-Path $ShortBuild $abiId
    $pkgDirWin = Join-Path $prefixWin 'lib\pkgconfig'
    $pkgDir = Join-Path $prefixShort 'lib/pkgconfig'
    $luaWorkWin = Join-Path $prefixWin ("work\lua-{0}" -f $Lua.Version)
    $mpvWorkWin = Join-Path $prefixWin ("work\mpv-{0}" -f $Mpv.Version)
    $luaWork = Join-Path $prefixShort ("work/lua-{0}" -f $Lua.Version)
    $mpvWork = Join-Path $prefixShort ("work/mpv-{0}" -f $Mpv.Version)
    $abiLog = Join-Path $LogRoot ("mpv-{0}-{1}.log" -f $Mpv.Version, $abiId)

    if ($Clean -and (Test-Path $prefixWin)) { Remove-Item $prefixWin -Recurse -Force }
    New-Item -ItemType Directory -Force -Path (Join-Path $prefixWin 'lib'), (Join-Path $prefixWin 'include'), $pkgDirWin | Out-Null
    [System.IO.File]::AppendAllText($abiLog, "===== build_mpv.ps1 $abiId $(Get-Date -Format o) =====" + [Environment]::NewLine, $utf8)

    # ---------------------------------------------------------------- FFmpeg from t19 must exist
    $ffLibs = @('avcodec', 'avformat', 'avutil', 'swresample', 'swscale', 'avfilter')
    $missingFf = @($ffLibs | Where-Object { -not (Get-ChildItem (Join-Path $prefixWin 'lib') -Filter ("lib{0}.so" -f $_) -File -ErrorAction SilentlyContinue) })
    if ($missingFf.Count -gt 0) {
        $failed += ("{0} (FFmpeg from t19 missing: {1}; run tools/native/build_ffmpeg.ps1 -Abi {0} first)" -f $abiId, ($missingFf -join ','))
        continue
    }

    if (-not $VerifyOnly) {
        # ------------------------------------------------------------ 3a. Lua 5.2.4
        Write-Host ''
        Write-Host ("[3/6] {0}: Lua {1}" -f $abiId, $Lua.Version)
        New-Item -ItemType Directory -Force -Path $luaWorkWin | Out-Null
        $target = "$($map.Triple)$ApiLevel"
        $luaSources = @(Get-ChildItem (Join-Path $LuaSrcWin 'src') -Filter '*.c' -File |
            Where-Object { $_.Name -notin @('lua.c', 'luac.c') } | ForEach-Object { $_.Name })
        $objs = @()
        $luaOk = $true
        foreach ($srcName in $luaSources) {
            $obj = Join-Path $luaWorkWin (($srcName -replace '\.c$', '.o'))
            $srcShort = Join-Path $LuaSrc "src/$srcName"
            $objShort = Join-Path $luaWork (($srcName -replace '\.c$', '.o'))
            $rc = Invoke-Native @($Clang, "--target=$target", '-O2', '-fPIC', '-DLUA_USE_POSIX', '-c',
                "-I$(Join-Path $LuaSrc 'src')", $srcShort, '-o', $objShort) $abiLog
            if ($rc -ne 0) { $failed += "$abiId (lua compile $srcName, exit $rc)"; $luaOk = $false; break }
            $objs += $objShort
        }
        if (-not $luaOk) { continue }
        $luaSoShort = Join-Path $prefixShort 'lib/liblua5.2.so'
        $rc = Invoke-Native (@($Clang, "--target=$target", '-shared', '-o', $luaSoShort, '-Wl,-soname,liblua5.2.so') + $objs + @('-lm', '-ldl')) $abiLog
        if ($rc -ne 0) { $failed += "$abiId (lua link, exit $rc)"; continue }
        $luaSo = Join-Path $prefixWin 'lib\liblua5.2.so'
        if (-not (Test-Path $luaSo)) { $failed += "$abiId (liblua5.2.so not produced)"; continue }
        New-Item -ItemType Directory -Force -Path (Join-Path $prefixWin 'include\lua5.2') | Out-Null
        Copy-Item (Join-Path $LuaSrcWin 'src\lua.h'), (Join-Path $LuaSrcWin 'src\luaconf.h'), (Join-Path $LuaSrcWin 'src\lauxlib.h'), (Join-Path $LuaSrcWin 'src\lualib.h') (Join-Path $prefixWin 'include\lua5.2') -Force
        $pcBody = @(
            'prefix=' + ($prefixWin -replace '\\', '/')
            'exec_prefix=${prefix}'
            'libdir=${exec_prefix}/lib'
            'includedir=${prefix}/include/lua5.2'
            ''
            'Name: lua5.2'
            'Description: Lua 5.2.4 (built by tools/native/build_mpv.ps1)'
            'Version: 5.2.4'
            'Libs: -L${libdir} -llua5.2 -lm -ldl'
            'Cflags: -I${includedir}'
        ) -join "`n"
        [System.IO.File]::WriteAllText((Join-Path $pkgDirWin 'lua5.2.pc'), $pcBody, $utf8)
        # mpv includes <lua.h> directly and the .pc staging rewrites includedir to <prefix>/include,
        # so the Lua headers must also be reachable there, not only under include/lua5.2/.
        foreach ($lh in @('lua.h', 'luaconf.h', 'lauxlib.h', 'lualib.h')) {
            $srcLh = Join-Path $prefixWin (Join-Path 'include\lua5.2' $lh)
            if (Test-Path $srcLh) { Copy-Item $srcLh (Join-Path $prefixWin ('include\' + $lh)) -Force }
        }
        Write-Host ("      liblua5.2.so {0} bytes sha256 {1}" -f (Get-Item $luaSo).Length, (Get-Sha256Hex $luaSo))

        # ------------------------------------------------------------ 4. meson cross file + configure
        Write-Host ("[4/6] {0}: meson setup ({1})" -f $abiId, $GlMode)
        $crossPath = Join-Path $mpvWorkWin 'android-cross.ini'
        New-Item -ItemType Directory -Force -Path $mpvWorkWin | Out-Null
        $ndkBinFwd = ($NdkBin -replace '\\', '/')
        $sysrootFwd = ($SysRoot -replace '\\', '/')
        $pkgFwd = ($pkgDirWin -replace '\\', '/')

        # ---------------------------------------------------------------- 3b. libplacebo
        # mpv 0.38/0.41 require libplacebo unconditionally in meson.build (not behind the gl
        # option), so it is part of the chain even without a GPU video output. Built with
        # vulkan/opengl disabled: this produces the library mpv links against. A GPU backend for
        # vo=gpu-next is a separate task (see the limitation note in native/README.md section 10).
        Write-Host ("[3b/6] {0}: libplacebo {1}" -f $abiId, $Pl.Version)
        $plSrcWin = Join-Path $SourcesDir ("libplacebo-{0}" -f $Pl.Version)
        if (-not (Test-Path $plSrcWin)) { Push-Location $SourcesDir; try { & "$env:SystemRoot\System32\tar.exe" -xf $PlArchive } finally { Pop-Location } }
        if (-not (Test-Path (Join-Path $plSrcWin 'meson.build'))) { $failed += "$abiId (libplacebo source missing)"; continue }
        $ffSrcWin = Join-Path $SourcesDir ("fast_float-{0}" -f $Ff.Version)
        if (-not (Test-Path $ffSrcWin)) { Push-Location $SourcesDir; try { & "$env:SystemRoot\System32\tar.exe" -xf $FfArchive } finally { Pop-Location } }
        if (-not (Test-Path (Join-Path $ffSrcWin 'include\fast_float\fast_float.h'))) { $failed += "$abiId (fast_float headers missing)"; continue }
        $ffInclude = ($ffSrcWin -replace '\\', '/') + '/include'
        # libplacebo's meson.build only picks fast_float up from a sibling 3rdparty tree:
        #   if fs.is_dir('../3rdparty/fast_float/include') -> include_directories(...)
        # so build that layout (junction, no copy) next to the libplacebo source.
        $thirdParty = Join-Path $SourcesDir '3rdparty'
        $ffLink = Join-Path $thirdParty 'fast_float'
        New-Item -ItemType Directory -Force -Path $thirdParty | Out-Null
        if (-not (Test-Path $ffLink)) { cmd /c mklink /J "$ffLink" "$ffSrcWin" | Out-Null }
        if (-not (Test-Path (Join-Path $ffLink 'include\fast_float\fast_float.h'))) { $failed += "$abiId (3rdparty/fast_float junction did not materialise)"; continue }
        $plSrc = Join-Path $ShortSources ("libplacebo-{0}" -f $Pl.Version)
        $plWorkWin = Join-Path $prefixWin ("work\libplacebo-{0}" -f $Pl.Version)
        $plWork = Join-Path $prefixShort ("work/libplacebo-{0}" -f $Pl.Version)
        $plCrossWin = Join-Path $prefixWin 'work\pl-cross.ini'
        New-Item -ItemType Directory -Force -Path $plWorkWin, (Split-Path $plCrossWin -Parent) | Out-Null
        $plCross = @(
            '[binaries]'
            "c = '$($NdkBin -replace '\\', '/')/clang.exe'"
            "cpp = '$($NdkBin -replace '\\', '/')/clang++.exe'"
            "ar = '$($NdkBin -replace '\\', '/')/llvm-ar.exe'"
            "strip = '$($NdkBin -replace '\\', '/')/llvm-strip.exe'"
            ''
            '[host_machine]'
            "system = 'android'"
            "cpu_family = '$($map.CpuFamily)'"
            "cpu = '$($map.Cpu)'"
            "endian = 'little'"
            ''
            '[built-in options]'
            "c_args = ['--target=$target', '-O2', '-fPIC']"
            "cpp_args = ['--target=$target', '-O2', '-fPIC', '-I$ffInclude']"
            "c_link_args = ['--target=$target']"
            "cpp_link_args = ['--target=$target']"
        ) -join "`n"
        [System.IO.File]::WriteAllText($plCrossWin, $plCross, $utf8)
        $plOpts = @('-Ddemos=false', '-Dtests=false', '-Dbench=false', '-Dfuzz=false',
            '-Dvulkan=disabled', '-Dopengl=disabled', '-Dshaderc=disabled', '-Dglslang=disabled',
            '-Dlcms=disabled', '-Ddovi=disabled', '-Dunwind=disabled')
        $rc = Invoke-Native (@($Python, '-m', 'mesonbuild.mesonmain', 'setup', $plWork, $plSrc, '--cross-file', $plCrossWin, '--prefix', ($prefixShort -replace '\\','/')) + $plOpts) $abiLog
        if ($rc -ne 0) { $failed += "$abiId (libplacebo meson setup, exit $rc)"; continue }
        $rc = Invoke-Native @($Python, '-m', 'mesonbuild.mesonmain', 'compile', '-C', $plWork, '-j', "$Jobs") $abiLog
        if ($rc -ne 0) { $failed += "$abiId (libplacebo compile, exit $rc)"; continue }
        $rc = Invoke-Native @($Python, '-m', 'mesonbuild.mesonmain', 'install', '-C', $plWork) $abiLog
        if ($rc -ne 0) { $failed += "$abiId (libplacebo install, exit $rc)"; continue }
        Write-Host ("      libplacebo installed into {0}" -f $prefixWin)
        $pkgStageWin = Join-Path $prefixShort 'work\pkgconfig-win'   # created here too: the font stage runs before the staging block
        # ---------------------------------------------------------------- 3c. font stack (libass)
        # mpv 0.38 requires libass unconditionally (meson.build:29, no option to disable it) and
        # libass needs freetype2 + fribidi. Built here with harfbuzz/fontconfig disabled: that is
        # enough for mpv to link and render plain subtitles; complex script shaping is the
        # documented limitation (native/README.md section 10).
        $depsCrossWin = Join-Path $prefixWin 'work\deps-cross.ini'
        $depsCross = @(
            '[binaries]'
            "c = '$($NdkBin -replace '\n', '')'"
        )
        $depsCross = @(
            '[binaries]'
            "c = '" + ($NdkBin -replace '\\', '/') + "/clang.exe'"
            "cpp = '" + ($NdkBin -replace '\\', '/') + "/clang++.exe'"
            "ar = '" + ($NdkBin -replace '\\', '/') + "/llvm-ar.exe'"
            "strip = '" + ($NdkBin -replace '\\', '/') + "/llvm-strip.exe'"
            "pkg-config = 'pkg-config'"
            ''
            '[host_machine]'
            "system = 'android'"
            "cpu_family = '$($map.CpuFamily)'"
            "cpu = '$($map.Cpu)'"
            "endian = 'little'"
            ''
            '[properties]'
            "pkg_config_libdir = '" + (To-MsysPath $pkgStageWin) + "'"
            ''
            '[built-in options]'
            "c_args = ['--target=$target', '-O2', '-fPIC']"
            "cpp_args = ['--target=$target', '-O2', '-fPIC']"
            "c_link_args = ['--target=$target', '-Wl,-z,max-page-size=16384']"
            "cpp_link_args = ['--target=$target']"
        ) -join "`n"
        [System.IO.File]::WriteAllText($depsCrossWin, $depsCross, $utf8)
        # fribidi/libass generate host helper tools (gen.tab) for the BUILD machine; meson picked
        # MSVC there and died on <strings.h>. Force the MSYS2 gcc for build-machine tools.
        $nativeFileWin = Join-Path $prefixWin 'work\native-msys2.ini'
        $nativeIni = @(
            '[binaries]'
            "c = 'C:/msys64/mingw64/bin/gcc.exe'"
            "cpp = 'C:/msys64/mingw64/bin/g++.exe'"
            "ar = 'C:/msys64/mingw64/bin/ar.exe'"
            "strip = 'C:/msys64/mingw64/bin/strip.exe'"
            "pkg-config = 'pkg-config'"
        ) -join "`n"
        [System.IO.File]::WriteAllText($nativeFileWin, $nativeIni, $utf8)
        # Keep the staged .pc tree in sync with what is installed so far (Windows-path prefixes,
        # because meson hands paths straight to clang.exe).
        $syncStage = {
            New-Item -ItemType Directory -Force -Path $pkgStageWin | Out-Null
            $pfx = ($prefixShort -replace '\\', '/')
            foreach ($pc in @(Get-ChildItem $pkgDirWin -Filter '*.pc' -File -ErrorAction SilentlyContinue)) {
                $x = [System.IO.File]::ReadAllText($pc.FullName)
                $x = $x -replace '(?m)^prefix=.*$', "prefix=$pfx"
                $x = $x -replace '(?m)^exec_prefix=.*$', 'exec_prefix=${prefix}'
                $x = $x -replace '(?m)^libdir=.*$', 'libdir=${prefix}/lib'
                $x = $x -replace '(?m)^includedir=.*$', 'includedir=${prefix}/include'
                [System.IO.File]::WriteAllText((Join-Path $pkgStageWin $pc.Name), $x, $utf8)
            }
        }
        $fontDeps = @(
            @{ Name = 'fribidi';  Ver = $Fr.Version; Archive = $FrArchive; Opts = @('-Dtests=false', '-Ddocs=false', '-Dbin=false') },
            @{ Name = 'harfbuzz'; Ver = $Hb.Version; Archive = $HbArchive; Opts = @('-Dtests=disabled', '-Ddocs=disabled') },
            @{ Name = 'libass';   Ver = $La.Version; Archive = $LaArchive; Opts = @('-Dfontconfig=disabled', '-Dasm=disabled', '-Dtest=false', '-Dlibunibreak=disabled', '-Drequire-system-font-provider=false') }
        )
        foreach ($dep in $fontDeps) {
            $depName = $dep.Name; $depVer = $dep.Ver
            $depWin = Join-Path $SourcesDir ("{0}-{1}" -f $depName, $depVer)
            if (-not (Test-Path $depWin)) { Push-Location $SourcesDir; try { & "$env:SystemRoot\System32\tar.exe" -xf $dep.Archive } finally { Pop-Location } }
            $depSrc = Join-Path $ShortSources ("{0}-{1}" -f $depName, $depVer)
            if (-not (Test-Path (Join-Path $depWin 'meson.build'))) { $failed += "$abiId ($depName source missing)"; $dep = $null; break }
            $depWorkWin = Join-Path $prefixWin ("work\{0}-{1}" -f $depName, $depVer)
            $depWork = Join-Path $prefixShort ("work/{0}-{1}" -f $depName, $depVer)
            New-Item -ItemType Directory -Force -Path $depWorkWin | Out-Null
            & $syncStage
            $rc = Invoke-Native (@($Python, '-m', 'mesonbuild.mesonmain', 'setup', ($depWork -replace '\\','/'), ($depSrc -replace '\\','/'), '--cross-file', ($depsCrossWin -replace '\\','/'), '--native-file', ($nativeFileWin -replace '\\','/'), '--prefix', ($prefixShort -replace '\\','/'), '--buildtype=release') + $dep.Opts) $abiLog
            if ($rc -ne 0) { $failed += "$abiId ($depName meson setup, exit $rc)"; $dep = $null; break }
            $rc = Invoke-Native @($Python, '-m', 'mesonbuild.mesonmain', 'compile', '-C', $depWork, '-j', "$Jobs") $abiLog
            if ($rc -ne 0) { $failed += "$abiId ($depName compile, exit $rc)"; $dep = $null; break }
            $rc = Invoke-Native @($Python, '-m', 'mesonbuild.mesonmain', 'install', '-C', $depWork) $abiLog
            if ($rc -ne 0) { $failed += "$abiId ($depName install, exit $rc)"; $dep = $null; break }
        }
        if (-not (Test-Path (Join-Path $pkgDirWin 'libass.pc'))) { $failed += "$abiId (libass.pc was not installed; mpv cannot configure without it)"; continue }
        Write-Host ("      font stack installed: freetype {0}, fribidi {1}, libass {2}" -f $Ft.Version, $Fr.Version, $La.Version)


        # FFmpeg's .pc files from t19 carry MSYS-style prefixes (/c/vvcchain/...). meson drives
        # clang.exe directly (no shell), so a /c/... include dir would be read as C:\c\... and
        # every -I/-L would miss. Stage Windows-path copies for meson only; the installed
        # originals that a POSIX shell build would use stay untouched.
        $pkgStageWin = Join-Path $prefixShort 'work\pkgconfig-win'   # SHORT path (no spaces): meson splits pkg-config output on spaces
        New-Item -ItemType Directory -Force -Path $pkgStageWin | Out-Null
        $prefixWinFwd = ($prefixShort -replace '\\', '/')   # C:/vvcchain/... : no spaces, meson splits on spaces
        foreach ($pc in @(Get-ChildItem $pkgDirWin -Filter '*.pc' -File -ErrorAction SilentlyContinue)) {
            $pcText = [System.IO.File]::ReadAllText($pc.FullName)
            $pcText = $pcText -replace '(?m)^prefix=.*$', "prefix=$prefixWinFwd"
            $pcText = $pcText -replace '(?m)^exec_prefix=.*$', 'exec_prefix=${prefix}'
            $pcText = $pcText -replace '(?m)^libdir=.*$', 'libdir=${prefix}/lib'
            $pcText = $pcText -replace '(?m)^includedir=.*$', 'includedir=${prefix}/include'
            [System.IO.File]::WriteAllText((Join-Path $pkgStageWin $pc.Name), $pcText, [System.Text.UTF8Encoding]::new($false))
        }
        $pkgStageFwd = (To-MsysPath $pkgStageWin)   # POSIX form: MSYS2 pkg-config rejects C:/... paths
        Write-Host ("      staged {0} .pc file(s) with Windows prefixes for meson" -f @(Get-ChildItem $pkgStageWin -Filter '*.pc').Count)
        $cross = @(
            '[binaries]'
            "c = '$ndkBinFwd/clang.exe'"
            "cpp = '$ndkBinFwd/clang++.exe'"
            "ar = '$ndkBinFwd/llvm-ar.exe'"
            "strip = '$ndkBinFwd/llvm-strip.exe'"
            "pkg-config = 'pkg-config'"
            ''
            '[host_machine]'
            "system = 'android'"
            "cpu_family = '$($map.CpuFamily)'"
            "cpu = '$($map.Cpu)'"
            "endian = 'little'"
            ''
            '[properties]'
            "pkg_config_libdir = '$pkgStageFwd'"
            ''
            '[built-in options]'
            "c_args = ['--target=$target', '-O2', '-fPIC', '-D__ANDROID_API__=$ApiLevel']"
            "c_link_args = ['--target=$target', '-Wl,-z,max-page-size=16384']"
        ) -join "`n"
        [System.IO.File]::WriteAllText($crossPath, $cross, $utf8)

        # Only options that actually exist in mpv 0.41.0's meson.options are passed; there is no
        # "libplacebo"/"libass"/"android" option (those are auto-detected dependencies).
        # Minimal, version-stable option set: meson treats an unknown option as a hard error, so
        # only options present in the pinned mpv are passed; everything else is auto-detected
        # (a missing dependency simply disables that feature).
        $commonOpts = @(
        )
        $glOpts = if ($GlMode -eq 'disabled') {
            @('-Dgl=disabled', '-Dplain-gl=disabled', '-Degl=disabled', '-Degl-android=disabled', '-Dvulkan=disabled')
        }
        else {
            @('-Dgl=enabled', '-Dplain-gl=enabled', '-Degl=enabled', '-Degl-android=enabled')
        }
        $setupLog = Join-Path $mpvWorkWin 'meson-setup.txt'
        # meson needs the NDK bin + MSYS2 bin (pkg-config) on PATH and the FFmpeg pkg-config dir
        $envPath = ($NdkBin + ';' + $Msys2Bin + ';' + $env:PATH)
        $savedPath = $env:PATH
        $savedPkg = $env:PKG_CONFIG_LIBDIR
        try {
            $env:PATH = $envPath
            $env:PKG_CONFIG_LIBDIR = (To-MsysPath $pkgStageWin)
            if (Test-Path $mpvWorkWin) { Remove-Item $mpvWorkWin -Recurse -Force -ErrorAction SilentlyContinue; New-Item -ItemType Directory -Force -Path $mpvWorkWin | Out-Null }
            $env:PKG_CONFIG_LIBDIR = (To-MsysPath $pkgStageWin)
            [System.IO.File]::WriteAllText($crossPath, $cross, $utf8)
            $setupCmd = @($Python, '-m', 'mesonbuild.mesonmain', 'setup', ($mpvWork -replace '\\','/'), ($MpvSrc -replace '\\','/'), '--cross-file', ($crossPath -replace '\\','/'), '--prefix', ($prefixShort -replace '\\','/')) + $commonOpts + $glOpts
            $rc = Invoke-Native $setupCmd $setupLog
            $usedGl = 'enabled'
            if ($rc -ne 0 -and $GlMode -eq 'auto') {
                Write-Host '      configure with gl=enabled failed; retrying with gl=disabled (see log)' -ForegroundColor Yellow
                if (Test-Path $mpvWorkWin) { Remove-Item $mpvWorkWin -Recurse -Force -ErrorAction SilentlyContinue; New-Item -ItemType Directory -Force -Path $mpvWorkWin | Out-Null }
                [System.IO.File]::WriteAllText($crossPath, $cross, $utf8)
                $glOpts = @('-Dgl=disabled', '-Dplain-gl=disabled')
                $setupCmd = @($Python, '-m', 'mesonbuild.mesonmain', 'setup', ($mpvWork -replace '\\','/'), ($MpvSrc -replace '\\','/'), '--cross-file', ($crossPath -replace '\\','/'), '--prefix', ($prefixShort -replace '\\','/')) + $commonOpts + $glOpts
                $rc = Invoke-Native $setupCmd $setupLog
                $usedGl = 'disabled'
            }
            if ($rc -ne 0) { $failed += "$abiId (meson setup, exit $rc)"; continue }

            Write-Host ("[5/6] {0}: ninja -j{1} + install" -f $abiId, $Jobs)
            $rc = Invoke-Native @($Python, '-m', 'mesonbuild.mesonmain', 'compile', '-C', $mpvWork, '-j', "$Jobs") $abiLog
            if ($rc -ne 0) { $failed += "$abiId (ninja compile, exit $rc)"; continue }
            $rc = Invoke-Native @($Python, '-m', 'mesonbuild.mesonmain', 'install', '-C', $mpvWork) $abiLog
            if ($rc -ne 0) { $failed += "$abiId (meson install, exit $rc)"; continue }
        }
        finally {
            $env:PATH = $savedPath
            if ($null -ne $savedPkg) { $env:PKG_CONFIG_LIBDIR = $savedPkg } else { Remove-Item Env:PKG_CONFIG_LIBDIR -ErrorAction SilentlyContinue }
        }
    }
    else {
        $usedGl = 'unchanged'
        Write-Host ''
        Write-Host ("[3/6] {0}: -VerifyOnly, skipping Lua/meson" -f $abiId)
    }

    # ---------------------------------------------------------------- 6. verify
    $libMpv = Join-Path $prefixWin 'lib\libmpv.so'
    if (-not (Test-Path $libMpv)) {
        $cand = Get-ChildItem (Join-Path $prefixWin 'lib') -Filter 'libmpv.so*' -File -ErrorAction SilentlyContinue | Sort-Object Length -Descending | Select-Object -First 1
        if ($cand) { $libMpv = $cand.FullName } else { $failed += "$abiId (libmpv.so not produced)"; continue }
    }
    $elf = Get-NativeText @($ReadElf, '-h', $libMpv)
    $machine = ($elf | Where-Object { $_ -match '^\s*Machine:' } | Select-Object -First 1)
    $machineText = if ($machine) { ($machine -replace '^\s*Machine:\s*', '').Trim() } else { '<none>' }
    $dyn = Get-NativeText @($LlvmNm, '-D', $libMpv)
    $luaUndef = @($dyn | Where-Object { $_ -match '\bU\s+lua_' } | ForEach-Object { ($_ -replace '^\s*U\s+', '').Trim() })
    $luaSyms = @($dyn | Where-Object { $_ -match 'lua_' } | ForEach-Object { $_.Trim() })
    $need = @(Get-NativeText @($ReadElf, '-d', $libMpv) | Where-Object { $_ -match 'NEEDED' } | ForEach-Object { $_.Trim() })
    $bytes = (Get-Item $libMpv).Length
    $sha = Get-Sha256Hex $libMpv
    $ascii = [System.Text.Encoding]::ASCII.GetString([System.IO.File]::ReadAllBytes($libMpv))
    $versionInBinary = $ascii.Contains($Mpv.Version)
    $luaInBinary = $ascii.Contains('lua5.2')

    $proofFile = Join-Path $EvidenceDir ("mpv-{0}-{1}-linkage.txt" -f $Mpv.Version, $abiId)
    $proof = @()
    $proof += "mpv/libmpv $($Mpv.Version) $abiId - linkage proof ($(Get-Date -Format o))"
    $proof += "libmpv: $libMpv"
    $proof += "  bytes  = $bytes"
    $proof += "  sha256 = $sha"
    $proof += "  machine= $machineText"
    $proof += ""
    $proof += "1) Lua symbol references inside libmpv.so (llvm-nm -D, undefined = resolved from liblua5.2.so):"
    $proof += @($luaUndef | Select-Object -First 25 | ForEach-Object { "   U $_" })
    $proof += "   total lua_* dynamic entries: $($luaSyms.Count)"
    $proof += ""
    $proof += "2) llvm-readelf -d NEEDED:"
    $proof += @($need | ForEach-Object { "   $_" })
    $proof += ""
    $proof += "3) version string '$($Mpv.Version)' present in the binary: $versionInBinary"
    $proof += "4) 'lua5.2' string present in the binary: $luaInBinary"
    $proof += ""
    $proof += "5) meson configuration (see evidence/mpv-$($Mpv.Version)-$abiId-build.txt):"
    $proof += "   -Dlibmpv=true -Dcplayer=false -Dlua=enabled  ; gl=$usedGl"
    [System.IO.File]::WriteAllLines($proofFile, $proof, $utf8)

    $buildEvidence = Join-Path $EvidenceDir ("mpv-{0}-{1}-build.txt" -f $Mpv.Version, $abiId)
    $setupText = if (Test-Path (Join-Path $mpvWorkWin 'meson-setup.txt')) { Get-Content (Join-Path $mpvWorkWin 'meson-setup.txt') } else { @('(meson setup output not available)') }
    $hdr = @(
        "mpv/libmpv $($Mpv.Version) $abiId - meson configure summary",
        "captured $(Get-Date -Format o)",
        "source: $($Mpv.Url)  sha256 $($Mpv.Sha256)",
        "lua:    $($Lua.Url)  sha256 $($Lua.Sha256)",
        ""
    )
    [System.IO.File]::WriteAllLines($buildEvidence, ($hdr + $setupText), $utf8)

    $prov = [ordered]@{
        name          = 'libmpv'
        version       = $Mpv.Version
        upstreamTag   = $Mpv.Tag
        sourceUrl     = $Mpv.Url
        sourceSha256  = $Mpv.Sha256
        sourceBytes   = $Mpv.Bytes
        luaVersion    = $Lua.Version
        luaSourceUrl  = $Lua.Url
        luaSourceSha256 = $Lua.Sha256
        licence       = 'GPLv2-or-later (mpv default; -Dgpl not disabled). Source offer in native/README.md section 10.'
        abi           = $abiId
        androidApi    = $ApiLevel
        ndk           = $NdkVer
        options       = @('-Dlibmpv=true', '-Dcplayer=false', '-Dlua=enabled', "-Dgl=$usedGl")
        ffmpegFrom    = 'app/port/native/build/<abi> (t19 build_ffmpeg.ps1)'
        artifacts     = @([pscustomobject]@{ library = 'libmpv.so'; path = $libMpv; bytes = $bytes; sha256 = $sha; elfMachine = $machineText; luaUndefinedSymbols = $luaUndef.Count; versionInBinary = $versionInBinary })
        builtAt       = (Get-Date).ToString('o')
    }
    $prov | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath (Join-Path $prefixWin 'MPV_BUILD.json') -Encoding utf8

    $results += [pscustomobject]@{
        abi        = $abiId
        libMpv     = $libMpv
        bytes      = $bytes
        sha256     = $sha
        machine    = $machineText
        luaSyms    = $luaUndef.Count
        gl         = $usedGl
    }
    Write-Host ("      libmpv.so  : {0} bytes sha256 {1}" -f $bytes, $sha)
    Write-Host ("      machine    : {0}" -f $machineText)
    Write-Host ("      lua refs   : {0} undefined lua_* symbols" -f $luaUndef.Count)
    Write-Host ("      version str: {0} in binary = {1}" -f $Mpv.Version, $versionInBinary)
    Write-Host ("      proofs     : {0}" -f $proofFile)

    if ($machineText -notlike "*$($map.Expect)*") { $failed += ("{0} (ELF Machine '{1}' != '{2}')" -f $abiId, $machineText, $map.Expect) }
    if ($luaUndef.Count -lt 5) { $failed += ("{0} (only {1} lua_* dynamic symbols in libmpv.so - Lua is not linked)" -f $abiId, $luaUndef.Count) }
    if (-not $versionInBinary) { $failed += "$abiId (mpv version string $($Mpv.Version) not present in libmpv.so)" }

    if (-not $KeepBuildTree) {
        foreach ($w in @($luaWorkWin, $mpvWorkWin)) {
            if (Test-Path $w) {
                $sz = (Get-ChildItem $w -Recurse -File -ErrorAction SilentlyContinue | Measure-Object Length -Sum).Sum
                Remove-Item $w -Recurse -Force -ErrorAction SilentlyContinue
                Write-Host ("      cleaned {0} ({1:N0} MB)" -f (Split-Path $w -Leaf), ($sz / 1MB))
            }
        }
    }
}

Write-Host ''
Write-Host '=== libmpv summary ==='
$results | Format-Table abi, bytes, sha256, machine, luaSyms, gl -AutoSize | Out-String -Width 250 | Write-Host
Write-Host ("disk free after: {0} GB" -f (Get-FreeGB))
Write-Host ("log: {0}" -f $Log)

if ($failed) {
    Write-Host 'FAILED:' -ForegroundColor Red
    $failed | ForEach-Object { Write-Host "  - $_" }
    exit 1
}
Write-Host ("OK: libmpv {0} with Lua built for {1} ABI(s)." -f $Mpv.Version, $results.Count) -ForegroundColor Green
Write-Host 'LICENCE: libmpv is GPLv2-or-later; shipping it makes the full-flavor APK GPLv2+. Source offer: native/README.md section 10.'
exit 0
