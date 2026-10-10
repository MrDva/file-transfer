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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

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

    public String getAbsolutePath(FileMeta fileMeta) {
        return resolveStoredPath(fileMeta).toAbsolutePath().toString();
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
