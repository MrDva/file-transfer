package com.filetransfer.controller;

import com.filetransfer.model.ChatMessage;
import com.filetransfer.model.RegisteredDevice;
import com.filetransfer.service.ChatService;
import com.filetransfer.service.SseEmitterManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ChatController.class)
@DisplayName("ChatController")
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ChatService chatService;

    @MockBean
    private SseEmitterManager sseEmitterManager;

    @Test
    @DisplayName("POST /api/chat/register should register device and return device info")
    void shouldRegisterDevice() throws Exception {
        RegisteredDevice device = new RegisteredDevice("dev-001", "我的手机");
        when(chatService.registerOrUpdateDevice("dev-001", "我的手机")).thenReturn(device);

        mockMvc.perform(post("/api/chat/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceId\":\"dev-001\",\"alias\":\"我的手机\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deviceId").value("dev-001"))
                .andExpect(jsonPath("$.alias").value("我的手机"));
    }

    @Test
    @DisplayName("POST /api/chat/send should send public message")
    void shouldSendPublicMessage() throws Exception {
        ChatMessage msg = new ChatMessage("dev-001", "设备1", null, "大家好", "public");
        when(chatService.sendMessage("dev-001", "设备1", "大家好", null)).thenReturn(msg);

        mockMvc.perform(post("/api/chat/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senderDeviceId\":\"dev-001\",\"senderAlias\":\"设备1\",\"content\":\"大家好\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageType").value("public"));
    }

    @Test
    @DisplayName("POST /api/chat/send should send private message")
    void shouldSendPrivateMessage() throws Exception {
        ChatMessage msg = new ChatMessage("dev-001", "设备1", "dev-002", "你好", "private");
        when(chatService.sendMessage("dev-001", "设备1", "你好", "dev-002")).thenReturn(msg);

        mockMvc.perform(post("/api/chat/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senderDeviceId\":\"dev-001\",\"senderAlias\":\"设备1\",\"content\":\"你好\",\"targetDeviceId\":\"dev-002\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageType").value("private"));
    }

    @Test
    @DisplayName("GET /api/chat/events should return SSE emitter")
    void shouldReturnSseEmitter() throws Exception {
        when(sseEmitterManager.register("dev-001")).thenReturn(new SseEmitter());

        mockMvc.perform(get("/api/chat/events?deviceId=dev-001"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("GET /api/chat/messages?type=public should return public messages")
    void shouldGetPublicMessages() throws Exception {
        List<ChatMessage> messages = List.of(
                new ChatMessage("dev-001", "设备1", null, "公共消息", "public")
        );
        when(chatService.getPublicMessages(0, 50)).thenReturn(messages);

        mockMvc.perform(get("/api/chat/messages?type=public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("GET /api/chat/messages?type=private should return private messages")
    void shouldGetPrivateMessages() throws Exception {
        List<ChatMessage> messages = List.of(
                new ChatMessage("dev-001", "设备1", "dev-002", "私聊", "private")
        );
        when(chatService.getPrivateMessages("dev-001", "dev-002", 0, 50)).thenReturn(messages);

        mockMvc.perform(get("/api/chat/messages?type=private&with=dev-002&deviceId=dev-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("GET /api/chat/devices should return online devices")
    void shouldGetDevices() throws Exception {
        List<RegisteredDevice> devices = List.of(
                new RegisteredDevice("dev-001", "设备1")
        );
        when(chatService.getOnlineDevices()).thenReturn(devices);

        mockMvc.perform(get("/api/chat/devices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("POST /api/chat/heartbeat should return OK")
    void shouldHandleHeartbeat() throws Exception {
        mockMvc.perform(post("/api/chat/heartbeat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceId\":\"dev-001\"}"))
                .andExpect(status().isOk());
    }
}
