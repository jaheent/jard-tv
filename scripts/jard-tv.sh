#!/usr/bin/env bash
set -euo pipefail

# JardTV — Offline Guided TUI & CLI Helper for Linux / macOS
# Keeps Google Play Store (com.android.vending) and core TV OS services protected.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
CATALOG_FILE="$SCRIPT_DIR/app-catalog.tsv"
LAUNCHER_PKG="com.jardtv.launcher"
LAUNCHER_ACTIVITY="$LAUNCHER_PKG/.MainActivity"

# Hard-protected packages that can NEVER be disabled or uninstalled
PROTECTED_REGEX='^(com\.android\.vending|com\.google\.android\.gms|com\.google\.android\.gsf|com\.android\.tv\.settings|com\.jardtv\.launcher|android|com\.android\.systemui|com\.android\.shell|com\.android\.packageinstaller|com\.google\.android\.packageinstaller|com\.android\.permissioncontroller|com\.google\.android\.permissioncontroller|com\.android\.networkstack.*|com\.android\.providers\..*|com\.google\.android\.inputmethod\..*|com\.realtek\.systemservice|com\.realtek\.power|com\.realtek\.display\.monitor|com\.realtek\.tv|com\.realtek\.tv\.passthrough|com\.realtek\.globalkeyhandler|com\.google\.android\.tv\.remote\.service)$'

BALANCED_DISABLE_PKGS=(
  "com.google.android.apps.tv.launcherx"
  "com.google.android.tvrecommendations"
  "com.google.android.backdrop"
  "com.google.android.videos"
  "com.google.android.youtube.tvmusic"
  "com.google.android.play.games"
  "com.google.android.partnersetup"
  "com.google.android.tungsten.setupwraith"
  "com.google.android.feedback"
  "com.google.android.marvin.talkback"
  "com.android.dreams.basic"
  "com.android.adservices.api"
  "com.android.ondevicepersonalization.services"
  "com.android.federatedcompute.services"
  "com.android.healthconnect.controller"
  "com.android.health.connect.backuprestore"
  "com.android.wallpaperbackup"
)

ASSISTANT_PKGS=("com.google.android.katniss")
CAST_PKGS=("com.google.android.apps.mediashell")
OLD_THIRD_PARTY_LAUNCHERS=("site.navatv.launcher" "com.ansub.tvhome")

ADB_BIN=""
ADB_SERIAL=""
MOCK_MODE=0

# Scanned TV profile (populated dynamically by scan_tv_profile)
TV_MANUFACTURER=""
TV_MODEL=""
TV_RELEASE=""
TV_SDK=0
TV_ABILIST=""
TV_MEM_TOTAL_KB=0
TV_DATA_AVAIL_KB=0
TV_RAM_TIER="STANDARD"
TV_PRESET_LABEL="Balanced"
TV_IS_LEANBACK=1
TV_HOME_HOLDER=""
TV_WM_SIZE=""
TV_WM_DENSITY=""

# Catalog & dynamic runtime lookup maps
declare -A CAT_NAME=()
declare -A CAT_GROUP=()
declare -A CAT_DEFAULT=()
declare -A CAT_NOTE=()
declare -A PKG_RAM_MB=()
declare -A DISCOVERED_HOME_PKGS=()

usage() {
  cat <<'EOF'
JardTV — Offline Android TV Detox & Launcher Installer

Usage:
  ./scripts/jard-tv.sh                                   Start interactive guided TUI tour
  ./scripts/jard-tv.sh --mock                            Preview TUI tour with simulated RMI41F packages
  ./scripts/jard-tv.sh tui                               Start interactive guided TUI tour
  ./scripts/jard-tv.sh inspect [ip[:port]]               Dump RAM, /data, and package list
  ./scripts/jard-tv.sh apply [options] [ip[:port]]       Non-interactive detox + APK install
  ./scripts/jard-tv.sh restore [options] [ip[:port]]     Re-enable disabled packages
  ./scripts/jard-tv.sh catalog-check                     Validate offline app catalog

Apply options:
  --dry-run                Preview actions without changing the TV
  --no-assistant           Also disable Google Assistant (Katniss)
  --no-cast                Also disable Chromecast Built-In
  --clean-old-launchers    Remove site.navatv.launcher and com.ansub.tvhome
  --apk PATH               Custom path to JardTV APK

Restore options:
  --file PATH              Restore packages from a specific jard-disabled-*.txt file
  --restore-google-home    Restore Google TV Home as default launcher
  --uninstall-jardtv       Uninstall com.jardtv.launcher after restoring
EOF
}

log() { printf '[jard-tv] %s\n' "$*"; }
die() { printf '[jard-tv] ERROR: %s\n' "$*" >&2; exit 1; }

resolve_adb() {
  if command -v adb >/dev/null 2>&1; then
    ADB_BIN="$(command -v adb)"
  elif [[ -x "$REPO_ROOT/platform-tools/adb" ]]; then
    ADB_BIN="$REPO_ROOT/platform-tools/adb"
  elif [[ -x "$SCRIPT_DIR/platform-tools/adb" ]]; then
    ADB_BIN="$SCRIPT_DIR/platform-tools/adb"
  else
    ADB_BIN=""
  fi
}

require_adb() {
  if [[ "$MOCK_MODE" -eq 1 ]]; then
    ADB_BIN="mock-adb"
    return 0
  fi
  resolve_adb
  [[ -n "$ADB_BIN" ]] && return 0
  cat <<'EOF'

[jard-tv] ADB (Android Debug Bridge) was not found in PATH or ./platform-tools/.
Install ADB offline or via your package manager:
  Termux (Android): pkg install android-tools
  Arch / Omarchy:   sudo pacman -S android-tools
  Ubuntu / Debian:  sudo apt install adb
  Fedora:           sudo dnf install android-tools
  macOS:            brew install android-platform-tools
  Offline zip:      Extract Android platform-tools into ./platform-tools/
EOF
  exit 1
}

find_local_apk() {
  local abis=()
  if [[ -n "$TV_ABILIST" ]]; then
    IFS=',' read -ra abis <<< "$TV_ABILIST"
  fi

  local dir abi match
  for dir in "$REPO_ROOT/app/build/outputs/apk/release" "$REPO_ROOT" "$SCRIPT_DIR" "$PWD"; do
    [[ -d "$dir" ]] || continue
    for abi in "${abis[@]}"; do
      abi="${abi// /}"
      [[ -z "$abi" ]] && continue
      for match in "$dir/JardTV-${abi}.apk" "$dir/app-${abi}-release.apk"; do
        if [[ -f "$match" ]]; then
          printf '%s' "$match"
          return 0
        fi
      done
    done
  done

  local candidates=(
    "$REPO_ROOT/app/build/outputs/apk/release/app-release.apk"
    "$REPO_ROOT/JardTV.apk"
    "$SCRIPT_DIR/JardTV.apk"
    "$SCRIPT_DIR/app-release.apk"
    "$PWD/JardTV.apk"
    "$PWD/app-release.apk"
  )
  for c in "${candidates[@]}"; do
    if [[ -f "$c" ]]; then
      printf '%s' "$c"
      return 0
    fi
  done
  for dir in "$SCRIPT_DIR" "$PWD" "$REPO_ROOT"; do
    match="$(ls -1t "$dir"/JardTV*.apk "$dir"/jard-tv*.apk 2>/dev/null | head -n 1 || true)"
    if [[ -n "$match" && -f "$match" ]]; then
      printf '%s' "$match"
      return 0
    fi
  done
  return 1
}

load_catalog() {
  [[ -f "$CATALOG_FILE" ]] || die "Missing offline app catalog: $CATALOG_FILE"
  local pkg name group def note
  while IFS=$'\t' read -r pkg name group def note; do
    [[ -z "$pkg" || "$pkg" == \#* ]] && continue
    CAT_NAME["$pkg"]="$name"
    CAT_GROUP["$pkg"]="$group"
    CAT_DEFAULT["$pkg"]="$def"
    CAT_NOTE["$pkg"]="$note"
  done < "$CATALOG_FILE"
}

humanize_pkg() {
  local pkg="$1"
  if [[ -n "${CAT_NAME[$pkg]:-}" ]]; then
    printf '%s' "${CAT_NAME[$pkg]}"
    return
  fi
  local tail="${pkg##*.}"
  printf '%s (%s)' "${tail^}" "$pkg"
}

clear_screen() {
  clear 2>/dev/null || printf '\033[2J\033[H'
}

adb_s() { "$ADB_BIN" -s "$ADB_SERIAL" "$@"; }

connect_target() {
  require_adb
  local target="${1:-}"
  if [[ -n "$target" ]]; then
    if "$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}' | grep -qxF "$target"; then
      ADB_SERIAL="$target"
    else
      [[ "$target" == *:* ]] || target="${target}:5555"
      log "Connecting to $target..."
      "$ADB_BIN" connect "$target" >/dev/null
      ADB_SERIAL="$target"
    fi
  else
    local count
    count="$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {c++} END {print c+0}')"
    if [[ "$count" -eq 0 ]]; then
      die "No ADB device connected. Pass TV IP (e.g., 192.168.1.50) or run without args for guided TUI."
    elif [[ "$count" -gt 1 ]]; then
      die "Multiple ADB devices connected. Pass explicit ip:port."
    fi
    ADB_SERIAL="$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1; exit}')"
  fi

  local state
  state="$("$ADB_BIN" -s "$ADB_SERIAL" get-state 2>/dev/null || true)"
  [[ "$state" == "device" ]] || die "ADB device $ADB_SERIAL is not ready (state=$state)."
  log "Connected to $ADB_SERIAL ($(adb_s shell getprop ro.product.model | tr -d '\r'))"
}

get_home_holder() {
  if [[ "$MOCK_MODE" -eq 1 ]]; then
    printf '%s' "site.navatv.launcher"
    return
  fi
  if (( TV_SDK >= 29 )); then
    adb_s shell cmd role get-role-holders android.app.role.HOME 2>/dev/null | tr -d '\r'
  else
    adb_s shell "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | tail -n 1 | cut -d/ -f1" | tr -d '\r'
  fi
}

set_home_launcher() {
  if (( TV_SDK >= 29 )); then
    adb_s shell cmd role add-role-holder android.app.role.HOME "$LAUNCHER_PKG"
  else
    adb_s shell cmd package set-home-activity "$LAUNCHER_ACTIVITY"
  fi
}

scan_tv_profile() {
  PKG_RAM_MB=()
  DISCOVERED_HOME_PKGS=()

  if [[ "$MOCK_MODE" -eq 1 ]]; then
    TV_MANUFACTURER="DixonIndia"
    TV_MODEL="RMI41F"
    TV_RELEASE="14"
    TV_SDK=34
    TV_ABILIST="armeabi-v7a,armeabi"
    TV_MEM_TOTAL_KB=939876
    TV_DATA_AVAIL_KB=1677721
    TV_RAM_TIER="LOW"
    TV_PRESET_LABEL="Low-RAM Aggressive-Safe"
    TV_IS_LEANBACK=1
    TV_HOME_HOLDER="site.navatv.launcher"
    TV_WM_SIZE="1280x720"
    TV_WM_DENSITY="213"
    DISCOVERED_HOME_PKGS["com.google.android.apps.tv.launcherx"]=1
    DISCOVERED_HOME_PKGS["site.navatv.launcher"]=1
    DISCOVERED_HOME_PKGS["com.ansub.tvhome"]=1
    PKG_RAM_MB["com.google.android.apps.tv.launcherx"]=198
    PKG_RAM_MB["com.google.android.katniss"]=55
    PKG_RAM_MB["com.google.android.apps.mediashell"]=52
    return 0
  fi

  local props
  props="$(adb_s shell "getprop ro.product.manufacturer; echo '|'; getprop ro.product.model; echo '|'; getprop ro.build.version.release; echo '|'; getprop ro.build.version.sdk; echo '|'; getprop ro.product.cpu.abilist" | tr -d '\r' | tr '\n' ' ')"
  TV_MANUFACTURER="$(awk -F'|' '{gsub(/^ +| +$/,"",$1); print $1}' <<< "$props")"
  TV_MODEL="$(awk -F'|' '{gsub(/^ +| +$/,"",$2); print $2}' <<< "$props")"
  TV_RELEASE="$(awk -F'|' '{gsub(/^ +| +$/,"",$3); print $3}' <<< "$props")"
  TV_SDK="$(awk -F'|' '{gsub(/[^0-9]/,"",$4); print ($4=="" ? 0 : $4)}' <<< "$props")"
  TV_ABILIST="$(awk -F'|' '{gsub(/^ +| +$/,"",$5); print $5}' <<< "$props")"

  (( TV_SDK >= 26 )) || die "Android $TV_RELEASE (SDK $TV_SDK) is below JardTV minSdk 26 (Android 8.0)."

  local features
  features="$(adb_s shell "pm list features 2>/dev/null" | tr -d '\r')"
  if grep -qE 'android\.software\.leanback|android\.hardware\.type\.television' <<< "$features"; then
    TV_IS_LEANBACK=1
  else
    TV_IS_LEANBACK=0
    log "WARN: Target device does not advertise Android TV / Leanback features."
  fi

  TV_MEM_TOTAL_KB="$(adb_s shell "awk '/MemTotal:/ {print \$2}' /proc/meminfo" | tr -d '\r' | tr -cd '0-9')"
  TV_MEM_TOTAL_KB="${TV_MEM_TOTAL_KB:-0}"
  if (( TV_MEM_TOTAL_KB > 0 && TV_MEM_TOTAL_KB <= 1258291 )); then
    TV_RAM_TIER="LOW"
    TV_PRESET_LABEL="Low-RAM Aggressive-Safe"
  else
    TV_RAM_TIER="STANDARD"
    TV_PRESET_LABEL="Balanced"
  fi

  TV_DATA_AVAIL_KB="$(adb_s shell "df -k /data | awk 'NR==2 {print \$4}'" | tr -d '\r' | tr -cd '0-9')"
  TV_DATA_AVAIL_KB="${TV_DATA_AVAIL_KB:-0}"
  if (( TV_DATA_AVAIL_KB > 0 && TV_DATA_AVAIL_KB < 102400 )); then
    log "Low /data space ($((TV_DATA_AVAIL_KB / 1024)) MB free). Trimming caches before install..."
    adb_s shell "pm trim-caches 500M" >/dev/null 2>&1 || true
    TV_DATA_AVAIL_KB="$(adb_s shell "df -k /data | awk 'NR==2 {print \$4}'" | tr -d '\r' | tr -cd '0-9')"
    TV_DATA_AVAIL_KB="${TV_DATA_AVAIL_KB:-0}"
    if (( TV_DATA_AVAIL_KB > 0 && TV_DATA_AVAIL_KB < 25600 )); then
      die "Insufficient /data free space ($((TV_DATA_AVAIL_KB / 1024)) MB). Free at least 25 MB first."
    fi
  fi

  TV_WM_SIZE="$(adb_s shell "wm size 2>/dev/null | tail -n 1 | awk '{print \$NF}'" | tr -d '\r')"
  TV_WM_DENSITY="$(adb_s shell "wm density 2>/dev/null | tail -n 1 | awk '{print \$NF}'" | tr -d '\r')"
  TV_HOME_HOLDER="$(get_home_holder)"

  # Discover all HOME launcher packages dynamically
  local home_pkg
  while IFS= read -r home_pkg; do
    [[ -n "$home_pkg" && "$home_pkg" != "$LAUNCHER_PKG" ]] && DISCOVERED_HOME_PKGS["$home_pkg"]=1
  done < <(adb_s shell "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null" | tr -d '\r' | grep '/' | cut -d/ -f1 | sort -u)

  # Capture live RAM usage per package (summed across sub-processes)
  local proc_pkg proc_kb
  while IFS=$'\t' read -r proc_pkg proc_kb; do
    [[ -z "$proc_pkg" || -z "$proc_kb" ]] && continue
    local mb=$(( (proc_kb + 512) / 1024 ))
    PKG_RAM_MB["$proc_pkg"]=$(( ${PKG_RAM_MB[$proc_pkg]:-0} + mb ))
  done < <(adb_s shell "dumpsys meminfo 2>/dev/null" | tr -d '\r' | awk '
    /Total RSS by process:/ { in_rss=1; next }
    in_rss && /^$/ { exit }
    in_rss && /K:/ {
      gsub(/,/, "", $1);
      kb = $1 + 0;
      proc = $2;
      sub(/:.*/, "", proc);
      if (proc ~ /\./) print proc "\t" kb;
    }')
}

print_metrics() {
  local label="$1"
  log "--- $label ---"
  adb_s shell "grep -E 'MemTotal|MemAvailable|MemFree' /proc/meminfo" | tr -d '\r'
  adb_s shell "df -h /data" | tr -d '\r'
  log "HOME role: $(get_home_holder)"
}

cmd_catalog_check() {
  load_catalog
  local count="${#CAT_NAME[@]}"
  local protected_hits=0
  for pkg in "${!CAT_NAME[@]}"; do
    if [[ "$pkg" =~ $PROTECTED_REGEX ]]; then
      printf 'ERROR: Protected package listed in catalog: %s\n' "$pkg" >&2
      protected_hits=$((protected_hits + 1))
    fi
  done
  [[ "$protected_hits" -eq 0 ]] || exit 1
  log "Catalog OK: $count human-readable package entries validated, 0 protected conflicts."
}

cmd_inspect() {
  local target="${1:-}"
  connect_target "$target"

  local ts report
  ts="$(date +%Y%m%d-%H%M%S)"
  report="$REPO_ROOT/jard-report-$ts.txt"

  {
    echo "=== JardTV Inspection Report ($ts) ==="
    echo "Device: $(adb_s shell getprop ro.product.manufacturer | tr -d '\r') / $(adb_s shell getprop ro.product.model | tr -d '\r')"
    echo "Android: $(adb_s shell getprop ro.build.version.release | tr -d '\r') (SDK $(adb_s shell getprop ro.build.version.sdk | tr -d '\r'))"
    echo "HOME role: $(adb_s shell cmd role get-role-holders android.app.role.HOME | tr -d '\r')"
    echo ""
    echo "=== Memory ==="
    adb_s shell "grep -E 'MemTotal|MemAvailable|MemFree|SwapTotal|SwapFree' /proc/meminfo" | tr -d '\r'
    echo ""
    echo "=== Storage (/data) ==="
    adb_s shell "df -h /data" | tr -d '\r'
    echo ""
    echo "=== User Packages (-3) ==="
    adb_s shell "pm list packages -3" | tr -d '\r' | sort
    echo ""
    echo "=== Disabled Packages (-d) ==="
    adb_s shell "pm list packages -d" | tr -d '\r' | sort
    echo ""
    echo "=== System Packages (-s) ==="
    adb_s shell "pm list packages -s" | tr -d '\r' | sort
  } > "$report"

  print_metrics "Baseline"
  log "Saved full package & memory dump to $report"
}

apply_selected_packages() {
  local apk_path="$1"
  shift
  local -a selected_pkgs=("$@")

  local user_pkgs
  user_pkgs="$(adb_s shell pm list packages -3 | tr -d '\r' | sed 's/^package://')"

  print_metrics "Before Detox"

  if [[ -n "$apk_path" && -f "$apk_path" ]]; then
    log "Installing $apk_path..."
    adb_s install -r "$apk_path"
    log "Assigning HOME launcher to $LAUNCHER_PKG (SDK $TV_SDK)..."
    set_home_launcher
    log "Launching $LAUNCHER_ACTIVITY to verify startup..."
    adb_s shell am start -W -n "$LAUNCHER_ACTIVITY"
  else
    log "Skipping APK install (no local APK selected)."
  fi

  local ts disabled_log
  ts="$(date +%Y%m%d-%H%M%S)"
  disabled_log="$REPO_ROOT/jard-disabled-$ts.txt"
  : > "$disabled_log"

  local holders
  holders="$(get_home_holder)"

  for pkg in "${selected_pkgs[@]}"; do
    [[ -z "$pkg" ]] && continue
    if [[ "$pkg" =~ $PROTECTED_REGEX ]]; then
      log "SKIP protected package: $pkg"
      continue
    fi
    if grep -qxF "$pkg" <<< "$user_pkgs"; then
      if [[ "${CAT_GROUP[$pkg]:-}" == "OLD_LAUNCHER" && "$holders" != *"$LAUNCHER_PKG"* ]]; then
        log "SKIP old launcher $pkg because $LAUNCHER_PKG is not active HOME."
        continue
      fi
      log "Uninstalling user app: $(humanize_pkg "$pkg") [$pkg]..."
      adb_s uninstall "$pkg" >/dev/null 2>&1 || adb_s shell pm uninstall --user 0 "$pkg" >/dev/null 2>&1 || log "WARN: failed to uninstall $pkg"
    else
      log "Disabling system app: $(humanize_pkg "$pkg") [$pkg]..."
      if adb_s shell pm disable-user --user 0 "$pkg" >/dev/null 2>&1; then
        adb_s shell pm clear "$pkg" >/dev/null 2>&1 || true
        echo "$pkg" >> "$disabled_log"
      else
        log "WARN: failed to disable $pkg"
      fi
    fi
  done

  log "Trimming app caches..."
  adb_s shell pm trim-caches 1000M >/dev/null 2>&1 || true
  log "Recorded disabled system packages in $disabled_log (use 'restore' to revert)."
  print_metrics "After Detox"
}

cmd_apply() {
  load_catalog
  local dry_run=0 no_assistant=0 no_cast=0 clean_old=0
  local apk_path="" target=""

  while [[ $# -gt 0 ]]; do
    case "$1" in
      --dry-run) dry_run=1; shift ;;
      --no-assistant) no_assistant=1; shift ;;
      --no-cast) no_cast=1; shift ;;
      --clean-old-launchers) clean_old=1; shift ;;
      --apk) apk_path="${2:-}"; shift 2 ;;
      -h|--help) usage; exit 0 ;;
      *) target="$1"; shift ;;
    esac
  done

  if [[ -z "$apk_path" ]]; then
    apk_path="$(find_local_apk || true)"
  fi
  [[ -n "$apk_path" && -f "$apk_path" ]] || die "APK not found. Build with ./gradlew assembleRelease or pass --apk PATH."
  connect_target "$target"
  scan_tv_profile
  log "Scanned TV: $TV_MANUFACTURER $TV_MODEL | Android $TV_RELEASE (SDK $TV_SDK) | ABI: $TV_ABILIST | RAM: $((TV_MEM_TOTAL_KB / 1024)) MiB ($TV_PRESET_LABEL) | Free: $((TV_DATA_AVAIL_KB / 1024)) MB"

  local installed_pkgs
  installed_pkgs="$(adb_s shell pm list packages -e | tr -d '\r' | sed 's/^package://')"

  local -a candidates=("${BALANCED_DISABLE_PKGS[@]}")
  [[ "$no_assistant" -eq 1 ]] && candidates+=("${ASSISTANT_PKGS[@]}")
  [[ "$no_cast" -eq 1 ]] && candidates+=("${CAST_PKGS[@]}")
  [[ "$clean_old" -eq 1 ]] && candidates+=("${OLD_THIRD_PARTY_LAUNCHERS[@]}")

  local -a matched=()
  for pkg in "${candidates[@]}"; do
    grep -qxF "$pkg" <<< "$installed_pkgs" && matched+=("$pkg")
  done

  if [[ "$dry_run" -eq 1 ]]; then
    print_metrics "Before Detox (Dry Run)"
    log "[DRY RUN] Would install $apk_path and set $LAUNCHER_PKG as HOME"
    for pkg in "${matched[@]}"; do
      log "[DRY RUN] Would remove/disable: $(humanize_pkg "$pkg") [$pkg]"
    done
    return 0
  fi

  apply_selected_packages "$apk_path" "${matched[@]}"
}

cmd_restore() {
  local file="" restore_google=0 uninstall_self=0 target=""
  while [[ $# -gt 0 ]]; do
    case "$1" in
      --file) file="${2:-}"; shift 2 ;;
      --restore-google-home) restore_google=1; shift ;;
      --uninstall-jardtv) uninstall_self=1; shift ;;
      -h|--help) usage; exit 0 ;;
      *) target="$1"; shift ;;
    esac
  done

  connect_target "$target"
  scan_tv_profile

  if [[ -z "$file" ]]; then
    file="$(ls -1t "$REPO_ROOT"/jard-disabled-*.txt 2>/dev/null | head -n 1 || true)"
  fi

  local -a to_enable=()
  if [[ -n "$file" && -f "$file" ]]; then
    log "Restoring packages listed in $file..."
    mapfile -t to_enable < "$file"
  else
    log "No disabled-packages log found; re-enabling default detox list..."
    to_enable=("${BALANCED_DISABLE_PKGS[@]}" "${ASSISTANT_PKGS[@]}" "${CAST_PKGS[@]}")
  fi

  for pkg in "${to_enable[@]}"; do
    [[ -z "$pkg" ]] && continue
    log "Re-enabling $pkg..."
    adb_s shell pm enable "$pkg" >/dev/null 2>&1 || true
  done

  if [[ "$restore_google" -eq 1 ]]; then
    log "Restoring Google TV Home role..."
    if (( TV_SDK >= 29 )); then
      adb_s shell cmd role add-role-holder android.app.role.HOME com.google.android.apps.tv.launcherx || true
    else
      adb_s shell cmd package set-home-activity com.google.android.apps.tv.launcherx/.home.HomeActivity || true
    fi
  fi

  if [[ "$uninstall_self" -eq 1 ]]; then
    log "Uninstalling $LAUNCHER_PKG..."
    adb_s uninstall "$LAUNCHER_PKG" >/dev/null 2>&1 || adb_s shell pm uninstall --user 0 "$LAUNCHER_PKG" || true
  fi

  print_metrics "After Restore"
}

tui_guided_connect() {
  require_adb
  clear_screen
  cat <<'EOF'
====================================================================
  JardTV Guided Setup — Step 1/3: Connect to Your Android TV
====================================================================

How to enable ADB Debugging on your Android TV (offline, local Wi-Fi):
  1. Open TV Settings -> System -> About
  2. Click "Android TV OS build" 7 times until Developer Mode unlocks
  3. Go back to System -> Developer Options
  4. Enable "USB debugging" (or "Network / Wireless debugging")
  5. Note your TV's IP address in Settings -> Network & Internet

EOF
  if [[ "$MOCK_MODE" -eq 1 ]]; then
    ADB_SERIAL="192.168.1.50:5555 (MOCK RMI41F)"
    log "[MOCK] Simulated connection to $ADB_SERIAL"
    scan_tv_profile
    read -r -p "Press Enter to continue to Step 2 (App Checklist)..." _
    return 0
  fi
  local -a existing=()
  mapfile -t existing < <("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')

  if [[ "${#existing[@]}" -gt 0 ]]; then
    echo "Detected already-connected ADB device(s):"
    local i
    for i in "${!existing[@]}"; do
      printf '  %d) %s\n' "$((i + 1))" "${existing[$i]}"
    done
    printf '  N) Connect a new TV IP address\n\n'
    read -r -p "Select device number [1] or N: " pick
    pick="${pick:-1}"
    if (( pick >= 1 && pick <= ${#existing[@]} )); then
      ADB_SERIAL="${existing[$((pick - 1))]}"
      log "Using connected TV: $ADB_SERIAL"
      scan_tv_profile
      return 0
    fi
  fi

  read -r -p "Enter TV IP address (e.g. 192.168.1.50 or 192.168.1.50:36405): " tv_ip
  [[ -n "$tv_ip" ]] || die "No TV IP provided."
  [[ "$tv_ip" == *:* ]] || tv_ip="${tv_ip}:5555"
  echo ""
  echo "Watch your TV screen and select 'Always allow from this computer' if prompted..."
  "$ADB_BIN" connect "$tv_ip"
  ADB_SERIAL="$tv_ip"
  sleep 1
  local state
  state="$("$ADB_BIN" -s "$ADB_SERIAL" get-state 2>/dev/null || true)"
  [[ "$state" == "device" ]] || die "Could not authorize $ADB_SERIAL (state=$state). Accept prompt on TV and retry."
  scan_tv_profile
}

tui_interactive_checklist() {
  load_catalog

  local enabled_all user_pkgs
  if [[ "$MOCK_MODE" -eq 1 ]]; then
    enabled_all="$(printf '%s\n' \
      com.amazon.amazonvideo.livingroom com.android.adservices.api com.android.dreams.basic \
      com.android.vending com.ansub.tvhome com.google.android.apps.mediashell \
      com.google.android.apps.tv.launcherx com.google.android.gms com.google.android.katniss \
      com.google.android.tungsten.setupwraith com.google.android.youtube.tv \
      com.google.android.youtube.tvmusic com.graymatrix.did com.mxtech.videoplayer.television \
      com.netflix.ninja com.realtek.menu com.sonyliv in.startv.hotstar org.videolan.vlc \
      site.navatv.launcher)"
    user_pkgs="$(printf '%s\n' \
      com.ansub.tvhome com.graymatrix.did com.mxtech.videoplayer.television \
      com.sonyliv in.startv.hotstar org.videolan.vlc site.navatv.launcher)"
  else
    enabled_all="$(adb_s shell pm list packages -e | tr -d '\r' | sed 's/^package://' | sort)"
    user_pkgs="$(adb_s shell pm list packages -3 | tr -d '\r' | sed 's/^package://' | sort)"
  fi

  local -a curated_pkgs=()
  local -a advanced_pkgs=()
  declare -A CHECKED=()

  local pkg
  while IFS= read -r pkg; do
    [[ -z "$pkg" ]] && continue
    [[ "$pkg" =~ $PROTECTED_REGEX ]] && continue
    if [[ -n "${DISCOVERED_HOME_PKGS[$pkg]:-}" && -z "${CAT_NAME[$pkg]:-}" ]]; then
      CAT_NAME["$pkg"]="$(humanize_pkg "$pkg")"
      CAT_GROUP["$pkg"]="OLD_LAUNCHER"
      CAT_DEFAULT["$pkg"]=1
      CAT_NOTE["$pkg"]="Detected HOME launcher"
    fi
    if [[ -n "${CAT_NAME[$pkg]:-}" ]]; then
      curated_pkgs+=("$pkg")
      local def="${CAT_DEFAULT[$pkg]:-0}"
      if [[ "$TV_RAM_TIER" == "LOW" && "$pkg" == "com.google.android.tts" ]]; then
        def=1
      fi
      CHECKED["$pkg"]="$def"
    elif grep -qxF "$pkg" <<< "$user_pkgs"; then
      curated_pkgs+=("$pkg")
      CHECKED["$pkg"]=0
    else
      advanced_pkgs+=("$pkg")
      CHECKED["$pkg"]=0
    fi
  done <<< "$enabled_all"

  # Sort curated list: default-checked + active RAM hogs first, then alphabetical
  if [[ "${#curated_pkgs[@]}" -gt 1 ]]; then
    mapfile -t curated_pkgs < <(
      for p in "${curated_pkgs[@]}"; do
        printf '%d\t%06d\t%s\n' "${CHECKED[$p]:-0}" "${PKG_RAM_MB[$p]:-0}" "$p"
      done | sort -t$'\t' -k1,1nr -k2,2nr -k3,3 | cut -f3
    )
  fi

  local show_advanced=0
  local cursor=0
  local scroll=0
  local view_rows=14

  # Save terminal settings and restore on exit
  local saved_stty
  saved_stty="$(stty -g)"
  trap 'stty "$saved_stty" 2>/dev/null || true; tput cnorm 2>/dev/null || true' RETURN
  tput civis 2>/dev/null || true

  while true; do
    local -a active_list=("${curated_pkgs[@]}")
    if [[ "$show_advanced" -eq 1 ]]; then
      active_list+=("${advanced_pkgs[@]}")
    fi
    local total="${#active_list[@]}"
    (( total == 0 )) && break
    (( cursor >= total )) && cursor=$((total - 1))
    (( cursor < 0 )) && cursor=0
    (( cursor < scroll )) && scroll="$cursor"
    (( cursor >= scroll + view_rows )) && scroll=$((cursor - view_rows + 1))

    local selected_count=0
    for p in "${active_list[@]}"; do
      [[ "${CHECKED[$p]:-0}" == "1" ]] && selected_count=$((selected_count + 1))
    done

    clear_screen
    printf '=============================================================================\n'
    printf '  JardTV Dynamic Checklist — %s %s (SDK %d | %s | %d MiB RAM | %s)\n' \
      "$TV_MANUFACTURER" "$TV_MODEL" "$TV_SDK" "$TV_ABILIST" "$((TV_MEM_TOTAL_KB / 1024))" "$TV_PRESET_LABEL"
    printf '  Selected: %d  |  /data free: %d MB  |  Manual Override: %s\n' \
      "$selected_count" "$((TV_DATA_AVAIL_KB / 1024))" "$([[ "$show_advanced" -eq 1 ]] && echo ON || echo OFF)"
    printf '=============================================================================\n'
    printf '  [Up/Down or j/k] Move   [Space] Toggle   [a] Manual Override (%d sys)\n' "${#advanced_pkgs[@]}"
    printf '  [r] Reset Preset        [Enter] Continue [q] Cancel\n'
    printf -- '-----------------------------------------------------------------------------\n'

    local end=$((scroll + view_rows))
    (( end > total )) && end="$total"
    local idx
    for (( idx = scroll; idx < end; idx++ )); do
      local p="${active_list[$idx]}"
      local mark="[ ]"
      [[ "${CHECKED[$p]:-0}" == "1" ]] && mark="[x]"
      local pointer="  "
      [[ "$idx" -eq "$cursor" ]] && pointer="> "
      local tag="${CAT_GROUP[$p]:-}"
      if [[ -z "$tag" ]]; then
        if grep -qxF "$p" <<< "$user_pkgs"; then tag="USER"; else tag="ADVANCED"; fi
      fi
      local name
      name="$(humanize_pkg "$p")"
      local note="${CAT_NOTE[$p]:-$p}"
      local ram="${PKG_RAM_MB[$p]:-0}"
      if (( ram > 0 )); then
        note="[${ram} MB] $note"
      fi
      printf '%s%s [%-12s] %-30.30s  %s\n' "$pointer" "$mark" "$tag" "$name" "$note"
    done
    printf -- '-----------------------------------------------------------------------------\n'
    printf '  Showing %d-%d of %d (Protected OS apps & Play Store are locked safe)\n' \
      "$((scroll + 1))" "$end" "$total"

    local key=""
    IFS= read -rsn1 key || true
    if [[ "$key" == $'\x1b' ]]; then
      local seq=""
      IFS= read -rsn2 -t 0.1 seq || true
      case "$seq" in
        "[A") cursor=$((cursor - 1)) ;;
        "[B") cursor=$((cursor + 1)) ;;
      esac
    else
      case "$key" in
        k|K) cursor=$((cursor - 1)) ;;
        j|J) cursor=$((cursor + 1)) ;;
        " ")
          local cur_pkg="${active_list[$cursor]}"
          if [[ "${CHECKED[$cur_pkg]:-0}" == "1" ]]; then
            CHECKED["$cur_pkg"]=0
          else
            CHECKED["$cur_pkg"]=1
          fi
          ;;
        a|A)
          show_advanced=$((1 - show_advanced))
          ;;
        r|R)
          for p in "${curated_pkgs[@]}"; do CHECKED["$p"]="${CAT_DEFAULT[$p]:-0}"; done
          for p in "${advanced_pkgs[@]}"; do CHECKED["$p"]=0; done
          ;;
        q|Q)
          TUI_SELECTED_PKGS=()
          return 1
          ;;
        "")
          TUI_SELECTED_PKGS=()
          for p in "${active_list[@]}"; do
            [[ "${CHECKED[$p]:-0}" == "1" ]] && TUI_SELECTED_PKGS+=("$p")
          done
          return 0
          ;;
      esac
    fi
  done
}

cmd_tui() {
  require_adb
  clear || true
  cat <<'EOF'
====================================================================
  JardTV — Offline Android TV Detox & Launcher Wizard (Linux/macOS)
====================================================================
  1) Start Guided Detox Tour (ADB Connect -> App Checklist -> Install)
  2) Undo / Restore Previously Disabled TV Packages
  3) Inspect TV Baseline (RAM, Storage, Package Dump)
  4) Quit
EOF
  echo ""
  read -r -p "Choose an option [1]: " choice
  choice="${choice:-1}"

  case "$choice" in
    1)
      tui_guided_connect
      TUI_SELECTED_PKGS=()
      if ! tui_interactive_checklist; then
        log "Cancelled by user. No changes were made to the TV."
        return 0
      fi

      clear_screen
      echo "===================================================================="
      echo "  JardTV Guided Setup — Step 3/3: Confirm & Apply"
      echo "===================================================================="
      local apk_path
      apk_path="$(find_local_apk || true)"
      if [[ -n "$apk_path" ]]; then
        echo "  Local APK found: $apk_path"
      else
        echo "  Local APK not found in release output or ./JardTV.apk."
        read -r -p "  Enter path to JardTV APK (or press Enter to skip install): " apk_path
      fi
      echo "  Selected apps to disable/remove: ${#TUI_SELECTED_PKGS[@]}"
      echo ""
      read -r -p "Proceed with applying detox to $ADB_SERIAL? [Y/n]: " confirm
      confirm="${confirm:-Y}"
      if [[ "$confirm" =~ ^[Yy]$ ]]; then
        if [[ "$MOCK_MODE" -eq 1 ]]; then
          log "[MOCK] Would install ${apk_path:-<none>}, set HOME=$LAUNCHER_PKG, and disable/remove ${#TUI_SELECTED_PKGS[@]} packages."
        else
          apply_selected_packages "$apk_path" "${TUI_SELECTED_PKGS[@]}"
        fi
      else
        log "Aborted. No changes were made."
      fi
      ;;
    2)
      tui_guided_connect
      read -r -p "Also restore Google TV Home as default launcher? [Y/n]: " rg
      rg="${rg:-Y}"
      read -r -p "Also uninstall JardTV ($LAUNCHER_PKG)? [y/N]: " uj
      local -a r_args=()
      [[ "$rg" =~ ^[Yy]$ ]] && r_args+=(--restore-google-home)
      [[ "$uj" =~ ^[Yy]$ ]] && r_args+=(--uninstall-jardtv)
      cmd_restore "${r_args[@]}" "$ADB_SERIAL"
      ;;
    3)
      tui_guided_connect
      cmd_inspect "$ADB_SERIAL"
      ;;
    4)
      exit 0
      ;;
    *)
      die "Invalid menu option: $choice"
      ;;
  esac
}

main() {
  if [[ "${1:-}" == "--mock" ]]; then
    MOCK_MODE=1
    shift
  fi
  local subcmd="${1:-tui}"
  shift || true
  case "$subcmd" in
    tui) cmd_tui "$@" ;;
    inspect) cmd_inspect "$@" ;;
    apply) cmd_apply "$@" ;;
    restore) cmd_restore "$@" ;;
    catalog-check) cmd_catalog_check "$@" ;;
    -h|--help) usage ;;
    *) die "Unknown subcommand: $subcmd (run --help for usage)" ;;
  esac
}

main "$@"
