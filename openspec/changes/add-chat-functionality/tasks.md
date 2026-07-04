## 1. 后端模型与仓库

- [x] 1.1 创建 `RegisteredDevice` JPA 实体（deviceId, alias, lastSeenAt, createdAt）
- [x] 1.2 创建 `ChatMessage` JPA 实体（id, senderDeviceId, senderAlias, targetDeviceId, content, messageType, createdAt）
- [x] 1.3 创建 `RegisteredDeviceRepository`（JPA Repository，含 findByDeviceId, findByLastSeenAtAfter 方法）

## 2. SSE 推送管理

- [x] 2.1 创建 `SseEmitterManager` 组件，管理 deviceId 到 SseEmitter 的映射
- [x] 2.2 实现 `pushToDevice(deviceId, message)` 方法向指定设备推送
- [x] 2.3 实现 `pushToPublic(message)` 方法向所有已连接设备推送
- [x] 2.4 处理 SSE 连接完成/超时/错误时的自动清理

## 3. 聊天服务

- [x] 3.1 创建 `ChatService`，实现消息发送逻辑（含类型校验）
- [x] 3.2 实现发送时保存消息 + 调用 SSE 推送
- [x] 3.3 实现公共消息历史查询（分页，默认最近50条）
- [x] 3.4 实现私聊消息历史查询（分页，根据双方 deviceId 过滤）
- [x] 3.5 实现设备注册与身份识别逻辑

## 4. 聊天控制器

- [x] 4.1 实现 `POST /api/chat/register` 设备注册/识别接口
- [x] 4.2 实现 `POST /api/chat/send` 消息发送接口
- [x] 4.3 实现 `GET /api/chat/events?deviceId={id}` SSE 事件流接口
- [x] 4.4 实现 `GET /api/chat/messages` 历史消息查询接口（type=public/private + with + offset/limit）
- [x] 4.5 实现 `GET /api/chat/devices` 在线设备列表接口
- [x] 4.6 实现 `POST /api/chat/heartbeat` 心跳接口

## 5. 前端页面集成

- [x] 5.1 创建设备注册/识别脚本，管理 localStorage 中的 deviceId 和 alias
- [x] 5.2 实现 SSE 连接管理与消息接收（含重连逻辑）
- [x] 5.3 实现消息发送功能（公共/私聊切换 + 目标设备选择）
- [x] 5.4 实现聊天页面 UI（侧边栏设备列表、消息区、输入框、导航）
- [x] 5.5 实现历史消息加载（首次打开加载最近消息）
- [x] 5.6 实现心跳发送（每30秒）
