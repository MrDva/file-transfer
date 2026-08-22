package com.filetransfer.bluetooth;

import com.filetransfer.bluetooth.linux.LinuxBluezAdapter;
import com.filetransfer.bluetooth.macos.MacosBluetoothAdapter;
import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.bluetooth.windows.WindowsBluetoothAdapter;
import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.service.BluetoothCommandExecutor;
import org.junit.jupiter.api.*;
import org.mockito.*;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BluetoothAdapterConfigTest {
    private AnnotationConfigApplicationContext ctx;

    @BeforeEach void setup() {
        ctx = new AnnotationConfigApplicationContext();
        ctx.register(BluetoothAdapterConfig.class);
    }

    @AfterEach void close() { ctx.close(); }

    @Test void windows_returnsWindowsBluetoothAdapter() {
        BluetoothConfig cfg = mock(BluetoothConfig.class);
        when(cfg.isWindows()).thenReturn(true);
        when(cfg.isMac()).thenReturn(false);
        when(cfg.isLinux()).thenReturn(false);

        ctx.getBeanFactory().registerSingleton("bluetoothConfig", cfg);
        ctx.getBeanFactory().registerSingleton("bluetoothCommandExecutor", mock(BluetoothCommandExecutor.class));
        ctx.refresh();

        BluetoothAdapter adapter = ctx.getBean(BluetoothAdapter.class);
        assertInstanceOf(WindowsBluetoothAdapter.class, adapter);
    }

    @Test void mac_returnsMacosBluetoothAdapter() {
        BluetoothConfig cfg = mock(BluetoothConfig.class);
        when(cfg.isWindows()).thenReturn(false);
        when(cfg.isMac()).thenReturn(true);
        when(cfg.isLinux()).thenReturn(false);

        ctx.getBeanFactory().registerSingleton("bluetoothConfig", cfg);
        ctx.getBeanFactory().registerSingleton("bluetoothCommandExecutor", mock(BluetoothCommandExecutor.class));
        ctx.refresh();

        BluetoothAdapter adapter = ctx.getBean(BluetoothAdapter.class);
        assertInstanceOf(MacosBluetoothAdapter.class, adapter);
    }

    @Test void linux_returnsLinuxBluezAdapter() {
        BluetoothConfig cfg = mock(BluetoothConfig.class);
        when(cfg.isWindows()).thenReturn(false);
        when(cfg.isMac()).thenReturn(false);
        when(cfg.isLinux()).thenReturn(true);
        BluetoothCommandExecutor executor = mock(BluetoothCommandExecutor.class);

        ctx.getBeanFactory().registerSingleton("bluetoothConfig", cfg);
        ctx.getBeanFactory().registerSingleton("bluetoothCommandExecutor", executor);
        ctx.refresh();

        BluetoothAdapter adapter = ctx.getBean(BluetoothAdapter.class);
        assertInstanceOf(LinuxBluezAdapter.class, adapter);
    }
}