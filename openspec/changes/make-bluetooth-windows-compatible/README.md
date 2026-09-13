# make-bluetooth-windows-compatible

Make the Bluetooth module cross-platform: preserve the existing Linux BlueZ path and add a Windows path using JNA (BluetoothFindFirstRadio/BluetoothFindFirstDevice) plus Windows Shell BluetoothSendFile for sending to already-paired devices. macOS gets a graceful-disabled fallback. Web core is unaffected on any platform.
