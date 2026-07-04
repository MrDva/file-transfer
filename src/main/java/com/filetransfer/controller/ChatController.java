package com.filetransfer.controller;

import com.filetransfer.model.ChatMessage;
import com.filetransfer.model.RegisteredDevice;
import com.filetransfer.service.ChatService;
import com.filetransfer.service.SseEmitterManager;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;
    private final SseEmitterManager sseEmitterManager;

    public ChatController(ChatService chatService, SseEmitterManager sseEmitterManager) {
        this.chatService = chatService;
        this.sseEmitterManager = sseEmitterManager;
    }

    @PostMapping("/register")
    public ResponseEntity<RegisteredDevice> registerDevice(@RequestBody Map<String, String> body) {
        String deviceId = body.get("deviceId");
        String alias = body.get("alias");
        if (deviceId == null || deviceId.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        if (alias == null || alias.isBlank()) {
            alias = deviceId;
        }
        RegisteredDevice device = chatService.registerOrUpdateDevice(deviceId, alias);
        return ResponseEntity.ok(device);
    }

    @PostMapping("/send")
    public ResponseEntity<ChatMessage> sendMessage(@RequestBody Map<String, String> body) {
        String senderDeviceId = body.get("senderDeviceId");
        String senderAlias = body.get("senderAlias");
        String content = body.get("content");
        String targetDeviceId = body.get("targetDeviceId");

        if (senderDeviceId == null || content == null) {
            return ResponseEntity.badRequest().build();
        }
        if (senderAlias == null) {
            senderAlias = senderDeviceId;
        }

        ChatMessage message = chatService.sendMessage(senderDeviceId, senderAlias, content, targetDeviceId);
        return ResponseEntity.ok(message);
    }

    @GetMapping("/events")
    public SseEmitter streamEvents(@RequestParam("deviceId") String deviceId) {
        return sseEmitterManager.register(deviceId);
    }

    @GetMapping("/messages")
    public ResponseEntity<List<ChatMessage>> getMessages(
            @RequestParam("type") String type,
            @RequestParam(value = "deviceId", required = false) String deviceId,
            @RequestParam(value = "with", required = false) String withDeviceId,
            @RequestParam(value = "offset", defaultValue = "0") int offset,
            @RequestParam(value = "limit", defaultValue = "50") int limit) {

        if ("private".equals(type)) {
            if (deviceId == null || withDeviceId == null) {
                return ResponseEntity.badRequest().build();
            }
            return ResponseEntity.ok(chatService.getPrivateMessages(deviceId, withDeviceId, offset, limit));
        }

        return ResponseEntity.ok(chatService.getPublicMessages(offset, limit));
    }

    @GetMapping("/devices")
    public ResponseEntity<List<RegisteredDevice>> getOnlineDevices() {
        return ResponseEntity.ok(chatService.getOnlineDevices());
    }

    @PostMapping("/heartbeat")
    public ResponseEntity<Void> heartbeat(@RequestBody Map<String, String> body) {
        String deviceId = body.get("deviceId");
        if (deviceId != null) {
            chatService.handleHeartbeat(deviceId);
        }
        return ResponseEntity.ok().build();
    }
}
