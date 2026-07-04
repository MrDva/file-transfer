## Why

现有局域网文件传输应用只支持文件的上传、下载和预览，设备间缺乏即时文字沟通能力。用户希望在传输文件的同时，能通过文字消息与同一网络内的其他设备进行交流，提升协作效率。

## What Changes

- 新增**文字通信功能**，支持设备间发送纯文本消息
- 新增**设备身份识别系统**，通过 localStorage + 自定义别名标识设备，无需用户账号
- 支持**公共聊天室**模式：消息对所有在线设备可见
- 支持**点对点私聊**模式：选择特定设备发送私人消息
- 新增**SSE（Server-Sent Events）**实时消息推送，新消息自动推送到在线设备
- 新增**聊天记录查询**，所有消息持久化存储于 H2 数据库，可回溯历史消息
- 主页底部集成**浮动聊天框** UI，不干扰现有文件传输功能

### 不涉及
- 本次不发送图片、文件、语音或任何非文字内容
- 无需用户账号或登录系统
- 不做端到端加密，消息明文存储

## Capabilities

### New Capabilities
- `device-identity`: 设备身份注册与识别，通过随机 deviceId（localStorage 持久化）+ 用户自定义别名标识设备
- `chat-messaging`: 文字消息的发送（公共/私聊）、SSE 实时推送接收
- `chat-history`: 聊天记录存储与服务端查询 API

### Modified Capabilities
- （无修改，所有现有 specs 不受影响）

## Impact

- 后端新增：`ChatMessage` 实体模型、`ChatMessageRepository`、`ChatService`、`ChatController`（含 SSE endpoint）
- 前端新增：消息容器组件、设备选择器、SSE 事件监听
- UI 变更：`index.html` 底部集成浮动聊天框，主页新增「聊天」入口按钮
- 数据库：新增 `chat_message` 表（H2 自动建表）
- 数据量：消息数据占用 H2 存储，可通过定期清理策略管理
- 无需新增外部依赖或第三方库
