# chat-messaging Specification

## Purpose
TBD - created by archiving change add-chat-functionality. Update Purpose after archive.
## Requirements
### Requirement: Send Public Message
The system SHALL allow a device to send a public text message visible to all online devices.

#### Scenario: Send public message successfully
- **WHEN** a registered device sends POST /api/chat/send with content="Hello everyone" and type="public"
- **THEN** the server SHALL store the message with messageType="public" and targetDeviceId=null
- **THEN** the server SHALL return a JSON response with the created message including id, senderAlias, content, and createdAt
- **THEN** the server SHALL push this message to all connected SSE clients via their device-specific event streams

### Requirement: Send Private Message
The system SHALL allow a device to send a private text message to a specific target device.

#### Scenario: Send private message successfully
- **WHEN** a registered device sends POST /api/chat/send with content="Hi there", type="private", and targetDeviceId="abc123"
- **THEN** the server SHALL store the message with messageType="private" and targetDeviceId="abc123"
- **THEN** the server SHALL return a JSON response with the created message
- **THEN** the server SHALL push this message ONLY to the sender's SSE stream AND the target device's SSE stream

#### Scenario: Send private message without target
- **WHEN** a registered device sends POST /api/chat/send with type="private" but no targetDeviceId
- **THEN** the server SHALL reject the request with HTTP 400 and an error message

### Requirement: SSE Real-time Message Push
The system SHALL use Server-Sent Events to push new messages to connected devices in real-time.

#### Scenario: SSE connection establishment
- **WHEN** a device accesses the chat page
- **THEN** the frontend SHALL establish an SSE connection to GET /api/chat/events?deviceId={deviceId}
- **THEN** the server SHALL create a dedicated SSE emitter for this device
- **THEN** the server SHALL send an initial "connected" event to confirm the connection

#### Scenario: Receive public message via SSE
- **WHEN** a new public message is created
- **THEN** the server SHALL send an SSE event with type="message" and the message JSON payload to ALL connected SSE emitters

#### Scenario: Receive private message via SSE
- **WHEN** a new private message targeting device "abc123" is created
- **THEN** the server SHALL send an SSE event with type="message" and the message JSON payload ONLY to the emitter for device "abc123" AND the emitter for the sender device

#### Scenario: SSE connection auto-reconnect
- **WHEN** an SSE connection is lost (network issue, server restart)
- **THEN** the frontend SHALL automatically attempt to reconnect using native EventSource reconnection behavior
- **THEN** on reconnection, the frontend SHALL check the last received message id and request any missed messages

### Requirement: Frontend Message Display
The system SHALL display messages in a floating chat box at the bottom-right of the page.

#### Scenario: Message display in chat box
- **WHEN** a message is received via SSE or loaded from history
- **THEN** the frontend SHALL display it in the chat box with sender alias, content, and timestamp
- **THEN** public messages SHALL be shown with a "public" indicator
- **THEN** private messages SHALL be shown with a "private" indicator and target alias

#### Scenario: Chat box toggle
- **WHEN** user clicks the chat toggle button
- **THEN** the floating chat box SHALL expand/collapse with animation
- **THEN** the chat box SHALL NOT overlap the main file transfer UI when collapsed

### Requirement: Online Devices List
The system SHALL display a list of currently online devices for selecting private message targets.

#### Scenario: Device list display
- **WHEN** the chat box is open
- **THEN** the frontend SHALL display a list of currently online devices (excluding self) obtained from GET /api/chat/devices
- **THEN** each device entry SHALL show the device alias
- **THEN** user SHALL be able to click a device to start a private conversation

#### Scenario: Device list refresh
- **WHEN** the chat box is open
- **THEN** the frontend SHALL refresh the device list every 30 seconds

