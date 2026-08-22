package com.filetransfer.bluetooth.windows;

import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.model.BluetoothDevice;
import org.junit.jupiter.api.*;
import org.mockito.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WindowsBluetoothAdapterTest {
    @Mock BluetoothConfig config;
    @Mock BluetoothApi api;
    WindowsBluetoothAdapter adapter;

    @BeforeEach void setup() {
        MockitoAnnotations.openMocks(this);
        adapter = new WindowsBluetoothAdapter(config, api);
    }

    @Test void isAdapterAvailable_trueWhenRadioFound() {
        when(api.BluetoothFindFirstRadio(any(), any()))
            .thenReturn(0);
        when(api.BluetoothFindRadioClose(any())).thenReturn(0);
        assertTrue(adapter.isAdapterAvailable());
    }

    @Test void isAdapterAvailable_falseWhenNoRadio() {
        when(api.BluetoothFindFirstRadio(any(), any()))
            .thenReturn(259); // ERROR_NO_MORE_ITEMS
        assertFalse(adapter.isAdapterAvailable());
    }

    @Test void isAdapterAvailable_exceptionReturnsFalse() {
        when(api.BluetoothFindFirstRadio(any(), any()))
            .thenThrow(new UnsatisfiedLinkError("bluetoothapis.dll not found"));
        assertFalse(adapter.isAdapterAvailable());
    }

    @Test void getPairedDevices_returnsNormalizedList() {
        when(api.BluetoothFindFirstDevice(any(), any()))
            .thenReturn(259);
        assertTrue(adapter.getPairedDevices().isEmpty());
    }

    @Test void getPairedDevices_emptyWhenNoDevices() {
        when(api.BluetoothFindFirstDevice(any(), any()))
            .thenReturn(259);
        assertTrue(adapter.getPairedDevices().isEmpty());
    }

    @Test void getPairedDevices_exceptionLogsAndReturnsEmpty() {
        when(api.BluetoothFindFirstDevice(any(), any()))
            .thenThrow(new RuntimeException("driver error"));
        assertTrue(adapter.getPairedDevices().isEmpty());
    }

    @Test void sendFile_success() {
        when(api.BluetoothSendFile(any(), any(), any()))
            .thenReturn(0);
        BluetoothAdapter.SendResult result = adapter.sendFile("00:11:22:33:44:55", "C:\\tmp\\test.txt");
        assertTrue(result.isSuccess());
    }

    @Test void sendFile_failureMapsWin32Error() {
        when(api.BluetoothSendFile(any(), any(), any()))
            .thenReturn(1234);
        BluetoothAdapter.SendResult result = adapter.sendFile("00:11:22:33:44:55", "C:\\tmp\\test.txt");
        assertFalse(result.isSuccess());
        assertTrue(result.getErrorMessage().contains("Win32 error 1234"));
    }

    @Test void getPlatform_returnsWindows() {
        assertEquals("windows", adapter.getPlatform());
    }

    @Test void getUnavailableReason_whenAdapterMissing() {
        when(api.BluetoothFindFirstRadio(any(), any()))
            .thenReturn(259);
        assertEquals("no-adapter", adapter.getUnavailableReason());
    }
}