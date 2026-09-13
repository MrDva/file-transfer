package com.filetransfer.bluetooth.windows;

import java.util.List;

import com.sun.jna.Pointer;
import com.sun.jna.Structure;

/**
 * Windows BLUETOOTH_DEVICE_SEARCH_PARAMS structure.
 * <pre>
 * typedef struct _BLUETOOTH_DEVICE_SEARCH_PARAMS {
 *   DWORD  dwSize;               // 4
 *   BOOL   fReturnAuthenticated; // 4
 *   BOOL   fReturnRemembered;    // 4
 *   BOOL   fReturnUnknown;       // 4
 *   BOOL   fReturnConnected;     // 4
 *   BOOL   fIssueInquiry;        // 4
 *   UCHAR  cTimeoutMultiplier;   // 1
 *   HANDLE hRadio;               // 8 (64-bit)
 * } BLUETOOTH_DEVICE_SEARCH_PARAMS; // total = 40 (64-bit)
 * </pre>
 */
public class BluetoothDeviceSearchParams extends Structure {
    public int dwSize;
    public int fReturnAuthenticated;
    public int fReturnRemembered;
    public int fReturnUnknown;
    public int fReturnConnected;
    public int fIssueInquiry;
    public byte cTimeoutMultiplier;
    public Pointer hRadio;

    public BluetoothDeviceSearchParams() {
        dwSize = 40; // sizeof(BLUETOOTH_DEVICE_SEARCH_PARAMS) on 64-bit
        fReturnAuthenticated = 1;
        fReturnRemembered = 1;   // paired/remembered
        fReturnUnknown = 0;
        fReturnConnected = 1;    // include connected
        fIssueInquiry = 0;       // don't start a new inquiry, just list remembered
        cTimeoutMultiplier = 0;
        hRadio = null;
    }

    @Override protected List<String> getFieldOrder() {
        return List.of("dwSize", "fReturnAuthenticated", "fReturnRemembered",
            "fReturnUnknown", "fReturnConnected", "fIssueInquiry",
            "cTimeoutMultiplier", "hRadio");
    }
}