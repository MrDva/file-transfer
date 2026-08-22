package com.filetransfer.bluetooth.macos;

import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.model.BluetoothDevice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;

@Component
public class MacosBluetoothAdapter implements BluetoothAdapter {
    private static final Logger log = LoggerFactory.getLogger(MacosBluetoothAdapter.class);

    @Override public boolean isAdapterAvailable() {
        try {
            Process p = new ProcessBuilder("system_profiler", "SPBluetoothDataType").start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.contains("Bluetooth") || line.contains("Apple")) return true;
                }
            }
            return p.waitFor() == 0;
        } catch (Exception e) {
            log.debug("macOS Bluetooth probe failed: {}", e.getMessage());
            return false;
        }
    }

    @Override public List<BluetoothDevice> getPairedDevices() {
        return Collections.emptyList();
    }

    @Override public SendResult sendFile(String macAddress, String filePath) {
        return SendResult.error("macOS 上蓝牙文件发送暂不支持");
    }

    @Override public String getPlatform() { return "macos"; }
    @Override public String getUnavailableReason() {
        return isAdapterAvailable() ? "unsupported" : "missing-tools";
    }
}