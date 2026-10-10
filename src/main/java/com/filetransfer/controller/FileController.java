package com.filetransfer.controller;

import com.filetransfer.model.FileMeta;
import com.filetransfer.service.FileService;
import com.filetransfer.service.PreviewService;
import com.filetransfer.service.PreviewTextResult;
import com.filetransfer.service.ZipArchiveService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileService fileService;
    private final PreviewService previewService;
    private final ZipArchiveService zipArchiveService;

    @Value("${file.batch-download.max-files:200}")
    private int batchDownloadMaxFiles;

    public FileController(FileService fileService, PreviewService previewService,
                          ZipArchiveService zipArchiveService) {
        this.fileService = fileService;
        this.previewService = previewService;
        this.zipArchiveService = zipArchiveService;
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

    /**
     * 批量下载：全部校验在构造响应之前完成（失败即抛 {@link BatchDownloadException}），
     * 因此任何失败路径都不会返回部分归档字节。
     *
     * <p>返回类型必须是泛型可解析为 {@link StreamingResponseBody} 的
     * {@code ResponseEntity}：Spring MVC 的 {@code StreamingResponseBodyReturnValueHandler}
     * 只在这种情况下启用异步流式写出，写成 {@code ResponseEntity<?>} 会退化为消息转换器路径。</p>
     */
    @GetMapping("/download-zip")
    public ResponseEntity<StreamingResponseBody> downloadZip(
            @RequestParam(value = "ids", required = false) List<String> ids) {
        List<String> distinctIds = (ids == null ? List.<String>of() : ids).stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()                                   // 重复 id 只归档一次，保持请求顺序
                .toList();

        if (distinctIds.isEmpty()) {
            throw new BatchDownloadException(HttpStatus.BAD_REQUEST, "未选择任何文件", "No file selected");
        }
        if (distinctIds.size() > batchDownloadMaxFiles) {
            throw new BatchDownloadException(HttpStatus.BAD_REQUEST,
                    "一次最多下载 " + batchDownloadMaxFiles + " 个文件", "Too many files");
        }

        List<FileMeta> metas = fileService.resolveDownloadableFiles(distinctIds).orElseThrow(
                () -> new BatchDownloadException(HttpStatus.NOT_FOUND, "所选文件不存在或已被删除", "File not found"));

        String archiveName = zipArchiveService.archiveName(LocalDateTime.now());
        String encodedName = URLEncoder.encode(archiveName, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + archiveName + "\"; filename*=UTF-8''" + encodedName)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(out -> zipArchiveService.writeArchive(metas, out));
    }

    /** 批量下载校验失败（空选择 / 超限 / 文件不可下载），由下方 handler 转成双路径响应。 */
    static class BatchDownloadException extends RuntimeException {

        private final HttpStatus status;
        private final String messageEn;

        BatchDownloadException(HttpStatus status, String messageZh, String messageEn) {
            super(messageZh);
            this.status = status;
            this.messageEn = messageEn;
        }

        HttpStatus getStatus() {
            return status;
        }

        String getMessageEn() {
            return messageEn;
        }
    }

    /**
     * 双路径错误响应。注意：@ExceptionHandler 方法的参数解析器集合不含
     * {@code @RequestHeader}，因此这里通过 HttpServletRequest 读取 Accept。
     */
    @ExceptionHandler(BatchDownloadException.class)
    public ResponseEntity<?> handleBatchDownloadFailure(BatchDownloadException e, HttpServletRequest request) {
        return errorResponse(e.getStatus(), request.getHeader(HttpHeaders.ACCEPT), e.getMessage(), e.getMessageEn());
    }

    /**
     * 错误响应双路径：
     * - 原生表单导航（Chrome 导航请求带 text/html）→ 极小 HTML 页面，用户能看到中文原因并能一键返回；
     * - XHR / 脚本（Accept 含 application/json）→ JSON，保持 API 语义，便于测试与将来的脚本调用。
     * HTML 分支文案全部是服务端常量，不回显 ids / 文件名，因此没有注入面。
     */
    private ResponseEntity<?> errorResponse(HttpStatus status, String accept, String messageZh, String messageEn) {
        if (accept != null && accept.contains(MediaType.TEXT_HTML_VALUE)) {
            String html = "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">"
                    + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">"
                    + "<title>批量下载失败</title></head>"
                    + "<body style=\"font-family:system-ui,sans-serif;max-width:32rem;margin:4rem auto;padding:0 1rem;\">"
                    + "<h1 style=\"font-size:1.25rem;\">⚠️ 批量下载失败</h1>"
                    + "<p>" + messageZh + "</p><p><a href=\"/\">← 返回文件列表</a></p></body></html>";
            // 必须显式声明 charset：text/html 不带 charset 时容器按 ISO-8859-1 写入，中文会乱码
            return ResponseEntity.status(status)
                    .contentType(MediaType.parseMediaType("text/html;charset=UTF-8"))
                    .header(HttpHeaders.CACHE_CONTROL, "no-store").body(html);
        }
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("error", status.getReasonPhrase(), "message", messageEn));
    }

    /**
     * 超限时 Spring 在 multipart 解析阶段即抛出该异常，请求体尚未进入方法体，
     * 只能由 @ExceptionHandler 兜底。上传始终走 XHR，因此固定返回带中文原因的 JSON，
     * 前端把它映射为该项的失败原因（B16）。
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> handleUploadTooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(Map.of(
                "success", false,
                "message", "文件超过服务端允许的最大大小（500MB）"));
    }
}
