<#
.SYNOPSIS
  JardTV Offline Guided TUI & ADB Helper for Windows (invoked via jard-tv.bat)
.DESCRIPTION
  Guides users through connecting to Android TV via ADB, selecting apps from a
  human-readable offline checklist (with Manual Override toggle), installing the
  JardTV APK, reclaiming RAM/storage, and restoring disabled packages.
#>

param(
    [Parameter(Position = 0)]
    [string]$Subcommand = "tui",
    [string]$Target = "",
    [string]$ApkPath = "",
    [switch]$RestoreGoogleHome,
    [switch]$UninstallJardTv
)

$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RepoRoot = Split-Path -Parent $ScriptDir
$LauncherPkg = "com.jardtv.launcher"
$LauncherActivity = "$LauncherPkg/.MainActivity"

$ProtectedRegex = '^(com\.android\.vending|com\.google\.android\.gms|com\.google\.android\.gsf|com\.android\.tv\.settings|com\.jardtv\.launcher|android|com\.android\.systemui|com\.android\.shell|com\.android\.packageinstaller|com\.google\.android\.packageinstaller|com\.android\.permissioncontroller|com\.google\.android\.permissioncontroller|com\.android\.networkstack.*|com\.android\.providers\..*|com\.google\.android\.inputmethod\..*|com\.realtek\.systemservice|com\.realtek\.power|com\.realtek\.display\.monitor|com\.realtek\.tv|com\.realtek\.tv\.passthrough|com\.realtek\.globalkeyhandler|com\.google\.android\.tv\.remote\.service)$'

function Resolve-Adb {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $localCandidates = @(
        (Join-Path $RepoRoot "platform-tools\adb.exe"),
        (Join-Path $ScriptDir "platform-tools\adb.exe"),
        (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe")
    )
    foreach ($p in $localCandidates) {
        if (Test-Path $p) { return $p }
    }
    return $null
}

function Require-Adb {
    $adb = Resolve-Adb
    if ($adb) { return $adb }
    Write-Host ""
    Write-Host "[jard-tv] ADB (adb.exe) was not found in PATH or .\platform-tools\." -ForegroundColor Yellow
    Write-Host "Offline / Local setup options on Windows:"
    Write-Host "  1. Extract Android SDK Platform-Tools zip into: $RepoRoot\platform-tools\"
    Write-Host "  2. Or install via winget: winget install Google.PlatformTools"
    Write-Host "  3. Re-run jard-tv.bat once adb.exe is available."
    exit 1
}

function Find-LocalApk($abiList = "") {
    $abis = @()
    if (-not [string]::IsNullOrWhiteSpace($abiList)) {
        $abis = $abiList -split "," | ForEach-Object { $_.Trim() } | Where-Object { $_ }
    }
    $dirs = @(
        (Join-Path $RepoRoot "app\build\outputs\apk\release"),
        $RepoRoot,
        $ScriptDir,
        (Get-Location).Path
    )
    foreach ($dir in $dirs) {
        if (-not (Test-Path $dir)) { continue }
        foreach ($abi in $abis) {
            foreach ($name in @("JardTV-$abi.apk", "app-$abi-release.apk")) {
                $p = Join-Path $dir $name
                if (Test-Path $p) { return $p }
            }
        }
    }
    $candidates = @(
        (Join-Path $RepoRoot "app\build\outputs\apk\release\app-release.apk"),
        (Join-Path $RepoRoot "JardTV.apk"),
        (Join-Path $ScriptDir "JardTV.apk"),
        (Join-Path $ScriptDir "app-release.apk"),
        (Join-Path (Get-Location).Path "JardTV.apk"),
        (Join-Path (Get-Location).Path "app-release.apk")
    )
    foreach ($c in $candidates) {
        if (Test-Path $c) { return $c }
    }
    return ""
}

function Get-HomeHolder($adb, $serial, [int]$sdk) {
    if ($sdk -ge 29) {
        return (& $adb -s $serial shell "cmd role get-role-holders android.app.role.HOME" 2>$null).Trim()
    }
    $raw = (& $adb -s $serial shell "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME" 2>$null | Select-Object -Last 1).Trim()
    if ($raw -match "^([^/]+)/") { return $Matches[1] }
    return ""
}

function Set-HomeLauncher($adb, $serial, [int]$sdk) {
    if ($sdk -ge 29) {
        & $adb -s $serial shell "cmd role add-role-holder android.app.role.HOME $LauncherPkg"
    } else {
        & $adb -s $serial shell "cmd package set-home-activity $LauncherActivity"
    }
}

function Get-TvProfile($adb, $serial) {
    $manufacturer = (& $adb -s $serial shell "getprop ro.product.manufacturer").Trim()
    $model = (& $adb -s $serial shell "getprop ro.product.model").Trim()
    $release = (& $adb -s $serial shell "getprop ro.build.version.release").Trim()
    $sdkStr = (& $adb -s $serial shell "getprop ro.build.version.sdk").Trim()
    $sdk = 0
    [void][int]::TryParse($sdkStr, [ref]$sdk)
    if ($sdk -lt 26) {
        throw "Android $release (SDK $sdk) is below JardTV minSdk 26 (Android 8.0)."
    }
    $abiList = (& $adb -s $serial shell "getprop ro.product.cpu.abilist").Trim()

    $features = (& $adb -s $serial shell "pm list features" 2>$null) -join "`n"
    if ($features -notmatch "android\.software\.leanback|android\.hardware\.type\.television") {
        Write-Host "[jard-tv] WARN: Target device does not advertise Android TV / Leanback features." -ForegroundColor Yellow
    }

    $memLine = (& $adb -s $serial shell "grep MemTotal /proc/meminfo")
    $memKb = 0L
    if ($memLine -match "(\d+)") { $memKb = [long]$Matches[1] }
    $ramTier = if ($memKb -gt 0 -and $memKb -le 1258291) { "LOW" } else { "STANDARD" }
    $presetLabel = if ($ramTier -eq "LOW") { "Low-RAM Aggressive-Safe" } else { "Balanced" }

    $dfLine = (& $adb -s $serial shell "df -k /data" | Select-Object -Skip 1 | Select-Object -First 1)
    $dataAvailKb = 0L
    if ($dfLine -match "\s+(\d+)\s+\d+%\s+") { $dataAvailKb = [long]$Matches[1] }
    if ($dataAvailKb -gt 0 -and $dataAvailKb -lt 102400) {
        Write-Host "[jard-tv] Low /data space ($([math]::Floor($dataAvailKb / 1024)) MB free). Trimming caches..." -ForegroundColor Yellow
        & $adb -s $serial shell "pm trim-caches 500M" 2>$null | Out-Null
        $dfLine2 = (& $adb -s $serial shell "df -k /data" | Select-Object -Skip 1 | Select-Object -First 1)
        if ($dfLine2 -match "\s+(\d+)\s+\d+%\s+") { $dataAvailKb = [long]$Matches[1] }
        if ($dataAvailKb -gt 0 -and $dataAvailKb -lt 25600) {
            throw "Insufficient /data free space ($([math]::Floor($dataAvailKb / 1024)) MB). Free at least 25 MB first."
        }
    }

    $discoveredHomes = [System.Collections.Generic.HashSet[string]]::new()
    $homeActs = & $adb -s $serial shell "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME" 2>$null
    foreach ($line in $homeActs) {
        if ($line.Trim() -match "^([a-zA-Z0-9._]+)/") {
            $hp = $Matches[1]
            if ($hp -ne $LauncherPkg) { [void]$discoveredHomes.Add($hp) }
        }
    }

    $ramMap = @{}
    $inRss = $false
    foreach ($line in (& $adb -s $serial shell "dumpsys meminfo" 2>$null)) {
        $t = $line.Trim()
        if ($t -like "Total RSS by process:*") { $inRss = $true; continue }
        if ($inRss -and [string]::IsNullOrWhiteSpace($t)) { break }
        if ($inRss -and $t -match "^([\d,]+)K:\s+([^\s:]+)") {
            $kb = [long]($Matches[1] -replace ",", "")
            $pkg = $Matches[2]
            if ($pkg -match "\.") {
                $mb = [int][math]::Round($kb / 1024.0)
                if ($ramMap.ContainsKey($pkg)) { $ramMap[$pkg] += $mb } else { $ramMap[$pkg] = $mb }
            }
        }
    }

    return [PSCustomObject]@{
        Manufacturer = $manufacturer; Model = $model; Release = $release; Sdk = $sdk;
        AbiList = $abiList; MemTotalMb = [int][math]::Floor($memKb / 1024);
        DataFreeMb = [int][math]::Floor($dataAvailKb / 1024);
        RamTier = $ramTier; PresetLabel = $presetLabel;
        DiscoveredHomes = $discoveredHomes; RamMap = $ramMap
    }
}

function Load-Catalog {
    $raw = @'
com.google.android.apps.tv.launcherx	Google TV Home (Stock)	STOCK_HOME	1	Removes stock feed & ~198 MB RAM
com.google.android.tvlauncher	Android TV Home (Stock)	STOCK_HOME	1	Stock Android TV launcher
com.mitv.tvhome	Xiaomi PatchWall Launcher	STOCK_HOME	1	OEM stock launcher
com.tcl.launcher	TCL TV Launcher	STOCK_HOME	1	OEM stock launcher
com.hisense.tv.launcher	Hisense VIDAA/TV Launcher	STOCK_HOME	1	OEM stock launcher
com.sony.dtv.homelauncher	Sony Bravia Home Launcher	STOCK_HOME	1	OEM stock launcher
com.detoxtv.launcher	DetoxTV (Previous Build)	STOCK_HOME	1	Earlier JardTV package ID
site.navatv.launcher	NavaTV Launcher (Previous)	STOCK_HOME	1	Old third-party launcher
com.ansub.tvhome	Ansub TV Home (Previous)	STOCK_HOME	1	Old third-party launcher
com.google.android.tvrecommendations	Google TV Recommendations	AD_TELEMETRY	1	Removes home ad feeds
com.android.adservices.api	Android AdServices API	AD_TELEMETRY	1	Ad targeting service
com.android.ondevicepersonalization.services	On-Device Ad Personalization	AD_TELEMETRY	1	Ad profiling service
com.android.federatedcompute.services	Federated Compute Telemetry	AD_TELEMETRY	1	Background ML telemetry
com.google.android.feedback	Google Feedback Agent	AD_TELEMETRY	1	Crash & feedback uploader
com.google.android.partnersetup	Google Partner Setup	AD_TELEMETRY	1	OEM promo setup helper
com.google.android.tungsten.setupwraith	Google TV Setup Wraith	AD_TELEMETRY	1	Post-setup promo wizard
tv.anoki.acr.anokiacroptin	Anoki ACR Tracking	AD_TELEMETRY	1	Automatic content recognition
com.realtek.service.agent	Realtek Service Agent	AD_TELEMETRY	1	OEM telemetry agent
com.realtek.leanbacklauncher.partnercustomizer	Realtek Launcher Customizer	AD_TELEMETRY	1	Stock launcher promo hook
com.realtek.retailmode	Realtek Retail Demo Mode	AD_TELEMETRY	1	Store demo service
com.google.android.backdrop	Google Ambient Screensaver	GOOGLE_BLOAT	1	Background slideshow service
com.google.android.apps.tv.dreamx	Google TV Dream Ambient	GOOGLE_BLOAT	1	Ambient screen daemon
com.android.dreams.basic	Basic Daydream Screensaver	GOOGLE_BLOAT	1	Unused screensaver
com.google.android.videos	Google Play Movies & TV	GOOGLE_BLOAT	1	Legacy store bloat
com.google.android.youtube.tvmusic	YouTube Music (Preinstall)	GOOGLE_BLOAT	1	Unused music stub
com.google.android.play.games	Google Play Games	GOOGLE_BLOAT	1	Unused gaming service
com.google.android.marvin.talkback	Android Accessibility TalkBack	GOOGLE_BLOAT	1	Unused screen reader
com.android.healthconnect.controller	Health Connect Controller	GOOGLE_BLOAT	1	Phone-only health service
com.android.health.connect.backuprestore	Health Connect Backup	GOOGLE_BLOAT	1	Phone-only backup service
com.android.wallpaperbackup	Wallpaper Backup Service	GOOGLE_BLOAT	1	Unused on Android TV
com.android.sharedstoragebackup	Shared Storage Backup	GOOGLE_BLOAT	1	Unused backup agent
com.android.cts.ctsshim	Android CTS Shim	GOOGLE_BLOAT	1	Compatibility test stub
com.android.cts.priv.ctsshim	Android CTS Priv Shim	GOOGLE_BLOAT	1	Compatibility test stub
com.android.sdksandbox	Android SDK Sandbox	GOOGLE_BLOAT	1	Ad/SDK sandbox process
com.android.rkpdapp	Remote Key Provisioning	GOOGLE_BLOAT	1	Background provisioning agent
com.android.managedprovisioning	Managed Provisioning	GOOGLE_BLOAT	1	Enterprise setup wizard
com.android.companiondevicemanager	Companion Device Manager	GOOGLE_BLOAT	1	Phone pairing helper
com.android.htmlviewer	Android HTML Viewer	GOOGLE_BLOAT	1	Legacy offline viewer
com.android.statementservice	Intent Filter Verification	GOOGLE_BLOAT	1	App link verifier
com.vewd.core.service	Vewd Core Service	OEM_BLOAT	1	OEM web runtime bloat
com.google.android.tv.dfuservice	TV DFU Firmware Service	OEM_BLOAT	1	Accessory DFU helper
com.realtek.media.notification	Realtek Media Notification	OEM_BLOAT	1	USB toast helper
com.amazon.amazonvideo.livingroom	Amazon Prime Video	PREINSTALL	0	Preinstalled streaming app
com.netflix.ninja	Netflix	PREINSTALL	0	Preinstalled streaming app
com.netflix.tokenmanager	Netflix Token Manager	PREINSTALL	0	Netflix preinstall helper
com.google.android.youtube.tv	YouTube for TV	PREINSTALL	0	Preinstalled streaming app
com.rtk.mediabrowser	Realtek Media Player	PREINSTALL	0	OEM USB media browser
com.realtek.menu	Realtek System Menu App	PREINSTALL	0	OEM utility icon
com.realtek.miracast	Mirror to Display (Miracast)	PREINSTALL	0	Screen mirroring app
com.google.android.katniss	Google Assistant (Voice)	OPTIONAL	0	Saves ~55 MB RAM (disables mic)
com.google.android.apps.mediashell	Chromecast Built-In	OPTIONAL	0	Saves ~52 MB RAM (disables cast)
com.google.android.tts	Google Text-to-Speech	OPTIONAL	0	Speech synthesis engine
in.startv.hotstar	JioHotstar	USER	0	Installed streaming app
com.sonyliv	SonyLIV	USER	0	Installed streaming app
com.graymatrix.did	Zee5	USER	0	Installed streaming app
com.mxtech.videoplayer.television	MX Player TV	USER	0	Installed video player
org.videolan.vlc	VLC Media Player	USER	0	Installed media player
'@
    $map = @{}
    foreach ($line in ($raw -split "`r?`n")) {
        if ([string]::IsNullOrWhiteSpace($line) -or $line.StartsWith("#")) { continue }
        $parts = $line -split "`t"
        if ($parts.Count -lt 5) { continue }
        $map[$parts[0]] = @{
            Name    = $parts[1]
            Group   = $parts[2]
            Default = ($parts[3] -eq "1")
            Note    = $parts[4]
        }
    }
    return $map
}

function Humanize-Package($pkg, $catalog) {
    if ($catalog.ContainsKey($pkg)) { return $catalog[$pkg].Name }
    $tail = ($pkg -split "\.")[-1]
    if ($tail.Length -gt 0) {
        $tail = $tail.Substring(0, 1).ToUpper() + $tail.Substring(1)
    }
    return "$tail ($pkg)"
}

function Show-Metrics($adb, $serial, $label) {
    Write-Host ""
    Write-Host "[jard-tv] --- $label ---" -ForegroundColor Cyan
    & $adb -s $serial shell "grep -E 'MemTotal|MemAvailable|MemFree' /proc/meminfo"
    & $adb -s $serial shell "df -h /data"
    $homeRole = (& $adb -s $serial shell "cmd role get-role-holders android.app.role.HOME").Trim()
    Write-Host "[jard-tv] HOME role: $homeRole"
}

function Connect-TvGuided($adb) {
    Clear-Host
    Write-Host "====================================================================" -ForegroundColor Cyan
    Write-Host "  JardTV Guided Setup - Step 1/3: Connect to Your Android TV"
    Write-Host "====================================================================" -ForegroundColor Cyan
    Write-Host ""
    Write-Host "How to enable ADB Debugging on your Android TV (local Wi-Fi):"
    Write-Host "  1. Open TV Settings -> System -> About"
    Write-Host "  2. Click 'Android TV OS build' 7 times to unlock Developer Options"
    Write-Host "  3. Go back to System -> Developer Options"
    Write-Host "  4. Turn ON 'USB debugging' (or 'Network / Wireless debugging')"
    Write-Host "  5. Check TV IP in Settings -> Network & Internet"
    Write-Host ""

    $deviceLines = & $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match "\sdevice$" }
    $existing = @()
    foreach ($l in $deviceLines) {
        $existing += ($l -split "\s+")[0]
    }

    if ($existing.Count -gt 0) {
        Write-Host "Already connected ADB device(s):" -ForegroundColor Green
        for ($i = 0; $i -lt $existing.Count; $i++) {
            Write-Host "  $($i + 1)) $($existing[$i])"
        }
        Write-Host "  N) Connect a new TV IP address"
        $pick = Read-Host "Select device number [1] or N"
        if ([string]::IsNullOrWhiteSpace($pick)) { $pick = "1" }
        $num = 0
        if ([int]::TryParse($pick, [ref]$num) -and $num -ge 1 -and $num -le $existing.Count) {
            return $existing[$num - 1]
        }
    }

    $tvIp = Read-Host "Enter TV IP address (e.g. 192.168.1.50 or 192.168.1.50:36405)"
    if ([string]::IsNullOrWhiteSpace($tvIp)) { throw "No TV IP provided." }
    if ($tvIp -notmatch ":") { $tvIp = "${tvIp}:5555" }

    Write-Host "Watch your TV screen and click 'Always allow from this computer' if prompted..." -ForegroundColor Yellow
    & $adb connect $tvIp
    Start-Sleep -Seconds 1
    $state = (& $adb -s $tvIp get-state 2>$null).Trim()
    if ($state -ne "device") {
        throw "Could not authorize $tvIp (state=$state). Accept the prompt on TV and retry."
    }
    return $tvIp
}

function Show-InteractiveChecklist($adb, $serial, $catalog, $profile) {
    $enabledAll = (& $adb -s $serial shell "pm list packages -e") | ForEach-Object { $_.Trim() -replace "^package:", "" } | Where-Object { $_ } | Sort-Object
    $userSet = [System.Collections.Generic.HashSet[string]]::new()
    (& $adb -s $serial shell "pm list packages -3") | ForEach-Object {
        $p = $_.Trim() -replace "^package:", ""
        if ($p) { [void]$userSet.Add($p) }
    }

    $curated = New-Object System.Collections.Generic.List[object]
    $advanced = New-Object System.Collections.Generic.List[object]

    foreach ($pkg in $enabledAll) {
        if ($pkg -match $ProtectedRegex) { continue }
        $ramMb = if ($profile.RamMap.ContainsKey($pkg)) { [int]$profile.RamMap[$pkg] } else { 0 }
        $ramPrefix = if ($ramMb -gt 0) { "[$ramMb MB] " } else { "" }

        if ($catalog.ContainsKey($pkg)) {
            $entry = $catalog[$pkg]
            $def = $entry.Default -or ($profile.RamTier -eq "LOW" -and $pkg -eq "com.google.android.tts")
            $curated.Add([PSCustomObject]@{
                Package = $pkg; Name = $entry.Name; Group = $entry.Group;
                Note = "$ramPrefix$($entry.Note)"; Checked = $def; Default = $def;
                IsUser = $userSet.Contains($pkg); RamMb = $ramMb
            })
        } elseif ($profile.DiscoveredHomes.Contains($pkg)) {
            $curated.Add([PSCustomObject]@{
                Package = $pkg; Name = (Humanize-Package $pkg $catalog); Group = "STOCK_HOME";
                Note = "${ramPrefix}Detected HOME launcher"; Checked = $true; Default = $true;
                IsUser = $userSet.Contains($pkg); RamMb = $ramMb
            })
        } elseif ($userSet.Contains($pkg)) {
            $curated.Add([PSCustomObject]@{
                Package = $pkg; Name = (Humanize-Package $pkg $catalog); Group = "USER";
                Note = "$ramPrefix$pkg"; Checked = $false; Default = $false;
                IsUser = $true; RamMb = $ramMb
            })
        } else {
            $advanced.Add([PSCustomObject]@{
                Package = $pkg; Name = (Humanize-Package $pkg $catalog); Group = "ADVANCED";
                Note = "$ramPrefix$pkg"; Checked = $false; Default = $false;
                IsUser = $false; RamMb = $ramMb
            })
        }
    }

    $curated = [System.Collections.Generic.List[object]]::new(
        ($curated | Sort-Object @{Expression = "Checked"; Descending = $true}, @{Expression = "RamMb"; Descending = $true}, @{Expression = "Name"; Descending = $false})
    )

    $categories = @("ALL", "STOCK_HOME", "AD_TELEMETRY", "GOOGLE_BLOAT", "OEM_BLOAT", "PREINSTALL", "OPTIONAL", "USER")
    $catIdx = 0
    $showAdvanced = $false
    $cursor = 0
    $scroll = 0
    $viewRows = 14

    while ($true) {
        $activeCat = $categories[$catIdx]
        $items = @($curated | Where-Object { $activeCat -eq "ALL" -or $_.Group -eq $activeCat })
        if ($showAdvanced -and $activeCat -eq "ALL") { $items += @($advanced) }
        $total = $items.Count
        if ($cursor -ge $total) { $cursor = [Math]::Max(0, $total - 1) }
        if ($cursor -lt 0) { $cursor = 0 }
        if ($cursor -lt $scroll) { $scroll = $cursor }
        if ($cursor -ge $scroll + $viewRows) { $scroll = $cursor - $viewRows + 1 }

        $selCount = (@($curated) + @($advanced) | Where-Object { $_.Checked }).Count

        Clear-Host
        $advLabel = if ($showAdvanced) { "ON" } else { "OFF" }
        Write-Host "=============================================================================" -ForegroundColor Cyan
        Write-Host ("  JardTV Dynamic Checklist - {0} {1} (SDK {2} | {3} MiB | {4})" -f $profile.Manufacturer, $profile.Model, $profile.Sdk, $profile.MemTotalMb, $profile.PresetLabel)
        Write-Host ("  Selected: {0}  |  Filter: {1}  |  /data free: {2} MB  |  Override: {3}" -f $selCount, $activeCat, $profile.DataFreeMb, $advLabel) -ForegroundColor Cyan
        Write-Host "=============================================================================" -ForegroundColor Cyan
        Write-Host ("  [Up/Down] Move   [Space] Toggle   [C] Category Filter   [A] Override ({0} sys)" -f $advanced.Count)
        Write-Host "  [R] Reset Preset [Enter] Continue [Q] Cancel"
        Write-Host "-----------------------------------------------------------------------------"

        $end = [Math]::Min($scroll + $viewRows, $total)
        if ($total -eq 0) {
            Write-Host "  (No installed apps in category $activeCat - press [C] to switch filter)"
        } else {
            for ($i = $scroll; $i -lt $end; $i++) {
                $it = $items[$i]
                $mark = if ($it.Checked) { "[x]" } else { "[ ]" }
                $ptr = if ($i -eq $cursor) { "> " } else { "  " }
                $nameCut = if ($it.Name.Length -gt 32) { $it.Name.Substring(0, 32) } else { $it.Name }
                $line = "{0}{1} [{2,-12}] {3,-32}  {4}" -f $ptr, $mark, $it.Group, $nameCut, $it.Note
                if ($i -eq $cursor) {
                    Write-Host $line -ForegroundColor Black -BackgroundColor Cyan
                } elseif ($it.Checked) {
                    Write-Host $line -ForegroundColor Yellow
                } else {
                    Write-Host $line
                }
            }
        }
        Write-Host "-----------------------------------------------------------------------------"
        $startDisp = if ($total -gt 0) { $scroll + 1 } else { 0 }
        Write-Host ("  Showing {0}-{1} of {2} (Play Store, GMS, Settings, HDMI Inputs locked safe)" -f $startDisp, $end, $total)

        $key = [Console]::ReadKey($true)
        switch ($key.Key) {
            "UpArrow"   { $cursor-- }
            "DownArrow" { $cursor++ }
            "K"         { $cursor-- }
            "J"         { $cursor++ }
            "Spacebar"  { if ($total -gt 0) { $items[$cursor].Checked = -not $items[$cursor].Checked } }
            "C"         { $catIdx = ($catIdx + 1) % $categories.Count; $cursor = 0; $scroll = 0 }
            "A"         { $showAdvanced = -not $showAdvanced }
            "R"         {
                foreach ($x in $curated) { $x.Checked = $x.Default }
                foreach ($x in $advanced) { $x.Checked = $false }
            }
            "Q"         { return $null }
            "Escape"    { return $null }
            "Enter"     { return @((@($curated) + @($advanced)) | Where-Object { $_.Checked }) }
        }
    }
}

function Invoke-ApplySelected($adb, $serial, $apk, $selected, $profile) {
    Show-Metrics $adb $serial "Before Detox"

    if (-not [string]::IsNullOrWhiteSpace($apk) -and (Test-Path $apk)) {
        Write-Host "[jard-tv] Installing $apk..." -ForegroundColor Green
        & $adb -s $serial install -r $apk
        & $adb -s $serial shell "pm grant $LauncherPkg android.permission.WRITE_SECURE_SETTINGS" 2>$null | Out-Null
        & $adb -s $serial shell "settings put global private_dns_mode hostname" 2>$null | Out-Null
        & $adb -s $serial shell "settings put global private_dns_specifier dns.adguard-dns.com" 2>$null | Out-Null
        Write-Host "[jard-tv] Assigning HOME launcher to $LauncherPkg (SDK $($profile.Sdk))..."
        Set-HomeLauncher $adb $serial $profile.Sdk
        Write-Host "[jard-tv] Launching JardTV..."
        & $adb -s $serial shell "am start -W -n $LauncherActivity"
    }

    $ts = Get-Date -Format "yyyyMMdd-HHmmss"
    $disabledLog = Join-Path $RepoRoot "jard-disabled-$ts.txt"
    New-Item -ItemType File -Path $disabledLog -Force | Out-Null

    $holders = Get-HomeHolder $adb $serial $profile.Sdk

    foreach ($item in $selected) {
        $pkg = $item.Package
        if ($pkg -match $ProtectedRegex) { continue }
        if ($item.IsUser) {
            if ($item.Group -eq "STOCK_HOME" -and $holders -notlike "*$LauncherPkg*") {
                Write-Host "[jard-tv] SKIP old launcher $pkg (JardTV not active HOME)." -ForegroundColor Yellow
                continue
            }
            Write-Host "[jard-tv] Uninstalling $($item.Name) [$pkg]..."
            & $adb -s $serial uninstall $pkg 2>$null | Out-Null
            if ($LASTEXITCODE -ne 0) {
                & $adb -s $serial shell "pm uninstall --user 0 $pkg" 2>$null | Out-Null
            }
        } else {
            Write-Host "[jard-tv] Disabling $($item.Name) [$pkg]..."
            & $adb -s $serial shell "pm disable-user --user 0 $pkg" 2>$null | Out-Null
            if ($LASTEXITCODE -eq 0) {
                & $adb -s $serial shell "pm clear $pkg" 2>$null | Out-Null
                Add-Content -Path $disabledLog -Value $pkg
            }
        }
    }

    Write-Host "[jard-tv] Trimming app caches..."
    & $adb -s $serial shell "pm trim-caches 1000M" 2>$null | Out-Null
    Write-Host "[jard-tv] Disabled packages recorded in: $disabledLog" -ForegroundColor Green
    Show-Metrics $adb $serial "After Detox"
}

function Invoke-Restore($adb, $serial, [bool]$restoreGoogle, [bool]$uninstallSelf) {
    $latest = Get-ChildItem -Path $RepoRoot -Filter "jard-disabled-*.txt" -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    $pkgs = @()
    if ($latest) {
        Write-Host "[jard-tv] Restoring from $($latest.FullName)..."
        $pkgs = Get-Content $latest.FullName | Where-Object { $_ -and $_.Trim() -ne "" }
    } else {
        Write-Host "[jard-tv] No detox log found; restoring catalog BLOAT entries..."
        $cat = Load-Catalog
        $pkgs = $cat.Keys | Where-Object { $cat[$_].Group -eq "BLOAT" }
    }
    foreach ($p in $pkgs) {
        Write-Host "[jard-tv] Re-enabling $p..."
        & $adb -s $serial shell "pm enable $p" 2>$null | Out-Null
    }
    if ($restoreGoogle) {
        & $adb -s $serial shell "cmd role add-role-holder android.app.role.HOME com.google.android.apps.tv.launcherx" 2>$null | Out-Null
        if ($LASTEXITCODE -ne 0) {
            & $adb -s $serial shell "cmd package set-home-activity com.google.android.apps.tv.launcherx/.home.HomeActivity" 2>$null | Out-Null
        }
    }
    & $adb -s $serial shell "settings put global private_dns_mode opportunistic" 2>$null | Out-Null
    if ($uninstallSelf) {
        Write-Host "[jard-tv] Uninstalling $LauncherPkg..."
        & $adb -s $serial uninstall $LauncherPkg 2>$null | Out-Null
        if ($LASTEXITCODE -ne 0) {
            & $adb -s $serial shell "pm uninstall --user 0 $LauncherPkg" 2>$null | Out-Null
        }
    }
    Show-Metrics $adb $serial "After Restore"
}

function Invoke-Upgrade($adb, $serial, $apk, $profile) {
    if ([string]::IsNullOrWhiteSpace($apk) -or -not (Test-Path $apk)) {
        $apk = Find-LocalApk $profile.AbiList
    }
    if ([string]::IsNullOrWhiteSpace($apk) -or -not (Test-Path $apk)) {
        $apk = Read-Host "Enter path to JardTV APK beside script"
    }
    if ([string]::IsNullOrWhiteSpace($apk) -or -not (Test-Path $apk)) {
        throw "APK not found."
    }
    Write-Host "[jard-tv] Upgrading $LauncherPkg from $apk (keeps Dock, themes, and detox settings)..." -ForegroundColor Green
    & $adb -s $serial install -r $apk
    Set-HomeLauncher $adb $serial $profile.Sdk
    & $adb -s $serial shell "am start -W -n $LauncherActivity"
    Write-Host "[jard-tv] Upgrade complete!" -ForegroundColor Green
}

switch ($Subcommand.ToLower()) {
    "catalog-check" {
        $cat = Load-Catalog
        $bad = @($cat.Keys | Where-Object { $_ -match $ProtectedRegex })
        if ($bad.Count -gt 0) { throw "Protected packages found in catalog: $($bad -join ', ')" }
        Write-Host "[jard-tv] Catalog OK: $($cat.Count) entries validated."
    }
    "upgrade" {
        $adb = Require-Adb
        $serial = if ($Target) { $Target } else { Connect-TvGuided $adb }
        $profile = Get-TvProfile $adb $serial
        Invoke-Upgrade $adb $serial $ApkPath $profile
    }
    "restore" {
        $adb = Require-Adb
        $serial = if ($Target) { $Target } else { Connect-TvGuided $adb }
        Invoke-Restore $adb $serial $RestoreGoogleHome.IsPresent $UninstallJardTv.IsPresent
    }
    default {
        $adb = Require-Adb
        $catalog = Load-Catalog
        Clear-Host
        Write-Host "====================================================================" -ForegroundColor Cyan
        Write-Host "  JardTV - Offline Android TV Detox & Launcher Wizard (Windows)"
        Write-Host "====================================================================" -ForegroundColor Cyan
        Write-Host "  1) Start Guided Detox Tour (ADB Connect -> App Checklist -> Install)"
        Write-Host "  2) Upgrade JardTV Only (Sideload Local Side-by-Side APK)"
        Write-Host "  3) Undo / Restore Previously Disabled TV Packages"
        Write-Host "  4) Quit"
        Write-Host ""
        $choice = Read-Host "Choose an option [1]"
        if ([string]::IsNullOrWhiteSpace($choice)) { $choice = "1" }

        if ($choice -eq "1") {
            $serial = Connect-TvGuided $adb
            $profile = Get-TvProfile $adb $serial
            $selected = Show-InteractiveChecklist $adb $serial $catalog $profile
            if ($null -eq $selected) {
                Write-Host "[jard-tv] Cancelled. No changes made."
                exit 0
            }
            $apk = if ($ApkPath) { $ApkPath } else { Find-LocalApk $profile.AbiList }
            Clear-Host
            Write-Host "====================================================================" -ForegroundColor Cyan
            Write-Host "  JardTV Guided Setup - Step 3/3: Confirm & Apply"
            Write-Host "====================================================================" -ForegroundColor Cyan
            Write-Host "  TV Profile: $($profile.Manufacturer) $($profile.Model) | Android $($profile.Release) (SDK $($profile.Sdk)) | ABI: $($profile.AbiList)"
            Write-Host "  Preset:     $($profile.PresetLabel) ($($profile.MemTotalMb) MiB RAM, $($profile.DataFreeMb) MB free)"
            if ($apk) {
                Write-Host "  Local APK found: $apk"
            } else {
                $apk = Read-Host "  Enter path to JardTV APK (or press Enter to skip install)"
            }
            Write-Host "  Selected apps to disable/remove: $($selected.Count)"
            $confirm = Read-Host "Proceed with applying detox to $serial? [Y/n]"
            if ([string]::IsNullOrWhiteSpace($confirm) -or $confirm -match "^[Yy]$") {
                Invoke-ApplySelected $adb $serial $apk $selected $profile
            } else {
                Write-Host "[jard-tv] Aborted. No changes made."
            }
        } elseif ($choice -eq "2") {
            $serial = Connect-TvGuided $adb
            $profile = Get-TvProfile $adb $serial
            Invoke-Upgrade $adb $serial $ApkPath $profile
        } elseif ($choice -eq "3") {
            $serial = Connect-TvGuided $adb
            $rg = Read-Host "Also restore Google TV Home as default launcher? [Y/n]"
            $uj = Read-Host "Also uninstall JardTV ($LauncherPkg)? [y/N]"
            $restoreG = [string]::IsNullOrWhiteSpace($rg) -or ($rg -match "^[Yy]$")
            Invoke-Restore $adb $serial $restoreG ($uj -match "^[Yy]$")
        }
    }
}
