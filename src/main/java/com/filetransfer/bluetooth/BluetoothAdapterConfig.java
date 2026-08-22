package com.filetransfer.bluetooth;

import com.filetransfer.bluetooth.linux.LinuxBluezAdapter;
import com.filetransfer.bluetooth.macos.MacosBluetoothAdapter;
import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.bluetooth.windows.WindowsBluetoothAdapter;
import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.service.BluetoothCommandExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BluetoothAdapterConfig {
    @Bean
    public BluetoothAdapter bluetoothAdapter(BluetoothConfig bluetoothConfig,
                                              BluetoothCommandExecutor commandExecutor) {
        BluetoothConfig cfg = bluetoothConfig;
        if (cfg.isWindows()) {
            return new WindowsBluetoothAdapter(cfg);
        } else if (cfg.isMac()) {
            return new MacosBluetoothAdapter();
        } else {
            return new LinuxBluezAdapter(cfg, commandExecutor);
        }
    }
}