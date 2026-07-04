---
change: add-chat-functionality
design-doc: docs/superpowers/specs/2026-07-04-add-chat-functionality-design.md
base-ref: 1a59cea82378ee344876f73ba4bc5428565e37da
archived-with: 2026-07-04-add-chat-functionality
---

# 文字通信功能实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** 为局域网文件传输应用新增设备间文字通信能力，支持公共聊天室和点对点私聊

**Architecture:** SSE 实时推送 + JPA 消息持久化，设备通过 localStorage 识别，无需账号

**Tech Stack:** Spring Boot 3.2.5, JPA/H2, SSE (SseEmitter), Bootstrap 5 + vanilla JS

archived-with: 2026-07-04-add-chat-functionality
---

## 文件清单

### 新建文件

| 文件 | 职责 |
|------|------|
| `src/main/java/com/filetransfer/model/RegisteredDevice.java` | 设备注册实体 |
| `src/main/java/com/filetransfer/model/ChatMessage.java` | 消息实体 |
| `src/main/java/com/filetransfer/repository/RegisteredDeviceRepository.java` | 设备数据访问 |
| `src/main/java/com/filetransfer/repository/ChatMessageRepository.java` | 消息数据访问 |
| `src/main/java/com/filetransfer/service/SseEmitterManager.java` | SSE 推送管理 |
| `src/main/java/com/filetransfer/service/ChatService.java` | 聊天业务逻辑 |
| `src/main/java/com/filetransfer/controller/ChatController.java` | 聊天 API 控制器 |

### 修改文件

| 文件 | 修改内容 |
|------|---------|
| `src/main/resources/templates/index.html` | 添加浮动聊天框 UI + 聊天 js 脚本 |

archived-with: 2026-07-04-add-chat-functionality
---

### Task 1: 创建 RegisteredDevice 实体

**Files:**
- Create: `src/main/java/com/filetransfer/model/RegisteredDevice.java`

- [x] **Step 1: 创建 RegisteredDevice.java**

```java
package com.filetransfer.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "registered_device")
public class RegisteredDevice {

    @Id
    private String deviceId;

    @Column(nullable = false)
    private String alias;

    @Column(nullable = false)
    private LocalDateTime lastSeenAt;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public RegisteredDevice() {}

    public RegisteredDevice(String deviceId, String alias) {
        this.deviceId = deviceId;
        this.alias = alias;
        this.lastSeenAt = LocalDateTime.now();
        this.createdAt = LocalDateTime.now();
    }

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
    public String getAlias() { return alias; }
    public void setAlias(String alias) { this.alias = alias; }
    public LocalDateTime getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(LocalDateTime lastSeenAt) { this.lastSeenAt = lastSeenAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
```

- [x] **Step 2: Commit**

```bash
git add src/main/java/com/filetransfer/model/RegisteredDevice.java
git commit -m "feat(chat): add RegisteredDevice entity"
```

archived-with: 2026-07-04-add-chat-functionality
---

### Task 2: 创建 ChatMessage 实体

**Files:**
- Create: `src/main/java/com/filetransfer/model/ChatMessage.java`

- [x] **Step 1: 创建 ChatMessage.java**

```java
package com.filetransfer.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "chat_message")
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String senderDeviceId;

    @Column(nullable = false, length = 100)
    private String senderAlias;

    @Column(length = 50)
    private String targetDeviceId;

    @Column(nullable = false, length = 2000)
    private String content;

    @Column(nullable = false, length = 10)
    private String messageType;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public ChatMessage() {}

    public ChatMessage(String senderDeviceId, String senderAlias, String targetDeviceId,
                       String content, String messageType) {
        this.senderDeviceId = senderDeviceId;
        this.senderAlias = senderAlias;
        this.targetDeviceId = targetDeviceId;
        this.content = content;
        this.messageType = messageType;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getSenderDeviceId() { return senderDeviceId; }
    public void setSenderDeviceId(String senderDeviceId) { this.senderDeviceId = senderDeviceId; }
    public String getSenderAlias() { return senderAlias; }
    public void setSenderAlias(String senderAlias) { this.senderAlias = senderAlias; }
    public String getTargetDeviceId() { return targetDeviceId; }
    public void setTargetDeviceId(String targetDeviceId) { this.targetDeviceId = targetDeviceId; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getMessageType() { return messageType; }
    public void setMessageType(String messageType) { this.messageType = messageType; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
```

- [x] **Step 2: Commit**

```bash
git add src/main/java/com/filetransfer/model/ChatMessage.java
git commit -m "feat(chat): add ChatMessage entity"
```

archived-with: 2026-07-04-add-chat-functionality
---

### Task 3: 创建 RegisteredDeviceRepository

**Files:**
- Create: `src/main/java/com/filetransfer/repository/RegisteredDeviceRepository.java`

- [x] **Step 1: 创建 RegisteredDeviceRepository.java**

```java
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

    List<RegisteredDevice> findByLastSeenAtAfterOrderByLastSeenAtDesc(LocalDateTime after);
}
```

- [x] **Step 2: Commit**

```bash
git add src/main/java/com/filetransfer/repository/RegisteredDeviceRepository.java
git commit -m "feat(chat): add RegisteredDeviceRepository"
```

archived-with: 2026-07-04-add-chat-functionality
---

### Task 4: 创建 ChatMessageRepository（含分页查询）

**Files:**
- Create: `src/main/java/com/filetransfer/repository/ChatMessageRepository.java`

- [x] **Step 1: 创建 ChatMessageRepository.java**

```java
package com.filetransfer.repository;

import com.filetransfer.model.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    @Query("SELECT m FROM ChatMessage m WHERE m.messageType = 'public' ORDER BY m.createdAt DESC")
    List<ChatMessage> findPublicMessages(Pageable pageable);

    @Query("SELECT m FROM ChatMessage m WHERE m.messageType = 'private' AND " +
           "((m.senderDeviceId = :deviceId1 AND m.targetDeviceId = :deviceId2) OR " +
           "(m.senderDeviceId = :deviceId2 AND m.targetDeviceId = :deviceId1)) " +
           "ORDER BY m.createdAt DESC")
    List<ChatMessage> findPrivateMessages(@Param("deviceId1") String deviceId1,
                                          @Param("deviceId2") String deviceId2,
                                          Pageable pageable);

    @Query("SELECT COUNT(m) FROM ChatMessage m WHERE m.messageType = 'public'")
    long countPublicMessages();

    @Query("SELECT COUNT(m) FROM ChatMessage m WHERE m.messageType = 'private' AND " +
           "((m.senderDeviceId = :deviceId1 AND m.targetDeviceId = :deviceId2) OR " +
           "(m.senderDeviceId = :deviceId2 AND m.targetDeviceId = :deviceId1))")
    long countPrivateMessages(@Param("deviceId1") String deviceId1,
                              @Param("deviceId2") String deviceId2);
}
```

- [x] **Step 2: Commit**

```bash
git add src/main/java/com/filetransfer/repository/ChatMessageRepository.java
git commit -m "feat(chat): add ChatMessageRepository with pagination queries"
```

archived-with: 2026-07-04-add-chat-functionality
---

### Task 5: 创建 SseEmitterManager（SSE 推送管理）

**Files:**
- Create: `src/main/java/com/filetransfer/service/SseEmitterManager.java`

- [x] **Step 1: 创建 SseEmitterManager.java**

```java
package com.filetransfer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SseEmitterManager {

    private final Map<String, SseEmitter> emitters = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    public SseEmitterManager() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.objectMapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    public SseEmitter createEmitter(String deviceId) {
        // Remove existing emitter for this device if any
        removeEmitter(deviceId);

        SseEmitter emitter = new SseEmitter(1800000L); // 30 min timeout

        emitters.put(deviceId, emitter);

        emitter.onCompletion(() -> removeEmitter(deviceId));
        emitter.onTimeout(() -> removeEmitter(deviceId));
        emitter.onError(e -> removeEmitter(deviceId));

        return emitter;
    }

    public void pushToDevice(String deviceId, Object data) {
        SseEmitter emitter = emitters.get(deviceId);
        if (emitter != null) {
            try {
                String json = objectMapper.writeValueAsString(data);
                emitter.send(SseEmitter.event()
                        .name("message")
                        .data(json));
            } catch (IOException e) {
                removeEmitter(deviceId);
            }
        }
    }

    public void pushToPublic(Object data) {
        emitters.forEach((deviceId, emitter) -> {
            try {
                String json = objectMapper.writeValueAsString(data);
                emitter.send(SseEmitter.event()
                        .name("message")
                        .data(json));
            } catch (IOException e) {
                removeEmitter(deviceId);
            }
        });
    }

    public void sendConnectedEvent(String deviceId) {
        SseEmitter emitter = emitters.get(deviceId);
        if (emitter != null) {
            try {
                emitter.send(SseEmitter.event()
                        .name("connected")
                        .data("{\"status\":\"connected\"}"));
            } catch (IOException e) {
                removeEmitter(deviceId);
            }
        }
    }

    private void removeEmitter(String deviceId) {
        SseEmitter emitter = emitters.remove(deviceId);
        if (emitter != null) {
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        }
    }

    public int getActiveConnections() {
        return emitters.size();
    }
}
```

- [x] **Step 2: Commit**

```bash
git add src/main/java/com/filetransfer/service/SseEmitterManager.java
git commit -m "feat(chat): add SseEmitterManager for SSE push management"
```

archived-with: 2026-07-04-add-chat-functionality
---

### Task 6: 创建 ChatService

**Files:**
- Create: `src/main/java/com/filetransfer/service/ChatService.java`

- [x] **Step 1: 创建 ChatService.java**

```java
package com.filetransfer.service;

import com.filetransfer.model.ChatMessage;
import com.filetransfer.model.RegisteredDevice;
import com.filetransfer.repository.ChatMessageRepository;
import com.filetransfer.repository.RegisteredDeviceRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ChatService {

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

    /**
     * Send a message. If public, push to all. If private, push to sender + target.
     */
    public ChatMessage sendMessage(String senderDeviceId, String senderAlias,
                                    String targetDeviceId, String content, String messageType) {
        ChatMessage message = new ChatMessage(
                senderDeviceId, senderAlias, targetDeviceId, content, messageType
        );
        message = chatMessageRepository.save(message);

        // SSE push
        if ("public".equals(messageType)) {
            sseEmitterManager.pushToPublic(message);
        } else {
            // Push to sender
            sseEmitterManager.pushToDevice(senderDeviceId, message);
            // Push to target
            if (targetDeviceId != null && !targetDeviceId.isEmpty()) {
                sseEmitterManager.pushToDevice(targetDeviceId, message);
            }
        }

        return message;
    }

    /**
     * Get public messages with pagination.
     */
    public List<ChatMessage> getPublicMessages(int offset, int limit) {
        if (limit <= 0) limit = 50;
        int page = offset / limit;
        return chatMessageRepository.findPublicMessages(PageRequest.of(page, limit));
    }

    /**
     * Get private messages between two devices with pagination.
     */
    public List<ChatMessage> getPrivateMessages(String deviceId1, String deviceId2,
                                                  int offset, int limit) {
        if (limit <= 0) limit = 50;
        int page = offset / limit;
        return chatMessageRepository.findPrivateMessages(deviceId1, deviceId2, PageRequest.of(page, limit));
    }

    public long countPublicMessages() {
        return chatMessageRepository.countPublicMessages();
    }

    public long countPrivateMessages(String deviceId1, String deviceId2) {
        return chatMessageRepository.countPrivateMessages(deviceId1, deviceId2);
    }

    /**
     * Register a new device or identify an existing one.
     */
    public RegisteredDevice registerDevice(String deviceId, String alias) {
        if (deviceId != null && !deviceId.isEmpty()) {
            // Existing device
            Optional<RegisteredDevice> existing = registeredDeviceRepository.findByDeviceId(deviceId);
            if (existing.isPresent()) {
                RegisteredDevice device = existing.get();
                if (alias != null && !alias.isEmpty() && !alias.equals(device.getAlias())) {
                    device.setAlias(alias);
                }
                device.setLastSeenAt(LocalDateTime.now());
                return registeredDeviceRepository.save(device);
            }
        }
        // New device
        String newDeviceId = UUID.randomUUID().toString().substring(0, 8);
        String defaultAlias = (alias != null && !alias.isEmpty()) ? alias : "设备-" + newDeviceId;
        RegisteredDevice device = new RegisteredDevice(newDeviceId, defaultAlias);
        return registeredDeviceRepository.save(device);
    }

    /**
     * Update heartbeat timestamp.
     */
    public void heartbeat(String deviceId) {
        registeredDeviceRepository.findByDeviceId(deviceId).ifPresent(device -> {
            device.setLastSeenAt(LocalDateTime.now());
            registeredDeviceRepository.save(device);
        });
    }

    /**
     * Get devices active within the last 2 minutes.
     */
    public List<RegisteredDevice> getOnlineDevices() {
        LocalDateTime twoMinutesAgo = LocalDateTime.now().minusMinutes(2);
        return registeredDeviceRepository.findByLastSeenAtAfterOrderByLastSeenAtDesc(twoMinutesAgo);
    }
}
```

- [x] **Step 2: Commit**

```bash
git add src/main/java/com/filetransfer/service/ChatService.java
git commit -m "feat(chat): add ChatService with send, query, register, heartbeat"
```

archived-with: 2026-07-04-add-chat-functionality
---

### Task 7: 创建 ChatController（完整 API）

**Files:**
- Create: `src/main/java/com/filetransfer/controller/ChatController.java`

- [x] **Step 1: 创建 ChatController.java**

```java
package com.filetransfer.controller;

import com.filetransfer.model.ChatMessage;
import com.filetransfer.model.RegisteredDevice;
import com.filetransfer.service.ChatService;
import com.filetransfer.service.SseEmitterManager;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;
    private final SseEmitterManager sseEmitterManager;

    public ChatController(ChatService chatService, SseEmitterManager sseEmitterManager) {
        this.chatService = chatService;
        this.sseEmitterManager = sseEmitterManager;
    }

    /**
     * Register or identify a device.
     */
    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        String deviceId = body.get("deviceId");
        String alias = body.get("alias");
        RegisteredDevice device = chatService.registerDevice(deviceId, alias);

        Map<String, Object> result = new HashMap<>();
        result.put("deviceId", device.getDeviceId());
        result.put("alias", device.getAlias());
        return ResponseEntity.ok(result);
    }

    /**
     * Send a message.
     */
    @PostMapping("/send")
    public ResponseEntity<?> sendMessage(@RequestBody Map<String, String> body) {
        String senderDeviceId = body.get("senderDeviceId");
        String senderAlias = body.get("senderAlias");
        String content = body.get("content");
        String type = body.get("type");
        String targetDeviceId = body.get("targetDeviceId");

        if (senderDeviceId == null || senderDeviceId.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "senderDeviceId is required"));
        }
        if (content == null || content.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "content is required"));
        }
        if (type == null || type.isEmpty()) {
            type = "public";
        }
        if ("private".equals(type) && (targetDeviceId == null || targetDeviceId.isEmpty())) {
            return ResponseEntity.badRequest().body(Map.of("error", "targetDeviceId is required for private messages"));
        }

        ChatMessage message = chatService.sendMessage(
                senderDeviceId, senderAlias,
                "private".equals(type) ? targetDeviceId : null,
                content, type
        );

        return ResponseEntity.ok(message);
    }

    /**
     * SSE events stream.
     */
    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe(@RequestParam String deviceId) {
        SseEmitter emitter = sseEmitterManager.createEmitter(deviceId);
        sseEmitterManager.sendConnectedEvent(deviceId);
        return emitter;
    }

    /**
     * Get message history.
     */
    @GetMapping("/messages")
    public ResponseEntity<Map<String, Object>> getMessages(
            @RequestParam(defaultValue = "public") String type,
            @RequestParam(required = false) String with,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(required = false) String deviceId) {

        Map<String, Object> result = new HashMap<>();

        if ("private".equals(type)) {
            if (with == null || with.isEmpty() || deviceId == null || deviceId.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "deviceId and 'with' params are required for private messages"));
            }
            List<ChatMessage> messages = chatService.getPrivateMessages(deviceId, with, offset, limit);
            result.put("messages", messages);
            result.put("hasMore", (offset + limit) < chatService.countPrivateMessages(deviceId, with));
        } else {
            List<ChatMessage> messages = chatService.getPublicMessages(offset, limit);
            result.put("messages", messages);
            result.put("hasMore", (offset + limit) < chatService.countPublicMessages());
        }

        return ResponseEntity.ok(result);
    }

    /**
     * Get online devices (excluding self).
     */
    @GetMapping("/devices")
    public ResponseEntity<List<Map<String, Object>>> getDevices(
            @RequestParam(required = false) String excludeDeviceId) {

        List<RegisteredDevice> online = chatService.getOnlineDevices();
        List<Map<String, Object>> result = online.stream()
                .filter(d -> excludeDeviceId == null || !d.getDeviceId().equals(excludeDeviceId))
                .map(d -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("deviceId", d.getDeviceId());
                    m.put("alias", d.getAlias());
                    m.put("lastSeenAt", d.getLastSeenAt());
                    return m;
                })
                .collect(Collectors.toList());

        return ResponseEntity.ok(result);
    }

    /**
     * Heartbeat.
     */
    @PostMapping("/heartbeat")
    public ResponseEntity<Map<String, Object>> heartbeat(@RequestBody Map<String, String> body) {
        String deviceId = body.get("deviceId");
        if (deviceId != null) {
            chatService.heartbeat(deviceId);
        }
        return ResponseEntity.ok(Map.of("success", true));
    }
}
```

- [x] **Step 2: Commit**

```bash
git add src/main/java/com/filetransfer/controller/ChatController.java
git commit -m "feat(chat): add ChatController with all chat REST API endpoints"
```

archived-with: 2026-07-04-add-chat-functionality
---

### Task 8: 前端 — 添加浮动聊天框 UI 到 index.html

**Files:**
- Modify: `src/main/resources/templates/index.html`

- [x] **Step 1: 在 `</head>` 前添加聊天框 CSS**

在现有的 `</style>` 和 `</head>` 之间添加浮动聊天框样式：

```html
    /* Chat floating window */
    .chat-toggle {
        position: fixed;
        bottom: 20px;
        right: 20px;
        z-index: 1050;
        width: 60px;
        height: 60px;
        border-radius: 50%;
        font-size: 24px;
        box-shadow: 0 4px 12px rgba(0,0,0,0.3);
        display: flex;
        align-items: center;
        justify-content: center;
        cursor: pointer;
        border: none;
    }
    .chat-box {
        position: fixed;
        bottom: 90px;
        right: 20px;
        z-index: 1050;
        width: 380px;
        height: 500px;
        background: #fff;
        border-radius: 12px;
        box-shadow: 0 4px 20px rgba(0,0,0,0.2);
        display: none;
        flex-direction: column;
        overflow: hidden;
    }
    .chat-box.show {
        display: flex;
    }
    .chat-header {
        padding: 12px 16px;
        background: #0d6efd;
        color: #fff;
        display: flex;
        justify-content: space-between;
        align-items: center;
        cursor: pointer;
    }
    .chat-header h6 {
        margin: 0;
    }
    .chat-tabs .nav-link {
        padding: 6px 12px;
        font-size: 13px;
    }
    .chat-messages {
        flex: 1;
        overflow-y: auto;
        padding: 10px;
        background: #f8f9fa;
    }
    .chat-msg {
        margin-bottom: 10px;
        padding: 8px 12px;
        border-radius: 8px;
        max-width: 80%;
        word-wrap: break-word;
    }
    .chat-msg.sent {
        background: #0d6efd;
        color: #fff;
        margin-left: auto;
    }
    .chat-msg.received {
        background: #e9ecef;
        color: #333;
        margin-right: auto;
    }
    .chat-msg .msg-sender {
        font-size: 11px;
        font-weight: 600;
        margin-bottom: 2px;
        opacity: 0.8;
    }
    .chat-msg .msg-time {
        font-size: 10px;
        opacity: 0.6;
        margin-top: 2px;
    }
    .chat-msg .msg-type-badge {
        font-size: 9px;
        padding: 1px 5px;
        border-radius: 4px;
        margin-left: 4px;
        background: rgba(0,0,0,0.1);
    }
    .chat-input-area {
        padding: 10px;
        border-top: 1px solid #dee2e6;
        background: #fff;
    }
    .chat-input-row {
        display: flex;
        gap: 8px;
    }
    .chat-input-row input {
        flex: 1;
    }
    .chat-target-select {
        font-size: 12px;
        margin-bottom: 6px;
    }
    .chat-devices {
        max-height: 150px;
        overflow-y: auto;
        border-bottom: 1px solid #dee2e6;
        padding: 8px;
        display: none;
    }
    .chat-devices.show {
        display: block;
    }
    .device-item {
        padding: 6px 10px;
        cursor: pointer;
        border-radius: 6px;
        font-size: 13px;
        display: flex;
        align-items: center;
        gap: 6px;
    }
    .device-item:hover {
        background: #e9ecef;
    }
    .device-item.active {
        background: #cfe2ff;
    }
    .device-online-dot {
        width: 8px;
        height: 8px;
        border-radius: 50%;
        background: #198754;
        display: inline-block;
    }
    .load-more {
        text-align: center;
        padding: 8px;
        font-size: 12px;
        color: #0d6efd;
        cursor: pointer;
    }
    .load-more:hover {
        text-decoration: underline;
    }
```

- [x] **Step 2: 在 `</footer>` 之前添加聊天框 HTML**

在 `<footer>` 结束标签之前添加：

```html
    <!-- Chat toggle button -->
    <button class="btn btn-primary chat-toggle" id="chatToggleBtn" title="聊天">💬</button>

    <!-- Chat box -->
    <div class="chat-box" id="chatBox">
        <div class="chat-header" id="chatHeader">
            <h6>💬 聊天</h6>
            <div>
                <small id="chatStatus">未连接</small>
                <button class="btn btn-sm btn-light ms-2" id="chatCloseBtn" style="padding:0 6px;">✕</button>
            </div>
        </div>
        <ul class="nav nav-tabs chat-tabs" id="chatTabs">
            <li class="nav-item"><a class="nav-link active" data-bs-toggle="tab" href="#chatPublic">公共</a></li>
            <li class="nav-item"><a class="nav-link" data-bs-toggle="tab" href="#chatPrivate">私聊</a></li>
        </ul>
        <div class="tab-content">
            <div class="tab-pane fade show active" id="chatPublic">
                <div class="chat-messages" id="publicMessages">
                    <div class="text-center text-muted py-4" style="font-size:13px;">加载中...</div>
                </div>
                <div class="chat-input-area">
                    <div class="chat-input-row">
                        <input type="text" class="form-control form-control-sm" id="publicMsgInput" placeholder="输入消息...">
                        <button class="btn btn-primary btn-sm" id="publicSendBtn">发送</button>
                    </div>
                </div>
            </div>
            <div class="tab-pane fade" id="chatPrivate">
                <div class="chat-devices" id="deviceList"></div>
                <div class="chat-messages" id="privateMessages">
                    <div class="text-center text-muted py-4" style="font-size:13px;">请选择一个设备开始私聊</div>
                </div>
                <div class="chat-input-area">
                    <div class="chat-target-select" id="privateTargetLabel">
                        私聊对象: <strong id="privateTargetName">未选择</strong>
                    </div>
                    <div class="chat-input-row">
                        <input type="text" class="form-control form-control-sm" id="privateMsgInput" placeholder="输入私聊消息..." disabled>
                        <button class="btn btn-primary btn-sm" id="privateSendBtn" disabled>发送</button>
                    </div>
                </div>
            </div>
        </div>
    </div>
```

- [x] **Step 3: 在 `</body>` 前添加聊天 JavaScript**

在 `</body>` 之前、Bootstrap JS 之后，添加完整的聊天脚本：

```html
    <script>
    // ===== Chat Module =====
    const ChatApp = (() => {
        // State
        let myDeviceId = null;
        let myAlias = null;
        let eventSource = null;
        let lastMsgId = 0;
        let privateTargetDeviceId = null;
        let privateTargetAlias = null;
        let publicLoading = false;
        let privateLoading = false;
        let publicHasMore = true;
        let privateHasMore = true;
        let heartbeatInterval = null;
        let deviceListInterval = null;
        const PUBLIC_PAGE_SIZE = 50;

        // DOM refs
        const chatBox = document.getElementById('chatBox');
        const publicMessages = document.getElementById('publicMessages');
        const privateMessages = document.getElementById('privateMessages');
        const publicInput = document.getElementById('publicMsgInput');
        const publicSendBtn = document.getElementById('publicSendBtn');
        const privateInput = document.getElementById('privateMsgInput');
        const privateSendBtn = document.getElementById('privateSendBtn');
        const deviceListEl = document.getElementById('deviceList');
        const privateTargetName = document.getElementById('privateTargetName');
        const chatStatus = document.getElementById('chatStatus');
        const chatToggleBtn = document.getElementById('chatToggleBtn');
        const chatCloseBtn = document.getElementById('chatCloseBtn');

        // === Init ===
        async function init() {
            // Load identity from localStorage
            myDeviceId = localStorage.getItem('chat_deviceId');
            myAlias = localStorage.getItem('chat_alias') || '';

            // Register
            try {
                const resp = await fetch('/api/chat/register', {
                    method: 'POST',
                    headers: {'Content-Type': 'application/json'},
                    body: JSON.stringify({deviceId: myDeviceId, alias: myAlias})
                });
                const data = await resp.json();
                myDeviceId = data.deviceId;
                myAlias = data.alias;
                localStorage.setItem('chat_deviceId', myDeviceId);
                localStorage.setItem('chat_alias', myAlias);

                // Setup alias editing
                setupAliasPrompt();

                // Connect SSE
                connectSSE();
                // Heartbeat
                startHeartbeat();
                // Device list refresh
                startDeviceListRefresh();
                // Load public messages
                loadPublicMessages();
            } catch (e) {
                chatStatus.textContent = '离线';
                console.error('Chat init error:', e);
            }
        }

        function setupAliasPrompt() {
            if (!myAlias || myAlias === '设备-' + myDeviceId) {
                const alias = prompt('请输入您的设备别名（例如：我的手机、办公电脑）：', myAlias || '');
                if (alias && alias.trim()) {
                    updateAlias(alias.trim());
                }
            }
        }

        async function updateAlias(newAlias) {
            try {
                const resp = await fetch('/api/chat/register', {
                    method: 'POST',
                    headers: {'Content-Type': 'application/json'},
                    body: JSON.stringify({deviceId: myDeviceId, alias: newAlias})
                });
                const data = await resp.json();
                myAlias = data.alias;
                localStorage.setItem('chat_alias', myAlias);
            } catch (e) {
                console.error('Alias update error:', e);
            }
        }

        // === SSE ===
        function connectSSE() {
            if (eventSource) {
                eventSource.close();
            }
            eventSource = new EventSource('/api/chat/events?deviceId=' + myDeviceId);
            chatStatus.textContent = '已连接';

            eventSource.addEventListener('connected', () => {
                chatStatus.textContent = '已连接';
            });

            eventSource.addEventListener('message', (e) => {
                try {
                    const msg = JSON.parse(e.data);
                    if (msg.id > lastMsgId) lastMsgId = msg.id;
                    displayMessage(msg);
                } catch (err) {
                    console.error('Parse SSE message error:', err);
                }
            });

            eventSource.onerror = () => {
                chatStatus.textContent = '重连中...';
                // EventSource will auto-reconnect
            };
        }

        // === Heartbeat ===
        function startHeartbeat() {
            if (heartbeatInterval) clearInterval(heartbeatInterval);
            heartbeatInterval = setInterval(() => {
                fetch('/api/chat/heartbeat', {
                    method: 'POST',
                    headers: {'Content-Type': 'application/json'},
                    body: JSON.stringify({deviceId: myDeviceId})
                }).catch(() => {});
            }, 30000);
        }

        // === Device list ===
        function startDeviceListRefresh() {
            if (deviceListInterval) clearInterval(deviceListInterval);
            refreshDeviceList();
            deviceListInterval = setInterval(refreshDeviceList, 30000);
        }

        async function refreshDeviceList() {
            try {
                const resp = await fetch('/api/chat/devices?excludeDeviceId=' + myDeviceId);
                const devices = await resp.json();
                renderDeviceList(devices);
            } catch (e) {
                console.error('Device list error:', e);
            }
        }

        function renderDeviceList(devices) {
            if (devices.length === 0) {
                deviceListEl.innerHTML = '<div class="text-muted text-center py-2" style="font-size:12px;">暂无在线设备</div>';
                return;
            }
            deviceListEl.innerHTML = devices.map(d => {
                const active = d.deviceId === privateTargetDeviceId ? ' active' : '';
                return '<div class="device-item' + active + '" data-id="' + d.deviceId + '" data-alias="' + d.alias + '">'
                    + '<span class="device-online-dot"></span>'
                    + '<span>' + escapeHtml(d.alias) + '</span>'
                    + '</div>';
            }).join('');

            deviceListEl.querySelectorAll('.device-item').forEach(el => {
                el.addEventListener('click', () => {
                    privateTargetDeviceId = el.dataset.id;
                    privateTargetAlias = el.dataset.alias;
                    privateTargetName.textContent = privateTargetAlias;
                    privateInput.disabled = false;
                    privateSendBtn.disabled = false;
                    privateInput.focus();
                    // Update active state
                    deviceListEl.querySelectorAll('.device-item').forEach(i => i.classList.remove('active'));
                    el.classList.add('active');
                    // Load private history
                    privateMessages.innerHTML = '<div class="text-center text-muted py-4" style="font-size:13px;">加载中...</div>';
                    privateHasMore = true;
                    privateLoading = false;
                    loadPrivateMessages();
                });
            });
        }

        // === Load messages ===
        async function loadPublicMessages() {
            if (publicLoading || !publicHasMore) return;
            publicLoading = true;
            const offset = publicMessages.querySelectorAll('.chat-msg').length;
            try {
                const resp = await fetch('/api/chat/messages?type=public&offset=' + offset + '&limit=' + PUBLIC_PAGE_SIZE);
                const data = await resp.json();
                const msgs = data.messages || [];
                publicHasMore = data.hasMore || false;

                if (msgs.length === 0 && offset === 0) {
                    publicMessages.innerHTML = '<div class="text-center text-muted py-4" style="font-size:13px;">暂无消息</div>';
                    return;
                }

                // Remove load-more and empty placeholder if present
                const loadMoreEl = publicMessages.querySelector('.load-more');
                if (loadMoreEl) loadMoreEl.remove();
                const placeholder = publicMessages.querySelector('.text-muted.py-4');
                if (placeholder && msgs.length > 0) placeholder.remove();

                msgs.reverse().forEach(msg => {
                    const el = createMessageElement(msg, myDeviceId);
                    publicMessages.insertBefore(el, publicMessages.firstChild.nextSibling || publicMessages.firstChild);
                });

                if (publicHasMore) {
                    const more = document.createElement('div');
                    more.className = 'load-more';
                    more.textContent = '加载更多...';
                    more.addEventListener('click', loadPublicMessages);
                    publicMessages.insertBefore(more, publicMessages.firstChild);
                }
            } catch (e) {
                console.error('Load public messages error:', e);
                if (publicMessages.querySelectorAll('.chat-msg').length === 0) {
                    publicMessages.innerHTML = '<div class="text-center text-muted py-4" style="font-size:13px;">加载失败</div>';
                }
            } finally {
                publicLoading = false;
            }
        }

        async function loadPrivateMessages() {
            if (privateLoading || !privateHasMore || !privateTargetDeviceId) return;
            privateLoading = true;
            const offset = privateMessages.querySelectorAll('.chat-msg').length;
            try {
                const resp = await fetch('/api/chat/messages?type=private&with=' + privateTargetDeviceId
                    + '&offset=' + offset + '&limit=50&deviceId=' + myDeviceId);
                const data = await resp.json();
                const msgs = data.messages || [];
                privateHasMore = data.hasMore || false;

                if (msgs.length === 0 && offset === 0) {
                    privateMessages.innerHTML = '<div class="text-center text-muted py-4" style="font-size:13px;">暂无私聊消息</div>';
                    return;
                }

                const loadMoreEl = privateMessages.querySelector('.load-more');
                if (loadMoreEl) loadMoreEl.remove();
                const placeholder = privateMessages.querySelector('.text-muted.py-4');
                if (placeholder && msgs.length > 0) placeholder.remove();

                msgs.reverse().forEach(msg => {
                    const el = createMessageElement(msg, myDeviceId);
                    privateMessages.insertBefore(el, privateMessages.firstChild.nextSibling || privateMessages.firstChild);
                });

                if (privateHasMore) {
                    const more = document.createElement('div');
                    more.className = 'load-more';
                    more.textContent = '加载更多...';
                    more.addEventListener('click', loadPrivateMessages);
                    privateMessages.insertBefore(more, privateMessages.firstChild);
                }
            } catch (e) {
                console.error('Load private messages error:', e);
                if (privateMessages.querySelectorAll('.chat-msg').length === 0) {
                    privateMessages.innerHTML = '<div class="text-center text-muted py-4" style="font-size:13px;">加载失败</div>';
                }
            } finally {
                privateLoading = false;
            }
        }

        // === Display message (incoming via SSE) ===
        function displayMessage(msg) {
            // Dedup by id
            const existing = document.querySelector('[data-msg-id="' + msg.id + '"]');
            if (existing) return;

            if (msg.messageType === 'public') {
                // Remove placeholder
                const placeholder = publicMessages.querySelector('.text-muted.py-4');
                if (placeholder) placeholder.remove();
                const el = createMessageElement(msg, myDeviceId);
                publicMessages.appendChild(el);
                publicMessages.scrollTop = publicMessages.scrollHeight;
            } else if (msg.messageType === 'private') {
                // Only show if matching current private conversation
                const isRelevant = (msg.senderDeviceId === myDeviceId && msg.targetDeviceId === privateTargetDeviceId)
                    || (msg.senderDeviceId === privateTargetDeviceId && msg.targetDeviceId === myDeviceId);

                if (isRelevant) {
                    const placeholder = privateMessages.querySelector('.text-muted.py-4');
                    if (placeholder) placeholder.remove();
                    const el = createMessageElement(msg, myDeviceId);
                    privateMessages.appendChild(el);
                    privateMessages.scrollTop = privateMessages.scrollHeight;
                }
                // Also update device list notification (simplified: just refresh)
                refreshDeviceList();
            }
        }

        // === Create message element ===
        function createMessageElement(msg, myId) {
            const isSent = msg.senderDeviceId === myId;
            const div = document.createElement('div');
            div.className = 'chat-msg ' + (isSent ? 'sent' : 'received');
            div.dataset.msgId = msg.id;

            let html = '';
            if (!isSent) {
                html += '<div class="msg-sender">' + escapeHtml(msg.senderAlias) + '</div>';
            }
            html += '<div>' + escapeHtml(msg.content);
            if (msg.messageType === 'private') {
                html += '<span class="msg-type-badge">私聊</span>';
            }
            html += '</div>';
            html += '<div class="msg-time">' + formatTime(msg.createdAt) + '</div>';
            div.innerHTML = html;
            return div;
        }

        // === Send message ===
        async function sendPublicMessage() {
            const text = publicInput.value.trim();
            if (!text) return;
            publicInput.value = '';
            try {
                await fetch('/api/chat/send', {
                    method: 'POST',
                    headers: {'Content-Type': 'application/json'},
                    body: JSON.stringify({
                        senderDeviceId: myDeviceId,
                        senderAlias: myAlias,
                        content: text,
                        type: 'public'
                    })
                });
            } catch (e) {
                console.error('Send error:', e);
                alert('消息发送失败');
            }
        }

        async function sendPrivateMessage() {
            const text = privateInput.value.trim();
            if (!text || !privateTargetDeviceId) return;
            privateInput.value = '';
            try {
                await fetch('/api/chat/send', {
                    method: 'POST',
                    headers: {'Content-Type': 'application/json'},
                    body: JSON.stringify({
                        senderDeviceId: myDeviceId,
                        senderAlias: myAlias,
                        content: text,
                        type: 'private',
                        targetDeviceId: privateTargetDeviceId
                    })
                });
            } catch (e) {
                console.error('Send private error:', e);
                alert('私聊消息发送失败');
            }
        }

        // === Event listeners ===
        function bindEvents() {
            chatToggleBtn.addEventListener('click', () => {
                chatBox.classList.toggle('show');
                if (chatBox.classList.contains('show')) {
                    publicMessages.scrollTop = publicMessages.scrollHeight;
                    refreshDeviceList();
                }
            });

            chatCloseBtn.addEventListener('click', () => {
                chatBox.classList.remove('show');
            });

            publicSendBtn.addEventListener('click', sendPublicMessage);
            publicInput.addEventListener('keydown', (e) => {
                if (e.key === 'Enter') sendPublicMessage();
            });

            privateSendBtn.addEventListener('click', sendPrivateMessage);
            privateInput.addEventListener('keydown', (e) => {
                if (e.key === 'Enter') sendPrivateMessage();
            });

            // Scroll to top to load more (public)
            publicMessages.addEventListener('scroll', () => {
                if (publicMessages.scrollTop < 50) {
                    loadPublicMessages();
                }
            });

            privateMessages.addEventListener('scroll', () => {
                if (privateMessages.scrollTop < 50) {
                    loadPrivateMessages();
                }
            });

            // Tab switch triggers immediate refresh
            document.querySelectorAll('#chatTabs a').forEach(tab => {
                tab.addEventListener('shown.bs.tab', (e) => {
                    if (e.target.getAttribute('href') === '#chatPrivate') {
                        refreshDeviceList();
                    }
                });
            });
        }

        // === Utilities ===
        function formatTime(isoStr) {
            if (!isoStr) return '';
            const d = new Date(isoStr);
            return d.getHours().toString().padStart(2,'0') + ':'
                + d.getMinutes().toString().padStart(2,'0');
        }

        function escapeHtml(unsafe) {
            if (!unsafe) return '';
            const map = {
                '&': '&',
                '<': '<',
                '>': '>',
                '"': '"',
                "'": '&#x27;'
            };
            return unsafe.replace(/[&<>"']/g, m => map[m]);
        }

        // === Public API ===
        return { init };
    })();

    // Initialize chat on page load
    document.addEventListener('DOMContentLoaded', () => {
        ChatApp.init();
    });
    </script>
```

- [x] **Step 4: Commit**

```bash
git add src/main/resources/templates/index.html
git commit -m "feat(chat): add floating chat box UI and JS to index page"
```

archived-with: 2026-07-04-add-chat-functionality
---

### Task 9: Build 并验证

- [x] **Step 1: 执行 Maven 编译**

```bash
cd /home/jy/project/java/file-transfer && mvn compile -q 2>&1
```

Expected: BUILD SUCCESS (no errors)

- [x] **Step 2: 运行测试**

```bash
cd /home/jy/project/java/file-transfer && mvn test -q 2>&1
```

Expected: BUILD SUCCESS, existing tests still pass

- [x] **Step 3: 如有编译错误，修复并重新编译**

- [x] **Step 4: 确认 chats 功能点**：
  - `POST /api/chat/register` — 返回 deviceId 和 alias
  - `POST /api/chat/send` — 发送公共/私聊消息
  - `GET /api/chat/events?deviceId=xxx` — SSE 连接成功
  - `GET /api/chat/messages?type=public` — 返回消息列表
  - `GET /api/chat/devices` — 返回在线设备
  - `POST /api/chat/heartbeat` — 正常
  - 前端聊天框：切换按钮、公共/私聊 Tab、消息显示、发送功能

- [x] **Step 5: Commit 最终编译通过**

```bash
git add -A && git commit -m "fix(chat): fix compilation errors"
```
