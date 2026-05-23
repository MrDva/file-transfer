## ADDED Requirements

### Requirement: Bluetooth management page
The system SHALL provide a dedicated web page for Bluetooth file management.

#### Scenario: Access Bluetooth management page
- **WHEN** user navigates to the Bluetooth management page
- **THEN** the system SHALL display the Bluetooth adapter status, paired devices list, and received files section

#### Scenario: Bluetooth management page with no received files
- **WHEN** user opens the Bluetooth management page and no files have been received via Bluetooth
- **THEN** the system SHALL display an empty state message indicating no Bluetooth files have been received

### Requirement: Filter files by source channel
The system SHALL allow users to filter the file list by source channel (Web upload or Bluetooth).

#### Scenario: Filter by Bluetooth source
- **WHEN** user selects the "Bluetooth" filter on the file list page
- **THEN** the system SHALL display only files received via Bluetooth

#### Scenario: Filter by Web source
- **WHEN** user selects the "Web" filter on the file list page
- **THEN** the system SHALL display only files uploaded via the web interface

#### Scenario: Show all files
- **WHEN** user selects the "All" filter on the file list page
- **THEN** the system SHALL display all files regardless of source channel

### Requirement: Source indicator in file list
The system SHALL visually indicate the source channel (Web/Bluetooth) for each file in the file list.

#### Scenario: File list shows source badge
- **WHEN** the file list is displayed
- **THEN** each file entry SHALL show a badge or icon indicating whether it was uploaded via Web or received via Bluetooth

### Requirement: Delete Bluetooth-received files
The system SHALL allow users to delete files that were received via Bluetooth.

#### Scenario: Delete Bluetooth file from management page
- **WHEN** user clicks the delete button on a Bluetooth-received file
- **THEN** the system SHALL delete the file and its metadata after confirmation
