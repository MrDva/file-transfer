# 蓝牙发送 — 规格说明（修复版）

## 变更说明

本次变更修复蓝牙发送到 Android 设备的兼容性问题。将底层实现从 `obexctl` 交互式调用改为 Python D-Bus 脚本（`scripts/obex-send.py`），在 `CreateSession` 时传入 `Source`（本机蓝牙 MAC 地址）和 `Target`（'opp'）参数，并通过保持 D-Bus 连接存活确保 obexd 不会取消 session。

## 原有规格（不变部分）

- API 接口 `POST /api/bluetooth/send` 不变
- API 接口 `GET /api/bluetooth/status/{taskId}` 不变
- API 接口 `POST /api/bluetooth/cancel/{taskId}` 不变
- 前端 HTML/JS 逻辑不变
- 文件选择和设备选择 UI 不变

## 新增/变更的场景

### D-Bus Session 创建（带 Source/Target 参数）

**WHEN** 系统调用 `sendFile()` 进行蓝牙文件发送
**THEN** 系统 SHALL 调用 Python D-Bus 脚本 `scripts/obex-send.py`
**AND** 脚本 SHALL 通过 `dbus.SessionBus()` 连接 session 总线（obexd 在 --session 总线运行）
**AND** 脚本 SHALL 在调用 `org.bluez.obex.Client1.CreateSession` 时传入 `{'Source': <本机MAC>, 'Target': <'opp'>}` 参数
**AND** 系统 SHALL 先获取本机蓝牙适配器 MAC 地址（通过解析 `bluetoothctl show` 输出）

### D-Bus 连接保持

**WHEN** 脚本成功调用 `SendFile` 后
**THEN** 脚本 SHALL 保持 D-Bus 连接存活 60 秒
**AND** 脚本 SHALL NOT 在传输期间关闭 session
**AND** 脚本 SHALL NOT 轮询 transfer 对象的 Properties（避免干扰 obexd 状态机）

**WHEN** 60 秒保持时间结束后脚本退出
**THEN** 脚本 SHALL 输出 `{"status": "complete"}` 到 stdout
**AND** 此时手机端应已完成传输

### 本机 MAC 获取失败

**WHEN** 系统无法获取本机蓝牙适配器 MAC 地址
**THEN** 系统 SHALL 设置任务状态为 "error"
**AND** 系统 SHALL 返回错误信息 "无法获取本机蓝牙适配器地址"

### CreateSession 失败（设备不支持 OBEX）

**WHEN** D-Bus CreateSession 调用返回错误（设备不支持或拒绝连接）
**THEN** 系统 SHALL 设置任务状态为 "error"
**AND** 系统 SHALL 返回错误信息 "该设备不支持蓝牙文件传输（OBEX）。"

### CreateSession 超时

**WHEN** D-Bus CreateSession 调用超时
**THEN** 系统 SHALL 设置任务状态为 "error"
**AND** 系统 SHALL 返回错误信息 "无法与设备建立蓝牙 OBEX 会话，请确保设备支持蓝牙文件接收。"

### python3 或 dbus 模块不可用

**WHEN** 系统检测到 `python3` 或 `dbus` 模块不可用
**THEN** 系统 SHALL 设置任务状态为 "error"
**AND** 系统 SHALL 返回错误信息 "蓝牙文件传输失败: <具体错误>"

### SendFile 成功

**WHEN** Python 脚本 `SendFile` 调用返回成功（无异常）
**THEN** 系统 SHALL 设置任务状态为 "done"
**AND** 系统 SHALL 设置进度为 100%

### SendFile 失败

**WHEN** Python 脚本 `SendFile` 调用抛出异常
**THEN** 系统 SHALL 设置任务状态为 "error"
**AND** 系统 SHALL 返回包含具体错误信息的消息
