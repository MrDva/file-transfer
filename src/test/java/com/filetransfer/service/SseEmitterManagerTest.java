package com.filetransfer.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SseEmitterManager")
class SseEmitterManagerTest {

    private final SseEmitterManager manager = new SseEmitterManager();

    @Test
    @DisplayName("should register emitter for device and return it")
    void shouldRegisterEmitter() {
        SseEmitter emitter = manager.register("dev-001");

        assertNotNull(emitter);
        Map<String, SseEmitter> devices = manager.getConnectedDevices();
        assertTrue(devices.containsKey("dev-001"));
    }

    @Test
    @DisplayName("should replace old emitter when same device re-registers")
    void shouldReplaceOldEmitterOnReRegister() {
        SseEmitter old = manager.register("dev-001");
        SseEmitter newEm = manager.register("dev-001");

        assertNotSame(old, newEm);
        Map<String, SseEmitter> devices = manager.getConnectedDevices();
        assertSame(newEm, devices.get("dev-001"));
    }

    @Test
    @DisplayName("should remove device on unregister")
    void shouldUnregisterDevice() {
        manager.register("dev-001");
        manager.unregister("dev-001");

        assertFalse(manager.getConnectedDevices().containsKey("dev-001"));
    }

    @Test
    @DisplayName("should push message to specific device successfully")
    void shouldPushToDevice() {
        SseEmitter emitter = manager.register("dev-001");

        assertDoesNotThrow(() -> manager.pushToDevice("dev-001", "{\"content\":\"hello\"}"));
    }

    @Test
    @DisplayName("should throw when pushing to unknown device")
    void shouldThrowWhenPushToUnknownDevice() {
        assertThrows(IllegalStateException.class,
                () -> manager.pushToDevice("non-existent", "hello"));
    }

    @Test
    @DisplayName("should push to all connected devices")
    void shouldPushToAll() {
        manager.register("dev-001");
        manager.register("dev-002");

        assertDoesNotThrow(() -> manager.pushToPublic("broadcast message"));
    }

    @Test
    @DisplayName("should return empty map when no devices registered")
    void shouldReturnEmptyWhenNoDevices() {
        assertTrue(manager.getConnectedDevices().isEmpty());
    }
}
