## ADDED Requirements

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

### Requirement: Delete file from file list
The system SHALL allow users to delete any file from the public file list.

#### Scenario: Delete public file
- **WHEN** user clicks the delete button on a file in the public list
- **THEN** the system SHALL remove the file from the list and delete the file from the server

#### Scenario: Confirm before deletion
- **WHEN** user clicks the delete button
- **THEN** the system SHALL show a confirmation dialog before proceeding with deletion

#### Scenario: File list updates after deletion
- **WHEN** a file is successfully deleted
- **THEN** the file SHALL no longer appear in the file list

### Requirement: Delete private file via share page
The system SHALL allow users to delete private files from the share page.

#### Scenario: Delete private file from share page
- **WHEN** user visits a private share page and clicks the delete button
- **THEN** the system SHALL delete the file and the share link SHALL become invalid

### Requirement: File size formatting
The system SHALL display file sizes in a human-readable format (e.g., "1.5 MB", "234 KB").

#### Scenario: Display file size in human-readable format
- **WHEN** the file list is displayed
- **THEN** file sizes SHALL be shown in appropriate units (B, KB, MB, GB) with one decimal place
