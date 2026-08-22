package com.filetransfer.config;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class BluetoothConfigTest {
    private String originalOsName;
    private BluetoothConfig config;

    @BeforeEach void saveOs() {
        originalOsName = System.getProperty("os.name");
        config = new BluetoothConfig();
    }

    @AfterEach void restoreOs() {
        System.setProperty("os.name", originalOsName);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Windows 11", "Windows 10", "Windows Server 2022"})
    void isWindows_variousWindowsNames(String osName) {
        System.setProperty("os.name", osName);
        assertTrue(config.isWindows(), "os.name=" + osName);
    }

    @Test void isWindows_linux() {
        System.setProperty("os.name", "Linux");
        assertFalse(config.isWindows());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Mac OS X", "Darwin", "macOS 14"})
    void isMac_variousMacNames(String osName) {
        System.setProperty("os.name", osName);
        assertTrue(config.isMac(), "os.name=" + osName);
    }

    @Test void getPlatform_returnsExpected() {
        System.setProperty("os.name", "Windows 11");
        assertEquals("windows", config.getPlatform());
        System.setProperty("os.name", "Linux");
        assertEquals("linux", config.getPlatform());
        System.setProperty("os.name", "Mac OS X");
        assertEquals("macos", config.getPlatform());
    }

    @Test void windowsReceiveDir_defaultNotEmpty() {
        assertNotNull(config.getWindowsReceiveDir());
        assertTrue(config.getWindowsReceiveDir().endsWith("bluetooth-received"));
    }

    @Test void init_overridesReceiveDirOnWindows() {
        System.setProperty("os.name", "Windows 11");
        config.setReceiveDir("/tmp/obexd"); // Unix 默认
        config.init(); // @PostConstruct 手动调用
        assertEquals(config.getWindowsReceiveDir(), config.getReceiveDir());
    }

    @Test void init_preservesCustomReceiveDir() {
        System.setProperty("os.name", "Windows 11");
        config.setReceiveDir("C:\\custom\\bt-recv");
        config.init();
        assertEquals("C:\\custom\\bt-recv", config.getReceiveDir());
    }
}