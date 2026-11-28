&nbsp;

&nbsp;

![JardTV Emblem](assets/emblem.svg)

&nbsp;

&nbsp;

<h1 style="text-align: center;">JardTV</h1>

<p style="text-align: center;">Clean TV. Zero ads. Reclaim RAM. Keep Play Store.</p>

<p style="text-align: center;"><a target="_blank" rel="noopener noreferrer nofollow" class="text-accent hover:text-accent-hover cursor-pointer" href="https://t.me/jaheen_builds/2">Telegram</a></p>

## What it is?

**JardTV Launcher:** Clean Android TV launcher.

- Clean welcome hero header.
- Centered Dock of your installed apps + Play Store, plus 5-column **All Apps** grid.
- Long-press `OK` (or `Menu`) on any card to Pin/Unpin, Reorder, Hide, or open App Info.
- `4` ambient themes + `4` low-cost Canvas background motion modes (`Off`, `Glow Drift`, `Horizon Wave`, `Focus Shift`).
- Auto-checks `jaheent/jard-tv` GitHub Releases once per 24h and prompts **Install Now / Later**.

**Offline Detox TUI:** Guided Wi-Fi ADB wizard with a human-readable app checklist, Manual Override toggle, APK sideloading, and one-command rollback.

## Why it is?

Stock Android TV Home + recommendation/ad/telemetry services eat **\~198 MB+ RSS** and hundreds of MB of `/data` storage—crippling `~918 MiB` RAM / 32-bit TVs.

JardTV strips the noise:

- **Reclaims RAM & storage:** Disables stock launcher, ad services, screensavers, and telemetry.
- **Keeps essentials safe:** Play Store, GMS, TV Settings, HDMI inputs, and remote services stay locked protected.
- **100% reversible:** Undo anytime with `restore`.

---

## Offline Install Guide

### 1\. Enable ADB on TV

1. Open TV **Settings → System → About**.
2. Click **Android TV OS build** `7` times until Developer Mode unlocks.
3. Open **System → Developer Options** → enable **USB / Network Debugging**.
4. Note TV IP in **Settings → Network & Internet**.

### 2\. Run Guided Installer (Offline)

&nbsp;

#### Windows

Double-click `scripts/jard-tv.bat` (launches `scripts/jard-tv.ps1` interactive TUI).

#### Android Phone (Termux)

1. Install ADB once:

   ```bash
   pkg install android-tools
   ```

2. Put `jard-tv.sh` and apk in the same folder.

3. Connect phone and TV to the same Wi-Fi and run:

   ```bash
   bash jard-tv.sh
   ```

### 3\. Rollback Anytime

```bash
./scripts/jard-tv.sh restore --restore-google-home <TV_IP:PORT>
```

---

## Agent Install Prompt

Copy and paste into any coding/terminal agent to deploy `jard-tv` to your TV:

```text
Clone https://github.com/jaheent/jard-tv.git and cd into jard-tv.
Check that adb is installed (install android-tools / platform-tools if missing).
Ask me for my TV IP (with Wi-Fi ADB enabled), and download the latest APK from GitHub Releases (jaheent/jard-tv) or use a local APK.
Run ./scripts/jard-tv.sh inspect <TV_IP> first to save baseline RAM, /data, and packages.
Run ./scripts/jard-tv.sh apply --apk <APK_PATH> --clean-old-launchers <TV_IP> (or run ./scripts/jard-tv.sh for the interactive TUI) to sideload and install JardTV.
Keep Play Store (com.android.vending), GMS, TV Settings, and HDMI inputs intact.
Verify HOME role = com.jardtv.launcher and report before/after MemAvailable + /data free.
```
