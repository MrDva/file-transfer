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
