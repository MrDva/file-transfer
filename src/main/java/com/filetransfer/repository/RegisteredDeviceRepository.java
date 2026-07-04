package com.filetransfer.repository;

import com.filetransfer.model.RegisteredDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface RegisteredDeviceRepository extends JpaRepository<RegisteredDevice, String> {

    Optional<RegisteredDevice> findByDeviceId(String deviceId);

    List<RegisteredDevice> findByLastSeenAtAfter(LocalDateTime time);
}
