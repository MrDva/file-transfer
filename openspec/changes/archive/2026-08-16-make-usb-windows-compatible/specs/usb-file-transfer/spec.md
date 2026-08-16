## Purpose

Cross-platform support for USB device detection: on Windows the system enumerates removable drives by drive letter, on Linux/macOS it uses the existing lsusb + /proc/mounts + GVFS path. The USB page must render successfully on both platforms without showing Linux-only "missing tools" warnings when the host has no `lsusb`/`mount` binaries.

## ADDED Requirements

### Requirement: USB runtime environment is detected per platform

The system SHALL detect USB-capable devices on both Linux/macOS and Windows platforms and SHALL NOT block the USB page from rendering when only one platform's tools are unavailable.

#### Scenario: Windows host without lsusb/mount tools
- **WHEN** the application starts on a Windows host where `lsusb` and `mount` are not available
- **THEN** the system SHALL still enable USB functionality by enumerating removable drives via the host's drive-letter mechanism
- **THEN** the system SHALL display the device list, file browser, and import/export controls on the USB page
- **THEN** the system SHALL NOT show the "missing lsusb/mount tools" warning

#### Scenario: Linux/macOS host without lsusb/mount tools
- **WHEN** the application starts on a Linux or macOS host where `lsusb` or `mount` is unavailable
- **THEN** the system SHALL fall back to scanning the configured mount-points and GVFS directories if available
- **THEN** if no device candidates are found at all, the system SHALL display a platform-neutral "no USB device detected" hint instead of an OS-specific tooling error

#### Scenario: Windows host with no removable drive connected
- **WHEN** the application is running on Windows and no removable drive is currently connected
- **THEN** the system SHALL display the device list area with a clear "未检测到可移动磁盘，请插入 U 盘或移动设备" hint
- **THEN** import/export controls SHALL remain disabled until at least one device is detected

### Requirement: USB device detection uses platform-appropriate mechanism

The system SHALL select the device-discovery mechanism based on the host operating system and SHALL return a list of `UsbDevice` objects regardless of platform.

#### Scenario: Linux/macOS host discovery
- **WHEN** the application detects the host as Linux or macOS
- **THEN** the system SHALL continue to use `lsusb` (when available) plus mount-point scanning at `/media`, `/mnt`, `/run/media`, and GVFS directories as the primary discovery path

#### Scenario: Windows host discovery
- **WHEN** the application detects the host as Windows
- **THEN** the system SHALL enumerate drives by iterating `java.io.File.listRoots()` and selecting each root whose `DriveType` is `REMOVABLE` (USB sticks, SD cards) or that matches a configured `windowsDriveLetters` entry (e.g. `E:\`, `F:\`)
- **THEN** the system SHALL build a `UsbDevice` with `deviceType = "STORAGE"` and `mountPoint` equal to the drive root path (e.g. `E:\`)

#### Scenario: Device appears in detection list with valid mount point
- **WHEN** a removable drive is detected on Windows at `E:\`
- **THEN** the device SHALL appear in `GET /api/usb/devices` with `id`, `name` (drive letter label or "USB Drive (E:)"), `mountPoint = "E:\"`, and `deviceType = "STORAGE"`

### Requirement: Mount-point configuration supports Windows drive letters

The system SHALL accept Windows-style mount points (drive letters with trailing separator, e.g. `E:\`, `F:\`) in the USB configuration, and SHALL treat them as valid device paths on Windows hosts.

#### Scenario: Configured Windows drive letter is recognized
- **WHEN** `usb.mount-points` includes `E:\` and `F:\` and the application is running on Windows
- **THEN** the system SHALL recognize both `E:\` and `F:\` as valid USB mount points
- **THEN** the system SHALL expose them as `UsbDevice` entries with `deviceType = "STORAGE"`

#### Scenario: Configured Linux mount points still work
- **WHEN** `usb.mount-points` includes `/media`, `/mnt`, `/run/media` and the application is running on Linux
- **THEN** the system SHALL continue to recognize these mount points exactly as before this change
