# Hi75C Pro protocol evidence and open work

Evidence from the public reverse-engineering report for **Hi75C Pro**:
- Application USB identity: VID `0x258A`, PID `0x010C`.
- ISP bootloader identity: VID `0x0603`, PID `0x1020`.
- Application composite HID has Report ID 6 with a 520-byte Feature Report described as driver/keymap/RGB protocol; the report's actual field/command schema is not yet documented sufficiently here to implement safe configuration writes.
- Report ID 5 feature report is used by the firmware updater to enter ISP: `05 75 00 00 00 00`. This project MUST NOT send it.
- ISP flash operations include erase/write/readback. Not implemented.

Reference: https://github.com/ddolls/Leobog-Hi75C-Pro-Firmware

The supplied installer is `LEOBOG ONE Setup v2.0 20250527.exe` (PE32, SHA-256 `1a285d37d140421171098ea202bc4d98e09a412b5681ec41d8fb900961ba15ba`). Static strings indicate an Inno Setup/Delphi installer stub. The installer payload was not unpacked in this build session, so no LEOBOG ONE UI resources or command definitions are claimed as extracted.

Next reverse-engineering requirements:
1. Extract the installed LEOBOG ONE executable/resources from the installer.
2. Capture USB HID traffic while changing one setting at a time on Windows.
3. Map Report ID 6 payload offsets, checksums, command IDs, response codes and persistence.
4. Verify each command on the exact Hi75C Pro hardware revision in wired mode.
5. Add golden packet fixtures and hardware-in-loop tests before enabling writes.
