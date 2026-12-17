#Requires -Version 5.1
<#
.SYNOPSIS
    Builds the NDK "hello world" shared library for one or more Android ABIs.

.DESCRIPTION
    This is the toolchain smoke test for t14. It drives the NDK clang driver
    DIRECTLY (no Gradle, no CMake) so the only thing under test is the compiler
    and linker that ship inside the NDK. A second mode (-UseCMake) runs the same
    source through the NDK's CMake toolchain file with Ninja as the generator,
    because that is the chain the FFmpeg/mpv port (t19) will use.

    It never touches :app or any Kotlin source, and never writes outside
    app/port/native/build.

.PARAMETER Abi
    One or more of arm64-v8a, x86_64, armeabi-v7a, x86. Default: arm64-v8a, x86_64.

.PARAMETER ApiLevel
    Android API level for the target triple. Default: 21 (the :app minSdk).

.PARAMETER UseCMake
    Build through CMake + Ninja instead of calling clang directly.

.PARAMETER SdkRoot
    Android SDK root. Default: ANDROID_HOME, else %LOCALAPPDATA%\Android\Sdk.

.PARAMETER NdKVersion
    NDK folder name under <SdkRoot>\ndk. Default: autodetect the newest r27.x,
    else the newest installed NDK.

.EXAMPLE
    powershell -NoProfile -ExecutionPolicy Bypass -File app/port/native/build-helloworld.ps1

.EXAMPLE
    powershell -NoProfile -ExecutionPolicy Bypass -File app/port/native/build-helloworld.ps1 -UseCMake
#>
[CmdletBinding()]
param(
    [string[]] $Abi = @('arm64-v8a', 'armeabi-v7a', 'x86_64'),
    [int] $ApiLevel = 21,
    [switch] $UseCMake,
    [string] $SdkRoot,
    [string] $NdKVersion
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

$NativeRoot = $PSScriptRoot
$RepoRoot = Split-Path -Parent (Split-Path -Parent $NativeRoot)   # app/port
$JniDir = Join-Path $NativeRoot 'helloworld\jni'
$CMakeSourceDir = Join-Path $NativeRoot 'helloworld'
$Source = Join-Path $JniDir 'hello.c'
$BuildRoot = Join-Path $NativeRoot 'build\helloworld'

# Runs one native command, streams its combined output through this script's host
# and returns its exit code. Wrapped for two reasons:
#   1. $ErrorActionPreference = 'Stop' turns any stderr line from a native tool
#      (cmake/ninja/clang are chatty on stderr) into a terminating error.
#   2. Taking the command line as ONE array keeps switches such as clang's -o
#      from being parsed as parameters of this function (-o is ambiguous with
#      -OutVariable/-OutBuffer).
function Invoke-Native {
    param([string[]] $CommandLine)
    if (-not $CommandLine -or $CommandLine.Count -lt 1) { throw 'Invoke-Native: empty command line.' }
    $exe = $CommandLine[0]
    $argv = @()
    if ($CommandLine.Count -gt 1) { $argv = $CommandLine[1..($CommandLine.Count - 1)] }
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $global:LASTEXITCODE = 0
        & $exe @argv 2>&1 | ForEach-Object {
            # PowerShell wraps each stderr line in an ErrorRecord; "$_" renders the
            # text and blank lines would otherwise print as RemoteException noise.
            $text = "$_"
            if ($text -and $text.Trim()) { Write-Host "  $text" }
        }
        return $global:LASTEXITCODE
    }
    finally { $ErrorActionPreference = $prev }
}

$AbiTriple = @{
    'arm64-v8a'   = @{ Triple = 'aarch64-linux-android'; ReadElfMachine = 'AArch64' }
    'x86_64'      = @{ Triple = 'x86_64-linux-android';  ReadElfMachine = 'Advanced Micro Devices X86-64' }
    'armeabi-v7a' = @{ Triple = 'armv7a-linux-androideabi'; ReadElfMachine = 'ARM' }
    'x86'         = @{ Triple = 'i686-linux-android';    ReadElfMachine = 'Intel 80386' }
}

function Resolve-SdkRoot {
    param([string] $Explicit)
    if ($Explicit) { return $Explicit }
    if ($env:ANDROID_HOME) { return $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { return $env:ANDROID_SDK_ROOT }
    return (Join-Path $env:LOCALAPPDATA 'Android\Sdk')
}

function Resolve-Ndk {
    param([string] $Sdk, [string] $ExplicitVersion)
    $ndkDir = Join-Path $Sdk 'ndk'
    if (-not (Test-Path $ndkDir)) { throw "No NDK installed: '$ndkDir' does not exist." }
    if ($ExplicitVersion) {
        $p = Join-Path $ndkDir $ExplicitVersion
        if (-not (Test-Path $p)) { throw "Requested NDK '$ExplicitVersion' not found under '$ndkDir'." }
        return $p
    }
    $versions = @(Get-ChildItem $ndkDir -Directory | Select-Object -ExpandProperty Name)
    if ($versions.Count -eq 0) { throw "No NDK version folders under '$ndkDir'." }
    # Prefer newest r27.x (the pinned r27 line), then newest overall.
    # @() is required: indexing a scalar string with [0] returns its first character.
    $sortKey = { try { [version]($_ -replace '[^0-9.].*$','') } catch { [version]'0.0' } }
    $r27 = @($versions | Where-Object { $_ -like '27.*' } | Sort-Object -Property $sortKey -Descending)
    if ($r27.Count -gt 0) { return (Join-Path $ndkDir $r27[0]) }
    $newest = @($versions | Sort-Object -Property $sortKey -Descending)
    return (Join-Path $ndkDir $newest[0])
}

$Sdk = Resolve-SdkRoot -Explicit $SdkRoot
$Ndk = Resolve-Ndk -Sdk $Sdk -ExplicitVersion $NdKVersion
$Bin = Join-Path $Ndk 'toolchains\llvm\prebuilt\windows-x86_64\bin'
$Clang = Join-Path $Bin 'clang.exe'
$ReadElf = Join-Path $Bin 'llvm-readelf.exe'
$Nm = Join-Path $Bin 'llvm-nm.exe'

foreach ($t in @($Clang, $ReadElf, $Nm)) {
    if (-not (Test-Path $t)) { throw "Missing NDK tool: $t" }
}
if (-not (Test-Path $Source)) { throw "Missing source: $Source" }

Write-Host "NDK        : $Ndk"
Write-Host "Source     : $Source"
Write-Host "Output root: $BuildRoot"
Write-Host "Mode       : $(if ($UseCMake) { 'CMake + Ninja' } else { 'direct NDK clang' })"
Write-Host "API level  : $ApiLevel"
Write-Host ''

$results = @()
$failed = @()

foreach ($a in $Abi) {
    if (-not $AbiTriple.ContainsKey($a)) { throw "Unsupported ABI '$a'. Known: $($AbiTriple.Keys -join ', ')" }
    $triple = "$($AbiTriple[$a].Triple)$ApiLevel"
    # Keep the two modes' artifacts apart so neither overwrites the other:
    #   build/helloworld/clang/<abi>/libhello.so   (direct NDK clang driver)
    #   build/helloworld/cmake/<abi>/libhello.so   (NDK CMake toolchain + Ninja)
    $modeName = if ($UseCMake) { 'cmake' } else { 'clang' }
    $outDir = Join-Path (Join-Path $BuildRoot $modeName) $a
    New-Item -ItemType Directory -Force -Path $outDir | Out-Null
    $so = Join-Path $outDir 'libhello.so'
    if (Test-Path $so) { Remove-Item $so -Force }

    Write-Host "=== $a ($triple) [$(if ($UseCMake) { 'cmake+ninja' } else { 'clang' })] ==="

    if ($UseCMake) {
        $cmake = $null
        foreach ($cand in @(
                (Join-Path $Sdk 'cmake\3.31.6\bin\cmake.exe'),
                (Get-Command cmake.exe -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty Source)
            )) {
            if ($cand -and (Test-Path $cand)) { $cmake = $cand; break }
        }
        if (-not $cmake) { throw 'cmake.exe not found (SDK cmake;3.31.6 or PATH).' }
        $ninja = (Get-Command ninja.exe -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty Source)
        if (-not $ninja) { throw 'ninja.exe not found on PATH.' }

        $toolchain = Join-Path $Ndk 'build\cmake\android.toolchain.cmake'
        if (-not (Test-Path $toolchain)) { throw "Missing NDK CMake toolchain: $toolchain" }
        $cmakeBuild = Join-Path $outDir 'build'
        $rc = Invoke-Native @(
            $cmake, '-S', $CMakeSourceDir, '-B', $cmakeBuild, '-G', 'Ninja',
            "-DCMAKE_TOOLCHAIN_FILE=$toolchain",
            "-DANDROID_ABI=$a",
            "-DANDROID_PLATFORM=android-$ApiLevel",
            '-DCMAKE_BUILD_TYPE=Release',
            "-DCMAKE_MAKE_PROGRAM=$ninja"
        )
        if ($rc -ne 0) { $failed += "$a (cmake configure, exit $rc)"; continue }
        $rc = Invoke-Native @($cmake, '--build', $cmakeBuild)
        if ($rc -ne 0) { $failed += "$a (cmake build, exit $rc)"; continue }
        $built = Get-ChildItem $cmakeBuild -Recurse -Filter 'libhello.so' -File | Select-Object -First 1
        if (-not $built) { $failed += "$a (cmake produced no libhello.so)"; continue }
        Copy-Item $built.FullName $so -Force
    }
    else {
        $rc = Invoke-Native @($Clang, "--target=$triple", '-shared', '-fPIC', '-O2', '-o', $so, $Source)
        if ($rc -ne 0) { $failed += "$a (clang exit $rc)"; continue }
    }

    if (-not (Test-Path $so)) { $failed += "$a (.so missing after build)"; continue }

    $header = & $ReadElf -h $so 2>&1
    $machine = ($header | Select-String -Pattern '^\s*Machine:\s*(.+)$' | Select-Object -First 1)
    $machineText = if ($machine) { $machine.Matches[0].Groups[1].Value.Trim() } else { '<no Machine line>' }
    $dyn = (& $Nm -D --defined-only $so 2>&1) -join ' '
    $hasEntry = $dyn -match 'hello_world_add'
    $sizeBytes = (Get-Item $so).Length
    $sha = (Get-FileHash $so -Algorithm SHA256).Hash

    [pscustomobject]@{
        Mode          = $modeName
        Abi           = $a
        Triple        = $triple
        SoPath        = $so
        Bytes         = $sizeBytes
        Sha256        = $sha
        ElfMachine    = $machineText
        ExportsSymbol = $hasEntry
    } | ForEach-Object { $script:results += $_ }

    Write-Host ("  .so      : {0} ({1} bytes)" -f $so, $sizeBytes)
    Write-Host ("  sha256   : {0}" -f $sha)
    Write-Host ("  Machine  : {0}" -f $machineText)
    Write-Host ("  exports  : {0}" -f ($dyn -replace '\s+', ' '))
    Write-Host ''

    $expected = $AbiTriple[$a].ReadElfMachine
    if ($machineText -notlike "*$expected*") {
        $failed += "$a (ELF Machine '$machineText' does not match expected '$expected')"
    }
}

Write-Host '=== summary ==='
$results | Format-Table Mode, Abi, Triple, Bytes, ElfMachine, ExportsSymbol -AutoSize | Out-String -Width 200 | Write-Host

if ($failed) {
    Write-Host 'FAILED:'
    $failed | ForEach-Object { Write-Host "  - $_" }
    exit 1
}
Write-Host ('OK: {0} ABI(s) built and verified.' -f $results.Count)
exit 0
