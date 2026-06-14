package com.filetransfer.controller;

import com.filetransfer.model.FileMeta;
import com.filetransfer.service.FileService;
import com.filetransfer.service.PreviewService;
import com.filetransfer.service.PreviewTextResult;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileService fileService;
    private final PreviewService previewService;

    public FileController(FileService fileService, PreviewService previewService) {
        this.fileService = fileService;
        this.previewService = previewService;
    }

    @PostMapping("/upload")
    public ResponseEntity<?> uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "private", defaultValue = "false") boolean isPrivate) {
        try {
            FileMeta meta = fileService.uploadFile(file, isPrivate);
            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("id", meta.getId());
            result.put("shareCode", meta.getShareCode());
            result.put("originalName", meta.getOriginalName());
            result.put("fileSize", meta.getFileSize());
            return ResponseEntity.ok(result);
        } catch (IOException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Upload failed: " + e.getMessage()
            ));
        }
    }

    @GetMapping
    public ResponseEntity<List<FileMeta>> getFileList(
            @RequestParam(value = "source", defaultValue = "ALL") String source) {
        List<FileMeta> files;
        if ("ALL".equalsIgnoreCase(source)) {
            files = fileService.getPublicFiles();
        } else {
            files = fileService.getFilesBySource(source);
        }
        return ResponseEntity.ok(files);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Resource> downloadFile(@PathVariable String id) {
        var metaOpt = fileService.getFileById(id);
        if (metaOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        FileMeta meta = metaOpt.get();
        Resource resource = fileService.getFileAsResource(meta);
        if (!resource.exists()) {
            return ResponseEntity.notFound().build();
        }

        String encodedFileName = URLEncoder.encode(meta.getOriginalName(), StandardCharsets.UTF_8)
                .replace("+", "%20");

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + encodedFileName)
                .body(resource);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteFile(@PathVariable String id) {
        boolean deleted = fileService.deleteFile(id);
        if (deleted) {
            return ResponseEntity.ok(Map.of("success", true, "message", "File deleted"));
        }
        return ResponseEntity.notFound().build();
    }

    @GetMapping("/{id}/preview")
    public ResponseEntity<?> previewFile(@PathVariable String id) {
        var metaOpt = fileService.getFileById(id);
        if (metaOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        FileMeta meta = metaOpt.get();
        String contentType = meta.getContentType();

        if (contentType == null || !previewService.isSupportPreview(contentType)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Unsupported file type for preview"
            ));
        }

        // Text files: return JSON with content
        if (previewService.isTextType(contentType)) {
            try {
                PreviewTextResult result = previewService.getPreviewText(meta);
                return ResponseEntity.ok(result);
            } catch (IOException e) {
                return ResponseEntity.internalServerError().body(Map.of(
                        "error", "Failed to read file: " + e.getMessage()
                ));
            }
        }

        // Images, PDF, audio, video: return resource as inline stream
        Resource resource = previewService.getPreviewResource(meta);
        if (!resource.exists()) {
            return ResponseEntity.notFound().build();
        }

        String encodedFileName = URLEncoder.encode(meta.getOriginalName(), StandardCharsets.UTF_8)
                .replace("+", "%20");

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename*=UTF-8''" + encodedFileName)
                .body(resource);
    }
}
