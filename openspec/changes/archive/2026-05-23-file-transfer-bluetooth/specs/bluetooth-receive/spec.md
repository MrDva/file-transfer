## ADDED Requirements

### Requirement: Automatically receive files via Bluetooth
The system SHALL automatically detect and store files received via Bluetooth OBEX Object Push.

#### Scenario: Receive file from Bluetooth device
- **WHEN** a nearby Bluetooth device sends a file to the system via OBEX Object Push
- **THEN** the system SHALL automatically receive the file, store it in the uploads directory, and record its metadata

#### Scenario: Receive multiple files sequentially
- **WHEN** multiple files are received via Bluetooth in sequence
- **THEN** the system SHALL process each file independently and record them as separate entries

### Requirement: Identify Bluetooth-received files
The system SHALL mark files received via Bluetooth with their source and originating device information.

#### Scenario: Bluetooth file has source identifier
- **WHEN** a file is received via Bluetooth
- **THEN** the file metadata SHALL have source set to "BLUETOOTH" and record the sending device name if available

#### Scenario: View Bluetooth-received files in file list
- **WHEN** user views the file list filtered by Bluetooth source
- **THEN** the system SHALL display only files received via Bluetooth, showing their source indicator

### Requirement: Bluetooth receive directory monitoring
The system SHALL monitor the obexd receive directory for new files and process them automatically.

#### Scenario: New file appears in receive directory
- **WHEN** a new file appears in the configured Bluetooth receive directory
- **THEN** the system SHALL move the file to the uploads directory and create a FileMeta record

#### Scenario: Receive directory is not accessible
- **WHEN** the configured Bluetooth receive directory does not exist or is not writable
- **THEN** the system SHALL log an error and disable the Bluetooth receive watcher
