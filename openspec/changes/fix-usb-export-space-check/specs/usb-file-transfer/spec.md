## MODIFIED Requirements

### Requirement: User can export files to USB device
The system SHALL allow users to export files from the application to a connected USB device.

#### Scenario: Export file to USB device successfully
- **WHEN** user selects a file from the server file list on the USB page, chooses a target USB device, specifies a target path, and clicks "Export to USB"
- **THEN** the system SHALL copy the file to the specified path on the USB device and display a success message with the target path

#### Scenario: Export without selecting a USB device
- **WHEN** user clicks "Export to USB" button but no USB device has been selected
- **THEN** the system SHALL prompt the user to select a USB device first

#### Scenario: Export file to USB device with insufficient space (non-FUSE filesystem)
- **WHEN** user attempts to export a file to a non-FUSE USB device (e.g., directly mounted USB storage) that does not have enough free space
- **THEN** the system SHALL display an error message indicating insufficient space on the USB device

#### Scenario: Export file to USB device on FUSE filesystem (GVFS/AFC/MTP) skips space check
- **WHEN** user attempts to export a file to a FUSE-based USB device (e.g., iPhone via AFC, Android via MTP) where `getTotalSpace()` returns 0
- **THEN** the system SHALL skip the `getUsableSpace()` pre-check and attempt the copy directly, relying on `Files.copy()` to report failure via IOException

#### Scenario: Export file to USB device fails due to write error
- **WHEN** user attempts to export a file to USB device but the target path is not writable
- **THEN** the system SHALL display an error message indicating a write permission error

#### Scenario: Export file to non-existent target directory
- **WHEN** user attempts to export a file to a target path on the USB device where the directory does not exist
- **THEN** the system SHALL display an error message indicating the target directory was not found

#### Scenario: Export file to USB device fails with "No space left on device" on FUSE filesystem
- **WHEN** user attempts to export a file to a FUSE-based USB device and `Files.copy()` throws an IOException containing "No space left on device"
- **THEN** the system SHALL display an error message indicating insufficient space on the USB device

#### Scenario: Export file to USB device with target path being an existing directory
- **WHEN** user specifies a target path that is an existing directory on the USB device (e.g., `/` or `/com.google.chrome.ios`)
- **THEN** the system SHALL automatically append the original file name to the target directory path and copy the file into that directory

## ADDED Requirements

### Requirement: USB device capacity display handles FUSE filesystems
The system SHALL handle FUSE filesystem (GVFS/AFC/MTP) capacity information gracefully in the UI.

#### Scenario: FUSE device shows "unknown" capacity
- **WHEN** a USB device is detected as a FUSE filesystem (AFC/MTP) and `getTotalSpace()` returns 0
- **THEN** the system SHALL display the device capacity as "未知" (unknown) instead of showing 0 B
