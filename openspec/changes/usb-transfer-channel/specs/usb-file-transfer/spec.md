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
- **WHEN** user selects a file from the file list, chooses a target USB device, specifies a target path, and clicks "Export"
- **THEN** the system SHALL copy the file to the specified path on the USB device and display a success message

#### Scenario: Export file to USB device with insufficient space
- **WHEN** user attempts to export a file to USB device but the device does not have enough free space
- **THEN** the system SHALL display an error message indicating insufficient space on the USB device

#### Scenario: Export file to USB device fails due to write error
- **WHEN** user attempts to export a file to USB device but the target path is not writable
- **THEN** the system SHALL display an error message indicating a write permission error

#### Scenario: Export file to non-existent target directory
- **WHEN** user attempts to export a file to a target path on the USB device where the directory does not exist
- **THEN** the system SHALL display an error message indicating the target directory was not found

### Requirement: USB file transfer shows progress
The system SHALL display real-time progress during USB file import and export operations.

#### Scenario: Import progress updates during transfer
- **WHEN** a file is being imported from a USB device
- **THEN** the system SHALL show a progress indicator that updates in real-time with the transfer percentage

#### Scenario: Export progress updates during transfer
- **WHEN** a file is being exported to a USB device
- **THEN** the system SHALL show a progress indicator that updates in real-time with the transfer percentage

#### Scenario: Transfer completion feedback
- **WHEN** a USB file import or export completes successfully
- **THEN** the system SHALL show a success message and the progress indicator SHALL reach 100%

#### Scenario: Transfer failure feedback
- **WHEN** a USB file import or export fails
- **THEN** the system SHALL show an error message with the failure reason

### Requirement: User can cancel USB file transfer
The system SHALL allow users to cancel an ongoing USB file import or export operation.

#### Scenario: Cancel import operation
- **WHEN** a file is being imported from a USB device and user clicks the "Cancel" button
- **THEN** the system SHALL stop the transfer, delete any partially copied file, and display a cancellation message

#### Scenario: Cancel export operation
- **WHEN** a file is being exported to a USB device and user clicks the "Cancel" button
- **THEN** the system SHALL stop the transfer, delete any partially copied file on the USB device, and display a cancellation message
