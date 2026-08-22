package com.filetransfer.bluetooth.windows;

import com.sun.jna.Structure;
import java.util.List;

public class BluetoothFindRadioParams extends Structure {
    public int dwSize;
    public BluetoothFindRadioParams() { dwSize = 4; read(); }
    @Override protected List<String> getFieldOrder() { return List.of("dwSize"); }
}