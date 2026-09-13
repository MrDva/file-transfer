package com.filetransfer.bluetooth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.filetransfer.bluetooth.linux.LinuxBluezAdapter;
import com.filetransfer.bluetooth.macos.MacosBluetoothAdapter;
import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.bluetooth.windows.WindowsBluetoothAdapter;
import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.service.BluetoothCommandExecutor;

@Configuration
public class BluetoothAdapterConfig {
    @Bean
    @Primary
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