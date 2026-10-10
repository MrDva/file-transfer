## MODIFIED Requirements

### Requirement: User can upload files via web page
The system SHALL provide a web page where users can upload files through file selection or drag-and-drop, and each selection or drop SHALL be able to carry one file or several files at once.

#### Scenario: Upload file via file selector
- **WHEN** user clicks the upload button and selects a file from the file dialog
- **THEN** the file SHALL be uploaded to the server and appear in the public file list

#### Scenario: Upload several files via one file selection
- **WHEN** user clicks the upload button and selects several files in the file dialog, then starts the upload
- **THEN** every selected file SHALL be uploaded to the server and SHALL appear in the public file list

#### Scenario: Upload file via drag-and-drop
- **WHEN** user drags a file onto the upload area
- **THEN** the file SHALL be uploaded to the server and appear in the public file list

#### Scenario: Upload several files via drag-and-drop
- **WHEN** user drags several files onto the upload area at once and starts the upload
- **THEN** every dropped file SHALL be uploaded to the server and SHALL appear in the public file list
