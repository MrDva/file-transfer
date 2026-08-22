package com.filetransfer.service;

import com.filetransfer.bluetooth.spi.BluetoothAdapter;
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

@Service
public class BluetoothService {
    private static final Logger log = LoggerFactory.getLogger(BluetoothService.class);

    private final BluetoothConfig bluetoothConfig;
    private final BluetoothAdapter adapter;
    private final ConcurrentMap<String, TransferTask> transferTasks = new ConcurrentHashMap<>();
    private final AtomicInteger taskIdCounter = new AtomicInteger(0);
    private boolean adapterAvailable = false;

    public BluetoothService(BluetoothConfig bluetoothConfig, BluetoothAdapter adapter) {
        this.bluetoothConfig = bluetoothConfig;
        this.adapter = adapter;
        this.adapterAvailable = adapter.isAdapterAvailable();
    }

    public boolean isAdapterAvailable() { return adapterAvailable; }

    public boolean isBluetoothctlAvailable() { return adapter.isAdapterAvailable(); }

    public boolean isEnabled() { return bluetoothConfig.isEnabled() && adapterAvailable; }

    public List<BluetoothDevice> scanDevices() {
        if (!isEnabled()) return new ArrayList<>();
        if (!"linux".equals(adapter.getPlatform())) return new ArrayList<>();
        return new ArrayList<>();
    }

    public List<BluetoothDevice> getPairedDevices() {
        if (!isEnabled()) return new ArrayList<>();
        return adapter.getPairedDevices();
    }

    public TransferTask sendFile(String macAddress, String filePath) {
        TransferTask task = new TransferTask(
            String.valueOf(taskIdCounter.incrementAndGet()), macAddress, filePath);
        transferTasks.put(task.getTaskId(), task);

        Thread transferThread = new Thread(() -> {
            try {
                task.setStatus("transferring");
                task.setProgress(0);
                log.info("Sending file {} to device {}", filePath, macAddress);

                BluetoothAdapter.SendResult result = adapter.sendFile(macAddress, filePath);

                if (result.isSuccess()) {
                    task.setStatus("done");
                    task.setProgress(100);
                    log.info("File sent successfully to {}", macAddress);
                } else {
                    task.setStatus("error");
                    task.setErrorMessage(result.getErrorMessage());
                    log.warn("File transfer failed to {}: {}", macAddress, result.getErrorMessage());
                }
            } catch (Exception e) {
                task.setStatus("error");
                task.setErrorMessage("蓝牙文件传输失败: " + e.getMessage());
                log.error("File transfer error: {}", e.getMessage());
            }
        }, "bt-send-" + task.getTaskId());
        transferThread.setDaemon(true);
        transferThread.start();
        return task;
    }

    public TransferTask getTransferStatus(String taskId) { return transferTasks.get(taskId); }

    public boolean cancelTransfer(String taskId) {
        TransferTask task = transferTasks.get(taskId);
        if (task == null || !"transferring".equals(task.getStatus())) return false;
        try {
            if ("linux".equals(adapter.getPlatform())) {
                new ProcessBuilder("pkill", "-f", "obex-send.py").start().waitFor();
            }
            task.setStatus("cancelled");
            task.setProgress(0);
            return true;
        } catch (IOException | InterruptedException e) {
            log.error("Failed to cancel transfer {}: {}", taskId, e.getMessage());
            return false;
        }
    }

    public static class TransferTask {
        private final String taskId;
        private final String targetDevice;
        private final String filePath;
        private String status = "pending";
        private int progress = 0;
        private String errorMessage;

        public TransferTask(String taskId, String targetDevice, String filePath) {
            this.taskId = taskId; this.targetDevice = targetDevice; this.filePath = filePath;
        }
        public String getTaskId() { return taskId; }
        public String getTargetDevice() { return targetDevice; }
        public String getFilePath() { return filePath; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public int getProgress() { return progress; }
        public void setProgress(int progress) { this.progress = progress; }
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    }
}