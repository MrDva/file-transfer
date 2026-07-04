package com.filetransfer.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SseEmitterManager {

    private static final Logger log = LoggerFactory.getLogger(SseEmitterManager.class);
    private static final long SSE_TIMEOUT = 30 * 60 * 1000L; // 30 minutes

    private final Map<String, SseEmitter> deviceEmitters = new ConcurrentHashMap<>();

    public SseEmitter register(String deviceId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        SseEmitter old = deviceEmitters.put(deviceId, emitter);

        if (old != null) {
            try {
                old.complete();
            } catch (Exception e) {
                // ignore
            }
        }

        emitter.onCompletion(() -> {
            log.info("SSE completed for device: {}", deviceId);
            deviceEmitters.remove(deviceId, emitter);
        });

        emitter.onTimeout(() -> {
            log.info("SSE timeout for device: {}", deviceId);
            deviceEmitters.remove(deviceId, emitter);
        });

        emitter.onError(e -> {
            log.warn("SSE error for device {}: {}", deviceId, e.getMessage());
            deviceEmitters.remove(deviceId, emitter);
        });

        return emitter;
    }

    public void unregister(String deviceId) {
        SseEmitter emitter = deviceEmitters.remove(deviceId);
        if (emitter != null) {
            try {
                emitter.complete();
            } catch (Exception e) {
                // ignore
            }
        }
    }

    public void pushToDevice(String deviceId, String data) {
        SseEmitter emitter = deviceEmitters.get(deviceId);
        if (emitter == null) {
            throw new IllegalStateException("No SSE connection for device: " + deviceId);
        }
        try {
            emitter.send(SseEmitter.event().name("message").data(data));
        } catch (IOException e) {
            deviceEmitters.remove(deviceId, emitter);
            throw new IllegalStateException("Failed to push to device " + deviceId + ": " + e.getMessage(), e);
        }
    }

    public void pushToPublic(String data) {
        for (Map.Entry<String, SseEmitter> entry : deviceEmitters.entrySet()) {
            try {
                entry.getValue().send(SseEmitter.event().name("message").data(data));
            } catch (IOException e) {
                log.warn("Failed to push to device {}: {}", entry.getKey(), e.getMessage());
                deviceEmitters.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    public Map<String, SseEmitter> getConnectedDevices() {
        return Map.copyOf(deviceEmitters);
    }
}
