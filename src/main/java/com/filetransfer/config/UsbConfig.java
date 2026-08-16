package com.filetransfer.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "usb")
public class UsbConfig {

    private static final Logger log = LoggerFactory.getLogger(UsbConfig.class);

    /**
     * Original Unix default kept for change detection: when {@link #tempDir}
     * still equals this value at startup and the host is Windows, we override
     * it to the user-home path so writes don't fail on Windows.
     */
    private static final String UNIX_DEFAULT_TEMP_DIR = "/tmp/usb-transfer";

    private boolean enabled = true;
    private List<String> mountPoints = List.of("/media", "/mnt", "/run/media");
    /**
     * Drive letters (with trailing separator, e.g. "E:\") that are recognized
     * as candidate USB mount points on Windows. Used in addition to the
     * {@link #mountPoints} list. Empty on non-Windows hosts.
     */
    private List<String> windowsDriveLetters = List.of(
            "D:\\", "E:\\", "F:\\", "G:\\", "H:\\", "I:\\", "J:\\", "K:\\");
    private String tempDir = "/tmp/usb-transfer";
    private long scanInterval = 30000;

    /**
     * Initialize platform-aware defaults that Spring's binding layer cannot
     * express. On Windows we replace the Unix temp-dir default with a path
     * under the current user's home directory so writes always succeed.
     */
    @PostConstruct
    public void init() {
        if (isWindows() && UNIX_DEFAULT_TEMP_DIR.equals(tempDir)) {
            String userHome = System.getProperty("user.home");
            String newTempDir = userHome + "\\.file-transfer\\usb-tmp";
            log.info("Windows detected: overriding usb.temp-dir default '{}' -> '{}'",
                    tempDir, newTempDir);
            this.tempDir = newTempDir;
        }
    }

    /**
     * Resolve the effective mount-point candidates for the current platform
     * by merging {@link #mountPoints} with platform-specific extras such as
     * {@link #windowsDriveLetters} on Windows.
     */
    public List<String> getEffectiveMountPoints() {
        if (!isWindows()) {
            return mountPoints;
        }
        List<String> merged = new ArrayList<>(mountPoints);
        if (windowsDriveLetters != null) {
            merged.addAll(windowsDriveLetters);
        }
        return merged;
    }

    public boolean isWindows() {
        String os = System.getProperty("os.name");
        return os != null && os.toLowerCase().contains("win");
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<String> getMountPoints() {
        return mountPoints;
    }

    public void setMountPoints(List<String> mountPoints) {
        this.mountPoints = mountPoints;
    }

    public List<String> getWindowsDriveLetters() {
        return windowsDriveLetters;
    }

    public void setWindowsDriveLetters(List<String> windowsDriveLetters) {
        this.windowsDriveLetters = windowsDriveLetters;
    }

    public String getTempDir() {
        return tempDir;
    }

    public void setTempDir(String tempDir) {
        this.tempDir = tempDir;
    }

    public long getScanInterval() {
        return scanInterval;
    }

    public void setScanInterval(long scanInterval) {
        this.scanInterval = scanInterval;
    }
}
