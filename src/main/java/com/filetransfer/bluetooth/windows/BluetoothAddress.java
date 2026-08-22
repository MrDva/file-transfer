package com.filetransfer.bluetooth.windows;

import com.sun.jna.Structure;
import java.util.List;

public class BluetoothAddress extends Structure {
    public long ullLong;  // 8 bytes; low 6 bytes = MAC
    public BluetoothAddress() {}
    public BluetoothAddress(byte[] mac) {
        ullLong = ((long)(mac[0] & 0xFF))
                | ((long)(mac[1] & 0xFF) << 8)
                | ((long)(mac[2] & 0xFF) << 16)
                | ((long)(mac[3] & 0xFF) << 24)
                | ((long)(mac[4] & 0xFF) << 32)
                | ((long)(mac[5] & 0xFF) << 40);
        write();
    }
    public String toString() {
        long b = ullLong;
        return String.format("%02x:%02x:%02x:%02x:%02x:%02x",
            (b) & 0xFF, (b >>> 8) & 0xFF, (b >>> 16) & 0xFF,
            (b >>> 24) & 0xFF, (b >>> 32) & 0xFF, (b >>> 40) & 0xFF);
    }
    @Override protected List<String> getFieldOrder() { return List.of("ullLong"); }
}