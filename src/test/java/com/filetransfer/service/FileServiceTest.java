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
