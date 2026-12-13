# Device readiness — the three acceptance targets

Written 2026-12-10 (America/Bogota) from commands run on this PC. Every quoted line
below is real output; nothing in this file is a getprop/dumpsys value invented without a
device. Where a probe could not produce evidence, it says so instead of guessing.

## 1. The answer, without ambiguity

> **Target correction (2026-12-10, Lead scope ruling).** The Xiaomi unit is now ONLINE and is
> accepted as the real Xiaomi target: `MiTV-AFMU1` (normalized with `MiTV_AFMU1`), Xiaomi,
> **Android 14 / API 34**, SoC **AMLS905X5M**, ABI **armeabi-v7a**, 2 GB,
> `192.168.1.2:5555`. The original brief identity (`MiTV_AFMU1` / API 30 / S905Y4) is
> **historical and obsolete**; the earlier `MISMATCH` evidence is preserved below as history.
> Fire TV and generic remain offline. G2 cold-start gate on this corrected target is **FAIL**
> (0/5 under 2.5 s; see [G2_STARTUP.md](../G2_STARTUP.md) and
> [G4_DEVICE_BASELINE.md](../G4_DEVICE_BASELINE.md)).

| target id | physical target | executable **now**? | why |
|---|---|---|---|
| `xiaomi-mitv-4k` | Xiaomi Mi TV Stick 4K — real unit `MiTV-AFMU1` (Android 14 / API 34, AMLS905X5M, armeabi-v7a, 2 GB) | **YES — ONLINE** | `adb connect 192.168.1.2:5555` connected; preflight target ONLINE at 2026-12-10T14:20:33; the brief's API30/S905Y4 row is historical |
| `firetv-aftka` | Amazon Fire TV Stick 4K (AFTKA, Fire OS 7 / API 28, 2 GB, no GMS) | **NO — NOT PRESENT** | no AFT* model on adb, no host accepts TCP 5555, no ARP entry can be verified as a Fire TV |
| `generic` → folder `generic-android` | any Android API 21–36 phone/tablet/box, or the API 34 AVD | **NO** | no physical generic device is attached; the emulator is installed but has no AVD/system image and disk is 4.61 GB free (needs ~12 GB) — see `generic-android/summary.md` |

**Device-run tasks `t8`, `t9` and `t10` are BLOCKED.** The sticks cannot be woken by
software from this PC: `adb connect` is the only wake path and it has no listener. Nothing
in this file is a substitute for on-device execution. Companion docs:
[DEVICE_QUIRKS.md](../DEVICE_QUIRKS.md) and [COMPATIBILITY.md](../COMPATIBILITY.md).

The generic **Android Emulator** runtime is *not* stood up (§6 explains exactly why and
how to finish it in one sitting when ~12 GB of disk is free). The emulator binary itself is
installed and its hypervisor check passes; only the system image was removed.

## 1.1 Execution status and per-target evidence (post t8/t9/t10, 2026-12-10)

Every target was attempted and honestly blocked; **0 device criteria PASS**. Raw discovery
and preflight output is saved per target, with timestamps and exact commands:

| target | execution status | evidence folder | report | missing command (first blocker) |
|---|---|---|---|---|
| `xiaomi-mitv-4k` | **BLOCKED** — ICMP 4/4 (TTL 64) but no ADB; 5555/43201 silent | `xiaomi-mitv-4k/` (2026-12-10T04:25:40/04:26:24) | [summary.md](xiaomi-mitv-4k/summary.md) | `adb connect 192.168.1.2:5555` timeout; needs §5.1 physical step, then `acceptance.ps1 -Target xiaomi-mitv-4k …` |
| `firetv-aftka` | **BLOCKED** — not discoverable; no 5555 accept, no AFTKA identity | `firetv-aftka/` (2026-12-10T04:37:13/04:38:44) | [summary.md](firetv-aftka/summary.md) | `adb connect <ip>:5555`; needs §5.2 physical step, then `acceptance.ps1 -Target firetv-aftka -FireTvAddress <ip>:5555 …` |
| `generic-android` | **BLOCKED** — no USB phone; no AVD/system image; disk 4.61 GB; `emulator -avd uhdextreme-api34` → unknown AVD | `generic-android/` (2026-12-10T04:32:20/04:33:12) | [summary.md](generic-android/summary.md) | attach a phone via USB or free ~12 GB and create the AVD (§6), then `acceptance.ps1 -Target generic …` |

None of the three summaries contains a getprop/dumpsys/meminfo value: none could be read. The
only device output is the absence evidence (adb errors, TCP probes, preflight JSON with
`props: null`). See §10 for the exact reproduce commands.

## 2. Target matrix (expected vs measured)

| | `xiaomi-mitv-4k` | `firetv-aftka` | `generic` (folder `generic-android`) |
|---|---|---|---|
| expected identity | `ro.product.model` normalized to `MiTV-AFMU1`/`MiTV_AFMU1`; real unit API 34, S905X5M, armeabi-v7a (brief API30/S905Y4 historical) | `ro.product.model = AFTKA`, manufacturer Amazon | anything that is not the two sticks |
| expected address | `192.168.1.2:5555` | unknown (DHCP) | `emulator-5554` if an AVD runs |
| first seen by adb | never | never | never |
| ping | 4/4 replies, TTL 64, 45–118 ms | not applicable (no candidate) | not applicable |
| TCP 5555 handshake via `adb.exe` | **TIMEOUT** (no SYN-ACK, no RST) at 20 s / 8 s | no host accepted | not applicable |
| identity props | none (never online) | none (never online) | none (never online) |
| state now | OFFLINE | NOT PRESENT | OFFLINE |

## 3. Raw evidence

### 3.1 Host and toolchain

```
Host           192.168.1.3/24 on Wi-Fi, gateway 192.168.1.254, router 192.168.1.1
CPU            13th Gen Intel Core i7-13620H, 10 cores / 16 threads
RAM            15.73 GB
Hypervisor     HypervisorPresent=True; services hvhost + vmcompute Running
               emulator -accel-check -> "WHPX(10.0.26200) is installed and usable." (exit 0)
adb            Android Debug Bridge version 1.0.41
               Version 36.0.2-14143358
               Installed as C:\Android\platform-tools\adb.exe
               Running on Windows 10.0.26200
adb devices    List of devices attached          <- empty, exit 0
SDK            C:\Users\HFRC\AppData\Local\Android\Sdk
               cmdline-tools/latest, platforms/android-34+36, build-tools/34.0.0+35.0.0+36.0.0,
               emulator 37.3.10 (installed today), no system-images
Disk (C:)     11.29 GB free at session start; ~8.8 GB free when this file was written
```

### 3.2 Mi TV Stick 4K at 192.168.1.2

```
ping -n 4 -w 1000 192.168.1.2
  Respuesta desde 192.168.1.2: bytes=32 tiempo=45ms TTL=64
  Respuesta desde 192.168.1.2: bytes=32 tiempo=61ms TTL=64
  Respuesta desde 192.168.1.2: bytes=32 tiempo=72ms TTL=64
  Respuesta desde 192.168.1.2: bytes=32 tiempo=77ms TTL=64
  (0% perdidos)

arp -a  ->  192.168.1.2   80-9d-65-e0-1e-54   dinámico

adb connect 192.168.1.2:5555     # bounded probe, killed after 20 s
  stdout: (empty)   stderr: (empty)
  -> TIMED OUT after 20s, adb client process killed
adb devices -l
  List of devices attached        <- empty
adb disconnect 192.168.1.2:5555
  error: no such device '192.168.1.2:5555'
```

Port map (TCP connect, 3000 ms deadline, from a PowerShell process):

```
192.168.1.2:22     -> TIMEOUT/FILTERED
192.168.1.2:80     -> TIMEOUT/FILTERED
192.168.1.2:443    -> TIMEOUT/FILTERED
192.168.1.2:554    -> TIMEOUT/FILTERED
192.168.1.2:1900   -> TIMEOUT/FILTERED
192.168.1.2:5037   -> TIMEOUT/FILTERED
192.168.1.2:5555   -> TIMEOUT/FILTERED (>3000 ms; also >5000 ms on a second run)
192.168.1.2:5556   -> TIMEOUT/FILTERED
192.168.1.2:6466   -> TIMEOUT/FILTERED
192.168.1.2:6467   -> TIMEOUT/FILTERED
192.168.1.2:8008   -> TIMEOUT/FILTERED
192.168.1.2:8009   -> TIMEOUT/FILTERED
192.168.1.2:9080   -> TIMEOUT/FILTERED
192.168.1.2:43201  -> TIMEOUT/FILTERED      (the old wireless-debugging port from the brief)
```

Why the raw TCP table is not used as primary proof: a PowerShell `TcpClient` opened to
`192.168.1.8:5555` also timed out at 1500/5000 ms, but `adb.exe` reached the same host and
got an immediate refusal. The raw client's deadline is therefore too short for Wi-Fi
devices in power save. The **authoritative** probe is the `adb.exe` table below.

`adb connect` per host, 8 s bound per call (control `192.168.1.99` has no host):

```
192.168.1.7:5555    -> TIMEOUT after 8s (client killed)                    [8061 ms]
192.168.1.8:5555    -> cannot connect ... (10061) refused                 [5001 ms]
192.168.1.10:5555   -> cannot connect ... (10061) refused                 [6056 ms]
192.168.1.252:5555  -> cannot connect ... (10061) refused                 [4795 ms]
192.168.1.254:5555  -> cannot connect ... (10061) refused                 [4369 ms]
192.168.1.2:5555    -> TIMEOUT after 8s (client killed)                    [8058 ms]
192.168.1.99:5555   -> TIMEOUT after 8s (client killed)  (no host: control)
```

Interpretation, limited to what the evidence supports: ADB is reachable on this LAN and
the port really is probed (`10061` refusals prove RSTs arrive), but `192.168.1.2` never
answers on 5555 — not with a SYN-ACK and not with an RST. So the stick either has no adbd
listening (`USB/Network debugging` off) or is in a standby state where its Wi-Fi chip
answers ICMP but no TCP reaches the OS. Both cases mean: **no ADB this session.**

### 3.3 Fire TV Stick 4K — LAN sweep and identity

Full `/24` sweep for TCP 5555 (400 ms connect deadline, 64 concurrent):

```
open_5555: NONE
scan_seconds=13
```

ICMP sweep (64 concurrent pings):

```
alive 192.168.1.2    rtt=27ms  ttl=64   (Mi TV)
alive 192.168.1.3    rtt=0ms   ttl=128  (this PC)
alive 192.168.1.7    rtt=74ms  ttl=64
alive 192.168.1.8    rtt=131ms ttl=64
alive 192.168.1.10   rtt=162ms ttl=64   (appeared during the session)
alive 192.168.1.252  rtt=8ms   ttl=64
alive 192.168.1.254  rtt=7ms   ttl=64   (gateway)
```

ARP (`arp -a`, interface 192.168.1.3):

```
192.168.1.1    c4-e5-32-91-63-06   (router)
192.168.1.2    80-9d-65-e0-1e-54   (Mi TV)
192.168.1.7    86-4d-86-f8-d1-a3   (locally-administered MAC: phone/tablet class)
192.168.1.8    9e-e0-f3-d6-e3-dc   (locally-administered MAC)
192.168.1.9    8a-33-be-ff-9c-27   (locally-administered MAC)
192.168.1.10   5a-9a-75-49-cf-6c   (locally-administered MAC)
192.168.1.252  00-00-ca-01-02-03   (not an Amazon OUI)
192.168.1.254  90-93-5a-0d-de-72   (gateway)
```

No host was accepted by `adb.exe` on 5555 (§3.2), so no device could be asked
`getprop ro.product.model`, `ro.product.manufacturer` or `ro.build.version.name`. The
Fire TV's identity is therefore **unverified**, which for this task means it is not on the
LAN we can reach.

SSDP/mDNS were also tried and produced nothing usable:

```
SSDP M-SEARCH (239.255.255.250:1900, bound to 192.168.1.3) -> LAN responses: NONE
mDNS QU (_amzn-wplay._tcp.local, _androidtvremote2._tcp.local, _googlecast._tcp.local,
         _airplay._tcp.local, 224.0.0.251:5353)              -> LAN responses: NONE
unicast SSDP M-SEARCH to 192.168.1.2/.7/.8/.252:1900         -> no reply
```

This is **inconclusive** (the devices may not answer multicast through this AP/firewall),
so it is not used as proof of absence. The proof that matters is: no `AFT` model on adb,
no accepted 5555, no verified Fire TV on this LAN.

### 3.4 No physical generic device

```
adb devices -l
List of devices attached          <- empty for the whole session
```

No phone, tablet or box was attached at any point. There is no other adb transport on this
PC (`adb devices -l` stays empty after every probe).

### 3.5 Generic runtime: emulator attempt (hypervisor OK, disk blocked it)

Installed with `sdkmanager` into `C:\Users\HFRC\AppData\Local\Android\Sdk`:

```
emulator                                 37.3.10          installed OK
system-images;android-34;aosp_atd;x86_64  x86_64-34_r02.zip  586.40 MB download
```

Acceleration is available — this is not the blocker:

```
$ emulator\emulator.exe -version
Android emulator version 37.3.10.0 (build_id 16970787) ...
$ emulator\emulator.exe -accel-check
accel:
0
WHPX(10.0.26200) is installed and usable.
accel
(exit 0)
```

AVD `uhdextreme-api34` was created against `system-images;android-34;aosp_atd;x86_64`
(`config.ini` 3,516 B + `userdata.img` 1 MiB). Then the footprint was measured:

```
system-images\android-34\aosp_atd\x86_64\system.img   logical size = 8203 MB
fsutil sparse queryflag system.img                   -> "Este archivo no está establecido como disperso" (not sparse)

measured disk timeline on C: (wall clock, America/Bogota)
  02:00:12  free = 10.68 GB   before the emulator package
  02:08:35  free =  9.24 GB   after emulator 37.3.10 install
  02:15:01  free =  7.35 GB   image zip (586.40 MB) downloaded, system.img unzip in progress
  02:16:05  free =  0.85 GB   system.img fully unpacked (8,203 MB logical)
  02:16:2x  free =  9.00 GB   image + AVD removed
```

With C: down to 0.85 GB free the emulator cannot boot (AVD userdata/cache need GBs) and the
parallel Gradle build (`t1`) was at risk, so **the system image and the AVD were removed**;
free space recovered to 9.00 GB. The installed `emulator` package is kept (1.4 GB) because
it is a valid SDK component and the missing piece is only the image.

Conclusion: **generic runtime BLOCKED by disk, not by virtualization**. See §6 for the
exact completion steps.

### 3.6 Preflight runs (this is the repeatable evidence)

`app/port/scripts/device/preflight.ps1` was run three times. It prints one ONLINE/OFFLINE line per
target and dumps props only for devices that answered.

Run A (all three required, with bounded connect + LAN scan):

```
== OTT Navigator UHD Extreme device preflight ==
timestamp : 2026-12-10T02:23:43.6526730-05:00
adb       : C:\Android\platform-tools\adb.exe (Version 36.0.2-14143358)
host      : 192.168.1.3 (prefix 192.168.1)
required  : xiaomi-mitv-4k, firetv-aftka, generic
-- connect attempts --
  adb connect 192.168.1.2:5555 -> TIMED OUT after 20s, client killed
-- LAN scan 192.168.1.1-254:5555 --
  open 5555: NONE
-- adb devices -l --
List of devices attached
-- targets --
[OFFLINE  ] xiaomi-mitv-4k   192.168.1.2:5555         model=-
            reason: no adb 'device' entry for 192.168.1.2:5555
[OFFLINE  ] firetv-aftka     not discovered           model=-
            reason: no adb device answers with model AFTKA (or another AFT* model)
[OFFLINE  ] generic          no adb device            model=-
            reason: no adb device other than the two sticks is attached
RESULT: NOT READY
  required target not online: xiaomi-mitv-4k is OFFLINE
  required target not online: firetv-aftka is OFFLINE
  required target not online: generic is OFFLINE
exit code will be 2
evidence  : app/port/docs/devices/evidence/preflight-20261210T022343.json
```

Exit code was **2**. Two more runs prove the gate is driven by the required list:

- Run B `-Require ''` (nothing required): same three OFFLINE lines, `RESULT: READY`,
  exit **0**.
- Run C `-SkipConnect -Require generic`: only `generic is OFFLINE` is reported as missing,
  exit **2**.

The earlier run at `2026-12-10T02:08:33` produced the same result and is kept as
`evidence/preflight-20261210T020833.json`.

The JSON record contains `schema`, `invokedAt`, `adb`, `adbDevicesRaw`, `lanScanOpen`,
`require`, per-target `status/address/serial/model/reason/props`, `result` and `exitCode`.
When a device is online the same file carries every prop read from it; when it is offline
`props` is `null` — nothing is fabricated.

## 4. What the evidence supports, and what it does not

Supported:

- The Mi TV Stick 4K is powered and associated with the LAN (ICMP 4/4, TTL 64, stable ARP).
- The Mi TV has no reachable ADB endpoint: no SYN-ACK, no RST, on 5555 or the old 43201.
- The LAN and this PC can open TCP (gateway `.254:443` connects in 7 ms; `1.1.1.1:443` and
  `8.8.8.8:53` connect) and `adb.exe` gets RSTs (`10061`) from live hosts, so the failure is
  the stick, not the PC.
- The Fire TV Stick 4K is not on this LAN in any verifiable form.
- No physical generic Android device is attached.
- The emulator's hypervisor path works (`WHPX ... usable`, exit 0); disk is the blocker.

Not supported / not claimed:

- That the Mi TV's 5555 is "closed" in the firewall sense. It is silent: no RST was observed,
  so "no adbd listening" and "standby/filtered" cannot be distinguished without the TV panel.
- Anything about the Fire TV's model, Fire OS build, GMS absence or banner. Those need ADB.
- Any device property (`getprop`) or `dumpsys` output. None was read because no device was
  online; the preflight prints `<absent>` rather than inventing values.
- That a model name caps any feature. The model is identity evidence only; capability comes
  from the in-app probe (`CapabilityProbe`), per the team law.

## 5. Exact PHYSICAL steps a human must take

The sticks cannot be enabled remotely. Someone must hold the remote.

### 5.1 Xiaomi Mi TV Stick 4K (`MiTV_AFMU1`, Android 11 / API 30)

1. Power the stick and put it on the **same Wi-Fi/LAN** as this PC (`192.168.1.0/24`).
   Guest networks and "AP/client isolation" must be off, or the PC cannot reach port 5555.
2. With the remote: **Settings (gear) → Device Preferences → About → tap `Build` 7 times**
   until "You are now a developer". (Labels vary slightly by firmware; the 7-tap Build
   sequence is the Android TV standard.)
3. Back to **Settings → Device Preferences → Developer options**:
   - enable **USB debugging**; and
   - if the build shows **Network debugging** / **ADB over network**, enable it. That is
     what starts `adbd` on TCP 5555. Some Android 11 TV builds instead expose
     **Wireless debugging**: enable it, then pair from this PC with
     `adb pair 192.168.1.2:<pair-port>` (the port and code are shown on the TV) and
     `adb connect 192.168.1.2:<connect-port>`; pass that address to the preflight with
     `-MiTvAddress <ip>:<port>`.
   - if there is no network toggle at all, try the USB route: enable USB debugging, connect
     the stick's port to a host USB port over a data cable/powered OTG hub, run
     `adb tcpip 5555`, then `adb connect 192.168.1.2:5555`. Not every TV stick carries data
     on its power port; if this one does not, the network toggle above is the only path.
4. Verify from this PC:
   ```
   adb connect 192.168.1.2:5555
   adb devices -l          # expect: 192.168.1.2:5555   device ... model:MiTV_AFMU1
   ```
   The first connection can show `unauthorized`: accept the "Allow USB debugging" dialog on
   the TV with the remote.
5. If DHCP changed the address: read it on the TV (Settings → Network) or the router's
   client list, then `adb connect <ip>:5555` and pass `-MiTvAddress <ip>:5555`. The
   preflight also recognises the stick by `ro.product.model` even if the address changed,
   once it is connected.

### 5.2 Amazon Fire TV Stick 4K (`AFTKA`, Fire OS 7 / API 28)

1. Same Wi-Fi/LAN as this PC; guest network and AP isolation off.
2. With the remote: **Settings → My Fire TV → About → tap `Fire TV Stick` 7 times**
   ("Developer options" appears). Go back to **Settings → My Fire TV → Developer options**
   and enable **ADB debugging**. Enable **Apps from Unknown Sources** as well if the APK
   will be sideloaded.
3. Find the Fire TV IP: **Settings → My Fire TV → About → Network**, or the router's DHCP
   client list. Fire OS restarts `adbd` on port 5555 as soon as ADB debugging is on; there
   is no pairing code on Fire OS 7.
4. Verify:
   ```
   adb connect <fire-tv-ip>:5555
   adb devices -l     # expect: <ip>:5555  device ... model:AFTKA
   adb shell getprop ro.product.model            # AFTKA
   adb shell getprop ro.product.manufacturer     # Amazon
   adb shell getprop ro.build.version.name       # Fire OS build name
   ```
   Keep the Fire TV awake while testing; Fire OS drops ADB when it sleeps.
5. `adb connect` must be run again after a Fire TV reboot.

### 5.3 After the physical step

One command re-checks everything and writes fresh evidence:

```
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -ScanLan -EvidenceDir app/port/docs/devices/evidence
```

- exit **0**: every required target is ONLINE with the expected model.
- exit **2**: at least one required target is OFFLINE/MISMATCH/UNAUTHORIZED (the message
  names which).
- exit **1**: the preflight could not run (no adb / bad arguments).

`-ScanLan` is best effort: it opens raw TCP 5555 with a 6 s global deadline, and Wi-Fi
devices in power save can answer later than that. The authoritative check is
`adb connect <ip>:5555` (the script always runs it for `-MiTvAddress`, and for
`-FireTvAddress` when given).

When it exits 0, the device tasks are unblocked in this order: `t8` (Mi TV), `t9` (Fire TV),
`t10` (generic). Required evidence per the team goal: install, cold start, 2 h playback,
RSS/PSS within the device-derived memory budget, 0 crash / 0 ANR, 30× zap, empty crash buffer, force-stop/resume settings
integrity; for Fire TV also no GMS and the 320×180 banner.

## 6. Generic Android runtime: finish the emulator when disk allows

State: `emulator` 37.3.10 installed, hypervisor usable, **no system image, no AVD** (both
removed to recover disk — see §3.5). To finish it, free ~12 GB on C: first, then:

```
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
& "$sdk\cmdline-tools\latest\bin\sdkmanager.bat" "system-images;android-34;aosp_atd;x86_64"
& "$sdk\cmdline-tools\latest\bin\avdmanager.bat" create avd -n uhdextreme-api34 `
    -k "system-images;android-34;aosp_atd;x86_64" -d pixel_2 --force
# keep the AVD in the 2 GB class the sticks are in
$ini = "$env:USERPROFILE\.android\avd\uhdextreme-api34.avd\config.ini"
(Get-Content $ini) -replace '^hw\.ramSize=.*','hw.ramSize=2048' `
                   -replace '^vm\.heapSize=.*','vm.heapSize=256' `
                   -replace '^hw\.keyboard=.*','hw.keyboard=yes' | Set-Content $ini
# boot headless and wait for Android
& "$sdk\emulator\emulator.exe" -avd uhdextreme-api34 -no-window -no-audio -no-boot-anim `
    -gpu swiftshader_indirect -no-snapshot -wipe-data
adb wait-for-device
adb shell getprop sys.boot_completed      # expect 1
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require generic
```

Caveats that must stay attached to any emulator result:

- It is a **functional** runtime (API 34, AOSP ATD, x86_64, 2 GB RAM class), not a physical
  stick. It cannot prove thermal behaviour, real 4K decode, Fire OS no-GMS behaviour, the
  banner, or the RSS ceiling of the Amlogic/Fire TV hardware.
- `system.img` is mostly zeros and is **not sparse on NTFS**: it cost 6.5 GB of real disk
  for API 34 here. That is why the image was removed. Enabling NTFS compression on the
  `system-images` folder before installing, or freeing ~12 GB, avoids the same failure.

## 7. Device-run tasks: status

| task | target | status | exact blocker | blocked report |
|---|---|---|---|---|
| `t8` | Xiaomi Mi TV Stick 4K | **BLOCKED** | `adb connect 192.168.1.2:5555` times out; no ADB endpoint on 5555 or 43201; needs §5.1 physical step | [xiaomi-mitv-4k/summary.md](xiaomi-mitv-4k/summary.md) |
| `t9` | Fire TV Stick 4K (AFTKA) | **BLOCKED** | no AFT* device on the LAN; no host accepts 5555; needs §5.2 physical step | [firetv-aftka/summary.md](firetv-aftka/summary.md) |
| `t10` | generic Android | **BLOCKED** | no physical device attached; no AVD/system image and disk 4.61 GB (needs ~12 GB) — §6 | [generic-android/summary.md](generic-android/summary.md) |

No PASS is claimed for any of them. The only delivered evidence is readiness/absence
evidence: network/adb probes, exit codes, JSON records and the three blocked summaries.

## 8. Evidence index

### 8.1 Readiness and host evidence (t2)

- `evidence/preflight-20261210T022343.json` — Run A: all three targets OFFLINE, exit 2.
- `evidence/preflight-20261210T020833.json` — first identical run (kept as a repeat).
- `evidence/logs/lan-probes-20261210T021726.txt` — ping, ARP, /24 sweep, port map,
  adb-level connect table, ICMP sweep.
- `evidence/logs/emulator-and-disk.txt` — emulator version, `-accel-check`, disk footprint,
  installed package list.
- `evidence/logs/sdkmanager-install-emulator.log` — emulator 37.3.10 install.
- `evidence/logs/sdkmanager-install-system-image-android-34-aosp_atd-x86_64.log` — image
  install (586.40 MB) and the 8,203 MB `system.img` it unpacked.
- `evidence/logs/sdkmanager-list.log` — repository listing showing `emulator 37.3.10` and
  `system-images;android-34;aosp_atd;x86_64` availability.
- `evidence/logs/apk-resolver-20261210T034017.txt` — t34 APK resolver against the real
  base-debug splits (host-side build evidence, not device).

### 8.2 Per-target blocked evidence (t8/t9/t10)

- `xiaomi-mitv-4k/adb-reachability-20261210T042540.txt`, `preflight-20261210T042540.txt`,
  `preflight-20261210T042624.json`, `summary.md`.
- `firetv-aftka/discovery-20261210T043713.txt`, `preflight-20261210T043713.txt`,
  `preflight-20261210T043844.json`, `summary.md`.
- `generic-android/runtime-probe-20261210T043220.txt`, `preflight-20261210T043312.json`,
  `summary.md`.

### 8.3 t12 acceptance audit logs (static/build, 2026-12-10T05:04-05:40)

- `evidence/logs/t12-verification-20261210T050451.log` — original requested command; exit 1
  because `:app:testDebugUnitTest` is ambiguous after flavors.
- `evidence/logs/t12-locked-verification-20261210T053338.log` — locked wrapper, resolved
  tasks, exit 0 (BUILD SUCCESSFUL, 30 executed).
- `evidence/logs/t12-clean-tests-20261210T051844.log` — mechanics/compat cleanTest+test exit 0.
- `evidence/logs/t12-audit-no-gms-20261210T052315.log` — dependency tree + APK dex + source
  audit PASS (one allowlisted GMS detection site).
- `evidence/logs/t12-dependencies-20261210T051844.log` — base/full runtime classpath, 0 GMS
  hits.
- `evidence/logs/t12-final-artifacts-20261210T054011.txt` — APK sizes/sha256, test totals,
  aapt2 badging of the current base APK.
- [docs/ACCEPTANCE.md](../ACCEPTANCE.md) — interim matrix: static gates PASS, every device
  criterion BLOCKED.

## 9. Law compliance for this document

- **Probe first, never a model-name ceiling**: model names appear here only as identity
  checks for the preflight; no capability was inferred from a model name.
- **No claim without device execution**: every state is OFFLINE/NOT PRESENT/BLOCKED; no
  on-device acceptance number (RSS, ANR, zap) appears anywhere in this file.
- **No GMS artifact**: nothing was installed into the app; the emulator image would have
  been AOSP ATD precisely because it has no GMS.
- **No fabricated getprop/dumpsys**: the preflight prints `<absent>` when a property is not
  read; the JSON stores `props: null` for offline targets.

## 10. Reproduce the current status (and the future device run)

All commands run from the workspace root
`C:\Users\HFRC\Documents\Craft Anything\ott-navigator-1-6-9-4-1`. The harness is documented in
`app/port/scripts/device/README.md`; the APK resolver picks the BASE debug split for the
device ABI (Xiaomi arm64-v8a, Fire TV device-decided, generic x86_64/arm).

### 10.1 Preflight / absence evidence (repeatable now)

```
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require xiaomi-mitv-4k -ScanLan -EvidenceDir app/port/docs/devices/xiaomi-mitv-4k
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require firetv-aftka -ScanLan -SkipConnect -EvidenceDir app/port/docs/devices/firetv-aftka
pwsh -NoProfile -File app/port/scripts/device/preflight.ps1 -Require generic -ScanLan -SkipConnect -EvidenceDir app/port/docs/devices/generic-android
```

Each exit 2 while the target is offline and writes a timestamped JSON with `props: null`; no
device value is produced.

### 10.2 Generic runtime availability checks (repeatable now)

```
pwsh -NoProfile -File app/port/scripts/device/resolve-apk.ps1 -ListCandidates
emulator -accel-check
avdmanager list avd
Get-PSDrive C | Select-Object Free
```

`resolve-apk.ps1 -ListCandidates` lists the three base-debug splits; `emulator -accel-check`
currently reports WHPX usable; `avdmanager list avd` is empty; disk free was 4.61 GB (needs
~12 GB for the API 34 AOSP ATD image + AVD).

### 10.3 Fixtures (needed by any soak)

```
pwsh -NoProfile -File app/port/scripts/device/fixtures/generate-media.ps1
pwsh -NoProfile -File app/port/scripts/device/fixtures.ps1 -Action verify
pwsh -NoProfile -File app/port/scripts/device/fixtures.ps1 -Action start -LanAddress 192.168.1.3
```

URLs served to the device: `http://192.168.1.3:18080/live.ts` and
`http://192.168.1.3:18080/live.m3u8`.

### 10.4 The full acceptance command per target (after physical ADB is enabled)

```
# t8 Xiaomi Mi TV Stick 4K
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target xiaomi-mitv-4k -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8

# t9 Fire TV Stick 4K (ADB debugging on; address discovered)
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target firetv-aftka -FireTvAddress <fire-tv-ip>:5555 -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8

# t10 generic (USB phone/tablet, or the AVD from §6)
pwsh -NoProfile -File app/port/scripts/device/acceptance.ps1 -Target generic -Minutes 120 -Interval 60 -TsUrl http://192.168.1.3:18080/live.ts -HlsUrl http://192.168.1.3:18080/live.m3u8
```

`acceptance.ps1` stops at the first failed step, writes
`docs/devices/<target>/acceptance-<stamp>/summary.json`, and exits 0 only when every executed
step passed. Individual steps are documented in `app/port/scripts/device/README.md`
§4.2–4.9; the gated settings/focus checks are in `COMPATIBILITY.md` and the quirks in
`DEVICE_QUIRKS.md`. Nothing here converts an absence into a PASS.

