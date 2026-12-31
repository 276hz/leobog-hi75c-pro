# LEOBOG Hi75C Pro Android (community project)

Android companion app foundation for the **LEOBOG Hi75C Pro**. Rust owns the portable device/protocol domain; Android Kotlin owns USB Host permissions and transport.

## Current status (honest scope)
This is a buildable engineering foundation, not yet a verified replacement for every LEOBOG ONE function. The supplied `LEOBOG ONE Setup v2.0 20250527.exe` is an Inno Setup installer; its embedded application payload was not extracted/decoded in this environment. The publicly documented Hi75C Pro firmware reverse-engineering repository describes USB IDs and report descriptors, but does **not** establish the configuration packet schema needed for safe keymap/RGB/macro writes.

Implemented:
- Android app shell and USB Host device discovery.
- Hi75C Pro application-mode USB identity filter (`258A:010C`).
- Rust core with typed device identity, profile model, validation and tests.
- Explicitly read-only USB inspection; no undocumented report writes.
- GitHub Actions builds a debug APK on pushes/PRs and a signed release APK when repository secrets are configured and a version tag is pushed.

Not implemented/verified yet:
- LEOBOG ONE configuration protocol (key mapping, macro, RGB, polling-rate settings, onboard layers/profile write/read).
- Bluetooth and 2.4 GHz receiver configuration transport.
- Firmware flashing. It is intentionally excluded until a verified firmware image, exact hardware revision and recovery path are available.

## Build from a phone
1. Open **Actions** and allow workflows if GitHub asks.
2. Every push builds `app-debug.apk`; download it from the workflow run's Artifacts.
3. For a signed release, add repository secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, then push a tag such as `v0.1.0`. Without these secrets the workflow still produces a debug APK.

No PC is required for the GitHub Actions build. Android device USB OTG operation does require an Android phone with USB Host support and a USB-C OTG/data connection.

## Architecture
- `rust/hi75c-core`: Rust domain model and safe protocol boundary.
- `android`: Android USB Host UI and permission handling.
- `.github/workflows/android.yml`: cloud build + artifact publishing.

## Safety
The firmware updater's bootloader entry sequence is destructive-risk territory. This project does not enter ISP mode, erase flash, write flash, or send guessed vendor feature reports. A keyboard can be permanently bricked by an incorrect firmware image or interrupted update.
