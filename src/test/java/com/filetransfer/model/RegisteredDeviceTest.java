package com.filetransfer.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("RegisteredDevice entity")
class RegisteredDeviceTest {

    @Test
    @DisplayName("should create device with constructor and return correct values")
    void shouldCreateDevice() {
        RegisteredDevice device = new RegisteredDevice("abc123", "我的手机");

        assertEquals("abc123", device.getDeviceId());
        assertEquals("我的手机", device.getAlias());
        assertNotNull(device.getCreatedAt());
        assertNotNull(device.getLastSeenAt());
    }

    @Test
    @DisplayName("should allow setting alias after creation")
    void shouldUpdateAlias() {
        RegisteredDevice device = new RegisteredDevice("abc123", "我的手机");
        device.setAlias("办公电脑");

        assertEquals("办公电脑", device.getAlias());
    }

    @Test
    @DisplayName("should allow updating lastSeenAt")
    void shouldUpdateLastSeenAt() {
        RegisteredDevice device = new RegisteredDevice("abc123", "我的手机");
        LocalDateTime later = LocalDateTime.now().plusHours(1);
        device.setLastSeenAt(later);
        assertEquals(later, device.getLastSeenAt());
    }
}
