#requires -Version 5.1
<#
.SYNOPSIS
Guarda la APK exacta del piloto validado y conserva los retornos anteriores.
.EXAMPLE
.\scripts\Guardar-ApkValidada.ps1 -Revision 31 -Apk C:\Lab\edge31.apk -Evidence .\docs\evidence\live-edge-31-2026-12-13.json
.NOTES
Ejecutar en Windows con el informe guardado en HEAD y la etiqueta local disponible.
La evidencia puede pertenecer a un commit documental posterior al del codigo.
Esta operacion es local. No compila, no instala y no consulta el televisor.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][ValidateNotNullOrEmpty()][string]$Apk,
    [Parameter(Mandatory = $true)][ValidateNotNullOrEmpty()][string]$Evidence,
    [Parameter(Mandatory = $true)][ValidateRange(1, 2147483647)][int]$Revision,
    [string]$Destination,
    [string]$BuildToolsDir = "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0"
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Get-RepositoryValue([string[]]$Arguments) {
    $lines = @(git -C $root @Arguments)
    if ($LASTEXITCODE -ne 0 -or $lines.Count -ne 1) {
        throw 'No se pudo verificar el repositorio, la etiqueta o la evidencia local.'
    }
    return $lines[0].Trim()
}

function Get-FileDigest([string]$Path) {
    return (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash
}

function Assert-Number($Value, [long]$Minimum = 0) {
    if (($Value -isnot [int] -and $Value -isnot [long]) -or $Value -lt $Minimum) {
        throw 'Falta un contador entero valido en el informe.'
    }
}

function Assert-Binary([string]$Path, [string]$Digest, [long]$Bytes) {
    $item = Get-Item -LiteralPath $Path -Force
    if ($item.PSIsContainer -or ($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -or
        $item.Length -ne $Bytes -or (Get-FileDigest $Path) -ne $Digest) {
        throw "Tamano o SHA-256 incorrecto. Se conserva el archivo existente en $Path"
    }
}

function New-VerifiedCopy([string]$From, [string]$Directory, [string]$Digest, [long]$Bytes) {
    $tmp = Join-Path $Directory ('.cristal-' + [guid]::NewGuid().ToString('N') + '.apk')
    [IO.File]::Copy($From, $tmp, $false)
    try {
        Assert-Binary $tmp $Digest $Bytes
        return $tmp
    } catch {
        [IO.File]::Delete($tmp)
        throw
    }
}

function Get-DownloadPath {
    $key = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Explorer\User Shell Folders'
    $name = '{374DE290-123F-4565-9164-39C4925E467B}'
    $registered = Get-ItemPropertyValue -LiteralPath $key -Name $name -ErrorAction SilentlyContinue
    if (-not [string]::IsNullOrWhiteSpace($registered)) {
        return [Environment]::ExpandEnvironmentVariables($registered)
    }
    return Join-Path $env:USERPROFILE 'Downloads'
}

# Read only an evidence file committed in this checkout. A tag alone authenticates
# the source tree, not the bytes of an independently rebuilt debug package.
$root = Split-Path -Parent $PSScriptRoot
$report = Get-Item -LiteralPath $Evidence
$inputFile = Get-Item -LiteralPath $Apk
$expectedDir = [IO.Path]::GetFullPath((Join-Path $root 'docs\evidence'))
if ($report.PSIsContainer -or $report.DirectoryName -ne $expectedDir -or
    $report.Name -notmatch '^[a-zA-Z0-9._-]+\.json$' -or $report.Length -gt 4194304 -or
    ($report.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
    throw 'Use un informe JSON del repositorio en docs\evidence.'
}
$relative = 'docs/evidence/' + $report.Name
$blob = Get-RepositoryValue @('rev-parse', '--verify', "HEAD:$relative")
$guard = [IO.File]::Open($report.FullName, 'Open', 'Read', 'Read')
try {
    if ((Get-RepositoryValue @('hash-object', "--path=$relative", '--', $report.FullName)) -cne $blob) {
        throw 'El informe local no coincide con HEAD.'
    }
    $ev = [IO.File]::ReadAllText($report.FullName, [Text.Encoding]::UTF8) | ConvertFrom-Json
} finally {
    $guard.Dispose()
}
$date = [datetime]::ParseExact($ev.date, 'yyyy-MM-dd', [Globalization.CultureInfo]::InvariantCulture)
$suffix = $date.ToString('yyyyMMdd', [Globalization.CultureInfo]::InvariantCulture)
$tag = "xiaomi-retorno-$Revision-$suffix"
if ($ev.source.tag -cne $tag -or $ev.ev_id -cne "CRISTAL-XIAOMI-RETORNO-$Revision-$suffix" -or
    $ev.source.commit -cnotmatch '^[a-f0-9]{40}$' -or $ev.source.app_tree -cnotmatch '^[a-f0-9]{40}$') {
    throw 'Revision, fecha o identificadores de la evidencia incorrectos.'
}
$commit = Get-RepositoryValue @('rev-parse', '--verify', "refs/tags/$tag^{commit}")
$tree = Get-RepositoryValue @('rev-parse', '--verify', ($commit + ':app'))
if ($ev.source.commit -cne $commit -or $ev.source.app_tree -cne $tree) {
    throw 'El commit o el arbol de app no coincide con la etiqueta de retorno.'
}
$installed = $ev.installed
Assert-Number $installed.bytes 1
if ($installed.variant -cne 'baseDebug' -or $installed.abi -cne 'armeabi-v7a' -or
    $installed.device -cne 'MiTV-AFMU1' -or $installed.sha256 -notmatch '^[0-9A-Fa-f]{64}$' -or
    $installed.same_signing_certificate -isnot [bool] -or !$installed.same_signing_certificate) {
    throw 'El informe no corresponde al piloto firmado de Xiaomi baseDebug armeabi-v7a.'
}
$sha = $installed.sha256.ToUpperInvariant()
$size = [long]$installed.bytes
if ($Revision -eq 31 -and ($size -ne 13602997 -or
    $sha -cne 'E8BA1AA8B986FE7D8BCAC88D8255546DA7599F25E82FBB9463D80D4E94AAC949' -or
    $commit -cne '85e7b04299c8f61d496e3edd59a48af9059bd537')) {
    throw 'El retorno historico 31 tiene identidad fija.'
}

$tests = $ev.local_test
foreach ($n in @($tests.exit, $tests.total, $tests.passed, $tests.skipped, $tests.failed)) {
    Assert-Number $n
}
if ($tests.exit -ne 0 -or $tests.failed -ne 0 -or $tests.passed -lt 1 -or
    $tests.total -ne ($tests.passed + $tests.skipped) -or
    $tests.tasks -cnotcontains ':app:testBaseDebugUnitTest' -or
    $tests.tasks -cnotcontains ':app:assembleBaseDebug') {
    throw 'Resultados de compilacion y pruebas incompletos o fallidos.'
}
$live = $ev.live
Assert-Number $live.first_frame_ms 1
Assert-Number $live.last_stats_before_zap.buffer_ms 1
if ($live.last_stats_before_zap.player_state -cne 'PLAYING' -or
    $live.video -notmatch '^video/.+' -or $live.audio -notmatch '^audio/.+' -or
    $live.progress -isnot [array] -or $live.progress.Count -lt 2) {
    throw 'Falta evidencia de reproduccion en vivo con audio y video.'
}
$previous = $null
foreach ($point in $live.progress) {
    foreach ($v in @($point.position_ms, $point.video_frames, $point.audio_frames)) { Assert-Number $v }
    if ($null -ne $previous -and ($point.position_ms -le $previous.position_ms -or
        $point.video_frames -le $previous.video_frames -or $point.audio_frames -le $previous.audio_frames)) {
        throw 'Las muestras de posicion, imagen y audio deben avanzar.'
    }
    $previous = $point
}

Assert-Binary $inputFile.FullName $sha $size
$tools = (Get-Item -LiteralPath $BuildToolsDir).FullName
$signer = Join-Path $tools 'apksigner.bat'
$aapt = Join-Path $tools 'aapt.exe'
$cert = '1935b44070faa3a59386ebe3c83aeedf5b834d4b0bd4bed0c256439adc08faf2'
$signatures = @(& $signer verify --print-certs $inputFile.FullName)
if ($LASTEXITCODE -ne 0) { throw 'Firma APK invalida.' }
$digests = @($signatures -match '^Signer #\d+ certificate SHA-256 digest:')
if ($digests.Count -ne 1 -or $digests[0].Trim() -ne "Signer #1 certificate SHA-256 digest: $cert") {
    throw 'El certificado de firma no es el esperado.'
}
$badging = @(& $aapt dump badging $inputFile.FullName)
if ($LASTEXITCODE -ne 0 -or !($badging -cmatch "^package: name='com\.hfrc\.ottnavigator\.uhdextreme' ") -or
    !($badging -cmatch "^native-code:\s+'armeabi-v7a'\s*$") -or !($badging -cmatch '^application-debuggable\s*$')) {
    throw 'Identidad de paquete, variante debug o ABI incompatible.'
}

if ([string]::IsNullOrWhiteSpace($Destination)) { $Destination = Get-DownloadPath }
$folder = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Destination)
[void][IO.Directory]::CreateDirectory($folder)
$named = Join-Path $folder "OTT-UHD-Cristal-$Revision-Retorno-Xiaomi.apk"
$aliasPath = Join-Path $folder 'OTT-UHD-Cristal-Xiaomi.apk'

# A previously validated alias may advance only to a higher revision.
# The legacy 29 predates the JSON format. No guessed identity from a filename.
function Find-PreviousRevision([string]$Digest) {
    if ($Digest -eq 'C696140F63B3C116DAF94F43954DAFDA42ADE7119DCF1002696AD8FE180DA0BE') {
        return 29
    }
    $reports = @(git -C $root ls-tree -r --name-only HEAD -- docs/evidence)
    if ($LASTEXITCODE -ne 0) { return 0 }
    foreach ($file in $reports) {
        if ($file -notmatch '^docs/evidence/live-edge-[0-9]+-[0-9-]+\.json$') { continue }
        $old = @(git -C $root show "HEAD:$file")
        if ($LASTEXITCODE -ne 0) { continue }
        try {
            $entry = ($old -join [Environment]::NewLine) | ConvertFrom-Json
            if ($entry.installed.sha256 -eq $Digest -and
                $entry.source.tag -cmatch '^xiaomi-retorno-([0-9]+)-[0-9]{8}$') {
                return [int]$Matches[1]
            }
        } catch { continue }
    }
    return 0
}

function Save-NumberedCopy([string]$From, [string]$To, [string]$Digest, [long]$Bytes) {
    if (![IO.File]::Exists($To)) {
        $snapshot = New-VerifiedCopy $From $folder $Digest $Bytes
        try {
            # On the same volume, Move atomically publishes without overwriting.
            [IO.File]::Move($snapshot, $To)
        } finally {
            if ([IO.File]::Exists($snapshot)) { [IO.File]::Delete($snapshot) }
        }
    }
    Assert-Binary $To $Digest $Bytes
}

function Update-DownloadAlias {
    if (!(Test-Path -LiteralPath $aliasPath)) {
        Save-NumberedCopy $named $aliasPath $sha $size
        return 'creado'
    }
    $existing = Get-Item -LiteralPath $aliasPath -Force
    if ($existing.PSIsContainer -or ($existing.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
        return 'conservado: destino no regular'
    }
    $before = Get-FileDigest $aliasPath
    if ($before -eq $sha) {
        Assert-Binary $aliasPath $sha $size
        return 'verificado'
    }
    $oldNumber = Find-PreviousRevision $before
    if ($oldNumber -le 0 -or $oldNumber -ge $Revision) {
        return 'conservado: archivo ajeno, desconocido o posterior'
    }
    $previousPath = Join-Path $folder "OTT-UHD-Cristal-$oldNumber-Retorno-Xiaomi.apk"
    Save-NumberedCopy $aliasPath $previousPath $before $existing.Length
    $newAlias = New-VerifiedCopy $named $folder $sha $size
    $safety = Join-Path $folder ('.cristal-' + [guid]::NewGuid().ToString('N') + '.bak')
    try {
        Assert-Binary $aliasPath $before $existing.Length
        # Replace keeps the displaced file until both sides are verified.
        [IO.File]::Replace($newAlias, $aliasPath, $safety)
        if ((Get-FileDigest $safety) -ne $before) {
            if ((Get-FileDigest $aliasPath) -eq $sha) {
                [IO.File]::Replace($safety, $aliasPath, $null)
                throw 'El alias cambio mientras se guardaba. Se restauro el contenido concurrente.'
            }
            throw "Cambio concurrente del alias. Se conserva la copia de seguridad en $safety"
        }
        Assert-Binary $aliasPath $sha $size
        Assert-Binary $previousPath $before $existing.Length
        [IO.File]::Delete($safety)
        return "actualizado desde $oldNumber"
    } finally {
        if ([IO.File]::Exists($newAlias)) { [IO.File]::Delete($newAlias) }
    }
}

# Serialize this script across processes. CreateNew never takes an existing file.
$lockPath = Join-Path $folder '.ott-uhd-cristal-backup.lock'
$lock = [IO.FileStream]::new($lockPath, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write,
    [IO.FileShare]::None, 4096, [IO.FileOptions]::DeleteOnClose)
try {
    Save-NumberedCopy $inputFile.FullName $named $sha $size
    $status = Update-DownloadAlias
    if ($status.StartsWith('conservado')) { Write-Warning "Alias $status. Use la copia numerada." }
    [pscustomobject]@{
        Revision = $Revision
        Commit = $commit
        Tag = $tag
        SHA256 = $sha
        Bytes = $size
        Backup = $named
        AliasPath = $aliasPath
        AliasStatus = $status
    }
} finally {
    $lock.Dispose()
}
