---
comet_change: add-chat-functionality
role: technical-design
canonical_spec: openspec
archived-with: 2026-07-04-add-chat-functionality
status: final
---

# Design Doc: 文字通信功能

## 概述

为局域网文件传输应用新增设备间文字通信能力，支持公共聊天室和点对点私聊，使用 SSE 实时推送消息，服务端 H2 持久化存储聊天记录。

## 架构

```
Browser (Device A)                          Browser (Device B)
┌─────────────────────┐                    ┌─────────────────────┐
│ localStorage:       │                    │ localStorage:       │
│  deviceId + alias   │                    │  deviceId + alias   │
├─────────────────────┤                    ├─────────────────────┤
│ EventSource (SSE) ◄─┼─── SSE events ────┼── EventSource (SSE) │
│ POST /send ────────┼─── REST POST ──────┼── POST /send        │
│ GET /messages ─────┼─── REST GET ───────┼── GET /messages     │
└─────────┬───────────┘                    └─────────┬───────────┘
          │                                          │
          ▼                                          ▼
┌─────────────────────────────────────────────────────────────────┐
│                     Spring Boot Server                           │
│                                                                   │
│  ┌─────────────────────────────────────────────────────────┐     │
│  │                  ChatController                          │     │
│  │  POST /api/chat/register  → 注册/识别设备                 │     │
│  │  POST /api/chat/send      → 发送消息（公共/私聊）          │     │
│  │  GET  /api/chat/events    → SSE 事件流（长连接）           │     │
│  │  GET  /api/chat/messages  → 历史消息查询（分页）           │     │
│  │  GET  /api/chat/devices   → 在线设备列表                  │     │
│  │  POST /api/chat/heartbeat → 设备心跳                     │     │
│  └──────────────────────────┬──────────────────────────────┘     │
│                             │                                    │
│                             ▼                                    │
│  ┌─────────────────────────────────────────────────────────┐     │
│  │                    ChatService                            │     │
│  │  • sendMessage(): 校验 → 存储 → 触发SSE推送                │     │
│  │  • getPublicMessages(): 分页查询公共消息                  │     │
│  │  • getPrivateMessages(): 分页查询双方私聊消息              │     │
│  │  • registerDevice(): 注册或识别已有设备                   │     │
│  │  • heartbeat(): 更新设备最后活跃时间                      │     │
│  └──────────────────────────┬──────────────────────────────┘     │
│                             │                                    │
│          ┌──────────────────┼──────────────────┐                 │
│          ▼                  ▼                  ▼                 │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐          │
│  │ SseEmitter   │  │ ChatMessage  │  │ Registered   │          │
│  │   Manager    │  │  Repository  │  │   Device     │          │
│  │              │  │              │  │  Repository  │          │
│  │ Map<deviceId │  │ JPA queries  │  │ JPA queries  │          │
│  │,SseEmitter>  │  │ + pagination │  │ + find by ID │          │
│  └──────┬───────┘  └──────┬───────┘  └──────┬───────┘          │
│         │                 │                 │                   │
│         ▼                 ▼                 ▼                   │
│  ┌─────────────────────────────────────────────────────────┐     │
│  │              H2 Database (file-based)                    │     │
│  │  Tables: chat_message, registered_device                 │     │
│  └─────────────────────────────────────────────────────────┘     │
└─────────────────────────────────────────────────────────────────┘
```

## 数据模型

### RegisteredDevice

```java
@Entity
@Table(name = "registered_device")
public class RegisteredDevice {
    @Id
    private String deviceId;       // 随机生成的唯一ID
    private String alias;          // 用户自定义别名
    private LocalDateTime lastSeenAt;  // 最后活跃时间
    private LocalDateTime createdAt;   // 注册时间
}
```

### ChatMessage

```java
@Entity
@Table(name = "chat_message")
public class ChatMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String senderDeviceId;     // 发送方设备ID
    private String senderAlias;        // 发送方别名（冗余）
    private String targetDeviceId;     // null=公共消息
    private String content;            // 消息正文
    private String messageType;        // "public" / "private"
    private LocalDateTime createdAt;
}
```

## API 设计

| 方法 | 路径 | 参数 | 返回 | 说明 |
|------|------|------|------|------|
| POST | /api/chat/register | `{deviceId?, alias}` | `{deviceId, alias}` | 首次访问注册或已有设备识别 |
| POST | /api/chat/send | `{content, type, targetDeviceId?}` | `{id, senderAlias, ...}` | 发送消息 |
| GET | /api/chat/events | `?deviceId={id}` | SSE 事件流 | 实时推送连接 |
| GET | /api/chat/messages | `?type=public/private&with=&offset=&limit=` | `{messages[], hasMore}` | 历史消息查询 |
| GET | /api/chat/devices | 无 | `[{deviceId, alias, lastSeenAt}]` | 在线设备列表 |
| POST | /api/chat/heartbeat | `{deviceId}` | `{success: true}` | 设备心跳 |

### SSE 事件格式

```
event: message
data: {"id":1,"senderAlias":"我的手机","content":"你好","messageType":"public","createdAt":"..."}

event: connected
data: {"status":"connected"}
```

## 消息路由规则

1. **公共消息** (messageType="public", targetDeviceId=null):
   - 存储到数据库
   - 推送给所有已连接 SSE 设备

2. **私聊消息** (messageType="private", targetDeviceId="xxx"):
   - 存储到数据库
   - 推送给发送方 SSE 和 接收方 SSE

3. **历史查询**: 私聊记录查询时，查出 (senderDeviceId=A AND targetDeviceId=B) OR (senderDeviceId=B AND targetDeviceId=A)

## 前端逻辑

- 页面加载时从 localStorage 读取 deviceId/alias，未注册时先 POST /register
- 建立 SSE 连接 GET /api/chat/events?deviceId={id}
- 每30秒 POST /heartbeat
- 每30秒 GET /devices 刷新在线列表
- 收到 SSE message 事件后，按 targetDeviceId 分类显示
- 首次打开加载最近50条消息

## 风险与缓解

| 风险 | 缓解措施 |
|------|---------|
| SSE 连接断开 | 前端 onerror 自动重连，Spring SseEmitter 超时30分钟 |
| 消息重复 | 前端按 id 去重 |
| H2 存储增长 | 本次不做清理，后续可加定时任务删除超过30天的消息 |
| 并发推送 | SseEmitterManager 使用 ConcurrentHashMap |
