package com.filetransfer.service;

import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.model.BluetoothDevice;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BluetoothServiceTest {

    @Mock BluetoothConfig config;
    @Mock BluetoothAdapter adapter;
    BluetoothService service;

    @BeforeEach void setUp() {
        lenient().when(config.isEnabled()).thenReturn(true);
        lenient().when(adapter.isAdapterAvailable()).thenReturn(true);
        lenient().when(adapter.getPlatform()).thenReturn("linux");
        service = new BluetoothService(config, adapter);
    }

    @Test @DisplayName("should send file successfully via adapter")
    void shouldSendFileSuccessfully() throws Exception {
        when(adapter.sendFile(anyString(), anyString()))
            .thenReturn(BluetoothAdapter.SendResult.success());
        var task = service.sendFile("AA:BB:CC:DD:EE:FF", "/tmp/test-file.txt");
        Thread.sleep(500);
        assertEquals("done", task.getStatus());
        assertEquals(100, task.getProgress());
    }

    @Test @DisplayName("should error when adapter returns error")
    void shouldErrorWhenAdapterFails() throws Exception {
        when(adapter.sendFile(anyString(), anyString()))
            .thenReturn(BluetoothAdapter.SendResult.error("OBEX failed"));
        var task = service.sendFile("AA:BB:CC:DD:EE:FF", "/tmp/test.txt");
        Thread.sleep(500);
        assertEquals("error", task.getStatus());
        assertTrue(task.getErrorMessage().contains("OBEX"));
    }

    @Test @DisplayName("should error when adapter throws exception")
    void shouldErrorWhenAdapterThrows() throws Exception {
        when(adapter.sendFile(anyString(), anyString()))
            .thenThrow(new RuntimeException("Adapter failed"));
        var task = service.sendFile("AA:BB:CC:DD:EE:FF", "/tmp/test.txt");
        Thread.sleep(500);
        assertEquals("error", task.getStatus());
        assertTrue(task.getErrorMessage().contains("蓝牙文件传输失败"));
    }

    @Test @DisplayName("should create task and error on adapter failure")
    void shouldCreateTaskAndErrorOnAdapterFailure() throws Exception {
        when(adapter.sendFile(anyString(), anyString()))
            .thenThrow(new RuntimeException("slow"));
        var task = service.sendFile("AA:BB:CC:DD:EE:FF", "/tmp/test.txt");
        Thread.sleep(500);
        assertEquals("error", task.getStatus());
    }

    @Test @DisplayName("should return paired devices from adapter")
    void shouldReturnPairedDevicesFromAdapter() {
        when(adapter.getPairedDevices()).thenReturn(List.of(
            new BluetoothDevice("Phone", "aa:bb:cc:dd:ee:ff", true, null)
        ));
        assertEquals(1, service.getPairedDevices().size());
    }

    @Test @DisplayName("scanDevices returns empty on non-Linux")
    void scanDevices_returnsEmptyOnNonLinux() {
        when(adapter.getPlatform()).thenReturn("windows");
        assertTrue(service.scanDevices().isEmpty());
    }
}