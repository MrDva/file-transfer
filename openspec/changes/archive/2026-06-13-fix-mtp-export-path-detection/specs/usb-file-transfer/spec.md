## MODIFIED Requirements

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

## ADDED Requirements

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
