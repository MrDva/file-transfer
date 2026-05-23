package com.filetransfer.model;

/**
 * USB 设备信息模型类
 * 表示通过 USB 连接的设备，包括 USB 存储设备和 MTP 设备
 */
public class UsbDevice {

    private String id;
    private String name;
    private String mountPoint;
    private String deviceType; // MTP 或 STORAGE
    private Long totalSpace;
    private Long usedSpace;
    private String fileSystem;
    private boolean isMounted;

    public UsbDevice() {
    }

    public UsbDevice(String id, String name, String mountPoint, String deviceType) {
        this.id = id;
        this.name = name;
        this.mountPoint = mountPoint;
        this.deviceType = deviceType;
        this.isMounted = true;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getMountPoint() {
        return mountPoint;
    }

    public void setMountPoint(String mountPoint) {
        this.mountPoint = mountPoint;
    }

    public String getDeviceType() {
        return deviceType;
    }

    public void setDeviceType(String deviceType) {
        this.deviceType = deviceType;
    }

    public Long getTotalSpace() {
        return totalSpace;
    }

    public void setTotalSpace(Long totalSpace) {
        this.totalSpace = totalSpace;
    }

    public Long getUsedSpace() {
        return usedSpace;
    }

    public void setUsedSpace(Long usedSpace) {
        this.usedSpace = usedSpace;
    }

    public String getFileSystem() {
        return fileSystem;
    }

    public void setFileSystem(String fileSystem) {
        this.fileSystem = fileSystem;
    }

    public boolean isMounted() {
        return isMounted;
    }

    public void setMounted(boolean mounted) {
        isMounted = mounted;
    }

    public Long getAvailableSpace() {
        if (totalSpace != null && usedSpace != null) {
            return totalSpace - usedSpace;
        }
        return null;
    }
}
