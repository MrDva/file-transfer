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
