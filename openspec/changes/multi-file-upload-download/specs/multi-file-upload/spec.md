## Purpose

Let users select and upload more than one file — including multiple photos from the photo library on mobile — in a single upload action on the upload page, with per-file results and overall progress.

## ADDED Requirements

### Requirement: Select multiple files for upload
The upload page SHALL allow users to select one or more files in a single file-selection action, including selecting multiple photos from the photo library on iOS and Android.

#### Scenario: Select multiple files from the file dialog
- **WHEN** user activates the upload area and selects three files in the file dialog
- **THEN** the page SHALL add all three files to the selected-file list, showing each file name and size, and upload SHALL NOT start automatically

#### Scenario: Select multiple photos on a mobile device
- **WHEN** user opens the photo library from the upload area on an iOS or Android device and selects multiple photos
- **THEN** all of the selected photos SHALL be added to the selected-file list

#### Scenario: New selection replaces the previous selection
- **WHEN** the selected-file list is not empty and the user performs another selection action
- **THEN** the selected-file list SHALL contain exactly the files of the newest selection

#### Scenario: Remove a file before uploading
- **WHEN** user removes one file from the selected-file list
- **THEN** that file SHALL NOT be uploaded, and the remaining selected files SHALL stay selected for upload

### Requirement: Upload all selected files
The system SHALL upload every selected file and SHALL report the outcome per file, so that one failing file does not block the others.

#### Scenario: Upload multiple files successfully
- **WHEN** user starts an upload with multiple selected public files
- **THEN** every selected file SHALL be stored on the server, all of them SHALL appear in the public file list, and the page SHALL report each file as uploaded

#### Scenario: One file fails while others succeed
- **WHEN** user starts an upload with multiple selected files and one of them fails (for example it exceeds the configured maximum size, or its transfer is interrupted)
- **THEN** the other files SHALL still be uploaded and the page SHALL report the failing file separately from the successful ones

#### Scenario: Overall progress during a multi-file upload
- **WHEN** several selected files are being uploaded
- **THEN** the page SHALL display progress covering the upload as a whole

#### Scenario: Private option applies to the whole selection
- **WHEN** user enables the "private" option and uploads multiple selected files
- **THEN** every uploaded file SHALL be marked private, each SHALL expose its own share link, and none of them SHALL appear in the public file list

#### Scenario: Per-file status while uploading
- **WHEN** several selected files are being uploaded
- **THEN** each file in the selected-file list SHALL show its own status (waiting, uploading, uploaded, or failed) while the upload is in progress

#### Scenario: Result summary after a partially failed upload
- **WHEN** a multi-file upload finishes with some files failing
- **THEN** the page SHALL report how many files succeeded and how many failed, SHALL give a reason for each failed file, and SHALL require a new selection before another upload can start

### Requirement: File picker is activated natively
The upload page MUST open the file picker only through the native activation of the file input element, and MUST NOT trigger the picker programmatically, so that the selected files are not discarded by the browser.

#### Scenario: A single user gesture opens the picker once
- **WHEN** user taps or clicks the upload area once
- **THEN** the file picker SHALL open exactly once and the page SHALL NOT call any programmatic file-input activation
