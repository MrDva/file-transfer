## ADDED Requirements

### Requirement: System detects connected USB devices
The system SHALL detect USB devices connected to the computer, including USB storage devices and MTP devices (e.g., Android phones).

#### Scenario: Scan USB devices successfully
- **WHEN** user clicks the "Scan USB Devices" button on the USB management page
- **THEN** the system SHALL scan for connected USB devices and return a list of detected devices with their names, mount points, and types

#### Scenario: No USB devices connected
- **WHEN** user clicks the "Scan USB Devices" button and no USB devices are connected
- **THEN** the system SHALL display an empty state message indicating no USB devices were found

#### Scenario: USB device detection with missing system tools
- **WHEN** the system attempts to scan USB devices but required system tools (lsusb) are not available
- **THEN** the system SHALL return an error message indicating missing dependencies

### Requirement: System displays USB device information
The system SHALL display detailed information for each detected USB device, including device name, mount point, device type, total capacity, and available space.

#### Scenario: View USB device details
- **WHEN** the system detects one or more USB devices
- **THEN** each device SHALL be displayed with its name, mount point, type (MTP/STORAGE), total capacity, and available space

#### Scenario: USB device capacity information unavailable
- **WHEN** the system cannot determine the capacity or available space of a USB device
- **THEN** the system SHALL display "Unknown" for the unavailable capacity information

### Requirement: System distinguishes USB device types
The system SHALL distinguish between USB storage devices (automatically mounted by the OS) and MTP devices (e.g., Android phones requiring FUSE mounting).

#### Scenario: Detect USB storage device
- **WHEN** a USB storage device (USB flash drive, external HDD) is connected and mounted
- **THEN** the system SHALL identify it as type "STORAGE" and show its mount point

#### Scenario: Detect MTP device
- **WHEN** an MTP device (Android phone) is connected and accessible
- **THEN** the system SHALL identify it as type "MTP" and show its mount point if available
