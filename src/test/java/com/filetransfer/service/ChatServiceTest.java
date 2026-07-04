package com.filetransfer.service;

import com.filetransfer.model.ChatMessage;
import com.filetransfer.model.RegisteredDevice;
import com.filetransfer.repository.ChatMessageRepository;
import com.filetransfer.repository.RegisteredDeviceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ChatService")
class ChatServiceTest {

    @Mock
    private ChatMessageRepository chatMessageRepository;

    @Mock
    private RegisteredDeviceRepository registeredDeviceRepository;

    @Mock
    private SseEmitterManager sseEmitterManager;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        chatService = new ChatService(chatMessageRepository, registeredDeviceRepository, sseEmitterManager);
        // Default: save returns the same object (with possibly auto-generated id)
        lenient().when(chatMessageRepository.save(any(ChatMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("should send public message, save it, and push to all")
    void shouldSendPublicMessage() {
        // Given
        String senderId = "dev-001";
        String alias = "我的手机";
        String content = "大家好";

        // When
        chatService.sendMessage(senderId, alias, content, null);

        // Then
        ArgumentCaptor<ChatMessage> captor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(chatMessageRepository).save(captor.capture());
        ChatMessage saved = captor.getValue();
        assertEquals(senderId, saved.getSenderDeviceId());
        assertEquals(alias, saved.getSenderAlias());
        assertEquals(content, saved.getContent());
        assertNull(saved.getTargetDeviceId());
        assertEquals("public", saved.getMessageType());

        verify(sseEmitterManager).pushToPublic(anyString());
    }

    @Test
    @DisplayName("should send private message, save it, and push to both parties")
    void shouldSendPrivateMessage() {
        // Given
        String senderId = "dev-001";
        String alias = "我的手机";
        String targetId = "dev-002";
        String content = "你好";

        // When
        chatService.sendMessage(senderId, alias, content, targetId);

        // Then
        ArgumentCaptor<ChatMessage> captor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(chatMessageRepository).save(captor.capture());
        ChatMessage saved = captor.getValue();
        assertEquals(targetId, saved.getTargetDeviceId());
        assertEquals("private", saved.getMessageType());

        verify(sseEmitterManager).pushToDevice(eq(targetId), anyString());
        verify(sseEmitterManager).pushToDevice(eq(senderId), anyString());
    }

    @Test
    @DisplayName("should send private message even when target is not connected (only push to sender)")
    void shouldSendPrivateMessageWhenTargetOffline() {
        // Given
        doThrow(new IllegalStateException("No SSE connection for device: dev-002"))
                .when(sseEmitterManager).pushToDevice(eq("dev-002"), anyString());

        // When
        chatService.sendMessage("dev-001", "设备1", "你好", "dev-002");

        // Then - no exception thrown, message still saved
        verify(chatMessageRepository).save(any(ChatMessage.class));
    }

    @Test
    @DisplayName("should get public messages with pagination")
    void shouldGetPublicMessages() {
        // Given
        List<ChatMessage> mockMessages = List.of(
                new ChatMessage("dev1", "设备1", null, "msg1", "public")
        );
        when(chatMessageRepository.findPublicMessages(PageRequest.of(0, 50)))
                .thenReturn(mockMessages);

        // When
        var result = chatService.getPublicMessages(0, 50);

        // Then
        assertEquals(1, result.size());
        assertEquals("msg1", result.get(0).getContent());
    }

    @Test
    @DisplayName("should get private messages between two devices")
    void shouldGetPrivateMessages() {
        // Given
        List<ChatMessage> mockMessages = List.of(
                new ChatMessage("dev1", "设备1", "dev2", "private msg", "private")
        );
        when(chatMessageRepository.findPrivateMessagesBetween("dev1", "dev2", PageRequest.of(0, 50)))
                .thenReturn(mockMessages);

        // When
        var result = chatService.getPrivateMessages("dev1", "dev2", 0, 50);

        // Then
        assertEquals(1, result.size());
    }

    @Test
    @DisplayName("should register new device and return it")
    void shouldRegisterNewDevice() {
        // Given
        when(registeredDeviceRepository.findByDeviceId("dev-001")).thenReturn(Optional.empty());
        RegisteredDevice saved = new RegisteredDevice("dev-001", "我的手机");
        when(registeredDeviceRepository.save(any(RegisteredDevice.class))).thenReturn(saved);

        // When
        RegisteredDevice result = chatService.registerOrUpdateDevice("dev-001", "我的手机");

        // Then
        assertEquals("dev-001", result.getDeviceId());
        verify(registeredDeviceRepository).save(any(RegisteredDevice.class));
    }

    @Test
    @DisplayName("should update existing device alias and lastSeenAt")
    void shouldUpdateExistingDevice() {
        // Given
        RegisteredDevice existing = new RegisteredDevice("dev-001", "旧名字");
        when(registeredDeviceRepository.findByDeviceId("dev-001")).thenReturn(Optional.of(existing));
        when(registeredDeviceRepository.save(any(RegisteredDevice.class))).thenReturn(existing);

        // When
        chatService.registerOrUpdateDevice("dev-001", "新名字");

        // Then
        assertEquals("新名字", existing.getAlias());
        verify(registeredDeviceRepository).save(existing);
    }

    @Test
    @DisplayName("should get online devices last seen within 5 minutes")
    void shouldGetOnlineDevices() {
        // Given
        List<RegisteredDevice> mockDevices = List.of(
                new RegisteredDevice("dev-001", "在线设备")
        );
        when(registeredDeviceRepository.findByLastSeenAtAfter(any(LocalDateTime.class)))
                .thenReturn(mockDevices);

        // When
        List<RegisteredDevice> online = chatService.getOnlineDevices();

        // Then
        assertEquals(1, online.size());
    }

    @Test
    @DisplayName("should update lastSeenAt on heartbeat")
    void shouldUpdateHeartbeat() {
        // Given
        RegisteredDevice device = new RegisteredDevice("dev-001", "设备1");
        when(registeredDeviceRepository.findByDeviceId("dev-001")).thenReturn(Optional.of(device));

        // When
        chatService.handleHeartbeat("dev-001");

        // Then
        verify(registeredDeviceRepository).save(device);
        assertNotNull(device.getLastSeenAt());
    }

    @Test
    @DisplayName("should not throw on heartbeat for unknown device")
    void shouldHandleHeartbeatForUnknownDevice() {
        when(registeredDeviceRepository.findByDeviceId("unknown")).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> chatService.handleHeartbeat("unknown"));
    }
}
