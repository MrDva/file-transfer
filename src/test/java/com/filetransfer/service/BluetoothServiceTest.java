package com.filetransfer.service;

import com.filetransfer.config.BluetoothConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BluetoothServiceTest {

    @Mock
    private BluetoothConfig bluetoothConfig;

    @Mock
    private BluetoothCommandExecutor commandExecutor;

    private BluetoothService bluetoothService;

    @BeforeEach
    void setUp() {
        lenient().when(bluetoothConfig.isEnabled()).thenReturn(true);
        lenient().when(commandExecutor.isBluetoothctlAvailable()).thenReturn(true);
        lenient().when(commandExecutor.isBluetoothAdapterAvailable()).thenReturn(true);
        bluetoothService = new BluetoothService(bluetoothConfig, commandExecutor);
    }

    @Test
    @DisplayName("should send file successfully via D-Bus")
    void shouldSendFileSuccessfully() throws Exception {
        // Given
        String targetMac = "AA:BB:CC:DD:EE:FF";
        String sourceMac = "00:11:22:33:44:55";
        String filePath = "/tmp/test-file.txt";
        String sessionPath = "/org/bluez/obex/client/session10";

        lenient().when(commandExecutor.getLocalAdapterMac()).thenReturn(sourceMac);
        lenient().when(commandExecutor.executeGdbusCreateSession(targetMac, sourceMac)).thenReturn(sessionPath);
        lenient().when(commandExecutor.executeGdbusSendFile(sessionPath, filePath)).thenReturn(true);

        // When
        BluetoothService.TransferTask task = bluetoothService.sendFile(targetMac, filePath);

        // Then - wait for async completion
        Thread.sleep(500);
        assertEquals("done", task.getStatus());
        assertEquals(100, task.getProgress());
    }

    @Test
    @DisplayName("should return error when local adapter MAC cannot be retrieved")
    void shouldErrorWhenNoLocalMac() throws Exception {
        // Given
        lenient().when(commandExecutor.getLocalAdapterMac()).thenThrow(new IOException("No Bluetooth controller found"));

        // When
        BluetoothService.TransferTask task = bluetoothService.sendFile("AA:BB:CC:DD:EE:FF", "/tmp/test.txt");

        // Then
        Thread.sleep(500);
        assertEquals("error", task.getStatus());
        assertNotNull(task.getErrorMessage());
        assertTrue(task.getErrorMessage().contains("无法获取本机蓝牙适配器地址"));
    }

    @Test
    @DisplayName("should return error when CreateSession fails")
    void shouldErrorWhenCreateSessionFails() throws Exception {
        // Given
        String targetMac = "AA:BB:CC:DD:EE:FF";
        String sourceMac = "00:11:22:33:44:55";

        lenient().when(commandExecutor.getLocalAdapterMac()).thenReturn(sourceMac);
        lenient().when(commandExecutor.executeGdbusCreateSession(targetMac, sourceMac))
                .thenThrow(new IOException("CreateSession failed: device not supported"));

        // When
        BluetoothService.TransferTask task = bluetoothService.sendFile(targetMac, "/tmp/test.txt");

        // Then
        Thread.sleep(500);
        assertEquals("error", task.getStatus());
        assertTrue(task.getErrorMessage().contains("OBEX"));
    }

    @Test
    @DisplayName("should return error when SendFile fails")
    void shouldErrorWhenSendFileFails() throws Exception {
        // Given
        String targetMac = "AA:BB:CC:DD:EE:FF";
        String sourceMac = "00:11:22:33:44:55";
        String sessionPath = "/org/bluez/obex/client/session10";

        lenient().when(commandExecutor.getLocalAdapterMac()).thenReturn(sourceMac);
        lenient().when(commandExecutor.executeGdbusCreateSession(targetMac, sourceMac)).thenReturn(sessionPath);
        lenient().when(commandExecutor.executeGdbusSendFile(sessionPath, "/tmp/test.txt"))
                .thenThrow(new IOException("Send failed: file not found"));

        // When
        BluetoothService.TransferTask task = bluetoothService.sendFile(targetMac, "/tmp/test.txt");

        // Then
        Thread.sleep(500);
        assertEquals("error", task.getStatus());
        assertTrue(task.getErrorMessage().contains("蓝牙文件传输失败"));
    }

    @Test
    @DisplayName("should return error when gdbus is not available")
    void shouldErrorWhenGdbusNotAvailable() throws Exception {
        // Given
        String targetMac = "AA:BB:CC:DD:EE:FF";

        lenient().when(commandExecutor.getLocalAdapterMac()).thenThrow(new IOException("gdbus tool not available"));

        // When
        BluetoothService.TransferTask task = bluetoothService.sendFile(targetMac, "/tmp/test.txt");

        // Then
        Thread.sleep(500);
        assertEquals("error", task.getStatus());
    }

    @Test
    @DisplayName("should create a transfer task")
    void shouldCancelTransfer() throws Exception {
        // Given
        String targetMac = "AA:BB:CC:DD:EE:FF";
        lenient().when(commandExecutor.getLocalAdapterMac()).thenThrow(new IOException("slow"));

        // When - create a transfer task directly
        BluetoothService.TransferTask task = bluetoothService.sendFile(targetMac, "/tmp/test.txt");

        // Then - it should be trackable
        assertNotNull(task.getTaskId());

        // Wait and check it went to error
        Thread.sleep(500);
        assertEquals("error", task.getStatus());
    }
}
