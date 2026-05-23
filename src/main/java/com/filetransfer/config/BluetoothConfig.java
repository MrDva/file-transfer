package com.filetransfer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "bluetooth")
public class BluetoothConfig {

    private boolean enabled = true;
    private String receiveDir = "/tmp/obexd";
    private boolean autoReceive = true;
    private int scanTimeout = 10;
    private long pollInterval = 5000;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getReceiveDir() {
        return receiveDir;
    }

    public void setReceiveDir(String receiveDir) {
        this.receiveDir = receiveDir;
    }

    public boolean isAutoReceive() {
        return autoReceive;
    }

    public void setAutoReceive(boolean autoReceive) {
        this.autoReceive = autoReceive;
    }

    public int getScanTimeout() {
        return scanTimeout;
    }

    public void setScanTimeout(int scanTimeout) {
        this.scanTimeout = scanTimeout;
    }

    public long getPollInterval() {
        return pollInterval;
    }

    public void setPollInterval(long pollInterval) {
        this.pollInterval = pollInterval;
    }
}
