# device-identity Specification

## Purpose
TBD - created by archiving change add-chat-functionality. Update Purpose after archive.
## Requirements
### Requirement: Device Registration
The system SHALL allow devices to register with a unique identity without requiring user accounts.

#### Scenario: First-time device registration
- **WHEN** a device accesses the chat page for the first time and has no deviceId in localStorage
- **THEN** the frontend SHALL call POST /api/chat/register to obtain a new unique deviceId
- **THEN** the server SHALL return a JSON response containing deviceId and a prompt for alias
- **THEN** the frontend SHALL store the deviceId and user-provided alias in localStorage

#### Scenario: Returning device identification
- **WHEN** a device accesses the chat page and already has deviceId and alias stored in localStorage
- **THEN** the frontend SHALL send these credentials via POST /api/chat/register
- **THEN** the server SHALL recognize the existing deviceId and return the existing registration
- **THEN** the device SHALL be identified as the same device without creating duplicate registration

#### Scenario: Alias update
- **WHEN** a registered device sends a new alias via POST /api/chat/register
- **THEN** the server SHALL update the device's alias in the database
- **THEN** the server SHALL return the updated alias

### Requirement: Device Heartbeat
The system SHALL track device online status through periodic heartbeat signals.

#### Scenario: Regular heartbeat
- **WHEN** a registered device sends a POST /api/chat/heartbeat every 30 seconds
- **THEN** the server SHALL update the device's lastSeenAt timestamp

#### Scenario: Online device list
- **WHEN** any device requests GET /api/chat/devices
- **THEN** the server SHALL return a list of devices whose lastSeenAt is within the last 2 minutes
- **THEN** the response SHALL exclude the requesting device itself from the list
- **THEN** each device entry SHALL include deviceId, alias, and lastSeenAt

### Requirement: Device Identity Persistence
The system SHALL persist device registration data to survive server restarts.

#### Scenario: Server restart
- **WHEN** the server restarts
- **THEN** all previously registered device data SHALL remain available from the H2 database
- **THEN** returning devices SHALL be recognized by their previously assigned deviceId

