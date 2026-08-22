package com.filetransfer.bluetooth.windows;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.W32APIOptions;
import com.sun.jna.platform.win32.WinDef;

public interface BluetoothApi extends Library {
    BluetoothApi INSTANCE = Native.load("bluetoothapis", BluetoothApi.class,
        W32APIOptions.DEFAULT_OPTIONS);

    int BluetoothFindFirstRadio(Pointer pFindRadioParams, PointerByReference phRadio);
    int BluetoothFindNextRadio(WinDef.HANDLE hFind, PointerByReference phRadio);
    int BluetoothFindRadioClose(WinDef.HANDLE hFind);

    int BluetoothFindFirstDevice(Pointer pFindDeviceParams, Pointer pbtdi);
    int BluetoothFindNextDevice(WinDef.HANDLE hFind, Pointer pbtdi);
    int BluetoothFindDeviceClose(WinDef.HANDLE hFind);

    int BluetoothGetRadioInfo(WinDef.HANDLE hRadio, Pointer pRadioInfo);

    int BluetoothSendFile(WinDef.HWND hwndParent,
                          Pointer pbta,
                          WinDef.LPCWSTR lpszFile);
}