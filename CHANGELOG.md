# Changelog

## [Unreleased]

### Added

- Apache 2.0 license.

## V1.1.0

### Added

- Centered borderless emblem in top header opening launcher settings (themes, motion, adblock, updates, restore, uninstall).
- Centered two-by-three home app grid with bottom Apps button.
- Friendly splash reveal animation on boot and when returning home from apps.
- System-wide private DNS adblock toggle in launcher settings (on by default), set by installers and reverted on restore.
- Local side-by-side upgrade option in Linux/macOS and Windows installers.
- Granular safe bloat categories with category filter key in installer checklist.

### Fixed

- Background animations now run smoothly even when TV animation scale is turned off.
- Update checker handles missing releases without showing a 404 error.

### Removed

- Separate offline app list file; app catalog now embedded inside installers.

&nbsp;

SHA256 : `6364b9770bf456b9a52d95a69be022bd6925c212ed5dafde0ffabf40e53d04a1`

## Initial

### Added

- Jard TV Android TV launcher app with home screen, app grid, themes, icon caching, and self-update checker.
- Restore and uninstall menu to open Default Home Settings or uninstall Jard TV directly.
- Updated app icon and TV banner artwork.
- Unit tests for app ordering and update release parsing.
- Debloat and setup helper scripts for Linux/macOS and Windows with dynamic device profiling (Android version, RAM tier, free storage, per-app RAM usage, old home launchers).

&nbsp;

SHA256 : 7df0a4edfd77b251a275fc15b588ca7df9e1fc0e9c7d49ba7f16ba198554a1cd
