package com.filetransfer.repository;

import com.filetransfer.model.RegisteredDevice;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@DisplayName("RegisteredDeviceRepository")
class RegisteredDeviceRepositoryTest {

    @Autowired
    private RegisteredDeviceRepository repository;

    @Test
    @DisplayName("should save and find device by deviceId")
    void shouldFindByDeviceId() {
        RegisteredDevice device = new RegisteredDevice("dev-001", "我的手机");
        repository.save(device);

        Optional<RegisteredDevice> found = repository.findByDeviceId("dev-001");

        assertTrue(found.isPresent());
        assertEquals("我的手机", found.get().getAlias());
    }

    @Test
    @DisplayName("should find devices seen after given time")
    void shouldFindByLastSeenAtAfter() {
        RegisteredDevice device = new RegisteredDevice("dev-001", "我的手机");
        repository.save(device);

        LocalDateTime past = LocalDateTime.now().minusMinutes(5);
        var online = repository.findByLastSeenAtAfter(past);

        assertEquals(1, online.size());
        assertEquals("dev-001", online.get(0).getDeviceId());
    }

    @Test
    @DisplayName("should return empty optional when device not found")
    void shouldReturnEmptyWhenNotFound() {
        Optional<RegisteredDevice> found = repository.findByDeviceId("non-existent");
        assertFalse(found.isPresent());
    }

    @Test
    @DisplayName("should return empty list when no devices seen after given time")
    void shouldReturnEmptyWhenNoRecentDevices() {
        LocalDateTime future = LocalDateTime.now().plusDays(1);
        var online = repository.findByLastSeenAtAfter(future);
        assertTrue(online.isEmpty());
    }
}
