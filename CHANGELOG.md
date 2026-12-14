# Changelog

## 2.0.0 (2026-12-13)

### Added

- ROM installer for factory ZIPs, fastboot image ZIPs, OTA ZIPs of A/B phones, and `payload.bin`.
- Theme settings: custom color, color style, font, and page scale.
- Liquid glass navigation bar on Android 13+.
- Choice of three home layouts, which tabs are shown, and their icons.
- Search in the settings.

### Changed

- New interface, based on FinaSU.
- Screen control works with screenshots instead of live video.
- Requires Android 12 or newer. Version 1.0.0 ran on Android 8.0.
- The license is now GPL-3.0, because ADBox contains FinaSU's code. Version 1.0.0 stays under Apache-2.0.
- The APK is about 4.5 MB, down from 12.3 MB.

### Fixed

- File downloads that hung at certain file sizes.
- A crash when the cable was unplugged while ADBox was starting its connection notification.

## 1.0.0 (2026-10-14)

- First release: ADB, Fastboot, and recovery sideload over USB.
