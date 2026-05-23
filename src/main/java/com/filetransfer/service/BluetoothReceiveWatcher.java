package com.filetransfer.service;

import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.model.FileMeta;
import com.filetransfer.repository.FileMetaRepository;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Component
public class BluetoothReceiveWatcher {

    private static final Logger log = LoggerFactory.getLogger(BluetoothReceiveWatcher.class);

    private final BluetoothConfig bluetoothConfig;
    private final FileService fileService;
    private final FileMetaRepository fileMetaRepository;

    private Thread watcherThread;
    private volatile boolean running = false;
    private Set<String> knownFiles = new HashSet<>();

    public BluetoothReceiveWatcher(BluetoothConfig bluetoothConfig,
                                   FileService fileService,
                                   FileMetaRepository fileMetaRepository) {
        this.bluetoothConfig = bluetoothConfig;
        this.fileService = fileService;
        this.fileMetaRepository = fileMetaRepository;
    }

    @PostConstruct
    public void init() {
        if (bluetoothConfig.isEnabled() && bluetoothConfig.isAutoReceive()) {
            startWatching();
        }
    }

    @PreDestroy
    public void destroy() {
        stopWatching();
    }

    /**
     * Start the receive directory watcher thread.
     */
    public synchronized void startWatching() {
        if (running) {
            return;
        }

        Path receiveDir = Paths.get(bluetoothConfig.getReceiveDir());
        if (!Files.exists(receiveDir)) {
            try {
                Files.createDirectories(receiveDir);
                log.info("Created Bluetooth receive directory: {}", receiveDir);
            } catch (IOException e) {
                log.error("Cannot create Bluetooth receive directory: {}", receiveDir);
                return;
            }
        }

        if (!Files.isWritable(receiveDir)) {
            log.error("Bluetooth receive directory is not writable: {}", receiveDir);
            return;
        }

        // Index existing files
        try {
            Files.list(receiveDir).forEach(p -> knownFiles.add(p.getFileName().toString()));
        } catch (IOException e) {
            log.warn("Failed to index existing files in receive directory: {}", e.getMessage());
        }

        running = true;
        watcherThread = new Thread(this::pollLoop, "bt-receive-watcher");
        watcherThread.setDaemon(true);
        watcherThread.start();
        log.info("Bluetooth receive watcher started, monitoring: {}", receiveDir);
    }

    /**
     * Stop the receive directory watcher thread.
     */
    public synchronized void stopWatching() {
        running = false;
        if (watcherThread != null) {
            watcherThread.interrupt();
            watcherThread = null;
        }
        log.info("Bluetooth receive watcher stopped");
    }

    public boolean isRunning() {
        return running;
    }

    /**
     * Polling loop that checks for new files in the receive directory.
     */
    private void pollLoop() {
        Path receiveDir = Paths.get(bluetoothConfig.getReceiveDir());

        while (running) {
            try {
                checkForNewFiles(receiveDir);
                Thread.sleep(bluetoothConfig.getPollInterval());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("Error in Bluetooth receive watcher: {}", e.getMessage());
            }
        }
    }

    /**
     * Check for new files in the receive directory and process them.
     */
    private void checkForNewFiles(Path receiveDir) {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(receiveDir)) {
            for (Path entry : stream) {
                if (Files.isRegularFile(entry)) {
                    String fileName = entry.getFileName().toString();
                    if (!knownFiles.contains(fileName)) {
                        knownFiles.add(fileName);
                        processReceivedFile(entry);
                    }
                }
            }
        } catch (IOException e) {
            log.error("Failed to list receive directory: {}", e.getMessage());
        }
    }

    /**
     * Process a newly received Bluetooth file: move to uploads and create metadata.
     */
    private void processReceivedFile(Path filePath) {
        try {
            String originalName = filePath.getFileName().toString();
            String fileId = UUID.randomUUID().toString();
            String storedName = fileId + "_" + originalName;

            // Move file to uploads directory
            Path uploadDir = Paths.get(fileService.getUploadDir()).toAbsolutePath().normalize();
            Files.createDirectories(uploadDir);
            Path targetPath = uploadDir.resolve(storedName);
            Files.move(filePath, targetPath, StandardCopyOption.REPLACE_EXISTING);

            // Get file size
            long fileSize = Files.size(targetPath);

            // Detect content type
            String contentType = probeContentType(originalName);

            // Create metadata with source=BLUETOOTH
            FileMeta meta = new FileMeta(
                    fileId,
                    originalName,
                    storedName,
                    fileSize,
                    contentType,
                    false,
                    null
            );
            meta.setSource("BLUETOOTH");
            meta.setDeviceName("Bluetooth Device");

            fileMetaRepository.save(meta);
            log.info("Bluetooth file received and saved: {} (size: {})", originalName, fileSize);

        } catch (IOException e) {
            log.error("Failed to process received Bluetooth file {}: {}", filePath, e.getMessage());
        }
    }

    private String probeContentType(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".zip")) return "application/zip";
        if (lower.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }
}
