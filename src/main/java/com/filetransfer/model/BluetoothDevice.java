package com.filetransfer.model;

public class BluetoothDevice {

    private String name;
    private String macAddress;
    private boolean paired;
    private Integer rssi;

    public BluetoothDevice() {
    }

    public BluetoothDevice(String name, String macAddress, boolean paired, Integer rssi) {
        this.name = name;
        this.macAddress = macAddress;
        this.paired = paired;
        this.rssi = rssi;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getMacAddress() {
        return macAddress;
    }

    public void setMacAddress(String macAddress) {
        this.macAddress = macAddress;
    }

    public boolean isPaired() {
        return paired;
    }

    public void setPaired(boolean paired) {
        this.paired = paired;
    }

    public Integer getRssi() {
        return rssi;
    }

    public void setRssi(Integer rssi) {
        this.rssi = rssi;
    }
}
