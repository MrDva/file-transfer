---
archived-with: 2026-07-04-add-file-preview
status: final
---
# File Preview Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add file preview functionality for images, text, PDF, and audio/video files in the LAN file transfer app.

**Architecture:** New `PreviewService` handles preview logic (detecting file types, encoding detection via Apache Tika, size-limited text reading). `FileController` gets a new endpoint `GET /api/files/{id}/preview`. Frontend adds a Bootstrap 5 modal that dynamically renders preview content based on MIME type.

**Tech Stack:** Spring Boot 3.2, Java 21, Apache Tika Core, Thymeleaf, Bootstrap 5

---
## 文件映射

| 文件 | 操作 | 职责 |
|------|------|------|
| `pom.xml` | 修改 | 添加 Apache Tika Core 依赖 |
| `application.yml` | 修改 | 添加 `file.preview-max-size` 配置 |
| `PreviewService.java`（新建） | 创建 | 预览逻辑：类型判断、编码检测、文本读取、大小限制 |
| `PreviewTextResult.java`（新建） | 创建 | 文本预览返回值 DTO |
| `FileController.java` | 修改 | 新增 `GET /api/files/{id}/preview` 端点 |
| `index.html` | 修改 | 文件列表操作列新增"预览"按钮 + 添加预览模态框 |
| `share.html` | 修改 | 文件卡片新增"预览"按钮 + 添加预览模态框 |

---

### Task 1: 添加 Tika 依赖和配置

**Files:**
- Modify: `pom.xml:59`
- Modify: `application.yml:49`

- [x] **Step 1: 在 pom.xml 添加 Tika Core 依赖**

在 `<dependencies>` 中添加：

```xml
        <!-- Apache Tika Core for text encoding detection -->
        <dependency>
            <groupId>org.apache.tika</groupId>
            <artifactId>tika-core</artifactId>
            <version>2.9.2</version>
        </dependency>
```

位置：放在 `spring-boot-starter-test` 依赖前面即可。

- [x] **Step 2: 在 application.yml 添加预览大小配置**

在 `application.yml` 末尾、`file:` 配置块中添加：

```yaml
  preview-max-size: 10485760
```

最终 `file:` 块变为：

```yaml
file:
  upload-dir: ./uploads
  preview-max-size: 10485760
```

- [x] **Step 3: 提交**

```bash
git add pom.xml src/main/resources/application.yml
git commit -m "chore: add Tika dependency and preview config"
```

---

### Task 2: 创建 PreviewTextResult DTO

**Files:**
- Create: `src/main/java/com/filetransfer/service/PreviewTextResult.java`

- [x] **Step 1: 创建 PreviewTextResult 类**

```java
package com.filetransfer.service;

/**
 * Result object for text file preview.
 */
public class PreviewTextResult {

    private final String type = "text";
    private final String content;
    private final boolean truncated;

    public PreviewTextResult(String content, boolean truncated) {
        this.content = content;
        this.truncated = truncated;
    }

    public String getType() {
        return type;
    }

    public String getContent() {
        return content;
    }

    public boolean isTruncated() {
        return truncated;
    }
}
```

- [x] **Step 2: 提交**

```bash
git add src/main/java/com/filetransfer/service/PreviewTextResult.java
git commit -m "feat: add PreviewTextResult DTO"
```

---

### Task 3: 创建 PreviewService

**Files:**
- Create: `src/main/java/com/filetransfer/service/PreviewService.java`

- [x] **Step 1: 创建 PreviewService 类**

```java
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
import java.util.List;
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
        String detectedEncoding;
        try {
            detectedEncoding = tika.detect(file.toURI().toURL());
            // If Tika returns a MIME type instead of encoding (e.g., "text/plain; charset=UTF-8"),
            // extract the charset part
            if (detectedEncoding != null && detectedEncoding.contains("charset=")) {
                String[] parts = detectedEncoding.split("charset=");
                if (parts.length > 1) {
                    detectedEncoding = parts[1].trim();
                }
            }
        } catch (Exception e) {
            detectedEncoding = null;
        }

        // For text detection, try to detect the encoding specifically
        String encoding = "UTF-8"; // default fallback
        try {
            // Tika's detect() on a URL returns MIME type; use the file input stream for encoding
            encoding = tika.detect(file.toURI().toURL().toString());
            // If it has charset info
            if (encoding != null && encoding.contains("charset=")) {
                String[] parts = encoding.split("charset=")[1].split(";");
                encoding = parts[0].trim();
            } else {
                // Fallback: try reading the file with Tika's encoding detector
                encoding = detectEncoding(file);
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

    private String detectEncoding(java.io.File file) {
        // Simple BOM-based detection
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
```

- [x] **Step 2: 提交**

```bash
git add src/main/java/com/filetransfer/service/PreviewService.java src/main/java/com/filetransfer/service/PreviewTextResult.java
git commit -m "feat: add PreviewService with encoding detection and size limit"
```

---

### Task 4: 在 FileController 新增预览端点

**Files:**
- Modify: `src/main/java/com/filetransfer/controller/FileController.java:24-25`

- [x] **Step 1: 在 FileController 注入 PreviewService**

修改构造函数，注入 `PreviewService`：

```java
    private final FileService fileService;
    private final PreviewService previewService;

    public FileController(FileService fileService, PreviewService previewService) {
        this.fileService = fileService;
        this.previewService = previewService;
    }
```

- [x] **Step 2: 添加 PreviewController 预览 API 端点**

在 `deleteFile` 方法之后添加：

```java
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
```

需要添加的 import（FileController 顶部追加）：

```java
import com.filetransfer.service.PreviewService;
import com.filetransfer.service.PreviewTextResult;
```

- [x] **Step 3: 编译验证**

Run: `mvn compile -q`
Expected: BUILD SUCCESS

- [x] **Step 4: 提交**

```bash
git add src/main/java/com/filetransfer/controller/FileController.java
git commit -m "feat: add GET /api/files/{id}/preview endpoint"
```

---

### Task 5: 首页（index.html）预览按钮 + 模态框

**Files:**
- Modify: `src/main/resources/templates/index.html`

- [x] **Step 1: 在操作列添加"预览"按钮**

将第 81 行（操作列）修改为：

```html
                                    <td>
                                        <button class="btn btn-sm btn-info me-1 preview-btn"
                                                th:data-id="${file.id}"
                                                th:data-name="${file.originalName}"
                                                th:data-type="${file.contentType}">👁️ 预览</button>
                                        <a th:href="@{'/api/files/' + ${file.id}}" class="btn btn-sm btn-success me-1">📥 下载</a>
                                        <button class="btn btn-sm btn-outline-danger delete-btn"
                                                th:data-id="${file.id}"
                                                th:data-name="${file.originalName}">🗑️ 删除</button>
                                    </td>
```

- [x] **Step 2: 在删除确认弹窗后面添加"预览模态框"模板**

在 `</div> <!-- deleteModal -->` 后面、`<script>` 标签前添加：

```html
    <!-- 文件预览模态框 -->
    <div class="modal fade" id="previewModal" tabindex="-1" aria-labelledby="previewTitle" aria-hidden="true">
        <div class="modal-dialog modal-xl">
            <div class="modal-content">
                <div class="modal-header">
                    <h5 class="modal-title" id="previewTitle">文件预览</h5>
                    <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Close"></button>
                </div>
                <div class="modal-body text-center" id="previewBody">
                    <div class="d-flex justify-content-center align-items-center" style="min-height: 200px;">
                        <div class="spinner-border text-primary" role="status">
                            <span class="visually-hidden">加载中...</span>
                        </div>
                    </div>
                </div>
                <div class="modal-footer">
                    <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">关闭</button>
                </div>
            </div>
        </div>
    </div>
```

- [x] **Step 3: 在 JavaScript 部分添加预览逻辑**

在现有 `<script>` 中，删除逻辑后面追加：

```javascript
        // Preview functionality
        let previewModal = null;
        document.addEventListener('DOMContentLoaded', function() {
            previewModal = new bootstrap.Modal(document.getElementById('previewModal'));
        });

        document.querySelectorAll('.preview-btn').forEach(btn => {
            btn.addEventListener('click', function() {
                const fileId = this.dataset.id;
                const fileName = this.dataset.name;
                const fileType = this.dataset.type;

                document.getElementById('previewTitle').textContent = '预览: ' + fileName;

                const body = document.getElementById('previewBody');
                body.innerHTML = '<div class="d-flex justify-content-center align-items-center" style="min-height: 200px;">'
                    + '<div class="spinner-border text-primary" role="status">'
                    + '<span class="visually-hidden">加载中...</span></div></div>';
                previewModal.show();

                // Check if text type by MIME
                const isTextType = fileType && (
                    fileType.startsWith('text/')
                    || fileType === 'application/json'
                    || fileType === 'application/xml'
                );

                if (isTextType) {
                    // Text: fetch JSON content
                    fetch('/api/files/' + fileId + '/preview')
                        .then(response => {
                            if (!response.ok) throw new Error('预览失败');
                            return response.json();
                        })
                        .then(data => {
                            body.innerHTML = '<pre style="max-height: 70vh; overflow-y: auto; text-align: left; '
                                + 'background: #f8f9fa; padding: 15px; border-radius: 4px; '
                                + 'font-size: 14px; line-height: 1.5;">'
                                + escapeHtml(data.content)
                                + '</pre>';
                        })
                        .catch(err => {
                            body.innerHTML = '<div class="alert alert-danger">' + err.message + '</div>';
                        });
                } else {
                    // Non-text (image, PDF, audio, video): use the preview URL directly
                    const previewUrl = '/api/files/' + fileId + '/preview';

                    if (fileType && fileType.startsWith('image/')) {
                        body.innerHTML = '<img src="' + previewUrl + '" alt="' + fileName
                            + '" class="img-fluid" style="max-height: 70vh; object-fit: contain;">';
                    } else if (fileType === 'application/pdf') {
                        body.innerHTML = '<iframe src="' + previewUrl + '" style="width: 100%; height: 70vh;" frameborder="0"></iframe>';
                    } else if (fileType && fileType.startsWith('video/')) {
                        body.innerHTML = '<video controls style="max-width: 100%; max-height: 70vh;">'
                            + '<source src="' + previewUrl + '" type="' + fileType + '">您的浏览器不支持视频播放</video>';
                    } else if (fileType && fileType.startsWith('audio/')) {
                        body.innerHTML = '<audio controls style="width: 100%;">'
                            + '<source src="' + previewUrl + '" type="' + fileType + '">您的浏览器不支持音频播放</audio>';
                    } else {
                        body.innerHTML = '<div class="alert alert-warning">暂不支持预览此文件类型</div>';
                    }
                }
            });
        });

        // Stop media playback when modal is closed
        document.getElementById('previewModal').addEventListener('hidden.bs.modal', function () {
            const body = document.getElementById('previewBody');
            const mediaElements = body.querySelectorAll('video, audio');
            mediaElements.forEach(el => {
                el.pause();
                el.src = '';
            });
        });

        function escapeHtml(unsafe) {
            return unsafe
                .replace(/&/g, "&")
                .replace(/</g, "<")
                .replace(/>/g, ">")
                .replace(/"/g, """)
                .replace(/'/g, "&#039;");
        }
```

- [x] **Step 4: 构建验证**

Run: `mvn compile -q`
Expected: BUILD SUCCESS

- [x] **Step 5: 提交**

```bash
git add src/main/resources/templates/index.html
git commit -m "feat: add preview button and modal to home page"
```

---

### Task 6: 私密分享页（share.html）预览按钮 + 模态框

**Files:**
- Modify: `src/main/resources/templates/share.html`

- [x] **Step 1: 在分享页添加"预览"按钮**

将下载按钮行（第 32-35 行）修改为增加预览按钮：

```html
                        <div class="d-grid gap-2">
                            <button class="btn btn-info btn-lg preview-btn"
                                    th:data-id="${file.id}"
                                    th:data-name="${file.originalName}"
                                    th:data-type="${file.contentType}">
                                👁️ 预览文件
                            </button>
                            <a th:href="@{'/api/files/' + ${file.id}}" class="btn btn-success btn-lg">
                                📥 下载文件
                            </a>
                            <button class="btn btn-outline-danger" 
                                    onclick="deleteFile('${file.id}')">
                                🗑️ 删除文件
                            </button>
                        </div>
```

- [x] **Step 2: 在分享页添加预览模态框**

在 `<script>` 标签前添加：

```html
    <!-- 文件预览模态框 -->
    <div class="modal fade" id="previewModal" tabindex="-1" aria-labelledby="previewTitle" aria-hidden="true">
        <div class="modal-dialog modal-xl">
            <div class="modal-content">
                <div class="modal-header">
                    <h5 class="modal-title" id="previewTitle">文件预览</h5>
                    <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Close"></button>
                </div>
                <div class="modal-body text-center" id="previewBody">
                    <div class="d-flex justify-content-center align-items-center" style="min-height: 200px;">
                        <div class="spinner-border text-primary" role="status">
                            <span class="visually-hidden">加载中...</span>
                        </div>
                    </div>
                </div>
                <div class="modal-footer">
                    <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">关闭</button>
                </div>
            </div>
        </div>
    </div>
```

- [x] **Step 3: 在 JavaScript 部分添加预览逻辑**

在现有 `<script>` 中追加：

```javascript
        // Preview functionality
        let previewModal = null;
        document.addEventListener('DOMContentLoaded', function() {
            previewModal = new bootstrap.Modal(document.getElementById('previewModal'));
        });

        document.querySelectorAll('.preview-btn').forEach(btn => {
            btn.addEventListener('click', function() {
                const fileId = this.dataset.id;
                const fileName = this.dataset.name;
                const fileType = this.dataset.type;

                document.getElementById('previewTitle').textContent = '预览: ' + fileName;

                const body = document.getElementById('previewBody');
                body.innerHTML = '<div class="d-flex justify-content-center align-items-center" style="min-height: 200px;">'
                    + '<div class="spinner-border text-primary" role="status">'
                    + '<span class="visually-hidden">加载中...</span></div></div>';
                previewModal.show();

                const isTextType = fileType && (
                    fileType.startsWith('text/')
                    || fileType === 'application/json'
                    || fileType === 'application/xml'
                );

                if (isTextType) {
                    fetch('/api/files/' + fileId + '/preview')
                        .then(response => {
                            if (!response.ok) throw new Error('预览失败');
                            return response.json();
                        })
                        .then(data => {
                            body.innerHTML = '<pre style="max-height: 70vh; overflow-y: auto; text-align: left; '
                                + 'background: #f8f9fa; padding: 15px; border-radius: 4px; '
                                + 'font-size: 14px; line-height: 1.5;">'
                                + escapeHtml(data.content)
                                + '</pre>';
                        })
                        .catch(err => {
                            body.innerHTML = '<div class="alert alert-danger">' + err.message + '</div>';
                        });
                } else {
                    const previewUrl = '/api/files/' + fileId + '/preview';

                    if (fileType && fileType.startsWith('image/')) {
                        body.innerHTML = '<img src="' + previewUrl + '" alt="' + fileName
                            + '" class="img-fluid" style="max-height: 70vh; object-fit: contain;">';
                    } else if (fileType === 'application/pdf') {
                        body.innerHTML = '<iframe src="' + previewUrl + '" style="width: 100%; height: 70vh;" frameborder="0"></iframe>';
                    } else if (fileType && fileType.startsWith('video/')) {
                        body.innerHTML = '<video controls style="max-width: 100%; max-height: 70vh;">'
                            + '<source src="' + previewUrl + '" type="' + fileType + '">您的浏览器不支持视频播放</video>';
                    } else if (fileType && fileType.startsWith('audio/')) {
                        body.innerHTML = '<audio controls style="width: 100%;">'
                            + '<source src="' + previewUrl + '" type="' + fileType + '">您的浏览器不支持音频播放</audio>';
                    } else {
                        body.innerHTML = '<div class="alert alert-warning">暂不支持预览此文件类型</div>';
                    }
                }
            });
        });

        document.getElementById('previewModal').addEventListener('hidden.bs.modal', function () {
            const body = document.getElementById('previewBody');
            const mediaElements = body.querySelectorAll('video, audio');
            mediaElements.forEach(el => {
                el.pause();
                el.src = '';
            });
        });

        function escapeHtml(unsafe) {
            return unsafe
                .replace(/&/g, "&")
                .replace(/</g, "<")
                .replace(/>/g, ">")
                .replace(/"/g, """)
                .replace(/'/g, "&#039;");
        }
```

- [x] **Step 4: 构建验证**

Run: `mvn compile -q`
Expected: BUILD SUCCESS

- [x] **Step 5: 提交**

```bash
git add src/main/resources/templates/share.html
git commit -m "feat: add preview button and modal to share page"
```

---

### Task 7: 最终编译验证

**Files:**
- 无文件修改，仅验证

- [x] **Step 1: 编译**

Run: `mvn compile`
Expected: BUILD SUCCESS

- [x] **Step 2: 运行测试**

Run: `mvn test`
Expected: Tests passing (BUILD SUCCESS)

---
