package com.filetransfer.service;

import com.filetransfer.model.FileMeta;
import com.filetransfer.repository.FileMetaRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class FileService {

    @Value("${file.upload-dir:./uploads}")
    private String uploadDir;

    private Path uploadPath;

    private final FileMetaRepository fileMetaRepository;

    public FileService(FileMetaRepository fileMetaRepository) {
        this.fileMetaRepository = fileMetaRepository;
    }

    @PostConstruct
    public void init() {
        try {
            // Resolve to absolute path to avoid Tomcat working directory issues
            uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
            Files.createDirectories(uploadPath);
        } catch (IOException e) {
            throw new RuntimeException("Could not create upload directory: " + uploadDir, e);
        }
    }

    public FileMeta uploadFile(MultipartFile file, boolean isPrivate) throws IOException {
        // Generate unique file ID
        String fileId = UUID.randomUUID().toString();
        String originalName = file.getOriginalFilename();

        // Sanitize original filename
        if (originalName == null || originalName.isBlank()) {
            originalName = "unnamed";
        }

        // Store file with unique name to avoid conflicts
        String storedName = fileId + "_" + originalName;
        Path targetPath = uploadPath.resolve(storedName);
        file.transferTo(targetPath.toFile());

        // Generate share code for private files
        String shareCode = isPrivate ? UUID.randomUUID().toString() : null;

        // Save metadata
        FileMeta meta = new FileMeta(
                fileId,
                originalName,
                storedName,
                file.getSize(),
                file.getContentType(),
                isPrivate,
                shareCode
        );

        return fileMetaRepository.save(meta);
    }

    public List<FileMeta> getPublicFiles() {
        return fileMetaRepository.findByIsPrivateFalseOrderByCreatedAtDesc();
    }

    public Optional<FileMeta> getFileById(String id) {
        return fileMetaRepository.findById(id);
    }

    public Optional<FileMeta> getFileByShareCode(String shareCode) {
        return fileMetaRepository.findByShareCode(shareCode);
    }

    public Resource getFileAsResource(FileMeta fileMeta) {
        Path filePath = uploadPath.resolve(fileMeta.getStoredPath());
        return new FileSystemResource(filePath);
    }

    public String getUploadDir() {
        return uploadDir;
    }

    public String getAbsolutePath(FileMeta fileMeta) {
        return uploadPath.resolve(fileMeta.getStoredPath()).toAbsolutePath().toString();
    }

    public List<FileMeta> getFilesBySource(String source) {
        if (source == null || "ALL".equalsIgnoreCase(source)) {
            return fileMetaRepository.findAllByOrderByCreatedAtDesc();
        }
        return fileMetaRepository.findBySourceOrderByCreatedAtDesc(source);
    }

    public boolean deleteFile(String id) {
        Optional<FileMeta> metaOpt = fileMetaRepository.findById(id);
        if (metaOpt.isEmpty()) {
            return false;
        }

        FileMeta meta = metaOpt.get();

        // Delete physical file
        try {
            Path filePath = uploadPath.resolve(meta.getStoredPath());
            Files.deleteIfExists(filePath);
        } catch (IOException e) {
            // Log but continue - delete metadata anyway
            System.err.println("Failed to delete physical file: " + meta.getStoredPath());
        }

        // Delete metadata
        fileMetaRepository.deleteById(id);
        return true;
    }
}
