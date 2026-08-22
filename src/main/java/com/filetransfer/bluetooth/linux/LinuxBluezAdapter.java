package com.filetransfer.bluetooth.linux;

import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.model.BluetoothDevice;
import com.filetransfer.service.BluetoothCommandExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class LinuxBluezAdapter implements BluetoothAdapter {
    private static final Logger log = LoggerFactory.getLogger(LinuxBluezAdapter.class);
    private final BluetoothConfig config;
    private final BluetoothCommandExecutor executor;
    private static final Pattern DEVICE_PATTERN = Pattern.compile("Device\\s+([0-9A-Fa-f:]{17})\\s+(.+)");

    public LinuxBluezAdapter(BluetoothConfig config, BluetoothCommandExecutor executor) {
        this.config = config;
        this.executor = executor;
    }

    @Override public boolean isAdapterAvailable() {
        return executor.isBluetoothctlAvailable() && executor.isBluetoothAdapterAvailable();
    }

    @Override public List<BluetoothDevice> getPairedDevices() {
        List<BluetoothDevice> devices = new ArrayList<>();
        if (!config.isEnabled()) return devices;
        try {
            List<String> output = executor.executeBluetoothctl("devices Paired");
            for (String line : output) {
                Matcher m = DEVICE_PATTERN.matcher(line.trim());
                if (m.matches()) {
                    String mac = m.group(1).toLowerCase();
                    String name = m.group(2);
                    devices.add(new BluetoothDevice(name, mac, true, null));
                }
            }
        } catch (Exception e) {
            log.error("Failed to get paired devices: {}", e.getMessage());
        }
        return devices;
    }

    @Override public SendResult sendFile(String macAddress, String filePath) {
        try {
            String sourceMac = executor.getLocalAdapterMac();
            BluetoothCommandExecutor.ObexSendResult r = executor.executeObexSend(macAddress, sourceMac, filePath);
            return r.isSuccess() ? SendResult.success() : SendResult.error(r.getErrorMessage());
        } catch (IOException | InterruptedException e) {
            return SendResult.error("蓝牙文件传输失败: " + e.getMessage());
        }
    }

    @Override public String getPlatform() { return "linux"; }
    @Override public String getUnavailableReason() {
        if (!config.isEnabled()) return "disabled";
        if (!executor.isBluetoothctlAvailable()) return "missing-tools";
        return null;
    }
}