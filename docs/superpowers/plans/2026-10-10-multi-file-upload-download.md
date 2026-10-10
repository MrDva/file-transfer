---
change: multi-file-upload-download
design-doc: docs/superpowers/specs/2026-10-10-multi-file-upload-download-design.md
base-ref: fab2efbae1e366220f67dfb0b18f5fb0fed071a7
---

# 多文件上传与批量下载（ZIP）Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 上传页支持一次选择多个文件（含移动端相册多选）并逐个串行上传、逐项反馈结果；首页支持勾选多个公共文件，用一次原生表单 GET 换取服务端流式打包的单个 ZIP（Windows / Linux / Android / iPhone / iPad 的 Chrome 行为一致）。

**Architecture:** 后端新增 `ZipArchiveService`（纯流式打包，可单测）与 `GET /api/files/download-zip`（校验前置、`StreamingResponseBody`、错误按 `Accept` 双路径）；上传接口 `POST /api/files/upload` 契约完全不变，多文件由前端循环调用。前端只改 `upload.html` / `index.html` 两个 Thymeleaf 模板：上传页给隐形 `#fileInput` 加 `multiple` 并新增已选列表；首页给两套布局各加一个 `form="batchDownloadForm"` 复选框，避开“表单包住列表”导致预览/删除按钮变成提交按钮的回归。

**Tech Stack:** Spring Boot 3.2.5 / Java 21 / Thymeleaf / Spring Data JPA (H2) / Maven；前端 Bootstrap 5.3.3 + 原生 JS（无构建步骤、无新增依赖）。

**基线：** `base-ref: fab2efb`（= 当前 `master` HEAD，`chore: archive fix-ios-chrome-upload`）。

**任务映射（本计划 Task ↔ `openspec/changes/multi-file-upload-download/tasks.md`）：**

| Plan Task | tasks.md | 内容 |
|---|---|---|
| Task 1 | 1.1 + 1.2 | `ZipArchiveService`（归档名 / 条目名规则 / 流式写入）+ `FileService` 扩展 + `ZipArchiveServiceTest` + `FileServiceTest` |
| Task 2 | 1.3 + 1.4 + 1.6（含 4.3） | `FileController#downloadZip` + 错误双路径 + 413 处理 + `FileControllerTest` |
| Task 3 | 1.5 | `application.yml`（`max-files`、`max-http-request-header-size`）+ `HomeController` 注入 `maxFiles` |
| Task 4 | 2.1–2.6 | `upload.html` 多选上传 |
| Task 5 | 3.1–3.4 | `index.html` 多选批量下载 |
| Task 6 | 4.1 | 扩展 `UploadPageTemplateTest` |
| Task 7 | 4.2 + 4.5 | 新增 `IndexPageTemplateTest` |
| Task 8 | 4.4 | `mvn test` 全量回归 |
| Task 9 | 5.1 | 本地端到端（含满额 200 个文件） |
| Task 10 | 5.2 | 移动端视口/UA 仿真复核 |
| Task 11 | 5.3 | 用户实机确认（Windows / Linux / Android / iPhone / iPad 的 Chrome） |

**每个 Task 完成后单独提交（dirty-worktree 协议）**：提交前先 `git status --short`，只 `git add` 本 Task 涉及的文件；若工作区已有本 change 之外的其他改动，先向用户报告，不得一并提交。

---

### Task 1: `ZipArchiveService` + `FileService` 批量下载支撑（tasks.md 1.1 / 1.2）

**Files:**
- Create: `src/main/java/com/filetransfer/service/ZipArchiveService.java`
- Modify: `src/main/java/com/filetransfer/service/FileService.java`
- Create: `src/test/java/com/filetransfer/service/ZipArchiveServiceTest.java`
- Create: `src/test/java/com/filetransfer/service/FileServiceTest.java`

- [ ] **Step 1: 新增 `ZipArchiveService`**

`src/main/java/com/filetransfer/service/ZipArchiveService.java`：

```java
package com.filetransfer.service;

import com.filetransfer.model.FileMeta;
import org.springframework.stereotype.Service;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 批量下载归档：负责归档名、条目名规则，并把已校验的文件流式写入 ZIP。
 *
 * <p>不依赖 Spring Web（只依赖 {@link FileService} 解析存储路径），因此可以纯单元测试。
 * 约定：<b>不关闭</b>调用方传入的 {@code out}（容器负责关闭），结尾用 {@code finish()}
 * 写中央目录后 {@code flush()}；不使用 {@code close()}（会连带关闭容器输出流）。</p>
 */
@Service
public class ZipArchiveService {

    private static final int BUFFER_SIZE = 64 * 1024;
    private static final String FALLBACK_ENTRY_NAME = "file";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final FileService fileService;

    public ZipArchiveService(FileService fileService) {
        this.fileService = fileService;
    }

    /** 归档下载名：纯 ASCII，避免移动端与旧解析器对 filename* 的差异。 */
    public String archiveName(LocalDateTime now) {
        return "file-transfer-" + now.format(STAMP) + ".zip";
    }

    /**
     * 把文件逐个流式写入 ZIP（保留原始文件名，不保留目录结构）。
     *
     * @param files 已通过存在性 / 可见性校验的元数据，顺序即归档条目顺序
     * @param out   响应输出流；本方法只 flush，不 close
     */
    public void writeArchive(List<FileMeta> files, OutputStream out) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(out, BUFFER_SIZE), StandardCharsets.UTF_8);
        zip.setLevel(Deflater.DEFAULT_COMPRESSION);   // 全 DEFLATED：流式友好，无需预知 CRC / 大小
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

- [ ] **Step 2: 加入条目名规则（zip-slip 防护 + 重名不覆盖）**

在 `ZipArchiveService` 的 `writeArchive` 之后（类内，末尾 `}` 之前）追加：

```java
    /**
     * 条目名净化：只取 basename，去掉控制字符、非法字符与前导点，
     * 结果不含 {@code /}、{@code \}、前导 {@code .}、{@code :} 与控制字符，
     * 因此解压时不可能写到目标目录之外。
     */
    static String sanitizeEntryName(String originalName) {
        String n = (originalName == null) ? "" : originalName.replace('\\', '/');
        int slash = n.lastIndexOf('/');
        if (slash >= 0) {
            n = n.substring(slash + 1);                                 // 只取 basename
        }
        n = n.replaceAll("\\p{Cntrl}", "").replace(':', '_').trim();    // ':' 在 Windows 解压非法
        while (n.startsWith(".")) {
            n = n.substring(1);                                         // 去前导点，".." 亦被清空
        }
        return n.isEmpty() ? FALLBACK_ENTRY_NAME : n;
    }

    /**
     * 重名不覆盖：首次出现的名字原样返回，之后在扩展名前追加 (1)、(2)…
     * 比较大小写不敏感（Windows 解压时 A.txt 与 a.txt 会互相覆盖）。
     */
    static String uniqueEntryName(String name, Set<String> usedLowercase) {
        if (usedLowercase.add(name.toLowerCase(Locale.ROOT))) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        String base = (dot > 0) ? name.substring(0, dot) : name;
        String ext = (dot > 0) ? name.substring(dot) : "";
        for (int i = 1; ; i++) {                                        // 每次尝试都会写入集合，循环必然终止
            String candidate = base + "(" + i + ")" + ext;
            if (usedLowercase.add(candidate.toLowerCase(Locale.ROOT))) {
                return candidate;
            }
        }
    }
```

- [ ] **Step 3: `FileService` 抽出 `resolveStoredPath` 并新增 `resolveDownloadableFiles`**

`src/main/java/com/filetransfer/service/FileService.java`：在 `getAbsolutePath` 之前插入新方法：

```java
    /** 存储路径解析：批量下载与归档服务复用的唯一入口。 */
    public Path resolveStoredPath(FileMeta fileMeta) {
        return uploadPath.resolve(fileMeta.getStoredPath());
    }

    /**
     * 批量下载的语义校验：全部 id 都满足「存在 + 公共 + 磁盘上是普通文件」时
     * 返回按请求顺序排列的元数据；任一不满足返回 {@code Optional.empty()}（调用方映射为 404）。
     */
    public Optional<List<FileMeta>> resolveDownloadableFiles(List<String> ids) {
        Map<String, FileMeta> found = fileMetaRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(FileMeta::getId, meta -> meta));   // 单次查询，避免 N+1
        List<FileMeta> result = new ArrayList<>(ids.size());
        for (String id : ids) {
            FileMeta meta = found.get(id);
            if (meta == null
                    || Boolean.TRUE.equals(meta.getIsPrivate())
                    || !Files.isRegularFile(resolveStoredPath(meta))) {
                return Optional.empty();
            }
            result.add(meta);
        }
        return Optional.of(result);
    }
```

同时把既有 `getAbsolutePath` 改为委托新方法（行为不变）：

```java
    public String getAbsolutePath(FileMeta fileMeta) {
        return resolveStoredPath(fileMeta).toAbsolutePath().toString();
    }
```

新增 import：`java.util.ArrayList`、`java.util.Map`、`java.util.stream.Collectors`（`Files`、`Path`、`List`、`Optional` 已存在）。

- [ ] **Step 4: 写 `ZipArchiveServiceTest`（完整新增文件）**

`src/test/java/com/filetransfer/service/ZipArchiveServiceTest.java`：

```java
package com.filetransfer.service;

import com.filetransfer.model.FileMeta;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("ZipArchiveService")
class ZipArchiveServiceTest {

    @TempDir
    Path tempDir;

    private final FileService fileService = mock(FileService.class);
    private final ZipArchiveService zipArchiveService = new ZipArchiveService(fileService);

    @Test
    @DisplayName("archiveName 应为纯 ASCII 的时间戳归档名")
    void archiveNameShouldBeAsciiTimestamped() {
        String name = zipArchiveService.archiveName(LocalDateTime.of(2026, 10, 10, 15, 30, 0));

        assertThat(name).isEqualTo("file-transfer-20261010153000.zip");
        assertThat(name).matches("\\p{ASCII}+");
    }
> 注：设计文档 §6.1 测试表把该格式写成 `file-transfer-20261010-153000.zip`，比 §1.1 的 `STAMP = yyyyMMddHHmmss` 多一个连字符，属于设计文档内部笔误。实现与测试一律以 §1.1 代码为准，即 `file-transfer-20261010153000.zip`。


    @Test
    @DisplayName("sanitizeEntryName 应保留普通文件名与中文名")
    void sanitizeShouldKeepPlainNames() {
        assertThat(ZipArchiveService.sanitizeEntryName("报告.txt")).isEqualTo("报告.txt");
        assertThat(ZipArchiveService.sanitizeEntryName("a b.txt")).isEqualTo("a b.txt");
    }

    @Test
    @DisplayName("sanitizeEntryName 应阻止路径穿越（zip-slip）")
    void sanitizeShouldStripPathTraversal() {
        assertThat(ZipArchiveService.sanitizeEntryName("../../etc/passwd")).isEqualTo("passwd");
        assertThat(ZipArchiveService.sanitizeEntryName("C:\\x\\y.txt")).isEqualTo("y.txt");
        assertThat(ZipArchiveService.sanitizeEntryName("a/b/c.txt")).isEqualTo("c.txt");
        assertThat(ZipArchiveService.sanitizeEntryName("..\\..\\evil.sh")).isEqualTo("evil.sh");
    }

    @Test
    @DisplayName("sanitizeEntryName 应清理非法字符并在退化时回退为 file")
    void sanitizeShouldCleanIllegalCharacters() {
        assertThat(ZipArchiveService.sanitizeEntryName("a\u0001b\u0000.txt")).isEqualTo("ab.txt");
        assertThat(ZipArchiveService.sanitizeEntryName("a:b.txt")).isEqualTo("a_b.txt");
        assertThat(ZipArchiveService.sanitizeEntryName(".hidden")).isEqualTo("hidden");
        assertThat(ZipArchiveService.sanitizeEntryName("...")).isEqualTo("file");
        assertThat(ZipArchiveService.sanitizeEntryName("")).isEqualTo("file");
        assertThat(ZipArchiveService.sanitizeEntryName(null)).isEqualTo("file");
        assertThat(ZipArchiveService.sanitizeEntryName("/")).isEqualTo("file");
    }

    @Test
    @DisplayName("uniqueEntryName 应大小写不敏感地去重且不覆盖")
    void uniqueEntryNameShouldDeduplicate() {
        Set<String> used = new HashSet<>();

        assertThat(ZipArchiveService.uniqueEntryName("a.txt", used)).isEqualTo("a.txt");
        assertThat(ZipArchiveService.uniqueEntryName("a.txt", used)).isEqualTo("a(1).txt");
        assertThat(ZipArchiveService.uniqueEntryName("README", used)).isEqualTo("README");
        assertThat(ZipArchiveService.uniqueEntryName("README", used)).isEqualTo("README(1)");
        // A.TXT 与已用的 a.txt / a(1).txt 视为同名（Windows 解压会互相覆盖）
        assertThat(ZipArchiveService.uniqueEntryName("A.TXT", used)).isEqualTo("A(2).TXT");
    }

    @Test
    @DisplayName("writeArchive 应按传入顺序写入全部条目且内容一致")
    void writeArchiveShouldStreamAllEntriesInOrder() throws IOException {
        FileMeta first = storedFile("id-1", "报告.txt", "第一份内容");
        FileMeta second = storedFile("id-2", "b.bin", "second");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        zipArchiveService.writeArchive(List.of(first, second), out);

        Map<String, String> entries = readEntries(out.toByteArray());
        assertThat(entries.keySet()).containsExactly("报告.txt", "b.bin");   // 顺序 + UTF-8 名称
        assertThat(entries.get("报告.txt")).isEqualTo("第一份内容");
        assertThat(entries.get("b.bin")).isEqualTo("second");
    }

    @Test
    @DisplayName("writeArchive 应对同名文件生成不覆盖的条目名")
    void writeArchiveShouldRenameDuplicateEntries() throws IOException {
        FileMeta first = storedFile("id-1", "a.txt", "1");
        FileMeta second = storedFile("id-2", "a.txt", "2");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        zipArchiveService.writeArchive(List.of(first, second), out);

        Map<String, String> entries = readEntries(out.toByteArray());
        assertThat(entries.keySet()).containsExactly("a.txt", "a(1).txt");
        assertThat(entries.get("a.txt")).isEqualTo("1");
        assertThat(entries.get("a(1).txt")).isEqualTo("2");
    }

    @Test
    @DisplayName("writeArchive 空列表应产出可解析的空 ZIP")
    void writeArchiveShouldProduceValidEmptyArchive() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        zipArchiveService.writeArchive(List.of(), out);

        assertThat(out.size()).isEqualTo(22);                 // 空 ZIP 的标准长度
        assertThat(readEntries(out.toByteArray())).isEmpty();
    }

    @Test
    @DisplayName("writeArchive 不得关闭调用方传入的输出流")
    void writeArchiveShouldNotCloseProvidedStream() throws IOException {
        FileMeta only = storedFile("id-1", "a.txt", "content");

        CloseTrackingOutputStream out = new CloseTrackingOutputStream();
        zipArchiveService.writeArchive(List.of(only), out);

        assertThat(out.closed).isFalse();
        assertThat(readEntries(out.toByteArray())).containsKey("a.txt");   // finish() 已写中央目录
    }

    // --- helpers ---

    private FileMeta storedFile(String id, String originalName, String content) throws IOException {
        String storedName = id + "_" + originalName;
        Path path = tempDir.resolve(storedName);
        Files.writeString(path, content, StandardCharsets.UTF_8);
        FileMeta meta = new FileMeta(id, originalName, storedName,
                (long) content.length(), "text/plain", false, null);
        when(fileService.resolveStoredPath(meta)).thenReturn(path);
        return meta;
    }

    private static Map<String, String> readEntries(byte[] archive) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                entries.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return entries;
    }

    private static final class CloseTrackingOutputStream extends ByteArrayOutputStream {
        private boolean closed;

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }
}
```

> `sanitizeEntryName` / `uniqueEntryName` 为包级私有静态方法，测试与本类同包（`com.filetransfer.service`），可直接调用。


- [ ] **Step 5: 写 `FileServiceTest`（完整新增文件）**

`src/test/java/com/filetransfer/service/FileServiceTest.java`：

```java
package com.filetransfer.service;

import com.filetransfer.model.FileMeta;
import com.filetransfer.repository.FileMetaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("FileService.resolveDownloadableFiles")
class FileServiceTest {

    @Mock
    private FileMetaRepository fileMetaRepository;

    @TempDir
    Path tempDir;

    private FileService fileService;

    @BeforeEach
    void setUp() {
        fileService = new FileService(fileMetaRepository);
        ReflectionTestUtils.setField(fileService, "uploadDir", tempDir.toString());
        fileService.init();
    }

    @Test
    @DisplayName("全部存在且公共时应按请求顺序返回元数据")
    void shouldReturnMetasInRequestOrder() throws IOException {
        FileMeta first = storedFile("id-1", "a.txt", "a");
        FileMeta second = storedFile("id-2", "b.txt", "b");
        when(fileMetaRepository.findAllById(List.of("id-2", "id-1"))).thenReturn(List.of(first, second));

        var result = fileService.resolveDownloadableFiles(List.of("id-2", "id-1"));

        assertThat(result).isPresent();
        assertThat(result.get()).extracting(FileMeta::getId).containsExactly("id-2", "id-1");
    }

    @Test
    @DisplayName("包含未知 id 时返回 empty")
    void shouldReturnEmptyForUnknownId() {
        when(fileMetaRepository.findAllById(List.of("missing"))).thenReturn(List.of());

        assertThat(fileService.resolveDownloadableFiles(List.of("missing"))).isEmpty();
    }

    @Test
    @DisplayName("包含私密文件时返回 empty")
    void shouldReturnEmptyForPrivateFile() throws IOException {
        FileMeta priv = storedFile("id-1", "secret.txt", "s");
        priv.setIsPrivate(true);
        when(fileMetaRepository.findAllById(List.of("id-1"))).thenReturn(List.of(priv));

        assertThat(fileService.resolveDownloadableFiles(List.of("id-1"))).isEmpty();
    }

    @Test
    @DisplayName("磁盘文件缺失时返回 empty")
    void shouldReturnEmptyWhenStoredFileMissing() {
        FileMeta ghost = new FileMeta("id-1", "ghost.txt", "id-1_ghost.txt", 1L, "text/plain", false, null);
        when(fileMetaRepository.findAllById(List.of("id-1"))).thenReturn(List.of(ghost));

        assertThat(fileService.resolveDownloadableFiles(List.of("id-1"))).isEmpty();
    }

    @Test
    @DisplayName("磁盘上是目录时返回 empty（isRegularFile 为 false）")
    void shouldReturnEmptyWhenStoredPathIsDirectory() throws IOException {
        Files.createDirectory(tempDir.resolve("id-1_dir"));
        FileMeta dir = new FileMeta("id-1", "dir", "id-1_dir", 0L, null, false, null);
        when(fileMetaRepository.findAllById(List.of("id-1"))).thenReturn(List.of(dir));

        assertThat(fileService.resolveDownloadableFiles(List.of("id-1"))).isEmpty();
    }

    @Test
    @DisplayName("只查询一次 findAllById（防 N+1 回归）")
    void shouldQueryRepositoryOnce() throws IOException {
        FileMeta first = storedFile("id-1", "a.txt", "a");
        FileMeta second = storedFile("id-2", "b.txt", "b");
        when(fileMetaRepository.findAllById(List.of("id-1", "id-2"))).thenReturn(List.of(first, second));

        fileService.resolveDownloadableFiles(List.of("id-1", "id-2"));

        verify(fileMetaRepository, times(1)).findAllById(List.of("id-1", "id-2"));
    }

    private FileMeta storedFile(String id, String originalName, String content) throws IOException {
        String storedName = id + "_" + originalName;
        Files.writeString(tempDir.resolve(storedName), content, StandardCharsets.UTF_8);
        return new FileMeta(id, originalName, storedName,
                (long) content.length(), "text/plain", false, null);
    }
}
```

- [ ] **Step 6: 运行本 Task 的测试**

```bash
mvn -Dtest=ZipArchiveServiceTest,FileServiceTest test
```

期望：两个测试类全部通过（严格存根下未使用的 import 也一并清理）。

- [ ] **Step 7: 提交**

```bash
git status --short
git add src/main/java/com/filetransfer/service/ZipArchiveService.java \
        src/main/java/com/filetransfer/service/FileService.java \
        src/test/java/com/filetransfer/service/ZipArchiveServiceTest.java \
        src/test/java/com/filetransfer/service/FileServiceTest.java
git commit -m "feat(zip): add ZipArchiveService and FileService batch resolvers"
```

### Task 2: `FileController#downloadZip` + 错误双路径 + 413（tasks.md 1.3 / 1.4 / 1.6，覆盖 4.3）

**Files:**
- Modify: `src/main/java/com/filetransfer/controller/FileController.java`
- Create: `src/test/java/com/filetransfer/controller/FileControllerTest.java`

- [ ] **Step 1: 注入依赖并新增 `GET /api/files/download-zip`**

`FileController` 的 import 需要新增（`HttpHeaders`、`MediaType`、`ResponseEntity`、`Map`、`URLEncoder`、`StandardCharsets`、`List` 既有）：

```java
import com.filetransfer.service.ZipArchiveService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;
```

字段与构造器改为：

```java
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
```

在 `previewFile` 方法之后（类内末尾 `}` 之前）新增：

```java
    /**
     * 批量下载：全部校验在构造 ResponseEntity 之前完成，因此状态码可自由选择，
     * 且任何失败路径都不会返回部分归档字节。
     */
    @GetMapping("/download-zip")
    public ResponseEntity<?> downloadZip(
            @RequestParam(value = "ids", required = false) List<String> ids,
            @RequestHeader(value = "Accept", required = false) String accept) {
        List<String> distinctIds = (ids == null ? List.<String>of() : ids).stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()                                   // 重复 id 只归档一次，保持请求顺序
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

- [ ] **Step 2: 错误双路径 helper（浏览器 ↔ 脚本各取所需）**

在 `downloadZip` 之后追加：

```java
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
            return ResponseEntity.status(status).contentType(MediaType.TEXT_HTML)
                    .header(HttpHeaders.CACHE_CONTROL, "no-store").body(html);
        }
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("error", status.getReasonPhrase(), "message", messageEn));
    }
```

> JSON 分支的 `message` 是英文（API 语义，供测试与脚本）；**中文文案只出现在 HTML 分支**，即用户真正会看到的导航路径。上传 413 的中文文案见 Step 3。

- [ ] **Step 3: 上传超限（413）统一处理**

同一个 `FileController` 内追加（`MaxUploadSizeExceededException` 已在 Step 1 导入）：

```java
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
```

放在控制器内（而非全局 `@RestControllerAdvice`）可把影响面限制在 `/api/files/*`，不影响蓝牙 / USB / 聊天模块。

- [ ] **Step 4: 写 `FileControllerTest`（完整新增文件）**

`src/test/java/com/filetransfer/controller/FileControllerTest.java`：

```java
package com.filetransfer.controller;

import com.filetransfer.model.FileMeta;
import com.filetransfer.service.FileService;
import com.filetransfer.service.PreviewService;
import com.filetransfer.service.ZipArchiveService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(FileController.class)
@TestPropertySource(properties = "file.batch-download.max-files=200")
@DisplayName("FileController")
class FileControllerTest {

    private static final int MAX_FILES = 200;
    private static final String ARCHIVE_NAME = "file-transfer-20261010153000.zip";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private FileService fileService;

    @MockBean
    private PreviewService previewService;

    @MockBean
    private ZipArchiveService zipArchiveService;

    @BeforeEach
    void setUp() {
        when(zipArchiveService.archiveName(any(LocalDateTime.class))).thenReturn(ARCHIVE_NAME);
    }

    @Test
    @DisplayName("成功：异步写流，返回 zip 字节与下载头，并按请求顺序归档")
    void shouldStreamZipWithAttachmentHeaders() throws Exception {
        when(fileService.resolveDownloadableFiles(List.of("id-1", "id-2")))
                .thenReturn(Optional.of(List.of(meta("id-1"), meta("id-2"))));
        List<List<FileMeta>> archived = new ArrayList<>();
        doAnswer(invocation -> {
            archived.add(invocation.getArgument(0));
            writeSingleEntryZip(invocation.getArgument(1), "a.txt", "hi");
            return null;
        }).when(zipArchiveService).writeArchive(anyList(), any());

        MvcResult result = mockMvc.perform(get("/api/files/download-zip")
                        .param("ids", "id-1", "id-2")
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(request().asyncStarted())          // StreamingResponseBody：先拿到异步句柄
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.parseMediaType("application/zip")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + ARCHIVE_NAME + "\"; filename*=UTF-8''" + ARCHIVE_NAME))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        byte[] body = result.getResponse().getContentAsByteArray();
        assertThat(body).startsWith("PK\u0003\u0004".getBytes(StandardCharsets.US_ASCII));  // 本地文件头签名
        assertThat(readEntryNames(body)).containsExactly("a.txt");                           // 是合法可解析的 ZIP
        assertThat(archived).hasSize(1);
        assertThat(archived.get(0)).extracting(FileMeta::getId).containsExactly("id-1", "id-2");
    }

    @Test
    @DisplayName("没有任何有效 id 时返回 400 且不触碰文件查询")
    void shouldReturnBadRequestWhenNoIds() throws Exception {
        mockMvc.perform(get("/api/files/download-zip")
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("No file selected"));

        verify(fileService, never()).resolveDownloadableFiles(anyList());
    }

    @Test
    @DisplayName("空白 id 应被过滤后判为未选择")
    void shouldReturnBadRequestForBlankIdsOnly() throws Exception {
        mockMvc.perform(get("/api/files/download-zip")
                        .param("ids", "   ", "")
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("No file selected"));

        verify(fileService, never()).resolveDownloadableFiles(anyList());
    }

    @Test
    @DisplayName("重复 id 只解析并归档一次，且保持首次出现顺序")
    void shouldDeduplicateIds() throws Exception {
        when(fileService.resolveDownloadableFiles(List.of("id-1", "id-2")))
                .thenReturn(Optional.of(List.of(meta("id-1"), meta("id-2"))));
        List<List<FileMeta>> archived = new ArrayList<>();
        doAnswer(invocation -> {
            archived.add(invocation.getArgument(0));
            return null;
        }).when(zipArchiveService).writeArchive(anyList(), any());

        MvcResult result = mockMvc.perform(get("/api/files/download-zip")
                        .param("ids", "id-1", "id-1", "id-2")
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(result)).andExpect(status().isOk());

        verify(fileService).resolveDownloadableFiles(List.of("id-1", "id-2"));
        assertThat(archived).hasSize(1);
        assertThat(archived.get(0)).extracting(FileMeta::getId).containsExactly("id-1", "id-2");
    }

    @Test
    @DisplayName("恰好达到上限（200）应放行")
    void shouldAllowExactlyMaxFiles() throws Exception {
        List<String> ids = ids(MAX_FILES);
        when(fileService.resolveDownloadableFiles(ids)).thenReturn(Optional.of(ids.stream().map(this::meta).toList()));

        MvcResult result = mockMvc.perform(get("/api/files/download-zip")
                        .param("ids", ids.toArray(new String[0]))
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(result)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("超过上限（201）应返回 400，且既不查库也不归档")
    void shouldRejectMoreThanMaxFiles() throws Exception {
        List<String> ids = ids(MAX_FILES + 1);

        mockMvc.perform(get("/api/files/download-zip")
                        .param("ids", ids.toArray(new String[0]))
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Too many files"));

        verify(fileService, never()).resolveDownloadableFiles(anyList());
        verify(zipArchiveService, never()).writeArchive(anyList(), any());
    }

    @Test
    @DisplayName("任一文件不可下载时应返回 404")
    void shouldReturnNotFoundWhenAnyFileInvalid() throws Exception {
        when(fileService.resolveDownloadableFiles(List.of("id-1", "id-2"))).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/files/download-zip")
                        .param("ids", "id-1", "id-2")
                        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("File not found"));

        verify(zipArchiveService, never()).writeArchive(anyList(), any());
    }

    @Test
    @DisplayName("浏览器导航（Accept: text/html）的错误应返回可读 HTML 页面且不回显入参")
    void shouldReturnHtmlErrorForBrowserNavigation() throws Exception {
        when(fileService.resolveDownloadableFiles(List.of("id-1"))).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/files/download-zip")
                        .param("ids", "id-1")
                        .header(HttpHeaders.ACCEPT, "text/html,application/xhtml+xml"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("所选文件不存在或已被删除")))
                .andExpect(content().string(containsString("href=\"/\"")));
    }

    @Test
    @DisplayName("超过 200 个 id 且走浏览器导航时同样返回 HTML 错误页")
    void shouldReturnHtmlErrorWhenTooManyFiles() throws Exception {
        List<String> ids = ids(MAX_FILES + 1);

        mockMvc.perform(get("/api/files/download-zip")
                        .param("ids", ids.toArray(new String[0]))
                        .header(HttpHeaders.ACCEPT, "text/html"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("一次最多下载 200 个文件")));
    }

    @Test
    @DisplayName("上传超限（413）应由 @ExceptionHandler 返回中文 JSON 原因")
    void shouldReturnJsonWhenUploadExceedsMaxSize() throws Exception {
        when(fileService.uploadFile(any(), anyBoolean()))
                .thenThrow(new MaxUploadSizeExceededException(1024L));

        mockMvc.perform(multipart("/api/files/upload")
                        .file(new MockMultipartFile("file", "big.bin", "application/octet-stream", new byte[] {1, 2, 3}))
                        .param("private", "false"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("500MB")));
    }

    @Test
    @DisplayName("回归：批量下载改造不影响原有单文件上传的响应结构")
    void shouldKeepUploadResponseShape() throws Exception {
        when(fileService.uploadFile(any(), anyBoolean())).thenReturn(meta("id-9"));

        mockMvc.perform(multipart("/api/files/upload")
                        .file(new MockMultipartFile("file", "a.txt", "text/plain",
                                "data".getBytes(StandardCharsets.UTF_8)))
                        .param("private", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.id").value("id-9"));
    }

    // --- helpers ---

    private FileMeta meta(String id) {
        return new FileMeta(id, id + ".txt", id + ".txt", 3L, "text/plain", false, null);
    }

    private List<String> ids(int count) {
        List<String> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add("id-" + i);
        }
        return ids;
    }

    /** 把真实可解析的单条目 ZIP 写入 StreamingResponseBody 的 OutputStream。 */
    private static void writeSingleEntryZip(OutputStream out, String entryName, String content) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8);
        zip.putNextEntry(new ZipEntry(entryName));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
        zip.finish();   // 不 close：不能关闭容器持有的响应流
        zip.flush();
    }

    private static List<String> readEntryNames(byte[] archive) throws IOException {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                names.add(entry.getName());
            }
        }
        return names;
    }
}
```

- [ ] **Step 5: 运行本 Task 的测试**

```bash
mvn -Dtest=FileControllerTest test
```

期望：11 个测试全绿。

| 测试 | 断言要点 |
| --- | --- |
| `shouldStreamZipWithAttachmentHeaders` | `asyncStarted` → `asyncDispatch` 200；`Content-Type: application/zip`；`Content-Disposition` 含原始名 + `filename*=UTF-8''`；`Cache-Control: no-store`；`X-Content-Type-Options: nosniff`；响应体以 `PK\u0003\u0004` 开头且可被 `ZipInputStream` 解析；`writeArchive` 只收到一次、顺序 `id-1, id-2` |
| `shouldReturnBadRequestWhenNoIds` | 400；JSON；`error=Bad Request`、`message=No file selected`；不查库 |
| `shouldReturnBadRequestForBlankIdsOnly` | 400；空白 id 被过滤；不查库 |
| `shouldDeduplicateIds` | 400 重复 → 解析与归档均只剩 `id-1, id-2` |
| `shouldAllowExactlyMaxFiles` | 恰好 200 个放行（异步 200），验证边界是 `> max` 而非 `>= max` |
| `shouldRejectMoreThanMaxFiles` | 201 个 → 400；既不查库也不归档 |
| `shouldReturnNotFoundWhenAnyFileInvalid` | 404；`message=File not found`；不归档（保证不会返回半截 zip） |
| `shouldReturnHtmlErrorForBrowserNavigation` | `Accept: text/html` + 404 → HTML 页面含中文原因与 `href="/"` |
| `shouldReturnHtmlErrorWhenTooManyFiles` | `Accept: text/html` + 超限 → HTML 页面含「一次最多下载 200 个文件」 |
| `shouldReturnJsonWhenUploadExceedsMaxSize` | 413；`success=false`；`message` 含 `500MB` |
| `shouldKeepUploadResponseShape` | 回归：上传成功响应仍是 `success/id/shareCode/...` 结构 |

> `StreamingResponseBody` 是异步返回，必须先 `andExpect(request().asyncStarted())` 再 `asyncDispatch(result)`，否则断言到的是尚未写 body 的空响应。`asyncDispatch` 复用同一个 `MockHttpServletResponse`，因此之后仍可取 `getContentAsByteArray()`。

- [ ] **Step 6: 提交**

```bash
git status --short
git add src/main/java/com/filetransfer/controller/FileController.java \
        src/test/java/com/filetransfer/controller/FileControllerTest.java
git commit -m "feat(zip): add streaming batch download endpoint with dual-path errors"
```

### Task 3: 配置与 `HomeController`（tasks.md 1.5）

**Files:**
- Modify: `src/main/resources/application.yml`
- Modify: `src/main/java/com/filetransfer/controller/HomeController.java`

- [ ] **Step 1: `application.yml` 增加批量下载上限与请求头上限**

`server` 段（现有第 1–2 行）：

```yaml
server:
  port: 8080
  # 必需：200 个 UUID id 的查询串约 8.2KB（200×40B + 199 个 '&' + 请求行），
  # 超过 Tomcat 默认 maxHttpRequestHeaderSize=8192B 时容器直接回 400（不走本设计的错误页）。
  max-http-request-header-size: 64KB
```

`# Custom config` 的 `file` 段（现有第 29–32 行）：

```yaml
# Custom config
file:
  upload-dir: ./uploads
  preview-max-size: 10485760
  batch-download:
    max-files: 200        # 一次批量下载的最大文件数；也是首页勾选数量的上限（唯一事实源）
```

> 只增加这两个键，其余（`spring.servlet.multipart`、bluetooth、usb）保持原样。

- [ ] **Step 2: `HomeController` 注入并暴露 `maxFiles`**

```java
import org.springframework.beans.factory.annotation.Value;
```

```java
    private final FileService fileService;
    private final int batchDownloadMaxFiles;

    public HomeController(FileService fileService,
                          @Value("${file.batch-download.max-files:200}") int batchDownloadMaxFiles) {
        this.fileService = fileService;
        this.batchDownloadMaxFiles = batchDownloadMaxFiles;
    }

    @GetMapping("/")
    public String home(Model model) {
        List<FileMeta> files = fileService.getPublicFiles();
        model.addAttribute("files", files);
        model.addAttribute("fileSizeFormatter", new FileSizeFormatter());
        model.addAttribute("maxFiles", batchDownloadMaxFiles);   // 首页只用于文案提示
        return "index";
    }
```

> 默认值 `200` 与 `application.yml` 一致，保证 `@WebMvcTest` 之外的独立实例化（`new HomeController(fileService)`）不会被漏掉——本类当前没有测试，构造器签名变化需在 Step 3 的编译中确认无其他调用点。

- [ ] **Step 3: 编译并提交**

```bash
mvn -q -DskipTests compile
git status --short
git add src/main/resources/application.yml src/main/java/com/filetransfer/controller/HomeController.java
git commit -m "feat(config): add batch download limit and raise request header size"
```

### Task 4: `upload.html` 多选上传（tasks.md 2.1–2.6）

**Files:**
- Modify: `src/main/resources/templates/upload.html`

- [ ] **Step 1: 上传区域允许原生多选**

把 `.upload-area` 内的三行（现有第 87–89 行）：

```html
                    <h5>拖拽文件到此处</h5>
                    <p class="text-muted">或点击选择文件</p>
                    <input type="file" id="fileInput" class="upload-input">
```

改为：

```html
                    <h5>拖拽一个或多个文件到此处</h5>
                    <p class="text-muted">或点击选择文件（可多选）</p>
                    <input type="file" id="fileInput" class="upload-input" multiple>
```

> 唯一的结构改动是 `multiple`：`.upload-input` 覆盖层、`.upload-cta { pointer-events: none }`、无 `fileInput.click()`、无 `<label for>` 这四条 iOS 约束**一个都不动**（tasks.md 2.1、§3.5）。

- [ ] **Step 2: 用「已选文件列表」替换单文件信息卡**

把现有的 `#fileInfo` 整块（现有第 93–105 行）：

```html
                <!-- 文件信息 -->
                <div id="fileInfo" class="card mt-3">
                    <div class="card-body">
                        <div class="d-flex align-items-center">
                            <span style="font-size: 2rem;" class="me-3">📄</span>
                            <div class="flex-grow-1">
                                <h6 class="mb-1" id="fileName">filename</h6>
                                <small class="text-muted" id="fileSize">0 B</small>
                            </div>
                            <button class="btn btn-sm btn-outline-danger" onclick="clearFile()">✕</button>
                        </div>
                    </div>
                </div>
```

替换为（**仍在 `.upload-area` 之外**：放进覆盖层内会被 input 吃掉点击，导致「移除」变成第二次原生激活）：

```html
                <!-- 已选文件列表：必须在 .upload-area 之外，否则会被覆盖层 input 遮住，
                     点击「移除」会变成再一次原生激活（iOS 上会丢弃已选文件） -->
                <div id="selectionCard" class="card mt-3">
                    <div class="card-body p-0">
                        <div class="d-flex justify-content-between align-items-center px-3 pt-3">
                            <h6 class="mb-0" id="selectionSummary">已选 0 个文件（合计 0 B）</h6>
                            <button type="button" class="btn btn-sm btn-outline-secondary"
                                    id="clearSelectionBtn">清空</button>
                        </div>
                        <ul class="list-group list-group-flush" id="selectedFileList"></ul>
                    </div>
                </div>
```

同时把 CSS 里的 `#fileInfo { display: none; }`（现有第 56–58 行）改为：

```css
        #selectionCard {
            display: none;   /* 未选文件时不占位，保持改造前「无文件时无卡片」的观感 */
        }
```

- [ ] **Step 3: 重写脚本头部：批量状态 + 事件**

把现有脚本从 `const uploadArea` 到 `fileInput.addEventListener('change', ...)` 结束（现有第 151–190 行）整段替换为：

```javascript
        const uploadArea = document.getElementById('uploadArea');
        const fileInput = document.getElementById('fileInput');
        const selectionCard = document.getElementById('selectionCard');
        const selectionSummary = document.getElementById('selectionSummary');
        const selectedFileList = document.getElementById('selectedFileList');
        const clearSelectionBtn = document.getElementById('clearSelectionBtn');
        const uploadBtn = document.getElementById('uploadBtn');
        const progressBar = document.getElementById('progressBar');
        const progressBarInner = document.getElementById('progressBarInner');
        const resultCard = document.getElementById('resultCard');
        const shareLinksArea = document.getElementById('shareLinksArea');
        const shareLinkList = document.getElementById('shareLinkList');
        const failureList = document.getElementById('failureList');

        // { file, status: 'pending'|'uploading'|'success'|'error', reason, shareUrl }
        let selectedFiles = [];
        let uploading = false;

        // Drag and drop events
        uploadArea.addEventListener('dragover', (e) => {
            e.preventDefault();
            uploadArea.classList.add('dragover');
        });

        uploadArea.addEventListener('dragleave', () => {
            uploadArea.classList.remove('dragover');
        });

        uploadArea.addEventListener('drop', (e) => {
            e.preventDefault();
            uploadArea.classList.remove('dragover');
            if (e.dataTransfer.files.length > 0) {
                applySelection(Array.from(e.dataTransfer.files));   // 多文件：全量替换列表
            }
        });

        // 不使用脚本激活文件选择器：.upload-input 覆盖层由浏览器原生处理点击，
        // 一次点击只产生一次激活（iOS WebKit 在二次激活时会丢弃用户选择的文件）。

        fileInput.addEventListener('change', () => {
            // 在系统选择器里按「取消」时 files.length === 0：保留原列表不变
            if (fileInput.files.length > 0) {
                applySelection(Array.from(fileInput.files));
            }
        });

        clearSelectionBtn.addEventListener('click', clearSelection);
```

> 被删除的旧标识符：`fileName`、`fileSize`、`shareLinkArea`、`shareLinkInput`、`selectedFile`（`#fileName`/`#fileSize` 随 `#fileInfo` 一起删除）。`formData.append('private', ...)` 仍读 `#privateSwitch`，`#privateSwitch` 元素不动。

- [ ] **Step 4: 用批量渲染函数替换 `selectFile()` / `clearFile()`**

把现有 `function selectFile(file) { ... }` 与 `function clearFile() { ... }` 两个函数（现有第 192–209 行）整段替换为：

```javascript
        function applySelection(files) {
            selectedFiles = files.map(f => ({ file: f, status: 'pending' }));
            resultCard.style.display = 'none';
            progressBar.style.display = 'none';
            renderSelection();
        }

        function renderSelection() {
            selectedFileList.textContent = '';
            selectedFiles.forEach((item, index) => selectedFileList.appendChild(createItem(item, index)));

            const totalBytes = selectedFiles.reduce((sum, i) => sum + i.file.size, 0);
            selectionSummary.textContent = `已选 ${selectedFiles.length} 个文件（合计 ${formatFileSize(totalBytes)}）`;
            selectionCard.style.display = selectedFiles.length > 0 ? 'block' : 'none';
            uploadArea.classList.toggle('has-file', selectedFiles.length > 0);
            uploadBtn.disabled = selectedFiles.length === 0 || uploading;
            clearSelectionBtn.disabled = uploading;
        }

        const STATUS_BADGES = {
            pending: ['text-bg-secondary', '等待'],
            uploading: ['text-bg-primary', '上传中'],
            success: ['text-bg-success', '✅ 成功'],
            error: ['text-bg-danger', '❌ 失败']
        };

        /** 单项 DOM 全部用 createElement/textContent 构造（文件名不可信，禁止拼 innerHTML）。 */
        function createItem(item, index) {
            const li = document.createElement('li');
            li.className = 'list-group-item d-flex align-items-center flex-wrap';
            li.dataset.index = String(index);

            const badge = document.createElement('span');
            badge.className = 'badge ' + STATUS_BADGES[item.status][0] + ' me-2 status-badge';
            badge.textContent = STATUS_BADGES[item.status][1];

            const name = document.createElement('span');
            name.className = 'flex-grow-1 text-truncate file-item-name';
            name.textContent = item.file.name;

            const size = document.createElement('small');
            size.className = 'text-muted ms-2 file-item-size';
            size.textContent = formatFileSize(item.file.size);

            const remove = document.createElement('button');
            remove.type = 'button';
            remove.className = 'btn btn-sm btn-outline-danger ms-2 remove-file-btn';
            remove.setAttribute('aria-label', '移除');
            remove.textContent = '✕';
            remove.disabled = uploading;
            remove.addEventListener('click', () => removeFile(index));

            const reason = document.createElement('small');
            reason.className = 'text-danger w-100 error-reason';

            li.append(badge, name, size, remove, reason);
            return li;
        }

        function renderItem(item) {
            const li = selectedFileList.querySelector('li[data-index="' + selectedFiles.indexOf(item) + '"]');
            if (!li) return;
            const badge = li.querySelector('.status-badge');
            badge.className = 'badge ' + STATUS_BADGES[item.status][0] + ' me-2 status-badge';
            badge.textContent = STATUS_BADGES[item.status][1];
            li.querySelector('.error-reason').textContent = item.status === 'error' ? (item.reason || '') : '';
        }

        function removeFile(index) {
            if (uploading) return;
            selectedFiles.splice(index, 1);
            renderSelection();   // 删除后索引变化，按 dataset 重新编号
        }

        function clearSelection() {
            if (uploading) return;
            selectedFiles = [];
            fileInput.value = '';   // 清空 input.value，允许重新选择同一批文件
            resultCard.style.display = 'none';
            progressBar.style.display = 'none';
            renderSelection();
        }
```

- [ ] **Step 5: 把 `uploadFile()` 换成 `uploadAll()` + `uploadOne()`（顺序队列 + 失败隔离）**

先改上传按钮的事件（现有第 116 行）——旧函数名在下面的替换中会被整段删除，不改这里按钮会 `ReferenceError`：

```html
                <button class="btn btn-success btn-lg w-100 mt-3" id="uploadBtn" disabled onclick="uploadAll()">
                    📤 开始上传
                </button>
```

再把现有 `function uploadFile() { ... }`（现有第 218–262 行）整段替换为：

```javascript
        async function uploadAll() {
            if (uploading || selectedFiles.length === 0) return;

            const isPrivate = document.getElementById('privateSwitch').checked;   // 快照：整批统一
            const totalBytes = selectedFiles.reduce((sum, item) => sum + item.file.size, 0);
            let doneBytes = 0;
            let successCount = 0;
            let failCount = 0;

            uploading = true;
            uploadBtn.disabled = true;
            document.getElementById('privateSwitch').disabled = true;
            fileInput.disabled = true;          // 上传中禁止再次激活（不涉及任何编程式激活）
            clearSelectionBtn.disabled = true;
            resultCard.style.display = 'none';
            progressBar.style.display = 'block';
            progressBarInner.classList.add('progress-bar-animated');
            setProgress(0);

            for (let i = 0; i < selectedFiles.length; i++) {
                const item = selectedFiles[i];
                item.status = 'uploading';
                renderItem(item);
                uploadBtn.textContent = `⏳ 上传中 (${i + 1}/${selectedFiles.length})`;
                try {
                    // 串行：一次只有一个进行中的请求，弱网/低端手机上内存与并发压力最小
                    const body = await uploadOne(item.file, isPrivate, (loaded) => {
                        const percent = totalBytes === 0
                            ? 100
                            : Math.round(((doneBytes + loaded) / totalBytes) * 100);
                        setProgress(percent);
                    });
                    doneBytes += item.file.size;
                    if (body && body.shareCode) {
                        item.shareCode = body.shareCode;
                        item.shareUrl = window.location.origin + '/share/' + body.shareCode;
                    }
                    item.status = 'success';
                    successCount++;
                } catch (err) {
                    doneBytes += item.file.size;   // 失败的文件也计入总量，进度条才能走到 100%
                    item.status = 'error';
                    item.reason = err.message;
                    failCount++;
                }
                renderItem(item);
                setProgress(totalBytes === 0 ? 100 : Math.round((doneBytes / totalBytes) * 100));
            }

            uploading = false;
            fileInput.disabled = false;
            document.getElementById('privateSwitch').disabled = false;
            progressBarInner.classList.remove('progress-bar-animated');
            renderSelection();       // 重新启用「清空」/「移除」，并按剩余选择更新按钮
            showBatchResult(successCount, failCount, isPrivate);   // 内部隐藏 uploadBtn
        }

        function setProgress(percent) {
            progressBarInner.style.width = percent + '%';
            progressBarInner.textContent = percent + '%';
        }

        /** 上传单个文件：成功 resolve 响应体，失败 reject 带可读原因的 Error（§3.3）。 */
        function uploadOne(file, isPrivate, onProgress) {
            return new Promise((resolve, reject) => {
                const formData = new FormData();
                formData.append('file', file);
                formData.append('private', isPrivate);

                const xhr = new XMLHttpRequest();

                xhr.upload.onprogress = (e) => { if (e.lengthComputable) onProgress(e.loaded); };

                xhr.onload = () => {
                    if (xhr.status === 200) {   // 现有 /api/files/upload 成功返回 200
                        try { resolve(JSON.parse(xhr.responseText)); }
                        catch (e) { reject(new Error('服务端返回无法解析')); }
                        return;
                    }
                    let message = xhr.status === 413 ? '文件超过 500MB 上限' : `服务端错误 (${xhr.status})`;
                    try {
                        const body = JSON.parse(xhr.responseText);
                        if (body && body.message) message = body.message;   // 见 §2.5
                    } catch (e) { /* 非 JSON 错误响应：使用默认文案 */ }
                    reject(new Error(message));
                };

                xhr.onerror = () => reject(new Error('连接中断'));
                xhr.onabort = () => reject(new Error('上传已取消'));

                xhr.open('POST', '/api/files/upload', true);
                xhr.send(formData);
            });
        }
```

> **措辞一致性说明**：`tasks.md` B16 写的是显示「文件超过 500MB 上限」，而设计 §2.5 的 413 JSON `message` 是「文件超过服务端允许的最大大小（500MB）」。§3.3 的实现要求「有 body.message 时覆盖」，所以实际显示的是服务端 JSON 文案，兜底文案只在响应体不可解析时出现；验证（Task 9 / Task 11）以「该项显示 ❌ 且含 500MB」为准，两种文案都算通过。

- [ ] **Step 6: 用结果区函数替换 `showResult()`**

把现有 `function showResult(success, data) { ... }`（现有第 264–289 行）整段替换为：

```javascript
        function showBatchResult(successCount, failCount, isPrivate) {
            resultCard.style.display = 'block';
            uploadBtn.style.display = 'none';
            const ok = failCount === 0;
            document.getElementById('resultIcon').textContent = ok ? '✅' : (successCount > 0 ? '⚠️' : '❌');
            document.getElementById('resultTitle').textContent = ok
                ? `${successCount} 个文件上传成功`
                : (successCount > 0 ? `${successCount} 个成功，${failCount} 个失败` : '上传失败');
            renderFailures();               // 失败项：文件名 + 原因汇总
            renderShareLinks(isPrivate);    // 仅私密：逐条链接 + 复制全部
        }

        function renderFailures() {
            failureList.textContent = '';
            const failed = selectedFiles.filter(i => i.status === 'error');
            if (failed.length === 0) return;

            const title = document.createElement('p');
            title.className = 'text-danger mb-1';
            title.textContent = `失败 ${failed.length} 个：`;
            failureList.appendChild(title);

            const ul = document.createElement('ul');
            ul.className = 'list-unstyled text-start small mb-0';
            failed.forEach(item => {
                const li = document.createElement('li');
                // textContent：文件名不可信，禁止 innerHTML
                li.textContent = `❌ ${item.file.name}：${item.reason || '上传失败'}`;
                ul.appendChild(li);
            });
            failureList.appendChild(ul);
        }

        function renderShareLinks(isPrivate) {
            shareLinkList.textContent = '';
            const shared = selectedFiles.filter(i => i.shareUrl);
            if (!isPrivate || shared.length === 0) {
                shareLinksArea.style.display = 'none';
                return;
            }
            shareLinksArea.style.display = 'block';
            shared.forEach(item => {
                const wrap = document.createElement('div');
                wrap.className = 'mb-2';

                const label = document.createElement('div');
                label.className = 'text-muted small text-truncate';
                label.textContent = item.file.name;

                const group = document.createElement('div');
                group.className = 'input-group';

                const input = document.createElement('input');
                input.type = 'text';
                input.className = 'form-control';
                input.readOnly = true;
                input.value = item.shareUrl;

                const btn = document.createElement('button');
                btn.type = 'button';
                btn.className = 'btn btn-outline-primary';
                btn.textContent = '复制';
                btn.addEventListener('click', () => copyLink(input));

                group.append(input, btn);
                wrap.append(label, group);
                shareLinkList.appendChild(wrap);
            });
        }
```

> **标题文案一致性说明**：设计 §3.4 的表格要求全失败时为「上传失败」，而 §3.4 的代码片段在 `successCount === 0` 时会退化成「0 个成功，K 个失败」。此处按表格实现（信息更明确），`successCount > 0` 的部分失败仍用「M 个成功，K 个失败」。

- [ ] **Step 7: 重写 `resetUpload()`、把 `copyShareLink()` 拆成 `copyLink(input)` + `copyAllLinks()`**

把现有 `function resetUpload() { ... }` 与 `function copyShareLink() { ... }`（现有第 291–300 行）整段替换为：

```javascript
        function resetUpload() {
            selectedFiles = [];
            renderSelection();
            fileInput.value = '';      // 允许重新选择同一批文件
            uploadBtn.style.display = 'block';
            uploadBtn.textContent = '📤 开始上传';
            uploadBtn.disabled = true;
            progressBar.style.display = 'none';
            setProgress(0);
            resultCard.style.display = 'none';
            document.getElementById('privateSwitch').checked = false;
        }

        // 沿用既有复制方式：局域网 HTTP（非安全上下文）下 navigator.clipboard 不可用
        function copyLink(input) {
            input.select();
            document.execCommand('copy');
            alert('链接已复制到剪贴板！');
        }

        function copyAllLinks() {
            const links = selectedFiles.filter(i => i.shareUrl).map(i => i.shareUrl).join('\n');
            if (!links) return;
            const helper = document.createElement('textarea');   // textarea 才能容纳多行链接
            helper.value = links;
            document.body.appendChild(helper);
            copyLink(helper);
            document.body.removeChild(helper);
        }
```

> 旧函数 `clearFile()`、`selectFile()`、`showResult()`、`copyShareLink()` 到此全部消失，脚本里不应再出现这些名字（Task 6 的测试类会做静态断言）。「继续上传」按钮的 `onclick="resetUpload()"` 保持不变。

- [ ] **Step 8: 结果区改成分条链接 + 失败汇总**

把现有结果卡的 `#shareLinkArea` 块（现有第 131–137 行）：

```html
                        <div id="shareLinkArea" style="display: none;">
                            <p class="text-muted">私密分享链接（仅知道此链接的人可访问）：</p>
                            <div class="input-group">
                                <input type="text" class="form-control" id="shareLinkInput" readonly>
                                <button class="btn btn-outline-primary" onclick="copyShareLink()">复制</button>
                            </div>
                        </div>
```

替换为：

```html
                        <!-- 失败项汇总（文件名 + 原因），由 renderFailures() 填充 -->
                        <div id="failureList" class="mt-3"></div>

                        <!-- 私密分享链接：逐条「文件名 + 链接 + 复制」+「复制全部链接」 -->
                        <div id="shareLinksArea" style="display: none;">
                            <p class="text-muted">私密分享链接（仅知道此链接的人可访问）：</p>
                            <div id="shareLinkList" class="text-start"></div>
                            <button class="btn btn-sm btn-outline-primary mt-1" id="copyAllLinksBtn"
                                    onclick="copyAllLinks()">复制全部链接</button>
                        </div>
```

并在手机端媒体查询 `@media (max-width: 768px)` 块内追加两行（选中列表在窄屏下的密度）：

```css
            .list-group-item { padding: 0.5rem 0.75rem; font-size: 0.9rem; }
            .remove-file-btn { padding: 0.1rem 0.4rem; font-size: 0.75rem; }
```

- [ ] **Step 9: 静态自检并提交**

```bash
# 1) 旧标识符必须全部消失（期望：无输出）
grep -nE "fileInfo|fileName|fileSize|selectedFile[^s]|shareLinkArea|shareLinkInput|copyShareLink|showResult\(|clearFile\(|selectFile\(|uploadFile\(" \
  src/main/resources/templates/upload.html

# 2) iOS 回归约束必须仍然满足（期望：只有 .upload-input 与 multiple 的匹配）
grep -nE "upload-input|multiple|pointer-events|fileInput\.click|addEventListener\('click'" \
  src/main/resources/templates/upload.html

# 3) 既有 iOS 回归测试必须仍然通过（4 个测试）
mvn -Dtest=UploadPageTemplateTest test

git add src/main/resources/templates/upload.html
git commit -m "feat(upload): support multi-file selection with per-file status"
```

> 第 1 条若命中 `selectedFiles` 属正常（新状态数组），正则用 `selectedFile[^s]` 排除；命中其他任何名字都说明替换不完整。

### Task 5: `index.html` 多选批量下载（tasks.md 3.1–3.4）

**Files:**
- Modify: `src/main/resources/templates/index.html`

- [ ] **Step 1: 在文件列表块顶部插入批量下载工具条（唯一 `<form>`，只包住控件）**

在 `<div th:unless="${#lists.isEmpty(files)}">` 之后、`<!-- 手机端：卡片式文件列表 -->` 之前（现有第 83–84 行之间）插入：

```html
                    <!-- 批量下载工具条：唯一表单，只包住控件本身（严禁把表单扩展到包住文件列表，
                         否则 .preview-btn / .delete-btn 没有 type 属性会变成提交按钮） -->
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
```

> `#selectAllCheckbox` **故意不写 `name`**（否则会被当作 `ids` 提交）；`#batchDownloadBtn` 必须 `type="submit"` 且初始 `disabled`。

- [ ] **Step 2: 手机端卡片加行内复选框（无 `id`，用 `form` 属性关联）**

把现有手机端卡片里的文件名行（现有第 88 行）：

```html
                                <div class="file-name">📄 <span th:text="${file.originalName}">filename</span></div>
```

改为：

```html
                                <div class="file-name">
                                    <div class="form-check form-check-inline me-1 mb-0">
                                        <input class="form-check-input batch-select" type="checkbox" name="ids"
                                               form="batchDownloadForm" th:value="${file.id}"
                                               th:aria-label="'选择 ' + ${file.originalName}">
                                    </div>
                                    📄 <span th:text="${file.originalName}">filename</span>
                                </div>
```

- [ ] **Step 3: 桌面端表格行加复选框**

把桌面表格第一个 `<td>` 的开头：

```html
                                    <td>
                                        <span class="file-icon">📄</span>
```

改为：

```html
                                    <td>
                                        <input class="form-check-input batch-select me-2" type="checkbox" name="ids"
                                               form="batchDownloadForm" th:value="${file.id}"
                                               th:aria-label="'选择 ' + ${file.originalName}">
                                        <span class="file-icon">📄</span>
```

> 两处行内复选框都**不带 `id`**（两套布局各渲染一次，重复 id 会破坏 `label for` 与选择器语义），单文件下载 `<a th:href="@{'/api/files/' + ${file.id}}">` 保持不动。

- [ ] **Step 4: 在既有 `<script>` 末尾追加批量下载 JS**

插入位置：`function escapeHtml(unsafe) {` 之前（既有脚本的最后一个函数之前）。

```javascript
        // ===== 批量下载：全选、计数与提交守卫 =====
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

        /** 同一文件在两套布局里的复选框保持同步，避免计数与提交集合不一致。 */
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

        // 文档级委托，而不是监听 batchForm：行内复选框虽然用 form="batchDownloadForm"
        // 关联到表单，但它们位于表单的 DOM 之外（表格 / 卡片内），
        // change 事件沿 DOM 树冒泡不会经过 <form>，绑在 form 上收不到。
        document.addEventListener('change', (e) => {
            if (!e.target.classList || !e.target.classList.contains('batch-select')) return;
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
            downloadBtn.disabled = true;                     // 防重复提交
            setTimeout(() => refreshSelection(), 1000);       // 页面不导航，稍后恢复可用
        });

        document.addEventListener('DOMContentLoaded', refreshSelection);
```

> **与设计 §4.2 的一处偏离（有意修正）**：设计把 `change` 监听绑在 `batchForm` 上。由于复选框用 `form` 属性关联、DOM 上位于表单之外，该监听永远不会被触发（计数与按钮状态不更新）。这里改为文档级事件委托，其余逻辑（`visibleCheckboxes` / `syncCounterpart` / `refreshSelection` / `submit` 守卫）与设计逐字一致。

- [ ] **Step 5: 静态自检并提交**

```bash
# 表单区间内不得出现 .preview-btn / .delete-btn（没有 type 属性的按钮会变成提交按钮）
awk '/<form id="batchDownloadForm"/,/<\/form>/' src/main/resources/templates/index.html \
  | grep -nE "preview-btn|delete-btn"              # 期望：无输出

# 行内复选框不得带 id；全选复选框不得带 name
grep -nE 'class="[^"]*batch-select[^"]*"[^>]*id=' src/main/resources/templates/index.html   # 期望：无输出
grep -nE 'id="selectAllCheckbox"[^>]*name='          src/main/resources/templates/index.html   # 期望：无输出

# 单文件下载链接仍在
grep -c "api/files/' + \${file.id}" src/main/resources/templates/index.html   # 期望：2（两套布局各一）

git add src/main/resources/templates/index.html
git commit -m "feat(home): add multi-select batch download to home page"
```

> 模板级回归测试（`IndexPageTemplateTest`）由 Task 7 创建，运行与断言的衔接在 Task 7/8；本步只做静态自检，页面渲染效果在 Task 9 端到端验证。

### Task 6: 扩展 `UploadPageTemplateTest`（tasks.md 4.1）

**Files:**
- Modify: `src/test/java/com/filetransfer/controller/UploadPageTemplateTest.java`

在既有类的末尾（最后一个 `}` 之前）追加辅助方法与 6 个测试方法；类上已存在 `private static final String TEMPLATE`、`contains(String regex)`、`cssRule(String)`，均直接复用。

- [ ] **Step 1: 追加字面量辅助方法与多选相关测试**

```java
    private static boolean containsLiteral(String literal) {
        return TEMPLATE.contains(literal);
    }

    @Test
    @DisplayName("#fileInput 应允许一次选择多个文件")
    void fileInputShouldAllowMultipleSelection() {
        Matcher tagMatcher = Pattern.compile("<input[^>]*id=\"fileInput\"[^>]*>", Pattern.DOTALL).matcher(TEMPLATE);
        assertTrue(tagMatcher.find(), "未找到 <input id=\"fileInput\"> 元素");
        assertTrue(tagMatcher.group().contains("multiple"),
                "#fileInput 需要 multiple 才能多选；除此之外 iOS 相关结构不应改动");
    }

    @Test
    @DisplayName("已选文件列表必须位于 .upload-area 之外")
    void selectionListMustBeOutsideUploadArea() {
        int areaStart = TEMPLATE.indexOf("<div class=\"upload-area\" id=\"uploadArea\">");
        assertTrue(areaStart >= 0, "未找到 #uploadArea");
        int ctaEnd = TEMPLATE.indexOf("</button>", areaStart);
        int areaEnd = TEMPLATE.indexOf("</div>", ctaEnd);      // .upload-area 的结束标签
        int selectionCard = TEMPLATE.indexOf("id=\"selectionCard\"");
        assertTrue(selectionCard > 0, "未找到 #selectionCard");
        assertTrue(selectionCard > areaEnd,
                "#selectionCard 必须在 .upload-area 之外：放在覆盖层内会被 input 吃掉点击（iOS 上等于二次激活）");

        assertTrue(containsLiteral("id=\"selectionSummary\""), "缺少 #selectionSummary（数量 + 合计大小）");
        assertTrue(containsLiteral("id=\"selectedFileList\""), "缺少 #selectedFileList");
        assertTrue(containsLiteral("id=\"clearSelectionBtn\""), "缺少 #clearSelectionBtn");
    }

    @Test
    @DisplayName("脚本不应再引用单文件时代的标识符")
    void scriptShouldNotReferenceSingleFileIdentifiers() {
        // 词边界写法：selectedFiles / selectedFileList / formatFileSize 都是新代码里的正常名字，不能被误伤
        String[] removed = {"\\bfileInfo\\b", "\\bfileName\\b", "\\bfileSize\\b", "\\bselectedFile\\b",
                "\\bshareLinkArea\\b", "\\bshareLinkInput\\b", "\\bcopyShareLink\\b",
                "showResult\\(", "clearFile\\(", "selectFile\\(", "uploadFile\\("};
        for (String name : removed) {
            assertFalse(contains(name), "upload.html 仍引用已删除的标识符：" + name);
        }
    }

    @Test
    @DisplayName("批量上传函数、状态徽标与结果区元素应齐全")
    void batchUploadScriptShouldExist() {
        String[] functions = {"function applySelection(", "function renderSelection(", "function renderItem(",
                "function uploadAll(", "function uploadOne(", "function setProgress(", "function renderFailures(",
                "function renderShareLinks(", "function copyLink(", "function copyAllLinks(", "function resetUpload("};
        for (String fn : functions) {
            assertTrue(containsLiteral(fn), "缺少函数定义：" + fn);
        }
        assertTrue(containsLiteral("onclick=\"uploadAll()\""), "#uploadBtn 应调用 uploadAll()");
        String[] statusBadges = {"'pending'", "'uploading'", "'success'", "'error'",
                "text-bg-secondary", "text-bg-primary", "text-bg-success", "text-bg-danger"};
        for (String badge : statusBadges) {
            assertTrue(containsLiteral(badge), "缺少状态徽标映射：" + badge);
        }
        assertTrue(containsLiteral("id=\"failureList\""), "缺少 #failureList（失败项汇总）");
        assertTrue(containsLiteral("id=\"shareLinksArea\""), "缺少 #shareLinksArea");
        assertTrue(containsLiteral("id=\"shareLinkList\""), "缺少 #shareLinkList");
        assertTrue(containsLiteral("id=\"copyAllLinksBtn\""), "缺少 #copyAllLinksBtn");
    }

    @Test
    @DisplayName("不应使用 innerHTML 渲染文件名")
    void shouldNotUseInnerHtml() {
        // 用 \.innerHTML 而非裸词：Task 4 的实现里只有注释提到「禁止拼 innerHTML」
        assertFalse(contains("\\.innerHTML"),
                "upload.html 不应出现 .innerHTML：文件名不可信，必须用 createElement/textContent");
        assertTrue(containsLiteral("createElement("), "已选列表/结果区应通过 createElement 构造 DOM");
        assertTrue(containsLiteral("textContent"), "文件名必须用 textContent 写入");
    }

    @Test
    @DisplayName("上传过程中应禁用文件选择器与私密开关")
    void shouldDisableInputsWhileUploading() {
        assertTrue(contains("fileInput\\.disabled\\s*=\\s*true"), "上传中应禁用 #fileInput（而非脚本拦截 click）");
        assertTrue(contains("'privateSwitch'\\)\\.disabled\\s*=\\s*true"),
                "上传中应禁用 #privateSwitch：整批共享选择时的开关快照");
    }
```

- [ ] **Step 2: 运行并提交（期望：4 个既有 + 6 个新增 = 10 个测试全绿）**

```bash
mvn -Dtest=UploadPageTemplateTest test
git add src/test/java/com/filetransfer/controller/UploadPageTemplateTest.java
git commit -m "test(upload): cover multi-select markup and script invariants"
```

### Task 7: 新增 `IndexPageTemplateTest`（tasks.md 4.2，覆盖 4.5 中的 `IndexPageTemplateTest`）

**Files:**
- Create: `src/test/java/com/filetransfer/controller/IndexPageTemplateTest.java`

- [ ] **Step 1: 创建测试类（类头 + 辅助方法 + 前 3 个测试）**

```java
package com.filetransfer.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * index.html 批量下载的模板约束测试（change: multi-file-upload-download，设计 §4.3）。
 *
 * <p>最关键的回归红线：批量下载的 {@code <form>} 只能包住工具条控件。桌面表格与手机卡片里的
 * 「预览」「删除」按钮没有 {@code type} 属性，一旦落入表单内就会变成提交按钮，
 * 点击预览/删除会顺带提交 ids 查询串并触发一次下载。</p>
 */
@DisplayName("index.html 批量下载结构约束")
class IndexPageTemplateTest {

    private static final String TEMPLATE = readTemplate();

    private static String readTemplate() {
        try (var in = new ClassPathResource("templates/index.html").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String formBlock() {
        int start = TEMPLATE.indexOf("<form id=\"batchDownloadForm\"");
        assertTrue(start >= 0, "未找到 #batchDownloadForm");
        int end = TEMPLATE.indexOf("</form>", start);
        assertTrue(end > start, "#batchDownloadForm 未正确闭合");
        return TEMPLATE.substring(start, end);
    }

    /** 返回所有匹配标签的规范化文本（属性间空白压成单空格，便于做包含断言）。 */
    private static List<String> tags(String regex) {
        List<String> result = new ArrayList<>();
        Matcher matcher = Pattern.compile(regex, Pattern.DOTALL).matcher(TEMPLATE);
        while (matcher.find()) {
            result.add(matcher.group().replaceAll("\\s+", " "));
        }
        return result;
    }

    private static boolean containsLiteral(String literal) {
        return TEMPLATE.contains(literal);
    }

    private static int countOccurrences(String literal) {
        return TEMPLATE.split(Pattern.quote(literal), -1).length - 1;
    }

    @Test
    @DisplayName("表单只包住工具条，且不包含文件列表里的按钮")
    void formShouldWrapOnlyToolbar() {
        String form = formBlock();
        assertTrue(form.contains("action=\"/api/files/download-zip\""), "表单应提交到批量下载端点");
        assertTrue(form.contains("method=\"get\""), "批量下载必须是 GET：可用浏览器原生下载，不依赖 JS");
        assertTrue(form.contains("id=\"selectionCount\""), "工具条应包含 #selectionCount（refreshSelection 依赖它）");
        assertFalse(form.contains("preview-btn"), "表单内不得出现 .preview-btn：没有 type 属性会变成提交按钮");
        assertFalse(form.contains("delete-btn"), "表单内不得出现 .delete-btn：没有 type 属性会变成提交按钮");
        assertFalse(form.contains("th:each"), "表单不得扩展到包住文件列表（不应出现 th:each）");
    }

    @Test
    @DisplayName("行内复选框：两套布局各一处、用 form 关联、无 id")
    void rowCheckboxesShouldBeFormAssociatedWithoutId() {
        List<String> checkboxes = tags("<input[^>]*class=\"form-check-input batch-select[^\"]*\"[^>]*>");
        assertEquals(2, checkboxes.size(), "应只有两处行内复选框（手机卡片 + 桌面表格）");
        for (String tag : checkboxes) {
            assertTrue(tag.contains("form=\"batchDownloadForm\""), "行内复选框必须用 form 属性关联到工具条表单：" + tag);
            assertTrue(tag.contains("name=\"ids\""), "行内复选框必须以 ids 作为参数名：" + tag);
            assertTrue(tag.contains("th:value=\"${file.id}\""), "行内复选框的值必须是文件 id：" + tag);
            assertFalse(tag.contains("id="), "行内复选框不得带 id（两套布局各渲染一次会产生重复 id）：" + tag);
        }
    }

    @Test
    @DisplayName("全选复选框：无 name、初始未选中")
    void selectAllCheckboxShouldHaveNoName() {
        List<String> found = tags("<input[^>]*id=\"selectAllCheckbox\"[^>]*>");
        assertEquals(1, found.size(), "应只有一个全选复选框");
        String tag = found.get(0);
        assertTrue(tag.contains("type=\"checkbox\""), "全选控件应是复选框：" + tag);
        assertFalse(tag.contains("name="), "全选复选框不得带 name，否则它的值会被当作 ids 提交：" + tag);
        assertFalse(tag.contains("checked"), "全选复选框初始应未选中：" + tag);
    }
```

- [ ] **Step 2: 继续写后 3 个测试并收尾（紧接 Step 1 的最后一个 `}` 之后追加）**

```java
    @Test
    @DisplayName("批量下载按钮：type=submit 且初始 disabled")
    void downloadButtonShouldBeSubmitAndInitiallyDisabled() {
        List<String> buttons = tags("<button[^>]*id=\"batchDownloadBtn\"[^>]*>");
        assertEquals(1, buttons.size(), "应只有一个批量下载按钮");
        String button = buttons.get(0);
        assertTrue(button.contains("type=\"submit\""), "批量下载按钮必须是提交按钮：" + button);
        assertTrue(button.contains("disabled"), "无选择时按钮必须禁用（不发起请求）：" + button);
    }

    @Test
    @DisplayName("单文件下载链接仍保留（两套布局各一处）")
    void singleFileDownloadLinkShouldRemain() {
        assertEquals(2, countOccurrences("'/api/files/' + ${file.id}"),
                "单文件下载链接不应被批量下载取代（手机卡片 + 桌面表格各一处）");
    }

    @Test
    @DisplayName("脚本：可见布局判定、文档级 change 委托与提交守卫")
    void scriptShouldGuardSubmitAndDelegateChange() {
        assertTrue(containsLiteral("document.querySelectorAll('.batch-select')"),
                "脚本应通过 .batch-select 收集复选框");
        assertTrue(containsLiteral("function visibleCheckboxes()"), "应存在 visibleCheckboxes()：全选只作用于可见布局");
        assertTrue(containsLiteral("function syncCounterpart(cb)"), "应存在 syncCounterpart()：两套布局保持一致");
        assertTrue(containsLiteral("function refreshSelection()"), "应存在 refreshSelection()：计数 + 按钮可用性");
        assertTrue(containsLiteral("document.addEventListener('change'"),
                "change 必须用文档级委托：行内复选框在表单 DOM 之外，绑在表单上收不到事件");
        assertFalse(containsLiteral("batchForm.addEventListener('change'"),
                "不得把 change 绑在 <form> 上（设计 §4.2 的这处写法收不到行内复选框事件）");
        assertTrue(containsLiteral("batchForm.addEventListener('submit'"), "提交守卫应绑在表单上");
        assertTrue(containsLiteral("e.preventDefault()"), "无选择时必须阻止提交");
        assertTrue(containsLiteral("downloadBtn.disabled = true"), "提交后应临时禁用按钮，防止重复提交");
    }
}
```

> 该测试类与 `UploadPageTemplateTest` 同思路：直接读 classpath 模板文本做静态断言，不启动 Spring 上下文（毫秒级）。`th:text` 渲染出的「一次最多 200 个」文案在 Task 9 端到端验证中确认。

- [ ] **Step 3: 运行并提交（期望：6 个测试全绿）**

```bash
mvn -Dtest=IndexPageTemplateTest test
git add src/test/java/com/filetransfer/controller/IndexPageTemplateTest.java
git commit -m "test(home): assert batch download form and checkbox structure"
```

### Task 8: 全量回归 `mvn test`（tasks.md 4.4）

**Files:**
- 无改动（只运行测试；若发现回归则回到对应 Task 修复）

- [ ] **Step 1: 确保没有残留的 dev 实例占用端口与 H2 文件**

```bash
pkill -f 'spring-boot:run' || true
sleep 2
ss -ltnp 2>/dev/null | grep -E ':8080|:8081' || echo "端口空闲"
```

- [ ] **Step 2: 运行全量测试**

```bash
mvn test 2>&1 | tail -40
```

期望：

- `BUILD SUCCESS`，无失败、无错误、无跳过（`Tests run: N, Failures: 0, Errors: 0, Skipped: 0`）。
- 新增测试类均被执行：`ZipArchiveServiceTest`、`FileServiceTest`、`FileControllerTest`、`IndexPageTemplateTest`，以及扩充后的 `UploadPageTemplateTest`。
- 既有测试（`PreviewServiceTest`、`FileServiceUploadTest`、`HomeControllerTest`、其余模板测试）不回归。

- [ ] **Step 3: 记录结果**

若全绿：本 Task 无文件改动，不产生提交；把 tasks.md `4.4` 记入待勾选清单（Task 11 统一回填）。
若有失败：按失败信息回到对应 Task 修复，修复后重跑 `mvn test`，并按该 Task 的提交信息补一次提交（不得静默跳过）。

### Task 9: 本地端到端验证（tasks.md 5.1）

**Files:**
- 无源码改动（只运行验证脚本；发现问题回到对应 Task 修复）

- [ ] **Step 1: 启动应用并冒烟**

```bash
pkill -f 'spring-boot:run' || true; sleep 2
mvn -q -DskipTests spring-boot:run > /tmp/ft-app.log 2>&1 &
sleep 25
curl -s -o /dev/null -w 'home=%{http_code} ' http://localhost:8080/
curl -s -o /dev/null -w 'upload=%{http_code}\n' http://localhost:8080/upload
curl -s http://localhost:8080/ | grep -o '（一次最多 200 个）' | head -1
```

期望：`home=200 upload=200`，且 `maxFiles` 文案渲染为「（一次最多 200 个）」（确认为 Task 3 的 `@Value` + `th:text` 已生效）。
若启动失败先看 `/tmp/ft-app.log` 尾部；不要带着失败继续后面的步骤。

- [ ] **Step 2: 逐项文件上传（把浏览器的串行循环用 curl 复刻）**

```bash
mkdir -p /tmp/ft-e2e && cd /tmp/ft-e2e
printf 'alpha' > a1.bin; printf 'beta' > b2.bin; printf 'gamma' > c3.bin
printf 'dup-one' > dup.bin
: > ids-small.txt
for f in a1.bin b2.bin c3.bin dup.bin; do
  curl -s -F "file=@$f" -F "private=false" http://localhost:8080/api/files/upload \
    | python3 -c 'import sys,json; d=json.load(sys.stdin); assert d["success"] is True, d; print(d["id"])' >> ids-small.txt
done
printf 'dup-two' > dup.bin                  # 同名文件第二次上传：用于验证归档内条目不覆盖
curl -s -F "file=@dup.bin" -F "private=false" http://localhost:8080/api/files/upload \
  | python3 -c 'import sys,json; d=json.load(sys.stdin); assert d["success"] is True, d; print(d["id"])' >> ids-small.txt
sort -u ids-small.txt | wc -l          # 期望：5（5 次上传 5 个不同 id）
curl -s -F "file=@a1.bin" -F "private=true" http://localhost:8080/api/files/upload \
  | python3 -c 'import sys,json; print(json.load(sys.stdin)["id"])' > id-private.txt
```

随后确认列表与可见性：

```bash
curl -s http://localhost:8080/ | grep -c 'a1.bin'        # 期望：≥1（桌面表格/移动卡片各一处）
curl -s http://localhost:8080/ | grep -c 'id="batchDownloadForm"'   # 期望：1（工具条已渲染）
curl -s http://localhost:8080/ | grep -c 'id="selectAllCheckbox"'   # 期望：1
```

> 真实的「相册多选 + 串行上传 + 逐项状态」由 Task 10（视口/UA 仿真）与 Task 11（实机）覆盖；这里验证的是接口契约与页面渲染。

- [ ] **Step 3: 小批量下载（顺序、重名、私密隔离的基础确认）**

```bash
cd /tmp/ft-e2e
ID1=$(sed -n 1p ids-small.txt); ID2=$(sed -n 2p ids-small.txt); ID3=$(sed -n 3p ids-small.txt)
curl -s -D headers-small.txt -o small.zip "http://localhost:8080/api/files/download-zip?ids=$ID1&ids=$ID2&ids=$ID3"
grep -iE 'HTTP/|content-type|content-disposition' headers-small.txt
grep -ci 'file-transfer-[0-9]\{14\}\.zip' headers-small.txt        # 期望：≥1（纯 ASCII 归档名）
python3 - <<'PY'
import zipfile
z = zipfile.ZipFile('/tmp/ft-e2e/small.zip')
names = z.namelist()
print('entries:', names)
assert names == ['a1.bin', 'b2.bin', 'c3.bin'], names   # 顺序 = 请求顺序
assert z.read('a1.bin') == b'alpha'
print('OK')
PY
# 重复 id 只归档一次
curl -s -o dup-id.zip "http://localhost:8080/api/files/download-zip?ids=$ID1&ids=$ID1"
python3 -c "import zipfile;print(zipfile.ZipFile('/tmp/ft-e2e/dup-id.zip').namelist())"   # 期望：['a1.bin']
```

- [ ] **Step 4: 重名条目 + 满额 200 文件实测（8.2KB 查询串场景）**

```bash
cd /tmp/ft-e2e
ID4=$(sed -n 4p ids-small.txt); ID5=$(sed -n 5p ids-small.txt)
curl -s -o dup-name.zip "http://localhost:8080/api/files/download-zip?ids=$ID4&ids=$ID5"
python3 -c "import zipfile;print(zipfile.ZipFile('/tmp/ft-e2e/dup-name.zip').namelist())"
# 期望：['dup.bin', 'dup(1).bin']（重名不覆盖，两次上传内容不同也可据此区分）

# 再上传 195 个 bulk 文件 → 公共文件总数 5 + 195 = 200
mkdir -p bulk
python3 - <<'PY'
for i in range(195):
    with open(f'/tmp/ft-e2e/bulk/f{i:03d}.bin', 'w') as fh:
        fh.write('x' * 1024)
PY
: > ids-bulk.txt
for f in bulk/*.bin; do
  curl -s -F "file=@$f" -F "private=false" http://localhost:8080/api/files/upload \
    | python3 -c 'import sys,json; d=json.load(sys.stdin); assert d["success"] is True, d; print(d["id"])' >> ids-bulk.txt
done
wc -l < ids-bulk.txt                       # 期望：195
cat ids-small.txt ids-bulk.txt > ids-all.txt
wc -l < ids-all.txt                        # 期望：200
```

```bash
cd /tmp/ft-e2e
QS=$(python3 -c "print('&'.join('ids='+i for i in open('/tmp/ft-e2e/ids-all.txt').read().split()))")
echo "query string bytes: ${#QS}"          # 期望：约 7800~8000（即 tasks.md 里 8.2KB 量级）
curl -s -D headers-all.txt -o all.zip "http://localhost:8080/api/files/download-zip?$QS"
head -1 headers-all.txt                    # 期望：HTTP/1.1 200
grep -i 'content-type\|content-disposition\|cache-control\|x-content-type-options' headers-all.txt | head -4
python3 - <<'PY'
import re
import zipfile
z = zipfile.ZipFile('/tmp/ft-e2e/all.zip')
names = z.namelist()
print('entries:', len(names))
assert len(names) == 200, len(names)
assert z.testzip() is None, 'ZIP CRC 校验失败'
assert all('/' not in n and '\\' not in n and not n.startswith('.') for n in names), '存在路径穿越型条目名'
header = open('/tmp/ft-e2e/headers-all.txt', encoding='utf-8', errors='replace').read()
assert re.search(r'file-transfer-\d{14}\.zip', header), header
print('OK: 200 entries, single archive, ascii name')
PY
```

> 这是 tasks.md 5.1 的硬指标：200 个 UUID 的查询串（≈8KB）必须能真正走通，说明 `server.max-http-request-header-size: 64KB`（Task 3）已生效；若这里返回 431/400，说明配置未生效，回到 Task 3。

- [ ] **Step 5: 错误路径、413、单文件下载回归与收尾**

```bash
cd /tmp/ft-e2e
# (a) 空 ids：浏览器原生导航（Accept 带 text/html）→ 可读中文页 + 返回链接
curl -s -H 'Accept: text/html,application/xhtml+xml' -o err-empty.html \
  -w '%{http_code} %{content_type}\n' 'http://localhost:8080/api/files/download-zip'
grep -o '未选择任何文件\|← 返回文件列表' err-empty.html        # 期望：两行都命中

# (b) 同一路径脚本调用（Accept: application/json）→ JSON
curl -s -H 'Accept: application/json' -w '\n%{http_code}\n' 'http://localhost:8080/api/files/download-zip'
# 期望：{"error":"Bad Request","message":"No file selected"} 与 400

# (c) 超过上限：200 + 1 = 201 个 id
curl -s -F "file=@bulk/f000.bin" -F "private=false" http://localhost:8080/api/files/upload \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)["id"])' > id-201.txt
QS200=$(python3 -c "print('&'.join('ids='+i for i in open('/tmp/ft-e2e/ids-all.txt').read().split()))")
curl -s -H 'Accept: text/html' -o err-toomany.html -w '%{http_code}\n' \
  "http://localhost:8080/api/files/download-zip?$QS200&ids=$(cat id-201.txt)"
grep -o '一次最多下载 200 个文件' err-toomany.html             # 期望：命中（400）

# (d) 未知 id → 404
curl -s -H 'Accept: application/json' -w '\n%{http_code}\n' \
  'http://localhost:8080/api/files/download-zip?ids=00000000-0000-0000-0000-000000000000'

# (e) 私密文件 → 404（不得出现在公共归档里）
curl -s -H 'Accept: application/json' -w '\n%{http_code}\n' \
  "http://localhost:8080/api/files/download-zip?ids=$(cat id-private.txt)"

# (f) 勾选后文件被删除（模拟竞态）→ 404，且 HTML 提示页可返回
DEL=$(sed -n 1p ids-small.txt)
curl -s -o /dev/null -X DELETE "http://localhost:8080/api/files/$DEL"
curl -s -H 'Accept: text/html' -o err-deleted.html -w '%{http_code}\n' \
  "http://localhost:8080/api/files/download-zip?ids=$DEL&ids=$(sed -n 2p ids-small.txt)"
grep -o '所选文件不存在或已被删除' err-deleted.html

# (g) 上传页静态检查（多选入口 + 批量脚本已注入）
curl -s http://localhost:8080/upload | grep -c 'id="fileInput"[^>]*multiple'    # 期望：1
curl -s http://localhost:8080/upload | grep -c 'function uploadAll('            # 期望：1
```

再验证上传超限（413）——**用独立数据库/上传目录的第二个实例**，避免 H2 文件锁冲突：

```bash
mkdir -p /tmp/ft-413
mvn -q -DskipTests spring-boot:run -Dspring-boot.run.arguments="--server.port=8081 \
  --spring.datasource.url=jdbc:h2:file:/tmp/ft-413/db --file.upload-dir=/tmp/ft-413/uploads \
  --bluetooth.enabled=false --usb.enabled=false \
  --spring.servlet.multipart.max-file-size=1KB --spring.servlet.multipart.max-request-size=1KB" \
  > /tmp/ft-app-413.log 2>&1 &
sleep 25
curl -s -o err-413.json -w '%{http_code}\n' -F "file=@/tmp/ft-e2e/a1.bin" -F "private=false" \
  http://localhost:8081/api/files/upload
cat err-413.json
# 期望：413，且 body 含 "文件超过服务端允许的最大大小（500MB）"（文案为固定值，见 Task 2 Step 3）
```

最后回归单文件下载并关闭实例：

```bash
ID2=$(sed -n 2p /tmp/ft-e2e/ids-small.txt)
curl -s -D /tmp/ft-e2e/headers-single.txt -o /tmp/ft-e2e/single.bin "http://localhost:8080/api/files/$ID2"
cmp /tmp/ft-e2e/single.bin /tmp/ft-e2e/b2.bin && echo "单文件下载内容一致"
grep -i 'content-disposition' /tmp/ft-e2e/headers-single.txt

pkill -f 'spring-boot:run' || true
sleep 2
```

- [ ] **Step 6: 记录结果**

- 全部符合期望：tasks.md `5.1` 记入待勾选清单（Task 11 统一回填），本 Task 无文件改动即无提交。
- 任一不符：先看 `/tmp/ft-app.log` 与 `/tmp/ft-app-413.log`，回到对应 Task 修复并重跑本 Task 的相关步骤；不得把失败记为通过。

### Task 10: 移动端视口 / UA 仿真复核（tasks.md 5.2）

**Files:**
- 无源码改动（只做浏览器仿真；截图存 `/tmp/ft-e2e/mobile/`，供 Task 11 回填时引用）

前置：重新启动 8080 实例（Task 9 结束时已关闭），并保留一个 1KB 限制的实例用于观察失败项：

```bash
mkdir -p /tmp/ft-e2e/mobile
mvn -q -DskipTests spring-boot:run > /tmp/ft-app.log 2>&1 &
sleep 25
curl -s -o /dev/null -w 'home=%{http_code}\n' http://localhost:8080/
```

Chrome DevTools → `Ctrl/Cmd+Shift+M` 设备仿真，逐个设备执行下面两组检查。

- [ ] **Step 1: 上传页（`/upload`）—— iPhone 12 Pro 390×844、Pixel 7 412×915**

每个设备都做：

1. 切到该设备预设（含移动 UA）。确认页面无横向滚动（`document.documentElement.scrollWidth === document.documentElement.clientWidth`）。
2. 点击上传区域一次：桌面仿真下弹出文件对话框（真机为相册/文件选择器）。**确认只弹一次**（若出现两次，说明 `pointer-events: none` 的覆盖层约束被破坏，回到 Task 4 检查）。
3. 一次选中 3 个文件（含一个中文名文件、一个小文件），确认「已选文件」卡片出现在上传区域**下方**、逐项可点「移除」，且：
   - 计数与合计大小随增删更新；
   - 「清空」按钮把列表清空并让上传按钮回到禁用态；
   - 点击卡片内的「移除」**不会**再次弹出文件选择器（这是 iOS 二次激活的代理指标）。
4. 点「开始上传」（观察串行行为）：每项状态依次 待上传 → 上传中 → 成功；底部进度条为**累计总字节**而非单文件百分比；上传中 `#fileInput` 与私密开关为禁用态。
5. 结果区：每个成功项一条分享链接，复制按钮与「复制全部链接」可用（仿真下可看 `navigator.clipboard` 是否报错）。
6. 点「继续上传」：列表、进度、结果区全部清空，随后可再次点击上传区域选新文件（能追加/重选）。
7. 失败项验证：临时把 `application.yml` 的 `max-file-size` 调成 `1KB` 重启（或在 8081 实例上验证），选一个 >1KB 的文件 → 该项显示 ❌ 且原因包含 `500MB`（服务端文案为固定值），其余文件仍继续上传成功。
8. 截图：`iphone-upload-selection.png`、`android-upload-results.png`。

- [ ] **Step 2: 首页（`/`）—— 两套布局与跨布局同步**

每个设备都做：

1. 窄视口（390/412）下确认**移动卡片布局**可见、桌面表格隐藏（`.d-none .d-lg-block` 生效），卡片上出现复选框与工具条计数。
2. 勾选 2 个文件 → 计数显示 2、「批量下载」按钮变为可用；取消勾选 → 回到禁用。
3. 点「全选」→ **只**勾选当前可见布局；再把视口拖宽到 ≥992px 切成桌面表格：之前勾选的文件在表格里也处于选中态（`syncCounterpart` 生效），计数不变。
4. 在桌面表格里取消一个 → 拉窄回手机布局，对应卡片复选框也取消（双向同步）。
5. 点「批量下载」：Chrome 下载栏出现**单个** `file-transfer-<14位时间戳>.zip`；Android/iOS 仿真下确认没有弹出新标签页或空白页（GET 表单原生下载）。
6. 勾选后先在另一个标签页删除其中一个文件，再点「批量下载」→ 得到「所选文件不存在或已被删除」提示页，点「← 返回文件列表」可回到首页。
7. 单文件下载链接与「预览」「删除」按钮仍各自独立工作（不会顺带触发下载）——这是 Task 5 表单区间约束的浏览器侧验证。
8. 截图：`iphone-home-cards.png`、`android-home-selectall.png`。

- [ ] **Step 3: 记录结果**

- 记录每个设备的结论（含截图文件名）到 Task 11 的回填清单。
- 仿真无法覆盖的部分（真机相册多选、iOS 下载管理器落盘位置、iPad 分屏宽度）必须明确留给 Task 11，不得用仿真结论替代。

### Task 11: 用户实机确认与回填（tasks.md 5.3）

**Files:**
- Modify: `openspec/changes/multi-file-upload-download/tasks.md`（勾选完成项）
- Modify: `docs/superpowers/plans/2026-10-10-multi-file-upload-download.md`（如执行中发现与计划不符之处，记到本文件末尾的「执行偏差记录」）

- [ ] **Step 1: 准备实机可访问的环境**

```bash
pkill -f 'spring-boot:run' || true; sleep 2
hostname -I                                  # 记下局域网 IP，例如 192.168.1.23
mvn -q -DskipTests spring-boot:run > /tmp/ft-app.log 2>&1 &
sleep 25
curl -s -o /dev/null -w 'local=%{http_code}\n' http://localhost:8080/
curl -s -o /dev/null -w 'lan=%{http_code}\n' "http://$(hostname -I | awk '{print $1}'):8080/"
```

确认手机/平板与电脑在同一网段，用局域网 IP 打开（保持 HTTP 即可：复制按钮走 `execCommand('copy')`，不依赖安全上下文）。

- [ ] **Step 2: 请用户按设备确认（结果填入下表）**

| 设备 / 浏览器 | 确认项 | 期望 | 结果 |
|---|---|---|---|
| Windows + Chrome | ① 上传页点一次上传区域只弹一次文件对话框；② 一次选中多个文件后逐项出现在已选列表；③ 点「移除」不会再次弹框；④ 逐项串行上传并显示累计进度；⑤ 勾选多个文件 → 单次下载得到一个 ZIP，Windows 资源管理器可解压且中文文件名正常 | 全部通过 | ✅（2026-10-10 用户实机确认） |
| Linux + Chrome | 同上；额外用 `unzip -l` 校验下载的 ZIP 条目数与文件名 | 全部通过 | ✅（2026-10-10 用户实机确认） |
| Android + Chrome | ① 文件管理器多选注入上传列表；② 上传页在窄屏可正常增删与上传；③ 首页卡片复选框勾选、全选、计数正确；④ 批量下载落到 Downloads 且可用解压 App 打开 | 全部通过 | ✅（2026-10-10 用户实机确认） |
| iPhone + Chrome | ① 照片/文件多选（相册多选按 system picker 行为注入）；② 上传页点击区域只激活一次；③ 已选列表与移除按钮可点；④ 首页卡片勾选与批量下载能触发下载（落盘位置记录在「文件」App 下载项） | 全部通过 | ✅（2026-10-10 用户实机确认；设备侧实际上传见下） |
| iPad + Chrome | ① 横屏可能是桌面表格布局：确认复选框、全选只作用于可见布局；② 旋转屏幕切换布局后勾选状态保持一致；③ 批量下载得到单个 ZIP | 全部通过 | ✅（2026-10-10 用户实机确认） |

> 实机确认期间设备侧的真实痕迹：21:04–21:05 有 49 个来自移动端的文件进入公共列表（`.livephoto.jpeg` / `.mov` / `.mp4` / `.jpeg` 等），即「相册多选 → 串行上传 → 出现在列表」在真机上成立；`/`（局域网 IP）与 `localhost` 均返回 200，说明同一网段访问正常。五台设备的逐项结论由用户确认「全部通过」（详细现象以用户实机操作为准，仿真结论未被用来替代之）。

记录方式：把上表最后一列改为 ✅/❌；❌ 需附一句现象描述（哪个设备、哪一步、期望 vs 实际、截图文件名）。

- [ ] **Step 3: 处理实机发现的差异**

- 与设计不一致且属实现缺陷：回到对应 Task 修复、重跑该 Task 的测试/验证、按该 Task 的提交信息提交，再回到本 Step 复验。
- 属于新增范围（例如用户希望 ZIP 内保留目录结构、需要上传取消按钮）：**不在本 change 内静默扩展**，记入下表「后续候选」，另开 change/热修处理。

- [ ] **Step 4: 回填 tasks.md 并提交**

```bash
pkill -f 'spring-boot:run' || true; sleep 2     # 收尾关闭所有实例
sed -n '1,80p' openspec/changes/multi-file-upload-download/tasks.md   # 逐项确认
git status --short
```

按实际结果把 `tasks.md` 的 1.1–1.6、2.1–2.6、3.1–3.4、4.1–4.5、5.1–5.3 逐条改成 `- [x]`（未通过或未执行的保持 `- [ ]` 并在本计划「执行偏差记录」里写明原因）。

```bash
git add openspec/changes/multi-file-upload-download/tasks.md \
        docs/superpowers/plans/2026-10-10-multi-file-upload-download.md
git commit -m "docs: complete multi-file upload/download tasks checklist"
```

> dirty-worktree 协议：`git status --short` 里若存在本 change 之外的文件，只 `git add` 上方列出的两个文件，并先向用户报告其余改动。

---

## 执行偏差记录（计划 vs 实际）

执行过程中若出现与计划不符之处，**追加**到本表，不要静默改写上面的 Task。

| Plan Task | 偏差 | 原因与处置 |
|---|---|---|
| Task 5 | 设计 §4.2 把 `change` 监听绑在 `batchDownloadForm` 上；实现改为 `document.addEventListener('change', …)`（文档级委托） | 行内复选框用 `form="batchDownloadForm"` 关联，但它们不在表单的 DOM 子树内，事件不会冒泡到 `<form>`；绑定在表单上则计数/按钮永远不更新。`IndexPageTemplateTest#scriptShouldGuardSubmitAndDelegateChange` 断言了正确写法并显式否定错误写法 |
| Task 2 / Task 9（B16 措辞） | tasks.md B16 期望前端文案「文件超过 500MB 上限」，服务端 413 JSON 实际返回「文件超过服务端允许的最大大小（500MB）」 | 设计 §3.3 要求「有 `body.message` 时覆盖」，因此客户端兜底文案只在响应体不可解析时出现；验证以「该项 ❌ 且含 500MB」为准，两种文案都算通过 |
| Task 1 / Task 2（归档名） | 设计 §6.1 出现过 `file-transfer-20261010-153000.zip`（带连字符 + 6 位时分秒），与 tasks.md 1.3 的 `file-transfer-<yyyyMMddHHmmss>.zip` 不一致 | 以 tasks.md / 设计正文为准，采用 **14 位无连字符** 时间戳；Task 9 用正则 `file-transfer-\d{14}\.zip` 校验归档名 |
| Task 9（413 实测） | 默认 500MB 上限下无法廉价构造超限文件，改用 1KB 上限的第二实例（端口 8081 + 独立 H2/上传目录） | 该实例与 8080 共享 `./data/file-meta` 会触发 H2 文件锁，因此显式覆盖 `spring.datasource.url` 与 `file.upload-dir`；413 文案是固定值，改小上限不会影响文案断言 |
| Task 1 | 计划 / 设计原文用 `zip.setUseZip64(Zip64Mode.AsNeeded)` | 本 JDK（Ubuntu OpenJDK 21.0.12）**不存在** `java.util.zip.Zip64Mode`，`ZipOutputStream` 也没有 `setUseZip64`（`javap -p` 全量签名 + `javac` 实测均确认；Oracle JDK 21 javadoc 方法表同样没有）。`Zip64Mode.AsNeeded` 实为 Apache Commons Compress 的命名（本项目无该依赖）。已删除该调用与 import：ZIP64 由 JDK 在 `csize/size ≥ 0xFFFFFFFF` 或偏移越界时自动写入（OpenJDK 21 `ZipOutputStream.writeCEN/writeLOC`：`ver 4.5 for zip64` + `ZIP64_EXTID`）。设计 §1.2 / §2.1 / §6.2 B12 与 tasks.md 1.1 已同步修正 |
| Task 1–11（执行顺序） | 计划按「先实现 → 后写测试」排列步骤（如 Task 1 Step 1–3 实现、Step 4–5 测试） | Comet `tdd_mode: tdd` 要求先写测试并观察失败：改为「写测试 → `mvn` 观察 RED（编译失败/断言失败）→ 最小实现 → GREEN」。文件集合与断言字面量完全按计划，未新增或删减测试用例 |
| Task 2（返回类型） | 计划 / 设计草图的 `public ResponseEntity<?> downloadZip(...)` 与内联 `return errorResponse(...)` | 由测试 `request().asyncStarted()` 暴露的缺陷：spring-webmvc 6.1.6 的 `StreamingResponseBodyReturnValueHandler.supportsReturnType` 只在**泛型可解析为 `StreamingResponseBody`**（`ResolvableType…getGeneric(0).resolve()`）时启用异步；`ResponseEntity<?>` 解析为 null → 落到消息转换器路径，`asyncStarted` 恒为 false。改为 `ResponseEntity<StreamingResponseBody>`，校验失败抛 `BatchDownloadException` 并由同控制器 `@ExceptionHandler` 复用 `errorResponse(...)` 生成双路径响应（对外状态码/报文不变，11 个单测全绿） |
| Task 2（Accept 获取） | 设计草图的 `@ExceptionHandler` 若用 `@RequestHeader` 取 `Accept` | `ExceptionHandlerExceptionResolver` 的默认参数解析器不含 `@RequestHeader`（只有 ServletRequest/ServletResponse、SessionAttribute、RequestAttribute、RedirectAttributes、Model、Principal 等），会因参数解析失败而放弃处理并原样抛异常；handler 改为注入 `HttpServletRequest` 并用 `request.getHeader(HttpHeaders.ACCEPT)` |
| Task 2（HTML 错误页编码） | 设计草图用 `contentType(MediaType.TEXT_HTML)` | 不带 `charset` 时容器按 ISO-8859-1 写出，中文错误文案乱码（`MockMvc` 的 `content().string()` 与真实浏览器都会受影响）；改为 `text/html;charset=UTF-8`，`contentTypeCompatibleWith(TEXT_HTML)` 断言仍成立 |
| Task 3 | 计划未定义测试（仅 `mvn -DskipTests compile`）；未为该任务新写单测 | 该任务是配置与 DI 接线（两个 YAML 键 + 构造器 `@Value` + 模型属性），属 TDD 的配置类例外；行为由 Task 2 的单测（`@TestPropertySource(file.batch-download.max-files=200)` + 200/201 边界）、Task 7 的 `${maxFiles}` 模板断言、Task 9 的 E2E（200 个 UUID 查询串实测，验证 `max-http-request-header-size: 64KB`）覆盖 |
| Task 4 / Task 6（TDD 顺序） | 计划顺序为先改模板（Task 4）再扩展模板测试（Task 6） | Comet `tdd_mode: tdd` 要求先观察失败：把 Task 6 的 6 个断言提前写入 `UploadPageTemplateTest` → 观察 RED（10 个测试 6 失败，4 个 iOS 回归通过）→ 实现 Task 4 → GREEN（10/10）。Task 6 因此只剩「运行并提交测试文件」，断言字面量与计划完全一致（未增删断言） |
| Task 4 Step 9（静态自检第 2 条） | 计划预期该 grep 只命中 `.upload-input` 与 `multiple` | 实现后还会命中 3 处新增的**非 file-input** click 监听（`#clearSelectionBtn`、列表项移除按钮、复制链接按钮）。它们都位于 `.upload-area` 之外且不调用 `fileInput.click()`，不构成 iOS 二次激活；iOS 约束由 `UploadPageTemplateTest` 的「无 `fileInput.click()`」「`#uploadArea` 无 click 监听」断言把守 |
| Task 5 / Task 7（TDD 顺序） | 计划顺序为先改模板（Task 5）后新建模板测试（Task 7） | 同 Task 4/6：先写 `IndexPageTemplateTest` → 观察 RED（6 个测试 5 失败，`singleFileDownloadLinkShouldRemain` 作为既有结构基线通过）→ 实现 Task 5 → GREEN（6/6）。Task 7 只剩「运行并提交测试文件」，断言字面量与计划一致（未增删断言） |
| Task 9 Step 5（413 用例） | 计划用 `a1.bin`（5 字节）对 1KB 上限实例触发 413 | `a1.bin` 小于 1KB 上限，实测返回 200（上传成功）；改用 2KB 文件（`big-2k.bin`）后得到 413 ✓ |
| Task 9 Step 5（413 响应体） | 计划期望 413 的 JSON body 含「文件超过服务端允许的最大大小（500MB）」 | 容器在 **multipart 解析阶段**抛 `MaxUploadSizeExceededException`，此时尚未匹配 handler，控制器内 `@ExceptionHandler` 不生效（`DefaultHandlerExceptionResolver` 返回 413 + `Content-Length: 0` + `Connection: close`）。用户可见结果仍满足设计 B16 的「该项 ❌ 且含 500MB」与 §2.5 的「其余继续」——前端兜底文案「文件超过 500MB 上限」；CDP 实测：`big-2k.bin` ❌（原因含 500MB）/ `tiny.bin` ✅。要让服务端 JSON 文案也生效需改用全局 `@ControllerAdvice`（§2.5 明确不采用），已记入「已知限制」 |
| Task 10（仿真方式） | 计划要求在 Chrome DevTools 手工切设备、手动点选并截图 | 环境无 playwright/selenium，改用 headless Chrome 的 CDP 脚本化复刻（`Emulation.setDeviceMetricsOverride` + `Page.setInterceptFileChooserDialog` + `DOM.setFileInputFiles` + `Browser.setDownloadBehavior` + `Page.captureScreenshot`），脚本 `/tmp/ft-e2e/cdp-check.cjs`，24/24 PASS；额外把「一次点击只激活一次文件选择器」（iOS 二次激活的代理指标）与「批量下载落盘单个 ZIP」做成可重复断言。截图见 `/tmp/ft-e2e/mobile/` |
| Task 10（发现并修复的缺陷） | Task 5 的 `refreshSelection()` 按「所有勾选的复选框」计数（计划/设计逐字如此） | 两套布局同步（`syncCounterpart`）后同一文件有 2 个勾选，勾选 2 个文件会显示「已选 4 个文件」。改为 `selectedValues()` 按 id 去重后计数并判定按钮可用性（提交守卫同步改用去重集合）。TDD：先加 `IndexPageTemplateTest#selectionCountShouldCountDistinctFiles`（RED：7 个测试 1 失败）→ 修复 → GREEN（7/7），并重跑 CDP 仿真 24/24 PASS |

## 已知限制与未覆盖项

1. **无「取消上传」按钮**：设计 §2.4 未要求；上传页在整批上传中禁用 `#fileInput` 与私密开关，但已开始的 XHR 不会被中断（刷新页面即可停止），需要取消能力属于后续 change。
2. **413 文案固定为 500MB**：即使运维把 `spring.servlet.multipart.max-file-size` 改小，服务端仍返回「（500MB）」；这是刻意让前端提示保持一致，改动上限时应同步改文案（Task 2 Step 3 的常量）。
3. **未实测极端体量**：ZIP64 由 JDK 的 `ZipOutputStream` 在条目大小/偏移 ≥ 4GB-1 时自动写入（无公开开关，仅 `-Djdk.util.zip.inhibitZip64=true` 可关闭），但本 change 未验证 200 × 500MB（>4GB）归档；实测覆盖到 200 个小文件。资源受限环境请自行压测并注意临时磁盘与响应超时配置。
4. **iOS 落盘**：iPhone/iPad 上 ZIP 由「文件」App 的下载项接收，本机解压需要第三方 App 或分享到电脑；本 change 不提供站内解压。
5. **两套布局的复选框是 DOM 复制**：新增/调整文件列表结构时要同时改「移动卡片复选框」「桌面表格复选框」「脚本的 `.batch-select` 选择器」三处；`IndexPageTemplateTest` 用「正好两处复选框」的数量断言 + 结构断言把这一约束固定下来。
6. **剪贴板**：沿用既有 `document.execCommand('copy')`（局域网 HTTP 非安全上下文下 `navigator.clipboard` 不可用）；若未来 Chrome 移除该 API，需要为 HTTPS 场景补 `navigator.clipboard` 分支。
7. **请求头上限**：`server.max-http-request-header-size: 64KB` 只解决请求头/请求行上限；200 个 UUID 的查询串约 8KB，已实测通过（Task 9 Step 4）。若将来把 `max-files` 调大，需要重新评估该值。
8. **413 响应体为空**：容器级 multipart 超限（单文件 > `max-file-size`）在解析阶段被 Tomcat 拒绝，控制器内 `@ExceptionHandler` 无法介入，响应为 `413` + `Content-Length: 0`（`Connection: close`）。前端用兜底文案「文件超过 500MB 上限」展示失败原因，满足设计 B16；若将来要求服务端 JSON 文案也到达客户端，需要新增（全局或按包的）`@ControllerAdvice`——设计 §2.5 有意把处理器限制在 `FileController` 内以缩小影响面，故本 change 不采用。
9. **批量下载超出上限时不做前端拦截**：工具条只展示「一次最多 N 个」提示，勾选超过 200 个仍会提交，由服务端返回 400 错误页（HTML 路径）。这是设计 §4 的刻意取舍（服务端为上限唯一事实源）。

## 代码审查记录（review_mode: standard，Comet review gate）

- 范围：`fab2efb..HEAD`（整 change），审查人：主会话内自审（本环境无后台 subagent 调度能力，按 Comet 允许的降级方式执行 `requesting-code-review` 清单）。
- 覆盖：安全（zip-slip、响应注入、私密文件隔离、响应头）、正确性（去重/上限/全无或全有/异步与流生命周期）、边界（空/空白/未知/私密/磁盘缺失/重名/中文名）、回归（单文件上传下载预览删除、iOS 覆盖层约束、DI 构造点）、测试充分性。

| 编号 | 级别 | 发现 | 处置 |
|---|---|---|---|
| F1 | Important（本次改动内） | `index.html` 的 `refreshSelection()` 按「所有勾选的复选框」计数，而 `syncCounterpart()` 会同步另一套布局 → 勾选 2 个文件显示「已选 4 个文件」，全选的计数与上限提示失真 | **已修复**（`8e12c08`）：新增 `selectedValues()` 按文件 id 去重，计数/按钮可用性/提交守卫均改用去重集合；先加静态回归断言（RED）再修复，CDP 仿真复跑 24/24 PASS |
| F2 | Minor（接受） | 容器级 multipart 超限（>500MB）由 Tomcat 在解析阶段拒绝，控制器内 `@ExceptionHandler` 不生效 → 413 响应体为空 | 接受并记入「已知限制 8」：用户可见文案由前端兜底「文件超过 500MB 上限」保证（设计 B16「该项 ❌ 且含 500MB」成立，CDP 实测）；服务端 JSON 文案需要全局 `@ControllerAdvice`，与设计 §2.5 的收窄影响面取舍冲突，留待需要时另议 |
| F3 | Important（**既有缺陷，非本次引入**） | `index.html` 预览模态把 `th:data-name="${file.originalName}"`（文件名）与 `data-type`（上传时客户端提供的 Content-Type）直接拼进 `body.innerHTML`（`alt`/`type` 属性位置）→ 同局域网任何设备上传特制文件名或 Content-Type 后，受害者点「预览」即执行脚本（存储型 XSS 面） | **不在本 change 内修复**：已用 `git show fab2efb:…` 确认该写法在基线就存在，且本次 diff 未触碰预览相关行（范围纪律，见 Task 11 Step 3）。修复属独立缺陷 → 列入下方「后续候选」并已在交付说明中报告用户；修法：这些位置改用 `textContent`/DOM 属性 API 或 `escapeHtml` |
| F4 | Info（接受） | 两个模板测试都是静态文本断言，无法覆盖 JS 运行时行为（`syncCounterpart`/`refreshSelection` 的逻辑只能靠文本存在性断言把守），F1 正是由此漏出 | 接受：本 change 用 headless Chrome + CDP 行为仿真补足（24/24 PASS，含一次点击只激活一次选择器、计数、跨布局同步、下载落盘）；若要长期回归，需要引入浏览器级测试依赖（另开 change） |

- 结论：**无 CRITICAL**；F1 已在进入 verify 前修复并复验；F2/F4 记录接受理由与影响范围；F3 为范围外既有缺陷，已明确记录与上报。

## 后续候选（不在本 change 内扩展）

1. **预览模态 XSS 加固**（F3）：`index.html` 预览用 `innerHTML` 拼接文件名 / Content-Type，建议另开 change 改为 DOM 属性或转义，并在上传侧对 `MultipartFile#getContentType` 做白名单。
2. **服务端 413 文案直达客户端**（F2）：如产品要求 413 响应体带中文 JSON，需要全局或按包的 `@ControllerAdvice`（会走出设计 §2.5 的收窄影响面取舍）。
3. **前端上限拦截**：当前超过 `max-files` 的勾选要等服务端 400 才提示（「已知限制 9」）；如需即时反馈可在 `refreshSelection()` 里按上限禁用按钮。
4. **浏览器级模板测试**（F4）：把 CDP 仿真脚本沉淀成可重复的自动化测试（需要引入 headless 浏览器依赖）。

## Task 9 / Task 10 自动化证据（本机实测）

执行环境：Ubuntu + OpenJDK 21.0.12 + Chrome 154（headless + CDP）+ Maven 3.8.7；主实例 `mvn -DskipTests spring-boot:run`（8080），413 用例使用第二个实例（8081，1KB 上限 + 独立 H2/上传目录）。

| 验证项 | 命令 / 脚本 | 结果 |
|---|---|---|
| 页面渲染与 `maxFiles` 文案 | `curl --noproxy '*' http://localhost:8080/` | `home=200 upload=200`；渲染「（一次最多 200 个）」，`#batchDownloadForm` 1 处 |
| 小批量下载（顺序/内容/去重） | `curl -D headers-small.txt -o small.zip '…?ids=ID1&ids=ID2&ids=ID3'` | 200；`file-transfer-20261010205129.zip`（14 位时间戳）；条目 `['a1.bin','b2.bin','c3.bin']` 与请求顺序一致；重复 id → `['a1.bin']` |
| 重名不覆盖 | `…?ids=ID4&ids=ID5`（同一文件名上传两次） | 条目 `['dup.bin','dup(1).bin']`，内容分别为 `dup-one` / `dup-two` |
| **200 文件硬指标** | 5 个已有 + 195 个 bulk 文件 → 查询串 **8199 字节** | HTTP/1.1 200；200 条目；`ZipFile.testzip() is None`；无路径穿越条目名；归档名 ASCII 14 位时间戳 |
| 错误双路径 | 空 ids / 201 ids / 未知 id / 私密 id / 已删除 id | 400 HTML（`text/html;charset=UTF-8`，含「未选择任何文件」「一次最多下载 200 个文件」）；400 JSON `{"message":"No file selected","error":"Bad Request"}`；404 JSON `{"message":"File not found","error":"Not Found"}`；已删除 → HTML「所选文件不存在或已被删除」 |
| 上传页静态检查 | `curl …/upload` | `id="fileInput" … multiple` = 1；`function uploadAll(` = 1 |
| 413 与失败隔离 | 8081（1KB 上限）上传 2KB 与 5 字节文件 | 413（响应体为空，见「已知限制 8」）；浏览器仿真下该文件 ❌（原因含 500MB）、另一个 ✅（1 成功 1 失败） |
| 单文件下载回归 | `curl -o single.bin …/api/files/$ID2` 后 `cmp b2.bin` | 内容一致；`Content-Disposition: attachment; filename*=UTF-8''b2.bin` |
| 全量回归 | `mvn test` | `Tests run: 129, Failures: 0, Errors: 0, Skipped: 0` → BUILD SUCCESS |
| 移动端仿真（iPhone 12 Pro 390×844 / Pixel 7 412×915） | `/tmp/ft-e2e/cdp-check.cjs`（headless Chrome + CDP） | 24/24 PASS：无横向滚动；一次点击只激活一次文件选择器；已选 3 项（含中文名）与合计大小；移除不再激活；清空复位；串行上传 3/3 成功 + 进度 100%；「继续上传」复位；首页计数按去重文件数、全选只作用于可见布局并跨布局同步、批量下载落盘单个 ASCII 归档名 ZIP（8 条目、含中文条目名）；勾选后文件被删除 → 可读错误页 |
| 截图 | `Page.captureScreenshot` | `/tmp/ft-e2e/mobile/{iphone,android}-upload-{selection,results}.png`、`iphone-home-cards.png`、`android-home-selectall.png` |

> 以上证据全部由本机自动化产生。真机（Windows / Linux / Android / iPhone / iPad 的 Chrome）确认仍由用户按 Task 11 执行，**不得用仿真结论替代**。

## 收尾

全部 Task 完成后：

1. `git log --oneline fab2efb..HEAD` 复核每个 Task 一次提交、提交信息与上表一致。
2. `git status --short` 应为干净（或只剩与本 change 无关的既有改动，需向用户报告）。
3. `openspec/changes/multi-file-upload-download/tasks.md` 已逐条回填（Task 11 Step 4 提交）。
4. 归档/进入下一阶段由用户明确发起（遵循 Comet / OpenSpec 工作流入口），**不要**在本计划执行过程中自行归档 change。

