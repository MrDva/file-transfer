## MODIFIED Requirements

### Requirement: USB file transfer shows progress

The system SHALL display real-time progress during USB file import and export operations.
The progress display area SHALL maintain DOM element persistence across multiple operations,
ensuring that subsequent import/export operations can reuse the same DOM elements without page refresh.

#### Scenario: Import progress updates during transfer
- **WHEN** a file is being imported from a USB device
- **THEN** the system SHALL show a progress indicator that updates in real-time with the transfer percentage

#### Scenario: Export progress updates during transfer
- **WHEN** a file is being exported to a USB device
- **THEN** the system SHALL show a progress indicator that updates in real-time with the transfer percentage

#### Scenario: Transfer completion feedback with navigation guidance
- **WHEN** a USB file import completes successfully
- **THEN** the system SHALL:
  - Show a success message explaining that the file has been copied to the server
  - Provide a clickable link/button to navigate to the home page file list
  - Provide a "Continue browsing" button to stay on the USB page
  - The progress indicator SHALL reach 100%
  - The progress bar DOM elements (progress bar, percent label, filename label, cancel button) SHALL remain in the DOM after completion

#### Scenario: Export completion feedback
- **WHEN** a USB file export completes successfully
- **THEN** the system SHALL show a success message and the progress indicator SHALL reach 100%
- **AND** the progress bar DOM elements SHALL remain in the DOM after completion

#### Scenario: Transfer failure feedback
- **WHEN** a USB file import or export fails
- **THEN** the system SHALL show an inline error panel (not a browser alert) with the failure reason and a close button
- **AND** the progress bar DOM elements SHALL remain in the DOM after the error panel is displayed

### Requirement: User can cancel USB file transfer

The system SHALL allow users to cancel an ongoing USB file import or export operation.
The cancel button SHALL remain in the DOM after cancellation to allow visual status confirmation.

#### Scenario: Cancel import operation
- **WHEN** a file is being imported from a USB device and user clicks the "Cancel" button
- **THEN** the system SHALL stop the transfer, delete any partially copied file, and display a cancellation message, and the progress bar DOM elements SHALL remain in the DOM

#### Scenario: Cancel export operation
- **WHEN** a file is being exported to a USB device and user clicks the "Cancel" button
- **THEN** the system SHALL stop the transfer, delete any partially copied file on the USB device, and display a cancellation message, and the progress bar DOM elements SHALL remain in the DOM

## ADDED Requirements

### Requirement: User can perform multiple consecutive transfer operations

The system SHALL support consecutive USB import/export operations without requiring a page refresh.

#### Scenario: Import after previous import completion
- **WHEN** a USB file import completes or fails, and user clicks "Import" on another file
- **THEN** the system SHALL start the new import operation immediately and display its progress

#### Scenario: Export after previous export completion
- **WHEN** a USB file export completes or fails, and user clicks "Export to USB" on another file
- **THEN** the system SHALL start the new export operation immediately and display its progress

#### Scenario: Import after export completion
- **WHEN** a USB export completes or fails, and user clicks "Import" on a USB file
- **THEN** the system SHALL start the import operation immediately and display its progress

#### Scenario: Reset transfer card and start a new operation
- **WHEN** user clicks the "Continue browsing" or "Close" button after a completed/failed transfer, then clicks "Import" or "Export to USB" on another file
- **THEN** the system SHALL:
  - Reset the progress bar to 0%
  - Clear the previous status message
  - Enable the cancel button
  - Start the new operation
