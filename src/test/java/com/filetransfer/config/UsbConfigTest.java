package com.filetransfer.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * UsbConfig 跨平台默认值的单元测试。
 * 重点验证 windowsDriveLetters 默认值、temp-dir 在 Windows 上的自动覆盖、
 * 以及 getEffectiveMountPoints 的合并行为。
 */
class UsbConfigTest {

    private String originalOsName;
    private String originalUserHome;
    private String originalTempDir;

    @AfterEach
    void restoreSystemProps() {
        if (originalOsName != null) {
            System.setProperty("os.name", originalOsName);
            originalOsName = null;
        }
        if (originalUserHome != null) {
            System.setProperty("user.home", originalUserHome);
            originalUserHome = null;
        }
        if (originalTempDir != null) {
            System.setProperty("java.io.tmpdir", originalTempDir);
            originalTempDir = null;
        }
    }

    private void setOsName(String name) {
        if (originalOsName == null) {
            originalOsName = System.getProperty("os.name");
        }
        System.setProperty("os.name", name);
    }

    private void setUserHome(String path) {
        if (originalUserHome == null) {
            originalUserHome = System.getProperty("user.home");
        }
        System.setProperty("user.home", path);
    }

    @Test
    @DisplayName("默认 mount-points 包含 Linux 路径")
    void defaultMountPointsContainLinuxPaths() {
        UsbConfig cfg = new UsbConfig();
        assertNotNull(cfg.getMountPoints());
        assertTrue(cfg.getMountPoints().contains("/media"));
        assertTrue(cfg.getMountPoints().contains("/mnt"));
        assertTrue(cfg.getMountPoints().contains("/run/media"));
    }

    @Test
    @DisplayName("默认 windowsDriveLetters 包含 D:\\ 到 K:\\")
    void defaultWindowsDriveLettersContainsDK() {
        UsbConfig cfg = new UsbConfig();
        List<String> letters = cfg.getWindowsDriveLetters();
        assertNotNull(letters);
        assertTrue(letters.contains("D:\\"));
        assertTrue(letters.contains("E:\\"));
        assertTrue(letters.contains("K:\\"));
    }

    @Test
    @DisplayName("isWindows 在 Windows 系统上返回 true")
    void isWindowsDetectsWindows() {
        setOsName("Windows 10");
        UsbConfig cfg = new UsbConfig();
        assertTrue(cfg.isWindows());
    }

    @Test
    @DisplayName("isWindows 在 Linux 系统上返回 false")
    void isWindowsReturnsFalseOnLinux() {
        setOsName("Linux");
        UsbConfig cfg = new UsbConfig();
        assertFalse(cfg.isWindows());
    }

    @Test
    @DisplayName("isWindows 在 macOS 上返回 false")
    void isWindowsReturnsFalseOnMac() {
        setOsName("Mac OS X");
        UsbConfig cfg = new UsbConfig();
        assertFalse(cfg.isWindows());
    }

    @Test
    @DisplayName("getEffectiveMountPoints 在 Linux 上只返回 mountPoints")
    void effectiveMountPointsOnLinux() {
        setOsName("Linux");
        UsbConfig cfg = new UsbConfig();
        cfg.setWindowsDriveLetters(List.of("Z:\\"));
        List<String> effective = cfg.getEffectiveMountPoints();
        assertTrue(effective.contains("/media"));
        assertFalse(effective.contains("Z:\\"));
    }

    @Test
    @DisplayName("getEffectiveMountPoints 在 Windows 上合并 mountPoints 和 windowsDriveLetters")
    void effectiveMountPointsOnWindowsMerges() {
        setOsName("Windows 10");
        UsbConfig cfg = new UsbConfig();
        cfg.setWindowsDriveLetters(List.of("Z:\\"));
        List<String> effective = cfg.getEffectiveMountPoints();
        assertTrue(effective.contains("/media"));
        assertTrue(effective.contains("Z:\\"));
    }

    @Test
    @DisplayName("Windows 上 temp-dir 默认值会被覆盖到 user.home 路径")
    void windowsTempDirAutoOverride() {
        setOsName("Windows 10");
        setUserHome("C:\\Users\\test");
        UsbConfig cfg = new UsbConfig();
        cfg.setTempDir("/tmp/usb-transfer");
        cfg.init();
        assertEquals("C:\\Users\\test\\.file-transfer\\usb-tmp", cfg.getTempDir());
    }

    @Test
    @DisplayName("Windows 上用户自定义 temp-dir 不被覆盖")
    void windowsCustomTempDirIsRespected() {
        setOsName("Windows 10");
        setUserHome("C:\\Users\\test");
        UsbConfig cfg = new UsbConfig();
        cfg.setTempDir("D:\\my-custom-tmp");
        cfg.init();
        assertEquals("D:\\my-custom-tmp", cfg.getTempDir());
    }

    @Test
    @DisplayName("Linux 上 temp-dir 默认值不被覆盖")
    void linuxTempDirNotOverridden() {
        setOsName("Linux");
        setUserHome("/home/test");
        UsbConfig cfg = new UsbConfig();
        cfg.setTempDir("/tmp/usb-transfer");
        cfg.init();
        assertEquals("/tmp/usb-transfer", cfg.getTempDir());
    }
}
