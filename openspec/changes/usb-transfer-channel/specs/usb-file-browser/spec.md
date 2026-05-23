## ADDED Requirements

### Requirement: User can browse USB device file directory
The system SHALL allow users to browse the file directory structure of a connected USB device through the web interface.

#### Scenario: Browse root directory of USB device
- **WHEN** user selects a detected USB device on the USB management page
- **THEN** the system SHALL display the root directory contents of that device, showing file names, sizes, and last modified dates

#### Scenario: Navigate into a subdirectory
- **WHEN** user clicks on a directory in the USB file browser
- **THEN** the system SHALL display the contents of that subdirectory

#### Scenario: Navigate back to parent directory
- **WHEN** user clicks the "Go Up" or "Parent Directory" button while browsing a subdirectory
- **THEN** the system SHALL display the contents of the parent directory

#### Scenario: Browse empty directory
- **WHEN** user navigates to a directory that contains no files or subdirectories
- **THEN** the system SHALL display an empty state message indicating the directory is empty

### Requirement: USB file browser shows file details
The system SHALL display file details (name, size, last modified date, type) for each file in the USB device directory listing.

#### Scenario: View file details in USB browser
- **WHEN** user browses a directory on a USB device
- **THEN** each file SHALL be displayed with its name, size (human-readable format), last modified date, and file type icon

#### Scenario: Directory entry shows folder indicator
- **WHEN** user browses a directory that contains subdirectories
- **THEN** each subdirectory SHALL be displayed with a folder icon and its name

### Requirement: USB file browser supports path navigation
The system SHALL support path-based navigation, allowing users to navigate to specific directories by path.

#### Scenario: Navigate to specific path
- **WHEN** user provides a specific path on the USB device
- **THEN** the system SHALL display the contents of that path if it exists and is accessible

#### Scenario: Navigate to non-existent path
- **WHEN** user provides a path that does not exist on the USB device
- **THEN** the system SHALL display an error message indicating the path was not found
