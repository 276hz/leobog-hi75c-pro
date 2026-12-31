# LEOBOG Hi75C Pro Android (community project)

Android companion app for the **LEOBOG Hi75C Pro**, built with Kotlin USB Host transport and a Rust domain core.

## Current implementation status

Implemented:
- USB Host discovery for application-mode ID `258A:010C`.
- Android USB permission request and device connection.
- Read-only BY Tech identity query using Feature Report ID `0x06`, command `0x82`, parameter `0x01`.
- Reports the six-byte model identity returned by the keyboard and recognises Hi75C Pro model ID `0xA3`.
- Rust core identity/profile validation and protocol safety tests.
- GitHub Actions cloud APK build.

Not yet implemented or hardware-verified:
- Model-specific key layout and key remapping.
- RGB effects and per-key RGB.
- Macro editing/storage.
- Polling-rate, debounce, sleep and onboard profile controls.
- Bluetooth / 2.4 GHz receiver transport and battery reporting.
- Firmware flashing (intentionally excluded).

The public OpenKey compatibility guide lists the Hi75C Pro as configurable over cable using the BY Tech/AULA F75 platform, including key maps, macros and per-key colours once the correct key layout is recognised. The AULA BYCOMBO4 protocol reference documents the 520-byte Feature Report framing and read/write command family. However, this project still needs the exact Hi75C Pro identity bytes, layout/LED map, effect table and on-device read-back tests before enabling any setting writes. The app currently performs only the identity read.

## Use from Android

1. Set the keyboard to wired mode.
2. Connect the supplied USB-A to USB-C cable through a **data-capable OTG adapter**.
3. Open the app and grant USB access.
4. The app should show USB ID `258A:010C`, then attempt a read-only model identity query.
5. Share the six identity bytes and any error text if the identity read does not succeed.

No PC is required to build the APK: GitHub Actions builds it on every push. Download `hi75c-pro-debug-apk` from the successful workflow run's Artifacts.

## Architecture

- `rust/hi75c-core`: portable device model, profile validation and safety gates.
- `android`: Android USB Host permission, HID feature-report transport and UI.
- `.github/workflows/android.yml`: cloud build and artifact publishing.

## Protocol and safety

The app does not send firmware bootloader-entry commands, erase/write flash, factory-reset the keyboard, or issue configuration writes yet. Firmware flashing remains out of scope. Configuration writes will be added only after model identification, layout mapping, protocol framing and read-back behaviour are verified on the exact Hi75C Pro hardware.

Protocol research references:
- https://github.com/ddolls/Leobog-Hi75C-Pro-Firmware
- https://github.com/leisiji/AulaSofwareLinux (MIT; BYCOMBO4 protocol reference)
- https://github.com/BakulBd/OpenKey (MIT; compatibility guide lists Hi75C Pro)
