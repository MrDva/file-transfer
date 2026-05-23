## ADDED Requirements

### Requirement: Send file to paired Bluetooth device
The system SHALL allow users to select a file from the file list and send it to a paired Bluetooth device.

#### Scenario: Send file to selected device
- **WHEN** user selects a file from the file list and chooses a paired Bluetooth device as the target
- **THEN** the system SHALL initiate a Bluetooth file transfer to the selected device

#### Scenario: Send file with no paired devices
- **WHEN** user attempts to send a file but no Bluetooth devices are paired
- **THEN** the system SHALL display a message asking the user to pair a device first

#### Scenario: Send file to unavailable device
- **WHEN** user attempts to send a file to a paired device that is out of range or turned off
- **THEN** the system SHALL display an error message indicating the device is unreachable

### Requirement: Display Bluetooth send progress
The system SHALL show real-time progress of an ongoing Bluetooth file transfer.

#### Scenario: Transfer progress updates
- **WHEN** a Bluetooth file transfer is in progress
- **THEN** the system SHALL display the transfer progress (percentage, speed, remaining time)

#### Scenario: Transfer completes successfully
- **WHEN** a Bluetooth file transfer completes successfully
- **THEN** the system SHALL display a success notification with the file name and target device

#### Scenario: Transfer fails
- **WHEN** a Bluetooth file transfer fails
- **THEN** the system SHALL display an error notification with the failure reason

### Requirement: Cancel ongoing Bluetooth transfer
The system SHALL allow users to cancel an ongoing Bluetooth file transfer.

#### Scenario: Cancel transfer
- **WHEN** user clicks the "Cancel" button during an active Bluetooth transfer
- **THEN** the system SHALL abort the transfer and display a cancellation message
