# usb-file-transfer Specification

## Purpose
Enable file import from and export to connected USB devices, including MTP/AFC (Android/iPhone) and direct-mounted USB storage.
## Requirements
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

The system SHALL validate the target path and handle directory existence correctly during export to USB device.

#### Scenario: Export file to USB device successfully
- **WHEN** user selects a file from the server file list on the USB page, chooses a target USB device, specifies a target path, and clicks "Export to USB"
- **THEN** the system SHALL:
  1. Validate the target path does not contain MTP-invalid characters (`\ : ? * " < > |`)
  2. Validate the target path's last segment does not look like a filename (contains `.` extension)
  3. Check if the target directory exists on the USB device
  4. **If directory exists**: copy the file into that directory (appending the original filename)
  5. **If directory does NOT exist**: return a response with `code: "DIR_NOT_FOUND"` and the target path
  6. Display a success message with the final target path

#### Scenario: Export file to USB device fails due to write error
- **WHEN** user attempts to export a file to USB device but the target path is not writable
- **THEN** the system SHALL display an error message indicating a write permission error

#### Scenario: Export file to non-existent target directory
- **WHEN** user attempts to export a file to a target path on the USB device where the directory does not exist
- **THEN** the system SHALL display an error message indicating the target directory was not found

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
The progress display area SHALL maintain DOM element persistence across multiple operations,
ensuring that subsequent import/export operations can reuse the same DOM elements without page refresh.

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
  - The progress bar DOM elements (progress bar, percent label, filename label, cancel button) SHALL remain in the DOM after completion

#### Scenario: Export completion feedback
- **WHEN** a USB file export completes successfully
- **THEN** the system SHALL show a success message and the progress indicator SHALL reach 100%
- **AND** the progress bar DOM elements SHALL remain in the DOM after completion

#### Scenario: Transfer failure feedback
- **WHEN** a USB file import or export fails
- **THEN** the system SHALL show an inline error panel (not a browser alert) with the failure reason and a close button
- **AND** the progress bar DOM elements SHALL remain in the DOM after the error panel is displayed

### Requirement: User can cancel USB file transfer

The system SHALL allow users to cancel an ongoing USB file import or export operation.
The cancel button SHALL remain in the DOM after cancellation to allow visual status confirmation.

#### Scenario: Cancel import operation
- **WHEN** a file is being imported from a USB device and user clicks the "Cancel" button
- **THEN** the system SHALL stop the transfer, delete any partially copied file, and display a cancellation message, and the progress bar DOM elements SHALL remain in the DOM

#### Scenario: Cancel export operation
- **WHEN** a file is being exported to a USB device and user clicks the "Cancel" button
- **THEN** the system SHALL stop the transfer, delete any partially copied file on the USB device, and display a cancellation message, and the progress bar DOM elements SHALL remain in the DOM

### Requirement: USB device capacity display handles FUSE filesystems
The system SHALL handle FUSE filesystem (GVFS/AFC/MTP) capacity information gracefully in the UI.

#### Scenario: FUSE device shows "unknown" capacity
- **WHEN** a USB device is detected as a FUSE filesystem (AFC/MTP) and `getTotalSpace()` returns 0
- **THEN** the system SHALL display the device capacity as "未知" (unknown) instead of showing 0 B

### Requirement: User can create target directory during export

The system SHALL allow users to automatically create a non-existent target directory when exporting a file.

#### Scenario: Export with directory creation succeeds
- **WHEN** user attempts to export a file, the target directory does not exist, and user confirms with `createDirs: true`
- **THEN** the system SHALL create the target directory (and any parent directories), then copy the file into it

#### Scenario: Export with directory creation fails (path conflict)
- **WHEN** user attempts to export with `createDirs: true`, but a segment of the target path conflicts with an existing file on the MTP device
- **THEN** the system SHALL display an error message indicating that the path cannot be created due to a file/directory conflict

### Requirement: Path validation for illegal characters

The system SHALL validate the target path for characters and patterns not supported by MTP devices.

#### Scenario: Export with illegal characters in path
- **WHEN** user specifies a target path containing illegal characters (`\ : ? * " < > |`)
- **THEN** the system SHALL display an error message identifying the illegal character and explaining that MTP devices do not support it

#### Scenario: Export with filename-like path (path ends with extension)
- **WHEN** user specifies a target path whose last segment contains a file extension (e.g., `abc/test.jpg`)
- **THEN** the system SHALL display a warning message: "目标路径的最后一段看起来像文件名，请输入目录路径"

### Requirement: One-click copy path from USB file browser

The system SHALL allow users to copy the current directory path with one click in the USB file browser.

#### Scenario: Copy directory path successfully
- **WHEN** user clicks the "Copy Path" button next to a directory entry in the USB file browser
- **THEN** the system SHALL copy the relative path of that directory to the clipboard and display a brief "已复制" toast notification

### Requirement: User can perform multiple consecutive transfer operations

The system SHALL support consecutive USB import/export operations without requiring a page refresh.

#### Scenario: Import after previous import completion
- **WHEN** a USB file import completes or fails, and user clicks "Import" on another file
- **THEN** the system SHALL start the new import operation immediately and display its progress

#### Scenario: Export after previous export completion
- **WHEN** a USB file export completes or fails, and user clicks "Export to USB" on another file
- **THEN** the system SHALL start the new export operation immediately and display its progress

#### Scenario: Import after export completion
- **WHEN** a USB export completes or fails, and user clicks "Import" on a USB file
- **THEN** the system SHALL start the import operation immediately and display its progress

#### Scenario: Reset transfer card and start a new operation
- **WHEN** user clicks the "Continue browsing" or "Close" button after a completed/failed transfer, then clicks "Import" or "Export to USB" on another file
- **THEN** the system SHALL:
  - Reset the progress bar to 0%
  - Clear the previous status message
  - Enable the cancel button
  - Start the new operation

## Implementation Notes

- Files.copy() must be used instead of InputStream/OutputStream for FUSE compatibility.
- TransferTask must remain in activeTransfers for frontend polling.
- Path resolution for export destination uses resolve().normalize() with path traversal check.
