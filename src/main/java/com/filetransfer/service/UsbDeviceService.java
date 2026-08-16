package com.filetransfer.service;

import com.filetransfer.config.UsbConfig;
import com.filetransfer.model.FileMeta;
import com.filetransfer.model.UsbDevice;
import com.filetransfer.repository.FileMetaRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * USB 设备服务
 * 提供 USB 设备检测、文件浏览、文件导入导出等功能
 */
@Service
public class UsbDeviceService {

    private static final Logger log = LoggerFactory.getLogger(UsbDeviceService.class);

    /**
     * MTP 设备不支持的文件名字符
     * 参考: https://en.wikipedia.org/wiki/Design_of_the_FAT_file_system
     */
    public static final Set<Character> MTP_INVALID_CHARS = Set.of('\\', ':', '?', '*', '"', '<', '>', '|');

    private final UsbConfig usbConfig;
    private final FileMetaRepository fileMetaRepository;
    private final FileService fileService;

    private final Map<String, TransferTask> activeTransfers = new ConcurrentHashMap<>();
    private boolean usbAvailable = false;

    public UsbDeviceService(UsbConfig usbConfig, FileMetaRepository fileMetaRepository, FileService fileService) {
        this.usbConfig = usbConfig;
        this.fileMetaRepository = fileMetaRepository;
        this.fileService = fileService;
    }

    @PostConstruct
    public void init() {
        // 检查平台相关的 USB 发现能力
        usbAvailable = isUsbAvailable();
        if (usbAvailable) {
            log.info("USB 功能检测通过（平台：{}）", getPlatform());
        } else {
            log.warn("USB 功能不可用：当前平台 {} 缺少必要的发现工具或挂载点", getPlatform());
        }

        // 创建临时目录
        if (usbConfig.isEnabled()) {
            try {
                Files.createDirectories(Paths.get(usbConfig.getTempDir()));
            } catch (IOException e) {
                log.warn("无法创建 USB 临时目录: {}", usbConfig.getTempDir(), e);
            }
        }
    }

    /**
     * 检查 USB 功能是否可用
     */
    public boolean isEnabled() {
        return usbConfig.isEnabled() && usbAvailable;
    }

    /**
     * Returns the platform identifier used by the frontend to render
     * platform-appropriate warning messages.
     */
    public String getPlatform() {
        String os = System.getProperty("os.name");
        if (os == null) return "unknown";
        String lower = os.toLowerCase();
        if (lower.contains("win")) return "windows";
        if (lower.contains("mac") || lower.contains("darwin")) return "macos";
        if (lower.contains("linux") || lower.contains("nix") || lower.contains("nux")) return "linux";
        return "other";
    }

    /**
     * Returns the reason USB is unavailable, suitable for the frontend
     * warning. Returns {@code null} when USB is available.
     */
    public String getUnavailableReason() {
        if (!usbConfig.isEnabled()) return "disabled";
        if (!usbAvailable) return "missing-tools";
        return null;
    }

    /**
     * 检查当前平台下 USB 设备发现能力是否可用。
     * <ul>
     *   <li>Windows: 始终返回 true（{@link java.io.File#listRoots()} 永远可用，
     *       即便当前没有任何可移动磁盘）。</li>
     *   <li>Linux/macOS: 在 {@code lsusb}/{@code mount} 命令存在，或者
     *       至少有一个配置的挂载点目录存在时返回 true。</li>
     * </ul>
     */
    private boolean isUsbAvailable() {
        if (usbConfig.isWindows()) {
            return true;
        }
        // Linux/macOS path
        if (commandExists("lsusb") || commandExists("mount")) {
            return true;
        }
        // Fallback: any configured mount point exists
        if (usbConfig.getMountPoints() != null) {
            for (String mp : usbConfig.getMountPoints()) {
                if (mp != null && Files.exists(Paths.get(mp))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Probe whether a CLI command exists on the current PATH.
     * Returns false on any error (command missing, IOException, etc.).
     */
    private boolean commandExists(String command) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"which", command});
            int exitCode = p.waitFor();
            return exitCode == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 检测已连接的 USB 设备
     */
    public List<UsbDevice> detectDevices() {
        List<UsbDevice> devices = new ArrayList<>();

        if (!isEnabled()) {
            log.warn("USB 功能未启用或系统工具不可用");
            return devices;
        }

        try {
            if (usbConfig.isWindows()) {
                // Windows 路径：直接枚举磁盘驱动器
                devices.addAll(findMountedWindowsDrives());
                // MTP/AFC 在 Windows 上不在本变更范围内
            } else {
                // 1. 通过 lsusb 获取 USB 设备列表
                Set<String> usbDevices = getUsbDeviceList();

                // 2. 查找已挂载的 USB 存储设备
                devices.addAll(findMountedUsbStorage(usbDevices));

                // 3. 检测 MTP 设备
                devices.addAll(findMtpDevices());
            }

            log.info("检测到 {} 个 USB 设备（平台：{}）", devices.size(), getPlatform());
        } catch (Exception e) {
            log.error("USB 设备检测失败", e);
        }

        return devices;
    }

    /**
     * 执行 lsusb 获取 USB 设备列表（仅 Linux/macOS）。
     * 在 Windows 上不被调用——{@code lsusb} 不存在。
     */
    private Set<String> getUsbDeviceList() throws IOException, InterruptedException {
        Set<String> devices = new HashSet<>();
        Process p = Runtime.getRuntime().exec("lsusb");
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) {
                    devices.add(line);
                }
            }
        }
        p.waitFor();
        return devices;
    }

    /**
     * 在 Windows 上枚举可移动磁盘驱动器。
     * <p>
     * 通过 {@link java.io.File#listRoots()} 获取所有驱动器根，根据以下规则筛选：
     * <ul>
     *   <li>驱动器必须存在且可读</li>
     *   <li>排除系统盘 {@code C:\}（可由用户在配置中重新启用）</li>
     *   <li>必须包含在 {@link UsbConfig#getEffectiveMountPoints()} 中（默认覆盖 D:\ 到 K:\）</li>
     * </ul>
     */
    private List<UsbDevice> findMountedWindowsDrives() {
        List<UsbDevice> devices = new ArrayList<>();
        List<String> effectiveMounts = usbConfig.getEffectiveMountPoints();
        if (effectiveMounts == null || effectiveMounts.isEmpty()) {
            return devices;
        }

        // Normalize user-configured mount points for case-insensitive comparison
        Set<String> allowedMounts = new HashSet<>();
        for (String mp : effectiveMounts) {
            if (mp != null) {
                allowedMounts.add(mp.toLowerCase());
            }
        }

        try {
            File[] roots = File.listRoots();
            if (roots == null) {
                return devices;
            }
            for (File root : roots) {
                String rootPath = root.getAbsolutePath();
                String normalized = rootPath.toLowerCase();

                // Skip non-existent / unreadable
                if (!root.exists() || !root.canRead()) {
                    continue;
                }

                // Skip system drive (C:\) unless explicitly configured
                if (normalized.startsWith("c:") && !allowedMounts.contains(normalized)) {
                    continue;
                }

                // Only include drives the user opted in to
                if (!allowedMounts.contains(normalized)) {
                    continue;
                }

                String letter = rootPath; // e.g. "E:\"
                String deviceId = "usb-storage-" + letter.replace(":", "").replace("\\", "");
                UsbDevice device = new UsbDevice(
                        deviceId,
                        "USB Drive (" + letter.replace("\\", "") + ")",
                        letter,
                        "STORAGE"
                );
                enrichDeviceWithSpaceInfo(device);
                devices.add(device);
            }
        } catch (Exception e) {
            log.error("Windows 驱动器枚举失败", e);
        }

        return devices;
    }

    /**
     * 查找已挂载的 USB 存储设备
     */
    private List<UsbDevice> findMountedUsbStorage(Set<String> usbDevices) throws IOException, InterruptedException {
        List<UsbDevice> devices = new ArrayList<>();
        List<String> mountPoints = usbConfig.getMountPoints();

        // 读取 /proc/mounts 查找挂载点
        Path procMounts = Paths.get("/proc/mounts");
        if (!Files.exists(procMounts)) {
            return devices;
        }

        List<String> lines = Files.readAllLines(procMounts);
        for (String line : lines) {
            String[] parts = line.split("\\s+");
            if (parts.length < 2) continue;

            String mountPath = parts[1];

            // 检查是否在配置的挂载点搜索路径中
            boolean isUsbMount = mountPoints.stream().anyMatch(mp -> mountPath.startsWith(mp));
            if (!isUsbMount) continue;

            // 跳过根路径本身
            if (mountPoints.contains(mountPath)) continue;

            String deviceId = "usb-storage-" + mountPath.replace("/", "-");
            String name = mountPath.substring(mountPath.lastIndexOf('/') + 1);
            if (name.isEmpty()) name = "USB Storage";

            UsbDevice device = new UsbDevice(deviceId, name, mountPath, "STORAGE");
            device.setFileSystem(parts.length > 2 ? parts[2] : "unknown");
            enrichDeviceWithSpaceInfo(device);
            devices.add(device);
        }

        return devices;
    }

    /**
     * 检测 MTP/AFC 设备（通过 GVFS 挂载的移动设备）
     */
    private List<UsbDevice> findMtpDevices() {
        List<UsbDevice> devices = new ArrayList<>();

        try {
            // 检查 /run/user/*/gvfs/ 目录（GVFS 挂载点）
            String userHome = System.getProperty("user.home");
            Path gvfsBase = Paths.get("/run/user");

            if (Files.exists(gvfsBase)) {
                try (DirectoryStream<Path> userDirs = Files.newDirectoryStream(gvfsBase)) {
                    for (Path userDir : userDirs) {
                        Path gvfsPath = userDir.resolve("gvfs");
                        if (Files.exists(gvfsPath) && Files.isDirectory(gvfsPath)) {
                            try (DirectoryStream<Path> mounts = Files.newDirectoryStream(gvfsPath)) {
                                for (Path mount : mounts) {
                                    String mountPath = mount.toString();
                                    String fileName = mount.getFileName().toString();
                                    // 支持多种协议: mtp (Android), afc (Apple), gphoto (相机)
                                    String deviceType;
                                    if (mountPath.contains("afc") || mountPath.contains("AFC")) {
                                        deviceType = "AFC";
                                    } else if (mountPath.contains("mtp") || mountPath.contains("MTP")) {
                                        deviceType = "MTP";
                                    } else if (mountPath.contains("gphoto")) {
                                        deviceType = "GPHOTO";
                                    } else {
                                        // 跳过非设备挂载点
                                        continue;
                                    }
                                    String deviceId = deviceType.toLowerCase() + "-" + fileName.replaceAll("[^a-zA-Z0-9]", "-");
                                    // 生成友好的设备名称
                                    String name = generateFriendlyDeviceName(fileName, deviceType);
                                    UsbDevice device = new UsbDevice(deviceId, name, mountPath, deviceType);
                                    enrichDeviceWithSpaceInfo(device);
                                    devices.add(device);
                                }
                            }
                        }
                    }
                }
            }

            // 也检查用户 home 下的 .gvfs
            Path homeGvfs = Paths.get(userHome, ".gvfs");
            if (Files.exists(homeGvfs) && Files.isDirectory(homeGvfs)) {
                try (DirectoryStream<Path> mounts = Files.newDirectoryStream(homeGvfs)) {
                    for (Path mount : mounts) {
                        String mountPath = mount.toString();
                        String fileName = mount.getFileName().toString();
                        String deviceType = mountPath.contains("afc") ? "AFC" : "MTP";
                        // 避免重复
                        boolean exists = devices.stream().anyMatch(d -> d.getMountPoint().equals(mountPath));
                        if (!exists) {
                            String deviceId = deviceType.toLowerCase() + "-home-" + fileName.replaceAll("[^a-zA-Z0-9]", "-");
                            String name = generateFriendlyDeviceName(fileName, deviceType);
                            UsbDevice device = new UsbDevice(deviceId, name, mountPath, deviceType);
                            enrichDeviceWithSpaceInfo(device);
                            devices.add(device);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.debug("移动设备检测异常（可能无设备连接）: {}", e.getMessage());
        }

        return devices;
    }

    /**
     * 生成友好的设备名称
     */
    private String generateFriendlyDeviceName(String fileName, String deviceType) {
        if (deviceType.equals("AFC")) {
            // Apple 设备: 从 afc:host=UDID,port=3 中提取
            if (fileName.contains("host=")) {
                String udid = fileName.replaceAll(".*host=([^,]+).*", "$1");
                if (udid.length() > 8) {
                    return "iPhone (" + udid.substring(0, 8) + "...)";
                }
                return "iPhone (" + udid + ")";
            }
            return "Apple 设备";
        } else if (deviceType.equals("MTP")) {
            // Android 设备
            String name = fileName.replaceAll("(?i)mtp[:_]?\\s*", "").trim();
            if (name.isEmpty()) return "Android 设备";
            return name.length() > 30 ? name.substring(0, 30) + "..." : name;
        } else if (deviceType.equals("GPHOTO")) {
            return "相机设备";
        }
        return fileName.length() > 30 ? fileName.substring(0, 30) + "..." : fileName;
    }

    /**
     * 获取设备容量信息
     * 注意：GVFS/AFC (iPhone)、MTP 等 FUSE 文件系统的 getTotalSpace()/getUsableSpace() 返回 0
     * 当检测到 totalSpace == 0 时，标记为 -1（未知），前端据此显示"空间未知"
     */
    private void enrichDeviceWithSpaceInfo(UsbDevice device) {
        try {
            Path mountPoint = Paths.get(device.getMountPoint());
            if (Files.exists(mountPoint)) {
                java.io.File store = mountPoint.toFile();
                long totalSpace = store.getTotalSpace();
                if (totalSpace > 0) {
                    device.setTotalSpace(totalSpace);
                    device.setUsedSpace(totalSpace - store.getUsableSpace());
                } else {
                    // FUSE 文件系统无法获取容量信息，标记为未知
                    device.setTotalSpace(-1L);
                    device.setUsedSpace(-1L);
                }
            }
        } catch (Exception e) {
            log.debug("无法获取设备容量信息: {}", device.getMountPoint());
            device.setTotalSpace(-1L);
            device.setUsedSpace(-1L);
        }
    }

    /**
     * 获取指定挂载点的设备信息
     */
    public UsbDevice getDeviceInfo(String mountPoint) {
        Path path = Paths.get(mountPoint);
        if (!Files.exists(path)) {
            return null;
        }

        UsbDevice device = new UsbDevice(
                "device-" + mountPoint.replace("/", "-"),
                path.getFileName().toString(),
                mountPoint,
                "STORAGE"
        );
        enrichDeviceWithSpaceInfo(device);
        return device;
    }

    /**
     * 浏览 USB 设备上的文件目录
     */
    public List<FileEntry> listFiles(String mountPoint, String path) {
        List<FileEntry> entries = new ArrayList<>();

        Path basePath = Paths.get(mountPoint);
        Path targetPath = path != null && !path.isEmpty() && !"/".equals(path)
                ? basePath.resolve(path).normalize()
                : basePath;

        // 安全检查：确保目标路径在挂载点范围内
        if (!targetPath.startsWith(basePath)) {
            log.warn("路径越界访问: {} (挂载点: {})", targetPath, mountPoint);
            return entries;
        }

        if (!Files.exists(targetPath) || !Files.isDirectory(targetPath)) {
            return entries;
        }

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(targetPath)) {
            for (Path entry : stream) {
                try {
                    BasicFileAttributes attrs = Files.readAttributes(entry, BasicFileAttributes.class);
                    String fileName = entry.getFileName().toString();
                    String relativePath = basePath.relativize(entry).toString();

                    FileEntry fileEntry = new FileEntry(
                            fileName,
                            relativePath,
                            attrs.isDirectory(),
                            attrs.size(),
                            attrs.lastModifiedTime().toMillis()
                    );
                    entries.add(fileEntry);
                } catch (Exception e) {
                    log.debug("无法读取文件信息: {}", entry);
                }
            }
        } catch (Exception e) {
            log.error("浏览目录失败: {}", targetPath, e);
        }

        // 排序：目录在前，文件在后，按名称排序
        entries.sort((a, b) -> {
            if (a.isDirectory() != b.isDirectory()) {
                return a.isDirectory() ? -1 : 1;
            }
            return a.getName().compareToIgnoreCase(b.getName());
        });

        return entries;
    }

    /**
     * 从 USB 设备导入文件到应用
     */
    public ImportResult importFile(String deviceId, String filePath) {
        if (!isEnabled()) {
            return new ImportResult(false, "USB 功能未启用", null);
        }

        // 查找设备
        List<UsbDevice> devices = detectDevices();
        UsbDevice targetDevice = devices.stream()
                .filter(d -> d.getId().equals(deviceId))
                .findFirst()
                .orElse(null);

        if (targetDevice == null) {
            return new ImportResult(false, "未找到指定的 USB 设备", null);
        }

        Path mountPointPath = Paths.get(targetDevice.getMountPoint()).normalize();
        Path sourcePath = mountPointPath.resolve(filePath).normalize();

        // 安全检查
        if (!sourcePath.startsWith(mountPointPath)) {
            return new ImportResult(false, "文件路径越界", null);
        }

        if (!Files.exists(sourcePath) || !Files.isRegularFile(sourcePath)) {
            return new ImportResult(false, "文件不存在或不是普通文件", null);
        }

        // 创建传输任务
        String taskId = UUID.randomUUID().toString();
        long fileSize = sourcePath.toFile().length();
        TransferTask task = new TransferTask(taskId, filePath, targetDevice.getName(), fileSize);
        activeTransfers.put(taskId, task);

        try {
            // 生成目标文件名
            String originalName = sourcePath.getFileName().toString();
            String fileId = UUID.randomUUID().toString();
            String storedName = fileId + "_" + originalName;
            Path targetPath = Paths.get(fileService.getUploadDir()).toAbsolutePath().normalize().resolve(storedName);

            // 先检查是否已被取消
            if ("cancelled".equals(task.getStatus())) {
                activeTransfers.remove(taskId);
                return new ImportResult(false, "导入已取消", null);
            }

            // 使用 Files.copy 进行复制（兼容 GVFS/AFC/MTP 等 FUSE 文件系统）
            task.setProgress(10);
            Files.copy(sourcePath, targetPath, StandardCopyOption.REPLACE_EXISTING);
            task.setProgress(90);

            // 再次检查取消
            if ("cancelled".equals(task.getStatus())) {
                try { Files.deleteIfExists(targetPath); } catch (IOException ignored) {}
                activeTransfers.remove(taskId);
                return new ImportResult(false, "导入已取消", null);
            }

            task.setProgress(100);
            task.setStatus("done");

            // 创建 FileMeta 记录
            FileMeta meta = new FileMeta();
            meta.setId(fileId);
            meta.setOriginalName(originalName);
            meta.setStoredPath(storedName);
            meta.setFileSize(fileSize);
            meta.setContentType(Files.probeContentType(sourcePath));
            meta.setIsPrivate(false);
            meta.setSource("USB");
            meta.setDeviceName(targetDevice.getName());
            meta.setCreatedAt(LocalDateTime.now());
            fileMetaRepository.save(meta);

            // 注意：保留 task 一段时间让前端能轮询到完成状态
            // 前端轮询到 done 后不再查询，稍后由后续操作覆盖
            return new ImportResult(true, "导入成功", meta, taskId);

        } catch (IOException e) {
            task.setStatus("error");
            task.setErrorMessage(e.getMessage());
            log.error("USB 文件导入失败: {}", filePath, e);
            return new ImportResult(false, "导入失败: " + e.getMessage(), null);
        }
    }
    /**
     * 导出文件到 USB 设备
     */
    public ExportResult exportFile(String fileId, String deviceId, String targetPath, boolean createDirs) {
        if (!isEnabled()) {
            return new ExportResult(false, "USB 功能未启用");
        }

        // 查找文件
        Optional<FileMeta> metaOpt = fileMetaRepository.findById(fileId);
        if (metaOpt.isEmpty()) {
            return new ExportResult(false, "文件不存在");
        }

        FileMeta meta = metaOpt.get();

        // 路径合法性校验
        String validationError = validateTargetPath(targetPath);
        if (validationError != null) {
            return new ExportResult(false, validationError, null, "INVALID_PATH", targetPath);
        }

        // 查找设备
        List<UsbDevice> devices = detectDevices();
        UsbDevice targetDevice = devices.stream()
                .filter(d -> d.getId().equals(deviceId))
                .findFirst()
                .orElse(null);

        if (targetDevice == null) {
            return new ExportResult(false, "未找到指定的 USB 设备");
        }

        Path sourcePath = Paths.get(fileService.getUploadDir()).toAbsolutePath().normalize().resolve(meta.getStoredPath());
        Path mountPointPath = Paths.get(targetDevice.getMountPoint()).normalize();
        // 构建目标路径：始终将 targetPath 视为目录路径，追加原文件名
        String resolvedTarget = targetPath.startsWith("/") ? targetPath.substring(1) : targetPath;
        Path destDir;
        Path destPath;
        if (resolvedTarget.isEmpty()) {
            // 目标为根目录，使用原文件名
            destDir = mountPointPath.normalize();
            destPath = destDir.resolve(meta.getOriginalName()).normalize();
        } else {
            destDir = mountPointPath.resolve(resolvedTarget).normalize();
            destPath = destDir.resolve(meta.getOriginalName()).normalize();
        }

        // 检查目标目录是否存在
        if (!Files.exists(destDir)) {
            if (createDirs) {
                try {
                    Files.createDirectories(destDir);
                    log.info("已创建目标目录: {}", destDir);
                } catch (IOException e) {
                    return new ExportResult(false, "无法创建目标目录: " + e.getMessage(), null, "DIR_CREATE_FAIL", destDir.toString());
                }
            } else {
                return new ExportResult(false, "目标目录不存在: " + resolvedTarget, null, "DIR_NOT_FOUND", destDir.toString());
            }
        }

        // 安全检查
        if (!destPath.startsWith(mountPointPath)) {
            return new ExportResult(false, "目标路径越界");
        }

        if (!Files.exists(sourcePath)) {
            return new ExportResult(false, "源文件不存在");
        }

        // 检查目标设备空间
        // 注意：GVFS/AFC (iPhone)、MTP 等 FUSE 文件系统的 getUsableSpace() 返回 0（statvfs 不可用）
        // 通过 getTotalSpace() == 0 判断是否为 FUSE 文件系统，跳过不可靠的空间检查
        java.io.File destStore = mountPointPath.toFile();
        long totalSpace = destStore.getTotalSpace();
        if (totalSpace > 0) {
            // 非 FUSE 文件系统，保留原有的空间检查
            long availableSpace = destStore.getUsableSpace();
            if (availableSpace < meta.getFileSize()) {
                return new ExportResult(false, "USB 设备空间不足");
            }
        } else {
            log.info("FUSE 文件系统检测 (getTotalSpace=0)，跳过空间前置检查，依赖 Files.copy() 报告实际错误");
        }

        // 创建传输任务
        String taskId = UUID.randomUUID().toString();
        TransferTask task = new TransferTask(taskId, targetPath, targetDevice.getName(), meta.getFileSize());
        activeTransfers.put(taskId, task);

        try {
            // 确保目标目录存在
            Files.createDirectories(destPath.getParent());

            // 先检查是否已被取消
            if ("cancelled".equals(task.getStatus())) {
                activeTransfers.remove(taskId);
                return new ExportResult(false, "导出已取消");
            }

            // 使用 Files.copy 进行复制（兼容 GVFS/AFC/MTP 等 FUSE 文件系统）
            task.setProgress(10);
            Files.copy(sourcePath, destPath, StandardCopyOption.REPLACE_EXISTING);
            task.setProgress(90);

            // 再次检查取消
            if ("cancelled".equals(task.getStatus())) {
                try { Files.deleteIfExists(destPath); } catch (IOException ignored) {}
                activeTransfers.remove(taskId);
                return new ExportResult(false, "导出已取消");
            }

            task.setProgress(100);
            task.setStatus("done");

            // 保留 task 让前端能轮询到完成状态
            return new ExportResult(true, "导出成功", taskId);

        } catch (IOException e) {
            task.setStatus("error");
            task.setErrorMessage(e.getMessage());
            log.error("USB 文件导出失败: {} -> {}", fileId, targetPath, e);
            // 区分"空间不足"和其他写入错误
            String errorMsg = e.getMessage();
            if (errorMsg != null && errorMsg.toLowerCase().contains("no space left")) {
                return new ExportResult(false, "USB 设备空间不足");
            }
            return new ExportResult(false, "导出失败: " + errorMsg);
        }
    }
    /**
     * 带进度跟踪的文件复制
     * 使用缓冲区逐块复制，支持取消检查和进度更新
     */
    private void copyFileWithProgress(Path source, Path target, TransferTask task) throws IOException {
        try (java.io.InputStream in = Files.newInputStream(source);
             java.io.OutputStream out = Files.newOutputStream(target)) {
            byte[] buffer = new byte[8192];
            long totalBytes = Files.size(source);
            long copiedBytes = 0;
            int bytesRead;

            while ((bytesRead = in.read(buffer)) != -1) {
                // 检查是否被取消
                if ("cancelled".equals(task.getStatus())) {
                    return;
                }

                out.write(buffer, 0, bytesRead);
                copiedBytes += bytesRead;

                // 更新进度
                if (totalBytes > 0) {
                    int progress = (int) (copiedBytes * 100 / totalBytes);
                    task.setProgress(progress);
                }
            }
        }
    }

    /**
     * 校验目标路径是否合法（MTP 设备文件名限制）
     * @param targetPath 用户输入的目标路径
     * @return null 表示合法，非空字符串表示错误信息
     */
    public String validateTargetPath(String targetPath) {
        if (targetPath == null || targetPath.trim().isEmpty() || "/".equals(targetPath.trim())) {
            return null; // 空路径或根路径视为合法
        }
        // 按 / 分割路径各段
        String[] segments = targetPath.split("/");
        if (segments.length == 0) {
            return null; // 仅有斜杠的路径已在前面处理
        }
        for (int i = 0; i < segments.length; i++) {
            String seg = segments[i];
            if (seg.isEmpty()) continue;
            // 检查各段中的非法字符
            for (char c : MTP_INVALID_CHARS) {
                if (seg.indexOf(c) >= 0) {
                    return "路径包含非法字符 '" + c + "'，MTP 设备不支持该字符";
                }
            }
            // 检查是否以空格或点号结尾
            if (seg.endsWith(".") || seg.endsWith(" ")) {
                return "路径段 '" + seg + "' 不能以空格或点号结尾";
            }
        }
        // 检查最后一段是否看起来像文件名（含扩展名且不是以点开头）
        String lastName = segments[segments.length - 1];
        if (lastName.contains(".") && !lastName.startsWith(".")) {
            int dotIndex = lastName.lastIndexOf('.');
            String ext = lastName.substring(dotIndex);
            return "目标路径的最后一段看起来像文件名（含扩展名 '" + ext + "'），请输入目录路径";
        }
        return null; // 合法
    }

    /**
     * 获取服务器上的文件列表（用于导出到 USB 设备）
     */
    public List<FileMeta> getServerFiles() {
        return fileMetaRepository.findAll();
    }

    /**
     * 获取传输任务状态
     */
    public TransferTask getTransferStatus(String taskId) {
        return activeTransfers.get(taskId);
    }

    /**
     * 取消传输任务
     */
    public boolean cancelTransfer(String taskId) {
        TransferTask task = activeTransfers.get(taskId);
        if (task != null && !"done".equals(task.getStatus())) {
            task.setStatus("cancelled");
            activeTransfers.remove(taskId);
            return true;
        }
        return false;
    }

    // ========== 内部类 ==========

    /**
     * 文件/目录条目
     */
    public static class FileEntry {
        private final String name;
        private final String path;
        private final boolean directory;
        private final long size;
        private final long lastModified;

        public FileEntry(String name, String path, boolean directory, long size, long lastModified) {
            this.name = name;
            this.path = path;
            this.directory = directory;
            this.size = size;
            this.lastModified = lastModified;
        }

        public String getName() { return name; }
        public String getPath() { return path; }
        public boolean isDirectory() { return directory; }
        public long getSize() { return size; }
        public long getLastModified() { return lastModified; }
    }

    /**
     * 传输任务
     */
    public static class TransferTask {
        private final String taskId;
        private final String fileName;
        private final String targetDevice;
        private final long totalSize;
        private int progress;
        private String status = "transferring";
        private String errorMessage;

        public TransferTask(String taskId, String fileName, String targetDevice, long totalSize) {
            this.taskId = taskId;
            this.fileName = fileName;
            this.targetDevice = targetDevice;
            this.totalSize = totalSize;
        }

        public String getTaskId() { return taskId; }
        public String getFileName() { return fileName; }
        public String getTargetDevice() { return targetDevice; }
        public long getTotalSize() { return totalSize; }
        public int getProgress() { return progress; }
        public void setProgress(int progress) { this.progress = progress; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    }

    /**
     * 导入结果
     */
    public static class ImportResult {
        private final boolean success;
        private final String message;
        private final FileMeta fileMeta;
        private final String taskId;

        public ImportResult(boolean success, String message, FileMeta fileMeta) {
            this(success, message, fileMeta, null);
        }

        public ImportResult(boolean success, String message, FileMeta fileMeta, String taskId) {
            this.success = success;
            this.message = message;
            this.fileMeta = fileMeta;
            this.taskId = taskId;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
        public FileMeta getFileMeta() { return fileMeta; }
        public String getTaskId() { return taskId; }
    }

    /**
     * 导出结果
     */
    public static class ExportResult {
        private final boolean success;
        private final String message;
        private final String taskId;
        private final String code;
        private final String path;

        public ExportResult(boolean success, String message) {
            this(success, message, null, null, null);
        }

        public ExportResult(boolean success, String message, String taskId) {
            this(success, message, taskId, null, null);
        }

        public ExportResult(boolean success, String message, String taskId, String code, String path) {
            this.success = success;
            this.message = message;
            this.taskId = taskId;
            this.code = code;
            this.path = path;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
        public String getTaskId() { return taskId; }
        public String getCode() { return code; }
        public String getPath() { return path; }
    }
}
