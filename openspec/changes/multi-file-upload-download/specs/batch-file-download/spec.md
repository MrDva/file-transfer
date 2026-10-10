## Purpose

Let users select several files from the home page list and download them together as a single ZIP archive, so batch download works the same on desktop and mobile Chrome instead of relying on multiple browser downloads.

## ADDED Requirements

### Requirement: Select files for batch download
The home page file list SHALL let users select one or more public files before starting a download, on both the desktop table layout and the mobile card layout.

#### Scenario: Select individual files
- **WHEN** user selects two files in the file list
- **THEN** the page SHALL show that two files are selected and SHALL enable the batch download action

#### Scenario: Select all files
- **WHEN** user activates "select all"
- **THEN** every file currently displayed in the list SHALL be selected

#### Scenario: No file selected
- **WHEN** no file is selected
- **THEN** the batch download action SHALL stay disabled or SHALL tell the user to select at least one file, and the system SHALL NOT start any download

#### Scenario: Selection available on mobile layout
- **WHEN** the home page is rendered in the mobile card layout
- **THEN** user SHALL be able to select files and start a batch download exactly as in the desktop table layout

### Requirement: Download selected files as one ZIP archive
The system SHALL provide an endpoint that packages the selected files into a single ZIP archive and returns it as one download.

#### Scenario: Batch download multiple files
- **WHEN** user starts a batch download with multiple selected files
- **THEN** the system SHALL return one ZIP archive containing every selected file under its original file name, delivered as a single attachment download named by the server

#### Scenario: Archive file name
- **WHEN** the ZIP archive is returned
- **THEN** the download SHALL use an archive file name that identifies it as a batch of transferred files and is safe to serve to non-ASCII environments and to mobile browsers

#### Scenario: Duplicate file names inside the archive
- **WHEN** two selected files have the same original file name
- **THEN** the archive SHALL contain both files under distinct entry names, without one overwriting the other

#### Scenario: Unsafe entry names
- **WHEN** a selected file's original name contains path separators or traversal sequences
- **THEN** the archive entry name SHALL be sanitized so that extracting the archive cannot write outside the extraction directory

#### Scenario: Unknown or missing file
- **WHEN** the request references an id that does not exist, or a file whose content is missing on disk
- **THEN** the system SHALL respond with 404 and SHALL NOT return a partial archive

#### Scenario: Empty selection received by the server
- **WHEN** the request contains no file ids
- **THEN** the system SHALL respond with 400 and SHALL NOT return an archive

#### Scenario: Selection larger than the allowed maximum
- **WHEN** the request references more file ids than the configured maximum for one archive
- **THEN** the system SHALL respond with 400 and SHALL NOT return an archive

#### Scenario: Home page stays on the file list after starting a batch download
- **WHEN** user starts a batch download from the home page
- **THEN** the browser SHALL save the ZIP archive without navigating away from the file list, and the selection made before the download SHALL remain

### Requirement: Single file download stays available
The system SHALL keep the existing per-file download action working unchanged next to the batch download action.

#### Scenario: Download a single file after selecting others
- **WHEN** user selects several files in the list and downloads one of them with the per-file download action
- **THEN** that file SHALL be downloaded on its own with its original file name, and the batch selection SHALL stay intact
