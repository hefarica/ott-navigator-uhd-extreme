#Requires -Version 7.0
<#
.SYNOPSIS
  Derive a reproducible process-memory budget from real device sources.

.DESCRIPTION
  Reads Android memory facts over adb:
    - dalvik.vm.heapgrowthlimit / dalvik.vm.heapsize (the app heap class bounds),
    - /proc/meminfo MemTotal / MemAvailable / MemFree,
    - the lowmemorykiller minfree/adj parameters when the device exposes them.

  Budget = min(heapGrowthLimitMb, MemAvailableMb) when both are readable, otherwise the one
  readable value. There is no 350 MB fallback: when neither source is readable the budget is
  null and callers must treat the gate as N/D.

  -SelfTest exercises the pure budget function with synthetic facts and does not contact adb.
  -Json emits one JSON object; otherwise key/value lines.

.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/memory-budget.ps1 -Serial 192.168.1.2:5555
.EXAMPLE
  pwsh -NoProfile -File app/port/scripts/device/memory-budget.ps1 -SelfTest
#>
[CmdletBinding()]
param(
  [string]$Adb = '',
  [string]$Serial = '',
  [switch]$SelfTest,
  [switch]$Json,
  [int]$TimeoutMs = 20000
)

$ErrorActionPreference = 'Stop'

function ConvertTo-Mib([double]$KiB) { return [int][math]::Floor($KiB / 1024.0) }

function ConvertTo-HeapMb([string]$Value) {
  if ([string]::IsNullOrWhiteSpace($Value)) { return $null }
  $v = $Value.Trim().ToLowerInvariant()
  if ($v -match '^([0-9]+)m$') { return [int]$Matches[1] }
  if ($v -match '^([0-9]+)g$') { return [int]([int64]$Matches[1] * 1024) }
  if ($v -match '^([0-9]+)k$') { return [int][math]::Floor([double]$Matches[1] / 1024.0) }
  if ($v -match '^([0-9]+)$') { return [int]([math]::Floor([double]$Matches[1] / 1048576.0)) }
  return $null
}

function Get-ParsedMemInfo([string]$Text) {
  $values = @{}
  foreach ($line in ($Text -split "`r?`n")) {
    if ($line -match '^\s*(MemTotal|MemFree|MemAvailable|Buffers|Cached):\s+(\d+)\s+kB') {
      $values[$Matches[1]] = [int64]$Matches[2]
    }
  }
  return $values
}

function Get-DeviceMemoryFacts {
  param([string]$AdbPath, [string]$DeviceSerial, [int]$Timeout = 20000)
  if (-not $AdbPath) { $AdbPath = 'adb' }
  $cmd = @('-s', $DeviceSerial)
  function AdbText([string]$shell) {
    $out = & $AdbPath @cmd shell $shell 2>&1
    if ($LASTEXITCODE -ne 0) { throw "adb shell failed ($shell): $out" }
    return ($out -join "`n")
  }
  $heapGrowth = AdbText 'getprop dalvik.vm.heapgrowthlimit'
  $heapSize = AdbText 'getprop dalvik.vm.heapsize'
  $memText = AdbText 'cat /proc/meminfo'
  $mem = Get-ParsedMemInfo $memText
  $minfree = $null
  $adj = $null
  try { $minfree = (AdbText 'cat /sys/module/lowmemorykiller/parameters/minfree').Trim() } catch { $minfree = $null }
  try { $adj = (AdbText 'cat /sys/module/lowmemorykiller/parameters/adj').Trim() } catch { $adj = $null }
  if ([string]::IsNullOrWhiteSpace($minfree)) { $minfree = $null }
  if ([string]::IsNullOrWhiteSpace($adj)) { $adj = $null }
  return [pscustomobject]@{
    HeapGrowthLimitMb = ConvertTo-HeapMb $heapGrowth
    HeapSizeMb        = ConvertTo-HeapMb $heapSize
    TotalMb           = if ($mem.ContainsKey('MemTotal')) { ConvertTo-Mib $mem['MemTotal'] } else { $null }
    AvailableMb       = if ($mem.ContainsKey('MemAvailable')) { ConvertTo-Mib $mem['MemAvailable'] } else { $null }
    FreeMb            = if ($mem.ContainsKey('MemFree')) { ConvertTo-Mib $mem['MemFree'] } else { $null }
    LmkMinfree        = $minfree
    LmkAdj            = $adj
    RawMeminfo        = $memText
  }
}

function Get-MemoryBudget {
  param([pscustomobject]$Facts)
  if ($null -eq $Facts) { return [pscustomobject]@{ BudgetMb = $null; Source = 'N/D: no device facts' } }
  $heap = $Facts.HeapGrowthLimitMb
  $avail = $Facts.AvailableMb
  if ($null -ne $heap -and $heap -gt 0 -and $null -ne $avail -and $avail -gt 0) {
    $budget = [math]::Min([int]$heap, [int]$avail)
    return [pscustomobject]@{
      BudgetMb = [int]$budget
      Source = "min(dalvik.vm.heapgrowthlimit=${heap}MB, MemAvailable=${avail}MB)"
    }
  }
  if ($null -ne $heap -and $heap -gt 0) {
    return [pscustomobject]@{ BudgetMb = [int]$heap; Source = "dalvik.vm.heapgrowthlimit=${heap}MB" }
  }
  if ($null -ne $avail -and $avail -gt 0) {
    return [pscustomobject]@{ BudgetMb = [int]$avail; Source = "MemAvailable=${avail}MB" }
  }
  return [pscustomobject]@{ BudgetMb = $null; Source = 'N/D: heapgrowthlimit and MemAvailable unreadable' }
}

function Assert-SelfTest {
  $cases = @(
    @{ facts = [pscustomobject]@{ HeapGrowthLimitMb = 256; AvailableMb = 550 }; expected = 256; name = 'heap tighter' },
    @{ facts = [pscustomobject]@{ HeapGrowthLimitMb = 256; AvailableMb = 120 }; expected = 120; name = 'available tighter' },
    @{ facts = [pscustomobject]@{ HeapGrowthLimitMb = $null; AvailableMb = 400 }; expected = 400; name = 'available only' },
    @{ facts = [pscustomobject]@{ HeapGrowthLimitMb = 192; AvailableMb = $null }; expected = 192; name = 'heap only' },
    @{ facts = [pscustomobject]@{ HeapGrowthLimitMb = $null; AvailableMb = $null }; expected = $null; name = 'no source -> N/D' }
  )
  $fail = 0
  foreach ($c in $cases) {
    $r = Get-MemoryBudget $c.facts
    if ($r.BudgetMb -ne $c.expected) {
      Write-Output ("FAIL selftest {0}: got {1}, expected {2} ({3})" -f $c.name, $r.BudgetMb, $c.expected, $r.Source)
      $fail++
    } else {
      Write-Output ("PASS selftest {0}: {1} MB [{2}]" -f $c.name, $r.BudgetMb, $r.Source)
    }
  }
  if ($fail -ne 0) { throw "memory-budget self-test failed: $fail case(s)" }
  Write-Output 'MEMORY-BUDGET SELF-TEST PASS (5/5)'
}

if ($SelfTest) {
  Assert-SelfTest
  exit 0
}

if (-not $Serial) { throw 'Pass -Serial <device> (or -SelfTest).' }
$facts = Get-DeviceMemoryFacts -AdbPath $Adb -DeviceSerial $Serial -Timeout $TimeoutMs
$budget = Get-MemoryBudget $facts
$result = [ordered]@{
  serial = $Serial
  heapGrowthLimitMb = $facts.HeapGrowthLimitMb
  heapSizeMb = $facts.HeapSizeMb
  totalMb = $facts.TotalMb
  availableMb = $facts.AvailableMb
  freeMb = $facts.FreeMb
  lmkMinfree = $facts.LmkMinfree
  lmkAdj = $facts.LmkAdj
  budgetMb = $budget.BudgetMb
  budgetSource = $budget.Source
}
if ($Json) {
  $result | ConvertTo-Json -Compress
} else {
  $result.GetEnumerator() | ForEach-Object { "{0}={1}" -f $_.Key, $_.Value }
}
