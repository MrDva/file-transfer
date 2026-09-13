package com.filetransfer.bluetooth.windows;

import java.util.List;

import com.sun.jna.Structure;

/**
 * Windows BLUETOOTH_DEVICE_INFO structure.
 * <pre>
 * typedef struct _BLUETOOTH_DEVICE_INFO {
 *   DWORD             dwSize;           // 4
 *   BLUETOOTH_ADDRESS Address;          // 8
 *   ULONG             ulClassofDevice;  // 4
 *   BOOL              fConnected;       // 4
 *   BOOL              fRemembered;      // 4
 *   BOOL              fAuthenticated;   // 4
 *   SYSTEMTIME        stLastSeen;       // 16
 *   SYSTEMTIME        stLastUsed;       // 16
 *   WCHAR             szName[248];      // 496
 * } BLUETOOTH_DEVICE_INFO;              // total = 556
 * </pre>
 */
public class BluetoothDeviceInfo extends Structure {
    public int dwSize;
    public long address;                 // BLUETOOTH_ADDRESS.ullLong (8 bytes)
    public int ulClassofDevice;
    public int fConnected;
    public int fRemembered;
    public int fAuthenticated;
    public short[] stLastSeen = new short[8];   // SYSTEMTIME = 8 WORDs
    public short[] stLastUsed = new short[8];   // SYSTEMTIME = 8 WORDs
    public char[] szName = new char[248];       // WCHAR[248]

    public BluetoothDeviceInfo() {
        dwSize = 556; // sizeof(BLUETOOTH_DEVICE_INFO)
    }

    @Override protected List<String> getFieldOrder() {
        return List.of("dwSize", "address", "ulClassofDevice", "fConnected", "fRemembered",
            "fAuthenticated", "stLastSeen", "stLastUsed", "szName");
    }
}