package com.filetransfer.bluetooth.spi;

import com.filetransfer.model.BluetoothDevice;
import java.util.List;

public interface BluetoothAdapter {
    boolean isAdapterAvailable();
    List<BluetoothDevice> getPairedDevices();
    SendResult sendFile(String macAddress, String filePath);
    String getPlatform();
    String getUnavailableReason();

    final class SendResult {
        private final boolean success;
        private final String errorMessage;
        private SendResult(boolean success, String errorMessage) {
            this.success = success; this.errorMessage = errorMessage;
        }
        public static SendResult success() { return new SendResult(true, null); }
        public static SendResult error(String msg) { return new SendResult(false, msg); }
        public boolean isSuccess() { return success; }
        public String getErrorMessage() { return errorMessage; }
    }
}