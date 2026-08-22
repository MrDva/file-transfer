package com.filetransfer.bluetooth.macos;

import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.model.BluetoothDevice;
import org.junit.jupiter.api.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MacosBluetoothAdapterTest {
    MacosBluetoothAdapter adapter = new MacosBluetoothAdapter();

    @Test void isAdapterAvailable_returnsBoolean() {
        boolean result = adapter.isAdapterAvailable();
        assertNotNull(result);
    }

    @Test void getPairedDevices_returnsEmpty() {
        List<BluetoothDevice> devices = adapter.getPairedDevices();
        assertNotNull(devices);
        assertTrue(devices.isEmpty());
    }

    @Test void sendFile_returnsUnsupportedError() {
        BluetoothAdapter.SendResult result = adapter.sendFile("AA:BB:CC:DD:EE:FF", "/tmp/test.txt");
        assertFalse(result.isSuccess());
        assertTrue(result.getErrorMessage().contains("macOS"));
    }

    @Test void getPlatform_returnsMacos() {
        assertEquals("macos", adapter.getPlatform());
    }
}