package com.filetransfer.service;

import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.model.BluetoothDevice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class BluetoothService {

    private static final Logger log = LoggerFactory.getLogger(BluetoothService.class);

    private final BluetoothConfig bluetoothConfig;
    private final BluetoothCommandExecutor commandExecutor;
    private final ConcurrentMap<String, TransferTask> transferTasks = new ConcurrentHashMap<>();
    private final AtomicInteger taskIdCounter = new AtomicInteger(0);

    private boolean adapterAvailable = false;
    private boolean bluetoothctlAvailable = false;

    public BluetoothService(BluetoothConfig bluetoothConfig, BluetoothCommandExecutor commandExecutor) {
        this.bluetoothConfig = bluetoothConfig;
        this.commandExecutor = commandExecutor;
        checkBluetoothAvailability();
    }

    /**
     * Check Bluetooth adapter and bluetoothctl availability.
     */
    public void checkBluetoothAvailability() {
        this.bluetoothctlAvailable = commandExecutor.isBluetoothctlAvailable();
        if (this.bluetoothctlAvailable) {
            this.adapterAvailable = commandExecutor.isBluetoothAdapterAvailable();
        } else {
            this.adapterAvailable = false;
        }
    }

    public boolean isAdapterAvailable() {
        return adapterAvailable;
    }

    public boolean isBluetoothctlAvailable() {
        return bluetoothctlAvailable;
    }

    public boolean isEnabled() {
        return bluetoothConfig.isEnabled();
    }

    /**
     * Scan for nearby Bluetooth devices.
     */
    public List<BluetoothDevice> scanDevices() {
        List<BluetoothDevice> devices = new ArrayList<>();
        if (!bluetoothConfig.isEnabled() || !adapterAvailable) {
            return devices;
        }

        try {
            // Start scan via interactive bluetoothctl
            commandExecutor.executeBluetoothctl("scan on");

            // Wait for scan timeout
            Thread.sleep(bluetoothConfig.getScanTimeout() * 1000L);

            // Get all devices found via interactive bluetoothctl
            List<String> output = commandExecutor.executeBluetoothctl("devices");
            Pattern pattern = Pattern.compile("Device\\s+([0-9A-Fa-f:]{17})\\s+(.+)");

            for (String line : output) {
                Matcher matcher = pattern.matcher(line.trim());
                if (matcher.matches()) {
                    String mac = matcher.group(1);
                    String name = matcher.group(2);
                    devices.add(new BluetoothDevice(name, mac, false, null));
                }
            }

            // Stop scan via interactive bluetoothctl
            commandExecutor.executeBluetoothctl("scan off");

        } catch (Exception e) {
            log.error("Bluetooth scan failed: {}", e.getMessage());
        }

        return devices;
    }

    /**
     * Get list of paired Bluetooth devices.
     * Uses 'devices Paired' command via interactive bluetoothctl.
     */
    public List<BluetoothDevice> getPairedDevices() {
        List<BluetoothDevice> devices = new ArrayList<>();
        if (!bluetoothConfig.isEnabled() || !adapterAvailable) {
            return devices;
        }

        try {
            List<String> output = commandExecutor.executeBluetoothctl("devices Paired");
            Pattern pattern = Pattern.compile("Device\\s+([0-9A-Fa-f:]{17})\\s+(.+)");

            for (String line : output) {
                Matcher matcher = pattern.matcher(line.trim());
                if (matcher.matches()) {
                    String mac = matcher.group(1);
                    String name = matcher.group(2);
                    devices.add(new BluetoothDevice(name, mac, true, null));
                }
            }
        } catch (Exception e) {
            log.error("Failed to get paired devices: {}", e.getMessage());
        }

        return devices;
    }

    /**
     * Send a file to a Bluetooth device using obexctl.
     * Flow: obexctl -> connect <mac> -> send <file>
     * Both commands are executed in a single obexctl session.
     */
    public TransferTask sendFile(String macAddress, String filePath) {
        TransferTask task = new TransferTask(
                String.valueOf(taskIdCounter.incrementAndGet()),
                macAddress,
                filePath
        );
        transferTasks.put(task.getTaskId(), task);

        // Start transfer in background thread
        Thread transferThread = new Thread(() -> {
            try {
                task.setStatus("transferring");
                task.setProgress(0);

                log.info("Sending file {} to device {}", filePath, macAddress);

                // Execute connect + send in a single obexctl session
                // obexctl requires interactive mode: connect first, then send
                task.setProgress(20);
                log.info("Connecting to device {} and sending file via obexctl...", macAddress);
                List<String> output = commandExecutor.executeObexctl(
                        "connect " + macAddress,
                        "send " + filePath
                );

                // Analyze output for success/failure
                boolean hasSession = false;
                boolean hasComplete = false;
                boolean hasError = false;
                boolean hasClientProxyError = false;
                boolean hasNoSessionError = false;
                for (String line : output) {
                    String trimmed = line.trim();
                    if (trimmed.contains("Session") || trimmed.contains("session")) {
                        hasSession = true;
                    }
                    if (trimmed.contains("Complete") || trimmed.contains("complete")) {
                        hasComplete = true;
                    }
                    if (trimmed.contains("Error") || trimmed.contains("Failed") || trimmed.contains("failed")) {
                        hasError = true;
                    }
                    if (trimmed.contains("Client proxy not available")) {
                        hasClientProxyError = true;
                    }
                    if (trimmed.contains("No default session available")) {
                        hasNoSessionError = true;
                    }
                }

                if (hasComplete && !hasError) {
                    task.setStatus("done");
                    task.setProgress(100);
                    log.info("File sent successfully to {}", macAddress);
                } else if (hasError || hasClientProxyError || hasNoSessionError) {
                    String errorMsg;
                    if (hasClientProxyError) {
                        errorMsg = "该设备不支持蓝牙文件传输（OBEX）。iPhone 用户请使用局域网（Wi-Fi）传输，或开启 iPhone 个人热点后重试。";
                    } else if (hasNoSessionError) {
                        errorMsg = "无法与设备建立蓝牙 OBEX 会话，请确保设备支持蓝牙文件接收。";
                    } else {
                        errorMsg = "蓝牙文件传输失败: " + String.join("; ", output);
                    }
                    task.setStatus("error");
                    task.setErrorMessage(errorMsg);
                    log.warn("File transfer failed to {}: {}", macAddress, errorMsg);
                } else if (!hasSession) {
                    // No session created - device likely doesn't support OBEX
                    task.setStatus("error");
                    task.setErrorMessage("该设备不支持蓝牙文件传输（OBEX），请使用局域网（Wi-Fi）传输。");
                    log.warn("Device {} does not support OBEX file transfer", macAddress);
                } else {
                    // Session created but no clear completion - assume success
                    task.setStatus("done");
                    task.setProgress(100);
                    log.info("File sent to {} (assumed success, output: {})", macAddress, output);
                }

            } catch (Exception e) {
                task.setStatus("error");
                task.setErrorMessage(e.getMessage());
                log.error("File transfer error: {}", e.getMessage());
            }
        }, "bt-send-" + task.getTaskId());
        transferThread.setDaemon(true);
        transferThread.start();

        return task;
    }

    /**
     * Get transfer task status.
     */
    public TransferTask getTransferStatus(String taskId) {
        return transferTasks.get(taskId);
    }

    /**
     * Cancel an ongoing transfer.
     */
    public boolean cancelTransfer(String taskId) {
        TransferTask task = transferTasks.get(taskId);
        if (task == null || !"transferring".equals(task.getStatus())) {
            return false;
        }

        try {
            commandExecutor.execute("pkill", "-f", "obexctl");
            task.setStatus("cancelled");
            task.setProgress(0);
            return true;
        } catch (IOException | InterruptedException e) {
            log.error("Failed to cancel transfer {}: {}", taskId, e.getMessage());
            return false;
        }
    }

    /**
     * Inner class representing a Bluetooth transfer task.
     */
    public static class TransferTask {
        private final String taskId;
        private final String targetDevice;
        private final String filePath;
        private String status = "pending"; // pending, transferring, done, error, cancelled
        private int progress = 0;
        private String errorMessage;

        public TransferTask(String taskId, String targetDevice, String filePath) {
            this.taskId = taskId;
            this.targetDevice = targetDevice;
            this.filePath = filePath;
        }

        public String getTaskId() {
            return taskId;
        }

        public String getTargetDevice() {
            return targetDevice;
        }

        public String getFilePath() {
            return filePath;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public int getProgress() {
            return progress;
        }

        public void setProgress(int progress) {
            this.progress = progress;
        }

        public String getErrorMessage() {
            return errorMessage;
        }

        public void setErrorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
        }
    }
}
