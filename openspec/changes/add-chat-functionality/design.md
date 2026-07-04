## Context

现有局域网文件传输应用基于 Spring Boot 3.2 + Thymeleaf + H2 数据库，已实现文件上传、下载、预览等功能。前端页面使用 Bootstrap 5 构建，无前端框架。用户可通过同一局域网内任意设备浏览器访问应用。

当前缺少设备间文字通信能力，用户希望在传输文件的同时也能收发文字消息。

## Goals / Non-Goals

**Goals:**
- 实现设备间纯文字消息的发送与实时接收（公共聊天室 + 点对点私聊）
- 设备通过 localStorage + 自定义别名识别，无需用户账号
- 消息持久化到 H2 数据库，支持历史消息查询
- SSE 实时推送新消息到在线设备
- 浮动聊天框 UI 集成到主页底部，不干扰文件传输功能

**Non-Goals:**
- 不支持图片、文件、语音等非文字消息
- 不做端到端加密，消息明文存储
- 不需要用户注册/登录系统
- 不做消息撤回、已读回执等高级功能
- 本次不做消息推送的离线队列处理

## Decisions

### D1：SSE 实时推送 vs WebSocket vs 轮询

**选择：SSE（Server-Sent Events）**

| 方案 | 复杂度 | 浏览器支持 | 双向通信 | 适合场景 |
|------|--------|-----------|---------|---------|
| 轮询 | 最低 | 全部 | 否 | 更新不频繁 |
| SSE | 低 | 主流浏览器（除IE）| 单向（服务端→客户端）| 服务端推送消息 |
| WebSocket | 较高 | 全部 | 双向 | 需要双向实时交互 |

原因：
1. 本场景仅需要服务端→客户端的单向实时推送（新消息通知）
2. 发送消息走普通 REST POST，不需要双向通道
3. SSE 使用 Spring Boot 原生 `SseEmitter` 即可，无需额外依赖
4. 局域网环境下不会遇到代理连接断开问题

### D2：点对点私聊实现方式

**选择：基于 `targetDeviceId` 字段过滤**

- 公共消息：`targetDeviceId = null`
- 私聊消息：`targetDeviceId = 接收方 deviceId`
- 接收方 SSE 推送时，前端根据 `targetDeviceId` 判断：
  - `null` → 显示在公共聊天室
  - 等于自己的 `deviceId` → 显示在私聊会话
- 发送方 SSE 也会收到自己的私聊消息（带上 `isFromMe` 标记）用于即时显示

### D3：设备身份存储

**选择：服务端维护设备注册表 + 客户端 localStorage**

- 服务端：`RegisteredDevice` 实体，字段 `deviceId` + `alias` + `lastSeenAt`
- 客户端：`localStorage` 存储 `deviceId` + `alias`
- 首次访问时前端向后端注册，后端生成唯一 `deviceId` 返回
- 后续访问时前端从 localStorage 读取并发送给后端确认
- 用户可随时修改别名

### D4：消息模型

```
ChatMessage
├── id (Long, auto increment)
├── senderDeviceId (String, 发送方)
├── senderAlias (String, 发送方别名，便于显示)
├── targetDeviceId (String, 可为null; null=公共消息, 非null=私聊)
├── content (String, 消息内容)
├── messageType (String: "public" | "private")
├── createdAt (LocalDateTime)
```

### D5：消息记录查询 API

- `GET /api/chat/messages?type=public` — 获取公共聊天记录（支持分页）
- `GET /api/chat/messages?type=private&with={deviceId}` — 获取与某设备的私聊记录
- 默认返回最近 50 条，支持 `offset` 和 `limit` 参数翻页

### D6：在线设备心跳

- 前端每 30 秒发送心跳 POST `/api/chat/heartbeat` 更新 `lastSeenAt`
- 服务端提供 `GET /api/chat/devices` 返回最近 2 分钟内活跃的设备列表（排除自己）

## Architecture

```
┌──────────────────────────────────────────────────┐
│                   Browser (Device A)               │
│  ┌─────────────────────────────────────────────┐  │
│  │  localStorage: deviceId=d7f2, alias="我的手机" │  │
│  └─────────────────────────────────────────────┘  │
│                                                    │
│  ┌──────────┐  ┌───────────┐  ┌────────────────┐ │
│  │ SSE      │  │ POST      │  │ GET            │ │
│  │ EventSrc │  │ /send     │  │ /messages      │ │
│  └────┬─────┘  └─────┬─────┘  └───────┬────────┘ │
└───────┼──────────────┼────────────────┼───────────┘
        │              │                │
        ▼              ▼                ▼
┌──────────────────────────────────────────────────┐
│               Spring Boot Server                   │
│                                                    │
│  ┌──────────────┐  ┌──────────────────────────┐  │
│  │ ChatController │  │     SseEmitterManager     │  │
│  │                │  │  Map<deviceId, SseEmitter> │  │
│  │  POST /send    │  │                          │  │
│  │  GET /messages │  │  pushToDevice()          │  │
│  │  GET /events   │  │  pushToPublic()           │  │
│  │  POST /register│  └─────────────┬────────────┘  │
│  │  GET /devices  │                │               │
│  │  POST /heartbeat│               │               │
│  └───────┬────────┘                │               │
│          │                         │               │
│          ▼                         ▼               │
│  ┌──────────────────────────────────────────┐     │
│  │         ChatService                       │     │
│  │   保存消息 → 推送SSE                       │     │
│  └────────────────┬─────────────────────────┘     │
│                   │                                │
│                   ▼                                │
│  ┌──────────────────────────────────────────┐     │
│  │         ChatMessageRepository (JPA)       │     │
│  │         + RegisteredDeviceRepository      │     │
│  └────────────────┬─────────────────────────┘     │
│                   │                                │
│                   ▼                                │
│  ┌──────────────────────────────────────────┐     │
│  │         H2 Database (file-based)          │     │
│  │  - chat_message                           │     │
│  │  - registered_device                      │     │
│  └──────────────────────────────────────────┘     │
└──────────────────────────────────────────────────┘
```

## Risks / Trade-offs

- **[SSE 连接数]】** 每设备一个 SSE 连接，局域网环境下设备有限（通常 < 20），无压力
- **[连接断开]】** 前端监听 SSE `onerror` 事件自动重连，Spring 的 `SseEmitter` 有超时机制（默认 30 分钟）
- **[消息重复]】** SSE 重连后可能收到重复消息 → 前端按 `id` 去重
- **[别名修改]】** 用户修改别名后，历史消息仍显示旧别名（合理行为，不改历史）
- **[H2 存储增长]】** 消息表随时间增长 → 可后续添加定期清理或上限限制，本版本不做

## Open Questions

- （无 — 本次设计覆盖了所有已确认需求）
