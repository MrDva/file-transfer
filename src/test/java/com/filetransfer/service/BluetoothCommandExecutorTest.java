package com.filetransfer.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class BluetoothCommandExecutorTest {

    private BluetoothCommandExecutor executor;

    @BeforeEach
    void setUp() {
        executor = new BluetoothCommandExecutor();
    }

    @Test
    @DisplayName("should parse local adapter MAC from bluetoothctl show output")
    void shouldParseLocalAdapterMac() {
        // Given: simulated output of 'bluetoothctl show'
        List<String> mockOutput = List.of(
                "Controller 00:11:22:33:44:55",
                "\tName: my-pc",
                "\tPowered: yes",
                "\tDiscoverable: no",
                "\tPairable: yes"
        );

        // When
        String mac = executor.parseLocalAdapterMac(mockOutput);

        // Then
        assertEquals("00:11:22:33:44:55", mac);
    }

    @Test
    @DisplayName("should throw exception when no Controller line found")
    void shouldThrowWhenNoControllerLine() {
        // Given
        List<String> mockOutput = List.of("No controller found", "Powered: yes");

        // When & Then
        assertThrows(IllegalStateException.class, () -> {
            executor.parseLocalAdapterMac(mockOutput);
        });
    }

    @Test
    @DisplayName("should parse session path from gdbus CreateSession output")
    void shouldParseSessionPath() {
        // Given
        List<String> mockOutput = List.of("('/org/bluez/obex/client/session10',)");

        // When
        String path = executor.parseSessionPath(mockOutput);

        // Then
        assertEquals("/org/bluez/obex/client/session10", path);
    }

    @Test
    @DisplayName("should throw exception when session path not found in gdbus output")
    void shouldThrowWhenNoSessionPath() {
        // Given
        List<String> mockOutput = List.of("Error: Connection refused");

        // When & Then
        assertThrows(IllegalStateException.class, () -> {
            executor.parseSessionPath(mockOutput);
        });
    }

    @Test
    @DisplayName("should detect 'complete' status in gdbus SendFile output")
    void shouldDetectSendFileComplete() {
        // Given
        List<String> mockOutput = List.of("({'Status': 'complete', 'Path': '/path/to/file'},)");

        // When
        boolean isComplete = executor.isSendFileComplete(mockOutput);

        // Then
        assertTrue(isComplete);
    }

    @Test
    @DisplayName("should detect error status in gdbus SendFile output")
    void shouldDetectSendFileError() {
        // Given
        List<String> mockOutput = List.of("({'Status': 'error', 'Path': '/path/to/file'},)");

        // When
        boolean isComplete = executor.isSendFileComplete(mockOutput);

        // Then
        assertFalse(isComplete);
    }

    @Test
    @DisplayName("should return false for empty output")
    void shouldReturnFalseForEmptyOutput() {
        // Given
        List<String> mockOutput = List.of();

        // When
        boolean isComplete = executor.isSendFileComplete(mockOutput);

        // Then
        assertFalse(isComplete);
    }
}
