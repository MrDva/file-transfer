package com.filetransfer.bluetooth.windows;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.model.BluetoothDevice;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;

@Component
public class WindowsBluetoothAdapter implements BluetoothAdapter {
    private static final Logger log = LoggerFactory.getLogger(WindowsBluetoothAdapter.class);
    private final BluetoothApi api;
    private final BluetoothConfig config;

    @Autowired
    public WindowsBluetoothAdapter(BluetoothConfig config) {
        this(config, BluetoothApi.INSTANCE);
    }

    /** Test seam: inject a mock BluetoothApi. */
    WindowsBluetoothAdapter(BluetoothConfig config, BluetoothApi api) {
        this.config = config;
        this.api = api;
    }

    @Override public boolean isAdapterAvailable() {
        BluetoothFindRadioParams p = new BluetoothFindRadioParams();
        p.write();
        PointerByReference hRadio = new PointerByReference();
        try {
            // BluetoothFindFirstRadio returns HBLUETOOTH_RADIO_FIND (HANDLE);
            // NULL means no radio found.
            Pointer handle = api.BluetoothFindFirstRadio(p.getPointer(), hRadio);
            if (handle == null) return false;
            api.BluetoothFindRadioClose(handle);
            return true;
        } catch (Throwable t) {
            log.warn("Windows Bluetooth adapter probe failed: {}", t.getMessage());
            return false;
        }
    }

    @Override public List<BluetoothDevice> getPairedDevices() {
        List<BluetoothDevice> result = new ArrayList<>();
        BluetoothDeviceSearchParams p = new BluetoothDeviceSearchParams();
        BluetoothDeviceInfo info = new BluetoothDeviceInfo();
        p.write();
        info.write();
        PointerByReference hFind = new PointerByReference();
        try {
            // BluetoothFindFirstDevice returns a HANDLE (NULL if no devices found),
            // NOT an HRESULT. Non-NULL means the first device was found.
            Pointer handle = api.BluetoothFindFirstDevice(p.getPointer(), info.getPointer());
            if (handle == null) return result;
            hFind.setValue(handle);
            do {
                info.read();
                String mac = parseMac(info.address);
                String name = new String(info.szName).trim();
                result.add(new BluetoothDevice(name.isEmpty() ? "Bluetooth Device" : name, mac, true, null));
                info = new BluetoothDeviceInfo();
                info.write();
                // BluetoothFindNextDevice returns BOOL: TRUE (non-zero) = found, FALSE = done
            } while (api.BluetoothFindNextDevice(hFind.getValue(), info.getPointer()) != 0);
        } catch (Throwable t) {
            log.warn("Windows paired-device enumeration failed: {}", t.getMessage());
        } finally {
            if (hFind.getValue() != null) api.BluetoothFindDeviceClose(hFind.getValue());
        }
        return result;
    }

    @Override public SendResult sendFile(String mac, String filePath) {
        byte[] macBytes = parseMacBytes(mac);
        if (macBytes == null) return SendResult.error("Invalid MAC address: " + mac);
        BluetoothAddress addr = new BluetoothAddress(macBytes);
        addr.write();
        // JNA WString converts Java String to LPWSTR for Unicode APIs
        int hr = api.BluetoothSendFile(null, addr.getPointer(),
            new com.sun.jna.WString(Paths.get(filePath).toAbsolutePath().toString()));
        if (hr == 0) return SendResult.success();
        return SendResult.error("BluetoothSendFile failed: Win32 error " + hr
            + " (file=" + filePath + ")");
    }

    @Override public String getPlatform() { return "windows"; }
    @Override public String getUnavailableReason() { return isAdapterAvailable() ? null : "no-adapter"; }

    // ---- Helpers ----
    private String parseMac(long address) {
        long b = address;
        return String.format("%02x:%02x:%02x:%02x:%02x:%02x",
            (b) & 0xFF, (b >>> 8) & 0xFF, (b >>> 16) & 0xFF,
            (b >>> 24) & 0xFF, (b >>> 32) & 0xFF, (b >>> 40) & 0xFF);
    }
    private byte[] parseMacBytes(String mac) {
        try {
            String[] parts = mac.split(":");
            if (parts.length != 6) return null;
            byte[] bytes = new byte[6];
            for (int i = 0; i < 6; i++) bytes[i] = (byte) Integer.parseInt(parts[i], 16);
            return bytes;
        } catch (Exception e) { return null; }
    }
}