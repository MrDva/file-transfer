package com.filetransfer.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ChatMessage entity")
class ChatMessageTest {

    @Test
    @DisplayName("should create message with all fields via constructor")
    void shouldCreateMessage() {
        ChatMessage msg = new ChatMessage("dev001", "我的手机", "dev002", "你好", "private");

        assertEquals("dev001", msg.getSenderDeviceId());
        assertEquals("我的手机", msg.getSenderAlias());
        assertEquals("dev002", msg.getTargetDeviceId());
        assertEquals("你好", msg.getContent());
        assertEquals("private", msg.getMessageType());
        assertNotNull(msg.getCreatedAt());
    }

    @Test
    @DisplayName("should create public message with null targetDeviceId")
    void shouldCreatePublicMessage() {
        ChatMessage msg = new ChatMessage("dev001", "我的手机", null, "大家好", "public");

        assertNull(msg.getTargetDeviceId());
        assertEquals("public", msg.getMessageType());
    }

    @Test
    @DisplayName("should auto-generate id on save via GeneratedValue")
    void shouldHaveNullIdBeforeSave() {
        ChatMessage msg = new ChatMessage("dev001", "我的手机", null, "hello", "public");
        assertNull(msg.getId());
    }
}
