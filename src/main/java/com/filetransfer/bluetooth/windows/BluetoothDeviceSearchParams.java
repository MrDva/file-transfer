package com.filetransfer.bluetooth.windows;

import com.sun.jna.Structure;
import java.util.List;

public class BluetoothDeviceSearchParams extends Structure {
    public int dwSize;
    public int fReturnAuthenticated;
    public int fReturnRemembered;
    public int fReturnUnknown;
    public int fReturnConnected;
    public BluetoothDeviceSearchParams() {
        dwSize = 4 * 5;
        fReturnAuthenticated = 1;
        fReturnRemembered = 1;   // paired/remembered
        fReturnUnknown = 0;
        fReturnConnected = 1;    // include connected
        read();
    }
    @Override protected List<String> getFieldOrder() {
        return List.of("dwSize","fReturnAuthenticated","fReturnRemembered","fReturnUnknown","fReturnConnected");
    }
}