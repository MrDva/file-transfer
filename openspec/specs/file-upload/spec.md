# file-upload Specification

## Purpose
TBD - created by archiving change lan-file-transfer. Update Purpose after archive.

## Requirements

### Requirement: User can upload files via web page
The system SHALL provide a web page where users can upload files through file selection or drag-and-drop.

#### Scenario: Upload file via file selector
- **WHEN** user clicks the upload button and selects a file from the file dialog
- **THEN** the file SHALL be uploaded to the server and appear in the public file list

#### Scenario: Upload file via drag-and-drop
- **WHEN** user drags a file onto the upload area
- **THEN** the file SHALL be uploaded to the server and appear in the public file list

### Requirement: Upload progress display
The system SHALL display real-time upload progress to the user during file upload.

#### Scenario: Progress bar updates during upload
- **WHEN** a file is being uploaded
- **THEN** the system SHALL show a progress bar that updates in real-time with the upload percentage

#### Scenario: Upload completion feedback
- **WHEN** the file upload completes successfully
- **THEN** the system SHALL show a success message and the progress bar SHALL reach 100%

### Requirement: Configurable file size limit
The system SHALL enforce a configurable maximum file size for uploads, defaulting to 500MB.

#### Scenario: Upload file within size limit
- **WHEN** user uploads a file smaller than the configured maximum size
- **THEN** the upload SHALL proceed normally

#### Scenario: Upload file exceeding size limit
- **WHEN** user uploads a file larger than the configured maximum size
- **THEN** the system SHALL reject the upload and display an error message

### Requirement: Private file upload option
The system SHALL allow users to mark uploaded files as "private" during upload, generating a unique share link.

#### Scenario: Upload public file
- **WHEN** user uploads a file without checking the "private" option
- **THEN** the file SHALL appear in the public file list on the home page

#### Scenario: Upload private file
- **WHEN** user uploads a file with the "private" option checked
- **THEN** the system SHALL generate a unique share link and the file SHALL NOT appear in the public file list
