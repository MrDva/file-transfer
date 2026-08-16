## Why

The current USB implementation in `UsbDeviceService` is hard-coded for Linux: it shells out to `lsusb` and `mount`, reads `/proc/mounts`, and only searches `/media`, `/mnt`, `/run/media` for mounted volumes. On Windows these tools and paths do not exist, so `checkSystemTools()` fails immediately and the user sees the warning "USB 功能未启用或系统缺少必要工具（lsusb、mount）。请检查配置或安装相关工具。" — USB functionality is completely unavailable on the very platform where most of the team's local development happens. We need a Windows-compatible device discovery path (drive letters via `java.io.File.listRoots()` plus WMI/PnP optional metadata) so the same import/export/transfer flows work on both OSes.

## What Changes

- Add OS-aware device discovery in `UsbDeviceService`:
  - **Linux/macOS**: keep existing `lsusb` + `/proc/mounts` + GVFS logic.
  - **Windows**: enumerate removable drives via `File.listRoots()` filtered by `DriveType.REMOVABLE` and `DriveType.FIXED` (the latter is needed because some USB sticks report as fixed); also accept configurable mount-points (e.g. `E:\`, `F:\`).
- Replace the `which lsusb` / `which mount` tool probe with a platform-agnostic availability check (`isEnabled()` is true whenever the OS path can produce device candidates).
- Update `UsbConfig` defaults to include Windows-style mount points (`/media`, `/mnt`, `/run/media` on Unix; `E:\`, `F:\`, `G:\`, …` on Windows) and make `tempDir` cross-platform (default to user home: `~/.file-transfer/usb-tmp`).
- Keep all import/export APIs, transfer task lifecycle, validation, and the existing `usb-file-transfer` spec behavior unchanged on Linux — this is a pure compatibility extension.
- Update the `usb.html` warning message so the user gets an actionable hint on Windows when no removable drives are present, instead of the Linux-only "install lsusb" message.

## Capabilities

### New Capabilities
- (none)

### Modified Capabilities
- `usb-file-transfer`: extend "USB page shows runtime environment status" requirement to cover both Linux and Windows environments; on Windows, "missing tools" warning is replaced by "no removable drive detected" guidance; device detection must work on Windows via drive letters.

## Impact

- Affected code:
  - `src/main/java/com/filetransfer/service/UsbDeviceService.java` — replace `checkSystemTools`, `getUsbDeviceList`, `findMountedUsbStorage`, `findMtpDevices`, and `enrichDeviceWithSpaceInfo` with OS-aware implementations.
  - `src/main/java/com/filetransfer/config/UsbConfig.java` — add `windowsDriveLetters` list and platform-aware defaults.
  - `src/main/resources/application.yml` — add Windows-friendly mount-points and temp-dir defaults (commented platform notes).
  - `src/main/resources/templates/usb.html` — update the warning copy for the Windows case.
- Affected tests:
  - `src/test/java/com/filetransfer/service/UsbDeviceServiceTest.java` — add tests for Windows drive-letter detection, file-size enrichment on Windows, and platform detection.
- No API changes. No database schema changes. No new dependencies (uses standard JDK: `java.io.File`, `FileStore`, `DriveType`).
- Behavior on Linux is preserved end-to-end (verified by existing test suite).
