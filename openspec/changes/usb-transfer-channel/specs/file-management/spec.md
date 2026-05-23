## ADDED Requirements

### Requirement: File list shows source channel filter
The system SHALL allow users to filter the file list by source channel (Web, Bluetooth, USB, or All).

#### Scenario: Filter files by USB source
- **WHEN** user selects the "USB" filter tab on the file list page
- **THEN** the system SHALL display only files that were imported via USB

#### Scenario: Filter files by all sources
- **WHEN** user selects the "All" filter tab on the file list page
- **THEN** the system SHALL display files from all source channels (Web, Bluetooth, USB)

### Requirement: File list shows source channel badge
The system SHALL display a source channel badge on each file entry in the file list, indicating whether the file was uploaded via Web, received via Bluetooth, or imported via USB.

#### Scenario: USB file shows USB badge
- **WHEN** a file imported via USB appears in the file list
- **THEN** the file entry SHALL display a "USB" badge or label indicating its source

#### Scenario: Mixed source files show correct badges
- **WHEN** files from different source channels (Web, Bluetooth, USB) appear in the file list
- **THEN** each file entry SHALL display the correct badge corresponding to its source channel
