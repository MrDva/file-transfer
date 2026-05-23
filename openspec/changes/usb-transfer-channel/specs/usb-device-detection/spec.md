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
The system SHALL distinguish between USB storage devices (automatically mounted by the OS), MTP devices (e.g., Android phones requiring FUSE mounting), and AFC devices (Apple devices like iPhone/iPad).

#### Scenario: Detect USB storage device
- **WHEN** a USB storage device (USB flash drive, external HDD) is connected and mounted
- **THEN** the system SHALL identify it as type "STORAGE" and show its mount point

#### Scenario: Detect MTP device
- **WHEN** an MTP device (Android phone) is connected and accessible
- **THEN** the system SHALL identify it as type "MTP" and show its mount point if available

#### Scenario: Detect AFC device (Apple iPhone/iPad)
- **WHEN** an Apple device (iPhone/iPad) is connected via USB and accessible through GVFS
- **THEN** the system SHALL identify it as type "AFC" and show its mount point under `/run/user/*/gvfs/afc:*`
- **NOTE:** Apple devices use the AFC (Apple File Protocol) protocol, not MTP. The GVFS mount path contains "afc" rather than "mtp".

### Requirement: System generates friendly device names
The system SHALL generate human-readable device names for connected devices, especially for GVFS-mounted devices with technical path names.

#### Scenario: Generate friendly name for AFC device
- **WHEN** an Apple device is detected via GVFS with a path like `afc:host=UDID,port=3`
- **THEN** the system SHALL extract the UDID from the path and display a friendly name like `iPhone (UDID_PREFIX...)`

#### Scenario: Generate friendly name for MTP device
- **WHEN** an Android device is detected via GVFS with a path containing "mtp"
- **THEN** the system SHALL strip the "mtp:" prefix and display the remaining name, truncated to 30 characters if needed

#### Scenario: Fallback device name
- **WHEN** the device type is unknown or the name cannot be parsed
- **THEN** the system SHALL display a generic name like "Apple 设备", "Android 设备", or "相机设备" based on the detected protocol
