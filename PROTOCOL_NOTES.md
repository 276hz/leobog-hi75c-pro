# Hi75C Pro protocol evidence and implementation status

## Device identity

- Application USB ID: VID `0x258A`, PID `0x010C`.
- The keyboard enumerates as a composite HID device. The observed Android device reports two USB interfaces; the vendor command channel is expected on composite HID interface 1.
- The command channel is a 520-byte HID Feature Report with Report ID `0x06`.
- A read-only BY Tech identity query is documented by the MIT-licensed AulaSofwareLinux BYCOMBO4 implementation:
  - Report ID: `0x06`
  - Command: `0x82`
  - Parameter: `0x01`
  - Response data: six-byte model identity.
- The six identity bytes, not VID/PID alone, distinguish models that share `258A:010C`. This owner's keyboard returned `03 00 00 00 00 A3`; OpenRGB's SinoWealth model table identifies model byte `0xA3` as LEOBOG Hi75C Pro. The model is now positively identified. The matching layout/LED map and every write path still require separate verification.
- Public OpenKey compatibility documentation lists **LEOBOG Hi75C Pro** as configurable over cable on the BY Tech/AULA F75 platform: key maps, macros and per-key RGB after the keyboard's layout is recognised; lighting effects need a layout-teaching step. This is compatibility evidence, not a substitute for this device's own identity and read-back validation.
- **Do not reuse AULA F75 profile values or write commands blindly.** Hi75C Pro has its own identity (`…A3`); the AULA F75 profile identities are different (`…CD` / `…E1`). Shared VID/PID and a related transport do not prove identical layouts, settings pages or write semantics.

## Feature report framing (BYCOMBO4 family reference)

520-byte report:
- byte 0: report ID (`0x06` on firmware ID `0x18`)
- byte 1: command
- byte 2: parameter / layer
- byte 3: zero
- byte 4: total package count
- byte 5: zero-based package index
- bytes 6..7: payload length, little-endian
- bytes 8..519: up to 512 payload bytes, zero-padded

Read operations use a command-specific read opcode, send the request with SET_FEATURE, then receive the result with GET_FEATURE. Relevant family commands documented by AulaSofwareLinux include:
- `0x82`: identity (parameter `0x01`)
- `0x83`: key matrix read
- `0x84`: lighting/settings page read
- `0x85`: macro storage read
- `0x86`: game-mode table read
- `0x8A`: per-key RGB table read

Write counterparts exist in the family reference, but **this Android app does not send them yet**.

## Firmware updater — explicitly prohibited in this app

The Hi75C Pro firmware research report documents:
- ISP bootloader identity: VID `0x0603`, PID `0x1020`.
- Feature Report ID 5 command `05 75 00 00 00 00` enters ISP mode.
- ISP operations include erase, flash write and read-back.

This project MUST NOT send the ISP-entry command or implement firmware flashing.

## References

- Hi75C Pro firmware and USB/HID descriptor research: https://github.com/ddolls/Leobog-Hi75C-Pro-Firmware
- BYCOMBO4 protocol reference (MIT): https://github.com/leisiji/AulaSofwareLinux
- OpenKey compatibility guide (MIT): https://github.com/BakulBd/OpenKey/blob/main/docs/MODEL_GUIDE.md

## Next verification steps

1. Run the identity query on the owner's physical Hi75C Pro.
2. Record the returned six-byte identity and exact firmware version.
3. Obtain the matching device layout / LED map and effect metadata.
4. Add read-only parsers and fixture tests for keymap, settings, macros and RGB pages.
5. Add one-setting-at-a-time writes with read-back comparison and rollback only after the exact model data is confirmed.
6. Verify each operation on this exact keyboard over wired USB before exposing it in the UI.
