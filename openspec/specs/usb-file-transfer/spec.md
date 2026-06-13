## ADDED Requirements

### Requirement: User can import files from USB device
The system SHALL allow users to import files from a connected USB device into the application's uploads directory.

#### Scenario: Import file from USB device successfully
- **WHEN** user selects a file in the USB file browser and clicks the "Import" button
- **THEN** the system SHALL copy the file to the uploads directory, create a file metadata record with source="USB", and display a success message

#### Scenario: Import file with duplicate filename
- **WHEN** user imports a file from USB device that has the same original name as an existing file in the system
- **THEN** the system SHALL still import the file successfully (using a unique stored filename) and both files SHALL appear in the file list

#### Scenario: Import file from USB device fails due to read error
- **WHEN** user attempts to import a file from USB device but the file cannot be read (e.g., permission denied, device disconnected)
- **THEN** the system SHALL display an error message explaining the failure reason

#### Scenario: Import file with insufficient disk space
- **WHEN** user attempts to import a file from USB device but the server does not have enough disk space
- **THEN** the system SHALL display an error message indicating insufficient disk space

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

### Requirement: USB page shows server file list for export
The system SHALL display the server's file list on the USB page, allowing users to select files for export to a USB device.

#### Scenario: Server file list appears after device selection
- **WHEN** user selects a USB device from the device list
- **THEN** the system SHALL automatically load and display the server's file list below the USB file browser

#### Scenario: Server file list shows file source badge
- **WHEN** the server file list is displayed
- **THEN** each file SHALL show a source badge indicating how it was uploaded (Web/Bluetooth/USB)

#### Scenario: Server file list is empty
- **WHEN** the server has no files
- **THEN** the system SHALL display an empty state message: "服务器上暂无文件，请先上传或从 USB 导入"

### Requirement: USB file transfer shows progress
The system SHALL display real-time progress during USB file import and export operations.

#### Scenario: Import progress updates during transfer
- **WHEN** a file is being imported from a USB device
- **THEN** the system SHALL show a progress indicator that updates in real-time with the transfer percentage

#### Scenario: Export progress updates during transfer
- **WHEN** a file is being exported to a USB device
- **THEN** the system SHALL show a progress indicator that updates in real-time with the transfer percentage

#### Scenario: Transfer completion feedback with navigation guidance
- **WHEN** a USB file import completes successfully
- **THEN** the system SHALL:
  - Show a success message explaining that the file has been copied to the server
  - Provide a clickable link/button to navigate to the home page file list
  - Provide a "Continue browsing" button to stay on the USB page
  - The progress indicator SHALL reach 100%

#### Scenario: Export completion feedback
- **WHEN** a USB file export completes successfully
- **THEN** the system SHALL show a success message and the progress indicator SHALL reach 100%

#### Scenario: Transfer failure feedback
- **WHEN** a USB file import or export fails
- **THEN** the system SHALL show an inline error panel (not a browser alert) with the failure reason and a close button

### Requirement: User can cancel USB file transfer
The system SHALL allow users to cancel an ongoing USB file import or export operation.

#### Scenario: Cancel import operation
- **WHEN** a file is being imported from a USB device and user clicks the "Cancel" button
- **THEN** the system SHALL stop the transfer, delete any partially copied file, and display a cancellation message

#### Scenario: Cancel export operation
- **WHEN** a file is being exported to a USB device and user clicks the "Cancel" button
- **THEN** the system SHALL stop the transfer, delete any partially copied file on the USB device, and display a cancellation message

### Requirement: USB device capacity display handles FUSE filesystems
The system SHALL handle FUSE filesystem (GVFS/AFC/MTP) capacity information gracefully in the UI.

#### Scenario: FUSE device shows "unknown" capacity
- **WHEN** a USB device is detected as a FUSE filesystem (AFC/MTP) and `getTotalSpace()` returns 0
- **THEN** the system SHALL display the device capacity as "未知" (unknown) instead of showing 0 B

### Implementation Notes (from defects found during testing)

#### Note: Files.copy() must be used instead of InputStream/OutputStream for FUSE compatibility
- **Context**: GVFS/AFC (iPhone), MTP, and other FUSE-based filesystems may not support `Files.newInputStream()` or `Files.size()` reliably
- **Decision**: Use `Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING)` for actual file transfer, as it is more compatible with FUSE filesystems
- **Trade-off**: `Files.copy()` is an atomic operation and cannot be interrupted mid-transfer. Cancel is only checked before and after the copy, not during.
- **Progress reporting**: Since `Files.copy()` doesn't provide intermediate progress, the progress jumps from 10% (pre-copy) to 90% (post-copy), then to 100% on completion

#### Note: TransferTask must remain in activeTransfers for frontend polling
- **Context**: The frontend polls `/api/usb/status/{taskId}` every 500ms to show progress
- **Decision**: Do NOT remove the task from `activeTransfers` after completion. Keep it so the frontend can poll and see `status: "done"` with `progress: 100`
- **Cleanup**: Tasks are naturally evicted as the ConcurrentHashMap is reused for subsequent transfers

#### Note: Path resolution for export destination
- **Context**: Using `Paths.get(mountPoint, targetPath)` can throw exceptions on some filesystems
- **Decision**: Use `Paths.get(mountPoint).resolve(targetPath).normalize()` instead, with path traversal check (`destPath.startsWith(mountPointPath)`)
