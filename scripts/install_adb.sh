#!/usr/bin/env bash
# install_adb.sh — G7-a distribution helper: connect over ADB and install the ABI split that
# matches the device, then verify the package is present.
#
# This is the bash/Git-Bash front door for the three acceptance targets:
#   xiaomi-mitv-4k  Xiaomi Mi TV Stick 4K  (MiTV_AFMU1 / API 30 / arm64-v8a expected)
#   firetv-aftka    Fire TV Stick 4K       (AFTKA / Fire OS 7 / 32-bit userspace -> armeabi-v7a)
#   generic         any phone/tablet/emulator (USB/emulator, x86_64 for the AVD)
#
# The ABI is always read from the device (`ro.product.cpu.abilist`, falling back to
# `ro.product.cpu.abi`), never guessed from the target name. `scripts/device/resolve-apk.ps1`
# is used only as a fallback resolver when the device shell does not answer.
#
# The APK comes from `app/port/dist/` for signed release builds (see docs/SIGNING.md) or from
# the Gradle output tree for debug builds. No credential, token or password is read or printed.
#
# Usage:
#   scripts/install_adb.sh [options]
#
# Options:
#   --target <xiaomi-mitv-4k|firetv-aftka|generic>   default: xiaomi-mitv-4k
#   --flavor <base|full>                              default: base
#   --variant <release|debug>                         default: release (signed APK from dist/)
#   --connect <host:port>                             adb connect first (default: Mi TV 192.168.1.2:5555,
#                                                     Fire TV: FIRE_TV_ADDRESS env or this flag, generic: none)
#   --serial <serial>                                 use this device instead of auto-selecting
#   --abi <abi>                                       override ABI detection (arm64-v8a|armeabi-v7a|x86_64)
#   --apk <path>                                      install this APK verbatim
#   --no-grant                                        do not pass `-g` to adb install
#   --launch                                          start MainActivity after install
#   --dry-run                                         print the resolved plan, do not install
#   -h, --help                                        this help
#
# Exit codes:
#   0 installed and verified | 2 usage/target error | 3 adb/device error
#   4 ABI resolution error | 5 APK not found | 6 install failed | 7 package verification failed
#
# Windows: run through Git Bash or the wrapper `scripts/install_adb.ps1` (which locates Git
# Bash; WSL's bash is not suitable because it cannot see the Windows checkout paths).
set -euo pipefail

PKG="com.hfrc.ottnavigator.uhdextreme"
ACTIVITY="$PKG/.MainActivity"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DIST_DIR="$ROOT/dist"

TARGET="xiaomi-mitv-4k"
FLAVOR="base"
VARIANT="release"
CONNECT_ADDR=""
SERIAL=""
ABI_OVERRIDE=""
APK_OVERRIDE=""
GRANT=1
LAUNCH=0
DRY_RUN=0

usage() {
  sed -n '2,/^set -euo pipefail$/p' "${BASH_SOURCE[0]}" | sed '$d' | sed 's/^# \{0,1\}//'
}

log() { printf '%s\n' "$*"; }
fail() { printf 'ERROR: %s\n' "$*" >&2; exit "${2:-2}"; }

while [ $# -gt 0 ]; do
  case "$1" in
    --target) TARGET="${2:-}"; shift 2 ;;
    --flavor) FLAVOR="${2:-}"; shift 2 ;;
    --variant) VARIANT="${2:-}"; shift 2 ;;
    --connect) CONNECT_ADDR="${2:-}"; shift 2 ;;
    --serial) SERIAL="${2:-}"; shift 2 ;;
    --abi) ABI_OVERRIDE="${2:-}"; shift 2 ;;
    --apk) APK_OVERRIDE="${2:-}"; shift 2 ;;
    --no-grant) GRANT=0; shift ;;
    --launch) LAUNCH=1; shift ;;
    --dry-run) DRY_RUN=1; shift ;;
    -h|--help) usage; exit 0 ;;
    *) fail "unknown argument: $1 (try --help)" 2 ;;
  esac
done

case "$FLAVOR" in base|full) ;; *) fail "invalid --flavor '$FLAVOR' (base|full)" 2 ;; esac
case "$VARIANT" in release|debug) ;; *) fail "invalid --variant '$VARIANT' (release|debug)" 2 ;; esac
case "$ABI_OVERRIDE" in
  ""|arm64-v8a|armeabi-v7a|x86_64) ;;
  *) fail "invalid --abi '$ABI_OVERRIDE' (arm64-v8a|armeabi-v7a|x86_64)" 2 ;;
esac

case "$TARGET" in
  xiaomi-mitv-4k)
    TARGET_HINT="Mi TV Stick 4K (MiTV_AFMU1, API 30, arm64-v8a expected)"
    [ -n "$CONNECT_ADDR" ] || CONNECT_ADDR="${MI_TV_ADDRESS:-192.168.1.2:5555}"
    ;;
  firetv-aftka)
    TARGET_HINT="Fire TV Stick 4K (AFTKA, Fire OS 7, 32-bit userspace -> armeabi-v7a expected)"
    [ -n "$CONNECT_ADDR" ] || CONNECT_ADDR="${FIRE_TV_ADDRESS:-}"
    if [ -z "$CONNECT_ADDR" ] && [ "$DRY_RUN" -eq 0 ]; then
      fail "firetv-aftka needs --connect <ip>:5555 or FIRE_TV_ADDRESS (the stick is not on a fixed IP)" 2
    fi
    ;;
  generic)
    TARGET_HINT="generic phone/tablet/emulator (USB or AVD; x86_64 for the API-34 AVD)"
    ;;
  *)
    fail "invalid --target '$TARGET' (xiaomi-mitv-4k|firetv-aftka|generic)" 2
    ;;
esac

log "== install_adb =="
log "target    : $TARGET — $TARGET_HINT"
log "flavor    : $FLAVOR   variant: $VARIANT"
log "repo root : $ROOT"

# ---------------------------------------------------------------- adb discovery
ADB_BIN=""
if [ -n "${ADB:-}" ]; then
  ADB_BIN="$ADB"
elif command -v adb >/dev/null 2>&1; then
  ADB_BIN="$(command -v adb)"
elif [ -n "${ANDROID_HOME:-}" ] && [ -x "${ANDROID_HOME}/platform-tools/adb" ]; then
  ADB_BIN="${ANDROID_HOME}/platform-tools/adb"
elif [ -n "${ANDROID_SDK_ROOT:-}" ] && [ -x "${ANDROID_SDK_ROOT}/platform-tools/adb" ]; then
  ADB_BIN="${ANDROID_SDK_ROOT}/platform-tools/adb"
elif [ -n "${LOCALAPPDATA:-}" ] && [ -x "${LOCALAPPDATA}/Android/Sdk/platform-tools/adb.exe" ]; then
  ADB_BIN="${LOCALAPPDATA}/Android/Sdk/platform-tools/adb.exe"
else
  fail "adb not found: set ADB=/path/to/adb or ANDROID_HOME to the Android SDK" 3
fi
log "adb       : $ADB_BIN"

# ---------------------------------------------------------------- connect + device
if [ -n "$CONNECT_ADDR" ]; then
  log "\$ $ADB_BIN connect $CONNECT_ADDR"
  "$ADB_BIN" connect "$CONNECT_ADDR" || true
fi

if [ -n "$SERIAL" ]; then
  log "\$ $ADB_BIN -s $SERIAL get-state"
  state="$("$ADB_BIN" -s "$SERIAL" get-state 2>&1 | tr -d '\r')" || true
  [ "$state" = "device" ] || fail "device '$SERIAL' is not online (get-state: ${state:-<empty>})" 3
else
  online="$("$ADB_BIN" devices | tr -d '\r' | awk 'NR>1 && $2=="device" {print $1}')"
  count="$(printf '%s\n' "$online" | sed '/^$/d' | wc -l | tr -d ' ')"
  if [ "$count" -eq 0 ]; then
    log "— adb devices —"
    "$ADB_BIN" devices -l || true
    fail "no online ADB device; connect the target first (see docs/SIGNING.md §5)" 3
  fi
  if [ "$count" -ne 1 ]; then
    log "online devices:"
    printf '%s\n' "$online"
    fail "more than one device online; pass --serial <serial>" 3
  fi
  SERIAL="$(printf '%s\n' "$online" | sed -n '1p')"
fi
log "serial    : $SERIAL"

# ---------------------------------------------------------------- ABI resolution
abi="$ABI_OVERRIDE"
if [ -z "$abi" ]; then
  abilist="$("$ADB_BIN" -s "$SERIAL" shell getprop ro.product.cpu.abilist 2>/dev/null | tr -d '\r' || true)"
  if [ -z "$abilist" ]; then
    abilist="$("$ADB_BIN" -s "$SERIAL" shell getprop ro.product.cpu.abi 2>/dev/null | tr -d '\r' || true)"
  fi
  log "device abis: ${abilist:-<none reported>}"
  for candidate in $abilist; do
    case "$candidate" in
      arm64-v8a|armeabi-v7a|x86_64) abi="$candidate"; break ;;
    esac
  done
fi
if [ -z "$abi" ]; then
  # Fallback: the documented resolver knows the three split names. It resolves the debug tree,
  # which is enough to identify the split suffix for this device.
  if command -v pwsh >/dev/null 2>&1; then
    log "fallback  : pwsh scripts/device/resolve-apk.ps1 -Serial $SERIAL"
    resolver="$("pwsh" -NoProfile -File "$ROOT/scripts/device/resolve-apk.ps1" -Serial "$SERIAL" -Target "$TARGET" -SkipConnect 2>&1 || true)"
    printf '%s\n' "$resolver" | sed -n 's/^/  /p'
    resolved="$(printf '%s\n' "$resolver" | sed -n 's/^RESULT: RESOLVED //p' | head -n1)"
    case "$resolved" in
      *-arm64-v8a-*) abi="arm64-v8a" ;;
      *-armeabi-v7a-*) abi="armeabi-v7a" ;;
      *-x86_64-*) abi="x86_64" ;;
    esac
  fi
fi
[ -n "$abi" ] || fail "cannot determine a supported ABI (device reported: ${abilist:-<empty>}); pass --abi" 4
log "abi       : $abi"

# ---------------------------------------------------------------- APK selection
apk="$APK_OVERRIDE"
if [ -z "$apk" ]; then
  if [ "$VARIANT" = "release" ]; then
    # Signed release artifacts are copied to dist/ by the G7-a release procedure.
    for candidate in \
      "$DIST_DIR/app-$FLAVOR-$abi-release-signed.apk" \
      "$DIST_DIR/app-$FLAVOR-$abi-release.apk"; do
      [ -f "$candidate" ] && apk="$candidate" && break
    done
    if [ -z "$apk" ] && [ -d "$DIST_DIR" ]; then
      apk="$(ls -1 "$DIST_DIR"/app-"$FLAVOR"-"$abi"-release*.apk 2>/dev/null | grep -v -- '-unsigned' | head -n1 || true)"
    fi
    [ -n "$apk" ] || fail "no signed release APK for $FLAVOR/$abi in $DIST_DIR; see docs/SIGNING.md §4" 5
  else
    apk="$ROOT/app/build/outputs/apk/$FLAVOR/debug/app-$FLAVOR-$abi-debug.apk"
    [ -f "$apk" ] || fail "debug APK not found: $apk (run :app:assemble${FLAVOR^}Debug)" 5
  fi
fi
[ -f "$apk" ] || fail "APK not found: $apk" 5
apk_size="$(wc -c < "$apk" | tr -d ' ')"
log "apk       : $apk ($apk_size bytes)"

if [ "$DRY_RUN" -eq 1 ]; then
  log "PLAN: adb -s $SERIAL install -r $([ "$GRANT" -eq 1 ] && printf '%s' '-g' || printf '%s' '<no-grant>') '$apk'"
  log "RESULT: DRY RUN (nothing installed)"
  exit 0
fi

# ---------------------------------------------------------------- install + verify
install_args=("-s" "$SERIAL" "install" "-r")
[ "$GRANT" -eq 1 ] && install_args+=("-g")
install_args+=("$apk")
log "\$ $ADB_BIN ${install_args[*]}"
install_out="$("$ADB_BIN" "${install_args[@]}" 2>&1 | tr -d '\r')" || true
log "$install_out"
printf '%s\n' "$install_out" | grep -q 'Success' || fail "adb install did not report Success" 6

pm_out="$("$ADB_BIN" -s "$SERIAL" shell pm list packages 2>/dev/null | tr -d '\r')" || true
printf '%s\n' "$pm_out" | grep -q "^package:${PKG}$" || fail "package $PKG is not present after install" 7
log "verified  : package:${PKG}"

pm_path="$("$ADB_BIN" -s "$SERIAL" shell pm path "$PKG" 2>/dev/null | tr -d '\r')" || true
log "pm path   : $pm_path"

if [ "$LAUNCH" -eq 1 ]; then
  log "\$ $ADB_BIN -s $SERIAL shell am start -W -n $ACTIVITY"
  "$ADB_BIN" -s "$SERIAL" shell am start -W -n "$ACTIVITY" 2>&1 | tr -d '\r' | sed -n '1,20p' || true
fi

log "RESULT: INSTALLED $FLAVOR $VARIANT ($abi) on $SERIAL"
exit 0
