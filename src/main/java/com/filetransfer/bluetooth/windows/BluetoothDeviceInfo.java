package com.filetransfer.bluetooth.windows;

import com.sun.jna.Structure;
import java.util.List;

public class BluetoothDeviceInfo extends Structure {
    public int dwSize;
    public long address;                 // BLUETOOTH_ADDRESS.ullLong (8 bytes)
    public int ulClassofDevice;
    public int fConnected;
    public int fRemembered;
    public int fAuthenticated;
    public long lastSeen;                // SYSTEMTIME
    public long lastUsed;                // SYSTEMTIME
    public char[] szName = new char[248];// WCHAR[248]
    public BluetoothDeviceInfo() { dwSize = 6800; } // 文档值
    @Override protected List<String> getFieldOrder() {
        return List.of("dwSize","address","ulClassofDevice","fConnected","fRemembered",
            "fAuthenticated","lastSeen","lastUsed","szName");
    }
}