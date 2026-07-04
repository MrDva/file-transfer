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
