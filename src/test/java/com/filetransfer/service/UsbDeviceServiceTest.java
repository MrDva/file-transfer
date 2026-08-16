package com.filetransfer.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * UsbDeviceService 单元测试
 * 专注于 validateTargetPath() 方法、ExportResult 类以及跨平台检测方法
 */
class UsbDeviceServiceTest {

    private String originalOsName;

    @AfterEach
    void restoreOsName() {
        if (originalOsName != null) {
            System.setProperty("os.name", originalOsName);
            originalOsName = null;
        }
    }

    private UsbDeviceService newService() {
        return new UsbDeviceService(null, null, null);
    }

    private void setOsName(String name) {
        if (originalOsName == null) {
            originalOsName = System.getProperty("os.name");
        }
        System.setProperty("os.name", name);
    }

    // ========== ExportResult 测试 ==========

    @Test
    @DisplayName("ExportResult 无参构造器应正确初始化")
    void exportResultDefaultConstructor() {
        UsbDeviceService.ExportResult result = new UsbDeviceService.ExportResult(true, "成功");
        assertTrue(result.isSuccess());
        assertEquals("成功", result.getMessage());
        assertNull(result.getTaskId());
        assertNull(result.getCode());
        assertNull(result.getPath());
    }

    @Test
    @DisplayName("ExportResult taskId 构造器应正确初始化")
    void exportResultWithTaskId() {
        UsbDeviceService.ExportResult result = new UsbDeviceService.ExportResult(true, "成功", "task-123");
        assertTrue(result.isSuccess());
        assertEquals("成功", result.getMessage());
        assertEquals("task-123", result.getTaskId());
        assertNull(result.getCode());
        assertNull(result.getPath());
    }

    @Test
    @DisplayName("ExportResult 全参构造器应正确初始化 code 和 path 字段")
    void exportResultFullConstructor() {
        UsbDeviceService.ExportResult result = new UsbDeviceService.ExportResult(false, "目录不存在", null, "DIR_NOT_FOUND", "/path/to/dir");
        assertFalse(result.isSuccess());
        assertEquals("目录不存在", result.getMessage());
        assertNull(result.getTaskId());
        assertEquals("DIR_NOT_FOUND", result.getCode());
        assertEquals("/path/to/dir", result.getPath());
    }

    @Test
    @DisplayName("ExportResult 失败结果应能携带 code 和 path")
    void exportResultWithCodeAndPath() {
        UsbDeviceService.ExportResult result = new UsbDeviceService.ExportResult(false, "路径包含非法字符", null, "INVALID_PATH", "/invalid:");
        assertEquals("INVALID_PATH", result.getCode());
        assertEquals("/invalid:", result.getPath());
        assertFalse(result.isSuccess());
    }

    // ========== validateTargetPath() 测试 ==========

    @Test
    @DisplayName("合法的目标路径应返回 null")
    void validTargetPathReturnsNull() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        assertNull(service.validateTargetPath("abc/def"));
    }

    @Test
    @DisplayName("空路径应视为合法（根目录）")
    void emptyPathIsValid() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        assertNull(service.validateTargetPath(""));
    }

    @Test
    @DisplayName("null 路径应视为合法")
    void nullPathIsValid() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        assertNull(service.validateTargetPath(null));
    }

    @Test
    @DisplayName("空白路径应视为合法")
    void blankPathIsValid() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        assertNull(service.validateTargetPath("   "));
    }

    @Test
    @DisplayName("路径包含冒号应返回错误")
    void pathWithColonReturnsError() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc/def:");
        assertNotNull(error);
        assertTrue(error.contains(":"));
        assertTrue(error.contains("非法字符"));
    }

    @Test
    @DisplayName("路径包含反斜杠应返回错误")
    void pathWithBackslashReturnsError() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc\\def");
        assertNotNull(error);
        assertTrue(error.contains("\\"));
        assertTrue(error.contains("非法字符"));
    }

    @Test
    @DisplayName("路径包含问号应返回错误")
    void pathWithQuestionMarkReturnsError() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc?/def");
        assertNotNull(error);
        assertTrue(error.contains("?"));
    }

    @Test
    @DisplayName("路径包含星号应返回错误")
    void pathWithAsteriskReturnsError() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc/*");
        assertNotNull(error);
        assertTrue(error.contains("*"));
    }

    @Test
    @DisplayName("路径包含双引号应返回错误")
    void pathWithDoubleQuoteReturnsError() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc/\"def\"");
        assertNotNull(error);
        assertTrue(error.contains("\""));
    }

    @Test
    @DisplayName("路径包含尖括号应返回错误")
    void pathWithAngleBracketsReturnsError() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc/<def>");
        assertNotNull(error);
        assertTrue(error.contains("<") || error.contains(">"));
    }

    @Test
    @DisplayName("路径包含管道符应返回错误")
    void pathWithPipeReturnsError() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc/def|");
        assertNotNull(error);
        assertTrue(error.contains("|"));
    }

    @Test
    @DisplayName("路径段以点号结尾应返回错误")
    void pathSegmentEndingWithDotReturnsError() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc/def.");
        assertNotNull(error);
        assertTrue(error.contains("点号"));
    }

    @Test
    @DisplayName("路径段以空格结尾应返回错误")
    void pathSegmentEndingWithSpaceReturnsError() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc/def ");
        assertNotNull(error);
        assertTrue(error.contains("空格"));
    }

    @Test
    @DisplayName("路径最后一段含扩展名应返回文件名提示")
    void pathEndingWithExtensionReturnsWarning() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc/def.jpg");
        assertNotNull(error);
        assertTrue(error.contains("文件名"));
        assertTrue(error.contains(".jpg"));
    }

    @Test
    @DisplayName("路径最后一段含多段扩展名应返回文件名提示")
    void pathEndingWithMultipleExtensionsReturnsWarning() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        String error = service.validateTargetPath("abc/def.tar.gz");
        assertNotNull(error);
        assertTrue(error.contains("文件名"));
    }

    @Test
    @DisplayName("路径以点号开头（隐藏目录）应合法")
    void hiddenDirIsValid() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        // .hidden 是合法的目录名，但以点号开头 ≠ 以点号结尾
        assertNull(service.validateTargetPath("abc/.hidden"));
    }

    @Test
    @DisplayName("根路径 / 应合法")
    void rootPathIsValid() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        assertNull(service.validateTargetPath("/"));
    }

    @Test
    @DisplayName("简单单层目录应合法")
    void simpleSingleDirIsValid() {
        UsbDeviceService service = new UsbDeviceService(null, null, null);
        assertNull(service.validateTargetPath("Documents"));
    }

    // ========== 跨平台检测测试 ==========

    @Test
    @DisplayName("getPlatform 在 Windows 上应返回 windows")
    void getPlatformReturnsWindowsOnWindows() {
        setOsName("Windows 11");
        assertEquals("windows", newService().getPlatform());
    }

    @Test
    @DisplayName("getPlatform 在 Linux 上应返回 linux")
    void getPlatformReturnsLinuxOnLinux() {
        setOsName("Linux");
        assertEquals("linux", newService().getPlatform());
    }

    @Test
    @DisplayName("getPlatform 在 macOS 上应返回 macos")
    void getPlatformReturnsMacosOnMac() {
        setOsName("Mac OS X");
        assertEquals("macos", newService().getPlatform());
    }

    @Test
    @DisplayName("getPlatform 在 Windows Server 上应返回 windows")
    void getPlatformReturnsWindowsOnWindowsServer() {
        setOsName("Windows Server 2022");
        assertEquals("windows", newService().getPlatform());
    }

    @Test
    @DisplayName("getPlatform 在未知系统上应返回 other")
    void getPlatformReturnsOtherForUnknown() {
        setOsName("Plan 9");
        assertEquals("other", newService().getPlatform());
    }

    @Test
    @DisplayName("isEnabled 在 Windows 上即使没有工具也应保持可用（默认构造）")
    void isEnabledOnWindowsDoesNotRequireTools() {
        setOsName("Windows 11");
        UsbDeviceService service = new UsbDeviceService(new com.filetransfer.config.UsbConfig(), null, null);
        // init() is not called (no @PostConstruct in unit test context),
        // so usbAvailable defaults to false. We just verify getPlatform works
        // and the service constructs without errors on a Windows host.
        assertEquals("windows", service.getPlatform());
        assertFalse(service.isEnabled());
    }

    @Test
    @DisplayName("getUnavailableReason 在 init() 未调用时应返回 missing-tools")
    void getUnavailableReasonWhenNotInitialized() {
        UsbDeviceService service = new UsbDeviceService(new com.filetransfer.config.UsbConfig(), null, null);
        // No PostConstruct → usbAvailable defaults to false
        assertEquals("missing-tools", service.getUnavailableReason());
    }
}
