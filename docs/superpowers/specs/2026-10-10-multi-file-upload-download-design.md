---
comet_change: multi-file-upload-download
role: technical-design
canonical_spec: openspec
---

# Design Doc: 多文件上传与批量下载（ZIP）

## 概述

在既有「隐形 file input 覆盖层 + 原生激活」的上传页上开放多选（含移动端相册多选），在首页开放多文件勾选并以**一次原生表单 GET 请求**换取服务端流式打包的单个 ZIP。设计目标是：不改动既有单文件接口契约、不引入前端构建步骤与运行期依赖、在 Windows / Linux / Android / iPhone / iPad 的 Chrome（iOS 为 WebKit 内核）上行为一致。

行为要求以 OpenSpec delta spec 为唯一事实源，本文只描述实现方式、边界条件与验证方法：

- `openspec/changes/multi-file-upload-download/specs/multi-file-upload/spec.md`
- `openspec/changes/multi-file-upload-download/specs/batch-file-download/spec.md`
- `openspec/changes/multi-file-upload-download/specs/file-upload/spec.md`

## 1. 契约与数据流

### 1.1 新增端点

`GET /api/files/download-zip?ids=<id>&ids=<id>...`（重复参数形式，与原生表单复选控件一致）

| 情况 | 状态码 | 响应 |
|---|---|---|
| 成功 | 200 | `Content-Type: application/zip`；`Content-Disposition: attachment; filename="file-transfer-<yyyyMMddHHmmss>.zip"; filename*=UTF-8''<同一 ASCII 名>`；`Cache-Control: no-store`；`X-Content-Type-Options: nosniff`；无 `Content-Length`（容器分块传输） |
| 无有效 `ids`（缺失 / 全空白） | 400 | 双路径错误响应（见 §2.4） |
| 去重后 `ids` 数量 > `file.batch-download.max-files` | 400 | 双路径错误响应，且**不返回任何归档字节** |
| 任一 id 未知 / 属私密文件 / 磁盘文件缺失或非普通文件 | 404 | 双路径错误响应，且**不返回部分归档** |

### 1.2 数据流

```text
index.html: <form id="batchDownloadForm" method="get" action="/api/files/download-zip">
            └─ 行内 <input type="checkbox" name="ids" form="batchDownloadForm"> （无 name 的全选复选框除外）
        │
        ▼  浏览器原生导航（下载触发，非脚本）
FileController#downloadZip
        ① 形状校验：去重、非空、≤ max-files          → 400
        ② 语义校验：FileService#resolveDownloadableFiles（存在 + 公共 + 磁盘可读） → 404
        │  （① ② 全部完成后才构造 ResponseEntity，因此响应头尚未提交，状态码可自由选择）
        ▼
ResponseEntity<StreamingResponseBody>
        │
        ▼  异步写响应体
ZipArchiveService#writeArchive(metas, out)
        └─ ZipOutputStream(DEFLATED, ZIP64 由 JDK 自动按需写入) → 逐条目流式写入 → finish() 写中央目录
```

上传侧数据流保持不变（`POST /api/files/upload` 单文件），仅由前端循环调用 N 次：

```text
upload.html: selectedFiles[] ──for each──▶ XHR POST /api/files/upload (1 文件/请求)
                                          ├─ 200 → 记成功 + shareCode（私密）
                                          └─ 非 200 / onerror → 记失败 + 原因
```

### 1.3 与既有契约的关系

- `POST /api/files/upload`：请求/响应结构、`private` 语义完全不变（多文件只是前端发送多次请求）。
- `GET /api/files/{id}`、`/api/files/{id}/preview`、`DELETE /api/files/{id}`、`GET /api/files`：不变。
- `GET /api/files/{id}` 允许按 id 下载私密文件（现有行为），而 `download-zip` **只接受公共文件**（与 `GET /api/files` 列表语义一致，私密文件 id 视为 404）。

## 2. 后端设计

### 2.1 `ZipArchiveService`（新增，`com.filetransfer.service`）

单一职责：归档名、条目名规则、把已校验的文件流写入 `OutputStream`。不依赖 Spring Web，可纯单元测试。

```java
@Service
public class ZipArchiveService {

    private static final int BUFFER_SIZE = 64 * 1024;
    private static final String FALLBACK_ENTRY_NAME = "file";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final FileService fileService;   // 构造注入，仅用于 resolveStoredPath

    /** 归档下载名：纯 ASCII，避免移动端与旧解析器对 filename* 的差异。 */
    public String archiveName(LocalDateTime now) {
        return "file-transfer-" + now.format(STAMP) + ".zip";
    }

    /**
     * 把文件流式写入 ZIP。约定：<b>不关闭</b> out（由容器/Spring 负责），
     * 结尾用 finish() 写中央目录后 flush；不使用 close()（会关闭容器输出流）。
     */
    public void writeArchive(List<FileMeta> files, OutputStream out) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(out, BUFFER_SIZE), StandardCharsets.UTF_8);
        zip.setLevel(Deflater.DEFAULT_COMPRESSION);   // 全 DEFLATED：流式友好，无需预知 CRC/大小
        // ZIP64 无需显式开关：JDK 的 ZipOutputStream 在条目大小或偏移 ≥ 4GB-1（ZIP64_MAGICVAL）时
        // 自动写入 "version needed 4.5" 与 ZIP64 extra 字段；只有 -Djdk.util.zip.inhibitZip64=true 才会关闭。
        Set<String> usedNames = new HashSet<>();
        for (FileMeta meta : files) {
            String entryName = uniqueEntryName(sanitizeEntryName(meta.getOriginalName()), usedNames);
            zip.putNextEntry(new ZipEntry(entryName));
            try (InputStream in = Files.newInputStream(fileService.resolveStoredPath(meta))) {
                in.transferTo(zip);
            }
            zip.closeEntry();
        }
        zip.finish();
        zip.flush();
    }
}
```

条目内**保留原始文件名**、不保留任何目录结构；条目名以 UTF-8 编码（主流解压工具与 `ZipFile` 均可读中文名）。

#### 2.1.1 `sanitizeEntryName(String)` — zip-slip 防护

```java
static String sanitizeEntryName(String originalName) {
    String n = (originalName == null) ? "" : originalName.replace('\\', '/');
    int slash = n.lastIndexOf('/');
    if (slash >= 0) n = n.substring(slash + 1);                     // 只取 basename
    n = n.replaceAll("\\p{Cntrl}", "").replace(':', '_').trim();    // 控制字符；':' 在 Windows 解压非法
    while (n.startsWith(".")) n = n.substring(1);                   // 去前导点，".." 亦被清空
    return n.isEmpty() ? FALLBACK_ENTRY_NAME : n;
}
```

不变量：返回值不含 `/`、`\`、前导 `.`、`:`、控制字符，因此解压时不可能写到目标目录之外。

#### 2.1.2 `uniqueEntryName(String, Set<String>)` — 重名不覆盖

```java
static String uniqueEntryName(String name, Set<String> usedLowercase) {
    if (usedLowercase.add(name.toLowerCase(Locale.ROOT))) return name;
    int dot = name.lastIndexOf('.');
    String base = (dot > 0) ? name.substring(0, dot) : name;
    String ext  = (dot > 0) ? name.substring(dot) : "";
    for (int i = 1; ; i++) {                                        // i 递增且每次尝试都会写入集合，循环必然终止
        String candidate = base + "(" + i + ")" + ext;
        if (usedLowercase.add(candidate.toLowerCase(Locale.ROOT))) return candidate;
    }
}
```

序号插入在**扩展名之前**（`a.txt` → `a(1).txt`）；去重比较**大小写不敏感**，因为 Windows 解压时 `A.txt` 与 `a.txt` 会互相覆盖。

### 2.2 `FileService` 扩展

```java
/** 新增：存储路径解析（getAbsolutePath 改为委托本方法，行为不变）。 */
public Path resolveStoredPath(FileMeta fileMeta) {
    return uploadPath.resolve(fileMeta.getStoredPath());
}

/**
 * 新增：批量下载的语义校验。全部 id 都满足「存在 + 公共 + 磁盘上是普通文件」时
 * 返回按请求顺序排列的元数据；否则返回 empty（调用方映射为 404）。
 */
public Optional<List<FileMeta>> resolveDownloadableFiles(List<String> ids) {
    Map<String, FileMeta> found = fileMetaRepository.findAllById(ids).stream()
            .collect(Collectors.toMap(FileMeta::getId, m -> m));     // 单次查询，避免 N+1
    List<FileMeta> result = new ArrayList<>(ids.size());
    for (String id : ids) {
        FileMeta meta = found.get(id);
        if (meta == null || Boolean.TRUE.equals(meta.getIsPrivate())
                || !Files.isRegularFile(resolveStoredPath(meta))) {
            return Optional.empty();
        }
        result.add(meta);
    }
    return Optional.of(result);
}
```

用 `Optional.empty()` 表达“未找到”，与既有 `getFileById` 风格一致，不引入新的异常体系。

### 2.3 `FileController#downloadZip`

```java
@Value("${file.batch-download.max-files:200}")
private int batchDownloadMaxFiles;

@GetMapping("/download-zip")
public ResponseEntity<?> downloadZip(@RequestParam(value = "ids", required = false) List<String> ids,
                                     @RequestHeader(value = "Accept", required = false) String accept) {
    List<String> distinctIds = (ids == null ? List.<String>of() : ids).stream()
            .filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty())
            .distinct()                                              // 重复 id 只归档一次，保持请求顺序
            .toList();

    if (distinctIds.isEmpty()) {
        return errorResponse(HttpStatus.BAD_REQUEST, accept, "未选择任何文件", "No file selected");
    }
    if (distinctIds.size() > batchDownloadMaxFiles) {
        return errorResponse(HttpStatus.BAD_REQUEST, accept,
                "一次最多下载 " + batchDownloadMaxFiles + " 个文件", "Too many files");
    }
    Optional<List<FileMeta>> metas = fileService.resolveDownloadableFiles(distinctIds);
    if (metas.isEmpty()) {
        return errorResponse(HttpStatus.NOT_FOUND, accept, "所选文件不存在或已被删除", "File not found");
    }

    String archiveName = zipArchiveService.archiveName(LocalDateTime.now());
    String encodedName = URLEncoder.encode(archiveName, StandardCharsets.UTF_8).replace("+", "%20");

    return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType("application/zip"))
            .header(HttpHeaders.CONTENT_DISPOSITION,
                    "attachment; filename=\"" + archiveName + "\"; filename*=UTF-8''" + encodedName)
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .header("X-Content-Type-Options", "nosniff")
            .body((StreamingResponseBody) out -> zipArchiveService.writeArchive(metas.get(), out));
}
```

要点：

- **校验前置**：`StreamingResponseBody` 一旦开始写就无法再改状态码，因此全部校验在构造 `ResponseEntity` 之前完成（与上游 `design.md` D4 的“先校验后写流”一致）。
- **build 阶段修正（2026-10-10）**：返回类型由上方草图的 `ResponseEntity<?>` 改为 `ResponseEntity<StreamingResponseBody>`，校验失败改为抛 `BatchDownloadException` 并由同控制器的 `@ExceptionHandler` 复用 `errorResponse(...)` 生成双路径响应。原因：Spring MVC 的 `StreamingResponseBodyReturnValueHandler.supportsReturnType` 只在泛型可解析为 `StreamingResponseBody` 时启用异步写流，`ResponseEntity<?>` 会退化为消息转换器路径（`asyncStarted` 恒为 false）。另：`@ExceptionHandler` 方法的参数解析器集合不含 `@RequestHeader`，handler 改从 `HttpServletRequest` 读取 `Accept`；HTML 分支 Content-Type 显式声明 `charset=UTF-8`，否则中文按 ISO-8859-1 写出会乱码。细节见计划「执行偏差记录」。
- `List<String> ids` + `required = false`：原生表单的重复参数天然绑定为列表；缺参时为 `null`。
- 去重属于**请求形状**、在控制器完成；存在性与可见性属于**业务语义**、在服务层完成，职责不混。
- 写流阶段的 `IOException` 由 `StreamingResponseBody` 传播（客户端得到中断的下载），此时响应头已提交、无法回退状态码——列为残余风险（§7）。

### 2.4 错误响应双路径

批量下载由**原生表单 GET 提交**触发，浏览器把响应当作导航处理；若此处返回 JSON，用户会离开首页看到一个生 JSON 页面。因此错误响应按 `Accept` 分流：

```java
private ResponseEntity<?> errorResponse(HttpStatus status, String accept, String messageZh, String messageEn) {
    if (accept != null && accept.contains("text/html")) {
        String html = "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">"
                + "<title>批量下载失败</title></head>"
                + "<body style=\"font-family:system-ui,sans-serif;max-width:32rem;margin:4rem auto;padding:0 1rem;\">"
                + "<h1 style=\"font-size:1.25rem;\">⚠️ 批量下载失败</h1>"
                + "<p>" + messageZh + "</p><p><a href=\"/\">← 返回文件列表</a></p></body></html>";
        return ResponseEntity.status(status).contentType(MediaType.TEXT_HTML)
                .header(HttpHeaders.CACHE_CONTROL, "no-store").body(html);
    }
    return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(Map.of("error", status.getReasonPhrase(), "message", messageEn));
}
```

- HTML 分支的文案全部是**服务端常量**，不回显 `ids` 或文件名，因此没有注入面。
- JSON 分支保持 API 语义，便于控制器测试与将来的脚本调用。
- 主路径不会触发 400：前端按钮在未选中时禁用并有 `submit` 守卫（§4.2）；404 仍可能在“勾选后文件被别人删除”时出现，此时用户看到 HTML 提示页并可一键返回。

### 2.5 上传失败原因可读（413）

现状下超出 `spring.servlet.multipart.max-file-size` 会抛出 `MaxUploadSizeExceededException`，容器返回无消息体的错误响应，前端只能显示“失败”。为满足 spec 中“失败文件单独报告（例如超过配置的最大大小）”的语义，在 `FileController` 内增加局部异常处理：

```java
@ExceptionHandler(MaxUploadSizeExceededException.class)
public ResponseEntity<?> handleUploadTooLarge(MaxUploadSizeExceededException e) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(Map.of(
            "success", false,
            "message", "文件超过服务端允许的最大大小（500MB）"));
}
```

放在控制器内（而非全局 `@RestControllerAdvice`）可把影响面限制在 `/api/files/*`，不影响蓝牙 / USB / 聊天模块。前端把 413 映射为该失败原因（§3.3）。

### 2.6 配置项

`src/main/resources/application.yml`：

```yaml
file:
  upload-dir: ./uploads
  preview-max-size: 10485760
  batch-download:
    max-files: 200        # 一次批量下载允许的最大文件数（同时约束首页勾选数量）

server:
  # 必需：200 个 UUID id 的查询串约 8.2KB（200×40 + 199 + 请求行），
  # 超过 Tomcat 默认 maxHttpRequestHeaderSize=8192B，会被直接判为 400 Bad Request。
  max-http-request-header-size: 64KB
```

`HomeController` 通过构造参数注入该值并放入模型：

```java
public HomeController(FileService fileService,
                      @Value("${file.batch-download.max-files:200}") int batchDownloadMaxFiles) {
    this.fileService = fileService;
    this.batchDownloadMaxFiles = batchDownloadMaxFiles;
}

@GetMapping("/")
public String home(Model model) {
    model.addAttribute("files", fileService.getPublicFiles());
    model.addAttribute("fileSizeFormatter", new FileSizeFormatter());
    model.addAttribute("maxFiles", batchDownloadMaxFiles);      // 模板提示「一次最多 N 个」
    return "index";
}
```

这样**服务端配置成为上限的唯一事实源**：前端只用它做文案提示，真正的拒绝逻辑始终在控制器（`> maxFiles` → 400）。

## 3. 前端设计：`upload.html`

### 3.1 DOM 结构（在既有结构上增量修改）

```html
<div class="upload-area" id="uploadArea">
    <div class="upload-icon">📂</div>
    <h5>拖拽一个或多个文件到此处</h5>
    <p class="text-muted">或点击选择文件（可多选）</p>
    <input type="file" id="fileInput" class="upload-input" multiple>   <!-- 唯一改动：multiple -->
    <button type="button" class="btn btn-primary mt-2 upload-cta">选择文件</button>
</div>

<!-- 已选文件列表：必须放在 .upload-area 之外，否则会被覆盖层 input 遮住，
     点击会变成再一次原生激活（并在 iOS 上丢弃已选文件） -->
<div class="card mt-3" id="selectionCard">
    <div class="card-body p-0">
        <div class="d-flex justify-content-between align-items-center px-3 pt-3">
            <h6 class="mb-0" id="selectionSummary">已选 0 个文件（合计 0 B）</h6>
            <button type="button" class="btn btn-sm btn-outline-secondary" id="clearSelectionBtn">清空</button>
        </div>
        <ul class="list-group list-group-flush" id="selectedFileList"></ul>
    </div>
</div>
```

每个列表项由 JS 用 `createElement` + `textContent` 构造（**不使用 `innerHTML` 拼接文件名**，避免文件名带来的注入）。结构：

```html
<li class="list-group-item d-flex align-items-center" data-index="0">
    <span class="badge text-bg-secondary me-2 status-badge">等待</span>
    <span class="flex-grow-1 text-truncate file-item-name"></span>
    <small class="text-muted ms-2 file-item-size"></small>
    <button type="button" class="btn btn-sm btn-outline-danger ms-2 remove-file-btn" aria-label="移除">✕</button>
</li>
```

状态 → 徽标映射（问答确认的粒度）：

| status | 徽标类 | 文案 |
|---|---|---|
| `pending` | `text-bg-secondary` | 等待 |
| `uploading` | `text-bg-primary` | 上传中 |
| `success` | `text-bg-success` | ✅ 成功 |
| `error` | `text-bg-danger` | ❌ 失败（原因显示在名称下方的小字） |

### 3.2 状态与事件

```js
let selectedFiles = [];   // [{ file, status, reason, shareCode }]
let uploading = false;

fileInput.addEventListener('change', () => {
    // 用户取消选择时 files.length === 0：必须保持原列表不变
    if (fileInput.files.length > 0) {
        selectedFiles = Array.from(fileInput.files).map(f => ({ file: f, status: 'pending' }));
        renderSelection();
    }
});

uploadArea.addEventListener('drop', (e) => {
    e.preventDefault();
    uploadArea.classList.remove('dragover');
    if (e.dataTransfer.files.length > 0) {                    // 多文件：全量
        selectedFiles = Array.from(e.dataTransfer.files).map(f => ({ file: f, status: 'pending' }));
        renderSelection();
    }
});
```

- **新选择替换旧选择**：直接整体替换数组，与原生 `<input type="file">` 每次选择都会重置 `input.files` 的行为一致（不做追加合并，避免同名不同内容的去重歧义）。
- 列表自身的状态是唯一数据源，`input.files` 只在 `change` 时读取一次，因此“移除单项”无需 `DataTransfer` 回写 input。
- 移除 / 清空在 `uploading === true` 时禁用；`renderSelection()` 同时更新 `#selectionSummary`（数量 + 合计大小）与上传按钮可用性（`selectedFiles.length === 0` → 禁用）。

### 3.3 逐文件上传与整体进度

复用既有 `XMLHttpRequest` 方式（需要 `upload.onprogress` 逐文件回调，`fetch` 无法提供上传进度）。

```js
async function uploadAll() {
    if (selectedFiles.length === 0 || uploading) return;

    const isPrivate = document.getElementById('privateSwitch').checked;   // 快照：整批统一
    const totalBytes = selectedFiles.reduce((sum, item) => sum + item.file.size, 0);
    let doneBytes = 0, successCount = 0, failCount = 0;

    uploading = true;
    document.getElementById('privateSwitch').disabled = true;
    fileInput.disabled = true;          // 上传中禁止再次激活（不涉及任何编程式激活）
    document.getElementById('clearSelectionBtn').disabled = true;
    progressBar.style.display = 'block';
    setProgress(0);

    for (let i = 0; i < selectedFiles.length; i++) {
        const item = selectedFiles[i];
        item.status = 'uploading';
        renderItem(item);
        uploadBtn.textContent = `⏳ 上传中 (${i + 1}/${selectedFiles.length})`;
        try {
            const body = await uploadOne(item.file, isPrivate, (loaded) => {
                const percent = totalBytes === 0 ? 100 : Math.round(((doneBytes + loaded) / totalBytes) * 100);
                setProgress(percent);
            });
            doneBytes += item.file.size;
            if (body && body.shareCode) { item.shareCode = body.shareCode; item.shareUrl = window.location.origin + '/share/' + body.shareCode; }
            item.status = 'success'; successCount++;
        } catch (err) {
            doneBytes += item.file.size;       // 失败的文件也计入总量，进度条才能走到 100%
            item.status = 'error'; item.reason = err.message; failCount++;
        }
        renderItem(item);
        setProgress(totalBytes === 0 ? 100 : Math.round((doneBytes / totalBytes) * 100));
    }

    uploading = false;
    fileInput.disabled = false;
    document.getElementById('privateSwitch').disabled = false;
    progressBarInner.classList.remove('progress-bar-animated');
    showBatchResult(successCount, failCount, isPrivate);
}

function uploadOne(file, isPrivate, onProgress) {
    return new Promise((resolve, reject) => {
        const formData = new FormData();
        formData.append('file', file);
        formData.append('private', isPrivate);

        const xhr = new XMLHttpRequest();
        xhr.upload.onprogress = (e) => { if (e.lengthComputable) onProgress(e.loaded); };
        xhr.onload = () => {
            if (xhr.status === 200) {
                try { resolve(JSON.parse(xhr.responseText)); }
                catch (e) { reject(new Error('服务端返回无法解析')); }
            } else {
                let message = xhr.status === 413 ? '文件超过 500MB 上限' : `服务端错误 (${xhr.status})`;
                try {
                    const body = JSON.parse(xhr.responseText);
                    if (body && body.message) message = body.message;      // 见 §2.5
                } catch (e) { /* 非 JSON 错误响应：使用默认文案 */ }
                reject(new Error(message));
            }
        };
        xhr.onerror = () => reject(new Error('连接中断'));
        xhr.onabort = () => reject(new Error('上传已取消'));
        xhr.open('POST', '/api/files/upload', true);
        xhr.send(formData);
    });
}
```

关键点：

- **串行**：一次只有一个进行中的请求，弱网/低端手机上内存与并发压力最小；进度是“已发送字节 / 总字节”的单调量。
- **总字节为 0**（全部为 0 字节文件）时进度直接视为 100%，避免除零。
- **失败隔离**：单个文件失败只标记该项并继续下一个（spec「One file fails while others succeed」）。
- **整批共享 `private` 开关的瞬时快照**，上传过程中开关被禁用（spec「Private option applies to the whole selection」）。
- 上传中 `fileInput.disabled = true` 同时满足「不能改选择」与「不引入编程式激活」两条约束：看不到 picker 就不会有第二次激活。

### 3.4 结果区与重置（既有 id 的迁移）

| 现有元素 | 处理 |
|---|---|
| `#fileInfo` / `#fileName` / `#fileSize` | **替换**为 `#selectionCard` / `#selectionSummary` / `#selectedFileList`（多文件列表；单项名与大小在列表项内） |
| `#uploadBtn` | 保留（文案动态：`📤 开始上传` → `⏳ 上传中 (n/N)`，结束后隐藏） |
| `#progressBar` / `#progressBarInner` | 保留（整批进度） |
| `#resultCard` / `#resultIcon` / `#resultTitle` | 保留；标题按结果分三种：全成功 `✅ N 个文件上传成功` / 部分失败 `⚠️ M 成功，K 失败` / 全失败 `❌ 上传失败` |
| `#shareLinkArea` / `#shareLinkInput` | **替换**为 `#shareLinksArea` + `#shareLinkList` + `#copyAllLinksBtn`（私密时逐条列出） |
| `clearFile()` / `resetUpload()` / `copyShareLink()` | 由 `clearSelection()` / `resetUpload()` / `copyLink(input)` 取代 |

结果区 JS：

```js
function showBatchResult(successCount, failCount, isPrivate) {
    resultCard.style.display = 'block';
    uploadBtn.style.display = 'none';
    const ok = failCount === 0;
    document.getElementById('resultIcon').textContent = ok ? '✅' : (successCount > 0 ? '⚠️' : '❌');
    document.getElementById('resultTitle').textContent =
        ok ? `${successCount} 个文件上传成功`
           : `${successCount} 个成功，${failCount} 个失败`;
    renderFailures();          // 失败项：文件名 + 原因（列表内已有 ❌ 徽标，此处汇总便于阅读）
    renderShareLinks(isPrivate);   // 仅私密：逐条「文件名 + 链接 + 复制」+「复制全部链接」
}

function copyLink(input) {         // 沿用既有复制方式：局域网 HTTP 下 navigator.clipboard 不可用
    input.select();
    document.execCommand('copy');
    alert('链接已复制到剪贴板！');
}

function copyAllLinks() {
    const links = selectedFiles.filter(i => i.shareUrl).map(i => i.shareUrl).join('\n');
    const helper = document.createElement('textarea');      // 隐藏 textarea 只能选一个 input，
    helper.value = links;                                   // 多条链接合并复制
    document.body.appendChild(helper);
    copyLink(helper);
    document.body.removeChild(helper);
}

function resetUpload() {
    selectedFiles = [];
    renderSelection();
    fileInput.value = '';                                   // 允许重新选择同一批文件
    uploadBtn.style.display = 'block';
    uploadBtn.textContent = '📤 开始上传';
    uploadBtn.disabled = true;
    progressBar.style.display = 'none';
    setProgress(0);
    resultCard.style.display = 'none';
    document.getElementById('privateSwitch').checked = false;
}
```

**无重试入口**：失败项不提供“单文件重试”，因为该交互需要按项重新发起请求并维护更复杂的状态；用户路径是「读结果 → 点『继续上传』→ 重新选择」。这与问答确认的失败处理方式一致。

### 3.5 iOS / WebKit 约束的保持（回归红线）

| 约束 | 本设计的处理 |
|---|---|
| 一次用户点击只能产生**一次**文件选择器激活 | 不做任何 `fileInput.click()`；不加 `<label for="fileInput">`；`.upload-input` 仍是唯一激活目标 |
| 覆盖层 `inset: -2px` 与 `.upload-cta { pointer-events: none }` | 完全不变（`UploadPageTemplateTest` 逐条断言） |
| 已选列表结构 | 放在 `.upload-area` **之外**：放在内部会被覆盖层遮挡，点击会变成第二次激活（且 `z-index` 更高的 input 会吃掉列表上「移除」按钮的点击） |
| 上传中不再激活 | `fileInput.disabled = true`（而非脚本拦截 click） |

## 4. 前端设计：`index.html`

### 4.1 表单与 DOM 结构

表单**只包住工具条**，不包住文件列表（见 §4.3）。工具条放在两套列表之上、且仍在 `th:unless="${#lists.isEmpty(files)}"` 块内，因此空列表时不会出现无意义的批量下载按钮：

```html
<div th:unless="${#lists.isEmpty(files)}">
    <!-- 批量下载工具条：唯一表单，只包住控件本身 -->
    <form id="batchDownloadForm" method="get" action="/api/files/download-zip"
          class="d-flex flex-wrap align-items-center gap-2 mb-3">
        <div class="form-check mb-0">
            <input class="form-check-input" type="checkbox" id="selectAllCheckbox">
            <label class="form-check-label" for="selectAllCheckbox">全选</label>
        </div>
        <span class="text-muted small" id="selectionCount">已选 0 个文件</span>
        <button type="submit" class="btn btn-sm btn-primary" id="batchDownloadBtn" disabled>📦 批量下载 ZIP</button>
        <span class="text-muted small" th:text="'（一次最多 ' + ${maxFiles} + ' 个）'">（一次最多 200 个）</span>
    </form>

    <div class="mobile-file-card"> ... 手机端卡片 ... </div>
    <div class="table-responsive desktop-table"> ... 桌面端表格 ... </div>
</div>
```

行内复选框（两套布局各一处，**都通过 `form` 属性关联、都不带 `id`**）：

```html
<!-- 手机端卡片：插在 .file-name 行内 -->
<div class="form-check form-check-inline me-1 mb-0">
    <input class="form-check-input batch-select" type="checkbox" name="ids"
           form="batchDownloadForm" th:value="${file.id}" th:aria-label="'选择 ' + ${file.originalName}">
</div>

<!-- 桌面端表格：插在第一个 <td>（文件名单元格）内的图标之前 -->
<input class="form-check-input batch-select me-2" type="checkbox" name="ids"
       form="batchDownloadForm" th:value="${file.id}" th:aria-label="'选择 ' + ${file.originalName}">
```

- 复选框使用 `form` 属性关联到表单外元素，Chrome（桌面 / Android / iOS）全平台支持，且无需把表单包住整个列表或依赖任何 JS 触发下载。
- `#selectAllCheckbox` **故意不写 `name`**，避免它被当作 `ids` 提交；它只驱动 JS。
- 单文件下载仍是 `<a href="/api/files/{id}">`，不受影响。

### 4.2 全选、计数与提交守卫

```js
const batchForm = document.getElementById('batchDownloadForm');
const selectAll = document.getElementById('selectAllCheckbox');
const downloadBtn = document.getElementById('batchDownloadBtn');
const countLabel = document.getElementById('selectionCount');

const allCheckboxes = () => Array.from(document.querySelectorAll('.batch-select'));

/** 可见布局中的复选框：.mobile-file-card 在 ≥769px 时 display:none，反之 .desktop-table 隐藏。 */
function visibleCheckboxes() {
    const mobileList = document.querySelector('.mobile-file-card');
    const mobileVisible = mobileList ? getComputedStyle(mobileList).display !== 'none' : false;
    return allCheckboxes().filter(cb => cb.closest('.mobile-file-card') ? mobileVisible : !mobileVisible);
}

/** 同名文件的另一套布局复选框保持同步，避免计数与提交集合不一致。 */
function syncCounterpart(cb) {
    allCheckboxes().forEach(other => {
        if (other !== cb && other.value === cb.value) other.checked = cb.checked;
    });
}

function refreshSelection() {
    const checked = allCheckboxes().filter(cb => cb.checked);
    countLabel.textContent = `已选 ${checked.length} 个文件`;
    downloadBtn.disabled = checked.length === 0;
    const visible = visibleCheckboxes();
    const allVisibleChecked = visible.length > 0 && visible.every(cb => cb.checked);
    selectAll.checked = allVisibleChecked;
    selectAll.disabled = visible.length === 0;
}

batchForm.addEventListener('change', (e) => {
    if (!e.target.classList.contains('batch-select')) return;
    syncCounterpart(e.target);
    refreshSelection();
});

selectAll.addEventListener('change', () => {
    visibleCheckboxes().forEach(cb => { cb.checked = selectAll.checked; syncCounterpart(cb); });
    refreshSelection();
});

batchForm.addEventListener('submit', (e) => {
    if (allCheckboxes().filter(cb => cb.checked).length === 0) {
        e.preventDefault();
        return;
    }
    downloadBtn.disabled = true;                                  // 防重复提交
    setTimeout(() => refreshSelection(), 1000);                    // 页面不导航，稍后恢复可用
});

document.addEventListener('DOMContentLoaded', refreshSelection);
```

- **提交后页面不导航**：响应是 `Content-Disposition: attachment`，浏览器只写文件、保留当前页面与勾选状态（spec「Home page stays on the file list after starting a batch download」）。
- 全选只作用于**可见布局**（手机端不会去勾桌面表格里隐藏的输入），并且通过 `syncCounterpart` 让两套布局按文件 id 保持一致，计数与提交集合永远相同。
- 与既有脚本的兼容：删除/预览按钮的 `click` 监听、`location.reload()`、`bootstrap.Modal` 用法都不变。

### 4.3 防回归约束（写入测试）

1. **禁止把 `<form>` 扩展到包住文件列表**：桌面表格与手机卡片里的「预览」「删除」按钮（`.preview-btn` / `.delete-btn`）**没有 `type` 属性**，一旦落入 `<form>` 内，它们默认变成提交按钮，点击预览/删除会顺带提交批量下载查询串并触发下载。`IndexPageTemplateTest` 断言表单起止区间内不含这两个 class。
2. 行内复选框**不得带 `id`**（两套布局各渲染一次，重复 id 会破坏 `label for` 与选择器语义）。
3. 全选复选框**不得带 `name`**（否则会把它的值当作 `ids` 提交）。
4. `#batchDownloadBtn` 必须是 `type="submit"` 且初始 `disabled`（无选择不发起请求）。
5. 单文件 `<a href="/api/files/{id}">` 保持存在，批量下载不取代单文件下载。

## 5. 边界条件清单

| # | 场景 | 期望行为 |
|---|---|---|
| B1 | `ids` 缺失或全为空白串 | 400，无归档字节 |
| B2 | `ids` 重复（同一 id 出现多次） | 去重后只归档一次，条目顺序保持请求顺序 |
| B3 | 去重后超过 `file.batch-download.max-files` | 400，不返回归档 |
| B4 | id 未知 | 404 |
| B5 | id 对应私密文件 | 404（私密文件不在公共列表中） |
| B6 | 数据库有记录但磁盘文件缺失 / 非普通文件（目录、符号链接指向目录） | 404（`Files.isRegularFile` 覆盖） |
| B7 | 多个文件同名 | `a.txt`、`a(1).txt`… 不覆盖 |
| B8 | 大小写不同的同名文件（`A.txt` / `a.txt`） | 视为重名，序号区分（Windows 解压不覆盖） |
| B9 | 条目名含 `../`、`/`、`\`、控制字符、`:`、前导 `.` | 净化为安全 basename；`:` 替换为 `_` |
| B10 | 净化后为空（如原名 `...`、`..\..\`） | 条目名退化为 `file`（重名的再加序号） |
| B11 | 校验通过后、写入前文件被其他设备删除（竞态） | 客户端得到中断的 ZIP；服务端记录异常日志；GET 幂等可重试（残余风险，不额外补偿） |
| B12 | 归档体积超过 4GB | JDK 的 `ZipOutputStream` 在条目大小/偏移 ≥ 4GB-1 时自动写入 ZIP64（`ver 4.5` + ZIP64 extra）；无公开开关，仅 `-Djdk.util.zip.inhibitZip64=true` 可关闭 |
| B13 | 响应无 `Content-Length`（分块传输） | 现代浏览器正确处理 `attachment`；本设计不引入临时文件换取长度 |
| B14 | 手机端选择文件后在系统选择器里按“取消” | `change` 的 `files.length === 0` → 已选列表不变 |
| B15 | 上传进行中再点覆盖层 | `fileInput.disabled` → 不激活选择器，选择不变 |
| B16 | 单个文件超过 500MB（`max-file-size`） | 该请求 413 + JSON 消息 → 该项显示 ❌「文件超过 500MB 上限」，其余继续 |
| B17 | 全部选中文件都是 0 字节 | 总字节 0 → 进度按 100% 处理，不出现 `NaN%` |
| B18 | 上传过程中断网 | 该项 ❌「连接中断」，继续后续文件 |
| B19 | 上传过程中切换 `private` 开关 | 开关已禁用；实际取值是开始上传时的快照，整批一致 |
| B20 | 桌面/手机布局切换后已勾选的项 | 两套布局按文件 id 同步勾选，计数与提交集合一致 |
| B21 | 勾选后文件被他人删除再点批量下载 | 404 → HTML 提示页 + 「返回文件列表」链接 |
| B22 | 一次性勾选满额 200 个文件（查询串约 8.2KB） | 需要 §2.6 的 `server.max-http-request-header-size: 64KB`；否则 Tomcat 直接返回 400，且该 400 来自容器、不带本设计的错误页 |

## 6. 测试策略

沿用既有约定：JUnit 5 + `spring-boot-starter-test`（含 Mockito、AssertJ）、控制器切片测试用 `@WebMvcTest` + `@MockBean`（见 `ChatControllerTest`）、服务测试用 `ReflectionTestUtils` 注入 `uploadDir` 后调用 `init()`（见 `ChatServiceTest`）、模板结构测试用 `ClassPathResource` + 正则（见 `UploadPageTemplateTest`）。

### 6.1 `ZipArchiveServiceTest`（新增，纯单元测试）

`@TempDir Path tempDir` + `@Mock FileService`（`when(fileService.resolveStoredPath(meta)).thenReturn(realPath)`）。

| 用例 | 断言 |
|---|---|
| `archiveName` 格式 | `file-transfer-20261010-153000.zip`（给定 `LocalDateTime`），且只含 ASCII |
| `sanitizeEntryName` 常规 | `报告.txt` 原样保留 |
| `sanitizeEntryName` zip-slip | `../../etc/passwd` → `passwd`；`C:\x\y.txt` → `y.txt`；`a/b/c.txt` → `c.txt` |
| `sanitizeEntryName` 非法字符 | 控制字符被移除、`:` → `_`；前导点被剥离（`.hidden` → `hidden`）；`...` → `file` |
| `uniqueEntryName` | 同集合内 `a.txt` + `a.txt` → `a.txt` + `a(1).txt`；`A.txt` 与 `a.txt` 互不覆盖；无扩展名 `README` → `README(1)` |
| `writeArchive` 内容 | 写两个文件后用 `ZipInputStream` 读回：条目名集合正确、每个条目字节与源文件一致 |
| `writeArchive` 中文条目名 | 条目名以 UTF-8 正确读回（乱码即失败） |
| `writeArchive` 空列表 | 产出长度为 22 字节的合法空 ZIP（`ZipFile`/`ZipInputStream` 可正常打开） |
| `writeArchive` 不关闭传入流 | 传入 `CloseTrackingOutputStream`（close 后置标志）包装 `ByteArrayOutputStream`，断言标志仍为 `false`，且归档可解析（`finish()` 已写中央目录） |
| `writeArchive` 条目顺序 | 条目出现顺序与传入 `List` 顺序一致 |

### 6.2 `FileServiceTest`（新增）

`@ExtendWith(MockitoExtension.class)` + `@Mock FileMetaRepository` + `@TempDir` + `ReflectionTestUtils.setField(service, "uploadDir", tempDir.toString())` + `service.init()`。

| 用例 | 期望 |
|---|---|
| 全部存在且公共 | 返回 `Optional` 有值，顺序与入参一致 |
| 含未知 id | `Optional.empty()` |
| 含私密文件 | `Optional.empty()` |
| 含磁盘缺失文件 | `Optional.empty()` |
| 磁盘上是目录 | `Optional.empty()`（`isRegularFile` 为 false） |
| 查询次数 | 只调用一次 `findAllById`（`verify(repository, times(1)).findAllById(...)`，防 N+1 回归） |

### 6.3 `FileControllerTest`（新增）

`@WebMvcTest(FileController.class)` + `@MockBean`（`FileService`、`ZipArchiveService`、预览相关服务），风格同 `ChatControllerTest`。

| 用例 | 断言 |
|---|---|
| 无 `ids` | 400 + JSON（`Accept: application/json`） |
| `ids` 全为空白 | 400 |
| 201 个 id（上限 200） | 400，且 `verify(zipArchiveService, never()).writeArchive(any(), any())` |
| 未知 id（服务返回 `empty`） | 404 |
| 成功路径 | `andExpect(request().asyncStarted())`；`mockMvc.perform(asyncDispatch(result))` → 200、`Content-Type: application/zip`、`Content-Disposition` 同时含 `filename="file-transfer-` 与 `filename*=UTF-8''`、`Cache-Control: no-store`、响应体以 `PK\u0003\u0004` 开头且可被 `ZipInputStream` 打开 |
| `Accept: text/html` 的 400/404 | `Content-Type: text/html`，响应体含「返回文件列表」链接与 `返回文件列表` → 断言含 `href="/"` |
| `ids` 重复 | `ArgumentCaptor<List<FileMeta>>` 断言传给 `writeArchive` 的列表已去重且保序 |
| `POST /upload` 抛 `MaxUploadSizeExceededException` | `when(fileService.uploadFile(any(), anyBoolean())).thenThrow(...)` → 413 + JSON `message` 含「500MB」 |
| 既有接口回归 | `POST /api/files/upload` 成功仍返回 200 + `success=true`（防止异常处理器/新依赖影响原路径） |

### 6.4 `UploadPageTemplateTest`（扩展现有类）

保留全部既有断言（禁止 `fileInput.click()`、禁止 `uploadArea` click 监听、覆盖层样式、`inset: -2px`、`.upload-cta` 穿透），新增：

- `<input id="fileInput" ...>` 标签含 `multiple`；
- 存在 `#selectedFileList`、`.remove-file-btn`、`#clearSelectionBtn`、`#selectionSummary`；
- `#selectedFileList` 的声明位置在 `.upload-area` 的**闭合标签之后**（用区间断言防止回归到覆盖层内部）；
- 存在 `#shareLinksArea` 与「复制全部」按钮，且复制实现仍为 `select()` + `execCommand('copy')`（不含 `navigator.clipboard`，保证局域网 HTTP 可用）；
- 上传中禁用选择的实现为 `fileInput.disabled`，且全文仍无任何 `fileInput.click`。

### 6.5 `IndexPageTemplateTest`（新增）

- `#batchDownloadForm` 的 `method="get"` 与 `action="/api/files/download-zip"`；
- `.batch-select` 复选框带 `name="ids"`、`form="batchDownloadForm"`、`th:value="${file.id}"`，且**不带 `id`**；
- 两套布局（`.mobile-file-card` 与 `.desktop-table`）各出现一次 `batch-select`；
- `#selectAllCheckbox` 不带 `name`；`#batchDownloadBtn` 为 `type="submit"` 且带 `disabled`；
- 表单起止区间内不含 `preview-btn` 与 `delete-btn`（§4.3 核心防回归）；
- 单文件下载 `<a href="/api/files/{id}">` 仍存在；
- `th:text` 中出现 `${maxFiles}`（提示上限来自服务端）。

### 6.6 全量回归

```bash
mvn test                 # 全部测试（含既有 Bluetooth/USB/Chat 测试）
mvn -Dtest=ZipArchiveServiceTest,FileServiceTest,FileControllerTest,UploadPageTemplateTest,IndexPageTemplateTest test
```

## 7. 风险与残余风险

| 风险 | 影响 | 缓解 / 决策 |
|---|---|---|
| 校验通过后文件被删除（竞态） | 客户端得到不完整 ZIP | 无法在流式响应中回退状态码；由容器记录异常，GET 幂等可重试。**残余风险，已接受** |
| 无 `Content-Length`（分块传输） | 部分客户端不显示总大小/进度 | 规范允许，现代浏览器正常接收 `attachment`；不引入临时文件（会带来磁盘与清理成本） |
| ZIP64 | 极老解压工具可能不支持 | 仅当 >4GB 时才写 ZIP64 字段；目标平台自带解压器均支持 |
| 依赖 HTML `form` 属性关联 | 若换用极旧内核浏览器会失效 | 目标平台全为 Chromium/WebKit（iOS 15+）均已支持，并由 `IndexPageTemplateTest` 锁定结构；回退方案（把 form 包住列表 + 给按钮补 `type`）已记录 |
| 局域网 HTTP 下 `navigator.clipboard` 不可用 | 复制按钮失效 | 沿用 `select()` + `execCommand('copy')`；测试断言不出现 `navigator.clipboard` |
| 上传中覆盖层被再次激活 | iOS 丢弃已选文件 | `fileInput.disabled = true`，且仍无任何编程式激活路径 |
| 逐文件串行上传耗时随文件数线性增长 | 大批量上传等待久 | 「上传中 (n/N)」+ 整体进度 + 逐项徽标提供确定性反馈；不做并发上传（弱网/低端机收益为负） |
| 上传失败原因可能是无消息体的容器错误 | 用户看到笼统「服务端错误 (500)」 | 对最常见的大小超限添加 413 + 明确文案（§2.5）；其余仍可用「继续上传」重试 |
| 批量下载上限的展示与实际不一致 | 用户困惑 | 上限来自服务端配置并通过 `${maxFiles}` 渲染（§2.6） |
| 200 个 id 的查询串约 8.2KB，超过 Tomcat 默认 `maxHttpRequestHeaderSize=8192B` | 满额批量下载被容器直接判为 400，前端只看到「服务端错误 (400)」 | `application.yml` 设置 `server.max-http-request-header-size: 64KB`（§2.6）；端到端验证 5.1 必须用满额（200 个）文件实测一次 |

## 8. 需求覆盖矩阵

| spec 场景 | 设计 | 任务 | 测试 |
|---|---|---|---|
| multi-file-upload: Select multiple files from the file dialog | §3.1、§3.2 | 2.1、2.2 | UploadPageTemplateTest（`multiple`、列表容器） |
| multi-file-upload: Select multiple photos on a mobile device | §3.1（`multiple` + 系统选择器原生多选） | 2.1 | 实机验证 5.3 |
| multi-file-upload: New selection replaces the previous selection | §3.2（整体替换） | 2.2 | 端到端 5.1 |
| multi-file-upload: Remove a file before uploading | §3.1、§3.2（`.remove-file-btn`） | 2.2 | UploadPageTemplateTest（控件存在）+ 端到端 5.1 |
| multi-file-upload: Upload multiple files successfully | §3.3（串行逐文件） | 2.3、2.4 | FileControllerTest（200 路径）+ 端到端 5.1 |
| multi-file-upload: One file fails while others succeed | §3.3（失败隔离）+ §2.5（413 文案） | 2.3、1.6 | FileControllerTest（413）+ 端到端 5.1 |
| multi-file-upload: Overall progress during a multi-file upload | §3.3（Σsent/Σtotal，0 字节兜底） | 2.3 | 端到端 5.1（B17） |
| multi-file-upload: Private option applies to the whole selection | §3.3（快照 + 禁用开关）+ §3.4（逐条分享链接） | 2.4 | 端到端 5.1 |
| multi-file-upload: A single user gesture opens the picker once | §3.5 | 2.1 | UploadPageTemplateTest（既有断言全保留） |
| multi-file-upload: Per-file status while uploading（新增） | §3.1 状态徽标 + §3.2 `renderItem` | 2.2、2.3 | UploadPageTemplateTest（`status-badge`）+ 端到端 5.1 |
| multi-file-upload: Result summary after a partially failed upload（新增） | §3.4 | 2.3、2.5 | 端到端 5.1 |
| file-upload: Upload file via file selector | 不变（既有单文件路径） | — | 既有测试回归（6.6） |
| file-upload: Upload several files via one file selection | §3.1、§3.3 | 2.1–2.4 | FileControllerTest 回归 + 端到端 5.1 |
| file-upload: Upload file via drag-and-drop | §3.2（`drop` 分支） | 2.4 | 端到端 5.1 |
| file-upload: Upload several files via drag-and-drop | §3.2（`dataTransfer.files` 全量） | 2.4 | 端到端 5.1 |
| batch-file-download: Select individual files | §4.1 | 3.1 | IndexPageTemplateTest |
| batch-file-download: Select all files | §4.2（仅可见布局 + 同步） | 3.2 | IndexPageTemplateTest（无 `name`）+ B20 |
| batch-file-download: No file selected | §4.2（`disabled` + `submit` 守卫） | 3.2 | IndexPageTemplateTest（`disabled`） |
| batch-file-download: Selection available on mobile layout | §4.1（两套布局各一个复选框） | 3.1 | IndexPageTemplateTest + 5.2 |
| batch-file-download: Batch download multiple files | §1.1、§2.3、§2.1 | 1.1、1.3 | FileControllerTest（成功路径解包） |
| batch-file-download: Archive file name | §2.1 `archiveName` + §2.3 响应头 | 1.3 | ZipArchiveServiceTest + FileControllerTest |
| batch-file-download: Duplicate file names inside the archive | §2.1.2 | 1.2 | ZipArchiveServiceTest |
| batch-file-download: Unsafe entry names | §2.1.1 | 1.2 | ZipArchiveServiceTest |
| batch-file-download: Unknown or missing file | §2.2、§2.3（404） | 1.1、1.3 | FileServiceTest + FileControllerTest |
| batch-file-download: Empty selection received by the server | §2.3（400） | 1.3 | FileControllerTest |
| batch-file-download: Selection larger than the allowed maximum | §2.6 配置 + §2.3（400） | 1.5、3.4 | FileControllerTest + IndexPageTemplateTest |
| batch-file-download: Download a single file after selecting others | §1.3、§4.3 | 3.3 | IndexPageTemplateTest（`<a href>` 仍存在） |
| batch-file-download: Home page stays on the file list after starting a batch download（新增） | §4.2（attachment 不导航） | 3.2 | 端到端 5.1 + 5.2 |

## 9. 实施顺序与任务映射

后端先行（可独立测试），再做前端，最后端到端与实机（与 `tasks.md` 的 `1.x → 2.x → 3.x → 4.x → 5.x` 一一对应）：

1. `ZipArchiveService` + `FileService` 扩展（1.1、1.2、1.4）→ `ZipArchiveServiceTest`、`FileServiceTest`（4.5）
2. `FileController#downloadZip` + 错误双路径 + 413（1.3、1.6）、配置与 `HomeController`（1.5）→ `FileControllerTest`（4.5）
3. `upload.html` 多选（2.1–2.6）→ `UploadPageTemplateTest` 扩展（4.1）
4. `index.html` 批量下载（3.1–3.4）→ `IndexPageTemplateTest`（4.2）
5. `mvn test` 全量回归（4.4）→ 本地端到端（5.1）→ 移动视口仿真（5.2）→ 用户实机确认（5.3）

依赖关系：步骤 1 与 2 之间为“先有归档能力再有端点”；步骤 3 依赖步骤 2 只体现在同一页面已能拿到 413 文案；步骤 4 依赖步骤 2 的端点存在才能端到端验证。










