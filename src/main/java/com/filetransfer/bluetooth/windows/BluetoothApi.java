package com.filetransfer.bluetooth.windows;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.WString;

public interface BluetoothApi extends Library {
    BluetoothApi INSTANCE = Native.load("bluetoothapis", BluetoothApi.class);

    int BluetoothFindFirstRadio(Pointer pFindRadioParams, PointerByReference phRadio);
    int BluetoothFindNextRadio(Pointer hFind, PointerByReference phRadio);
    int BluetoothFindRadioClose(Pointer hFind);

    int BluetoothFindFirstDevice(Pointer pFindDeviceParams, Pointer pbtdi);
    int BluetoothFindNextDevice(Pointer hFind, Pointer pbtdi);
    int BluetoothFindDeviceClose(Pointer hFind);

    int BluetoothGetRadioInfo(Pointer hRadio, Pointer pRadioInfo);

    int BluetoothSendFile(Pointer hwndParent,
                          Pointer pbta,
                          WString lpszFile);
}