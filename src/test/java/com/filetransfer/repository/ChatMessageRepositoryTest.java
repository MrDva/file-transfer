package com.filetransfer.repository;

import com.filetransfer.model.ChatMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@DisplayName("ChatMessageRepository")
class ChatMessageRepositoryTest {

    @Autowired
    private ChatMessageRepository repository;

    @BeforeEach
    void setUp() {
        repository.save(new ChatMessage("dev1", "设备1", null, "公共消息1", "public"));
        repository.save(new ChatMessage("dev2", "设备2", null, "公共消息2", "public"));
        repository.save(new ChatMessage("dev1", "设备1", "dev2", "私聊1→2", "private"));
        repository.save(new ChatMessage("dev2", "设备2", "dev1", "私聊2→1", "private"));
        repository.save(new ChatMessage("dev1", "设备1", "dev3", "私聊1→3", "private"));
    }

    @Test
    @DisplayName("should find public messages ordered by createdAt desc")
    void shouldFindPublicMessages() {
        List<ChatMessage> msgs = repository.findPublicMessages(PageRequest.of(0, 10));

        assertEquals(2, msgs.size());
        assertTrue(msgs.get(0).getCreatedAt().isAfter(msgs.get(1).getCreatedAt())
                || msgs.get(0).getCreatedAt().isEqual(msgs.get(1).getCreatedAt()));
        msgs.forEach(msg -> assertEquals("public", msg.getMessageType()));
    }

    @Test
    @DisplayName("should find private messages between two devices")
    void shouldFindPrivateMessagesBetween() {
        List<ChatMessage> msgs = repository.findPrivateMessagesBetween("dev1", "dev2", PageRequest.of(0, 10));

        assertEquals(2, msgs.size());
        msgs.forEach(msg -> assertEquals("private", msg.getMessageType()));
    }

    @Test
    @DisplayName("should return empty list when no private messages exist between devices")
    void shouldReturnEmptyForNoPrivateMessages() {
        List<ChatMessage> msgs = repository.findPrivateMessagesBetween("dev1", "dev99", PageRequest.of(0, 10));
        assertTrue(msgs.isEmpty());
    }

    @Test
    @DisplayName("should respect pagination for public messages")
    void shouldPaginatePublicMessages() {
        List<ChatMessage> msgs = repository.findPublicMessages(PageRequest.of(0, 1));
        assertEquals(1, msgs.size());
    }
}
