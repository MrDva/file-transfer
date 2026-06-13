# file-management Specification

## Purpose
TBD - created by archiving change lan-file-transfer. Update Purpose after archive.

## Requirements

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
