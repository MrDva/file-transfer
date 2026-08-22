package com.filetransfer.bluetooth.spi;

public class BluetoothAdapterUnavailableException extends RuntimeException {
    private final String platform;
    private final String reason;
    public BluetoothAdapterUnavailableException(String platform, String reason, String message) {
        super(message);
        this.platform = platform;
        this.reason = reason;
    }
    public String getPlatform() { return platform; }
    public String getReason() { return reason; }
}