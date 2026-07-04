# file-preview Specification

## Purpose
TBD - created by archiving change add-file-preview. Update Purpose after archive.
## Requirements
### Requirement: File preview API
The system SHALL provide a preview API endpoint that returns previewable content based on file type.

#### Scenario: Preview image file
- **WHEN** user requests preview for a file with image MIME type (image/jpeg, image/png, image/gif, image/bmp, image/webp, image/svg+xml)
- **THEN** the system SHALL return a redirect or direct URL to the file for the browser to render as an image

#### Scenario: Preview text file
- **WHEN** user requests preview for a file with text MIME type (text/plain, text/csv, text/html, text/css, text/javascript) or code-related MIME types (application/json, application/xml)
- **THEN** the system SHALL read the file content, detect its character encoding, and return the text content as a string

#### Scenario: Preview PDF file
- **WHEN** user requests preview for a file with MIME type application/pdf
- **THEN** the system SHALL return the file as an inline resource for the browser's native PDF viewer

#### Scenario: Preview audio file
- **WHEN** user requests preview for a file with audio MIME type (audio/mpeg, audio/wav, audio/ogg, audio/flac)
- **THEN** the system SHALL return the file as a streaming resource for browser audio playback

#### Scenario: Preview video file
- **WHEN** user requests preview for a file with video MIME type (video/mp4, video/webm, video/ogg, video/x-matroska)
- **THEN** the system SHALL return the file as a streaming resource for browser video playback

#### Scenario: Preview unsupported file type
- **WHEN** user requests preview for a file with an unsupported MIME type
- **THEN** the system SHALL return a 400 Bad Request response with a message indicating the file type is not supported for preview

### Requirement: Text preview size limit
The system SHALL enforce a configurable maximum size for text file previews to prevent memory issues.

#### Scenario: Text file within limit
- **WHEN** a text file is smaller than or equal to the configured preview max size
- **THEN** the full file content SHALL be read and returned

#### Scenario: Text file exceeds limit
- **WHEN** a text file is larger than the configured preview max size
- **THEN** the system SHALL read only the first N bytes (where N equals the configured max size) and append a truncation message

#### Scenario: Truncation message display
- **WHEN** a text file is truncated due to exceeding the preview max size
- **THEN** the system SHALL append a message at the end of the content indicating truncation (e.g., "\n\n...（文件过大，仅显示前 10MB）")

#### Scenario: Configurable preview max size
- **WHEN** the system starts
- **THEN** the preview max size SHALL be configurable via the `file.preview-max-size` property with a default value of 10MB

### Requirement: Text encoding detection
The system SHALL detect the character encoding of text files to display content correctly.

#### Scenario: UTF-8 encoded text file
- **WHEN** a text file is encoded in UTF-8
- **THEN** the system SHALL detect the encoding and return content as UTF-8

#### Scenario: GBK/GB2312 encoded text file
- **WHEN** a text file is encoded in GBK or GB2312
- **THEN** the system SHALL detect the encoding and transcode the content to UTF-8

### Requirement: Preview button on home page
The system SHALL display a preview button for each file in the public file list.

#### Scenario: Preview button visible on file list
- **WHEN** the home page loads with files in the public file list
- **THEN** each file row SHALL include a "预览" button in the operations column

#### Scenario: Click preview shows modal
- **WHEN** user clicks the "预览" button on a file
- **THEN** the system SHALL open a modal dialog and load the preview content

### Requirement: Preview modal
The system SHALL display file preview content in a modal dialog.

#### Scenario: Image preview in modal
- **WHEN** the previewed file is an image
- **THEN** the modal SHALL display the image with auto-sizing to fit the modal

#### Scenario: Text preview in modal
- **WHEN** the previewed file is a text file
- **THEN** the modal SHALL display the text content in a `<pre>` element with monospace font and scrollable area

#### Scenario: PDF preview in modal
- **WHEN** the previewed file is a PDF
- **THEN** the modal SHALL embed an `<iframe>` pointing to the PDF URL for browser native PDF viewer

#### Scenario: Audio preview in modal
- **WHEN** the previewed file is an audio file
- **THEN** the modal SHALL display an `<audio>` player with playback controls

#### Scenario: Video preview in modal
- **WHEN** the previewed file is a video file
- **THEN** the modal SHALL display a `<video>` player with playback controls

#### Scenario: Unsupported type in modal
- **WHEN** the previewed file type is not supported
- **THEN** the modal SHALL display a message indicating the file type is not supported for preview

#### Scenario: Close preview modal
- **WHEN** user clicks the close button or outside the modal
- **THEN** the modal SHALL close and stop any media playback

### Requirement: Preview on share page
The system SHALL provide preview functionality on private file share pages.

#### Scenario: Preview button on share page
- **WHEN** user visits a private file share page
- **THEN** a "预览" button SHALL be displayed alongside the download button

#### Scenario: Preview private file
- **WHEN** user clicks the "预览" button on a share page
- **THEN** the system SHALL open the preview modal with the file content

