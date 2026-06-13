package com.filetransfer.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * UsbDeviceService 单元测试
 * 专注于 validateTargetPath() 方法和 ExportResult 类的测试
 */
class UsbDeviceServiceTest {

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
}
