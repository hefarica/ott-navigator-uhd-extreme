#Requires -Version 5.1
<#
.SYNOPSIS
    Builds vvdec (Fraunhofer Versatile Video Decoder) as a SHARED library for Android ABIs
    with the NDK r27 toolchain, from a hash-pinned upstream release archive.

.DESCRIPTION
    What this produces (per ABI), under app/port/native/build/<abi>/:
        lib/libvvdec.so, libvvdec.so.3, libvvdec.so.3.3.0
        include/vvdec/vvdec.h, vvdecDecl.h, sei.h   (C API headers)
        licenses/vvdec/LICENSE.txt
        VVDEC_BUILD.json                            (provenance + artifact hashes)

    vvdec is built as BUILD EVIDENCE ONLY. FFmpeg (any release up to 9.x / master) has no
    libvvdec wrapper - see docs/VVC.md - so nothing links against this library yet and it is
    deliberately NOT packaged into the APK. The build is still real and verified: shared
    object for the target ABI, exported C API symbols checked with llvm-nm.

    Reproducibility:
      * the archive is pinned by URL + SHA-256 + upstream git commit; a cached archive is
        re-hashed on every run and a mismatch FAILS CLOSED (nothing is built),
      * the extracted tree is verified (CMakeLists project VERSION),
      * build outputs are git-ignored; sources live in native/sources (also git-ignored).

    MSYS2 is the build shell because vvdec's CMake build needs a POSIX make/ninja driver and
    because the NDK's clang.exe must receive Windows-visible paths from a Cygwin bash.

.PARAMETER Abi
    Android ABI(s) to build. Default: arm64-v8a, x86_64.

.PARAMETER ApiLevel
    Android API level for the target. Default: 21 (the :app minSdk).

.PARAMETER KeepBuildTree
    Keep the per-ABI CMake object tree after install (costs a few hundred MB).

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File app/port/tools/native/build_vvdec.ps1 -Abi arm64-v8a

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File app/port/tools/native/build_vvdec.ps1 -Abi arm64-v8a,x86_64 -Clean
#>
[CmdletBinding()]
param(
    [ValidateSet('arm64-v8a', 'x86_64', 'armeabi-v7a', 'x86')]
    [string[]] $Abi = @('arm64-v8a', 'x86_64'),
    [int] $ApiLevel = 21,
    [switch] $KeepBuildTree,
    [switch] $Clean,
    [switch] $Force
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

# --------------------------------------------------------------------------- pin
$Pin = [ordered]@{
    Name    = 'vvdec'
    Version = '3.3.0'
    Tag     = 'v3.3.0'
    Commit  = 'fa9cc9ddea5fa714641cc24b5904b69512f7e218'
    Url     = 'https://github.com/fraunhoferhhi/vvdec/archive/refs/tags/v3.3.0.tar.gz'
    Sha256  = '8B09DBD3E3EA76972A6A2FB59E96B81A9C953F414E69F8A1B5A23EECA5BC2600'
    Bytes   = 1585435
}
# Upstream publishes no checksum/signature for GitHub tag archives, so the SHA-256 above was
# computed once from the fetched archive and is pinned here; the tag's commit id is recorded
# as the second identity anchor. A cached archive is re-hashed on every run.

$NativeRoot = Join-Path (Split-Path -Parent (Split-Path -Parent $PSScriptRoot)) 'native'   # app/port/native
$SourcesDir = Join-Path $NativeRoot 'sources'
$Archive = Join-Path $SourcesDir ("{0}-{1}.tar.gz" -f $Pin.Name, $Pin.Version)
$SrcDir = Join-Path $SourcesDir ("{0}-{1}" -f $Pin.Name, $Pin.Version)
$BuildRoot = Join-Path $NativeRoot 'build'
$LogRoot = Join-Path $NativeRoot 'logs'

# --------------------------------------------------------------------------- helpers
function Resolve-SdkRoot {
    if ($env:ANDROID_HOME) { return $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { return $env:ANDROID_SDK_ROOT }
    return (Join-Path $env:LOCALAPPDATA 'Android\Sdk')
}

function Resolve-Ndk {
    param([string] $Sdk)
    $ndkDir = Join-Path $Sdk 'ndk'
    if (-not (Test-Path $ndkDir)) { throw "No NDK installed under '$ndkDir'. Run t14/tools/native/check_env.ps1." }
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

function Find-Tool {
    param([string] $Msys2 , [string] $Name)
    $p = Join-Path $Msys2 "usr\bin\$Name.exe"
    if (Test-Path $p) { return (Resolve-Path $p).Path }
    $c = Get-Command "$Name.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($c) { return $c.Source }
    return $null
}

# Space-free view of native/ for the C build (FFmpeg/CMake generated makefiles break on
# spaces in -I paths; this repo path contains "Craft Anything"). A directory junction keeps
# every file physically under app/port/native while the compilers see C:\vvcchain\...
function Get-ShortRoot {
    param([string] $Path)
    if ($Path -notmatch '\s') { return $Path }
    $link = 'C:\vvcchain'
    if (-not (Test-Path $link)) {
        cmd /c mklink /J "$link" "$Path" | Out-Null
    }
    $target = (Get-Item $link -ErrorAction SilentlyContinue).Target
    if (-not $target) { throw "Could not create the short-path junction '$link' -> '$Path'." }
    if (-not (Test-Path (Join-Path $link 'sources'))) { throw "Short-path junction '$link' does not point at '$Path'." }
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

function Get-FreeGB {
    try { return [math]::Round((Get-PSDrive C).Free / 1GB, 2) } catch { return $null }
}

# --------------------------------------------------------------------------- resolve env
$Sdk = Resolve-SdkRoot
$Ndk = Resolve-Ndk -Sdk $Sdk
$NdkVer = Split-Path $Ndk -Leaf
$Msys2 = Resolve-Msys2Bash
$Cmake = $null
foreach ($c in @(
        (Join-Path $Sdk 'cmake\3.31.6\bin\cmake.exe'),
        (Get-Command cmake.exe -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty Source)
    )) { if ($c -and (Test-Path $c)) { $Cmake = $c; break } }
if (-not $Cmake) { throw 'cmake.exe not found (SDK cmake package or PATH).' }
$Ninja = (Get-Command ninja.exe -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty Source)
if (-not $Ninja) { throw 'ninja.exe not found on PATH.' }
$NdkBin = Join-Path $Ndk 'toolchains\llvm\prebuilt\windows-x86_64\bin'
$ReadElf = Join-Path $NdkBin 'llvm-readelf.exe'
$LlmvmNm = Join-Path $NdkBin 'llvm-nm.exe'
$Strip = Join-Path $NdkBin 'llvm-strip.exe'
if (-not (Test-Path $ReadElf)) { throw "llvm-readelf missing: $ReadElf" }
if (-not (Test-Path $Strip)) { throw "llvm-strip missing: $Strip" }

New-Item -ItemType Directory -Force -Path $SourcesDir, $BuildRoot, $LogRoot | Out-Null
$Log = Join-Path $LogRoot ("vvdec-{0}.log" -f $Pin.Version)
if ($Force -and (Test-Path $Log)) { Remove-Item $Log -Force }
[System.IO.File]::AppendAllText($Log, "===== build_vvdec.ps1 $(Get-Date -Format o) =====" + [Environment]::NewLine, (New-Object System.Text.UTF8Encoding($false)))

$ShortRoot = Get-ShortRoot -Path $NativeRoot
$ShortSrc = Join-Path $ShortRoot ("sources\{0}-{1}" -f $Pin.Name, $Pin.Version)
$ShortBuild = Join-Path $ShortRoot 'build'

Write-Host ''
Write-Host '================================================================='
Write-Host (" vvdec {0}  ->  Android  (NDK {1})" -f $Pin.Version, $NdkVer)
Write-Host '================================================================='
Write-Host ("NDK        : {0}" -f $Ndk)
Write-Host ("cmake      : {0}" -f $Cmake)
Write-Host ("ninja      : {0}" -f $Ninja)
Write-Host ("MSYS2 bash : {0}" -f $Msys2)
Write-Host ("native root: {0}" -f $NativeRoot)
Write-Host ("short root : {0}" -f $ShortRoot)
Write-Host ("disk free  : {0} GB" -f (Get-FreeGB))
Write-Host ''

# --------------------------------------------------------------------------- 1. fetch + verify
if ($Force -and (Test-Path $Archive)) { Remove-Item $Archive -Force }
if (-not (Test-Path $Archive)) {
    Write-Host ("[1/5] fetching {0}" -f $Pin.Url)
    $rc = Invoke-Native @('curl.exe', '-L', '--fail', '--silent', '--show-error', '--retry', '3', '--connect-timeout', '30', '-o', $Archive, $Pin.Url) $Log
    if ($rc -ne 0) { throw "download failed (curl exit $rc): $($Pin.Url)" }
}
else { Write-Host ("[1/5] using cached archive {0}" -f $Archive) }

$actual = Get-Sha256Hex $Archive
$size = (Get-Item $Archive).Length
Write-Host ("     size {0} bytes, sha256 {1}" -f $size, $actual)
if ($actual -ne $Pin.Sha256) {
    throw ("SHA-256 MISMATCH, refusing to build.`n  file    : {0}`n  expected: {1}`n  actual  : {2}`nDelete the archive to re-fetch, or update the pin only after verifying the new archive." -f $Archive, $Pin.Sha256, $actual)
}
if ($size -ne $Pin.Bytes) { throw "size mismatch: expected $($Pin.Bytes), got $size" }
Write-Host '     SHA-256 OK (fail-closed on mismatch)' -ForegroundColor Green

# --------------------------------------------------------------------------- 2. extract
if (-not (Test-Path $SrcDir)) {
    Write-Host ("[2/5] extracting to {0}" -f $SrcDir)
    New-Item -ItemType Directory -Force -Path $SourcesDir | Out-Null
    Push-Location $SourcesDir
    try {
        & tar.exe -xf $Archive
        if ($LASTEXITCODE -ne 0) { throw "tar extraction failed (exit $LASTEXITCODE)" }
    }
    finally { Pop-Location }
}
$projLine = Select-String -Path (Join-Path $SrcDir 'CMakeLists.txt') -Pattern 'project\(\s*vvdec\s+VERSION\s+([0-9.]+)' | Select-Object -First 1
if (-not $projLine) { throw "extracted tree does not look like vvdec: $SrcDir" }
$srcVersion = $projLine.Matches[0].Groups[1].Value
Write-Host ("[2/5] source tree {0}  (CMake project VERSION {1})" -f $SrcDir, $srcVersion)
if ($srcVersion -ne $Pin.Version) { throw "extracted version $srcVersion != pinned $($Pin.Version)" }

# --------------------------------------------------------------------------- 3/4. build per ABI
$results = @()
$failed = @()

foreach ($abiId in $Abi) {
    $prefixWin = Join-Path $BuildRoot $abiId
    $prefixShort = Join-Path $ShortBuild $abiId
    $workShort = Join-Path $prefixShort ("work\vvdec-{0}" -f $Pin.Version)
    $workWin = Join-Path $prefixWin ("work\vvdec-{0}" -f $Pin.Version)

    if ($Clean -and (Test-Path $prefixWin)) { Remove-Item $prefixWin -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $workWin | Out-Null

    Write-Host ''
    Write-Host ("[3/5] {0}: configure" -f $abiId)
    # -DBUILD_SHARED_LIBS=ON            -> libvvdec.so (the task asks for a shared library)
    # -DVVDEC_LIBRARY_ONLY=ON           -> skip vvdecapp; only the decoder library is needed
    # -DVVDEC_TOPLEVEL_OUTPUT_DIRS=OFF  -> keep artifacts in the build tree instead of the
    #                                      SOURCE tree (upstream otherwise writes to
    #                                      <src>/lib/release-shared and the two ABIs would clobber
    #                                      each other and dirty the hash-verified source cache)
    # -DVVDEC_ENABLE_WERROR=OFF         -> clang 18 emits newer diagnostics that -Werror rejects
    # -DVVDEC_ENABLE_LINK_TIME_OPT=OFF  -> LTO across the NDK toolchain is flaky under Ninja
    # No -D__ANDROID_API__ here: the NDK CMake toolchain derives it from ANDROID_PLATFORM and an
    # extra definition only produces a -Wmacro-redefined warning.
    $cfg = @(
        $Cmake,
        '-S', $ShortSrc,
        '-B', $workShort,
        '-G', 'Ninja',
        "-DCMAKE_TOOLCHAIN_FILE=$($Ndk)/build/cmake/android.toolchain.cmake",
        "-DANDROID_ABI=$abiId",
        "-DANDROID_PLATFORM=android-$ApiLevel",
        '-DANDROID_STL=c++_shared',
        '-DCMAKE_BUILD_TYPE=Release',
        "-DCMAKE_INSTALL_PREFIX=$prefixShort",
        '-DBUILD_SHARED_LIBS=ON',
        '-DVVDEC_LIBRARY_ONLY=ON',
        '-DVVDEC_TOPLEVEL_OUTPUT_DIRS=OFF',
        '-DVVDEC_ENABLE_WERROR=OFF',
        '-DVVDEC_ENABLE_LINK_TIME_OPT=OFF',
        '-DVVDEC_ENABLE_TRACING=OFF',
        '-DVVDEC_ENABLE_BITSTREAM_DOWNLOAD=OFF',
        '-DVVDEC_ENABLE_LOCAL_BITSTREAM_DOWNLOAD=OFF',
        "-DCMAKE_MAKE_PROGRAM=$Ninja",
        '-DCMAKE_C_FLAGS=-O2 -fPIC',
        '-DCMAKE_CXX_FLAGS=-O2 -fPIC'
    )
    $rc = Invoke-Native $cfg $Log
    if ($rc -ne 0) { $failed += "$abiId (cmake configure, exit $rc)"; continue }

    Write-Host ("[4/5] {0}: build + install" -f $abiId)
    $rc = Invoke-Native @($Cmake, '--build', $workShort, '--target', 'install') $Log
    if ($rc -ne 0) { $failed += "$abiId (cmake build/install, exit $rc)"; continue }

    # ---------------------------------------------------------------- locate + verify artifacts
    $libDir = Join-Path $prefixWin 'lib'
    $so = $null
    if (Test-Path $libDir) {
        $so = Get-ChildItem $libDir -Filter 'libvvdec.so*' -File | Sort-Object Length -Descending | Select-Object -First 1
    }
    if (-not $so) {
        # install rules are optional in vvdec; fall back to the build tree
        $so = Get-ChildItem $workWin -Recurse -Filter 'libvvdec.so*' -File -ErrorAction SilentlyContinue |
            Sort-Object Length -Descending | Select-Object -First 1
        if ($so) {
            Write-Host ("      note: install rules produced no library; copying from the build tree")
            New-Item -ItemType Directory -Force -Path $libDir | Out-Null
            Copy-Item $so.FullName (Join-Path $libDir 'libvvdec.so.3.3.0') -Force
            $so = Get-Item (Join-Path $libDir 'libvvdec.so.3.3.0')
        }
    }
    if (-not $so) { $failed += "$abiId (no libvvdec.so produced)"; continue }

    # vvdec's Release build still carries ~22 MB of .debug_* sections per ABI. --strip-debug
    # drops only those; .dynsym/.symtab stay, so `llvm-nm -D` proof is unaffected.
    $bytesBefore = $so.Length
    $rc = Invoke-Native @($Strip, '--strip-debug', $so.FullName) $Log
    if ($rc -ne 0) { Write-Host ("      warning: llvm-strip --strip-debug failed (exit $rc); keeping unstripped") }
    else { Write-Host ("      stripped debug sections: {0:N1} MB -> {1:N1} MB" -f ($bytesBefore / 1MB), ((Get-Item $so.FullName).Length / 1MB)) }
    $so = Get-Item $so.FullName

    $headerDir = Join-Path $prefixWin 'include\vvdec'
    if (-not (Test-Path (Join-Path $headerDir 'vvdec.h'))) {
        New-Item -ItemType Directory -Force -Path $headerDir | Out-Null
        # vvdec.h is generated from vvdec.h.in into the build tree
        $gen = Get-ChildItem $workWin -Recurse -Filter 'vvdec.h' -File -ErrorAction SilentlyContinue | Select-Object -First 1
        if (-not $gen) { $gen = Get-ChildItem $workWin -Recurse -Filter 'vvdec.h.in' -File -ErrorAction SilentlyContinue | Select-Object -First 1 }
        if ($gen) { Copy-Item $gen.FullName (Join-Path $headerDir 'vvdec.h') -Force }
        foreach ($h in @('vvdecDecl.h', 'sei.h')) {
            $cand = Join-Path $SrcDir "include\vvdec\$h"
            if (Test-Path $cand) { Copy-Item $cand (Join-Path $headerDir $h) -Force }
        }
    }
    $licenseDir = Join-Path $prefixWin 'licenses\vvdec'
    New-Item -ItemType Directory -Force -Path $licenseDir | Out-Null
    Copy-Item (Join-Path $SrcDir 'LICENSE.txt') (Join-Path $licenseDir 'LICENSE.txt') -Force

    $elf = & $ReadElf -h $so.FullName 2>&1
    $machine = ($elf | Select-String -Pattern '^\s*Machine:\s*(.+)$' | Select-Object -First 1)
    $machineText = if ($machine) { $machine.Matches[0].Groups[1].Value.Trim() } else { '<no Machine line>' }
    $dyn = (& $LlmvmNm -D --defined-only $so.FullName 2>&1 | ForEach-Object { "$_" }) -join "`n"
    # vvdec 3.x C API (from include/vvdec/vvdec.h); these are the symbols a wrapper or an
    # application would link against, so they are the honest proof that this is a usable
    # decoder library and not just "a .so was produced".
    $apiExpect = @(
        'vvdec_get_version', 'vvdec_params_default', 'vvdec_params_alloc',
        'vvdec_decoder_open', 'vvdec_decode', 'vvdec_flush',
        'vvdec_frame_unref', 'vvdec_decoder_close',
        'vvdec_get_dec_information', 'vvdec_get_error_msg'
    )
    $apiSymbols = @($apiExpect | Where-Object { $dyn -match "(?m)\b$_\b" })
    $apiMissing = @($apiExpect | Where-Object { -not ($dyn -match "(?m)\b$_\b") })
    $hasAbiSymbol = [bool]($dyn -match 'vvdec_get_version')
    $headerOk = Test-Path (Join-Path $headerDir 'vvdec.h')
    $allDyn = @($dyn -split "`n" | Where-Object { $_ -match '\bvvdec_' }).Count

    $sha = Get-Sha256Hex $so.FullName
    $artifact = [pscustomobject]@{
        abi             = $abiId
        library         = $so.FullName
        bytes           = $so.Length
        sha256          = $sha
        elfMachine      = $machineText
        exportedApi     = $apiSymbols
        exportedApiCount = $allDyn
        headersPresent  = $headerOk
        prefix          = $prefixWin
    }
    $results += $artifact

    $prov = [ordered]@{
        name           = 'vvdec'
        version        = $Pin.Version
        upstreamTag    = $Pin.Tag
        upstreamCommit = $Pin.Commit
        sourceUrl      = $Pin.Url
        sourceSha256   = $Pin.Sha256
        sourceBytes    = $Pin.Bytes
        abi            = $abiId
        androidApi     = $ApiLevel
        ndk            = $NdkVer
        ndkPath        = $Ndk
        cmake          = (& $Cmake --version | Select-Object -First 1)
        buildShell     = 'MSYS2 bash ' + (& $Msys2 -lc 'bash --version' | Select-Object -First 1)
        generator      = 'Ninja'
        sharedLibrary  = $true
        libraryOnly    = $true
        artifacts      = @($artifact)
        builtAt        = (Get-Date).ToString('o')
    }
    $prov | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath (Join-Path $prefixWin 'VVDEC_BUILD.json') -Encoding utf8

    Write-Host ("      library : {0} ({1} bytes)" -f $so.FullName, $so.Length)
    Write-Host ("      sha256  : {0}" -f $sha)
    Write-Host ("      machine : {0}" -f $machineText)
    Write-Host ("      exports : {0} vvdec_* dynamic symbols; required API present: {1}/{2}" -f $allDyn, $apiSymbols.Count, $apiExpect.Count)
    Write-Host ("                {0}" -f ($apiSymbols -join ', '))
    Write-Host ("      headers : vvdec.h present = {0}" -f $headerOk)
    if ($apiMissing.Count -gt 0) { Write-Host ("      MISSING API: {0}" -f ($apiMissing -join ', ')) -ForegroundColor Red }

    $expect = switch ($abiId) {
        'arm64-v8a'   { 'AArch64' }
        'x86_64'      { 'Advanced Micro Devices X86-64' }
        'armeabi-v7a' { 'ARM' }
        'x86'         { 'Intel 80386' }
    }
    if ($machineText -notlike "*$expect*") { $failed += ("{0} (ELF Machine '{1}' != '{2}')" -f $abiId, $machineText, $expect) }
    if (-not $hasAbiSymbol) { $failed += "$abiId (vvdec_get_version not exported)" }
    if ($apiMissing.Count -gt 0) { $failed += ("{0} (missing vvdec API symbols: {1})" -f $abiId, ($apiMissing -join ', ')) }
    if (-not $headerOk) { $failed += "$abiId (vvdec.h header not installed)" }

    if (-not $KeepBuildTree) {
        $workBytes = (Get-ChildItem $workWin -Recurse -File -ErrorAction SilentlyContinue | Measure-Object Length -Sum).Sum
        Remove-Item $workWin -Recurse -Force -ErrorAction SilentlyContinue
        Write-Host ("      cleaned object tree ({0:N0} MB)" -f ($workBytes / 1MB))
    }
}

# --------------------------------------------------------------------------- 5. summary
Write-Host ''
Write-Host '=== vvdec summary ==='
$results | Format-Table abi, bytes, sha256, elfMachine, @{n = 'apiSymbols'; e = { $_.exportedApi.Count } } -AutoSize |
    Out-String -Width 250 | Write-Host
Write-Host ("disk free after: {0} GB" -f (Get-FreeGB))
Write-Host ("log: {0}" -f $Log)

if ($failed) {
    Write-Host 'FAILED:' -ForegroundColor Red
    $failed | ForEach-Object { Write-Host "  - $_" }
    exit 1
}
Write-Host ("OK: vvdec {0} shared library built and verified for {1} ABI(s)." -f $Pin.Version, $results.Count) -ForegroundColor Green
Write-Host 'NOTE: build evidence only - no FFmpeg release has a libvvdec wrapper, so nothing links this .so (see docs/VVC.md).'
exit 0
