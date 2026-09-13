package com.filetransfer.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mock;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.MockitoAnnotations;

import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.model.FileMeta;
import com.filetransfer.repository.FileMetaRepository;

class BluetoothReceiveWatcherTest {

    @Mock BluetoothConfig config;
    @Mock BluetoothService bluetoothService;
    @Mock FileService fileService;
    @Mock FileMetaRepository fileMetaRepository;

    @TempDir
    Path tempDir;

    BluetoothReceiveWatcher watcher;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        lenient().when(config.isEnabled()).thenReturn(true);
        lenient().when(config.isAutoReceive()).thenReturn(true);
        lenient().when(config.getPollInterval()).thenReturn(50L);
        lenient().when(config.getReceiveDir()).thenReturn(tempDir.toString());
        lenient().when(fileService.getUploadDir()).thenReturn(tempDir.resolve("uploads").toString());
        watcher = new BluetoothReceiveWatcher(config, bluetoothService, fileService, fileMetaRepository);
    }

    @Test @DisplayName("init skips when bluetooth disabled")
    void init_skipsWhenDisabled() {
        when(config.isEnabled()).thenReturn(false);
        watcher.init();
        assertFalse(watcher.isRunning());
    }

    @Test @DisplayName("init skips when auto-receive disabled")
    void init_skipsWhenAutoReceiveDisabled() {
        when(config.isAutoReceive()).thenReturn(false);
        watcher.init();
        assertFalse(watcher.isRunning());
    }

    @Test @DisplayName("init skips on Windows when adapter unavailable")
    void init_skipsOnWindowsWhenAdapterUnavailable() {
        when(config.isWindows()).thenReturn(true);
        when(bluetoothService.isAdapterAvailable()).thenReturn(false);
        watcher.init();
        assertFalse(watcher.isRunning());
    }

    @Test @DisplayName("init starts watcher on Windows when adapter available")
    void init_startsOnWindowsWhenAdapterAvailable() {
        when(config.isWindows()).thenReturn(true);
        when(bluetoothService.isAdapterAvailable()).thenReturn(true);
        watcher.init();
        assertTrue(watcher.isRunning());
        watcher.stopWatching();
    }

    @Test @DisplayName("startWatching creates receive directory if missing")
    void startWatching_createsReceiveDirIfMissing() throws IOException {
        Path missingDir = tempDir.resolve("missing-receive");
        when(config.getReceiveDir()).thenReturn(missingDir.toString());
        watcher.startWatching();
        assertTrue(Files.exists(missingDir));
        assertTrue(watcher.isRunning());
        watcher.stopWatching();
    }

    @Test @DisplayName("startWatching refuses to start when dir not writable")
    void startWatching_refusesWhenNotWritable() throws IOException {
        // setWritable(false) only works on POSIX systems; Windows uses ACLs
        org.junit.jupiter.api.Assumptions.assumeFalse(
            System.getProperty("os.name", "").toLowerCase().contains("win"),
            "Skipping on Windows: setWritable(false) is not supported"
        );
        Path readOnlyDir = tempDir.resolve("readonly");
        Files.createDirectories(readOnlyDir);
        readOnlyDir.toFile().setWritable(false);
        when(config.getReceiveDir()).thenReturn(readOnlyDir.toString());
        watcher.startWatching();
        assertFalse(watcher.isRunning());
    }

    @Test @DisplayName("startWatching is idempotent")
    void startWatching_isIdempotent() {
        watcher.startWatching();
        watcher.startWatching();
        assertTrue(watcher.isRunning());
        watcher.stopWatching();
    }

    @Test @DisplayName("stopWatching stops the watcher")
    void stopWatching_stopsWatcher() {
        watcher.startWatching();
        assertTrue(watcher.isRunning());
        watcher.stopWatching();
        assertFalse(watcher.isRunning());
    }

    @Test @DisplayName("new file in receive dir is moved to upload dir and metadata saved")
    void newFile_isProcessedAndSaved() throws Exception {
        when(fileMetaRepository.save(any(FileMeta.class)))
            .thenAnswer(inv -> inv.getArgument(0));

        watcher.startWatching();
        try {
            // Drop a file into the receive dir
            Path received = tempDir.resolve("photo.jpg");
            Files.write(received, new byte[]{1, 2, 3, 4});

            // Wait for the poll loop to pick it up
            Thread.sleep(300);

            // Verify the file was moved to upload dir
            Path uploadDir = tempDir.resolve("uploads");
            assertTrue(Files.exists(uploadDir));
            try (var stream = Files.list(uploadDir)) {
                assertTrue(stream.findAny().isPresent(), "upload dir should contain the moved file");
            }

            // Verify metadata was saved with BLUETOOTH source
            ArgumentCaptor<FileMeta> captor = ArgumentCaptor.forClass(FileMeta.class);
            verify(fileMetaRepository, timeout(1000)).save(captor.capture());
            FileMeta meta = captor.getValue();
            assertEquals("photo.jpg", meta.getOriginalName());
            assertEquals("BLUETOOTH", meta.getSource());
            assertEquals(4L, meta.getFileSize());
            assertEquals("image/jpeg", meta.getContentType());
        } finally {
            watcher.stopWatching();
        }
    }

    @Test @DisplayName("existing files are not re-processed on start")
    void existingFiles_areNotReprocessed() throws Exception {
        // Pre-create a file in the receive dir
        Path existing = tempDir.resolve("existing.txt");
        Files.write(existing, "hello".getBytes());

        watcher.startWatching();
        try {
            Thread.sleep(200);
            verify(fileMetaRepository, never()).save(any(FileMeta.class));
        } finally {
            watcher.stopWatching();
        }
    }
}