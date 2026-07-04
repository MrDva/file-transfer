# chat-history Specification

## Purpose
TBD - created by archiving change add-chat-functionality. Update Purpose after archive.
## Requirements
### Requirement: Public Message History
The system SHALL allow retrieval of public message history with pagination.

#### Scenario: Load public messages
- **WHEN** a device requests GET /api/chat/messages?type=public
- **THEN** the server SHALL return the most recent 50 public messages ordered by createdAt descending
- **THEN** each message SHALL include id, senderAlias, senderDeviceId, content, messageType, and createdAt

#### Scenario: Paginate public messages
- **WHEN** a device requests GET /api/chat/messages?type=public&offset=50&limit=50
- **THEN** the server SHALL return the next 50 messages (skipping the first 50)
- **THEN** the response SHALL include a hasMore flag indicating whether more messages exist

### Requirement: Private Message History
The system SHALL allow retrieval of private message history between two devices.

#### Scenario: Load private messages with another device
- **WHEN** a device requests GET /api/chat/messages?type=private&with=abc123
- **THEN** the server SHALL return the most recent 50 messages exchanged between the requesting device and device abc123
- **THEN** the messages SHALL include both sent and received messages between these two devices

#### Scenario: Paginate private messages
- **WHEN** a device requests GET /api/chat/messages?type=private&with=abc123&offset=50&limit=50
- **THEN** the server SHALL return the next 50 private messages

### Requirement: Message Storage
The system SHALL persist all chat messages in the H2 database.

#### Scenario: Message persistence after server restart
- **WHEN** a message is sent and the server restarts
- **THEN** the message SHALL remain available in the database
- **THEN** history queries SHALL still return the message after restart

#### Scenario: Message ordering
- **WHEN** messages are retrieved
- **THEN** they SHALL be ordered by createdAt from newest to oldest (for display reverse order)

