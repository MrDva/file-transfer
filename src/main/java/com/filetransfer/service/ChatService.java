package com.filetransfer.service;

import com.filetransfer.model.ChatMessage;
import com.filetransfer.model.RegisteredDevice;
import com.filetransfer.repository.ChatMessageRepository;
import com.filetransfer.repository.RegisteredDeviceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int ONLINE_TIMEOUT_MINUTES = 5;

    private final ChatMessageRepository chatMessageRepository;
    private final RegisteredDeviceRepository registeredDeviceRepository;
    private final SseEmitterManager sseEmitterManager;

    public ChatService(ChatMessageRepository chatMessageRepository,
                       RegisteredDeviceRepository registeredDeviceRepository,
                       SseEmitterManager sseEmitterManager) {
        this.chatMessageRepository = chatMessageRepository;
        this.registeredDeviceRepository = registeredDeviceRepository;
        this.sseEmitterManager = sseEmitterManager;
    }

    public ChatMessage sendMessage(String senderDeviceId, String senderAlias,
                                   String content, String targetDeviceId) {
        String messageType = (targetDeviceId == null) ? "public" : "private";
        ChatMessage message = new ChatMessage(senderDeviceId, senderAlias,
                targetDeviceId, content, messageType);
        ChatMessage saved = chatMessageRepository.save(message);

        String jsonPayload = formatMessageJson(saved);

        if (targetDeviceId == null) {
            sseEmitterManager.pushToPublic(jsonPayload);
        } else {
            // Push to both sender and target
            try {
                sseEmitterManager.pushToDevice(targetDeviceId, jsonPayload);
            } catch (IllegalStateException e) {
                log.warn("Target device {} not connected", targetDeviceId);
            }
            try {
                sseEmitterManager.pushToDevice(senderDeviceId, jsonPayload);
            } catch (IllegalStateException e) {
                log.warn("Sender device {} not connected", senderDeviceId);
            }
        }

        return saved;
    }

    public List<ChatMessage> getPublicMessages(int offset, int limit) {
        if (limit <= 0) limit = DEFAULT_PAGE_SIZE;
        return chatMessageRepository.findPublicMessages(PageRequest.of(offset / limit, limit));
    }

    public List<ChatMessage> getPrivateMessages(String device1, String device2, int offset, int limit) {
        if (limit <= 0) limit = DEFAULT_PAGE_SIZE;
        return chatMessageRepository.findPrivateMessagesBetween(device1, device2,
                PageRequest.of(offset / limit, limit));
    }

    public RegisteredDevice registerOrUpdateDevice(String deviceId, String alias) {
        RegisteredDevice device = registeredDeviceRepository.findByDeviceId(deviceId)
                .orElse(new RegisteredDevice(deviceId, alias));
        device.setAlias(alias);
        device.setLastSeenAt(LocalDateTime.now());
        return registeredDeviceRepository.save(device);
    }

    public List<RegisteredDevice> getOnlineDevices() {
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(ONLINE_TIMEOUT_MINUTES);
        return registeredDeviceRepository.findByLastSeenAtAfter(threshold);
    }

    public void handleHeartbeat(String deviceId) {
        RegisteredDevice device = registeredDeviceRepository.findByDeviceId(deviceId).orElse(null);
        if (device != null) {
            device.setLastSeenAt(LocalDateTime.now());
            registeredDeviceRepository.save(device);
        }
    }

    private String formatMessageJson(ChatMessage msg) {
        return String.format(
                "{\"id\":%d,\"senderDeviceId\":\"%s\",\"senderAlias\":\"%s\"," +
                "\"targetDeviceId\":%s,\"content\":\"%s\",\"messageType\":\"%s\",\"createdAt\":\"%s\"}",
                msg.getId(),
                escapeJson(msg.getSenderDeviceId()),
                escapeJson(msg.getSenderAlias()),
                msg.getTargetDeviceId() == null ? "null" : "\"" + escapeJson(msg.getTargetDeviceId()) + "\"",
                escapeJson(msg.getContent()),
                msg.getMessageType(),
                msg.getCreatedAt().toString()
        );
    }

    private String escapeJson(String s) {
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
