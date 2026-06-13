# file-download Specification

## Purpose
TBD - created by archiving change lan-file-transfer. Update Purpose after archive.

## Requirements

### Requirement: Public file list display
The system SHALL display a list of all public (non-private) files on the home page, showing file name, size, and upload time.

#### Scenario: View public file list
- **WHEN** user visits the home page
- **THEN** the system SHALL display a list of all public files with their name, size, and upload time

#### Scenario: Empty public file list
- **WHEN** user visits the home page and no public files exist
- **THEN** the system SHALL display an empty state message indicating no files are available

### Requirement: Download public files
The system SHALL allow users to download any public file from the file list.

#### Scenario: Download public file
- **WHEN** user clicks the download button on a public file
- **THEN** the system SHALL start downloading the file with its original filename

### Requirement: Access private files via share link
The system SHALL allow users to access and download private files through a unique share link.

#### Scenario: Access private file with valid share link
- **WHEN** user visits a valid share link URL
- **THEN** the system SHALL display the file information and a download button

#### Scenario: Access private file with invalid share link
- **WHEN** user visits an invalid or expired share link URL
- **THEN** the system SHALL display a 404 error page

### Requirement: File download with original filename
The system SHALL serve downloaded files with their original filename, not the server-side stored name.

#### Scenario: Download preserves original filename
- **WHEN** user downloads a file
- **THEN** the downloaded file SHALL have the same filename as the original uploaded file
