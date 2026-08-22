package com.filetransfer.bluetooth.windows;

import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.model.BluetoothDevice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Component
public class WindowsBluetoothAdapter implements BluetoothAdapter {
    private static final Logger log = LoggerFactory.getLogger(WindowsBluetoothAdapter.class);
    private final BluetoothConfig config;

    public WindowsBluetoothAdapter(BluetoothConfig config) {
        this.config = config;
    }

    @Override public boolean isAdapterAvailable() { return false; }
    @Override public List<BluetoothDevice> getPairedDevices() { return Collections.emptyList(); }
    @Override public SendResult sendFile(String macAddress, String filePath) {
        return SendResult.error("Windows Bluetooth not yet implemented");
    }
    @Override public String getPlatform() { return "windows"; }
    @Override public String getUnavailableReason() { return "no-adapter"; }
}