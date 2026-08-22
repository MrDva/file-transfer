package com.filetransfer.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.io.File;

@Component
@ConfigurationProperties(prefix = "bluetooth")
public class BluetoothConfig {
    private static final Logger log = LoggerFactory.getLogger(BluetoothConfig.class);

    private boolean enabled = true;
    private String receiveDir = "/tmp/obexd";
    private boolean autoReceive = true;
    private int scanTimeout = 10;
    private long pollInterval = 5000;

    // 新增：Windows 接收目录默认值
    private String windowsReceiveDir =
        System.getProperty("user.home") + File.separator + ".file-transfer"
            + File.separator + "bluetooth-received";

    private static final String UNIX_DEFAULT_RECEIVE_DIR = "/tmp/obexd";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getReceiveDir() {
        return receiveDir;
    }

    public void setReceiveDir(String receiveDir) {
        this.receiveDir = receiveDir;
    }

    public boolean isAutoReceive() {
        return autoReceive;
    }

    public void setAutoReceive(boolean autoReceive) {
        this.autoReceive = autoReceive;
    }

    public int getScanTimeout() {
        return scanTimeout;
    }

    public void setScanTimeout(int scanTimeout) {
        this.scanTimeout = scanTimeout;
    }

    public long getPollInterval() {
        return pollInterval;
    }

    public void setPollInterval(long pollInterval) {
        this.pollInterval = pollInterval;
    }

    // --- 新增 ---
    public String getWindowsReceiveDir() {
        return windowsReceiveDir;
    }

    public void setWindowsReceiveDir(String windowsReceiveDir) {
        this.windowsReceiveDir = windowsReceiveDir;
    }

    public boolean isWindows() {
        String os = System.getProperty("os.name");
        return os != null && os.toLowerCase().contains("win");
    }

    public boolean isMac() {
        String os = System.getProperty("os.name");
        return os != null && (os.toLowerCase().contains("mac") || os.toLowerCase().contains("darwin"));
    }

    public boolean isLinux() {
        String os = System.getProperty("os.name");
        return os != null && (os.toLowerCase().contains("linux")
            || os.toLowerCase().contains("nix") || os.toLowerCase().contains("nux"));
    }

    public String getPlatform() {
        if (isWindows()) return "windows";
        if (isMac()) return "macos";
        if (isLinux()) return "linux";
        return "other";
    }

    @PostConstruct
    public void init() {
        if (isWindows() && UNIX_DEFAULT_RECEIVE_DIR.equals(receiveDir)) {
            log.info("Windows detected: overriding bluetooth.receive-dir default '{}' -> '{}'",
                receiveDir, windowsReceiveDir);
            this.receiveDir = windowsReceiveDir;
        }
    }
}
