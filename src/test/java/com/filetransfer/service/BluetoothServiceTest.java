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
    @DisplayName("should send file successfully via Python D-Bus script")
    void shouldSendFileSuccessfully() throws Exception {
        // Given
        String targetMac = "AA:BB:CC:DD:EE:FF";
        String sourceMac = "00:11:22:33:44:55";
        String filePath = "/tmp/test-file.txt";

        lenient().when(commandExecutor.getLocalAdapterMac()).thenReturn(sourceMac);
        lenient().when(commandExecutor.executeObexSend(targetMac, sourceMac, filePath))
                .thenReturn(BluetoothCommandExecutor.ObexSendResult.success());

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
    @DisplayName("should return error when executeObexSend returns error")
    void shouldErrorWhenObexSendFails() throws Exception {
        // Given
        String targetMac = "AA:BB:CC:DD:EE:FF";
        String sourceMac = "00:11:22:33:44:55";
        String filePath = "/tmp/test.txt";

        lenient().when(commandExecutor.getLocalAdapterMac()).thenReturn(sourceMac);
        lenient().when(commandExecutor.executeObexSend(targetMac, sourceMac, filePath))
                .thenReturn(BluetoothCommandExecutor.ObexSendResult.error("该设备不支持蓝牙文件传输（OBEX）。"));

        // When
        BluetoothService.TransferTask task = bluetoothService.sendFile(targetMac, filePath);

        // Then
        Thread.sleep(500);
        assertEquals("error", task.getStatus());
        assertTrue(task.getErrorMessage().contains("OBEX"));
    }

    @Test
    @DisplayName("should return error when executeObexSend throws exception")
    void shouldErrorWhenObexSendThrows() throws Exception {
        // Given
        String targetMac = "AA:BB:CC:DD:EE:FF";
        String sourceMac = "00:11:22:33:44:55";
        String filePath = "/tmp/test.txt";

        lenient().when(commandExecutor.getLocalAdapterMac()).thenReturn(sourceMac);
        lenient().when(commandExecutor.executeObexSend(targetMac, sourceMac, filePath))
                .thenThrow(new RuntimeException("Script execution failed"));

        // When
        BluetoothService.TransferTask task = bluetoothService.sendFile(targetMac, filePath);

        // Then
        Thread.sleep(500);
        assertEquals("error", task.getStatus());
        assertTrue(task.getErrorMessage().contains("蓝牙文件传输失败"));
    }

    @Test
    @DisplayName("should create and track a transfer task that errors on MAC failure")
    void shouldCreateTaskAndErrorOnMacFailure() throws Exception {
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
