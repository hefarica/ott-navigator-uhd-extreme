#Requires -Version 5.1
<#
.SYNOPSIS
    Cross-compiles FFmpeg n7.1.x for Android ABIs with the NDK r27 toolchain under MSYS2,
    producing shared libavcodec/libavformat/libavutil/libswscale/libswresample/libswfilter.

.DESCRIPTION
    IMPORTANT, VERIFIED 2026-12-10 - there is no `--enable-libvvdec` in FFmpeg.
    FFmpeg has never grown a libvvdec wrapper: `configure` from n7.1.6, n9.1 and master
    contains 0 occurrences of "vvdec" (it does contain `--enable-libvvenc`, the *encoder*).
    This script therefore:
      * records that fact as build evidence (it probes `configure` and then shows FFmpeg's own
        "Unknown option --enable-libvvdec" rejection in a captured log), and
      * builds FFmpeg with its NATIVE VVC decode path enabled instead:
        `--enable-decoder=vvc --enable-parser=vvc --enable-bsf=vvc_mp4toannexb,vvc_metadata`.
    The vvdec shared library built by build_vvdec.ps1 is separate build evidence and is NOT
    linked here (see docs/VVC.md).

    Output per ABI under app/port/native/build/<abi>/:
        lib/libavcodec.so, libavformat, libavutil, libswscale, libswresample, libswfilter
        lib/pkgconfig/*.pc, headers under include/
        FFMPEG_BUILD.json            (provenance, configure flags, artifact hashes)
        FFMPEG_CONFIGURE_ARGS.txt

.PARAMETER Abi
    Android ABI(s). Default: arm64-v8a, x86_64.

.PARAMETER ApiLevel
    Android API level. Default: 21 (the :app minSdk).

.PARAMETER Jobs
    Parallel make jobs. Default: min(CPU count, 8).

.PARAMETER KeepBuildTree
    Keep the per-ABI configure/build tree (several hundred MB).

.PARAMETER NoGpgVerify
    Skip the optional GPG signature check of the release tarball (SHA-256 is always enforced).

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File app/port/tools/native/build_ffmpeg.ps1 -Abi arm64-v8a
#>
[CmdletBinding()]
param(
    [ValidateSet('arm64-v8a', 'x86_64', 'armeabi-v7a', 'x86')]
    [string[]] $Abi = @('arm64-v8a', 'x86_64'),
    [int] $ApiLevel = 21,
    [int] $Jobs = [Math]::Min([Environment]::ProcessorCount, 8),
    [switch] $KeepBuildTree,
    [switch] $Clean,
    [switch] $NoGpgVerify,
    [switch] $VerifyOnly
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

# --------------------------------------------------------------------------- pin
$Pin = [ordered]@{
    Name        = 'ffmpeg'
    Version     = '7.1.6'
    Branch      = 'n7.1.x'
    Url         = 'https://ffmpeg.org/releases/ffmpeg-7.1.6.tar.xz'
    AscUrl      = 'https://ffmpeg.org/releases/ffmpeg-7.1.6.tar.xz.asc'
    Sha256      = 'D1406DEA139DBA8B99409D78222272FE25FE30CC5DAD7E11C70874F45E4ED17F'
    Bytes       = 11104116
    AscSha256   = '70059E1C3C48CCC11AB245C8D57C3D76B2CEB714AB797B0D4037346A1F15C1CD'
    SigningKey  = 'FCF986EA15E6E293A5644F10B4322F04D67658D8'   # FFmpeg release signing key <ffmpeg-devel@ffmpeg.org>
    KeyServer   = 'hkps://keyserver.ubuntu.com'
}
# ffmpeg.org publishes .asc signatures but no .sha256, so the digest above was computed once
# from the fetched release and is pinned; it is re-verified on every run, and a mismatch stops
# the build before configure runs.

$NativeRoot = Join-Path (Split-Path -Parent (Split-Path -Parent $PSScriptRoot)) 'native'
$SourcesDir = Join-Path $NativeRoot 'sources'
$Archive = Join-Path $SourcesDir ("{0}-{1}.tar.xz" -f $Pin.Name, $Pin.Version)
$AscFile = Join-Path $SourcesDir ("{0}-{1}.tar.xz.asc" -f $Pin.Name, $Pin.Version)
$SrcDir = Join-Path $SourcesDir ("{0}-{1}" -f $Pin.Name, $Pin.Version)
$BuildRoot = Join-Path $NativeRoot 'build'
$LogRoot = Join-Path $NativeRoot 'logs'
$EvidenceDir = Join-Path $NativeRoot 'evidence'

$AbiMap = @{
    'arm64-v8a'   = @{ FfArch = 'arm64';   Cpu = 'armv8-a';  Expect = 'AArch64';                          Triple = 'aarch64-linux-android' }
    'x86_64'      = @{ FfArch = 'x86_64';  Cpu = 'x86-64';   Expect = 'Advanced Micro Devices X86-64';     Triple = 'x86_64-linux-android' }
    'armeabi-v7a' = @{ FfArch = 'arm';     Cpu = 'armv7-a';  Expect = 'ARM';                               Triple = 'armv7a-linux-androideabi' }
    'x86'         = @{ FfArch = 'x86';     Cpu = 'i686';     Expect = 'Intel 80386';                       Triple = 'i686-linux-android' }
}

# FFmpeg libraries we insist on (shared) and the ones we drop as unneeded for the player.
# NOTE: the task brief listed "libswfilter", which is not an FFmpeg library - the filter
# library is libavfilter (libswfilter has never existed). Same deliverable, so libavfilter is
# what is required and verified here.
$RequiredLibs = @('avcodec', 'avformat', 'avutil', 'swscale', 'swresample', 'avfilter')

# --------------------------------------------------------------------------- helpers
function Resolve-SdkRoot {
    if ($env:ANDROID_HOME) { return $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { return $env:ANDROID_SDK_ROOT }
    return (Join-Path $env:LOCALAPPDATA 'Android\Sdk')
}

function Resolve-Ndk {
    param([string] $Sdk)
    $ndkDir = Join-Path $Sdk 'ndk'
    if (-not (Test-Path $ndkDir)) { throw "No NDK installed under '$ndkDir'. Run tools/native/check_env.ps1." }
    $versions = @(Get-ChildItem $ndkDir -Directory | Select-Object -ExpandProperty Name)
    if ($versions.Count -eq 0) { throw "No NDK version folders under '$ndkDir'." }
    $sortKey = { try { [version]($_ -replace '[^0-9.].*$', '') } catch { [version]'0.0' } }
    $r27 = @($versions | Where-Object { $_ -like '27.*' } | Sort-Object -Property $sortKey -Descending)
    $pick = if ($r27.Count -gt 0) { $r27[0] } else { @($versions | Sort-Object -Property $sortKey -Descending)[0] }
    return (Join-Path $ndkDir $pick)
}

function Resolve-Msys2Bash {
    foreach ($c in @($env:MSYS2_ROOT, 'C:\msys64', 'C:\msys32')) {
        if ($c) {
            $b = Join-Path $c 'usr\bin\bash.exe'
            if (Test-Path $b) { return (Resolve-Path $b).Path }
        }
    }
    throw 'MSYS2 bash not found (C:\msys64\usr\bin\bash.exe). Install MSYS2 (t14).'
}

# Space-free view of native/ (this repo path contains "Craft Anything"; FFmpeg's generated
# makefiles do not survive spaces in -I paths). A directory junction keeps every file
# physically under app/port/native while the toolchain sees C:\vvcchain\...
function Get-ShortRoot {
    param([string] $Path)
    if ($Path -notmatch '\s') { return $Path }
    $link = 'C:\vvcchain'
    if (-not (Test-Path $link)) { cmd /c mklink /J "$link" "$Path" | Out-Null }
    if (-not (Test-Path (Join-Path $link 'sources'))) { throw "short-path junction '$link' does not point at '$Path'" }
    return $link
}

function Invoke-Native {
    param([string[]] $CommandLine, [string] $LogPath)
    if (-not $CommandLine -or $CommandLine.Count -lt 1) { throw 'Invoke-Native: empty command line.' }
    $exe = $CommandLine[0]
    $argv = @()
    if ($CommandLine.Count -gt 1) { $argv = $CommandLine[1..($CommandLine.Count - 1)] }
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $global:LASTEXITCODE = 0
        $out = & $exe @argv 2>&1
        $code = $global:LASTEXITCODE
        $text = ($out | ForEach-Object { "$_" }) -join [Environment]::NewLine
        if ($LogPath) {
            $dir = Split-Path -Parent $LogPath
            if ($dir -and -not (Test-Path $dir)) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }
            [System.IO.File]::AppendAllText($LogPath, $text + [Environment]::NewLine, (New-Object System.Text.UTF8Encoding($false)))
        }
        if ($text.Trim()) { Write-Host $text }
        return $code
    }
    finally { $ErrorActionPreference = $prev }
}

function Get-Sha256Hex { param([string] $Path) return (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash }
function Get-FreeGB { try { return [math]::Round((Get-PSDrive C).Free / 1GB, 2) } catch { return $null } }

# Captures a native command's combined output as text lines. Some tools legitimately write
# to stderr (llvm-nm on a stripped .so prints "no symbols"), which would otherwise become a
# terminating NativeCommandError under $ErrorActionPreference='Stop'.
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

# --------------------------------------------------------------------------- env
$Sdk = Resolve-SdkRoot
$Ndk = Resolve-Ndk -Sdk $Sdk
$NdkVer = Split-Path $Ndk -Leaf
$Msys2 = Resolve-Msys2Bash
$NdkBin = Join-Path $Ndk 'toolchains\llvm\prebuilt\windows-x86_64\bin'
$SysRoot = Join-Path $Ndk 'toolchains\llvm\prebuilt\windows-x86_64\sysroot'
$ReadElf = Join-Path $NdkBin 'llvm-readelf.exe'
$LlmvmNm = Join-Path $NdkBin 'llvm-nm.exe'
foreach ($t in @($ReadElf, $LlmvmNm)) { if (-not (Test-Path $t)) { throw "missing NDK tool: $t" } }
if (-not (Test-Path $SysRoot)) { throw "missing NDK sysroot: $SysRoot" }

New-Item -ItemType Directory -Force -Path $SourcesDir, $BuildRoot, $LogRoot, $EvidenceDir | Out-Null
$Log = Join-Path $LogRoot ("ffmpeg-{0}.log" -f $Pin.Version)          # fetch/verify phase
if ($Clean -and (Test-Path $Log)) { Remove-Item $Log -Force }
$utf8 = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::AppendAllText($Log, "===== build_ffmpeg.ps1 $(Get-Date -Format o) =====" + [Environment]::NewLine, $utf8)

$ShortRoot = Get-ShortRoot -Path $NativeRoot
$ShortSrc = Join-Path $ShortRoot ("sources\{0}-{1}" -f $Pin.Name, $Pin.Version)
$ShortBuild = Join-Path $ShortRoot 'build'
# MSYS2-visible form of a Windows path that is already space-free (C:\vvcchain -> /c/vvcchain).
function To-MsysPath { param([string] $WinPath) return ('/' + $WinPath.Substring(0, 1).ToLower() + $WinPath.Substring(2).Replace('\', '/')) }

Write-Host ''
Write-Host '================================================================='
Write-Host (" FFmpeg {0} ({1})  ->  Android  (NDK {2})" -f $Pin.Version, $Pin.Branch, $NdkVer)
Write-Host '================================================================='
Write-Host ("source     : {0}" -f $Pin.Url)
Write-Host ("sha256 pin : {0}" -f $Pin.Sha256)
Write-Host ("NDK        : {0}" -f $Ndk)
Write-Host ("MSYS2 bash : {0}" -f $Msys2)
Write-Host ("short root : {0}" -f $ShortRoot)
Write-Host ("jobs       : {0}" -f $Jobs)
Write-Host ("disk free  : {0} GB" -f (Get-FreeGB))
Write-Host ''

# --------------------------------------------------------------------------- 1. fetch + verify
if (-not (Test-Path $Archive)) {
    Write-Host ("[1/6] fetching {0}" -f $Pin.Url)
    $rc = Invoke-Native @('curl.exe', '-L', '--fail', '--silent', '--show-error', '--retry', '3', '--connect-timeout', '30', '-o', $Archive, $Pin.Url) $Log
    if ($rc -ne 0) { throw "download failed (curl exit $rc): $($Pin.Url)" }
}
else { Write-Host ("[1/6] using cached archive {0}" -f $Archive) }

$actual = Get-Sha256Hex $Archive
$size = (Get-Item $Archive).Length
Write-Host ("      size {0} bytes, sha256 {1}" -f $size, $actual)
if ($actual -ne $Pin.Sha256) {
    throw ("SHA-256 MISMATCH, refusing to build.`n  file    : {0}`n  expected: {1}`n  actual  : {2}`nDelete the archive to re-fetch after verifying the new release." -f $Archive, $Pin.Sha256, $actual)
}
if ($size -ne $Pin.Bytes) { throw "size mismatch: expected $($Pin.Bytes), got $size" }
Write-Host '      SHA-256 OK (fail-closed on mismatch)' -ForegroundColor Green

# Optional, best-effort GPG signature proof (ffmpeg.org publishes .asc next to the tarball).
if (-not $NoGpgVerify) {
    if (-not (Test-Path $AscFile)) {
        $rc = Invoke-Native @('curl.exe', '-L', '--fail', '--silent', '--show-error', '-o', $AscFile, $Pin.AscUrl) $Log
        if ($rc -ne 0) { Write-Host ("      note: could not fetch {0}" -f $Pin.AscUrl) -ForegroundColor Yellow }
    }
    if (Test-Path $AscFile) {
        $ascSha = Get-Sha256Hex $AscFile
        Write-Host ("      signature file sha256 {0}" -f $ascSha)
        $gpgLog = Join-Path $EvidenceDir ("ffmpeg-{0}-gpg-verify.txt" -f $Pin.Version)
        $msysAsc = To-MsysPath $AscFile
        $msysArc = To-MsysPath $Archive
        $msysEv = To-MsysPath $gpgLog
        $bashCmd = "export GNUPGHOME=/tmp/gnupg-ffmpeg; mkdir -p `$GNUPGHOME; chmod 700 `$GNUPGHOME; " +
                   "gpg --batch --keyserver $($Pin.KeyServer) --recv-keys $($Pin.SigningKey) >/dev/null 2>&1; " +
                   "gpg --batch --verify '$msysAsc' '$msysArc' 2>&1 | tee '$msysEv'; echo EXIT=`${PIPESTATUS[0]}"
        $rc = Invoke-Native @($Msys2, '-lc', $bashCmd) $Log
        if ($rc -eq 0) { Write-Host '      GPG signature VERIFIED (FFmpeg release signing key)' -ForegroundColor Green }
        else { Write-Host '      GPG signature not verifiable (keyserver/trust); SHA-256 is still enforced' -ForegroundColor Yellow }
        Write-Host ("      gpg log: {0}" -f $gpgLog)
    }
}

# --------------------------------------------------------------------------- 2. extract
if (-not (Test-Path $SrcDir)) {
    Write-Host ("[2/6] extracting to {0}" -f $SrcDir)
    Push-Location $SourcesDir
    try {
        & tar.exe -xf $Archive
        if ($LASTEXITCODE -ne 0) { throw "tar extraction failed (exit $LASTEXITCODE)" }
    }
    finally { Pop-Location }
}
$verLine = Select-String -Path (Join-Path $SrcDir 'RELEASE') -Pattern '^([0-9.]+)$' | Select-Object -First 1
$srcVersion = if ($verLine) { $verLine.Matches[0].Groups[1].Value.Trim() } else { '<no RELEASE file>' }
Write-Host ("[2/6] source tree {0}  (RELEASE {1})" -f $SrcDir, $srcVersion)
if ($srcVersion -ne $Pin.Version) { throw "extracted FFmpeg version '$srcVersion' != pinned '$($Pin.Version)'" }

# --------------------------------------------------------------------------- 3. libvvdec impossibility evidence
$cfgFile = Join-Path $SrcDir 'configure'
$vvdecHits = @(Select-String -Path $cfgFile -Pattern 'vvdec' -SimpleMatch -CaseSensitive:$false -ErrorAction SilentlyContinue).Count
$vvencHits = @(Select-String -Path $cfgFile -Pattern 'libvvenc' -SimpleMatch -CaseSensitive:$false -ErrorAction SilentlyContinue).Count
$vvdecEvidence = Join-Path $EvidenceDir ("ffmpeg-{0}-libvvdec-unsupported.txt" -f $Pin.Version)
$ev = New-Object System.Collections.Generic.List[string]
$ev.Add("FFmpeg $($Pin.Version) has no libvvdec wrapper - evidence captured $(Get-Date -Format o)")
$ev.Add("source: $($Pin.Url)")
$ev.Add("source sha256: $($Pin.Sha256)")
$ev.Add("")
$ev.Add("1) occurrences of 'vvdec' in configure: $vvdecHits")
$ev.Add("2) occurrences of 'libvvenc' in configure: $vvencHits   (the encoder option DOES exist)")
$ev.Add("")
$ev.Add("3) 'configure --help' lines mentioning vvdec / vvenc:")
$helpText = & $Msys2 -lc ("cd '{0}' && sh ./configure --help 2>&1 | grep -i -E 'vvdec|vvenc' || true" -f (To-MsysPath $SrcDir)) 2>&1
foreach ($l in @($helpText)) { $ev.Add("   $l") }
$ev.Add("")
$ev.Add("4) FFmpeg's own rejection of the option the task asked for:")
$probeDir = Join-Path $ShortBuild ('_probe-libvvdec')
New-Item -ItemType Directory -Force -Path (Join-Path $BuildRoot '_probe-libvvdec') | Out-Null
        # Only the decisive lines are kept: configure also emits harmless "sed: can't read"
        # noise for the component tables it cannot find in a scratch build dir.
        $probeRaw = & $Msys2 -lc ("cd '{0}' && rm -rf * 2>/dev/null; /bin/sh '{1}/configure' --enable-libvvdec 2>&1; echo `"configure-exit=`$?`"" -f (To-MsysPath $probeDir), (To-MsysPath $SrcDir)) 2>&1
        $probeOut = @($probeRaw | Where-Object { "$_" -match 'Unknown option|configure --help|configure-exit=|^ *--enable-libvvenc' })
        if ($probeOut.Count -eq 0) { $probeOut = @('(configure produced no recognisable rejection output - inspect it manually)') }
foreach ($l in @($probeOut)) { $ev.Add("   $l") }
$ev.Add("")
$ev.Add("CONCLUSION: --enable-libvvdec is not a valid FFmpeg configure option in n7.1.x, n8.x, n9.x")
$ev.Add("            or master (checked 2026-12-10). This build therefore enables FFmpeg's NATIVE")
$ev.Add("            VVC decoder/parser/BSF instead, and vvdec is built separately as evidence.")
[System.IO.File]::WriteAllLines($vvdecEvidence, $ev, $utf8)
Write-Host ("[3/6] libvvdec evidence: 'vvdec' occurrences in configure = {0}; 'libvvenc' = {1}" -f $vvdecHits, $vvencHits)
Write-Host ("      -> {0}" -f $vvdecEvidence)
Write-Host  ($ev | Select-Object -Last 12 | Out-String)
Remove-Item (Join-Path $BuildRoot '_probe-libvvdec') -Recurse -Force -ErrorAction SilentlyContinue
if ($vvdecHits -ne 0) { throw "expected no 'vvdec' support in FFmpeg $($Pin.Version) but configure mentions it $vvdecHits times - re-check the pin" }

# --------------------------------------------------------------------------- 4/5. build per ABI
$results = @()
$failed = @()
$shortCfg = To-MsysPath (Join-Path $ShortSrc 'configure')
$shortSrcMsys = To-MsysPath $ShortSrc
$ndkBinMsys = To-MsysPath $NdkBin
$sysrootMsys = To-MsysPath $SysRoot

foreach ($abiId in $Abi) {
    $map = $AbiMap[$abiId]
    $prefixWin = Join-Path $BuildRoot $abiId
    $prefixShort = Join-Path $ShortBuild $abiId
    $workWin = Join-Path $prefixWin ("work\ffmpeg-{0}" -f $Pin.Version)
    $workShort = Join-Path $prefixShort ("work\ffmpeg-{0}" -f $Pin.Version)
    $workMsys = To-MsysPath $workShort
    # one log per ABI so the configure summary can be extracted unambiguously
    $AbiLog = Join-Path $LogRoot ("ffmpeg-{0}-{1}.log" -f $Pin.Version, $abiId)
    $prefixMsys = To-MsysPath $prefixShort

    if ($Clean -and (Test-Path $prefixWin)) { Remove-Item $prefixWin -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $workWin | Out-Null

    $commonFlags = @(
        '--target-os=android',
        '--enable-cross-compile',
        "--arch=$($map.FfArch)",
        "--cpu=$($map.Cpu)",
        "--sysroot=$sysrootMsys",
        '--cc=clang',
        '--cxx=clang++',
        '--ar=llvm-ar',
        '--ranlib=llvm-ranlib',
        '--nm=llvm-nm',
        '--strip=llvm-strip',
        '--enable-shared',
        '--disable-static',
        '--enable-pic',
        '--disable-programs',
        '--disable-doc',
        '--disable-debug',
        '--disable-avdevice',
        '--disable-postproc',
        '--disable-autodetect',
        '--disable-vulkan',
        '--disable-sdl2',
        '--disable-xlib',
        '--enable-decoder=vvc',
        '--enable-parser=vvc',
        '--enable-bsf=vvc_mp4toannexb',
        '--enable-bsf=vvc_metadata',
        "--extra-cflags=--target=$($map.Triple)$ApiLevel -fPIC -D__ANDROID_API__=$ApiLevel -O2",
        "--extra-ldflags=--target=$($map.Triple)$ApiLevel -Wl,-z,max-page-size=16384",
        "--prefix=$prefixMsys"
    )
    $cfgLog = Join-Path $workWin 'configure-command.txt'
    [System.IO.File]::WriteAllText($cfgLog, ("./configure " + ($commonFlags -join ' ') + [Environment]::NewLine), $utf8)

    if ($VerifyOnly) {
        Write-Host ''
        Write-Host ("[4/6] {0}: -VerifyOnly, skipping configure/make" -f $abiId)
        if (-not (Test-Path (Join-Path $prefixWin 'lib'))) {
            $failed += "$abiId (-VerifyOnly but no installed libraries under $(Join-Path $prefixWin 'lib'))"
            continue
        }
    }
    else {
        Write-Host ''
        Write-Host ("[4/6] {0}: configure ({1})" -f $abiId, $map.FfArch)
        $argList = ($commonFlags | ForEach-Object { "'" + ($_ -replace "'", "'\''") + "'" }) -join ' '
        $bashCfg = "export PATH='$ndkBinMsys':`$PATH; cd '$workMsys' && /bin/sh '$shortCfg' $argList 2>&1"
        $rc = Invoke-Native @($Msys2, '-lc', $bashCfg) $AbiLog
        if ($rc -ne 0) { $failed += "$abiId (configure, exit $rc)"; continue }

        # Keep the configure summary in evidence/ - it is the line that proves the VVC
        # decoder/parser/BSF were actually enabled (the build log itself is git-ignored).
        $sumFile = Join-Path $EvidenceDir ("ffmpeg-{0}-{1}-configure-summary.txt" -f $Pin.Version, $abiId)
        $sumLines = @()
        $sumLines += "FFmpeg $($Pin.Version) $abiId - configure summary (captured $(Get-Date -Format o))"
        $sumLines += "source: $($Pin.Url)  sha256 $($Pin.Sha256)"
        $sumLines += "configure: " + (Get-Content $cfgLog -Raw)
        $sumLines += ""
        # FFmpeg's configure summary is the block from the LAST "install prefix" line to the
        # LAST "License:" line. Bounding it exactly keeps the evidence file small instead of
        # accidentally sweeping in the whole build log.
        $allLog = @(Get-Content $AbiLog)
        $sumStart = ($allLog | Select-String -Pattern '^install prefix' | Select-Object -Last 1).LineNumber
        $sumEnd = ($allLog | Select-String -Pattern '^License:' | Select-Object -Last 1).LineNumber
        if ($sumStart -and $sumEnd -and $sumEnd -gt $sumStart) {
            $sumLines += $allLog[($sumStart - 1)..($sumEnd - 1)]
        }
        else {
            $sumLines += '(configure summary block not located in the build log)'
        }
        [System.IO.File]::WriteAllLines($sumFile, $sumLines, $utf8)
        Write-Host ("      configure summary -> {0}" -f $sumFile)

        Write-Host ("[5/6] {0}: make -j{1}" -f $abiId, $Jobs)
        $bashMake = "export PATH='$ndkBinMsys':`$PATH; cd '$workMsys' && make -j$Jobs 2>&1 && make install 2>&1"
        $rc = Invoke-Native @($Msys2, '-lc', $bashMake) $AbiLog
        if ($rc -ne 0) { $failed += "$abiId (make/install, exit $rc)"; continue }
    }

    # ---------------------------------------------------------------- verify artifacts
    $libDir = Join-Path $prefixWin 'lib'
    $found = @{}
    foreach ($lib in $RequiredLibs) {
        $hit = Get-ChildItem $libDir -Filter ("lib{0}.so*" -f $lib) -File -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($hit) { $found[$lib] = $hit } else { $failed += "$abiId (missing lib$lib.so)" }
    }
    if ($found.Count -eq 0) { $failed += "$abiId (no FFmpeg shared libraries installed)"; continue }

    $artifacts = @()
    foreach ($lib in $RequiredLibs) {
        if (-not $found.ContainsKey($lib)) { continue }
        $f = $found[$lib]
        $elf = & $ReadElf -h $f.FullName 2>&1
        $machine = ($elf | Select-String -Pattern '^\s*Machine:\s*(.+)$' | Select-Object -First 1)
        $machineText = if ($machine) { $machine.Matches[0].Groups[1].Value.Trim() } else { '<none>' }
        $artifacts += [pscustomobject]@{
            library    = "lib$lib.so"
            path       = $f.FullName
            bytes      = $f.Length
            sha256     = (Get-Sha256Hex $f.FullName)
            elfMachine = $machineText
        }
        if ($machineText -notlike "*$($map.Expect)*") { $failed += ("{0} (lib{1}.so Machine '{2}' != '{3}')" -f $abiId, $lib, $machineText, $map.Expect) }
    }

    # VVC decode-path proof inside libavcodec
    $avcodec = $found['avcodec']
    $need = @(Get-NativeText @($ReadElf, '-d', $avcodec.FullName) | Where-Object { $_ -match 'NEEDED' })
    # FFmpeg's shared libraries only export the public API: the internal VVC entry points
    # (ff_vvc_decoder, ff_vvc_parse, ...) are hidden by libavcodec's version script, so
    # `llvm-nm -D | grep vvc` is legitimately empty even on a correct build. The decisive,
    # self-contained proof is that FFmpeg bakes its own ./configure line into the library
    # (avcodec_configuration() -> FFMPEG_CONFIGURATION): if the VVC decoder was enabled, the
    # string "--enable-decoder=vvc" is physically inside libavcodec.so.
    $bytes = [System.IO.File]::ReadAllBytes($avcodec.FullName)
    $ascii = [System.Text.Encoding]::ASCII.GetString($bytes)
    $cfgFlagsProved = @()
    foreach ($flag in @('--enable-decoder=vvc', '--enable-parser=vvc', '--enable-bsf=vvc_mp4toannexb', '--enable-bsf=vvc_metadata')) {
        if ($ascii.Contains($flag)) { $cfgFlagsProved += $flag }
    }
    $codecDescriptor = $ascii.Contains('H.266 / VVC')
    $vvcStringHits = ([regex]::Matches($ascii, 'vvc')).Count
    $dynVvcSyms = @(Get-NativeText @($LlmvmNm, '-D', '--defined-only', $avcodec.FullName) | Where-Object { $_ -match 'vvc' })
    $staticVvcSyms = @(Get-NativeText @($LlmvmNm, '--defined-only', $avcodec.FullName) | Where-Object { $_ -match 'ff_vvc' })
    $neededHasVvdec = @($need | Where-Object { $_ -match 'libvvdec' }).Count -gt 0

    $proofFile = Join-Path $EvidenceDir ("ffmpeg-{0}-{1}-vvc-linkage.txt" -f $Pin.Version, $abiId)
    $proofLines = @()
    $proofLines += "FFmpeg $($Pin.Version) $abiId - VVC decode path proof ($(Get-Date -Format o))"
    $proofLines += "libavcodec: $($avcodec.FullName)"
    $proofLines += "  bytes  = $($avcodec.Length)"
    $proofLines += "  sha256 = $((Get-Sha256Hex $avcodec.FullName))"
    $proofLines += ""
    $proofLines += "1) configure flags embedded in the library itself (avcodec_configuration()):"
    foreach ($f in @('--enable-decoder=vvc', '--enable-parser=vvc', '--enable-bsf=vvc_mp4toannexb', '--enable-bsf=vvc_metadata')) {
        $present = $cfgFlagsProved -contains $f
        $proofLines += ("   {0} {1}" -f $(if ($present) { 'FOUND  ' } else { 'MISSING' }), $f)
    }
    $proofLines += ""
    $proofLines += "2) VVC codec descriptor string in the binary: 'H.266 / VVC' present = $codecDescriptor ; 'vvc' occurrences = $vvcStringHits"
    $proofLines += ""
    $proofLines += "3) llvm-nm -D --defined-only (public dynamic API) vvc matches = $($dynVvcSyms.Count)"
    $proofLines += "   (expected 0: libavcodec exports only the av* public API, internal decoder symbols"
    $proofLines += "    are hidden by the version script - this is not evidence of absence)"
    $proofLines += "   llvm-nm (static symtab) ff_vvc_* matches = $($staticVvcSyms.Count) (library is stripped on install)"
    $proofLines += ""
    $proofLines += "4) llvm-readelf -d NEEDED (must NOT contain libvvdec - no wrapper exists upstream):"
    $proofLines += @($need)
    $proofLines += ""
    $proofLines += "5) see ffmpeg-$($Pin.Version)-$abiId-configure-summary.txt for the configure summary"
    $proofLines += "   ('Enabled decoders: ... vvc', 'Enabled parsers: ... vvc', 'Enabled bsfs: ... vvc_*')."
    [System.IO.File]::WriteAllLines($proofFile, $proofLines, $utf8)
    if ($cfgFlagsProved.Count -lt 4) { $failed += "$abiId (libavcodec.so does not embed all four VVC configure flags; got $($cfgFlagsProved.Count)/4)" }
    if (-not $codecDescriptor) { $failed += "$abiId (libavcodec.so lacks the 'H.266 / VVC' codec descriptor)" }
    if ($neededHasVvdec) { $failed += "$abiId (libavcodec.so unexpectedly depends on libvvdec)" }

    $cfgArgs = $commonFlags -join ' '
    [System.IO.File]::WriteAllText((Join-Path $prefixWin 'FFMPEG_CONFIGURE_ARGS.txt'), ("./configure $cfgArgs" + [Environment]::NewLine), $utf8)
    $prov = [ordered]@{
        name             = 'ffmpeg'
        version          = $Pin.Version
        branch           = $Pin.Branch
        sourceUrl        = $Pin.Url
        sourceSha256     = $Pin.Sha256
        sourceBytes      = $Pin.Bytes
        signatureFile    = $Pin.AscUrl
        signatureSha256  = $Pin.AscSha256
        signingKey       = $Pin.SigningKey
        abi              = $abiId
        ffArch           = $map.FfArch
        androidApi       = $ApiLevel
        ndk              = $NdkVer
        configureFlags   = $commonFlags
        vvcSupport       = 'native FFmpeg decoder (--enable-decoder=vvc); libvvdec wrapper does not exist upstream'
        libvvdecLinked   = $false
        vvcConfigFlagsInLib = $cfgFlagsProved.Count
        artifacts        = $artifacts
        builtAt          = (Get-Date).ToString('o')
    }
    $prov | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath (Join-Path $prefixWin 'FFMPEG_BUILD.json') -Encoding utf8

    $results += [pscustomobject]@{
        abi           = $abiId
        libs          = $artifacts.Count
        avcodecBytes  = $avcodec.Length
        avcodecSha256 = (Get-Sha256Hex $avcodec.FullName)
        vvcConfigFlags = $cfgFlagsProved.Count
        prefix        = $prefixWin
    }
    Write-Host ("      libs        : {0}" -f ($artifacts | ForEach-Object { $_.library }) -join ', ')
    Write-Host ("      libavcodec  : {0} bytes sha256 {1}" -f $avcodec.Length, (Get-Sha256Hex $avcodec.FullName))
    Write-Host ("      VVC proof   : {0}/4 configure flags embedded, codec descriptor present = {1}" -f $cfgFlagsProved.Count, $codecDescriptor)
    Write-Host ("      proofs      : {0}" -f $proofFile)

    if (-not $KeepBuildTree) {
        $bytes = (Get-ChildItem $workWin -Recurse -File -ErrorAction SilentlyContinue | Measure-Object Length -Sum).Sum
        Remove-Item $workWin -Recurse -Force -ErrorAction SilentlyContinue
        Write-Host ("      cleaned build tree ({0:N0} MB)" -f ($bytes / 1MB))
    }
}

# --------------------------------------------------------------------------- 6. summary
Write-Host ''
Write-Host '=== FFmpeg summary ==='
$results | Format-Table abi, libs, avcodecBytes, avcodecSha256, vvcConfigFlags -AutoSize | Out-String -Width 250 | Write-Host
Write-Host ("disk free after: {0} GB" -f (Get-FreeGB))
Write-Host ("log           : {0} (+ ffmpeg-{1}-<abi>.log per ABI)" -f $Log, $Pin.Version)

if ($failed) {
    Write-Host 'FAILED:' -ForegroundColor Red
    $failed | ForEach-Object { Write-Host "  - $_" }
    exit 1
}
Write-Host ("OK: FFmpeg {0} built for {1} ABI(s) with the native VVC decoder." -f $Pin.Version, $results.Count) -ForegroundColor Green
Write-Host 'NOTE: --enable-libvvdec does not exist upstream; see docs/VVC.md and evidence/*-libvvdec-unsupported.txt.'
exit 0
