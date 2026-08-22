package com.filetransfer.bluetooth.linux;

import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.model.BluetoothDevice;
import com.filetransfer.service.BluetoothCommandExecutor;
import org.junit.jupiter.api.*;
import org.mockito.*;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LinuxBluezAdapterTest {
    @Mock BluetoothConfig config;
    @Mock BluetoothCommandExecutor executor;
    LinuxBluezAdapter adapter;

    @BeforeEach void setup() {
        MockitoAnnotations.openMocks(this);
        adapter = new LinuxBluezAdapter(config, executor);
    }

    @Test void isAdapterAvailable_delegates() {
        when(config.isEnabled()).thenReturn(true);
        when(executor.isBluetoothctlAvailable()).thenReturn(true);
        when(executor.isBluetoothAdapterAvailable()).thenReturn(true);
        assertTrue(adapter.isAdapterAvailable());
    }

    @Test void getPairedDevices_parsesAndNormalizes() throws IOException, InterruptedException {
        when(config.isEnabled()).thenReturn(true);
        when(executor.executeBluetoothctl("devices Paired")).thenReturn(List.of(
            "Device AA:BB:CC:DD:EE:FF MyPhone",
            "Device 11:22:33:44:55:66 Headphones"
        ));
        List<BluetoothDevice> devices = adapter.getPairedDevices();
        assertEquals(2, devices.size());
        assertEquals("aa:bb:cc:dd:ee:ff", devices.get(0).getMacAddress()); // 小写
        assertEquals("MyPhone", devices.get(0).getName());
        assertTrue(devices.get(0).isPaired());
    }

    @Test void sendFile_delegatesToExecutor() throws Exception {
        when(config.isEnabled()).thenReturn(true);
        when(executor.getLocalAdapterMac()).thenReturn("00:11:22:33:44:55");
        when(executor.executeObexSend(anyString(), anyString(), anyString()))
            .thenReturn(BluetoothCommandExecutor.ObexSendResult.success());
        BluetoothAdapter.SendResult result = adapter.sendFile("AA:BB:CC:DD:EE:FF", "/tmp/test.txt");
        assertTrue(result.isSuccess());
    }

    @Test void sendFile_failureMapsToError() throws Exception {
        when(config.isEnabled()).thenReturn(true);
        when(executor.getLocalAdapterMac()).thenReturn("00:11:22:33:44:55");
        when(executor.executeObexSend(anyString(), anyString(), anyString()))
            .thenReturn(BluetoothCommandExecutor.ObexSendResult.error("OBEX failed"));
        BluetoothAdapter.SendResult result = adapter.sendFile("AA:BB:CC:DD:EE:FF", "/tmp/test.txt");
        assertFalse(result.isSuccess());
        assertTrue(result.getErrorMessage().contains("OBEX"));
    }

    @Test void getPlatform_and_unavailableReason() {
        when(config.isEnabled()).thenReturn(true);
        when(executor.isBluetoothctlAvailable()).thenReturn(false);
        assertEquals("linux", adapter.getPlatform());
        assertEquals("missing-tools", adapter.getUnavailableReason());
    }
}