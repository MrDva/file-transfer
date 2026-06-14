package com.filetransfer.service;

import com.filetransfer.model.FileMeta;
import org.apache.tika.Tika;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Set;

@Service
public class PreviewService {

    private final FileService fileService;
    private final long previewMaxSize;

    private static final Tika tika = new Tika();

    // MIME type categories
    private static final Set<String> IMAGE_MIME_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/bmp",
            "image/webp", "image/svg+xml"
    );

    private static final Set<String> TEXT_MIME_TYPES = Set.of(
            "text/plain", "text/csv", "text/html", "text/css",
            "text/javascript", "text/x-java", "text/x-python",
            "text/xml", "application/json", "application/xml",
            "text/markdown", "text/x-java-source", "text/x-shellscript",
            "text/x-sql", "text/x-yaml", "text/x-properties"
    );

    private static final Set<String> VIDEO_MIME_TYPES = Set.of(
            "video/mp4", "video/webm", "video/ogg", "video/x-matroska",
            "video/quicktime", "video/x-msvideo", "video/x-flv"
    );

    private static final Set<String> AUDIO_MIME_TYPES = Set.of(
            "audio/mpeg", "audio/wav", "audio/ogg", "audio/flac",
            "audio/aac", "audio/mp4", "audio/webm"
    );

    private static final Set<String> PDF_MIME_TYPES = Set.of(
            "application/pdf"
    );

    public PreviewService(FileService fileService,
                          @Value("${file.preview-max-size:10485760}") long previewMaxSize) {
        this.fileService = fileService;
        this.previewMaxSize = previewMaxSize;
    }

    /**
     * Check if the file type supports preview.
     */
    public boolean isSupportPreview(String mimeType) {
        if (mimeType == null) return false;
        return IMAGE_MIME_TYPES.contains(mimeType)
                || TEXT_MIME_TYPES.contains(mimeType)
                || PDF_MIME_TYPES.contains(mimeType)
                || VIDEO_MIME_TYPES.contains(mimeType)
                || AUDIO_MIME_TYPES.contains(mimeType);
    }

    /**
     * Get a resource for direct inline preview (images, PDF, audio, video).
     */
    public Resource getPreviewResource(FileMeta fileMeta) {
        return new FileSystemResource(fileService.getAbsolutePath(fileMeta));
    }

    /**
     * Get text preview content with encoding detection and size limit.
     */
    public PreviewTextResult getPreviewText(FileMeta fileMeta) throws IOException {
        String filePath = fileService.getAbsolutePath(fileMeta);
        java.io.File file = new java.io.File(filePath);

        if (!file.exists()) {
            throw new FileNotFoundException("File not found: " + filePath);
        }

        // Detect encoding using Tika
        String encoding = "UTF-8"; // default fallback
        try {
            // Tika's detect() on a URL returns MIME type; try to extract charset info
            String detected = tika.detect(file.toURI().toURL());
            if (detected != null && detected.contains("charset=")) {
                String[] parts = detected.split("charset=");
                if (parts.length > 1) {
                    encoding = parts[1].split(";")[0].trim();
                }
            } else {
                // Fallback: BOM-based detection
                encoding = detectEncodingByBom(file);
            }
        } catch (Exception e) {
            encoding = "UTF-8";
        }

        // Validate the encoding is supported
        Charset charset;
        try {
            charset = Charset.forName(encoding);
        } catch (Exception e) {
            charset = StandardCharsets.UTF_8;
        }

        // Read file content with size limit
        long fileSize = file.length();
        boolean truncated = fileSize > previewMaxSize;
        int readSize = (int) Math.min(fileSize, previewMaxSize);

        byte[] bytes;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            bytes = new byte[readSize];
            raf.readFully(bytes);
        }

        String content = new String(bytes, charset);

        if (truncated) {
            content += "\n\n...（文件过大，仅显示前 " + (previewMaxSize / 1024 / 1024) + "MB）";
        }

        return new PreviewTextResult(content, truncated);
    }

    private String detectEncodingByBom(java.io.File file) {
        try (java.io.InputStream is = new java.io.FileInputStream(file)) {
            byte[] bom = new byte[4];
            int bytesRead = is.read(bom);
            if (bytesRead >= 3 && bom[0] == (byte) 0xEF && bom[1] == (byte) 0xBB && bom[2] == (byte) 0xBF) {
                return "UTF-8";
            }
            if (bytesRead >= 2 && bom[0] == (byte) 0xFF && bom[1] == (byte) 0xFE) {
                return "UTF-16LE";
            }
            if (bytesRead >= 2 && bom[0] == (byte) 0xFE && bom[1] == (byte) 0xFF) {
                return "UTF-16BE";
            }
        } catch (IOException ignored) {
        }
        return "UTF-8";
    }

    public boolean isImageType(String mimeType) {
        return IMAGE_MIME_TYPES.contains(mimeType);
    }

    public boolean isTextType(String mimeType) {
        return TEXT_MIME_TYPES.contains(mimeType);
    }

    public boolean isPdfType(String mimeType) {
        return PDF_MIME_TYPES.contains(mimeType);
    }

    public boolean isVideoType(String mimeType) {
        return VIDEO_MIME_TYPES.contains(mimeType);
    }

    public boolean isAudioType(String mimeType) {
        return AUDIO_MIME_TYPES.contains(mimeType);
    }
}
